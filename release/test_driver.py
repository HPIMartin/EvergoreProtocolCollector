import atexit
import hashlib
import json
import os
import re
import shutil
import signal
import socket
import sqlite3
import subprocess
import sys
import time
import unittest
from pathlib import Path

from process_group import is_alive, members_of, stop_group
from report import NO_DEVIATION
from temp_directories import temp_directory

RELEASE_DIR = Path(__file__).resolve().parent

MEMBERS = {
    "Älf Beispiel": {
        "bank_placement": 500,
        "bank_withdrawl": 100,
        "storage_placement": 10.5,
        "storage_withdrawl": 2.5,
        "storage_donation": 0.5,
        "storage_craft_subsidy": 0.25,
    },
    "Bob": {
        "bank_placement": 70,
        "bank_withdrawl": 0,
        "storage_placement": 1.4,
        "storage_withdrawl": 0.6,
        "storage_donation": 0.0,
        "storage_craft_subsidy": 0.0,
    },
}


def free_port():
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        return probe.getsockname()[1]


def free_ports():
    with socket.socket() as first, socket.socket() as second:
        first.bind(("127.0.0.1", 0))
        second.bind(("127.0.0.1", 0))
        return first.getsockname()[1], second.getsockname()[1]


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def stored_rows(path):
    connection = sqlite3.connect(path)
    try:
        return sorted(
            connection.execute("SELECT key, value FROM metaInformation WHERE key NOT LIKE 'sums_recomputed_at_%'")
        )
    finally:
        connection.close()


def helper_commands(group):
    commands = []
    for pid in members_of(group):
        try:
            arguments = Path(f"/proc/{pid}/cmdline").read_text(encoding="utf-8").split("\0")
        except OSError:
            continue
        if len(arguments) > 3 and arguments[2].endswith("compare_sides.py"):
            commands.append(arguments[3])
    return commands


def files_under(root, skipping):
    return sorted(
        str(path.relative_to(root))
        for path in Path(root).rglob("*")
        if skipping not in path.relative_to(root).parts
    )


STARTED_DRIVERS = []
LAYOUTS = []


def interrupt(signum, frame):
    raise KeyboardInterrupt


def stop_what_tests_left_running():
    for signum in (signal.SIGINT, signal.SIGTERM, signal.SIGHUP):
        signal.signal(signum, signal.SIG_IGN)
    for driver in STARTED_DRIVERS:
        if driver.poll() is None:
            try:
                os.killpg(driver.pid, signal.SIGTERM)
            except ProcessLookupError:
                pass
    for driver in STARTED_DRIVERS:
        try:
            driver.wait(timeout=30)
        except subprocess.TimeoutExpired:
            pass
    for layout in LAYOUTS:
        layout._stop_recorded_sides()


class Layout:
    def __init__(self, test):
        self._test = test
        self.root = temp_directory(test)
        if not LAYOUTS:
            atexit.register(stop_what_tests_left_running)
            for signum in (signal.SIGTERM, signal.SIGHUP):
                if signal.getsignal(signum) == signal.SIG_DFL:
                    signal.signal(signum, interrupt)
        LAYOUTS.append(self)
        shutil.copytree(RELEASE_DIR, self.root / "release", ignore=shutil.ignore_patterns("__pycache__"))
        (self.root / ".git").mkdir()
        self.work = self.root / "build" / "release-comparison"
        self.snapshot = self._synthetic_snapshot()
        test.addCleanup(self._stop_recorded_sides)
        self.running_dist = self._stub_distribution("running-dist")
        self.candidate_dist = self._stub_distribution("candidate-dist")

    def _synthetic_snapshot(self):
        path = temp_directory(self._test) / "snapshot.sqlite"
        connection = sqlite3.connect(path)
        connection.execute("CREATE TABLE metaInformation (key VARCHAR, value VARCHAR)")
        for member, stored in MEMBERS.items():
            connection.executemany(
                "INSERT INTO metaInformation VALUES (?, ?)", [(f"{key}_{member}", repr(value)) for key, value in stored.items()]
            )
        connection.commit()
        connection.close()
        return path

    def _stub_distribution(self, name):
        binary = self.root / name / "bin" / "protocolParser"
        binary.parent.mkdir(parents=True)
        binary.write_text(f'#!/bin/sh\nexec python3 -B "{self.root}/release/stub_app.py" "$@"\n', encoding="utf-8")
        binary.chmod(0o755)
        return binary.parent.parent

    def start(self, snapshot=None, running_dist=None, candidate_dist=None, driver=None, cwd=None, **environment):
        running_port, candidate_port = free_ports()
        variables = dict(os.environ)
        variables.update(
            RELEASE_COMPARE_RUNNING_PORT=str(running_port),
            RELEASE_COMPARE_CANDIDATE_PORT=str(candidate_port),
            RELEASE_COMPARE_TIMEOUT="20",
            RELEASE_COMPARE_POLL="0.1",
            RELEASE_COMPARE_GRACE="2",
        )
        variables.update(environment)
        driver = subprocess.Popen(
            [
                str(driver or self.root / "release" / "compare"),
                str(running_dist or self.running_dist),
                str(candidate_dist or self.candidate_dist),
                str(snapshot or self.snapshot),
            ],
            env=variables,
            cwd=cwd,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            start_new_session=True,
        )
        STARTED_DRIVERS.append(driver)
        return driver

    def run(self, timeout=120, **arguments):
        driver = self.start(**arguments)
        try:
            stdout, stderr = driver.communicate(timeout=timeout)
        except subprocess.TimeoutExpired:
            self._end(driver)
            raise
        return subprocess.CompletedProcess(driver.args, driver.returncode, stdout, stderr)

    def _end(self, driver):
        os.killpg(driver.pid, signal.SIGTERM)
        try:
            driver.communicate(timeout=15)
        except subprocess.TimeoutExpired:
            os.killpg(driver.pid, signal.SIGKILL)
            driver.communicate()
        self._stop_recorded_sides()

    def _stop_recorded_sides(self):
        for side in ("running", "candidate"):
            record_path = self.work / side / "stub-record.json"
            if record_path.exists():
                pid = json.loads(record_path.read_text(encoding="utf-8"))["pid"]
                if is_alive(pid):
                    stop_group(pid, grace=1, poll=0.1)

    def record(self, side):
        return json.loads((self.work / side / "stub-record.json").read_text(encoding="utf-8"))

    def requests(self, side):
        lines = (self.work / side / "stub-requests.log").read_text(encoding="utf-8").splitlines()
        return [(float(line.split()[0]), line.split()[1]) for line in lines]

    def assert_no_process_left(self, test):
        for side in ("running", "candidate"):
            record_path = self.work / side / "stub-record.json"
            if record_path.exists():
                record = json.loads(record_path.read_text(encoding="utf-8"))
                test.assertFalse(is_alive(record["pid"]), f"{side} stub is still alive")
                if record["child"]:
                    test.assertFalse(is_alive(record["child"]), f"{side} stub child is still alive")


class Ports(unittest.TestCase):
    def test_the_two_ports_drawn_for_one_run_never_coincide(self):
        coinciding = sum(1 for _ in range(200000) if len(set(free_ports())) < 2)

        self.assertEqual(0, coinciding)

class FullRun(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_two_sides_that_agree_pass_with_exit_zero_and_the_report_on_stdout(self):
        tested = self.layout.run()

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("PASS", tested.stdout)
        self.layout.assert_no_process_left(self)

    def test_a_candidate_that_converts_its_store_to_thousandths_under_the_new_keys_passes(self):
        tested = self.layout.run(STUB_CONVERTS_SIDES="candidate")

        copies = {side: dict(stored_rows(self.layout.work / side / "database" / "temp.sqlite")) for side in ("running", "candidate")}
        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertEqual(("0.6", None), (copies["running"].get("storage_withdrawl_Bob"), copies["running"].get("storage_withdrawal_Bob")))
        self.assertEqual((None, "600"), (copies["candidate"].get("storage_withdrawl_Bob"), copies["candidate"].get("storage_withdrawal_Bob")))

    def test_a_run_that_passes_writes_nothing_to_stderr(self):
        tested = self.layout.run()

        self.assertEqual("", tested.stderr)

    def test_a_read_only_snapshot_gives_copies_both_sides_can_write(self):
        os.chmod(self.layout.snapshot, 0o444)

        tested = self.layout.run()

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertTrue(os.access(self.layout.work / "running" / "database" / "temp.sqlite", os.W_OK))

    def test_the_snapshot_is_copied_once_per_side_and_the_original_stays_as_it_was(self):
        before = digest(self.layout.snapshot)

        self.layout.run()

        self.assertEqual(before, digest(self.layout.snapshot))
        for side in ("running", "candidate"):
            copy = self.layout.work / side / "database" / "temp.sqlite"
            self.assertEqual(stored_rows(self.layout.snapshot), stored_rows(copy))
            self.assertEqual(str(self.layout.work / side), self.layout.record(side)["cwd"])

    def test_nothing_is_written_outside_the_work_directory(self):
        before = files_under(self.layout.root, "build")
        snapshot_directory = files_under(self.layout.snapshot.parent, "")

        self.layout.run()

        self.assertEqual(before, files_under(self.layout.root, "build"))
        self.assertEqual(snapshot_directory, files_under(self.layout.snapshot.parent, ""))

    def test_the_two_sides_run_on_the_two_ports_from_the_environment(self):
        running_port, candidate_port = free_ports()

        self.layout.run(
            RELEASE_COMPARE_RUNNING_PORT=str(running_port), RELEASE_COMPARE_CANDIDATE_PORT=str(candidate_port)
        )

        self.assertEqual(running_port, self.layout.record("running")["port"])
        self.assertEqual(candidate_port, self.layout.record("candidate")["port"])
        self.assertNotEqual(running_port, candidate_port)

    def test_both_sides_listen_on_the_loopback_only(self):
        self.layout.run()

        self.assertEqual("127.0.0.1", self.layout.record("running")["env"]["MICRONAUT_SERVER_HOST"])
        self.assertEqual("127.0.0.1", self.layout.record("candidate")["env"]["MICRONAUT_SERVER_HOST"])

    def side_environment_names(self, **inherited):
        for name in ("running-dist", "candidate-dist"):
            seen = self.layout.root / name / "side-environment.txt"
            binary = self.layout.root / name / "bin" / "protocolParser"
            binary.write_text(f'#!/bin/sh\nenv > "{seen}"\nexec python3 -B "{self.layout.root}/release/stub_app.py" "$@"\n', encoding="utf-8")

        tested = self.layout.run(**inherited)

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        names = {}
        for name in ("running-dist", "candidate-dist"):
            seen = (self.layout.root / name / "side-environment.txt").read_text(encoding="utf-8")
            names[name] = {line.split("=", 1)[0] for line in seen.splitlines() if "=" in line}
        return names

    def test_no_side_inherits_the_callers_java_or_application_settings(self):
        inherited = {
            "JAVA_OPTS": "-Devergore.credentials.password=real",
            "JAVA_TOOL_OPTIONS": "-Dmicronaut.server.host=0.0.0.0",
            "JDK_JAVA_OPTIONS": "-Dmicronaut.server.host=0.0.0.0",
            "_JAVA_OPTIONS": "-Dmicronaut.server.host=0.0.0.0",
            "PROTOCOL_PARSER_OPTS": "-Devergore.security.api-token=real",
            "MICRONAUT_APPLICATION_JSON": '{"micronaut":{"server":{"host":"0.0.0.0"}}}',
            "micronaut_server_host": "0.0.0.0",
            "EVERGORE_CREDENTIALS_FILE": "/somewhere/real",
            "evergore_credentials_password": "real",
            "Evergore_Security_Api_Token": "real",
            "DATASOURCES_DEFAULT_URL": "jdbc:sqlite:/somewhere/real.sqlite",
            "datasources_default_url": "jdbc:sqlite:/somewhere/real.sqlite",
        }

        for name, names in self.side_environment_names(**inherited).items():
            with self.subTest(side=name):
                self.assertEqual(set(), names & set(inherited))
                self.assertTrue({"MICRONAUT_SERVER_HOST", "MICRONAUT_SERVER_PORT", "EVERGORE_SECURITY_API_TOKEN"} <= names)

    def test_a_caller_value_holding_a_line_that_looks_like_a_setting_stops_neither_side(self):
        names = self.side_environment_names(CALLER_NOTE="first line\nEVERGORE_NOT.A.NAME=second line")

        for name in names:
            self.assertIn("MICRONAUT_SERVER_PORT", names[name], name)

    @unittest.skipUnless(
        shutil.which("localedef") and Path("/usr/share/i18n/locales/tr_TR").is_file(), "needs localedef and the tr_TR locale source"
    )
    def test_no_side_inherits_a_lower_case_setting_under_a_locale_that_upper_cases_i_differently(self):
        locales = temp_directory(self)
        subprocess.run(
            ["localedef", "-i", "tr_TR", "-f", "UTF-8", str(locales / "tr_TR.UTF-8")],
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )

        names = self.side_environment_names(
            LOCPATH=str(locales), LC_ALL="tr_TR.UTF-8", micronaut_server_host="0.0.0.0", evergore_credentials_file="/somewhere/real"
        )

        for name in names:
            self.assertEqual(set(), names[name] & {"micronaut_server_host", "evergore_credentials_file"}, name)

    def test_the_throwaway_credentials_are_present_and_differ_from_run_to_run(self):
        self.layout.run()
        first = self.layout.record("running")["env"]
        self.layout.run()
        second = self.layout.record("running")["env"]

        for name in ("EVERGORE_SECURITY_API_TOKEN", "EVERGORE_CREDENTIALS_USERNAME", "EVERGORE_CREDENTIALS_PASSWORD"):
            self.assertTrue(first[name], name)
            self.assertNotEqual(first[name], second[name], name)
        self.assertEqual("UTC", first["TZ"])

    def test_both_wire_sides_are_fetched_into_the_work_directory(self):
        self.layout.run()

        for side in ("running", "candidate"):
            wire = json.loads((self.layout.work / f"{side}.json").read_text(encoding="utf-8"))
            self.assertEqual(["Älf Beispiel", "Bob"], [row["avatar"] for row in wire["overview"]["items"]])

    def test_the_work_directory_is_replaced_at_the_start(self):
        stale = self.layout.work / "stale.txt"
        stale.parent.mkdir(parents=True)
        stale.write_text("old", encoding="utf-8")

        self.layout.run()

        self.assertFalse(stale.exists())


class Waiting(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_nothing_is_fetched_before_the_recompute_shows(self):
        self.layout.run(STUB_RECOMPUTE_AFTER="1.5")

        for side in ("running", "candidate"):
            started = self.layout.record(side)["started"]
            fetched = [at for at, path in self.layout.requests(side) if path == "/api/v1/avatars"]
            self.assertTrue(fetched)
            self.assertGreaterEqual(min(fetched), started + 1.5)

    def test_a_recompute_that_never_shows_fails_at_the_timeout_and_leaves_no_process(self):
        tested = self.layout.run(STUB_RECOMPUTE_AFTER="never", RELEASE_COMPARE_TIMEOUT="2")

        self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
        self.assertNotIn("PASS", tested.stdout)
        self.layout.assert_no_process_left(self)

    def test_a_recompute_that_failed_ends_the_run_at_once_with_exit_three(self):
        tested = self.layout.run(STUB_RECOMPUTE_FAILS="1", RELEASE_COMPARE_TIMEOUT="60")

        self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
        self.assertNotIn("PASS", tested.stdout)
        self.layout.assert_no_process_left(self)

    def test_an_admin_status_answered_with_an_error_status_ends_the_run_at_once_naming_that_status(self):
        for code in ("401", "404", "500"):
            with self.subTest(code=code):
                tested = self.layout.run(STUB_STATUS_CODE=code, RELEASE_COMPARE_TIMEOUT="30")

                self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
                self.assertIn(f"HTTP {code}", tested.stdout + tested.stderr)
                self.layout.assert_no_process_left(self)

    def test_a_driver_that_is_terminated_while_waiting_stops_both_sides(self):
        driver = self.layout.start(RELEASE_COMPARE_TIMEOUT="60", STUB_RECOMPUTE_AFTER="never")
        deadline = time.monotonic() + 20
        while not (self.layout.work / "candidate" / "stub-record.json").exists() and time.monotonic() < deadline:
            time.sleep(0.1)

        driver.send_signal(signal.SIGTERM)
        driver.communicate(timeout=30)

        self.assertEqual(143, driver.returncode)
        self.layout.assert_no_process_left(self)


class TimingOut(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_a_run_that_times_out_in_the_test_leaves_no_side_behind(self):
        with self.assertRaises(subprocess.TimeoutExpired):
            self.layout.run(timeout=3, STUB_RECOMPUTE_AFTER="never", RELEASE_COMPARE_TIMEOUT="60")

        self.layout.assert_no_process_left(self)



def stub_processes_marked(mark):
    marked = []
    for entry in os.listdir("/proc"):
        if not entry.isdigit():
            continue
        try:
            environment = Path(f"/proc/{entry}/environ").read_bytes()
            command = Path(f"/proc/{entry}/cmdline").read_bytes()
        except OSError:
            continue
        if f"RELEASE_TEST_MARK={mark}".encode() in environment.split(b"\0") and b"stub_app.py" in command and is_alive(int(entry)):
            marked.append(int(entry))
    return marked


def helpers_marked(mark, command):
    found = []
    for entry in os.listdir("/proc"):
        if not entry.isdigit():
            continue
        try:
            environment = Path(f"/proc/{entry}/environ").read_bytes()
            arguments = Path(f"/proc/{entry}/cmdline").read_bytes().split(b"\0")
        except OSError:
            continue
        if f"RELEASE_TEST_MARK={mark}".encode() in environment.split(b"\0") and command.encode() in arguments:
            found.append(int(entry))
    return found


class InterruptedTestRun(unittest.TestCase):
    @unittest.skipUnless(os.environ.get("RELEASE_TEST_MARK"), "runs only inside an interrupted test run")
    def test_waits_until_it_is_interrupted(self):
        Layout(self).run(timeout=None, STUB_RECOMPUTE_AFTER="never", RELEASE_COMPARE_TIMEOUT="600")

    def test_a_test_run_interrupted_while_its_sides_run_leaves_no_side_behind(self):
        for name, signals in (("INT", [signal.SIGINT]), ("TERM", [signal.SIGTERM]), ("HUP", [signal.SIGHUP]), ("INT twice", [signal.SIGINT, signal.SIGINT])):
            with self.subTest(interrupt=name):
                mark = os.urandom(8).hex()
                runner = subprocess.Popen(
                    [sys.executable, "-I", "-B", "-m", "unittest", "discover", "-s", str(RELEASE_DIR), "-p", "test_driver.py",
                     "-k", "test_waits_until_it_is_interrupted"],
                    env={**os.environ, "RELEASE_TEST_MARK": mark},
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                )
                self.addCleanup(runner.kill)
                deadline = time.monotonic() + 20
                while len(stub_processes_marked(mark)) < 2 and time.monotonic() < deadline:
                    time.sleep(0.05)
                self.assertEqual(2, len(stub_processes_marked(mark)))

                runner.send_signal(signals[0])
                if len(signals) > 1:
                    deadline = time.monotonic() + 20
                    stops = helpers_marked(mark, "stop")
                    while not stops and time.monotonic() < deadline:
                        time.sleep(0.02)
                        stops = helpers_marked(mark, "stop")
                    runner.send_signal(signals[1])
                runner.wait(timeout=60)
                deadline = time.monotonic() + 30
                while stub_processes_marked(mark) and time.monotonic() < deadline:
                    time.sleep(0.1)

                left = stub_processes_marked(mark)
                for pid in left:
                    os.kill(pid, signal.SIGKILL)
                self.assertEqual([], left)
                if len(signals) > 1:
                    self.assertTrue(stops, "the second signal came before the first one started a stop")


class Stopping(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def wait_for_both_sides(self, since):
        deadline = time.monotonic() + 20
        while time.monotonic() < deadline:
            records = [self.layout.work / side / "stub-record.json" for side in ("running", "candidate")]
            if all(path.exists() for path in records):
                try:
                    if all(json.loads(path.read_text(encoding="utf-8"))["started"] >= since for path in records):
                        return
                except ValueError:
                    pass
            time.sleep(0.1)

    def test_no_helper_outlives_a_terminated_driver(self):
        since = time.time()
        driver = self.layout.start(RELEASE_COMPARE_TIMEOUT="60", RELEASE_COMPARE_POLL="3", STUB_RECOMPUTE_AFTER="never")
        self.wait_for_both_sides(since)
        deadline = time.monotonic() + 10
        while "wait" not in helper_commands(driver.pid) and time.monotonic() < deadline:
            time.sleep(0.05)
        self.assertIn("wait", helper_commands(driver.pid))

        driver.send_signal(signal.SIGTERM)
        driver.wait(timeout=30)

        self.assertEqual([], members_of(driver.pid))

    def test_hangup_quit_and_the_user_and_alarm_signals_stop_both_sides_like_terminate_does(self):
        for signum, status in (
            (signal.SIGHUP, 129),
            (signal.SIGQUIT, 131),
            (signal.SIGUSR1, 138),
            (signal.SIGUSR2, 140),
            (signal.SIGALRM, 142),
        ):
            with self.subTest(signal=signum.name):
                since = time.time()
                driver = self.layout.start(RELEASE_COMPARE_TIMEOUT="60", STUB_RECOMPUTE_AFTER="never")
                self.wait_for_both_sides(since)

                driver.send_signal(signum)
                driver.communicate(timeout=30)

                self.assertEqual(status, driver.returncode)
                self.layout.assert_no_process_left(self)

    def test_a_second_interrupt_while_the_sides_are_being_stopped_does_not_abort_the_stop(self):
        since = time.time()
        driver = self.layout.start(
            RELEASE_COMPARE_TIMEOUT="60", RELEASE_COMPARE_GRACE="5", STUB_RECOMPUTE_AFTER="never", STUB_IGNORE_TERM="1"
        )
        self.wait_for_both_sides(since)

        os.killpg(driver.pid, signal.SIGINT)
        deadline = time.monotonic() + 10
        while "stop" not in helper_commands(driver.pid) and time.monotonic() < deadline:
            time.sleep(0.02)
        self.assertIn("stop", helper_commands(driver.pid))
        os.killpg(driver.pid, signal.SIGINT)
        driver.communicate(timeout=30)

        self.assertEqual(130, driver.returncode)
        self.layout.assert_no_process_left(self)

    def test_a_driver_terminated_while_both_sides_are_still_starting_leaves_no_side(self):
        tools = temp_directory(self)
        slow_setsid = tools / "setsid"
        slow_setsid.write_text(f'#!/bin/sh\nsleep 1.5\nexec "{shutil.which("setsid")}" "$@"\n', encoding="utf-8")
        slow_setsid.chmod(0o755)
        driver = self.layout.start(PATH=f"{tools}:{os.environ['PATH']}", RELEASE_COMPARE_GRACE="5")
        groups = self.layout.work / "groups"
        deadline = time.monotonic() + 10
        while not (groups.exists() and len(groups.read_text(encoding="utf-8").split()) == 2) and time.monotonic() < deadline:
            time.sleep(0.02)
        recorded = [int(pid) for pid in groups.read_text(encoding="utf-8").split()]

        driver.send_signal(signal.SIGTERM)
        driver.communicate(timeout=30)

        self.assertEqual(143, driver.returncode)
        self.assertEqual([], [pid for pid in recorded if is_alive(pid)])

    def test_a_driver_whose_output_has_no_reader_left_still_stops_the_side_it_started(self):
        dead = self.layout.root / "dead-dist" / "bin" / "protocolParser"
        dead.parent.mkdir(parents=True)
        dead.write_text("#!/bin/sh\nexit 1\n", encoding="utf-8")
        dead.chmod(0o755)
        driver = self.layout.start(candidate_dist=dead.parent.parent)
        driver.stdout.close()
        driver.stderr.close()

        driver.wait(timeout=60)

        self.assertEqual(3, driver.returncode)
        self.layout.assert_no_process_left(self)

    def test_a_side_still_starting_when_the_grace_runs_out_is_killed_by_its_pid(self):
        tools = temp_directory(self)
        stalled_setsid = tools / "setsid"
        stalled_setsid.write_text(f'#!/bin/sh\nsleep 2\nexec "{shutil.which("setsid")}" "$@"\n', encoding="utf-8")
        stalled_setsid.chmod(0o755)
        driver = self.layout.start(PATH=f"{tools}:{os.environ['PATH']}", RELEASE_COMPARE_GRACE="0.5")
        groups = self.layout.work / "groups"
        deadline = time.monotonic() + 10
        while not (groups.exists() and len(groups.read_text(encoding="utf-8").split()) == 2) and time.monotonic() < deadline:
            time.sleep(0.02)
        recorded = [int(pid) for pid in groups.read_text(encoding="utf-8").split()]

        driver.send_signal(signal.SIGTERM)
        driver.communicate(timeout=30)
        time.sleep(3)

        self.assertEqual([], [pid for pid in recorded if is_alive(pid)])

    def test_a_side_that_ignores_term_and_spawns_a_child_is_gone_after_the_run(self):
        tested = self.layout.run(STUB_IGNORE_TERM="1", STUB_SPAWN_CHILD="1", RELEASE_COMPARE_GRACE="1")

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertTrue(self.layout.record("running")["child"])
        self.layout.assert_no_process_left(self)


class ExitCode(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_the_comparators_exit_code_and_report_are_passed_through(self):
        tested = self.layout.run(STUB_TWEAK="bankDeposited")

        self.assertEqual(1, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("Älf Beispiel: bankDeposited differs", tested.stdout)
        self.assertIn("FAIL", tested.stdout)
        self.layout.assert_no_process_left(self)


A_STEP_THAT_ADDS_FIELDS = """from collections import namedtuple

Addition = namedtuple("Addition", "scope field")
ReleaseStep = namedtuple("ReleaseStep", "name additions")

NO_STEP = ReleaseStep(name="", additions=())
RELEASE_STEP = ReleaseStep(
    name="1.0.0 to 1.1.0",
    additions=(Addition(scope="row", field="active"), Addition(scope="admin", field="nextCollectionFrom")),
)
"""
ITS_ADDITIONS = ("row: field active", "admin: field nextCollectionFrom")


class AStepThatAddsFields(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)
        (self.layout.root / "release" / "release_step.py").write_text(A_STEP_THAT_ADDS_FIELDS, encoding="utf-8")

    def test_a_candidate_serving_the_fields_the_step_adds_passes_and_the_report_names_them_as_expected(self):
        tested = self.layout.run()

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn(
            "Expected additions of the step from 1.0.0 to 1.1.0, each served by the candidate side only: "
            "row field active, admin field nextCollectionFrom; "
            "every other difference between the two sides is a finding.",
            tested.stdout.splitlines(),
        )

    def test_a_candidate_serving_none_of_the_fields_the_step_adds_fails_with_a_finding_for_each(self):
        tested = self.layout.run(STUB_ADDITIONS_SIDES="")

        self.assertEqual(1, tested.returncode, tested.stdout + tested.stderr)
        for addition in ITS_ADDITIONS:
            self.assertIn(
                f"{addition}, an expected addition of the step from 1.0.0 to 1.1.0, is not served by the candidate side",
                tested.stdout,
            )

    def test_the_fields_the_step_adds_served_by_both_sides_are_a_finding_each(self):
        tested = self.layout.run(STUB_ADDITIONS_SIDES="running,candidate")

        self.assertEqual(1, tested.returncode, tested.stdout + tested.stderr)
        for addition in ITS_ADDITIONS:
            self.assertIn(
                f"{addition}, an expected addition of the step from 1.0.0 to 1.1.0, is served by the running side too",
                tested.stdout,
            )


class TheStepFrom051To060(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_a_candidate_serving_the_fields_0_5_1_serves_passes_and_the_report_expects_no_deviation(self):
        tested = self.layout.run()

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn(NO_DEVIATION, tested.stdout.splitlines())

    def test_a_row_field_only_the_candidate_serves_is_no_expected_addition_and_ends_the_comparison(self):
        tested = self.layout.run(STUB_EXTRA_FIELD="row:rank", STUB_TWEAK="bankDeposited")

        self.assertEqual(1, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("  - row: field rank is served by the candidate side only", tested.stdout.splitlines())
        self.assertIn(NO_DEVIATION, tested.stdout.splitlines())
        self.assertNotIn("bankDeposited differs", tested.stdout)

    def test_an_admin_field_only_the_candidate_serves_is_no_expected_addition_and_the_figures_are_still_compared(self):
        tested = self.layout.run(STUB_EXTRA_FIELD="admin:rank", STUB_TWEAK="bankDeposited")

        self.assertEqual(1, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("  - admin: field rank is served by the candidate side only", tested.stdout.splitlines())
        self.assertIn(NO_DEVIATION, tested.stdout.splitlines())
        self.assertIn("bankDeposited differs", tested.stdout)


class Secrets(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_the_token_and_the_credentials_never_travel_in_the_arguments_of_a_command(self):
        tools = temp_directory(self)
        log = tools / "setsid-arguments.log"
        fake = tools / "setsid"
        fake.write_text(f'#!/bin/sh\nprintf "%s\\n" "$@" >> "{log}"\nexec "{shutil.which("setsid")}" "$@"\n', encoding="utf-8")
        fake.chmod(0o755)

        tested = self.layout.run(PATH=f"{tools}:{os.environ['PATH']}")

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        secrets = self.layout.record("running")["env"]
        logged = log.read_text(encoding="utf-8")
        for name in ("EVERGORE_SECURITY_API_TOKEN", "EVERGORE_CREDENTIALS_USERNAME", "EVERGORE_CREDENTIALS_PASSWORD"):
            self.assertNotIn(secrets[name], logged, name)


    def test_the_driver_hands_the_token_and_the_credentials_on_only_through_the_environment(self):
        handed_on = [
            line.strip()
            for line in (RELEASE_DIR / "compare").read_text(encoding="utf-8").splitlines()
            if re.search(r"\$\{?(token|username|password|EVERGORE_[A-Z_]+)\b", line)
        ]

        self.assertTrue(handed_on)
        for line in handed_on:
            self.assertRegex(line, r"^EVERGORE_[A-Z_]+=\$(token|username|password)$")

class StopFailures(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_a_side_whose_group_cannot_be_stopped_is_named_on_stderr_and_ends_the_run_with_exit_three(self):
        tools = temp_directory(self)
        fake = tools / "python3"
        fake.write_text(f'#!/bin/sh\ncase "$3" in stop) exit 1 ;; esac\nexec {sys.executable} "$@"\n', encoding="utf-8")
        fake.chmod(0o755)

        tested = self.layout.run(PATH=f"{tools}:{os.environ['PATH']}")

        self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
        for side in ("running", "candidate"):
            self.assertIn(str(self.layout.record(side)["pid"]), tested.stderr)


SECRET_VARIABLES = ("EVERGORE_SECURITY_API_TOKEN", "EVERGORE_CREDENTIALS_USERNAME", "EVERGORE_CREDENTIALS_PASSWORD")


def command_lines_of(groups):
    lines = []
    for group in groups:
        for pid in members_of(group):
            try:
                lines.append(Path(f"/proc/{pid}/cmdline").read_bytes().decode("utf-8", "replace"))
            except OSError:
                continue
    return lines


class SecretsInFlight(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def side_groups(self):
        groups = []
        for side in ("running", "candidate"):
            try:
                groups.append(self.layout.record(side)["pid"])
            except (OSError, ValueError):
                continue
        return groups

    def test_no_process_of_a_run_carries_the_token_or_the_credentials_in_its_command_line(self):
        driver = self.layout.start(STUB_RECOMPUTE_AFTER="1.5")
        observed = []
        while driver.poll() is None:
            observed.extend(command_lines_of([driver.pid, *self.side_groups()]))
            time.sleep(0.02)
        driver.communicate()

        self.assertEqual(0, driver.returncode)
        self.assertTrue(observed)
        for side in ("running", "candidate"):
            record = self.layout.record(side)
            for name in SECRET_VARIABLES:
                self.assertNotIn(record["env"][name], "\0".join(record["argv"]), f"{side} {name} in its own arguments")
                for line in observed:
                    self.assertNotIn(record["env"][name], line, f"{side} {name} in a command line")


class ASideThatLogsIn(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_a_candidate_that_announces_the_console_admin_key_is_compared_through_its_login(self):
        tested = self.layout.run(STUB_LOGIN_SIDES="candidate")

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("PASS", tested.stdout)
        self.assertIn("/api/v1/login", [path for _, path in self.layout.requests("candidate")])
        self.assertNotIn("/api/v1/login", [path for _, path in self.layout.requests("running")])

    def test_a_refused_login_ends_the_run_at_once_and_is_named_as_a_refused_login(self):
        tested = self.layout.run(STUB_LOGIN_SIDES="candidate", STUB_LOGIN_REFUSED="1", RELEASE_COMPARE_TIMEOUT="30")

        self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("refused the login with the console admin key", tested.stdout + tested.stderr)
        self.assertIn("HTTP 401", tested.stdout + tested.stderr)
        self.layout.assert_no_process_left(self)

    def test_the_console_admin_key_shows_in_no_output_and_no_file_of_the_comparison(self):
        tested = self.layout.run(STUB_LOGIN_SIDES="candidate")

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        key = self.layout.record("candidate")["adminKey"]
        self.assertNotIn(key, tested.stdout + tested.stderr)
        side_logs = {self.layout.work / side / "app.log" for side in ("running", "candidate")}
        for path in self.layout.work.rglob("*"):
            if path.is_file() and path not in side_logs and not path.name.startswith("stub-"):
                self.assertNotIn(key.encode("utf-8"), path.read_bytes(), str(path))

    def test_no_process_of_a_run_carries_the_console_admin_key_in_its_command_line(self):
        driver = self.layout.start(STUB_LOGIN_SIDES="candidate", STUB_RECOMPUTE_AFTER="1.5")
        observed = []
        while driver.poll() is None:
            groups = [driver.pid]
            for side in ("running", "candidate"):
                try:
                    groups.append(self.layout.record(side)["pid"])
                except (OSError, ValueError):
                    continue
            observed.extend(command_lines_of(groups))
            time.sleep(0.02)
        driver.communicate()

        self.assertEqual(0, driver.returncode)
        self.assertTrue(observed)
        key = self.layout.record("candidate")["adminKey"]
        for line in observed:
            self.assertNotIn(key, line)


class RecomputeInThisRun(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_sides_whose_stores_show_no_recompute_in_this_run_fail_with_a_finding_per_member_and_side(self):
        tested = self.layout.run(STUB_NO_RECOMPUTE_INSTANT="1")

        self.assertEqual(1, tested.returncode, tested.stdout + tested.stderr)
        for side in ("running", "candidate"):
            for member in MEMBERS:
                self.assertIn(f"{member}: the {side} side did not recompute the sums in this run", tested.stdout)


class UnresponsiveSides(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_a_side_that_accepts_but_never_answers_ends_the_run_within_the_timeout_with_exit_three(self):
        tested = self.layout.run(timeout=40, STUB_HANG="1", RELEASE_COMPARE_TIMEOUT="2")

        self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
        self.assertNotIn("PASS", tested.stdout)
        self.layout.assert_no_process_left(self)


class DeadSides(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_a_side_that_exits_at_once_is_exit_three_with_the_side_named_not_running(self):
        tested = self.layout.run(STUB_EXIT_AFTER="0", STUB_RECOMPUTE_AFTER="never", RELEASE_COMPARE_TIMEOUT="60")

        self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("not running", tested.stdout + tested.stderr)
        self.layout.assert_no_process_left(self)

    def distribution_with(self, name, setting):
        binary = self.layout.root / name / "bin" / "protocolParser"
        binary.parent.mkdir(parents=True)
        binary.write_text(f'#!/bin/sh\n{setting} exec python3 -B "{self.layout.root}/release/stub_app.py" "$@"\n', encoding="utf-8")
        binary.chmod(0o755)
        return binary.parent.parent

    def test_a_candidate_that_dies_while_the_running_side_is_awaited_ends_the_run_at_once(self):
        running = self.distribution_with("slow-running", "STUB_RECOMPUTE_AFTER=20")
        candidate = self.distribution_with("waiting-candidate", "STUB_RECOMPUTE_AFTER=never")
        driver = self.layout.start(running_dist=running, candidate_dist=candidate, RELEASE_COMPARE_TIMEOUT="60")
        record = self.layout.work / "candidate" / "stub-record.json"
        deadline = time.monotonic() + 20
        while not (record.exists() and "wait" in helper_commands(driver.pid)) and time.monotonic() < deadline:
            time.sleep(0.05)
        self.assertIn("wait", helper_commands(driver.pid))
        os.killpg(self.layout.record("candidate")["pid"], signal.SIGKILL)
        killed = time.monotonic()

        stdout, stderr = driver.communicate(timeout=30)

        self.assertEqual(3, driver.returncode, stdout + stderr)
        self.assertLess(time.monotonic() - killed, 10)
        self.assertIn("the other side was not running any more", stdout + stderr)
        self.layout.assert_no_process_left(self)

    def test_a_side_that_exits_while_the_driver_waits_is_exit_three_with_the_side_named_not_running(self):
        tested = self.layout.run(STUB_EXIT_AFTER="1.5", STUB_RECOMPUTE_AFTER="never", RELEASE_COMPARE_TIMEOUT="60")

        self.assertEqual(3, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("not running", tested.stdout + tested.stderr)
        self.layout.assert_no_process_left(self)


class Refusals(unittest.TestCase):
    def setUp(self):
        self.layout = Layout(self)

    def test_a_driver_reached_through_a_symlink_to_the_script_is_refused_and_writes_nothing_beside_the_link(self):
        beside = temp_directory(self)
        link = beside / "bin" / "compare"
        link.parent.mkdir()
        link.symlink_to(self.layout.root / "release" / "compare")

        tested = self.layout.run(driver=link)

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertEqual(["bin"], sorted(path.name for path in beside.iterdir()))
        self.assertFalse(self.layout.work.exists())

    def test_a_link_named_release_compare_beside_another_git_is_refused_and_starts_nothing(self):
        other = temp_directory(self)
        (other / ".git").mkdir()
        (other / "release").mkdir()
        (other / "release" / "compare").symlink_to(self.layout.root / "release" / "compare")

        tested = self.layout.run(driver=other / "release" / "compare")

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertFalse((other / "build").exists())

    def test_a_driver_whose_helper_cannot_run_is_refused_before_anything_starts(self):
        (self.layout.root / "release" / "compare_sides.py").rename(self.layout.root / "release" / "compare_sides.off")

        tested = self.layout.run()

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertFalse(self.layout.work.exists())

    def test_a_checkout_root_that_is_no_git_worktree_is_refused(self):
        (self.layout.root / ".git").rmdir()

        tested = self.layout.run()

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertFalse(self.layout.work.exists())

    def test_a_driver_reached_through_a_symlinked_checkout_works_in_the_physical_root(self):
        link = temp_directory(self) / "checkout"
        link.symlink_to(self.layout.root)

        tested = self.layout.run(driver=link / "release" / "compare")

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertEqual(str(self.layout.work / "running"), self.layout.record("running")["cwd"])

    def test_relative_paths_to_the_distributions_and_the_snapshot_work_from_another_directory(self):
        elsewhere = temp_directory(self)

        def relative(path):
            return os.path.relpath(path, elsewhere)

        tested = self.layout.run(
            cwd=elsewhere,
            running_dist=relative(self.layout.running_dist),
            candidate_dist=relative(self.layout.candidate_dist),
            snapshot=relative(self.layout.snapshot),
        )

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn("PASS", tested.stdout)

    def test_a_snapshot_with_a_wal_or_journal_sidecar_is_refused_before_anything_starts(self):
        for suffix in ("-wal", "-journal"):
            with self.subTest(suffix=suffix):
                sidecar = Path(f"{self.layout.snapshot}{suffix}")
                sidecar.write_bytes(b"")
                self.addCleanup(sidecar.unlink, missing_ok=True)

                tested = self.layout.run()

                self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
                self.assertIn(sidecar.name, tested.stderr)
                self.assertFalse(self.layout.work.exists())
                sidecar.unlink()

    def test_a_snapshot_reached_through_a_link_is_refused_for_a_sidecar_beside_its_target(self):
        sidecar = Path(f"{self.layout.snapshot}-wal")
        sidecar.write_bytes(b"")
        link = temp_directory(self) / "snapshot.sqlite"
        link.symlink_to(self.layout.snapshot)

        tested = self.layout.run(snapshot=link)

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn(os.path.realpath(sidecar), tested.stderr)
        self.assertFalse(self.layout.work.exists())

    def test_a_group_of_a_previous_run_that_is_still_alive_is_refused_and_the_work_directory_stays(self):
        leftover = subprocess.Popen(["sleep", "300"], start_new_session=True)
        self.addCleanup(leftover.kill)
        stale = self.layout.work / "stale.txt"
        stale.parent.mkdir(parents=True)
        stale.write_text("old", encoding="utf-8")
        (self.layout.work / "groups").write_text(f"{leftover.pid}\n", encoding="utf-8")

        tested = self.layout.run()

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn(str(leftover.pid), tested.stderr)
        self.assertTrue(stale.exists())
        self.assertIsNone(leftover.poll())

    def test_a_side_of_a_previous_run_that_never_led_its_own_group_is_refused(self):
        straggler = subprocess.Popen(["sleep", "300"])
        self.addCleanup(straggler.wait)
        self.addCleanup(straggler.kill)
        self.layout.work.mkdir(parents=True)
        (self.layout.work / "groups").write_text(f"{straggler.pid}\n", encoding="utf-8")

        tested = self.layout.run()

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn(str(straggler.pid), tested.stderr)

    def test_a_group_of_a_previous_run_that_is_gone_does_not_stop_the_run(self):
        gone = subprocess.Popen(["true"], start_new_session=True)
        gone.wait(timeout=5)
        self.layout.work.mkdir(parents=True)
        (self.layout.work / "groups").write_text(f"{gone.pid}\n", encoding="utf-8")

        tested = self.layout.run()

        self.assertEqual(0, tested.returncode, tested.stdout + tested.stderr)

    def test_the_groups_of_both_sides_are_recorded_while_they_run(self):
        driver = self.layout.start(STUB_RECOMPUTE_AFTER="never", RELEASE_COMPARE_TIMEOUT="60")
        deadline = time.monotonic() + 20
        records = [self.layout.work / side / "stub-record.json" for side in ("running", "candidate")]
        groups = self.layout.work / "groups"
        while time.monotonic() < deadline:
            recorded = groups.read_text(encoding="utf-8").split() if groups.exists() else []
            if len(recorded) == 2 and all(path.exists() for path in records):
                break
            time.sleep(0.05)
        sides = [str(self.layout.record(side)["pid"]) for side in ("running", "candidate")]
        driver.send_signal(signal.SIGTERM)
        driver.communicate(timeout=30)

        self.assertEqual(sides, recorded)
        self.assertFalse((self.layout.work / "groups").exists())

    def test_equal_ports_are_refused_before_anything_starts(self):
        port = str(free_port())

        tested = self.layout.run(RELEASE_COMPARE_RUNNING_PORT=port, RELEASE_COMPARE_CANDIDATE_PORT=port)

        self.assertEqual(2, tested.returncode)
        self.assertFalse(self.layout.work.exists())

    def test_a_setting_that_is_no_number_is_refused_before_anything_starts(self):
        settings = (
            ("RELEASE_COMPARE_GRACE", "10s"),
            ("RELEASE_COMPARE_GRACE", ""),
            ("RELEASE_COMPARE_TIMEOUT", "soon"),
            ("RELEASE_COMPARE_POLL", "1.2.3"),
            ("RELEASE_COMPARE_RUNNING_PORT", "80x"),
            ("RELEASE_COMPARE_CANDIDATE_PORT", "0"),
            ("RELEASE_COMPARE_CANDIDATE_PORT", "65536"),
            ("RELEASE_COMPARE_RUNNING_PORT", "1.5"),
        )
        for name, value in settings:
            with self.subTest(name=name, value=value):
                tested = self.layout.run(**{name: value})

                self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
                self.assertIn(name, tested.stderr)
                self.assertFalse(self.layout.work.exists())

    def test_a_missing_snapshot_is_refused_before_anything_starts(self):
        tested = self.layout.run(snapshot=self.layout.root / "no-such.sqlite")

        self.assertEqual(2, tested.returncode)
        self.assertFalse(self.layout.work.exists())

    def test_the_same_distribution_as_both_sides_is_refused_before_anything_starts(self):
        tested = self.layout.run(candidate_dist=self.layout.running_dist)

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertIn(str(self.layout.running_dist), tested.stderr)
        self.assertFalse(self.layout.work.exists())

    def test_a_snapshot_inside_the_work_directory_is_refused_and_kept(self):
        inside = self.layout.work / "keep" / "snapshot.sqlite"
        inside.parent.mkdir(parents=True)
        shutil.copy2(self.layout.snapshot, inside)

        tested = self.layout.run(snapshot=inside)

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertTrue(inside.exists())

    def test_a_snapshot_inside_a_work_directory_reached_through_a_linked_build_is_refused_and_kept(self):
        elsewhere = temp_directory(self)
        (self.layout.root / "build").symlink_to(elsewhere)
        inside = elsewhere / "release-comparison" / "keep" / "snapshot.sqlite"
        inside.parent.mkdir(parents=True)
        shutil.copy2(self.layout.snapshot, inside)

        tested = self.layout.run(snapshot=inside)

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertTrue(inside.exists())

    def test_a_distribution_inside_the_work_directory_is_refused_and_kept(self):
        inside = shutil.copytree(self.layout.running_dist, self.layout.work / "dist-running")

        tested = self.layout.run(running_dist=inside)

        self.assertEqual(2, tested.returncode, tested.stdout + tested.stderr)
        self.assertTrue((inside / "bin" / "protocolParser").exists())

    def test_a_distribution_without_its_start_script_is_refused(self):
        tested = self.layout.run(running_dist=self.layout.root)

        self.assertEqual(2, tested.returncode)
        self.assertFalse(self.layout.work.exists())


if __name__ == "__main__":
    unittest.main()
