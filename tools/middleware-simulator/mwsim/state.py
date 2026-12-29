"""Reads what a call left in the database: statuses, reports and report values."""

STATUS_NAMES = (
    "ORDERED", "SAMPLE_GENERATED", "SAMPLE_COLLECTED", "SAMPLE_SENT", "SAMPLE_ACCEPTED", "SAMPLE_REJECTED",
    "SAMPLE_REVERTED", "SAMPLE_RESENT", "SAMPLE_RECOLLECTED", "SAMPLE_INTERFACED", "SAMPLE_APPROVED",
    "SAMPLE_REPEATED", "SAMPLE_APPROVED_AND_REPEATED", "REPORT_PRINTED", "REPORT_DISTRIBUTED",
    "REPORT_REACHED_COLLECTING_CENTRE", "REPORT_HANDED_OVER", "REPORT_CREATED", "REPORT_APPROVED")


def status_name(number):
    if number is None:
        return None
    number = int(number)
    return "%d %s" % (number, STATUS_NAMES[number]) if number < len(STATUS_NAMES) else str(number)


def _boolean(number):
    return None if number is None else bool(int(number))


def _is_set(column):
    return "IF(%s IS NULL, NULL, 'set')" % column


def _hash(column):
    return "SHA2(CONVERT(%s USING utf8mb4), 256)" % column


class Names:
    """Gives a name in place of a row id. An id that the run does not know is shown as such."""

    def __init__(self, setup, login):
        self.users = {login["user"]: "{{loginUser}}"}
        self.departments = {login["department"]: "{{loginDepartment}}", setup["department"]: "fixture department"}
        self.institutions = {login["institution"]: "{{loginInstitution}}", setup["institution"]: "fixture institution"}
        self.machines = {row_id: name[len("machine:"):] for name, row_id in setup.items()
                         if name.startswith("machine:")}
        self.department_machines = {row_id: name[len("departmentMachine:"):] for name, row_id in setup.items()
                                    if name.startswith("departmentMachine:")}

    @staticmethod
    def of(group, row_id):
        return None if row_id is None else group.get(int(row_id), "a row that is not of this run")


def read(database, names, sample):
    table = database.table
    listed = ", ".join(str(i) for i in sample["investigations"])
    head = database.json_rows(
        "SELECT JSON_OBJECT('status', STATUS, 'ready', READYTOSENTTOANALYZER+0, 'sent', SENTTOANALYZER+0, "
        "'received', RECEIVEDFROMANALYZER+0, 'bill', (SELECT STATUS FROM %s WHERE ID = %d)) FROM %s WHERE ID = %d;"
        % (table("BILL"), sample["bill"], table("PATIENTSAMPLE"), sample["sample"]))[0]
    investigations = database.json_rows(
        "SELECT JSON_OBJECT('id', p.ID, 'name', i.NAME, 'status', p.STATUS, 'performed', p.PERFORMED+0, "
        "'performedAt', %s, 'performedUser', p.PERFORMEDUSER_ID, 'dataEntered', p.DATAENTERED+0, 'approved', p.APPROVED+0, "
        "'approvedAt', %s, 'approvedUser', p.APPROVEUSER_ID, 'approvedDepartment', p.APPROVEDEPARTMENT_ID, "
        "'retired', p.RETIRED+0, 'cancelled', p.CANCELLED+0) "
        "FROM %s p JOIN %s i ON i.ID = p.INVESTIGATION_ID WHERE p.ID IN (%s) ORDER BY p.ID;"
        % (_is_set("p.PERFORMEDAT"), _is_set("p.APPROVEAT"), table("PATIENTINVESTIGATION"), table("ITEM"), listed))
    reports = database.json_rows(
        "SELECT JSON_OBJECT('id', r.ID, 'pi', r.PATIENTINVESTIGATION_ID, 'format', i.NAME, 'type', r.REPORTTYPE, "
        "'reportFormat', (SELECT NAME FROM %s c WHERE c.ID = r.REPORTFORMAT_ID), 'createdAt', %s, "
        "'creater', r.CREATER_ID, 'dataEntered', r.DATAENTERED+0, 'dataEntryAt', %s, 'dataEntryUser', r.DATAENTRYUSER_ID, "
        "'dataEntryDepartment', r.DATAENTRYDEPARTMENT_ID, 'dataEntryInstitution', r.DATAENTRYINSTITUTION_ID, "
        "'dataEntryComments', r.DATAENTRYCOMMENTS, 'approved', r.APPROVED+0, 'approvedAt', %s, "
        "'approvedUser', r.APPROVEUSER_ID, 'approvedDepartment', r.APPROVEDEPARTMENT_ID, "
        "'approvedInstitution', r.APPROVEINSTITUTION_ID, 'retired', r.RETIRED+0, 'cancelled', r.CANCELLED+0, "
        "'automated', r.AUTOMATED+0, 'automatedAt', %s, 'automatedUser', r.AUTOMATEDUSER_ID, "
        "'automatedAnalyzer', r.AUTOMATEDANALYZER_ID, "
        "'automatedDepartmentAnalyzer', r.AUTOMATEDDEPARTMENTANALYZER_ID, 'automatedDepartment', r.AUTOMATEDDEPARTMENT_ID, "
        "'automatedInstitution', r.AUTOMATEDINSTITUTION_ID, 'status', r.STATUS, 'sampleIds', r.SAMPLEIDS, "
        "'patientName', r.PATIENTNAME, 'patientAge', r.PATIENTAGE, 'patientGender', r.PATIENTGENDER) "
        "FROM %s r LEFT JOIN %s i ON i.ID = r.ITEM_ID WHERE r.PATIENTINVESTIGATION_ID IN (%s) ORDER BY r.ID;"
        % (table("CATEGORY"), _is_set("r.CREATEDAT"), _is_set("r.DATAENTRYAT"), _is_set("r.APPROVEAT"), _is_set("r.AUTOMATEDAT"),
           table("PATIENTREPORT"), table("ITEM"), listed))
    values = database.json_rows(
        "SELECT JSON_OBJECT('report', v.PATIENTREPORT_ID, 'item', i.NAME, 'str', v.STRVALUE, 'double', v.DOUBLEVALUE, "
        "'lobLength', CHAR_LENGTH(v.LOBVALUE), 'lobHash', %s, 'imageLength', LENGTH(v.BAIMAGE), "
        "'imageHash', SHA2(v.BAIMAGE, 256), 'fileType', v.FILETYPE, 'fileName', v.FILENAME, 'retired', v.RETIRED+0) "
        "FROM %s v JOIN %s r ON r.ID = v.PATIENTREPORT_ID LEFT JOIN %s i ON i.ID = v.INVESTIGATIONITEM_ID "
        "WHERE r.PATIENTINVESTIGATION_ID IN (%s) ORDER BY v.PATIENTREPORT_ID, i.ID, v.ID;"
        % (_hash("v.LOBVALUE"), table("PATIENTREPORTITEMVALUE"), table("PATIENTREPORT"), table("REPORTITEM"), listed))
    components = database.json_rows(
        "SELECT JSON_OBJECT('investigation', i.NAME, 'component', c.NAME, 'retired', s.RETIRED+0, "
        "'cancelled', s.CANCELLED+0, 'separated', s.SEPARATED+0) FROM %s s "
        "LEFT JOIN %s p ON p.ID = s.PATIENTINVESTIGATION_ID LEFT JOIN %s i ON i.ID = p.INVESTIGATION_ID "
        "LEFT JOIN %s c ON c.ID = s.INVESTIGATIONCOMPONANT_ID WHERE s.PATIENTSAMPLE_ID = %d ORDER BY s.ID;"
        % (table("PATIENTSAMPLECOMPONANT"), table("PATIENTINVESTIGATION"), table("ITEM"), table("ITEM"), sample["sample"]))
    return shape(names, sample, head, investigations, reports, values, components)


def shape(names, sample, head, investigations, reports, values, components):
    """Puts the rows in the form of the baseline."""
    by_report = {}
    for row in values:
        entry = {"item": row["item"], "strValue": row["str"], "doubleValue": row["double"],
                 "retired": _boolean(row["retired"])}
        if row["lobLength"] is not None:
            entry["lobValue"] = "length %d, sha256 %s" % (row["lobLength"], row["lobHash"])
        if row["imageLength"] is not None:
            entry["baImage"] = "length %d, sha256 %s" % (row["imageLength"], row["imageHash"])
        for key in ("fileType", "fileName"):
            if row[key] is not None:
                entry[key] = row[key]
        by_report.setdefault(row["report"], []).append(entry)
    by_investigation = {}
    for row in reports:
        by_investigation.setdefault(row["pi"], []).append({
            "format": row["format"], "reportType": row["type"], "reportFormat": row["reportFormat"],
            "patient": {"name": row["patientName"], "age": row["patientAge"], "gender": row["patientGender"]},
            "createdAt": row["createdAt"], "creater": names.of(names.users, row["creater"]),
            "dataEntry": {
                "entered": _boolean(row["dataEntered"]), "at": row["dataEntryAt"],
                "user": names.of(names.users, row["dataEntryUser"]),
                "department": names.of(names.departments, row["dataEntryDepartment"]),
                "institution": names.of(names.institutions, row["dataEntryInstitution"]),
                "comments": row["dataEntryComments"]},
            "automated": {
                "automated": _boolean(row["automated"]), "at": row["automatedAt"],
                "user": names.of(names.users, row["automatedUser"]),
                "analyzer": names.of(names.machines, row["automatedAnalyzer"]),
                "departmentAnalyzer": names.of(names.department_machines, row["automatedDepartmentAnalyzer"]),
                "department": names.of(names.departments, row["automatedDepartment"]),
                "institution": names.of(names.institutions, row["automatedInstitution"])},
            "approved": _boolean(row["approved"]),
            "approval": {
                "at": row["approvedAt"], "user": names.of(names.users, row["approvedUser"]),
                "department": names.of(names.departments, row["approvedDepartment"]),
                "institution": names.of(names.institutions, row["approvedInstitution"])},
            "retired": _boolean(row["retired"]), "cancelled": _boolean(row["cancelled"]),
            "status": status_name(row["status"]), "sampleIds": row["sampleIds"],
            "values": by_report.get(row["id"], [])})
    return {
        "sample": {"status": status_name(head["status"]), "readyToSendToAnalyzer": _boolean(head["ready"]),
                   "sentToAnalyzer": _boolean(head["sent"]), "receivedFromAnalyzer": _boolean(head["received"])},
        "sampleComponents": [
            {"investigation": row["investigation"], "component": row["component"], "retired": _boolean(row["retired"]),
             "cancelled": _boolean(row["cancelled"]), "separated": _boolean(row["separated"])} for row in components],
        "bill": {"status": status_name(head["bill"])},
        "investigations": [
            {"name": row["name"], "status": status_name(row["status"]), "performed": _boolean(row["performed"]),
             "performedAt": row["performedAt"], "performedUser": names.of(names.users, row["performedUser"]),
             "dataEntered": _boolean(row["dataEntered"]), "approved": _boolean(row["approved"]),
             "approval": {"at": row["approvedAt"], "user": names.of(names.users, row["approvedUser"]),
                          "department": names.of(names.departments, row["approvedDepartment"])},
             "retired": _boolean(row["retired"]), "cancelled": _boolean(row["cancelled"]),
             "reportCount": len(by_investigation.get(row["id"], [])),
             "reports": by_investigation.get(row["id"], [])}
            for row in investigations]}

