"""HTTP engine: a request from the analyzer, the answer of the middleware, and the server side of the test peer."""

import os
import socket
import sys
import threading
import time
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, http_link, link  # noqa: E402


def answer(status="200 OK", body=b"done", extra=b"", length=True):
    head = b"HTTP/1.1 " + status.encode() + b"\r\n" + extra
    if length:
        head += b"Content-Length: " + str(len(body)).encode() + b"\r\n"
    return head + b"\r\n" + body


class Request(unittest.TestCase):

    def test_post_has_length_type_and_host(self):
        data = http_link.build_request("POST /", "127.0.0.1:9000", b"a=1&b=2")
        self.assertEqual(data, b"POST / HTTP/1.1\r\nHost: 127.0.0.1:9000\r\n"
                               b"Content-Type: application/x-www-form-urlencoded\r\n"
                               b"Content-Length: 7\r\nConnection: close\r\n\r\na=1&b=2")

    def test_get_has_no_body_and_no_type(self):
        data = http_link.build_request("GET /?a=1", "h:1", b"")
        self.assertEqual(data, b"GET /?a=1 HTTP/1.1\r\nHost: h:1\r\nConnection: close\r\n\r\n")


class Pair(unittest.TestCase):

    def setUp(self):
        left, right = socket.socketpair()
        self.near, self.far = link.Link(left), link.Link(right)

    def tearDown(self):
        self.near.close()
        self.far.close()

    def ask(self, reply, seconds=1.0, close=False, pause=0.0):
        """Sends a request on near; the far side reads it and then sends reply."""
        seen = []

        def other():
            seen.append(http_link.read_request(self.far, 5))
            for part in (reply if isinstance(reply, list) else [reply]):
                if part:
                    self.far.write(part)
                time.sleep(pause)
            if close:
                self.far.close()

        thread = threading.Thread(target=other, daemon=True)
        thread.start()
        report = http_link.exchange(self.near, http_link.build_request("POST /", "h:1", b"a=1"), seconds)
        thread.join(5)
        self.assertEqual((seen[0].method, seen[0].target, seen[0].body), ("POST", "/", b"a=1"))
        return report


class Exchange(Pair):

    def test_200_is_accepted(self):
        report = self.ask(answer())
        self.assertEqual((report.outcome, report.status), ("accepted", 200))

    def test_other_2xx_is_accepted(self):
        self.assertEqual(self.ask(answer("204 No Content", b"")).outcome, "accepted")

    def test_error_status_is_refused(self):
        for status in ("405 Method Not Allowed", "400 Bad Request", "500 Internal Server Error", "302 Found"):
            report = self.ask(answer(status, b""))
            self.assertEqual(report.outcome, "refused", status)
            self.assertIn(status[:3], " ".join(report.notes))

    def test_answer_in_small_parts(self):
        data = answer()
        self.assertEqual(self.ask([data[:5], data[5:20], data[20:]], pause=0.05).outcome, "accepted")

    def test_answer_with_no_length_ends_when_the_connection_closes(self):
        self.assertEqual(self.ask(answer(length=False), close=True).outcome, "accepted")

    def test_answer_with_no_length_and_open_connection_ends_after_a_short_wait(self):
        started = time.monotonic()
        report = self.ask(answer(length=False), seconds=5)
        self.assertEqual(report.outcome, "accepted")
        self.assertLess(time.monotonic() - started, 3)

    def test_chunked_answer(self):
        reply = b"HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\ndone\r\n0\r\n\r\n"
        self.assertEqual(self.ask(reply).outcome, "accepted")

    def test_chunk_that_is_too_long_is_not_read(self):
        report = self.ask(b"HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nFFFFFFF\r\nabc")
        self.assertEqual(report.outcome, "not-readable")

    def test_chunk_must_end_with_cr_lf(self):
        reply = b"HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n1\r\nxJUNK\r\n0\r\n\r\n"
        self.assertEqual(self.ask(reply).outcome, "not-readable")

    def test_chunk_size_that_is_too_big(self):
        reply = b"HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nFFFFFFFF\r\n"
        self.assertEqual(self.ask(reply).outcome, "not-readable")

    def test_length_that_is_not_a_number_is_not_readable(self):
        for length in (b"\xb2", b"1" * 4301, b"-1", b"99999999999999999999", b""):
            reply = b"HTTP/1.1 200 OK\r\nContent-Length: " + length + b"\r\n\r\n"
            report = self.ask(reply)
            self.assertEqual(report.outcome, "not-readable", length[:20])

    def test_answer_that_is_not_http(self):
        report = self.ask(b"hello there\r\n\r\n")
        self.assertEqual(report.outcome, "not-readable")
        self.assertIn("hello", " ".join(report.notes))

    def test_status_that_is_not_a_number(self):
        self.assertEqual(self.ask(b"HTTP/1.1 OK fine\r\nContent-Length: 0\r\n\r\n").outcome, "not-readable")

    def test_connection_closed_with_no_answer(self):
        self.assertEqual(self.ask(b"", close=True).outcome, "no-answer")

    def test_silence(self):
        started = time.monotonic()
        self.assertEqual(self.ask(b"", seconds=0.3).outcome, "no-answer")
        self.assertLess(time.monotonic() - started, 2)

    def test_answer_that_stops_in_the_head(self):
        self.assertEqual(self.ask(b"HTTP/1.1 200 OK\r\nContent-Le", seconds=0.3).outcome, "no-answer")

    def test_answer_that_stops_in_the_body(self):
        report = self.ask(b"HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nabc", seconds=0.3)
        self.assertEqual(report.outcome, "no-answer")
        self.assertIn("3 of 10", " ".join(report.notes))


class Server(Pair):
    """The side of the test peer."""

    def send(self, data):
        self.near.write(data)
        return http_link.read_request(self.far, 1)

    def test_post_with_body(self):
        request = self.send(http_link.build_request("POST /x", "h", b"a=%C3%A9"))
        self.assertEqual((request.method, request.target, request.body, request.problems),
                         ("POST", "/x", b"a=%C3%A9", []))
        self.assertEqual(request.headers["content-type"], "application/x-www-form-urlencoded")

    def test_request_in_small_parts(self):
        data = http_link.build_request("POST /", "h", b"abcdef")
        self.near.write(data[:10])
        thread = threading.Timer(0.1, lambda: self.near.write(data[10:]))
        thread.start()
        self.assertEqual(http_link.read_request(self.far, 2).body, b"abcdef")
        thread.join()

    def test_post_without_length_is_reported(self):
        request = self.send(b"POST / HTTP/1.1\r\nHost: h\r\n\r\n")
        self.assertEqual(request.body, b"")
        self.assertIn("Content-Length", " ".join(request.problems))

    def test_header_names_do_not_depend_on_case(self):
        request = self.send(b"POST / HTTP/1.1\r\nhost: h\r\ncontent-LENGTH: 3\r\n\r\nabc")
        self.assertEqual(request.body, b"abc")

    def test_text_that_is_no_request(self):
        with self.assertRaises(SimError):
            self.send(b"hello\r\n\r\n")

    def test_nothing_arrives(self):
        with self.assertRaises(link.LinkTimeout):
            http_link.read_request(self.far, 0.2)

    def test_answer_of_the_peer_is_read_by_the_client(self):
        http_link.write_response(self.far, 405, "Method Not Allowed")
        status, reason, body = http_link.read_response(self.near, 1)[:3]
        self.assertEqual((status, reason, body), (405, "Method Not Allowed", b""))
        http_link.write_response(self.far, 200, "OK", b"Response received")
        self.assertEqual(http_link.read_response(self.near, 1)[2], b"Response received")


if __name__ == "__main__":
    unittest.main()
