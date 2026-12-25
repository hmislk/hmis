"""Small middleware sides with one fault each, and a way to run the command line against them."""

import contextlib
import io
import threading
import time

import simulate
from ansim import SimError, astm_link, frames, hl7, hl7_link, link

HEADER = b"H|\\^&\r"
PATIENT = b"P|1\r"
END = b"L|1|N\r"


def command(*words):
    out, err = io.StringIO(), io.StringIO()
    with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
        code = simulate.main(list(words))
    return code, out.getvalue(), err.getvalue()


def order(sample):
    return b"O|1|" + sample.encode() + b"||^^^GLU|\r"


def host(connection):
    return astm_link.AstmLink(connection, astm_link.Timing(reply=2, frame=2), role="host")


def orders_answer(texts, damage=None):
    """ASTM: reads one message, then sends these records."""
    def handle(connection):
        side = host(connection)
        side.receive(5)
        side.send(texts, damage)
    return handle


def confirm_all(connection):
    """ASTM: answers ENQ and each frame with ACK, and checks nothing."""
    while True:
        byte = connection.read_byte(5)
        if byte == frames.ENQ[0]:
            connection.write(frames.ACK)
        elif byte == frames.LF[0]:
            connection.write(frames.ACK)


def hl7_answer(build):
    """HL7: reads one message, and answers with the segments that build(message) gives."""
    def handle(connection):
        message = hl7.parse(hl7_link.read_frame(connection, 5)[0].decode())
        connection.write(hl7_link.wrap(("\r".join(build(message)) + "\r").encode()))
    return handle


def run_against(handle, *words):
    """Runs "send" with these words against handle(connection). Gives code, output, errors, connections."""
    listener, connections = link.Listener("127.0.0.1", 0), []

    def serve():
        while True:
            try:
                connection = listener.accept()
            except SimError:
                return
            connections.append(connection)
            try:
                handle(connection)
            except SimError:
                pass
            connection.close()

    thread = threading.Thread(target=serve, daemon=True)
    thread.start()
    started = time.monotonic()
    code, out, err = command("send", *words, "--port", str(listener.port))
    seconds = time.monotonic() - started
    listener.close()
    thread.join(10)
    return code, out, err, len(connections), seconds
