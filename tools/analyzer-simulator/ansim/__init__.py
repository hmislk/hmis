"""Analyzer simulator: talks to a middleware program as a lab analyzer does."""

import os

TOOL_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


class SimError(Exception):
    """A problem that stops the run. The text is for the person who runs the tool."""
