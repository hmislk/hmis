"""Records with fields, repetitions and components. ASTM records and HL7 segments use the same classes.

A path names one place: "O-3.1" is record O, field 3, component 1. The numbers are those of the standards:
in ASTM the record type is field 1, in HL7 the first field after the segment name is field 1.
"""

import re

PATH = re.compile(r"^([A-Z][A-Z0-9]{0,2})-([1-9]\d*)(?:\.([1-9]\d*))?$")


class Delimiters:

    def __init__(self, field, component, repeat, escape, sub=""):
        self.field, self.component, self.repeat, self.escape, self.sub = field, component, repeat, escape, sub


class Record:

    def __init__(self, name, fields, raw):
        self.name = name
        self.fields = fields    # fields[n] is field n of the standard
        self.raw = raw


class Message:

    def __init__(self, records, delimiters, unescape, definition):
        self.records, self.delimiters, self.unescape = records, delimiters, unescape
        self.definition = definition  # the field that holds the delimiters; it is never split
        self.problems = []

    def get(self, path):
        return (self.get_all(path) or [""])[0]

    def get_all(self, path):
        """The value of each repetition, in the first record with this name."""
        name = PATH.match(path).group(1)
        for record in self.records:
            if record.name == name:
                return self.read(record, path)
        return []

    def read(self, record, path):
        name, field, component = PATH.match(path).groups()
        if record.name != name or int(field) >= len(record.fields):
            return []
        raw = record.fields[int(field)]
        if (name, int(field)) in self.definition:
            return [raw]
        values = []
        for part in raw.split(self.delimiters.repeat):
            if component:
                pieces = part.split(self.delimiters.component)
                part = pieces[int(component) - 1] if int(component) <= len(pieces) else ""
            values.append(self.unescape(part, self.delimiters))
        return values


def make_escape(letters):
    """The two functions that hide delimiters in a value. letters: attribute of Delimiters -> letter."""

    def escape(text, delimiters):
        table = {getattr(delimiters, name): letter for name, letter in letters.items() if getattr(delimiters, name)}
        return "".join(delimiters.escape + table[char] + delimiters.escape if char in table else char
                       for char in text)

    def unescape(text, delimiters):
        table = {letter: getattr(delimiters, name) for name, letter in letters.items()}
        mark = re.escape(delimiters.escape)
        return re.sub("%s([A-Z])%s" % (mark, mark),
                      lambda found: table.get(found.group(1), found.group(0)), text) if delimiters.escape else text

    return escape, unescape
