#!/usr/bin/env bash
# qa-branch-privs.sh <git-ref> <qa-webuser-id> <qa-login-name> [out-dir]
#
# Old deploy branches (coop-production, *-staging ...) have an older Privileges enum.
# WEBUSERPRIVILEGE.PRIVILEGE rows with a name that the old enum does not know make the
# old war fail to load the user's privileges, so the menu shows empty.
#
# This writes two SQL files for db-guard (local/QA databases only, never production):
#   apply-<tag>.sql   retires the QA user's live privilege rows whose name is NOT in the
#                     branch enum, marking them with RETIRECOMMENTS='qa-branch-privs <tag>'
#   restore-<tag>.sql un-retires exactly the rows with that mark
# Both refuse to change anything unless the WEBUSER id has the given login name, so the
# developer's own login is never touched by mistake.
# It also prints the branch enum names that are NOT in development: grant those to the QA
# user in the old war's admin page if a test needs them.
#
# Env TABLE_CASE=upper (default) writes WEBUSER / WEBUSERPRIVILEGE; TABLE_CASE=lower writes
# webuser / webuserprivilege, for Linux copies with lower-case table names.
# Run in the root of an hmis checkout. Never pass the developer's
# own login. Run the files with your db-guard wrapper, apply before the e2e, restore after.
set -euo pipefail
ref="${1:?git ref, e.g. origin/coop-production}"; uid="${2:?QA WEBUSER id}"; uname="${3:?QA login name}"
out="${4:-tmp/qa-branch-privs}"
[[ "$uid" =~ ^[0-9]+$ ]] || { echo "QA WEBUSER id must be a number" >&2; exit 2; }
[[ "$uname" =~ ^[A-Za-z0-9_.@-]+$ ]] || { echo "bad login name" >&2; exit 2; }
# Older deploy branches keep the enum under com/divudi/data; newer ones under com/divudi/core/data.
enum_path() {
  local p
  for p in src/main/java/com/divudi/core/data/Privileges.java src/main/java/com/divudi/data/Privileges.java; do
    if git cat-file -e "$1:$p" 2>/dev/null; then echo "$p"; return 0; fi
  done
  echo "Privileges.java not found in $1 under core/data or data" >&2
  return 1
}
enum_names() {
  local p
  p=$(enum_path "$1") || exit 2
  git show "$1:$p" | sed -n '/enum Privileges/,/;/p' | sed -e 's#//.*##' -e 's#/\*.*\*/##g' \
    | grep -oE '^\s*[A-Za-z_][A-Za-z0-9_]*\s*(\(|,|;|$)' | grep -oE '[A-Za-z_][A-Za-z0-9_]*' | sort -u
}
f=$(enum_path "$ref") || exit 2
branch=$(enum_names "$ref"); dev=$(enum_names origin/development)
n=$(echo "$branch" | grep -c . || true)
[ "$n" -gt 50 ] || { echo "Only $n enum names read from $ref:$f; refusing" >&2; exit 2; }
tag="$(echo "$ref" | tr -c 'A-Za-z0-9\n' '-')-$(date -u +%Y%m%d%H%M)"
mkdir -p "$out"
list=$(echo "$branch" | sed "s/.*/'&'/" | paste -sd, -)
tc="${TABLE_CASE:-upper}"
TU=WEBUSERPRIVILEGE; TW=WEBUSER
[ "$tc" = lower ] && { TU=webuserprivilege; TW=webuser; }
[[ "$tc" =~ ^(upper|lower)$ ]] || { echo "TABLE_CASE must be upper or lower" >&2; exit 2; }
guard="(SELECT ID FROM $TW WHERE ID=$uid AND NAME='$uname')"
cat > "$out/apply-$tag.sql" <<EOF
-- qa-branch-privs apply $tag: retire QA user $uid ($uname) privilege rows unknown to $ref ($n enum names)
START TRANSACTION;
UPDATE $TU SET RETIRED=1, RETIREDAT=NOW(), RETIRECOMMENTS='qa-branch-privs $tag'
 WHERE WEBUSER_ID IN $guard AND RETIRED=0 AND (PRIVILEGE IS NULL OR PRIVILEGE NOT IN ($list));
SELECT ROW_COUNT() AS retired_rows;
COMMIT;
EOF
cat > "$out/restore-$tag.sql" <<EOF
-- qa-branch-privs restore $tag: un-retire the rows the apply file retired
START TRANSACTION;
UPDATE $TU SET RETIRED=0, RETIREDAT=NULL, RETIRECOMMENTS=NULL
 WHERE WEBUSER_ID IN $guard AND RETIRECOMMENTS='qa-branch-privs $tag';
SELECT ROW_COUNT() AS restored_rows;
COMMIT;
EOF
echo "apply:   $out/apply-$tag.sql"
echo "restore: $out/restore-$tag.sql"
echo "Names in $ref but not in development (grant in the old war if a test needs them):"
comm -23 <(echo "$branch") <(echo "$dev") | paste -sd' ' - || true
