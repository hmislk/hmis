"""Profile humalyte: the messages must be readable with the rules of the middleware HumaLyte."""

import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.dirname(os.path.dirname(HERE))]

from lyte_cases import LyteCases  # noqa: E402
from middleware_test import MiddlewareTest  # noqa: E402


class HumaLyte(LyteCases, MiddlewareTest):
    profile_name = "humalyte"


if __name__ == "__main__":
    unittest.main()
