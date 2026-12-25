"""ASTM frames (CLSI LIS01, before: ASTM E1381). Bytes only, no connection.

A frame is: STX, frame number, text, ETX or ETB, checksum (2 hexadecimal digits), CR, LF.
ETB means that the text continues in the next frame. The checksum is the sum of all bytes after STX,
up to and with ETX or ETB, modulo 256.
"""

from . import SimError

STX, ETX, EOT, ENQ, ACK, NAK, ETB = b"\x02", b"\x03", b"\x04", b"\x05", b"\x06", b"\x15", b"\x17"
CR, LF = b"\r", b"\n"
# SOH STX ETX EOT ENQ ACK LF DLE DC1-DC4 NAK SYN ETB: the standard does not allow them in the text.
NOT_IN_TEXT = frozenset(b"\x01\x02\x03\x04\x05\x06\x0a\x10\x11\x12\x13\x14\x15\x16\x17")


def checksum(body):
    return b"%02X" % (sum(body) % 256)


def build(number, text, last, damage=False):
    body = b"%d" % number + text + (ETX if last else ETB)
    check = checksum(body)
    if damage:
        check = b"%02X" % ((int(check, 16) + 1) % 256)
    return STX + body + check + CR + LF


def split(texts, size):
    """The frames of one message as (number, text, is the last frame of its text). Numbers: 1 to 7, then 0."""
    if size < 1:
        raise SimError("The text of a frame must have room for 1 byte or more, not %d." % size)
    result = []
    for text in texts:
        wrong = NOT_IN_TEXT.intersection(text)
        if wrong:
            raise SimError("The text of a frame cannot have the control character 0x%02X." % min(wrong))
        parts = [text[start:start + size] for start in range(0, len(text), size)] or [b""]
        for index, part in enumerate(parts):
            result.append(((len(result) + 1) % 8, part, index == len(parts) - 1))
    return result
