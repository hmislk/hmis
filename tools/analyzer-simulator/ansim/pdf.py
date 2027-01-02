"""A small PDF with text lines and one picture, made with the standard library only. And a reader for these files.

The writer makes the PDF that a middleware reads for a report: one page, text that a program can select, and a
picture (a chromatogram) as an image object. The reader reads only the files that this writer makes: each object
starts at the offset of the cross-reference table, a dictionary is on one line, and a stream has a /Length.
It is not a general PDF reader.
"""

import math
import re
import zlib

from . import SimError

LEFT, TOP, STEP = 40, 800, 14      # the first line, in points; the PDF page has its origin at the lower left
PAGE = (595, 842)
PICTURE = (40, 60, 300, 120)       # x, y, width, height in points


def chart(width=240, height=100, peaks=((0.16, 0.10), (0.30, 0.10), (0.52, 0.45), (0.66, 0.18), (0.88, 1.0))):
    """The pixels (RGB, 8 bit) of a small chromatogram: a baseline and some peaks. The same input gives the same bytes.

    peaks: (position 0 to 1 along the time axis, height 0 to 1).
    """
    rows = [bytearray(b"\xff" * (3 * width)) for _ in range(height)]
    last = None
    for x in range(width):
        top = sum(size * math.exp(-((x / (width - 1) - position) / 0.012) ** 2) for position, size in peaks)
        y = height - 6 - int(min(top, 1.0) * (height - 14))
        for line in range(min(y, last if last is not None else y), max(y, last if last is not None else y) + 1):
            rows[line][3 * x:3 * x + 3] = b"\x1f\x4e\xa8"
        last = y
    for x in range(width):
        rows[height - 5][3 * x:3 * x + 3] = b"\x40\x40\x40"
    return width, height, b"".join(bytes(row) for row in rows)


def hide(text):
    """A text in a PDF string: the characters ( ) and \\ need a backslash. The font has 8 bit characters."""
    data = text.encode("latin-1", "replace")
    return data.replace(b"\\", b"\\\\").replace(b"(", b"\\(").replace(b")", b"\\)")


def show(data):
    return re.sub(rb"\\(.)", lambda found: found.group(1), data).decode("latin-1")


def report(lines, picture=None):
    """The bytes of a PDF with these text lines from the top of the page, and an optional picture (width, height, RGB).

    The picture is under the lines. A page has room for 40 lines.
    """
    if len(lines) > 40:
        raise SimError("A report page has room for 40 lines, not %d." % len(lines))
    content = b"".join(b"BT /F1 10 Tf 1 0 0 1 %d %d Tm (" % (LEFT, TOP - STEP * number) + hide(line) + b") Tj ET\n"
                       for number, line in enumerate(lines))
    objects = {
        1: b"<< /Type /Catalog /Pages 2 0 R >>",
        2: b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        3: b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %d %d] /Resources << /Font << /F1 5 0 R >>%s >> /Contents 4 0 R >>"
           % (PAGE + (b" /XObject << /Im1 6 0 R >>" if picture else b"",)),
        5: b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    }
    streams = {4: (b"<< /Length %d >>", content)}
    if picture:
        width, height, pixels = picture
        if len(pixels) != 3 * width * height:
            raise SimError("The picture needs %d bytes, not %d." % (3 * width * height, len(pixels)))
        packed = zlib.compress(pixels, 9)
        streams[6] = (b"<< /Type /XObject /Subtype /Image /Width %d /Height %d /ColorSpace /DeviceRGB "
                      b"/BitsPerComponent 8 /Filter /FlateDecode /Length %%d >>" % (width, height), packed)
        content += b"q %d 0 0 %d %d %d cm /Im1 Do Q\n" % (PICTURE[2], PICTURE[3], PICTURE[0], PICTURE[1])
        streams[4] = (b"<< /Length %d >>", content)
    out, offsets = bytearray(b"%PDF-1.4\n"), {}
    for number in sorted(set(objects) | set(streams)):
        offsets[number] = len(out)
        if number in streams:
            head, body = streams[number]
            out += b"%d 0 obj\n" % number + head % len(body) + b"\nstream\n" + body + b"\nendstream\nendobj\n"
        else:
            out += b"%d 0 obj\n" % number + objects[number] + b"\nendobj\n"
    start, size = len(out), max(offsets) + 1
    out += b"xref\n0 %d\n0000000000 65535 f \n" % size
    for number in range(1, size):
        out += (b"%010d 00000 n \n" % offsets[number]) if number in offsets else b"0000000000 65535 f \n"
    out += b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (size, start)
    return bytes(out)


class Document:

    def __init__(self, lines, pictures):
        self.lines = lines        # the text lines, from the top of the page
        self.pictures = pictures  # (width, height, RGB bytes) of each image object

    def text(self):
        return "\n".join(self.lines) + "\n"


def read(data):
    """The text lines and the pictures of a PDF that report() made. SimError: the file is not one of them."""
    if not data.startswith(b"%PDF-"):
        raise SimError("The data is not a PDF: it does not start with %PDF-.")
    found = re.search(rb"startxref\s+(\d+)\s+%%EOF\s*$", data)
    if not found:
        raise SimError("The PDF has no startxref.")
    table = data[int(found.group(1)):]
    head = re.match(rb"xref\s+0 (\d+)\s", table)
    if not head:
        raise SimError("The PDF has no cross-reference table where startxref points.")
    entries = re.findall(rb"(\d{10}) (\d{5}) ([nf]) ?\r?\n", table[head.end():])
    objects = {}
    for number, (offset, _, kind) in enumerate(entries[1:], 1):
        if kind != b"n":
            continue
        start = int(offset)
        parsed = re.match(rb"%d 0 obj\n(.*?)\n(stream\n)?" % number, data[start:start + 4096], re.S)
        if not parsed:
            raise SimError("Object %d is not at its offset." % number)
        body, at = parsed.group(1), start + parsed.end()
        stream = None
        if parsed.group(2):
            length = re.search(rb"/Length (\d+)", body)
            if not length or data[at + int(length.group(1)):][:10] != b"\nendstream":
                raise SimError("The stream of object %d does not have its length." % number)
            stream = data[at:at + int(length.group(1))]
        objects[number] = (body, stream)
    lines, pictures = [], []
    for body, stream in objects.values():
        if b"/Subtype /Image" in body:
            sizes = [re.search(rb"/%s (\d{1,5})\b" % name, body) for name in (b"Width", b"Height")]
            if None in sizes or stream is None:
                raise SimError("The image has no width, no height or no data.")
            width, height = (int(size.group(1)) for size in sizes)
            try:  # one byte more than the size shows that the data is too long
                pixels = (zlib.decompressobj().decompress(stream, 3 * width * height + 1)
                          if b"/FlateDecode" in body else stream)
            except zlib.error as problem:
                raise SimError("The data of the image is not readable: %s" % problem)
            if len(pixels) != 3 * width * height:
                raise SimError("The image has %d bytes. It needs %d." % (len(pixels), 3 * width * height))
            pictures.append((width, height, pixels))
        elif stream is not None and b"/Length" in body and b"/Type" not in body:
            rows = {}
            for x, y, text in re.findall(rb"1 0 0 1 (\d+) (\d+) Tm \(((?:\\.|[^\\)])*)\) Tj", stream):
                rows.setdefault(int(y), []).append((int(x), show(text)))
            lines += [" ".join(text for _, text in sorted(rows[y])) for y in sorted(rows, reverse=True)]
    return Document(lines, pictures)
