"""Web form data: percent-encoded name=value pairs joined with &, as an analyzer sends them in an HTTP POST."""

import re
from urllib.parse import quote_plus, unquote_plus

from . import SimError

NEEDED_PLACES = ("sampleId", "code", "value", "unit")


class Form:

    def __init__(self, pairs):
        self.pairs = pairs  # (name, value), decoded, in the order of the body

    def get_all(self, name):
        return [value for found, value in self.pairs if found == name]

    def get(self, name):
        return (self.get_all(name) or [""])[0]


def delimiters(first):
    """A form has no delimiters in its text. This function is here because the profile code asks for them."""
    return None


def escape(text, marks):
    """A value in a form: the way of a browser. Characters that are not ASCII become UTF-8 bytes."""
    return quote_plus(text, safe="", encoding="utf-8")


def parse(text):
    pairs = []
    for part in text.strip("\r\n").split("&"):
        if part:
            name, _, value = part.partition("=")
            pairs.append((unquote_plus(name, errors="replace"), unquote_plus(value, errors="replace")))
    return Form(pairs)


def check_places(places):
    """The places of a form profile: the name of a form value for each part of a result. * is the name of the test."""
    if not isinstance(places, dict) or set(places) != set(NEEDED_PLACES):
        raise SimError("The places of a form need: %s." % ", ".join(NEEDED_PLACES))
    for part, name in places.items():
        if not isinstance(name, str) or not name or name.count("*") != (0 if part == "sampleId" else 1):
            raise SimError("The place of %s must be a name of the form%s: %r." % (
                part, "" if part == "sampleId" else " with one *", name))


def read_results(places, message):
    """One row for each test: the names that fit the place of the code, in the order of the body."""
    pattern = re.compile("^" + re.escape(places["code"]).replace(r"\*", r"([^\]]+)") + "$")
    names = []
    for name, _ in message.pairs:
        found = pattern.match(name)
        if found and found.group(1) not in names:
            names.append(found.group(1))
    sample = message.get(places["sampleId"])
    rows = []
    for name in names:
        row = {part: message.get(places[part].replace("*", name)) for part in ("code", "value", "unit")}
        rows.append(dict(row, sampleId=sample))
    return rows
