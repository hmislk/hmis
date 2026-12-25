"""One TCP connection, read byte by byte with a time limit. The analyzer can be the client or the server."""

import ipaddress
import os
import socket
import threading
import time

from . import SimError

STEP = 0.5  # the longest single wait: on Windows, Ctrl+C has no effect during a wait


class LinkTimeout(SimError):
    """Nothing arrived in time."""


class LinkClosed(SimError):
    """The other side closed the connection."""


class LimitReached(SimError):
    """The total time of a case is over. No other rule handles this, so it always ends the case."""

    def __init__(self):
        super().__init__("The time limit of the case is over.")


class Link:

    def __init__(self, sock, trace=None):
        self.sock, self.trace = sock, trace
        self.buffer = bytearray()
        self.closed = False
        self.deadline = None  # time.monotonic() at which LimitReached stops all work

    def _left(self, seconds):
        """The seconds, but not more than the time that is left for the case."""
        if self.deadline is None:
            return seconds
        left = self.deadline - time.monotonic()
        if left <= 0:
            raise LimitReached()
        return min(seconds, left)

    def _receive(self, seconds):
        """Puts what arrives into the buffer. False: nothing arrived."""
        self.sock.settimeout(seconds)
        try:
            data = self.sock.recv(4096)
        except (socket.timeout, BlockingIOError):
            return False
        except OSError as error:
            self.closed = True
            raise LinkClosed("The connection failed: %s" % error)
        if not data:
            self.closed = True
            raise LinkClosed("The other side closed the connection.")
        if self.trace:
            self.trace("received", data)
        self.buffer += data
        return True

    def read_byte(self, seconds):
        end = time.monotonic() + seconds
        while True:
            wait = self._left(STEP)
            if self.buffer:
                return self.buffer.pop(0)
            left = end - time.monotonic()
            if left <= 0:
                raise LinkTimeout("No data arrived in %.3g seconds." % seconds)
            self._receive(max(min(wait, left), 0.001))

    def _fill(self):
        """Takes what is here already, without a wait."""
        try:
            while not self.closed and self._receive(0):
                self._left(0)
        except LinkClosed:
            pass

    def is_open(self):
        self._fill()
        return not self.closed

    def drain(self):
        """Removes and gives what arrived before now."""
        self._fill()
        data = bytes(self.buffer)
        del self.buffer[:]
        return data

    def unread(self, byte):
        self.buffer.insert(0, byte)

    def write(self, data):
        if not data:
            return
        wait = max(self._left(30), 0.001)
        if self.trace:
            self.trace("sent", data)
        try:
            self.sock.settimeout(wait)
            self.sock.sendall(data)
        except OSError as error:
            self.closed = True
            if wait < 30 and isinstance(error, socket.timeout):
                raise LimitReached()  # the wait was shorter because the case ends
            raise LinkClosed("The connection failed: %s" % error)

    def pause(self, seconds):
        time.sleep(self._left(seconds))

    def close(self):
        self.closed = True
        try:
            self.sock.close()
        except OSError:
            pass


class Clock:
    """The time that is left of a limit."""

    def __init__(self, seconds):
        self.seconds, self.end = seconds, time.monotonic() + seconds

    def left(self):
        left = self.end - time.monotonic()
        if left <= 0:
            raise LinkTimeout("The time limit of %.3g seconds is over." % self.seconds)
        return left


def check_host(host, allow_remote):
    """A middleware on another computer can belong to a live system, so the user must allow it."""
    local = host == "localhost"
    if not local:
        try:
            local = ipaddress.ip_address(host).is_loopback
        except ValueError:
            local = False
    if not local and not allow_remote:
        raise SimError("The address %r is not on this computer. Make sure that it is a test system, and add "
                       "--allow-remote." % host)


def look_up(host, port, clock):
    """The addresses of a host. The system call has no time limit, so it runs in its own thread."""
    found = []

    def work():
        try:
            found.append(socket.getaddrinfo(host, port, type=socket.SOCK_STREAM))
        except Exception as error:  # raised again below, for the caller
            found.append(error)

    thread = threading.Thread(target=work, daemon=True)
    thread.start()
    while thread.is_alive():
        thread.join(min(STEP, clock.left()))
    if isinstance(found[0], Exception):
        raise found[0]
    return found[0]


def connect(host, port, timeout=10, trace=None):
    """LinkTimeout: the time was over. It is one limit for the name lookup and all addresses of the host."""
    clock, problem = Clock(timeout), None
    try:
        addresses = look_up(host, port, clock)
        for index, (family, kind, protocol, _, address) in enumerate(addresses):
            wait = clock.left() / (len(addresses) - index)  # a silent address leaves time for the next one
            sock = socket.socket(family, kind, protocol)
            try:
                sock.settimeout(wait)
                sock.connect(address)
                sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                return Link(sock, trace)
            except OSError as error:
                sock.close()
                problem = error
    except (OSError, OverflowError, UnicodeError, LinkTimeout) as error:
        problem = error
    text = "No connection to %s port %s: %s" % (host, port, problem)
    raise LinkTimeout(text) if isinstance(problem, (socket.timeout, LinkTimeout)) else SimError(text)


class Listener:

    def __init__(self, host, port):
        self.sock = socket.socket(socket.AF_INET6 if ":" in host else socket.AF_INET, socket.SOCK_STREAM)
        if os.name != "nt":  # On Windows this option lets two programs use one port.
            self.sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            self.sock.bind((host, port))
            self.sock.listen(1)
        except (OSError, OverflowError) as error:
            self.sock.close()
            raise SimError("Cannot listen on %s port %s: %s" % (host, port, error))
        self.port = self.sock.getsockname()[1]

    def accept(self, seconds=None, trace=None):
        end = None if seconds is None else time.monotonic() + seconds
        while True:
            left = STEP if end is None else min(STEP, end - time.monotonic())
            if left <= 0:
                raise LinkTimeout("No program connected in %.3g seconds." % seconds)
            try:
                self.sock.settimeout(left)
                sock, _ = self.sock.accept()
            except socket.timeout:
                continue
            except OSError as error:
                raise LinkClosed("The port was closed: %s" % error)
            sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            return Link(sock, trace)

    def close(self):
        self.sock.close()


def pair():
    """Two connected ends in this program, for tests."""
    left, right = socket.socketpair()
    return Link(left), Link(right)
