"""Make a test backup of a local HMIS database: configuration and catalogue data only.

Flow: dump the wanted rows -> load them into a temporary schema -> remove other people,
dangling references and secrets -> dump that schema -> load the file again to check it.
The source schema is only read. The password comes from MYSQL_PWD.
"""
import argparse
import datetime
import gzip
import os
import shutil
import socket
import subprocess
import sys

# Tables copied in full. A table that is in no list gets its structure only.
FULL = set("""
agentsfees allowedpaymentmethod appointmentscheduledateoverride appointmentscheduleinstance
appointmentscheduletemplate area category categoryitem componentasignment databasemigration
defaultservicedepartment denomination department departmentmachine designcomponent
designcomponentassignment designcomponentchoice documenttemplate fee feevalue hrmvariables
inpatientpackage inpatientpackageitem institution investigationcomponent investigationitemvalue
investigationreportitemvalue investigationvalidatercomponent investigationvalidator
issueratemargins item itembatch itemforitem itemmapping itempackage itemscategories
itemsdistributors ixcal mapping medicalpackageitem packageitem payeetaxrange paymentscheme
paysheetcomponent price pricematrix processdefinition processstepactiondefinition
processstepdefinition reportitem reporttemplate restrictedpaymentmethod roomfacilitycharge
roomfacilitytimeditem roster route salarycycle scheduledprocessconfiguration sequence sex shift
shiftstaffrequirement templatecomponent virtualproductingredient vtmsvmps webcontent weblanguage
webtemplate webtheme webuserrole webuserroleprivilege
""".split())

# Tables copied in part. {u}=user ids, {p}=person ids, {s}=staff ids, {r}=role ids.
PARTIAL = {
    "webuser": "ID IN ({u})",
    "person": "ID IN ({p})",
    "staff": "ID IN ({s})",
    "stock": "STAFF_ID IS NULL",
    "configoption": "WEBUSER_ID IS NULL OR WEBUSER_ID IN ({u})",
    "userpreference": "WEBUSER_ID IS NULL OR WEBUSER_ID IN ({u})",
    "webuserprivilege": "WEBUSER_ID IN ({u}) OR (WEBUSER_ID IS NULL AND WEBUSERROLE_ID IS NOT NULL)",
    "webuserdepartment": "WEBUSER_ID IN ({u})",
    "webuserpaymentscheme": "WEBUSER_ID IN ({u})",
    "webuserroute": "WEBUSER_ID IN ({u})",
    "webuserroleuser": "WEBUSER_ID IN ({u})",
    "webuserdashboard": "WEBUSER_ID IN ({u})",
    "webuserdefaultloginpage": "WEBUSER_ID IN ({u})",
    "userfavoritereport": "WEBUSER_ID IN ({u})",
    "usericon": "WEBUSER_ID IN ({u}) OR (WEBUSER_ID IS NULL)",
    "triggersubscription": "WEBUSER_ID IN ({u})",
}

SECRET_KEYS = r"(- Username|- Password|Email Gateway - URL|API Key|GitHub Token|Client ID|Client Secret)$"
SECRET_COLUMNS = r"(PASSWORD$|SENDINGUSERNAME$|^SMSUSERNAME$|^ENCRPTIONKEY$|APIKEY$)"

p = argparse.ArgumentParser(description=__doc__)
p.add_argument("--db", required=True, help="local source schema")
p.add_argument("--user", required=True, help="HMIS web user to keep")
p.add_argument("--mysql-user", required=True)
p.add_argument("--out", default=os.path.expanduser("~/hmis-metadata-backups"))
a = p.parse_args()

if not os.environ.get("MYSQL_PWD"):
    sys.exit("MYSQL_PWD is not set (use cred-run.sh)")
for name in (a.db, a.user):
    if not name.replace("_", "").replace(".", "").isalnum():
        sys.exit("letters, digits, _ and . only: " + name)

CONN = ["-h127.0.0.1", "-P3306", "-u" + a.mysql_user, "--default-character-set=utf8mb4"]
DUMP = ["mysqldump"] + CONN + ["--single-transaction", "--set-gtid-purged=OFF",
                               "--no-tablespaces", "--hex-blob"]


def sql(query, db=None):
    cmd = ["mysql"] + CONN + ["-N", "-B"] + ([db] if db else [])
    r = subprocess.run(cmd, input=query.encode("utf-8"), capture_output=True)
    if r.returncode:
        sys.exit(r.stderr.decode(errors="replace"))
    return [line.split("\t") for line in r.stdout.decode("utf-8").splitlines()]


def dump(args, out):
    out.flush()
    if subprocess.run(DUMP + args, stdout=out).returncode:
        sys.exit("mysqldump failed")


def load(path, db, opener=open):
    proc = subprocess.Popen(["mysql"] + CONN + [db], stdin=subprocess.PIPE)
    with opener(path, "rb") as f:
        shutil.copyfileobj(f, proc.stdin)
    proc.stdin.close()
    if proc.wait():
        sys.exit("load failed: " + path)


# A tunnel on 127.0.0.1 reports the remote host name: refuse it.
server = sql("SELECT @@hostname")[0][0]
if server.lower() != socket.gethostname().lower():
    sys.exit("server %s is not this machine: refused" % server)

users = sql("SELECT ID, IFNULL(WEBUSERPERSON_ID,0), IFNULL(STAFF_ID,0), IFNULL(ROLE_ID,0) "
            "FROM webuser WHERE LOWER(NAME)=LOWER('%s') AND RETIRED=0" % a.user, a.db)
if not users:
    sys.exit("no active web user %s in %s" % (a.user, a.db))
ids = lambda values: ",".join(sorted(set(values) - {"0"})) or "0"
u = ids(r[0] for r in users)
s = ids(r[2] for r in users)
staff_persons = [r[0] for r in sql("SELECT IFNULL(PERSON_ID,0) FROM staff WHERE ID IN (%s)" % s, a.db)]
keys = {"u": u, "s": s, "p": ids([r[1] for r in users] + staff_persons)}

tables = [r[0] for r in sql("SHOW FULL TABLES WHERE Table_type='BASE TABLE'", a.db)]
scratch_tables = [t for t in tables if t.startswith("_")]  # ad hoc fix backups
tables = [t for t in tables if t not in scratch_tables]
full = [t for t in tables if t.lower() in FULL]
partial = [t for t in tables if t.lower() in PARTIAL]

os.makedirs(a.out, exist_ok=True)
stamp = datetime.datetime.now().strftime("%Y%m%d-%H%M")
base = os.path.join(a.out, "%s-metadata-%s" % (a.db, stamp)).replace("\\", "/")
raw, clean, final = base + ".raw.sql", base + ".sql", base + ".sql.gz"
tmp = "zz_metabk_%d" % os.getpid()

sql("CREATE DATABASE %s" % tmp)
try:
    with open(raw, "wb") as out:
        dump(["--no-data"] + ["--ignore-table=%s.%s" % (a.db, t) for t in scratch_tables] + [a.db], out)
        dump(["--no-create-info", "--skip-triggers", a.db] + full, out)
        for t in partial:
            dump(["--no-create-info", "--skip-triggers",
                  "--where=" + PARTIAL[t.lower()].format(**keys), a.db, t], out)
    load(raw, tmp)
    os.remove(raw)

    filled = set(full + partial)
    fks = sql("SELECT TABLE_NAME, COLUMN_NAME, REFERENCED_TABLE_NAME, REFERENCED_COLUMN_NAME "
              "FROM information_schema.KEY_COLUMN_USAGE "
              "WHERE TABLE_SCHEMA='%s' AND REFERENCED_TABLE_NAME IS NOT NULL" % tmp)
    fix = ["SET FOREIGN_KEY_CHECKS=0;"]
    for t, c, rt, rc in fks:
        if t in filled:
            fix.append("UPDATE `%s` x LEFT JOIN `%s` r ON r.`%s`=x.`%s` SET x.`%s`=NULL "
                       "WHERE x.`%s` IS NOT NULL AND r.`%s` IS NULL;" % (t, rt, rc, c, c, c, rc))
    for t, c in sql("SELECT TABLE_NAME, COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='%s' "
                    "AND UPPER(COLUMN_NAME) REGEXP '%s' AND DATA_TYPE IN ('varchar','text','longtext')"
                    % (tmp, SECRET_COLUMNS)):
        if t in filled and t.lower() != "webuser":
            fix.append("UPDATE `%s` SET `%s`=NULL;" % (t, c))
    fix.append("UPDATE configoption SET OPTIONVALUE='' WHERE OPTIONKEY REGEXP '%s';" % SECRET_KEYS)
    fix.append("UPDATE configoption SET OPTIONVALUE='false' WHERE OPTIONKEY LIKE 'SMS Sent Using%';")
    sql("\n".join(fix), tmp)

    with open(clean, "wb") as out:
        dump([tmp], out)
    with open(clean, "rb") as src, gzip.open(final, "wb") as dst:
        shutil.copyfileobj(src, dst)
    os.remove(clean)

    # Check the file itself: load it into the emptied temporary schema.
    sql("DROP DATABASE %s; CREATE DATABASE %s" % (tmp, tmp))
    load(final, tmp, gzip.open)
    count = lambda t, db: int(sql("SELECT COUNT(*) FROM `%s`" % t, db)[0][0])
    failed, rows = [], {}
    for t in tables:
        rows[t] = count(t, tmp)
        if t in full and rows[t] != count(t, a.db):
            failed.append("%s: %d rows, source differs" % (t, rows[t]))
        if t not in filled and rows[t]:
            failed.append("%s must be empty: %d rows" % (t, rows[t]))
    if rows.get("webuser") != len(users):
        failed.append("webuser rows: %s" % rows.get("webuser"))
finally:
    sql("DROP DATABASE IF EXISTS %s" % tmp)
    for f in (raw, clean):
        if os.path.exists(f):
            os.remove(f)

print("backup: %s (%.1f MB)" % (final, os.path.getsize(final) / 1048576))
print("tables: %d, with data: %d" % (len(tables), sum(1 for n in rows.values() if n)))
for t in ("item", "category", "fee", "feevalue", "reportitem", "itembatch", "stock",
          "institution", "department", "configoption", "webuser", "person", "staff",
          "webuserprivilege", "webuserdepartment", "bill", "billitem", "patient", "logins"):
    if t in rows:
        print("  %-18s %d" % (t, rows[t]))
print("check: " + ("FAILED\n  " + "\n  ".join(failed) if failed else "PASS"))
sys.exit(1 if failed else 0)
