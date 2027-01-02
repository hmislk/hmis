"""PDF writer and reader: the files must be correct PDF, and the text and the picture must come back."""

import os
import re
import shutil
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, pdf  # noqa: E402


class Report(unittest.TestCase):

    def test_text_comes_back_in_order(self):
        lines = ["Patient report", "Sample ID: 4711", "A1c 0.52 8,140 36,300 5.8"]
        self.assertEqual(pdf.read(pdf.report(lines)).lines, lines)

    def test_marks_of_pdf_in_the_text(self):
        lines = ["a (b) c", "back \\ slash", "\\(", "x\\)y"]
        self.assertEqual(pdf.read(pdf.report(lines)).lines, lines)

    def test_picture_comes_back(self):
        picture = pdf.chart()
        document = pdf.read(pdf.report(["x"], picture))
        self.assertEqual(document.pictures, [picture])
        self.assertEqual(len(picture[2]), 3 * picture[0] * picture[1])

    def test_no_picture(self):
        self.assertEqual(pdf.read(pdf.report(["x"])).pictures, [])

    def test_same_input_gives_the_same_bytes(self):
        self.assertEqual(pdf.report(["x"], pdf.chart()), pdf.report(["x"], pdf.chart()))

    def test_structure(self):
        data = pdf.report(["x", "y"], pdf.chart())
        self.assertTrue(data.startswith(b"%PDF-1.4\n"))
        self.assertTrue(data.endswith(b"%%EOF\n"))
        start = int(data[data.rindex(b"startxref") + 10:].split()[0])
        self.assertEqual(data[start:start + 4], b"xref")
        table = data[start:].split(b"\n")
        count = int(table[1].split()[1])
        for number in range(1, count):
            offset = int(table[2 + number].split()[0])
            self.assertTrue(data[offset:].startswith(b"%d 0 obj\n" % number), number)

    def test_text_has_one_line_each(self):
        document = pdf.read(pdf.report(["one", "two", "three"]))
        self.assertEqual(document.text(), "one\ntwo\nthree\n")

    def test_page_has_room_for_40_lines(self):
        pdf.report(["x"] * 40)
        with self.assertRaises(SimError):
            pdf.report(["x"] * 41)

    def test_picture_must_have_the_size(self):
        with self.assertRaises(SimError):
            pdf.report(["x"], (2, 2, b"abc"))

    def test_reader_reports_a_file_that_is_not_correct(self):
        good = pdf.report(["x"], pdf.chart())
        for data in (b"", b"hello", good[:-20], good.replace(b"xref", b"xrfe"),
                     re.sub(rb"/Length \d+", b"/Length 1", good, count=1)):
            with self.assertRaises(SimError):
                pdf.read(data)

    def test_reader_reports_a_picture_that_is_not_correct(self):
        good = pdf.report(["x"], pdf.chart())
        width = re.search(rb"/Width (\d+)", good).group(1)
        for data in (good.replace(b"/Width " + width, b"/Widht " + width),
                     good.replace(b"/Width " + width, b"/Width " + b"1" * len(width))):
            self.assertNotEqual(data, good)
            with self.assertRaises(SimError):
                pdf.read(data)

    @unittest.skipUnless(shutil.which("pdftotext"), "pdftotext is not installed")
    def test_another_program_reads_the_text(self):
        lines = ["Patient report", "Injection date: 01/02/2026 10:15", "Peak (A1c) 0.52 8,140"]
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "report.pdf")
            with open(path, "wb") as handle:
                handle.write(pdf.report(lines, pdf.chart()))
            text = subprocess.run(["pdftotext", "-layout", path, "-"], stdout=subprocess.PIPE, check=True,
                                  universal_newlines=True).stdout
        self.assertEqual([line for line in text.splitlines() if line.strip()], lines)


if __name__ == "__main__":
    unittest.main()
