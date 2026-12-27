"""The reading rules of the web form programs for the SmartLyte Plus and the HumaLyte, written again in Python.

For tests only. Sources: the repository HumaLyte (public repository), and the program ccmw-smartlyte-plus
(private repository), which reads the form in the same way. The analyzer is the HTTP client here.
This is not an example for a new middleware: use the test peer for that.
"""

import re
from urllib.parse import unquote_plus

from ansim.link import LinkClosed, LinkTimeout

IONS = ("Na", "K", "Cl", "Ca")
NUMBER = re.compile(r"^\s*[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?[fFdD]?\s*$")


def read_request(link):
    """The method and the body of one HTTP request."""
    data = bytearray()
    while not data.endswith(b"\r\n\r\n"):
        data.append(link.read_byte(10))
    lines = data.decode("latin-1").split("\r\n")
    length = 0
    for line in lines[1:]:
        name, _, value = line.partition(":")
        if name.lower() == "content-length":
            length = int(value.strip())
    body = bytearray()
    while len(body) < length:
        body.append(link.read_byte(10))
    return lines[0].split(" ")[0], bytes(body).decode("utf-8")


def answer(link, status, reason, body=b""):
    link.write(("HTTP/1.1 %d %s\r\nContent-length: %d\r\n\r\n" % (status, reason, len(body))).encode() + body)


def query_params(text):
    """The pairs are cut at the first =, and the values stay as they came. The last pair of a name wins."""
    params = {}
    for pair in text.split("&"):
        at = pair.find("=")
        if at != -1:
            params[pair[:at]] = pair[at + 1:]
    return params


def ion_data(params, ion):
    """The sub-names of one ion: from ionData[ION][name] to name."""
    prefix, found = "ionData[" + ion + "]", {}
    for key, value in params.items():
        if key.startswith(prefix):
            segment = key[key.index("["):key.rindex("]") + 1]
            sub = re.sub(r"\[|\]", "", segment).replace(ion, "")
            sub = re.sub(r"^\.", "", sub)
            if sub:
                found[sub] = value
    return found


def results(params):
    """One row for each of the four ions that the form has."""
    decoded = {}
    for key, value in params.items():
        if not re.search(r"%(?![0-9A-Fa-f]{2})", key):
            decoded[unquote_plus(key)] = value
    rows = []
    for ion in IONS:
        if "ionData[%s][ion]" % ion in decoded:
            data = ion_data(decoded, ion)
            if data:
                for name in ("min", "max"):
                    if not NUMBER.match(data.get(name, "0")):
                        raise ValueError(name)
                rows.append({"testCode": ion, "resultValueString": data.get("conc", "0"),
                             "resultUnits": data.get("strUnits", ""), "flag": data.get("flag", ""),
                             "sampleType": data.get("sampleType", ""), "min": data.get("min", "0"),
                             "max": data.get("max", "0"), "sampleId": params.get("pId")})
    return rows


class LyteMiddleware:

    def __init__(self):
        self.pushed = []  # one row for each ion
        self.requests = []  # the method of each request

    def run(self, link):
        """One connection: one request, one answer."""
        try:
            method, body = read_request(link)
            self.requests.append(method)
            if method != "POST":
                answer(link, 405, "Method Not Allowed")
            else:
                self.pushed += results(query_params(body))
                answer(link, 200, "OK", b"Response received and processed")
        except (LinkClosed, LinkTimeout, ValueError):
            pass
        link.close()
