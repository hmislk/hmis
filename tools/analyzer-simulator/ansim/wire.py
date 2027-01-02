"""Joins a profile with its engine: bytes from records, the links with the settings of the profile, and a trace."""

from . import SimError, astm_link, astm_stream, http_link

CONTROL = {0x02: "STX", 0x03: "ETX", 0x04: "EOT", 0x05: "ENQ", 0x06: "ACK", 0x15: "NAK", 0x17: "ETB",
           0x0A: "LF", 0x0B: "VT", 0x0D: "CR", 0x1C: "FS"}


def visible(data):
    """Bytes as text for the screen. Each line ends after LF, or after CR when no LF follows."""
    text = ""
    for index, byte in enumerate(data):
        text += "<%s>" % CONTROL.get(byte, "%02X" % byte) if byte < 32 or byte > 126 else chr(byte)
        if index + 1 < len(data) and (byte == 0x0A or byte == 0x0D and data[index + 1] not in (0x0A, 0x03, 0x17)):
            text += "\n"
    return text


def encode(profile, text):
    try:
        return text.encode(profile.connection["encoding"])
    except UnicodeEncodeError as problem:
        raise SimError("A value does not fit in the character set of the profile: %s" % problem)


def astm_texts(profile, records):
    """The texts of the frames: one record in each, or all records in one."""
    texts = [encode(profile, record + "\r") for record in records]
    return texts if profile.options["recordsPerFrame"] == "one" else [b"".join(texts)]


def hl7_payload(profile, records):
    return encode(profile, "".join(record + "\r" for record in records))


def astm_side(profile, link, role, wait=None):
    options = profile.options
    timing = astm_link.Timing()
    for name, key in (("reply", "replySeconds"), ("frame", "frameSeconds"), ("contention", "contentionSeconds"),
                      ("busy", "busySeconds"), ("tries", "tries")):
        setattr(timing, name, options.get(key, getattr(timing, name)))
    if wait is not None:
        timing.reply = timing.frame = wait
        timing.busy = min(timing.busy, wait)
    if options.get("link") == "stream":  # the middleware sends no ACK, and the frames have no number
        return astm_stream.StreamLink(link, options.get("frameText", 240), timing.frame)
    return astm_link.AstmLink(link, timing, options.get("frameText", 240), role)


def form_request(profile, link, records):
    """An HTTP request from the records of a form message. The first record is the method and the target."""
    method, _, target = records[0].partition(" ")
    pairs = "&".join(records[1:])
    address = link.sock.getpeername()
    host = "%s:%s" % address[:2] if isinstance(address, tuple) else "localhost"
    if method == "GET":
        return http_link.build_request("GET %s%s" % (target, "?" + pairs if pairs else ""), host, b"")
    return http_link.build_request(records[0], host, encode(profile, pairs))
