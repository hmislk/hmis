"""Runs a profile on TCP against a restated middleware."""

import threading
import unittest
from datetime import datetime

from ansim import link, profile
from ansim.runner import PASSED, Runner

SAMPLE, UNKNOWN = "990000001", "999999999"


class MiddlewareTest(unittest.TestCase):
    profile_name = None

    def setUp(self):
        self.profile = profile.load(self.profile_name)
        self.listener = link.Listener("127.0.0.1", 0)
        self.lines = []
        self.runner = Runner(self.profile, lambda left: link.connect("127.0.0.1", self.listener.port),
                             profile.Values(SAMPLE, UNKNOWN, datetime(2026, 1, 2, 10, 15)), say=self.lines.append,
                             wait=1, middleware=self.profile.data["specification"]["middleware"][0])
        self.thread = threading.Thread(target=self.accept_all, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.finish()

    def finish(self):
        """Ends the connection, so that the middleware is ready with all bytes."""
        self.runner.close()
        self.listener.close()
        self.thread.join(10)
        self.assertFalse(self.thread.is_alive())

    def accept_all(self):
        while True:
            try:
                connection = self.listener.accept()
            except link.LinkClosed:
                return
            self.middleware.run(connection)

    def run_case(self, case_id, verdict=PASSED):
        self.assertEqual(self.runner.run(case_id), verdict, "\n".join(self.lines))
        self.finish()
        return "\n".join(self.lines)
