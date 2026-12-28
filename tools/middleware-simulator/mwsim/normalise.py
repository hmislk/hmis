"""Replaces only what changes from run to run by a token.

A row id is replaced only at a place where the server writes an id (a named JSON field, a known sentence,
a known HL7 or Dimension field). A number at any other place, for example a result value, is never
replaced, also when it is equal to an id. A time is replaced only when it has one of the known formats
and is near now; the token keeps the name of the format. Null and empty text stay as they are.
"""

import base64
import binascii
import re
from datetime import datetime, timedelta, timezone

from . import SimError

SAMPLE_PLACES = (
    r'("sampleId":")([^"]*)(")',
    r'("additionalId":")([^"]*)(")',
    r"(Sample ID : )(\d+)()",
    r"([Ii]nvalid sample ID: )(\S+)()",
    r"(for sample ID:? )(\d+)()",
    r"(Patient sample not found for ID: )(\d+)()",
    r"(Please resent results )(\d+)()",
)
USER_PLACES = (r"(User is not found for ID: )(.*)()",)
TIME_PLACES = (r'("orderDateTime":")([^"]*)(")', r'("orderDateTimeStr":")([^"]*)(")')
ECHOED_TIME_PLACES = (r'("resultDateTime":")([^"]*)(")',)
# name, pattern, format for the first group. The second group is the offset.
TIME_FORMATS = (
    ("MMM d, yyyy, h:mm:ss a", r"([A-Z][a-z]{2} \d{1,2}, \d{4}, \d{1,2}:\d{2}:\d{2} [AP]M)()", "%b %d, %Y, %I:%M:%S %p"),
    ("MMM d, yyyy h:mm:ss a", r"([A-Z][a-z]{2} \d{1,2}, \d{4} \d{1,2}:\d{2}:\d{2} [AP]M)()", "%b %d, %Y %I:%M:%S %p"),
    ("yyyy-MM-dd HH:mm:ss", r"(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})()", "%Y-%m-%d %H:%M:%S"),
    ("yyyy-MM-dd'T'HH:mm:ssZ", r"(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})([+-]\d{4})", "%Y-%m-%dT%H:%M:%S"),
    # The HL7 library leaves out zeros at the end of the milliseconds, so there are 0 to 3 digits.
    ("yyyyMMddHHmmss[.SSS]Z", r"(\d{14})(?:\.\d{1,3})?([+-]\d{4})", "%Y%m%d%H%M%S"),
    ("yyyyMMddHHmmss", r"(\d{14})()", "%Y%m%d%H%M%S"),
)
NEAR_NOW = timedelta(minutes=5)
SERVER_VERSION = re.compile(r"Payara Server +\d[^<]*?(?=( - Error report)?<)")
# A web page of HMIS in place of an answer. The middleware can use only the status, and the page has a
# login form that changes with each change of the user interface, so only the name of the page is kept.
ERROR_PAGE = re.compile(r'<form [^>]*action="[^"?;]*/faces/(errorPages/\w+\.xhtml)[";]')
CONTROL_NAMES = {2: "<STX>", 3: "<ETX>", 28: "<FS>"}


class Clock:
    """The time of this computer, and the offset of the server's own zone."""

    def __init__(self, now, offset):
        self.now = now
        self.offset = offset

    @staticmethod
    def learn(answer, now):
        """The order answer has the local time of the server without an offset. That gives the offset."""
        found = re.search(r'"orderDateTimeStr":"(\d{14})"', answer)
        if not found:
            raise SimError("The order answer has no time, so the time zone of the server is not known.")
        local = datetime.strptime(found.group(1), "%Y%m%d%H%M%S").replace(tzinfo=timezone.utc)
        quarters = round((local - now) / timedelta(minutes=15))
        return Clock(now, timedelta(minutes=15 * quarters))

    def is_near(self, time, offset):
        return abs(time.replace(tzinfo=timezone.utc) - offset - self.now) <= NEAR_NOW


def _signed(offset):
    minutes = int(offset.total_seconds() // 60)
    return "%s%02d%02d" % ("-" if minutes < 0 else "+", abs(minutes) // 60, abs(minutes) % 60)


def time_token(text, clock):
    """The token for a time of the server. The text itself when the format is not known or the time is not now."""
    for name, pattern, form in TIME_FORMATS:
        match = re.fullmatch(pattern, text)
        if not match or clock is None:
            continue
        try:
            time = datetime.strptime(match.group(1), form)
        except ValueError:
            return text
        if not match.group(2):
            return "{{time %s}}" % name if clock.is_near(time, clock.offset) else text
        hours, minutes = int(match.group(2)[1:3]), int(match.group(2)[3:])
        offset = timedelta(hours=hours, minutes=minutes) * (-1 if match.group(2)[0] == "-" else 1)
        if not clock.is_near(time, offset):
            return text
        zone = "server zone" if offset == clock.offset else "server zone %s" % _signed(offset - clock.offset)
        return "{{time %s, %s}}" % (name, zone)
    return text


def _at(places, text, change):
    for place in places:
        text = re.sub(place, lambda m: m.group(1) + change(m.group(2)) + m.group(3), text)
    return text


class Normaliser:
    """known holds what this step sent: sampleId, sampleId2, unknownSampleId, resultDateTime and so on."""

    def __init__(self, known, login_names=None, clock=None):
        self.known = known
        self.clock = clock
        self.login_names = login_names or {}
        self.samples = {str(known[name]): "{{%s}}" % name
                        for name in ("unknownSampleId", "sampleId2", "sampleId") if name in known}

    def sample(self, text):
        if text in self.samples:
            return self.samples[text]
        # The raw text of a D10 analyzer: the number, a hyphen and a word
        number, hyphen, word = text.partition("-")
        if hyphen and number in self.samples:
            return self.samples[number] + hyphen + word
        return text

    def _echo(self, name):
        return lambda text: "{{%s}}" % name if text == str(self.known.get(name)) else text

    def time(self, text):
        return time_token(text, self.clock)

    def response(self, response, page=False):
        """Status and content type stay as they are. page: the address gives a web page (mwapi.xhtml)."""
        body = response["body"]
        error_page = ERROR_PAGE.search(body)
        if error_page and response["status"] >= 500:
            body = "web page of HMIS: %s" % error_page.group(1)
        elif page:
            body = self._answer_in_page(body)
        response = dict(response, body=body)
        return {"status": response["status"], "contentType": response["contentType"],
                "body": self.body(response["body"])}

    @staticmethod
    def _answer_in_page(text):
        """The program reads only from the first "#{" to the last "}". The page around it changes with the version of
        the user interface library, the theme and the address of the server."""
        first, last = text.find("#{"), text.rfind("}")
        return text[first:last + 1] if 0 <= first < last else "web page with no answer text"

    def body(self, text):
        text = re.sub(r'^\{"result":"([A-Za-z0-9+/=]*)"\}$', self._base64_result, text)
        text = re.sub(r"(toAnalyzer=)((?:\d+\+)+)", lambda m: m.group(1) + self._dimension(m.group(2)), text)
        text = _at(SAMPLE_PLACES, text, self.sample)
        text = _at(USER_PLACES, text, self._echo("username"))
        text = _at(TIME_PLACES, text, self.time)
        text = _at(ECHOED_TIME_PLACES, text, self._echo("resultDateTime"))
        return SERVER_VERSION.sub("Payara Server {{version}}", text)

    # --- messages inside an answer --------------------------------------------------------------

    def _base64_result(self, match):
        """Shows the text in the base64 field, but only when the same text gives the same base64 again."""
        encoded = match.group(1)
        try:
            text = base64.b64decode(encoded, validate=True).decode("utf-8")
        except (binascii.Error, UnicodeDecodeError):
            return match.group(0)
        if base64.b64encode(text.encode("utf-8")).decode() != encoded:
            return match.group(0)
        return '{"result":"base64 of [%s]"}' % self._hl7(text)

    def _hl7(self, text):
        parts = re.split(r"([\r\n]+)", text)
        return "".join(part if i % 2 else self._segment(part) for i, part in enumerate(parts))

    def _segment(self, segment):
        fields = segment.split("|")

        def change(position, function):
            if len(fields) > position:
                fields[position] = function(fields[position])

        if fields[0] == "MSH":
            # The two names can be equal, so the place decides.
            change(3, lambda t: "{{loginDepartment}}" if t == self.login_names.get("loginDepartment") else t)
            change(4, lambda t: "{{loginInstitution}}" if t == self.login_names.get("loginInstitution") else t)
            change(6, self.time)
            # An acknowledgement gets a number from the server. An order answer uses the query tag, and
            # it has one field less before it.
            change(8, self._query_tag)
            change(9, lambda t: "{{serverControlId}}" if re.fullmatch(r"\d+", t) else self._query_tag(t))
        elif fields[0] == "MSA":
            change(2, self._echo("messageControlId"))
        elif fields[0] == "QAK":
            change(1, self._query_tag)
        elif fields[0] == "QPD":
            change(2, self._query_tag)
        return "|".join(fields)

    def _query_tag(self, text):
        tag, colon, time = text.partition(":")
        return self._echo("queryTag")(tag) + colon + self.time(time)

    def _dimension(self, text):
        """Shows the bytes as characters. The sample number is field 5 of an order message."""
        numbers = [int(number) for number in text.split("+")[:-1]]
        if any(number > 127 for number in numbers) or "".join("%d+" % n for n in numbers) != text:
            return text
        message = bytes(numbers)
        if message[:1] != b"\x02" or message[-1:] != b"\x03" or b"\x1c" not in message:
            return "bytes of [%s]" % self._visible(message.decode("ascii"))
        fields = message[1:-1].decode("ascii").split("\x1c")
        checksum = "%02X" % (sum(message[1:message.rindex(b"\x1c") + 1]) % 256)
        if fields[-1] == checksum.lstrip("0") or fields[-1] == checksum:
            # It was checked here, and it changes with the sample number.
            digits = len(fields[-1])
            fields[-1] = "{{checksum, %d digit%s}}" % (digits, "" if digits == 1 else "s")
        if fields[0] == "D" and len(fields) > 5:
            fields[5] = self.sample(fields[5])
        return "bytes of [<STX>%s<ETX>]" % self._visible("\x1c".join(fields))

    @staticmethod
    def _visible(text):
        return "".join(CONTROL_NAMES.get(ord(char), char) for char in text)

    # --- rows of the database -------------------------------------------------------------------

    def state(self, state):
        """Only two columns hold a sample number: the file name of an image and the sample list of a report."""
        for investigation in state["investigations"]:
            for report in investigation["reports"]:
                if report["sampleIds"]:
                    report["sampleIds"] = " ".join(self.sample(part) for part in report["sampleIds"].split(" "))
                for value in report["values"]:
                    if value.get("fileName"):
                        value["fileName"] = re.sub(
                            r"^(.*?)(\d+)(\.\w+)$",
                            lambda m: m.group(1) + self.samples.get(m.group(2), m.group(2)) + m.group(3),
                            value["fileName"])
        return state
