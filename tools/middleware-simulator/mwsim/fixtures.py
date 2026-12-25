"""Synthetic rows that the cases need. All rows are new in each run. Rows that exist are never changed.

Set-up rows (institution, analyzers, investigations) are made one time for each run.
Each case gets its own patient, bill and sample.
"""

from . import SimError
from .db import quote

PREFIX = "MWSIM "
BILL_DATE = "2026-01-02 08:00:00"
LOWEST_SAMPLE_NUMBER = 1000001
SAMPLE_ACCEPTED, REPORT_APPROVED = 4, 18  # positions in the enum PatientInvestigationStatus
DEPARTMENT_NAME = PREFIX + "Laboratory"
INSTITUTION_NAME = PREFIX + "Institution"


def value(code, result_code=None, system=None, value_code=None, component="main", kind="Varchar"):
    """A report item. code is the code of the test, result_code overrides it on the result path."""
    return {"name": value_code if code is None else code, "test": code, "resultCode": result_code,
            "system": system, "valueCode": value_code, "component": component,
            "type": "Value", "valueType": kind}


def values(*codes):
    return [value(code) for code in codes]


def image(system, value_code):
    item = value(None, None, system, value_code, kind="Image")
    item["type"] = "ReportImage"
    return item


BLOOD_COUNT = ("WBC", "RBC", "HGB", "HCT", "MCV", "MCH", "MCHC", "PLT", "NEUT%", "LYMPH%", "MONO%", "EO%", "BASO%")

# key: machine name, report items, and options
CATALOGUE = {
    "blood-count": {"machine": "Sysmex_XS_Series", "items": values(*BLOOD_COUNT)},
    "indiko": {"machine": "IndikoPlus", "items": [value("GLU", kind="Double"), value("CREA")]},
    "maglumi": {"machine": "MaglumiX3HL7", "items": values("TSH", "FT4")},
    "mindray-cl1000i": {"machine": "MindrayCL1000i", "items": values("TSH", "FT4")},
    "autolumo": {"machine": "AutoLumo", "items": values("TSH", "FT4")},
    # UREA: the order answer uses the code of the test (BUN), the result path uses the result code (UREA)
    "xl-200": {"machine": "XL_200", "items": [value("GLU"), value("BUN", result_code="UREA")]},
    "electrolytes": {"machine": "SmartLytePlus", "items": values("Na", "K", "Cl", "Ca")},
    "humastar600": {"machine": "HumaStar600", "items": values("GLU", "CREA")},
    "aia-360": {"machine": "AIA_360", "items": values("TSH")},
    "ba400": {"machine": "BA400", "items": values("GLU", "CREATININE", "CHOLESTEROL")},
    "gallery-indiko": {"machine": "Gallery_Indiko", "items": values("GLU")},
    "celltac-mek": {"machine": "Celltac_MEK", "items": values("GLU")},
    "dimension": {"machine": PREFIX + "Dimension", "items": values("GLU", "CRE2")},
    "d10": {"machine": "BioRadD10", "items": [
        value("HbA1c", system="http://loinc.org", value_code="4548-4", kind="Double"),
        value(None, None, "D10-PEAK", "A1c^TIME"),
        value(None, None, "D10-PEAK", "A1c^HEIGHT"),
        value(None, None, "D10-PEAK", "A1c^AREA"),
        value(None, None, "D10-PEAK", "A1c^AREAPCT"),
        value(None, None, "D10-PEAK", "TOTAL^AREA"),
        value(None, None, "D10-META", "INJECTION_NUMBER"),
        value(None, None, "D10-META", "SERIAL_NUMBER"),
        image("D10-IMG", "D10-CHROMATOGRAM")]},
    # "Reported As": the bill has this test, the report has the format of the other one
    "reported-as-indiko": {"machine": "IndikoPlus", "items": [], "reportedAs": "indiko"},
    # two time points: the same code two times, each with its own sample component
    "two-time-points": {"machine": "IndikoPlus", "moreThanOneComponent": True, "items": [
        dict(value("GLU", component="Fasting"), name="GLU Fasting"),
        dict(value("GLU", component="After 2 hours"), name="GLU After 2 hours")]},
    # a parent test with no analyzer, and the blood count as its child
    "parent-of-blood-count": {"machine": None, "items": [], "children": ["blood-count"]},
}


class Script:
    """Builds one SQL script. The id of each new row goes to a user variable."""

    def __init__(self, database):
        self.database = database
        self.lines = ["START TRANSACTION;"]
        self.names = []

    def insert(self, name, table, **columns):
        names, texts = [], []
        for column, content in columns.items():
            names.append(column)
            if isinstance(content, Ref):
                texts.append(content.text)
            else:
                texts.append(quote(content))
        self.lines.append("INSERT INTO %s (%s) VALUES (%s);"
                          % (self.database.table(table), ", ".join(names), ", ".join(texts)))
        # LAST_INSERT_ID() does not show a number that the statement itself gives
        given = columns.get("ID")
        self.lines.append("SET @v%d = %s;" % (len(self.names), "LAST_INSERT_ID()" if given is None else int(given)))
        self.names.append(name)
        return Ref("@v%d" % (len(self.names) - 1))

    def run(self):
        self.lines.append("COMMIT;")
        self.lines += ["SELECT %d, @v%d;" % (i, i) for i in range(len(self.names))]
        rows = self.database.run("\n".join(self.lines))
        if len(rows) != len(self.names):
            raise SimError("The fixture rows were not all made.")
        return {self.names[int(i)]: int(row_id) for i, row_id in rows}


class Ref:
    def __init__(self, text):
        self.text = text


NOW = Ref("NOW()")


def known(row_id):
    return Ref(str(int(row_id)))


def create_setup(database, run_label):
    """The rows that all cases of one run share. Gives a map from a name to a row id."""
    script = Script(database)
    institution = script.insert("institution", "INSTITUTION", NAME=INSTITUTION_NAME, CODE=run_label,
                                RETIRED=False, INACTIVE=False, CREATEDAT=NOW)
    department = script.insert("department", "DEPARTMENT", DTYPE="Department", NAME=DEPARTMENT_NAME, CODE=run_label,
                               DEPARTMENTTYPE="Lab", RETIRED=False, INACTIVE=False, ACTIVE=True, CREATEDAT=NOW,
                               INSTITUTION_ID=institution)
    report_format = script.insert("reportFormat", "CATEGORY", DTYPE="ReportFormat", NAME=PREFIX + "Report Format",
                                  RETIRED=False, CREATEDAT=NOW)
    specimen = script.insert("specimen", "CATEGORY", DTYPE="Sample", NAME=PREFIX + "Serum", RETIRED=False,
                             CREATEDAT=NOW)
    machines, investigations = {}, {}
    for key, entry in CATALOGUE.items():
        machine_name = entry["machine"]
        if machine_name and machine_name not in machines:
            machine = script.insert("machine:" + machine_name, "CATEGORY", DTYPE="Machine", NAME=machine_name,
                                    RETIRED=False, CREATEDAT=NOW)
            script.insert("departmentMachine:" + machine_name, "DEPARTMENTMACHINE", NAME=PREFIX + machine_name,
                          DEPARTMENT_ID=department, MACHINE_ID=machine, RETIRED=False, ACTIVE=True, CREATEDAT=NOW)
            machines[machine_name] = machine
        machine = machines.get(machine_name)
        investigation = script.insert(
            "investigation:" + key, "ITEM", DTYPE="Investigation", NAME=PREFIX + key, CODE=PREFIX + key,
            ITEMTYPE="Investigation", RETIRED=False, INACTIVE=False, CONSUMPTIONALLOWED=True, CREATEDAT=NOW,
            HASMORETHANONECOMPONANT=bool(entry.get("moreThanOneComponent")), MACHINE_ID=machine, SAMPLE_ID=specimen,
            REPORTFORMAT_ID=report_format, INSTITUTION_ID=institution, DEPARTMENT_ID=department,
            REPORTEDAS_ID=investigations.get(entry.get("reportedAs")))
        investigations[key] = investigation
        components = {}
        for order, item in enumerate(entry["items"]):
            component = item["component"]
            if component not in components:
                components[component] = script.insert(
                    "component:%s:%s" % (key, component), "ITEM", DTYPE="Item", NAME=PREFIX + key + " " + component,
                    ITEMTYPE="SampleComponent", PARENTITEM_ID=investigation, RETIRED=False, INACTIVE=False,
                    CONSUMPTIONALLOWED=True, CREATEDAT=NOW)
            test = None
            if item["test"]:
                test = script.insert("test", "ITEM", DTYPE="Item", NAME=PREFIX + item["test"], CODE=item["test"],
                                     ITEMTYPE="AnalyzerTest", RETIRED=False, INACTIVE=False, CONSUMPTIONALLOWED=True,
                                     CREATEDAT=NOW)
            script.insert("item", "REPORTITEM", DTYPE="InvestigationItem", NAME=item["name"], ORDERNO=order,
                          RETIRED=False, CREATEDAT=NOW, ITEM_ID=investigation, IXITEMTYPE=item["type"],
                          IXITEMVALUETYPE=item["valueType"], TEST_ID=test, RESULTCODE=item["resultCode"],
                          VALUECODESYSTEM=item["system"], VALUECODE=item["valueCode"], MACHINE_ID=machine,
                          SAMPLE_ID=specimen, SAMPLECOMPONENT_ID=components[component],
                          RITOP=float(order + 1), RILEFT=1.0, ALLOWTOEXPORTCHART=False, AUTOMATED=False)
        for child in entry.get("children", ()):
            script.insert("child", "ITEMFORITEM", PARENTITEM_ID=investigation, CHILDITEM_ID=investigations[child],
                          RETIRED=False, CREATEDAT=NOW)
    return script.run()


def machine_of(key):
    entry = CATALOGUE[key]
    for child in entry.get("children", ()):
        return machine_of(child)
    return entry["machine"]


def _component_key(sample_key):
    """'two-time-points/Fasting' is the sample of one time point. Gives (catalogue key, component names)."""
    key, _, component = sample_key.partition("/")
    entry = CATALOGUE[key]
    source = key
    if entry.get("reportedAs"):
        source = entry["reportedAs"]
    elif entry.get("children"):
        source = entry["children"][0]
    names = [component] if component else sorted({item["component"] for item in CATALOGUE[source]["items"]})
    return key, source, names


def create_bill(database, setup, run_label, samples, patient_name="Patient", waiting_for_dimension=False,
                first_sample_number=None):
    """One patient with one bill. samples: sample name -> investigations on that sample.

    Two samples with the same investigation share one patient investigation (time points).
    Gives for each sample name the row ids.
    """
    script = Script(database)
    person = script.insert("person", "PERSON", NAME=PREFIX + patient_name, TITLE="Mr", SEX="Male",
                           DOB="1980-01-01 00:00:00", ADDRESS="TEST ADDRESS", PHONE="0000000000",
                           DESCRIPTION=run_label, RETIRED=False, CREATEDAT=NOW)
    patient = script.insert("patient", "PATIENT", PERSON_ID=person, PHN=PREFIX + "PHN", RETIRED=False, CREATEDAT=NOW)
    bill = script.insert("bill", "BILL", DTYPE="BilledBill", PATIENT_ID=patient, DEPTID="MWSIM/LAB/000123",
                         INSID="MWSIM/000123", COMMENTS=run_label, CREATEDAT=BILL_DATE, BILLDATE=BILL_DATE[:10],
                         BILLTIME=BILL_DATE, RETIRED=False, CANCELLED=False, REFUNDED=False, STATUS=SAMPLE_ACCEPTED,
                         INSTITUTION_ID=known(setup["institution"]), DEPARTMENT_ID=known(setup["department"]))
    patient_investigations = {}
    for sample_name, sample_keys in samples.items():
        components = []
        for sample_key in sample_keys:
            key, source, names = _component_key(sample_key)
            if key not in patient_investigations:
                investigation = known(setup["investigation:" + key])
                bill_item = script.insert("billItem", "BILLITEM", BILL_ID=bill, ITEM_ID=investigation, QTY=1.0,
                                          RETIRED=False, REFUNDED=False, CREATEDAT=BILL_DATE)
                patient_investigations[key] = script.insert(
                    "patientInvestigation:" + key, "PATIENTINVESTIGATION", PATIENT_ID=patient, BILLITEM_ID=bill_item,
                    INVESTIGATION_ID=investigation, RETIRED=False, CANCELLED=False, STATUS=SAMPLE_ACCEPTED,
                    CREATEDAT=BILL_DATE)
            for name in names:
                components.append((patient_investigations[key], known(setup["component:%s:%s" % (source, name)])))
        # The application copies the component of the first report item to the sample.
        machine = machine_of(sample_keys[0].partition("/")[0])
        sample = script.insert(
            "sample:" + sample_name, "PATIENTSAMPLE", ID=first_sample_number, PATIENT_ID=patient, BILL_ID=bill,
            PATIENTINVESTIGATION_ID=components[0][0], INVESTIGATIONCOMPONANT_ID=components[0][1],
            MACHINE_ID=known(setup["machine:" + machine]), SAMPLE_ID=known(setup["specimen"]), RETIRED=False,
            CANCELLED=False, SAMPLEREJECTED=False, SEPARATED=False, SAMPLECOLLECTED=True,
            READYTOSENTTOANALYZER=bool(waiting_for_dimension), SENTTOANALYZER=False, RECEIVEDFROMANALYZER=False,
            SAMPLEREQUESTTYPE="A" if waiting_for_dimension else None, STATUS=SAMPLE_ACCEPTED, CREATEDAT=BILL_DATE)
        for patient_investigation, component in components:
            script.insert("sampleComponent", "PATIENTSAMPLECOMPONANT", PATIENTSAMPLE_ID=sample, PATIENT_ID=patient,
                          BILL_ID=bill, PATIENTINVESTIGATION_ID=patient_investigation,
                          INVESTIGATIONCOMPONANT_ID=component, RETIRED=False, SEPARATED=False, CANCELLED=False,
                          CREATEDAT=BILL_DATE)
    ids = script.run()
    return {name: {"sample": ids["sample:" + name], "bill": ids["bill"], "patient": ids["patient"],
                   "investigations": sorted({ids["patientInvestigation:" + _component_key(key)[0]] for key in keys})}
            for name, keys in samples.items()}


def _copy(database, table, changes, where):
    """INSERT of a copy of rows. changes: column -> SQL text."""
    columns = [row[0] for row in database.run(
        "SELECT COLUMN_NAME FROM information_schema.columns WHERE table_schema = DATABASE() "
        "AND BINARY table_name = '%s' AND COLUMN_NAME <> 'ID' ORDER BY ORDINAL_POSITION;" % table.strip("`"))]
    unknown = set(changes) - set(columns)
    if unknown:
        raise SimError("The table %s has no column %s." % (table, ", ".join(sorted(unknown))))
    return "INSERT INTO %s (%s) SELECT %s FROM %s WHERE %s;" % (
        table, ", ".join("`%s`" % name for name in columns),
        ", ".join(changes.get(name, "`%s`" % name) for name in columns), table, where)


def approve_reports(database, made, login):
    """Approves the reports of a case, with the columns that PatientReportController.approvePatientReport sets.

    The server keeps the rows that it has read in memory, so it does not see an UPDATE from here. So the patient
    investigation and its reports are replaced by approved copies with new numbers, which the server must read. The
    sample keeps its number, so the analyzer message stays the same. The old rows are retired and no longer part of
    the sample. A report with no data entry is saved first, as the page demands (savePatientReport).
    """
    table = database.table
    old_ids = sorted({i for rows in made.values() for i in rows["investigations"]})
    user, department, institution = (str(int(login[key])) for key in ("user", "department", "institution"))
    lines = ["START TRANSACTION;"]
    for old in old_ids:
        reports = [(int(i), entered == "1") for i, entered in database.run(
            "SELECT ID, COALESCE(DATAENTERED+0, 0) FROM %s WHERE PATIENTINVESTIGATION_ID = %d ORDER BY ID;"
            % (table("PATIENTREPORT"), old))]
        if not reports:
            continue
        approval = {"APPROVED": "1", "APPROVEAT": "NOW()", "APPROVEUSER_ID": user, "APPROVEDEPARTMENT_ID": department}
        entry = {"DATAENTERED": "1", "DATAENTRYAT": "NOW()", "DATAENTRYUSER_ID": user, "DATAENTRYDEPARTMENT_ID": department}
        save_first = not all(entered for _, entered in reports)
        lines.append(_copy(database, table("PATIENTINVESTIGATION"),
                           dict(entry if save_first else {}, STATUS=str(REPORT_APPROVED), **approval), "ID = %d" % old))
        lines.append("SET @investigation = LAST_INSERT_ID();")
        lines.append("SELECT %d, @investigation;" % old)
        for report, entered in reports:
            changes = dict(approval, PATIENTINVESTIGATION_ID="@investigation", APPROVEINSTITUTION_ID=institution,
                           PRINTED="0", PRINTINGAT="NULL", PRINTINGUSER_ID="NULL")
            if not entered:
                changes.update(entry, DATAENTRYINSTITUTION_ID=institution)
            lines.append(_copy(database, table("PATIENTREPORT"), changes, "ID = %d" % report))
            lines.append("SET @report = LAST_INSERT_ID();")
            lines.append(_copy(database, table("PATIENTREPORTITEMVALUE"), {"PATIENTREPORT_ID": "@report"},
                               "PATIENTREPORT_ID = %d ORDER BY ID" % report))
        components = "PATIENTINVESTIGATION_ID = %d AND PATIENTSAMPLE_ID IS NOT NULL" % old
        lines.append(_copy(database, table("PATIENTSAMPLECOMPONANT"), {"PATIENTINVESTIGATION_ID": "@investigation"},
                           components + " ORDER BY ID"))
        # The copies have another investigation number, so these lines change the old rows only.
        lines.append("UPDATE %s SET PATIENTSAMPLE_ID = NULL, RETIRED = 1 WHERE %s;"
                     % (table("PATIENTSAMPLECOMPONANT"), components))
        lines.append("UPDATE %s SET PATIENTINVESTIGATION_ID = @investigation WHERE PATIENTINVESTIGATION_ID = %d;"
                     % (table("PATIENTSAMPLE"), old))
        lines.append("UPDATE %s SET RETIRED = 1 WHERE PATIENTINVESTIGATION_ID = %d;" % (table("PATIENTREPORT"), old))
        lines.append("UPDATE %s SET RETIRED = 1 WHERE ID = %d;" % (table("PATIENTINVESTIGATION"), old))
    lines.append("COMMIT;")
    new_ids = {int(old): int(new) for old, new in database.run("\n".join(lines))}
    if not new_ids:
        raise SimError("There is no report to approve.")
    for rows in made.values():
        rows["investigations"] = sorted(new_ids.get(i, i) for i in rows["investigations"])


def stop_waiting(database, sample):
    database.run("UPDATE %s SET READYTOSENTTOANALYZER = 0 WHERE ID = %d;"
                 % (database.table("PATIENTSAMPLE"), sample["sample"]))


def check_reserved_numbers(database):
    """Number 0 is reserved for the cases. No sample may have it."""
    count = database.one("SELECT COUNT(*) FROM %s WHERE ID = 0 OR SAMPLEID = 0;" % database.table("PATIENTSAMPLE"))
    if count != "0":
        raise SimError("The database has a sample with number 0. Stopped.")


def first_sample_number(database):
    """The first sample gets a high number, also in a new database, and the database counts on from there."""
    highest = int(database.one("SELECT COALESCE(MAX(ID), 0) FROM %s;" % database.table("PATIENTSAMPLE")))
    return LOWEST_SAMPLE_NUMBER if highest < LOWEST_SAMPLE_NUMBER else None


def absent_sample_number(database):
    """A number that no sample has, far above the numbers in use."""
    table = database.table("PATIENTSAMPLE")
    highest = int(database.one("SELECT GREATEST(COALESCE(MAX(ID), 0), COALESCE(MAX(SAMPLEID), 0)) FROM %s;" % table))
    number = highest + 700000001
    if number >= 10 ** 15:
        raise SimError("The sample numbers of this database are too high for this tool.")
    count = database.one("SELECT COUNT(*) FROM %s WHERE ID = %d OR SAMPLEID = %d;" % (table, number, number))
    if count != "0":
        raise SimError("No free sample number was found. Stopped.")
    return number


def check_no_waiting_sample(database):
    """The Dimension poll takes the next waiting sample of the database. It must not be a row of someone else."""
    count = database.one(
        "SELECT COUNT(*) FROM %s s JOIN %s m ON m.ID = s.MACHINE_ID WHERE s.READYTOSENTTOANALYZER = 1 "
        "AND s.SENTTOANALYZER = 0 AND LOWER(m.NAME) LIKE '%%dimension%%';"
        % (database.table("PATIENTSAMPLE"), database.table("CATEGORY")))
    if count != "0":
        raise SimError("The database has %s samples that wait for a Dimension. The poll cases would change one. "
                       "Stopped." % count)
