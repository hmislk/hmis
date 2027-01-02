"""Form engine: percent-encoded name=value pairs, as a web form sends them. No profile is used here."""

import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, form  # noqa: E402

BODY = ("pId=ABC&ionData%5BNa%5D%5Bname%5D=Na&ionData%5BNa%5D%5Bconc%5D=130.68&ionData%5BNa%5D%5BstrUnits%5D=mmol%2FL"
        "&ionData%5BK%5D%5Bname%5D=K&ionData%5BK%5D%5Bconc%5D=3.92&ionData%5BK%5D%5BstrUnits%5D=mmol%2FL&II=II")
PLACES = {"sampleId": "pId", "code": "ionData[*][name]", "value": "ionData[*][conc]", "unit": "ionData[*][strUnits]"}


class Encoding(unittest.TestCase):

    def test_marks_of_the_form_are_encoded(self):
        self.assertEqual(form.escape("a b&c=d%e+f/g", None), "a+b%26c%3Dd%25e%2Bf%2Fg")

    def test_text_that_is_not_ascii_is_utf8(self):
        self.assertEqual(form.escape("\u00e9", None), "%C3%A9")

    def test_no_marks_are_needed(self):
        self.assertIsNone(form.delimiters("POST /"))

    def test_encode_and_back(self):
        text = "a b&c=d%e+f/g \u00e9<>"
        self.assertEqual(form.parse("x=" + form.escape(text, None)).get("x"), text)


class Parsing(unittest.TestCase):

    def test_names_and_values_are_decoded(self):
        message = form.parse(BODY)
        self.assertEqual(message.get("pId"), "ABC")
        self.assertEqual(message.get("ionData[Na][strUnits]"), "mmol/L")

    def test_order_and_repeats(self):
        message = form.parse("a=1&b=2&a=3")
        self.assertEqual([name for name, _ in message.pairs], ["a", "b", "a"])
        self.assertEqual(message.get_all("a"), ["1", "3"])

    def test_empty_value_and_name_without_value(self):
        message = form.parse("a=&b&c=1")
        self.assertEqual((message.get("a"), message.get("b"), message.get("c")), ("", "", "1"))
        self.assertEqual(message.get("none"), "")

    def test_empty_body(self):
        self.assertEqual(form.parse("").pairs, [])

    def test_body_with_a_line_end_is_read(self):
        self.assertEqual(form.parse("a=1&II=II\n").get("II"), "II")

    def test_value_with_equals_sign(self):
        self.assertEqual(form.parse("a=b=c").get("a"), "b=c")


class Results(unittest.TestCase):

    def test_one_row_for_each_name_in_the_order_of_the_body(self):
        rows = form.read_results(PLACES, form.parse(BODY))
        self.assertEqual(rows, [{"sampleId": "ABC", "code": "Na", "value": "130.68", "unit": "mmol/L"},
                                {"sampleId": "ABC", "code": "K", "value": "3.92", "unit": "mmol/L"}])

    def test_no_result_in_the_body(self):
        self.assertEqual(form.read_results(PLACES, form.parse("pId=ABC")), [])

    def test_missing_value_gives_an_empty_text(self):
        rows = form.read_results(PLACES, form.parse("pId=A&ionData%5BNa%5D%5Bname%5D=Na"))
        self.assertEqual(rows, [{"sampleId": "A", "code": "Na", "value": "", "unit": ""}])

    def test_places_are_checked(self):
        for places in ({"sampleId": "pId"}, dict(PLACES, code="name"), dict(PLACES, unit="a[*][b][*]"),
                       dict(PLACES, value="")):
            with self.assertRaises(SimError, msg=places):
                form.check_places(places)
        form.check_places(PLACES)


if __name__ == "__main__":
    unittest.main()
