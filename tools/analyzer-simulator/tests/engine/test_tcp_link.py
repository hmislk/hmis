"""TCP: both roles, on a free port of this computer."""

import os
import socket
import sys
import time
import unittest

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
