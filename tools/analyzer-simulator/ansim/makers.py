"""The maker protocols: a format of the maker of the analyzer, not ASTM and not HL7.

Each maker protocol has one module with three classes: Profile, Runner and Peer. This file lists the modules,
and it has the parts that all of them use: the profile base class and the base class of the test peer.
A profile whose protocol is in MODULES is read, run and answered by its module. The other profiles use
profile.Profile, runner.Runner and peer.Peer.
"""

import importlib
import re

from . import SimError, profile as base
from .link import LinkClosed, LinkTimeout
from .profile import NEEDED_CASES, OUTCOMES, Values, check_keys, fill

# protocol name -> module
MODULES = {
    "autobio": "ansim.autobio",
    "diaweb": "ansim.diaweb",
    "dimension": "ansim.dimension",
}

CONNECTION_ROLES = ("client", "server")
SESSIONS = ("keep", "message")
LIST_MARK = re.compile(r"<<(\w+)>>")

base.KEYS.update({
    "maker": ({"analyzerType", "title", "protocol", "specification", "connection", "tests", "messages", "peer",
               "cases"}, {"defaults", "testList", "notes", "notVerified"}),
})


def module(protocol):
    """The module of a maker protocol, or None for ASTM and HL7."""
    return importlib.import_module(MODULES[protocol]) if protocol in MODULES else None


def profile_class(data):
    found = module(data.get("protocol")) if isinstance(data, dict) else None
    return found.Profile if found else base.Profile


def runner_class(chosen):
    from . import runner
    found = module(chosen.protocol)
    return found.Runner if found else runner.Runner


def peer_class(chosen):
    from . import peer
    found = module(chosen.protocol)
    return found.Peer if found else peer.Peer


class MakerProfile(base.Profile):
    """A profile of a maker protocol. The module of the protocol sets the class variables.

    The part with the name of the protocol has the settings of the engine. "tests" are the test codes of the
    analyzer, and "testList" says how a message has them. The messages are lists of texts, and the layout of
    one text is the layout of the format of the maker.
    """

    PROTOCOL = None
    OPTIONS = (set(), set())   # the keys of the settings of the engine: needed, optional
    PEER_KINDS = set()         # the answers that the test peer can build
    PEER_MARKS = {}            # values for the marks that only the peer fills in

    def __init__(self, name, data):
        self.name, self.data = name, data
        base.KEYS[self.PROTOCOL] = self.OPTIONS
        base.KEYS["maker " + self.PROTOCOL] = (base.KEYS["maker"][0] | {self.PROTOCOL}, base.KEYS["maker"][1])
        check_keys("maker " + self.PROTOCOL, data, "Profile %s" % name)
        if data["protocol"] != self.PROTOCOL:
            raise SimError("Profile %s: the protocol must be %s." % (name, self.PROTOCOL))
        for part in ("specification", "connection", self.PROTOCOL):
            check_keys(part, data[part], "Profile %s, %s" % (name, part))
        self.protocol, self.codec = self.PROTOCOL, None
        self.connection, self.options = data["connection"], data[self.PROTOCOL]
        self.cases, self.tests = data["cases"], {test["code"]: test for test in data["tests"]}
        self.check()

    # ---- check ----

    def check(self):
        where = "Profile %s" % self.name
        for value, allowed in ((self.connection["role"], CONNECTION_ROLES), (self.connection["session"], SESSIONS)):
            if value not in allowed:
                raise SimError("%s: %r must be one of: %s." % (where, value, ", ".join(allowed)))
        if set(self.data["peer"]) != self.PEER_KINDS:
            raise SimError("%s: \"peer\" needs %s." % (where, ", ".join(sorted(self.PEER_KINDS))))
        self.check_options(where)
        missing = [case for case in NEEDED_CASES if case not in self.cases]
        if missing:
            raise SimError("%s has no case: %s. When the format cannot carry it, write notPossible with the reason."
                           % (where, ", ".join(missing)))
        for case_id, case in self.cases.items():
            if "notPossible" in case:
                if not case["notPossible"] or set(case) != {"notPossible"}:
                    raise SimError("%s, case %s: write only the reason in notPossible." % (where, case_id))
                continue
            check_keys("case", case, "%s, case %s" % (where, case_id))
            if not set(self.expected(case_id)) <= OUTCOMES:
                raise SimError("%s, case %s: unknown outcome in expect." % (where, case_id))
            self.check_defects(case_id, "%s, case %s" % (where, case_id))
            if not isinstance(case["steps"], list) or not case["steps"]:
                raise SimError("%s, case %s: steps needs one step or more. When the format cannot carry the case, "
                               "write notPossible with the reason." % (where, case_id))
            for step in case["steps"]:
                check_keys("step", step, "%s, case %s, step" % (where, case_id))
                self.check_sample(case_id, step, "%s, case %s" % (where, case_id))
            self.build(case_id, Values())
        for kind in self.data["peer"]:
            self.build_peer(kind, "1", "1", Values(), **self.PEER_MARKS)

    def check_options(self, where):
        """The module of the protocol checks its own settings here."""

    # ---- build ----

    def escape(self, text):
        """A value in a message. The module of the protocol hides its own marks."""
        return text

    def render(self, layout, values, results):
        """layout: texts, and {"each": [texts]} for the texts of each result.

        <<NAME>> is the place of a list of the results. NAME is a key of "testList", and the rule has "item" and
        "join". {{count}} is the number of the results.
        """
        for result in results:
            if result.get("test") not in self.tests:
                raise SimError("Profile %s has no test %r." % (self.name, result.get("test")))
        values = dict(values, count=len(results))

        def mixed(number, result):
            return dict(dict(values, **self.tests[result["test"]]), n=number, **{
                key: item for key, item in result.items() if key != "test"})

        rules, lists = self.data.get("testList", {}), {}

        def listed(name):
            if name not in rules:
                raise SimError("Profile %s: <<%s>> is not a key of testList." % (self.name, name))
            if name not in lists:
                rule = rules[name]
                lists[name] = rule["join"].join(fill(rule["item"], mixed(number, result), self.escape)
                                                for number, result in enumerate(results, 1))
            return lists[name]

        def text(item):
            return LIST_MARK.sub(lambda mark: listed(mark.group(1)), fill(item, values, self.escape))

        records = []
        for item in layout:
            if isinstance(item, str):
                records.append(text(item))
                continue
            for number, result in enumerate(results, 1):
                records += [fill(each, mixed(number, result), self.escape) for each in item["each"]]
        return records

    def build_peer(self, kind, sample, answered, run, **marks):
        """An answer of the test peer. marks: more values for the layout, such as the numbers of the request."""
        results = [{"test": code} for code in self.tests]
        values = dict(self.common(run, sample), answeredId=answered, **marks)
        return self.render(self.data["peer"][kind], values, results)

    def read(self, kind, message):
        raise SimError("The module of the protocol %s reads its messages itself." % self.PROTOCOL)


class MakerPeer:
    """The test peer of a maker protocol. It follows the format of the maker. It sends nothing to a server.

    The module of the protocol writes talk(link). It handles one connection until the other side closes it.
    """

    def __init__(self, profile, values, say=print, fault=None, wait=None):
        if fault in ("busy", "nak"):
            raise SimError("The fault %s is for ASTM profiles only." % fault)
        self.profile, self.values, self.say, self.fault, self.wait = profile, values, say, fault, wait
        self.received = []   # one entry for each message that the peer read
        self.served = 0      # connections that are over

    def serve(self, link):
        try:
            if self.fault == "silent":
                while True:
                    self.ignore(link)
            self.talk(link)
        except LinkClosed:
            pass
        finally:
            link.close()
            self.served += 1

    def talk(self, link):
        raise NotImplementedError

    @staticmethod
    def ignore(link):
        try:
            link.read_byte(0.5)
        except LinkTimeout:
            pass

    def say_read(self, sample, items):
        """items: (name, value) pairs."""
        self.say("  peer read: sample %s, %s" % (sample, ", ".join("%s %s" % item for item in items)))
