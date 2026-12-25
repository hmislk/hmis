"""HL7 version 2 messages. The MSH segment defines the delimiters."""

from . import SimError
from .records import Delimiters, Message, Record, make_escape

STANDARD = Delimiters("|", "^", "~", "\\", "&")
escape, unescape = make_escape({"field": "F", "component": "S", "repeat": "R", "escape": "E", "sub": "T"})

ANSWERS = {"AA": "accepted", "CA": "accepted", "AE": "refused", "AR": "refused", "CE": "refused", "CR": "refused"}


def delimiters(header):
    """MSH|^~\\& : field, component, repeat, escape, sub-component."""
    marks = header[3:4] + header[4:].split(header[3:4] or None)[0] if len(header) > 4 else ""
    if header[:3] != "MSH" or not 4 <= len(marks) <= 6 or any(mark.isalnum() or mark.isspace() for mark in marks):
        raise SimError("The text is not an HL7 message: it does not start with an MSH segment.")
    return Delimiters(marks[0], marks[1], marks[2], marks[3], marks[4:5])


def parse(text):
    lines = [line for line in text.replace("\n", "\r").split("\r") if line]
    marks = delimiters(lines[0] if lines else "")
    records = []
    for line in lines:
        fields = line.split(marks.field)
        if fields[0] == "MSH":
            fields.insert(1, marks.field)
        records.append(Record(fields[0], fields, line))
    message = Message(records, marks, unescape, {("MSH", 1), ("MSH", 2)})
    if "\n" in text.strip("\r\n"):
        message.problems.append("The segments end with LF. The standard uses CR.")
    return message


def judge(answer, control_id):
    """What an answer says about the message with this control id: (outcome, notes)."""
    code, answered = answer.get("MSA-1"), answer.get("MSA-2")
    if code not in ANSWERS:
        return "not-readable", ["The answer has no known code in MSA-1: %r." % code]
    if answered != control_id:
        return "other-message", ["The answer is for message %r, not for %r (MSA-2)." % (answered, control_id)]
    reason = answer.get("MSA-3")
    return ANSWERS[code], ["The answer is %s%s." % (code, ": " + reason if reason else "")] \
        if ANSWERS[code] == "refused" else []
