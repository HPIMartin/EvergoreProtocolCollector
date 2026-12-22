import argparse
import json
import math
import os
import sys
import urllib.error
from collections import Counter, namedtuple

from candidate_rules import GUILD_FIGURES, guild_figures, member_figures
from exact_sums import STORAGE_SUMS, read_exact_sums, read_recompute_instants
from process_group import is_alive, members_of, stop_group
from release_step import NO_STEP, RELEASE_STEP, Addition
from report import Report
from side_access import SideAccess
from side_fetch import PAGE_SIZE, LoginRefused, Pacer, fetch_side, wait_for_recompute
from shown_figures import differences, exact_differences, text_of

TOKEN_VARIABLE = "EVERGORE_SECURITY_API_TOKEN"
LEDGERS = ("bank", "storage")
CRASH_EXIT_CODE = 4
ADMIN_NAME_LISTS = ("unknownItemNames",)
ADMIN_ENTRY_LISTS = ("roundTrips", "roundTripAbstentions")
ADMIN_LISTS = ("unknownItemNames", "failedAvatarNames") + ADMIN_ENTRY_LISTS
FIGURE_SCOPES = ("row", "totals")
LEDGER_ENTRY = "ledger entry"
FieldSets = namedtuple("FieldSets", "findings figures_missing added")


def compare(running, candidate, started=None, step=NO_STEP):
    step = _each_addition_once(step)
    field_sets = _field_sets(running, candidate, step)
    inexact = list(_inexact_sums("running", running)) + list(_inexact_sums("candidate", candidate))
    if inexact:
        return Report(inexact + field_sets.findings, step=step, expected=field_sets.added)
    findings = list(field_sets.findings)
    row_gaps = list(_row_field_differences(running["overview"]["items"], candidate["overview"]["items"]))
    if row_gaps or field_sets.figures_missing:
        return Report(findings + row_gaps, step=step, expected=field_sets.added)
    findings.extend(_admin_list_findings(running["admin"], candidate["admin"]))
    findings.extend(_admin_differences(running["admin"], candidate["admin"]))
    findings.extend(_recompute_status_findings("running", running["admin"]))
    findings.extend(_recompute_status_findings("candidate", candidate["admin"]))
    if started is not None:
        unstored = _members_without_stored_sums(running, candidate)
        findings.extend(_stale_sums_findings("running", running, started, unstored))
        findings.extend(_stale_sums_findings("candidate", candidate, started, unstored))
    findings.extend(_total_count_differences("overview", running["overview"], candidate["overview"]))
    findings.extend(_member_differences(running["overview"], candidate["overview"]))
    findings.extend(_order_differences(running["overview"], candidate["overview"]))
    findings.extend(_no_member_findings(running["overview"], candidate["overview"]))
    findings.extend(_type_differences(running["overview"], candidate["overview"]))
    if "exact" in running and "exact" in candidate:
        findings.extend(_exact_differences(exact_differences(running, candidate)))
        findings.extend(_rounding_differences_of("running", running))
        findings.extend(_rounding_differences_of("candidate", candidate))
    findings.extend(text_of(difference) for difference in differences(running["overview"], candidate["overview"]))
    added_to_entries = {addition.field for addition in field_sets.added if addition.scope == LEDGER_ENTRY}
    findings.extend(_ledger_differences(running["ledgers"], candidate["ledgers"], added_to_entries))
    return Report(findings, step=step, expected=field_sets.added)


def _each_addition_once(step):
    return step._replace(additions=tuple(dict.fromkeys(step.additions)))


def _inexact_sums(label, side):
    for member, stored in sorted(side.get("exact", {}).items()):
        for key, value in sorted(stored.items()):
            if isinstance(value, float) and math.isfinite(value):
                yield f"{member}: exact {key} is {value} thousandths of a gold on the {label} side, which is no whole number"
            elif isinstance(value, float):
                yield f"{member}: exact {key} is {value} on the {label} side"


def _exact_differences(differing):
    for member, keys in differing.items():
        for key, (running, candidate) in keys.items():
            unit = " thousandths of a gold" if key in STORAGE_SUMS else ""
            yield f"{member}: exact {key} differs, running {running!r}, candidate {candidate!r}{unit}"


def _ledger_differences(running, candidate, added_to_entries):
    for member in sorted(running.keys() & candidate.keys()):
        for ledger in LEDGERS:
            scope = f"{member} {ledger} ledger"
            yield from _total_count_differences(scope, running[member][ledger], candidate[member][ledger])
            yield from _entry_differences(scope, running[member][ledger], candidate[member][ledger], added_to_entries)


def _entry_differences(scope, running, candidate, added_to_entries):
    running_entries = _entry_multiset(running["items"])
    candidate_entries = _entry_multiset(
        {field: value for field, value in entry.items() if field not in added_to_entries} for entry in candidate["items"]
    )
    for entry, count in sorted((running_entries - candidate_entries).items()):
        yield f"{scope}: {count} more of {entry} in the running side only"
    for entry, count in sorted((candidate_entries - running_entries).items()):
        yield f"{scope}: {count} more of {entry} in the candidate side only"


def _entry_multiset(entries):
    return Counter(json.dumps(entry, sort_keys=True, ensure_ascii=False) for entry in entries)


def _total_count_differences(scope, running, candidate):
    if running["totalCount"] != candidate["totalCount"]:
        yield (
            f"{scope}: totalCount differs, running {running['totalCount']!r}, "
            f"candidate {candidate['totalCount']!r}"
        )


def _member_differences(running, candidate):
    running_names = {row["avatar"] for row in running["items"]}
    candidate_names = {row["avatar"] for row in candidate["items"]}
    for name in sorted(running_names - candidate_names):
        yield f"{name}: listed by the running side only"
    for name in sorted(candidate_names - running_names):
        yield f"{name}: listed by the candidate side only"
    for label, rows in (("running", running["items"]), ("candidate", candidate["items"])):
        for name, count in sorted(Counter(row["avatar"] for row in rows).items()):
            if count > 1:
                yield f"{name}: listed {count} times by the {label} side"


def _order_differences(running, candidate):
    both = {row["avatar"] for row in running["items"]} & {row["avatar"] for row in candidate["items"]}
    running_order = [row["avatar"] for row in running["items"] if row["avatar"] in both]
    candidate_order = [row["avatar"] for row in candidate["items"] if row["avatar"] in both]
    for place, (running_name, candidate_name) in enumerate(zip(running_order, candidate_order), start=1):
        if running_name != candidate_name:
            yield (
                f"overview: the candidate side lists {candidate_name} where the running side lists {running_name}, "
                f"at place {place} of the members both list"
            )
            return


def _no_member_findings(running, candidate):
    if not running["items"] and not candidate["items"]:
        yield "overview: neither side lists a member, so no member was compared"


def _type_differences(running, candidate):
    candidate_rows = {row["avatar"]: row for row in candidate["items"]}
    pairs = [(row["avatar"], row, candidate_rows[row["avatar"]]) for row in running["items"] if row["avatar"] in candidate_rows]
    pairs.append(("totals", running["totals"], candidate["totals"]))
    for scope, running_figures, candidate_figures in pairs:
        for figure in sorted(running_figures.keys() & candidate_figures.keys()):
            running_value = running_figures[figure]
            candidate_value = candidate_figures[figure]
            if None not in (running_value, candidate_value) and type(running_value) is not type(candidate_value):
                yield (
                    f"{scope}: {figure} is served as {type(running_value).__name__} by the running side "
                    f"and as {type(candidate_value).__name__} by the candidate side"
                )


FIELD_SHAPES = (
    ("row", lambda side: _fields_of(side["overview"]["items"])),
    ("totals", lambda side: set(side["overview"]["totals"])),
    ("admin", lambda side: set(side["admin"])),
    (LEDGER_ENTRY, lambda side: _fields_of(_all_entries(side))),
)


def _field_sets(running, candidate, step):
    findings = []
    added = set()
    figures_missing = False
    for scope, fields_of in FIELD_SHAPES:
        running_fields = fields_of(running)
        candidate_fields = fields_of(candidate)
        named = {addition.field for addition in step.additions if addition.scope == scope}
        added_here = named & (candidate_fields - running_fields)
        added.update(Addition(scope=scope, field=field) for field in added_here)
        compared_fields = candidate_fields - added_here
        figures_missing = figures_missing or (scope in FIGURE_SCOPES and running_fields != compared_fields)
        findings.extend(_one_sided_fields(scope, running_fields, compared_fields))
        findings.extend(_named_fields_not_added(step, scope, named, running_fields, candidate_fields))
    findings.extend(_unread_scopes(step))
    findings.extend(_entries_without_their_addition(candidate, step, added))
    return FieldSets(findings, figures_missing, [addition for addition in step.additions if addition in added])


def _one_sided_fields(scope, running_fields, candidate_fields):
    for field in sorted(running_fields - candidate_fields):
        yield f"{scope}: field {field} is served by the running side only"
    for field in sorted(candidate_fields - running_fields):
        yield f"{scope}: field {field} is served by the candidate side only"


def _named_fields_not_added(step, scope, named, running_fields, candidate_fields):
    for field in sorted(named - candidate_fields):
        yield f"{scope}: field {field}, {_addition_of(step)}, is not served by the candidate side"
    for field in sorted(named & candidate_fields & running_fields):
        yield f"{scope}: field {field}, {_addition_of(step)}, is served by the running side too"


def _unread_scopes(step):
    read_scopes = {scope for scope, _ in FIELD_SHAPES}
    for addition in step.additions:
        if addition.scope not in read_scopes:
            yield f"{addition.scope}: field {addition.field}, {_addition_of(step)}, names no scope the comparison reads"


def _entries_without_their_addition(candidate, step, added):
    entries = _all_entries(candidate)
    for addition in step.additions:
        if addition.scope == LEDGER_ENTRY and addition in added:
            left_out = sum(1 for entry in entries if addition.field not in entry)
            if left_out:
                yield (
                    f"{LEDGER_ENTRY}: field {addition.field}, {_addition_of(step)}, "
                    f"is left out of {left_out} of {len(entries)} candidate entries"
                )


def _addition_of(step):
    return f"an expected addition of the step from {step.name}"


def _row_field_differences(running_rows, candidate_rows):
    for label, rows in (("running", running_rows), ("candidate", candidate_rows)):
        served = _fields_of(rows)
        for row in rows:
            for field in sorted(served - row.keys()):
                yield f"{row['avatar']}: field {field} is left out of this row on the {label} side"


def _fields_of(objects):
    return {field for obj in objects for field in obj}


def _all_entries(side):
    return [
        entry
        for ledgers in side["ledgers"].values()
        for ledger in ledgers.values()
        for entry in ledger["items"]
    ]


def _admin_list_findings(running, candidate):
    for label, admin in (("running", running), ("candidate", candidate)):
        for field in ADMIN_LISTS:
            if field in admin and not isinstance(admin[field], list):
                yield f"admin: {field} is served as {type(admin[field]).__name__} by the {label} side, a list is expected"


def _admin_differences(running, candidate):
    for field in ADMIN_NAME_LISTS:
        if isinstance(running.get(field), list) and isinstance(candidate.get(field), list):
            only_running = Counter(running[field]) - Counter(candidate[field])
            only_candidate = Counter(candidate[field]) - Counter(running[field])
            for name in sorted(only_running.elements()):
                yield f"admin: {field} lists {name} in the running side only"
            for name in sorted(only_candidate.elements()):
                yield f"admin: {field} lists {name} in the candidate side only"
    for field in ADMIN_ENTRY_LISTS:
        if isinstance(running.get(field), list) and isinstance(candidate.get(field), list):
            running_entries = _entry_multiset(running[field])
            candidate_entries = _entry_multiset(candidate[field])
            for entry in sorted((running_entries - candidate_entries).elements()):
                yield f"admin: {field} lists {entry} in the running side only"
            for entry in sorted((candidate_entries - running_entries).elements()):
                yield f"admin: {field} lists {entry} in the candidate side only"


def _recompute_status_findings(side, admin):
    if not admin.get("lastSuccessfulRecompute"):
        yield f"admin: the {side} side shows no successful recompute"
    if admin.get("lastRecomputeFailure"):
        yield f"admin: the {side} side shows a recompute failure"
    failed = admin.get("failedAvatarNames", [])
    for name in failed if isinstance(failed, list) else []:
        yield f"admin: failedAvatarNames on the {side} side names {name}, whose recompute failed"


def _members_without_stored_sums(running, candidate):
    return {
        row["avatar"]
        for row in running["overview"]["items"]
        if not running.get("exact", {}).get(row["avatar"]) and not candidate.get("exact", {}).get(row["avatar"])
    }


def _stale_sums_findings(label, side, started, unstored):
    instants = side.get("recomputed", {})
    for row in side["overview"]["items"]:
        if row["avatar"] in unstored:
            continue
        instant = instants.get(row["avatar"])
        if instant is None or instant < started:
            yield f"{row['avatar']}: the {label} side did not recompute the sums in this run"


def _rounding_differences_of(label, side):
    overview = side["overview"]
    exact = side["exact"]
    stored_in_served_order = [exact.get(row["avatar"], {}) for row in overview["items"]]
    for row, stored in zip(overview["items"], stored_in_served_order):
        expected = member_figures(stored) or {figure: None for figure in GUILD_FIGURES}
        yield from _rounding_differences(label, row["avatar"], row, expected)
    yield from _rounding_differences(label, "totals", overview["totals"], guild_figures(stored_in_served_order))


def _rounding_differences(label, scope, shown, expected):
    for figure, value in expected.items():
        if figure in shown and shown[figure] != value:
            yield f"{scope}: {label} serves {figure} {shown[figure]!r}, its exact sums yield {value!r}"


def main(argv, environ, out, err=sys.stderr):
    try:
        arguments = _parser().parse_args(argv)
    except SystemExit:
        return 2
    try:
        return arguments.command(arguments, environ, out)
    except Exception as crash:
        err.write(f"compare_sides.py: {type(crash).__name__}: {crash}\n")
        return CRASH_EXIT_CODE


def _parser():
    parser = argparse.ArgumentParser(prog="compare_sides.py")
    commands = parser.add_subparsers(dest="name", required=True)

    wait = commands.add_parser("wait")
    wait.add_argument("--base-url", required=True)
    wait.add_argument("--timeout", type=float, required=True)
    wait.add_argument("--poll", type=float, required=True)
    wait.add_argument("--pid", type=int, required=True)
    wait.add_argument("--other-pid", type=int)
    wait.add_argument("--log")
    wait.set_defaults(command=_wait)

    alive = commands.add_parser("alive")
    alive.add_argument("--pid", type=int, required=True)
    alive.set_defaults(command=_alive)

    fetch = commands.add_parser("fetch")
    fetch.add_argument("--base-url", required=True)
    fetch.add_argument("--out", required=True)
    fetch.add_argument("--log")
    fetch.set_defaults(command=_fetch)

    occupied = commands.add_parser("occupied")
    occupied.add_argument("--group", type=int, required=True)
    occupied.set_defaults(command=_occupied)

    stop = commands.add_parser("stop")
    stop.add_argument("--group", type=int, required=True)
    stop.add_argument("--grace", type=float, required=True)
    stop.add_argument("--poll", type=float, required=True)
    stop.set_defaults(command=_stop)

    compare_command = commands.add_parser("compare")
    for name in ("running-wire", "running-db", "candidate-wire", "candidate-db"):
        compare_command.add_argument(f"--{name}", required=True)
    compare_command.add_argument("--started-at-millis", type=int)
    compare_command.set_defaults(command=_compare)
    return parser


def _wait(arguments, environ, out):
    access = SideAccess(arguments.base_url, environ.get(TOKEN_VARIABLE, ""), arguments.log, Pacer())
    try:
        recomputed = wait_for_recompute(
            lambda: access.get_json("/api/v1/admin/status", {}),
            arguments.timeout,
            arguments.poll,
            alive=lambda: is_alive(arguments.pid) and _other_alive(arguments),
        )
    except urllib.error.HTTPError as refusal:
        out.write(
            f"The side at {arguments.base_url} answered its admin status with HTTP {refusal.code}, "
            "which no recompute still pending answers, so the wait ends.\n"
        )
        return 1
    except LoginRefused as refusal:
        out.write(_refused_login(arguments, refusal))
        return 1
    if not recomputed and not is_alive(arguments.pid):
        out.write(f"The side at {arguments.base_url} is not running.\n")
    elif not recomputed and not _other_alive(arguments):
        out.write(f"While the side at {arguments.base_url} was awaited, the other side was not running any more.\n")
    elif not recomputed:
        out.write(
            f"No successful recompute showed at {arguments.base_url}, "
            f"within {arguments.timeout} seconds or before a failure.\n"
        )
    return 0 if recomputed else 1


def _refused_login(arguments, refusal):
    return f"The side at {arguments.base_url} refused the login with the console admin key from its log: {refusal}.\n"


def _other_alive(arguments):
    return arguments.other_pid is None or is_alive(arguments.other_pid)


def _alive(arguments, environ, out):
    return 0 if is_alive(arguments.pid) else 1


def _occupied(arguments, environ, out):
    return 0 if arguments.group >= 2 and (members_of(arguments.group) or is_alive(arguments.group)) else 1


def _fetch(arguments, environ, out):
    token = environ.get(TOKEN_VARIABLE)
    if not token:
        out.write(f"{TOKEN_VARIABLE} is not set in the environment.\n")
        return 2
    access = SideAccess(arguments.base_url, token, arguments.log, Pacer())
    try:
        fetched = fetch_side(access.get_json, PAGE_SIZE)
    except LoginRefused as refusal:
        out.write(_refused_login(arguments, refusal))
        return 1
    with open(arguments.out, "w", encoding="utf-8") as target:
        json.dump(fetched, target, ensure_ascii=False)
    return 0


def _stop(arguments, environ, out):
    if arguments.group < 2:
        out.write("Refusing to signal a process group below 2.\n")
        return 2
    if not stop_group(arguments.group, arguments.grace, arguments.poll):
        out.write(f"The process group {arguments.group} is still alive after the kill.\n")
        return 3
    return 0


def _compare(arguments, environ, out):
    running = _side_from(arguments.running_wire, arguments.running_db)
    candidate = _side_from(arguments.candidate_wire, arguments.candidate_db)
    report = compare(running, candidate, started=arguments.started_at_millis, step=RELEASE_STEP)
    out.write(report.render())
    return report.exit_code


def _side_from(wire_path, database_path):
    with open(wire_path, encoding="utf-8") as wire:
        side = json.load(wire)
    side["exact"] = read_exact_sums(database_path)
    side["recomputed"] = read_recompute_instants(database_path)
    return side


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:], os.environ, sys.stdout, sys.stderr))
