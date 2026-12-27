"""Web engine of the D-10: HTTP messages, the result page, and the judgement of the requests. No profile file is used."""

import os
import socket
import sys
import threading
import time
import unittest
from datetime import datetime

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, diaweb, link, pdf  # noqa: E402
from ansim.profile import Outgoing  # noqa: E402

TARGET = "/d/?page=result&test=HBA1C&StartDate=01%2F02%2F2026&EndDate=01%2F02%2F2026"


def records(sample="S1", when="20260102101500", extra=(), key=None, cells=None):
    return (["time: " + when, "key: %s" % (key or sample + " " + when)]
            + ["cell: %s" % cell for cell in cells or ["1", "01/02/2026 10:15", sample, "1/1", "6.5", ""]]
            + ["line: Patient report", "line: A1c Concentration: 6.5 %"] + list(extra))


def message(sample="S1", **kwargs):
    return Outgoing(records(sample, **kwargs), "1", sample, False)


class Profile:
    """The parts of a profile that the runner needs."""
    name, protocol = "test", "diaweb"
    connection = {"encoding": "utf-8", "session": "message", "role": "server"}
    options = {"path": "/d/", "pollSeconds": 5, "reportSeconds": 5, "graceSeconds": 0.2, "skipSamples": ["RACK"]}


class Http(unittest.TestCase):

    def setUp(self):
        self.near, self.far = link.pair()

    def tearDown(self):
        self.near.close()
        self.far.close()

    def test_request(self):
        self.near.write(b"GET /a?b=1 HTTP/1.1\r\nHost: x\r\nConnection: keep-alive\r\n\r\n")
        method, target, headers = diaweb.read_request(self.far, 2)
        self.assertEqual((method, target, headers["host"]), ("GET", "/a?b=1", "x"))

    def test_body_of_a_request_is_read_and_dropped(self):
        self.near.write(b"POST /a HTTP/1.1\r\nContent-Length: 3\r\n\r\nabcGET /b HTTP/1.1\r\n\r\n")
        self.assertEqual(diaweb.read_request(self.far, 2)[:2], ("POST", "/a"))
        self.assertEqual(diaweb.read_request(self.far, 2)[:2], ("GET", "/b"))

    def test_request_in_pieces(self):
        for piece in (b"GET /a HT", b"TP/1.1\r\n", b"\r\n"):
            self.near.write(piece)
        self.assertEqual(diaweb.read_request(self.far, 2)[1], "/a")

    def test_not_a_request(self):
        for data in (b"hello\r\n\r\n", b"GET /a\r\n\r\n", b"GET /a FTP/1\r\n\r\n"):
            self.near.write(data)
            with self.assertRaises(SimError):
                diaweb.read_request(self.far, 2)

    def test_head_that_is_too_long(self):
        self.near.write(b"GET /a HTTP/1.1\r\nX: " + b"a" * 20000)
        with self.assertRaises(SimError):
            diaweb.read_request(self.far, 2)

    def test_body_that_is_too_long_is_not_read(self):
        for length in (b"99999999999", b"-1", b"abc"):
            self.near.write(b"POST /a HTTP/1.1\r\nContent-Length: " + length + b"\r\n\r\n")
            with self.assertRaises(SimError):
                diaweb.read_request(self.far, 2)

    def test_no_request_is_a_timeout(self):
        with self.assertRaises(link.LinkTimeout):
            diaweb.read_request(self.far, 0.1)

    def test_response_and_client(self):
        self.near.write(diaweb.respond(404, b"none"))
        self.assertIn(b"Content-Length: 4\r\n", diaweb.respond(404, b"none"))
        self.near.write(diaweb.respond(200, b"abc", "text/plain"))
        # the client reads the second response; it starts with the first one
        self.assertEqual(diaweb.fetch(self.far, "/", 2)[0], 404)  # it sends a request that nobody reads
        self.assertEqual(diaweb.fetch(self.far, "/", 2), (200, b"abc"))

    def test_client_reads_only_what_the_length_says(self):
        self.near.write(diaweb.respond(200, b"one") + diaweb.respond(200, b"two"))
        self.assertEqual(diaweb.fetch(self.far, "/", 2)[1], b"one")
        self.assertEqual(diaweb.fetch(self.far, "/", 2)[1], b"two")

    def test_response_that_is_not_http(self):
        self.near.write(b"Hello\r\n\r\n")
        with self.assertRaises(SimError):
            diaweb.fetch(self.far, "/", 2)


class Rows(unittest.TestCase):

    def test_row_from_the_records(self):
        row = diaweb.Row(records(), "S1")
        self.assertEqual((row.key, row.when, row.status, row.sample), ("S1 20260102101500", datetime(2026, 1, 2, 10, 15), 200, "S1"))
        self.assertEqual(len(row.cells), 6)
        self.assertEqual(row.lines, ["Patient report", "A1c Concentration: 6.5 %"])

    def test_report_status(self):
        self.assertEqual(diaweb.Row(records(extra=["report: 500"]), "S1").status, 500)

    def test_mistakes_in_the_records(self):
        for wrong in (records()[1:], records(cells=["1"]), records(extra=["other: x"]),
                      records(extra=["report: 404"]), records(extra=["report: x"]), records(extra=["report: 200", "report: 200"]),
                      records(when="2026"), ["no kind"]):
            with self.assertRaises(SimError, msg=wrong):
                diaweb.Row(wrong, "S1")

    def test_page_is_read_as_the_middleware_reads_it(self):
        rows = [diaweb.Row(records("A1", key="A1 k1"), "A1"), diaweb.Row(records("B <2>", key='B "2"'), "B")]
        table = diaweb.Page()
        table.feed(diaweb.page(rows).decode())
        self.assertEqual(table.keys, ["A1 k1", 'B "2"'])  # the check box of the header row has the name _allbox
        data = [cells for cells in table.rows if len(cells) > diaweb.CELLS]
        self.assertEqual([cells[3] for cells in data], ["A1", "B <2>"])
        self.assertEqual(data[0], ["", "1", "01/02/2026 10:15", "A1", "1/1", "6.5", ""])

    def test_page_without_a_row(self):
        table = diaweb.Page()
        table.feed(diaweb.page([]).decode())
        self.assertEqual([cells for cells in table.rows if len(cells) > diaweb.CELLS], [])

    def test_report_of_a_row_is_a_pdf_with_its_lines_and_a_picture(self):
        document = pdf.read(diaweb.Row(records(), "S1").report())
        self.assertEqual(document.lines, ["Patient report", "A1c Concentration: 6.5 %"])
        self.assertEqual(len(document.pictures), 1)

    def test_sample_number_before_the_name(self):
        for raw, wanted in (("100005", "100005"), ("100001_SAMPLE", "100001"), ("100002-SAMPLE", "100002"),
                            ("100003 SAMPLE", "100003"), ("100004MH", "100004"), ("MWSIMCONTROL", "MWSIMCONTROL"),
                            ("-X", "-X"), (" 77 ", "77"), ("", "")):
            self.assertEqual(diaweb.sample_of(raw), wanted, raw)


class Poll(unittest.TestCase):
    """The runner publishes a row, and a thread plays the middleware."""

    def setUp(self):
        self.near, self.far = link.pair()
        self.lines, self.extra = [], []
        self.runner = diaweb.Runner(Profile(), self.open_link, None, say=self.lines.append)
        self.runner.link = self.near

    def open_link(self, seconds):
        if not self.extra:
            raise link.LinkTimeout("No middleware connected.")
        return self.extra.pop(0)

    def tearDown(self):
        self.runner.close()
        self.far.close()

    def play(self, script, connection=None):
        """Runs script(connection, results) in a thread. Gives the thread and the list of results."""
        results = []

        def work():
            try:
                script(connection or self.far, results)
            except SimError:
                pass
        thread = threading.Thread(target=work, daemon=True)
        thread.start()
        return thread, results

    def send(self, text=None, **kwargs):
        return self.runner.send_diaweb(message(**kwargs))

    def poll(self, key="S1 20260102101500", report=True):
        def script(connection, results):
            results.append(diaweb.fetch(connection, TARGET)[0])
            if report:
                results.append(diaweb.fetch(connection, "/d/?page=pdf&test=HBA1C&nbfile=1&f0=" + key.replace(" ", "+"))[0])
            connection.close()
        return script

    def test_page_and_report_are_accepted(self):
        thread, results = self.play(self.poll())
        outcome = self.send()
        thread.join(5)
        self.assertEqual((outcome.outcome, results), ("accepted", [200, 200]))

    def test_page_only_is_incomplete(self):
        self.runner.wait = 0.4
        thread, _ = self.play(self.poll(report=False))
        result = self.send()
        self.assertEqual(result.outcome, "incomplete")
        self.assertIn("S1 20260102101500", " ".join(result.notes))

    def test_no_request_is_no_answer(self):
        self.runner.wait = 0.3
        self.assertEqual(self.send().outcome, "no-answer")

    def test_a_page_of_another_day_does_not_count(self):
        self.runner.wait = 0.4

        def script(connection, results):
            results.append(diaweb.fetch(connection, TARGET.replace("01%2F02", "01%2F01"))[0])
        thread, results = self.play(script)
        self.assertEqual(self.send().outcome, "no-answer")
        self.assertEqual(results, [200])

    def test_date_that_is_not_correct(self):
        self.runner.wait = 0.4
        thread, results = self.play(lambda connection, found: found.append(
            diaweb.fetch(connection, "/d/?page=result&StartDate=x&EndDate=y")[0]))
        self.send()
        self.assertEqual(results, [400])

    def test_report_that_is_not_on_the_page_gets_404(self):
        self.runner.wait = 0.4
        thread, results = self.play(self.poll(key="other"))
        result = self.send()
        thread.join(5)
        self.assertEqual(results, [200, 404])
        self.assertEqual(result.outcome, "incomplete")
        self.assertIn("not on the page", " ".join(result.notes))

    def test_report_with_an_error_status(self):
        thread, results = self.play(self.poll())
        outcome = self.runner.send_diaweb(Outgoing(records(extra=["report: 500"]), "1", "S1", False))
        thread.join(5)
        self.assertEqual((outcome.outcome, results), ("accepted", [200, 500]))
        self.assertNotIn("S1", self.runner.taken)  # the middleware has to ask again

    def test_sample_that_is_not_a_patient_needs_no_report(self):
        thread, results = self.play(self.poll(report=False))
        outcome = self.send(sample="RACK", key="RACK k")
        thread.join(5)
        self.assertEqual(outcome.outcome, "accepted")

    def test_sample_that_was_taken_before_needs_no_report_again(self):
        thread, _ = self.play(self.poll())
        self.send()
        thread.join(5)
        near, far = link.pair()
        self.runner.link = near
        thread, results = self.play(self.poll(report=False), far)
        outcome = self.send(when="20260102102500", key="S1 second")
        thread.join(5)
        self.assertEqual((outcome.outcome, results), ("accepted", [200]))

    def test_the_page_shows_the_rows_of_the_run(self):
        thread, _ = self.play(self.poll())
        self.send()
        thread.join(5)
        near, far = link.pair()
        self.runner.link = near
        found = []

        def script(connection, results):
            table = diaweb.Page()
            table.feed(diaweb.fetch(connection, TARGET)[1].decode())
            found.extend(table.keys)
            connection.close()
        thread, _ = self.play(script, far)
        self.send(sample="S2", key="S2 key")
        thread.join(5)
        self.assertEqual(found, ["S1 20260102101500", "S2 key"])

    def test_the_middleware_opens_a_new_connection_for_the_report(self):
        newer_near, newer_far = link.pair()
        self.extra.append(newer_near)

        def first(connection, results):
            results.append(diaweb.fetch(connection, TARGET)[0])
            connection.close()
        thread, results = self.play(first)
        second, more = self.play(self.poll(report=True), newer_far)
        # the second thread asks for the page again and then for the report
        outcome = self.send()
        thread.join(5)
        second.join(5)
        self.assertEqual((outcome.outcome, results, more), ("accepted", [200], [200, 200]))
        self.assertEqual(self.runner.opened, 1)

    def test_no_second_connection_means_the_time_limit_of_the_wait(self):
        self.runner.wait = 0.4
        thread, _ = self.play(lambda connection, results: (diaweb.fetch(connection, TARGET), connection.close()))
        self.assertEqual(self.send().outcome, "incomplete")

    def test_a_wrong_path_or_method_does_not_count(self):
        self.runner.wait = 0.4

        def script(connection, results):
            results.append(diaweb.fetch(connection, TARGET.replace("/d/", "/wrong/"))[0])
            connection.write(b"POST /d/?page=result&StartDate=01%2F02%2F2026&EndDate=01%2F02%2F2026 HTTP/1.1\r\n"
                             b"Host: h\r\nContent-Length: 0\r\n\r\n")
            results.append(int(diaweb.read_head(connection, 2)[0].split(" ")[1]))
        thread, results = self.play(script)
        result = self.send()
        thread.join(5)
        self.assertEqual(result.outcome, "no-answer")
        self.assertEqual(results, [404, 405])
        self.assertIn("/wrong/", " ".join(result.notes))
        self.assertEqual(self.runner.taken, set())

    def test_failed_write_of_an_answer_waits_for_a_new_connection(self):
        newer_near, newer_far = link.pair()
        self.extra.append(newer_near)
        write, failed = self.near.write, []

        def broken(data):
            if not failed:
                failed.append(True)
                raise link.LinkClosed("The connection failed.")
            write(data)
        self.near.write = broken
        first, _ = self.play(lambda connection, results: diaweb.fetch(connection, TARGET))
        second, more = self.play(self.poll(), newer_far)
        outcome = self.send()
        first.join(5)
        second.join(5)
        self.assertEqual((outcome.outcome, more), ("accepted", [200, 200]))
        self.assertEqual(self.runner.taken, {"S1"})

    def test_wait_for_a_new_connection_ends_with_the_time_limit_of_the_case(self):
        def slow(seconds):
            time.sleep(min(seconds, 4))
            raise link.LinkTimeout("No middleware connected.")
        self.runner.open_link = slow
        self.runner.link.deadline = time.monotonic() + 0.5
        self.play(lambda connection, results: (diaweb.fetch(connection, TARGET), connection.close()))
        started = time.monotonic()
        with self.assertRaises(link.LimitReached):
            self.send()
        self.assertLess(time.monotonic() - started, 2)

    def test_earlier_case_is_noted(self):
        self.runner.earlier = self.runner.taken = {"S1"}
        thread, _ = self.play(self.poll(report=False))
        result = self.send()
        thread.join(5)
        self.assertEqual(result.outcome, "accepted")
        self.assertIn("earlier case", " ".join(result.notes))


if __name__ == "__main__":
    unittest.main()
