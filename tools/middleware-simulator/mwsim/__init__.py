"""Middleware simulator: sends what the installed lab middleware sends, and compares the results."""

import os

TOOL_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REPO_DIR = os.path.dirname(os.path.dirname(TOOL_DIR))


class SimError(Exception):
    """A problem that stops the run. The text is for the person who runs the tool."""
