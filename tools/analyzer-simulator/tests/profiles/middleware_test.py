"""Runs a profile on TCP against a restated middleware."""

import threading
import time
import unittest
from datetime import datetime

from ansim import link, makers, profile
from ansim.runner import PASSED

SAMPLE, UNKNOWN = "990000001", "999999999"


class MiddlewareTest(unittest.TestCase):
    profile_name = None

    def setUp(self):
        self.profile = profile.load(self.profile_name)
        self.listener = link.Listener("127.0.0.1", 0)
        self.lines, self.served = [], 0
        self.runner = makers.runner_class(self.profile)(
            self.profile, lambda left: link.connect("127.0.0.1", self.listener.port),
            profile.Values(SAMPLE, UNKNOWN, datetime(2026, 1, 2, 10, 15)), say=self.lines.append,
            wait=1, middleware=self.profile.data["specification"]["middleware"][0])
        self.thread = threading.Thread(target=self.accept_all, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.finish()

    def finish(self):
        """Ends the connection, so that the middleware is ready with all bytes."""
        self.runner.close()
        # A middleware that sends no answer lets the analyzer close at once. The port must stay open until the
        # middleware has taken each connection, or the system drops the bytes that wait on it.
        end = time.monotonic() + 5
        while self.served < self.runner.opened and time.monotonic() < end:
            time.sleep(0.01)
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
            self.served += 1

    def run_case(self, case_id, verdict=PASSED):
        self.assertEqual(self.runner.run(case_id), verdict, "\n".join(self.lines))
        self.finish()
        return "\n".join(self.lines)
