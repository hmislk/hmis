"""TCP: both roles, on a free port of this computer."""

import os
import socket
import sys
import time
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from ansim import SimError, link  # noqa: E402


class Tcp(unittest.TestCase):

    def test_client_and_server(self):
        listener = link.Listener("127.0.0.1", 0)
        traced = []
        client = link.connect("127.0.0.1", listener.port, trace=lambda way, data: traced.append((way, data)))
        server = listener.accept(5)
        client.write(b"ab")
        self.assertEqual([server.read_byte(2), server.read_byte(2)], [97, 98])
        server.write(b"c")
        self.assertEqual(client.read_byte(2), 99)
        self.assertEqual(traced, [("sent", b"ab"), ("received", b"c")])
        server.close()
        with self.assertRaises(link.LinkClosed):
            client.read_byte(2)
        client.close()
        listener.close()

    def test_timeouts(self):
        listener = link.Listener("127.0.0.1", 0)
        with self.assertRaises(link.LinkTimeout):
            listener.accept(0.1)
        client = link.connect("127.0.0.1", listener.port)
        with self.assertRaises(link.LinkTimeout):
            client.read_byte(0.1)
        client.close()
        listener.close()

    def test_long_wait_has_short_steps(self):
        """On Windows, Ctrl+C has no effect during one long wait."""
        class Sock:
            waits = []

            def settimeout(self, seconds):
                self.waits.append(seconds)

            def recv(self, size):
                time.sleep(self.waits[-1])
                raise socket.timeout()

        with self.assertRaises(link.LinkTimeout):
            link.Link(Sock()).read_byte(1.2)
        self.assertGreaterEqual(len(Sock.waits), 3)
        self.assertLessEqual(max(Sock.waits), 0.5)

    def test_closed_connection_is_seen_before_the_next_write(self):
        near, far = link.pair()
        self.assertTrue(near.is_open())
        far.write(b"a")
        far.close()
        time.sleep(0.05)
        self.assertFalse(near.is_open())
        near.close()

    def test_limit_of_a_case(self):
        near, far = link.pair()
        far.write(b"x" * 10)
        near.deadline = time.monotonic() - 1
        with self.assertRaises(link.LimitReached):
            near.read_byte(5)
        near.close()
        far.close()

    def test_blocked_write_ends_with_the_case(self):
        class Sock:
            def settimeout(self, seconds):
                self.seconds = seconds

            def sendall(self, data):
                time.sleep(min(self.seconds, 0.2))
                raise socket.timeout("timed out")

        near = link.Link(Sock())
        with self.assertRaises(link.LinkClosed):
            near.write(b"x")
        near = link.Link(Sock())
        near.deadline = time.monotonic() + 0.1
        with self.assertRaises(link.LimitReached):
            near.write(b"x")
        self.assertTrue(near.closed)

    def test_name_lookup_is_inside_the_time_limit(self):
        def slow(*args, **kwargs):
            time.sleep(1.5)
            raise socket.gaierror("no such name")

        started = time.monotonic()
        with mock.patch.object(socket, "getaddrinfo", slow):
            with self.assertRaises(link.LinkTimeout):
                link.connect("mwsim.invalid", 5000, timeout=0.2)
        self.assertLess(time.monotonic() - started, 1)

    def test_wrong_name_is_no_timeout(self):
        for error in (socket.gaierror("no such name"), UnicodeError("label empty"), OverflowError("port")):
            with mock.patch.object(socket, "getaddrinfo", side_effect=error):
                with self.assertRaises(SimError) as problem:
                    link.connect("mwsim.invalid", 5000, timeout=2)
            self.assertNotIsInstance(problem.exception, link.LinkTimeout)

    def connect_to_three(self, answers):
        """Connects to a name with three addresses. answers: "silent", "refused" or "open" for each address."""
        tried = []

        class Sock:
            def __init__(self, *args):
                self.closed = False
                tried.append(self)

            def settimeout(self, seconds):
                self.seconds = seconds

            def setsockopt(self, *args):
                pass

            def connect(self, address):
                if answers[address[0]] == "silent":
                    time.sleep(self.seconds)
                    raise socket.timeout("timed out")
                if answers[address[0]] == "refused":
                    raise ConnectionRefusedError("refused")

            def close(self):
                self.closed = True

        found = [(socket.AF_INET, socket.SOCK_STREAM, 0, "", (number, 5000)) for number in range(3)]
        with mock.patch.object(socket, "getaddrinfo", return_value=found), mock.patch.object(socket, "socket", Sock):
            try:
                result = link.connect("mwsim.invalid", 5000, timeout=0.6)
            except SimError as error:
                result = error
        return result, tried

    def test_all_addresses_share_one_time_limit(self):
        started = time.monotonic()
        result, tried = self.connect_to_three(["silent"] * 3)
        self.assertLess(time.monotonic() - started, 1)
        self.assertIsInstance(result, link.LinkTimeout)
        self.assertEqual([sock.closed for sock in tried], [True] * 3)

    def test_next_address_gets_its_turn(self):
        result, tried = self.connect_to_three(["silent", "refused", "open"])
        self.assertIsInstance(result, link.Link)
        self.assertEqual([sock.closed for sock in tried], [True, True, False])
        result, _ = self.connect_to_three(["refused"] * 3)
        self.assertNotIsInstance(result, link.LinkTimeout)
        self.assertIn("refused", str(result))

    def test_nobody_listens(self):
        listener = link.Listener("127.0.0.1", 0)
        port = listener.port
        listener.close()
        with self.assertRaises(SimError):
            link.connect("127.0.0.1", port, timeout=1)

    def test_only_this_computer_without_permission(self):
        for host in ("127.0.0.1", "localhost", "::1"):
            link.check_host(host, False)
        for host in ("example.invalid", "0.0.0.0", ""):
            with self.assertRaises(SimError):
                link.check_host(host, False)
        link.check_host("example.invalid", True)


if __name__ == "__main__":
    unittest.main()
