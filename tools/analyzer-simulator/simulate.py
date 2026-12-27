#!/usr/bin/env python3
"""Analyzer simulator. See README.md in this folder.

  simulate.py list [PROFILE]             show the profiles, or the cases of one profile
  simulate.py show PROFILE CASE          show the messages of a case; no connection
  simulate.py try PROFILE [CASE ...]     run cases against the test peer in this program
  simulate.py send PROFILE CASE ...      connect to a middleware and run cases
  simulate.py serve PROFILE CASE ...     wait for a middleware to connect, then run cases
  simulate.py peer PROFILE               be the middleware side, to test the simulator or an analyzer
"""

import argparse
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from ansim import SimError, link, makers, peer, profile, wire  # noqa: E402
from ansim.runner import FAILED, KNOWN, PASSED  # noqa: E402


def values(args):
    return profile.Values(args.sample, args.unknown_sample)


def tracer(args):
    if not args.trace:
        return None

    def show(way, data):
        for line in wire.visible(data).split("\n"):
            print("    %s %s" % ("-->" if way == "sent" else "<--", line), flush=True)
    return show


def choose(chosen, wanted):
    if wanted == ["all"] or not wanted:
        wanted = list(chosen.cases)
    for case_id in wanted:
        if not chosen.possible(case_id):
            print("\n%s: not possible. %s" % (case_id, chosen.cases[case_id]["notPossible"]))
    possible = [case_id for case_id in wanted if chosen.possible(case_id)]
    if not possible:
        raise SimError("There is no case to run.")
    return possible


def run_cases(chosen, cases, open_link, args, after=None):
    runner = makers.runner_class(chosen)(chosen, open_link, values(args), wait=args.wait, limit=args.limit,
                    middleware=getattr(args, "middleware", None))
    found = []
    try:
        for case_id in cases:
            found.append(runner.run(case_id))
            if after:
                after(runner)
    finally:
        runner.close()
    word, code = ("FAILED", 1) if FAILED in found else ("KNOWN DEFECTS", 3) if KNOWN in found else ("PASSED", 0)
    print("\n%s: %d passed, %d known defect(s), %d failed." % (
        word, found.count(PASSED), found.count(KNOWN), found.count(FAILED)))
    return code


def command_list(args):
    if not args.profile:
        for name in profile.names():
            one = profile.load(name)
            print("%-14s %-22s %-5s TCP %-7s %s" % (name, one.data["analyzerType"], one.protocol,
                                                    one.connection["role"], one.data["title"]))
        return 0
    one = profile.load(args.profile)
    print("%s (analyzer type %s)\nMiddleware: %s" % (
        one.data["title"], one.data["analyzerType"], ", ".join(one.data["specification"]["middleware"])))
    print("The analyzer is the TCP %s. Port %d, if you give no other port.\n" % (
        one.connection["role"], one.connection["port"]))
    for case_id, case in one.cases.items():
        print("%-30s %s" % (case_id, case.get("title") or "NOT POSSIBLE. " + case["notPossible"]))
    for title, key in (("Notes", "notes"), ("Not verified", "notVerified")):
        if one.data.get(key):
            print("\n%s:\n- %s" % (title, "\n- ".join(one.data[key])))
    return 0


def command_show(args):
    one = profile.load(args.profile)
    messages = one.build(args.case, values(args))
    for number, message in enumerate(messages, 1):
        print("Message %d of %d" % (number, len(messages)))
        for record in message.records:
            print("  " + record)
    return 0


def command_try(args):
    one = profile.load(args.profile)
    cases = choose(one, args.cases)
    lines = []
    helper = makers.peer_class(one)(one, values(args), say=lines.append, fault=args.fault, wait=args.wait)

    def show_peer(runner):
        """Closes the connection, so that the peer is ready with the case, and shows what it read."""
        runner.close()
        end = time.monotonic() + 5
        while helper.served < runner.opened and time.monotonic() < end:
            time.sleep(0.01)
        print("\n".join(lines) or "  peer read: nothing")
        del lines[:]

    listener = link.Listener("127.0.0.1", 0)
    thread = peer.start(helper, listener)
    try:
        def open_link(left):
            return link.connect("127.0.0.1", listener.port, min(left, 10), tracer(args))
        return run_cases(one, cases, open_link, args,
                         after=show_peer)
    finally:
        listener.close()
        thread.join(2)


def command_send(args):
    one = profile.load(args.profile)
    link.check_host(args.host, args.allow_remote)
    if args.middleware:
        one.check_middleware(args.middleware)
    port = args.port or one.connection["port"]
    print("Connects to %s port %d as %s." % (args.host, port, one.data["analyzerType"]))
    return run_cases(one, choose(one, args.cases),
                     lambda left: link.connect(args.host, port, min(left, 10), tracer(args)), args)


def command_serve(args):
    one = profile.load(args.profile)
    link.check_host(args.bind, args.allow_remote)
    if args.middleware:
        one.check_middleware(args.middleware)
    cases = choose(one, args.cases)
    listener = link.Listener(args.bind, args.port if args.port is not None else one.connection["port"])
    print("Waits for the middleware on %s port %d, as %s. Ctrl+C stops." % (
        args.bind, listener.port, one.data["analyzerType"]), flush=True)
    if one.connection["role"] != "server":
        print("Note: this analyzer is normally the TCP client. Use send for its own middleware.", flush=True)
    try:
        return run_cases(one, cases, lambda left: listener.accept(left, tracer(args)), args)
    finally:
        listener.close()


def command_peer(args):
    one = profile.load(args.profile)
    helper = makers.peer_class(one)(one, values(args), say=lambda text: print(text, flush=True), fault=args.fault,
                                    wait=args.wait)
    if args.connect:
        host, _, port = args.connect.rpartition(":")
        if not port.isdigit():
            raise SimError("--connect needs HOST:PORT.")
        link.check_host(host.strip("[]"), args.allow_remote)
        helper.serve(link.connect(host.strip("[]"), int(port), trace=tracer(args)))
        return 0
    listener = link.Listener("127.0.0.1", args.port if args.port is not None else one.connection["port"])
    print("The test peer waits on 127.0.0.1 port %d. Ctrl+C stops." % listener.port, flush=True)
    try:
        peer.serve_all(helper, listener, once=args.once, trace=tracer(args))
    finally:
        listener.close()
    return 0


def port_number(text):
    number = int(text)
    if not 0 <= number <= 65535:
        raise ValueError(text)
    return number


def seconds(text):
    number = float(text)
    if not 0 < number < 86400:
        raise ValueError(text)
    return number


def main(argv=None):
    if hasattr(sys.stdout, "reconfigure"):  # a Windows console cannot show every character
        sys.stdout.reconfigure(errors="backslashreplace")
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", metavar="COMMAND")
    commands.required = True

    samples = argparse.ArgumentParser(add_help=False)
    samples.add_argument("--sample", default="990000001", help="sample number for the cases (default %(default)s)")
    samples.add_argument("--unknown-sample", default="999999999", help="a sample number that the system does not have")
    running = argparse.ArgumentParser(add_help=False, parents=[samples])
    running.add_argument("--trace", action="store_true", help="show all bytes")
    running.add_argument("--wait", type=seconds, metavar="SECONDS", help="time limit for each answer, in place of the "
                                                                         "limits of the profile")
    limited = argparse.ArgumentParser(add_help=False)
    limited.add_argument("--limit", type=seconds, default=120, metavar="SECONDS",
                         help="total time of one case, with the wait for the connection (default %(default)s)")
    tested = argparse.ArgumentParser(add_help=False)
    tested.add_argument("--middleware", metavar="NAME", help="the middleware program that you test; its known defects "
                                                             "are shown apart from the failures")
    remote = argparse.ArgumentParser(add_help=False)
    remote.add_argument("--allow-remote", action="store_true",
                        help="allow an address that is not on this computer; use it for a test system only")
    fault = argparse.ArgumentParser(add_help=False)
    fault.add_argument("--fault", choices=sorted(peer.FAULTS), help="what the test peer does wrong: "
                       + "; ".join("%s = %s" % item for item in sorted(peer.FAULTS.items())))

    part = commands.add_parser("list", help="show the profiles, or the cases of one profile")
    part.add_argument("profile", nargs="?")
    part.set_defaults(call=command_list)
    part = commands.add_parser("show", parents=[samples], help="show the messages of a case")
    part.add_argument("profile")
    part.add_argument("case")
    part.set_defaults(call=command_show)
    part = commands.add_parser("try", parents=[running, limited, fault], help="run cases against the test peer")
    part.add_argument("profile")
    part.add_argument("cases", nargs="*", metavar="CASE")
    part.set_defaults(call=command_try)
    part = commands.add_parser("send", parents=[running, limited, tested, remote],
                               help="connect to a middleware and run cases")
    part.add_argument("profile")
    part.add_argument("cases", nargs="+", metavar="CASE", help="one or more cases, or all")
    part.add_argument("--host", default="127.0.0.1")
    part.add_argument("--port", type=port_number, help="port of the middleware")
    part.set_defaults(call=command_send)
    part = commands.add_parser("serve", parents=[running, limited, tested, remote],
                               help="wait for a middleware, then run cases")
    part.add_argument("profile")
    part.add_argument("cases", nargs="+", metavar="CASE", help="one or more cases, or all")
    part.add_argument("--bind", default="127.0.0.1", help="address to listen on (default %(default)s)")
    part.add_argument("--port", type=port_number, help="port to listen on; 0 takes a free port")
    part.set_defaults(call=command_serve)
    part = commands.add_parser("peer", parents=[running, remote, fault], help="be the middleware side")
    part.add_argument("profile")
    part.add_argument("--port", type=port_number, help="port to listen on; 0 takes a free port")
    part.add_argument("--connect", metavar="HOST:PORT", help="connect to an analyzer in place of a port to listen on")
    part.add_argument("--once", action="store_true", help="stop after one connection")
    part.set_defaults(call=command_peer)

    args = parser.parse_args(argv)
    try:
        return args.call(args)
    except SimError as problem:
        print("ERROR: %s" % problem, file=sys.stderr)
        return 2
    except KeyboardInterrupt:
        print("Stopped.", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
