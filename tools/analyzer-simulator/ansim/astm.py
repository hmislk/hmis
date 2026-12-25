"""ASTM records (CLSI LIS02, before: ASTM E1394). The H record defines the delimiters."""

from . import SimError
from .records import Delimiters, Message, Record, make_escape

STANDARD = Delimiters("|", "^", "\\", "&")
escape, unescape = make_escape({"field": "F", "component": "S", "repeat": "R", "escape": "E"})


def delimiters(header):
    """H|\\^& : field, repeat, component, escape."""
    marks = header[1:5]
    if header[:1] != "H" or len(set(marks)) != 4 or any(mark.isalnum() or mark.isspace() for mark in marks):
        raise SimError("The message does not start with an H record that defines the delimiters.")
    return Delimiters(marks[0], marks[2], marks[1], marks[3])


def parse(text):
    lines = [line for line in text.replace("\n", "\r").split("\r") if line]
    marks = delimiters(lines[0] if lines else "")
    records = []
    for line in lines:
        fields = line.split(marks.field)
        records.append(Record(fields[0], [""] + fields, line))
    return Message(records, marks, unescape, {("H", 2)})
