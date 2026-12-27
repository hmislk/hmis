"""Compares a run with the baseline. A difference passes only when it is in approved-changes.json."""

import json
import os
import re

from . import SimError

MISSING = "<missing>"
FIELDS = {"case", "field", "new", "newPattern", "reason", "issue"}


def differences(old, new, path=""):
    """Gives (field, old value, new value) for each difference."""
    if isinstance(old, dict) and isinstance(new, dict):
        found = []
        for key in list(old) + [key for key in new if key not in old]:
            found += differences(old.get(key, MISSING), new.get(key, MISSING), path + "." + key if path else key)
        return found
    if isinstance(old, list) and isinstance(new, list):
        found = []
        for index in range(max(len(old), len(new))):
            found += differences(old[index] if index < len(old) else MISSING,
                                 new[index] if index < len(new) else MISSING, "%s[%d]" % (path, index))
        return found
    # True == 1 and 1 == 1.0 in Python, but they are different in an answer
    if type(old) is type(new) and old == new:
        return []
    return [(path, old, new)]


def load_approved(path):
    if not os.path.isfile(path):
        return []
    with open(path, encoding="utf-8") as handle:
        entries = json.load(handle)["changes"]
    for number, entry in enumerate(entries, 1):
        where = "approved-changes.json, entry %d: " % number
        if set(entry) - FIELDS:
            raise SimError(where + "unknown field %s." % ", ".join(sorted(set(entry) - FIELDS)))
        for key in ("case", "field", "reason", "issue"):
            if not entry.get(key):
                raise SimError(where + "%s is missing." % key)
        if ("new" in entry) == ("newPattern" in entry):
            raise SimError(where + "give one of new and newPattern.")
        if "newPattern" in entry:
            try:
                too_wide = any(re.fullmatch(entry["newPattern"], text, re.S) for text in ("", "?", "any other text 1"))
            except re.error:
                raise SimError(where + "newPattern is not a valid pattern.")
            if too_wide:
                raise SimError(where + "newPattern accepts any text. Make it exact.")
    return entries


def _text(value):
    return value if isinstance(value, str) else json.dumps(value, ensure_ascii=False)


def _other(char):
    """Another character of the same kind: digit, small letter, capital letter."""
    for first, last in ("09", "az", "AZ"):
        if first <= char <= last:
            return first if char == last else chr(ord(char) + 1)
    return "?" if char != "?" else "!"


def pattern_problem(pattern, old, new):
    """Why a pattern is too wide to approve this new text, or None.

    A pattern may leave open only what changes in each run, for example a number or a time. So it must refuse the
    baseline text, the texts with one word changed or with more or less text at an end, and it must fix half of the text.
    """
    def accepts(text):
        return re.fullmatch(pattern, text, re.S) is not None
    old, new = _text(old), _text(new)
    if accepts(old):
        return "accepts the baseline value too"
    for text in (old, new):
        if accepts(text + "?") or accepts("?" + text) or accepts(text[:-1]) or accepts(text[1:]):
            return "accepts text that is added or cut"
        for word in re.finditer(r"[^\W\d_]{3,}", text):
            for replacement in ("Zq", "zqzqzqzq", "?"):
                changed = text[:word.start()] + replacement + text[word.end():]
                if accepts(changed):
                    return "accepts another word in place of %r" % word.group(0)
    open_places = sum(accepts(new[:i] + _other(char) + new[i + 1:]) for i, char in enumerate(new))
    if open_places * 2 > len(new):
        return "leaves more than half of the text open"
    return None


def refused_patterns(entries, case_id, field, old, new):
    """The reasons why the patterns for this field were not used."""
    return [problem for entry in entries if entry["case"] == case_id and entry["field"] == field and "newPattern" in entry
            and re.fullmatch(entry["newPattern"], _text(new), re.S)
            for problem in [pattern_problem(entry["newPattern"], old, new)] if problem]


def approval(entries, case_id, field, old, new):
    """The number of the entry that approves this difference, or None."""
    for number, entry in enumerate(entries):
        if entry["case"] != case_id or entry["field"] != field:
            continue
        if "new" in entry:
            if not differences(entry["new"], new):
                return number
        else:
            if re.fullmatch(entry["newPattern"], _text(new), re.S) and not pattern_problem(entry["newPattern"], old, new):
                return number
    return None


def compare_case(case_id, old, new, entries, used):
    """Gives (failed, approved). Each is a list of (field, old, new)."""
    failed, approved = [], []
    for field, before, after in differences(old, new):
        number = approval(entries, case_id, field, before, after)
        if number is None:
            failed.append((field, before, after))
        else:
            used.add(number)
            approved.append((field, before, after))
    return failed, approved


def show(value, other=None):
    """One line for the screen. For two long texts, only the part around the first difference."""
    if isinstance(value, str) and isinstance(other, str) and len(value) > 160:
        start = len(os.path.commonprefix([value, other]))
        value = ("..." if start > 40 else "") + value[max(0, start - 40):start + 110] + "..."
    text = json.dumps(value, ensure_ascii=False)
    return text if len(text) <= 400 else text[:400] + "..."


# --- files ---------------------------------------------------------------------------------------

def dumps(value, indent=0, width=170):
    """JSON with one line for each small object, so that a change shows as one line in git."""
    flat = json.dumps(value, ensure_ascii=False)
    nested = isinstance(value, (dict, list)) and any(
        isinstance(child, (dict, list)) and child for child in (value.values() if isinstance(value, dict) else value))
    if not isinstance(value, (dict, list)) or not value or (not nested and indent and len(flat) + indent <= width):
        return flat
    pad = " " * (indent + 1)
    if isinstance(value, dict):
        lines = [pad + json.dumps(key, ensure_ascii=False) + ": " + dumps(child, indent + 1, width)
                 for key, child in value.items()]
        return "{\n" + ",\n".join(lines) + "\n" + " " * indent + "}"
    return "[\n" + ",\n".join(pad + dumps(child, indent + 1, width) for child in value) + "\n" + " " * indent + "]"


def write(path, value):
    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write(dumps(value) + "\n")
