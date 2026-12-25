#!/bin/sh
# Run a Python hook script with the first Python that really runs.
# Usage: sh run-python.sh <script.py>   (stdin is passed to the script)
#
# "command -v python3" is not enough on Windows: the Microsoft Store alias
# python3.exe exists but only prints "Python was not found" and exits 49.
# So each candidate must run "-c ''" before we use it.
# If no Python runs, print one warning and exit 1 (non-blocking hook error),
# so the hook fails open, as the guard scripts are designed to.
script="$1"
for py in python3 python py; do
    if "$py" -c '' </dev/null >/dev/null 2>&1; then
        exec "$py" "$script"
    fi
done
echo "hook: no working Python (python3, python, py); $(basename "$script") did not run" >&2
exit 1
