"""Finds a write to a row that does not belong to the case."""

TABLES = ("BILL", "PATIENTSAMPLE", "PATIENTSAMPLECOMPONANT", "PATIENTINVESTIGATION", "PATIENTREPORT",
          "PATIENTREPORTITEMVALUE")
# The column that says to which row above it a row belongs
PARENT = {"PATIENTSAMPLE": "BILL_ID", "PATIENTSAMPLECOMPONANT": "PATIENTSAMPLE_ID",
          "PATIENTREPORT": "PATIENTINVESTIGATION_ID", "PATIENTREPORTITEMVALUE": "PATIENTREPORT_ID"}
WHOLE_TABLE = 50000  # rows


def _owned(table, row_id, parent, rows, owned):
    if table == "BILL":
        return row_id in owned["bills"]
    if table == "PATIENTSAMPLE":
        return row_id in owned["samples"]
    if table == "PATIENTSAMPLECOMPONANT":
        return parent in owned["samples"]
    if table == "PATIENTINVESTIGATION":
        return row_id in owned["investigations"]
    if table == "PATIENTREPORT":
        return parent in owned["investigations"]
    report = rows["PATIENTREPORT"].get(parent)
    return report is not None and report[0] in owned["investigations"]


def changes(before, after, owned):
    """Gives "none", or for each table the number of new, changed and deleted rows that the case does not own.

    before and after: table -> row id -> (id of the parent row, hash of all columns).
    A row that moves out of the case or into it counts as changed.
    """
    result = {}
    for table in TABLES:
        old, new, found = before[table], after[table], {}
        for row_id in sorted(set(old) | set(new)):
            if old.get(row_id) == new.get(row_id):
                continue
            sides = [(old, before), (new, after)]
            if all(row_id not in rows or _owned(table, row_id, rows[row_id][0], whole, owned) for rows, whole in sides):
                continue
            kind = "new" if row_id not in old else "deleted" if row_id not in new else "changed"
            found[kind] = found.get(kind, 0) + 1
        if found:
            result[table] = found
    return result or "none"


class Watch:
    """Reads one hash for each row. A very large table is read from the first row of this tool on."""

    def __init__(self, database):
        self.database = database
        self.partly = []
        parts = []
        for table in TABLES:
            first = 0
            if int(database.one("SELECT COUNT(*) FROM %s;" % database.table(table))) > WHOLE_TABLE:
                first = self._first_own_row(table)
                self.partly.append(table)
            columns = [row[0] for row in database.run(
                "SELECT COLUMN_NAME FROM information_schema.columns WHERE table_schema = DATABASE() "
                "AND BINARY table_name = '%s' ORDER BY ORDINAL_POSITION;" % database.table(table).strip("`"))]
            content = ", ".join("IF(`%s` IS NULL, 'N', CONCAT('V', `%s`))" % (name, name) for name in columns)
            parts.append("SELECT '%s', ID, %s, MD5(CONCAT_WS(CHAR(31), %s)) FROM %s WHERE ID >= %d;"
                         % (table, PARENT.get(table, "NULL"), content, database.table(table), first))
        # One transaction, so that all tables show the same moment
        self.sql = "START TRANSACTION WITH CONSISTENT SNAPSHOT;\n%s\nCOMMIT;" % "\n".join(parts)

    def _first_own_row(self, table):
        name = self.database.table
        bills = "SELECT ID FROM %s WHERE COMMENTS LIKE 'MWSIM-%%'" % name("BILL")
        investigations = ("SELECT p.ID FROM %s p JOIN %s i ON i.ID = p.BILLITEM_ID WHERE i.BILL_ID IN (%s)"
                          % (name("PATIENTINVESTIGATION"), name("BILLITEM"), bills))
        reports = "SELECT ID FROM %s WHERE PATIENTINVESTIGATION_ID IN (%s)" % (name("PATIENTREPORT"), investigations)
        column, source = {
            "BILL": ("ID", bills), "PATIENTSAMPLE": ("BILL_ID", bills), "PATIENTSAMPLECOMPONANT": ("BILL_ID", bills),
            "PATIENTINVESTIGATION": ("ID", investigations), "PATIENTREPORT": ("ID", reports),
            "PATIENTREPORTITEMVALUE": ("PATIENTREPORT_ID", reports)}[table]
        return int(self.database.one("SELECT COALESCE(MIN(t.ID), (SELECT MAX(ID) FROM %s) + 1) FROM %s t WHERE t.%s IN (%s);"
                                     % (name(table), name(table), column, source)))

    def read(self):
        rows = {table: {} for table in TABLES}
        for table, row_id, parent, content in self.database.run(self.sql):
            rows[table][int(row_id)] = (None if parent == "NULL" else int(parent), content)
        return rows
