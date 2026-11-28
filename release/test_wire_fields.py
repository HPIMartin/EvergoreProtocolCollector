import unittest

from compare_sides import compare
from release_step import Addition, ReleaseStep
from sample_sides import admin, row, side, totals, without


def entry(**extra):
    return {"item": "Eisen", "quantity": 1, **extra}


def with_entries(*entries):
    ledger = {"totalCount": len(entries), "items": list(entries)}
    return side(ledgers={"Alice": {"bank": {"totalCount": 0, "items": []}, "storage": ledger}})


class UnlistedFields(unittest.TestCase):
    def test_an_extra_row_field_on_the_candidate_is_a_finding_naming_field_and_side(self):
        running = side([row("Alice")])
        candidate = side([row("Alice", rank=3)])

        tested = compare(running, candidate)

        self.assertEqual(1, len(tested.findings))
        for expected in ("row", "rank", "candidate"):
            self.assertIn(expected, tested.findings[0])

    def test_a_row_field_only_the_running_side_serves_is_a_finding(self):
        running = side([row("Alice")])
        candidate = side([without(row("Alice"), "donation")])

        tested = compare(running, candidate)

        found = [f for f in tested.findings if "donation" in f and "running" in f]
        self.assertEqual(1, len(found))

    def test_a_figure_one_candidate_row_leaves_out_is_a_finding_for_that_member(self):
        running = side([row("Alice"), row("Bob")])
        candidate = side([row("Alice"), without(row("Bob"), "net", "bankDeposited")])

        tested = compare(running, candidate)

        self.assertEqual(
            [
                "Bob: field bankDeposited is left out of this row on the candidate side",
                "Bob: field net is left out of this row on the candidate side",
            ],
            tested.findings,
        )

    def test_a_figure_one_running_row_leaves_out_is_a_finding_and_no_crash(self):
        running = side([row("Alice"), without(row("Bob"), "net")])
        candidate = side([row("Alice"), row("Bob")])

        tested = compare(running, candidate)

        self.assertEqual(["Bob: field net is left out of this row on the running side"], tested.findings)

    def test_a_figure_the_running_side_serves_in_no_row_is_a_finding_and_no_crash(self):
        running = side([without(row("Alice"), "net")], without(totals(), "net"))
        candidate = side([row("Alice")])

        tested = compare(running, candidate)

        self.assertEqual(
            ["row: field net is served by the candidate side only", "totals: field net is served by the candidate side only"],
            tested.findings,
        )

    def test_a_field_no_candidate_row_serves_is_one_finding_not_one_per_member(self):
        running = side([row("Alice"), row("Bob")])
        candidate = side([without(row("Alice"), "donation"), without(row("Bob"), "donation")])

        tested = compare(running, candidate)

        self.assertEqual(["row: field donation is served by the running side only"], tested.findings)

    def test_a_totals_field_difference_is_a_finding(self):
        running = side(overview_totals=totals())
        candidate = side(overview_totals=totals(extra=1))

        tested = compare(running, candidate)

        self.assertEqual(1, len(tested.findings))
        for expected in ("totals", "extra", "candidate"):
            self.assertIn(expected, tested.findings[0])

    def test_an_admin_status_field_difference_is_a_finding(self):
        running = side(admin=admin())
        candidate = side(admin=admin(surprise=1))

        tested = compare(running, candidate)

        self.assertEqual(1, len(tested.findings))
        for expected in ("admin", "surprise", "candidate"):
            self.assertIn(expected, tested.findings[0])

    def test_a_ledger_entry_field_difference_is_a_finding(self):
        running = with_entries(entry())
        candidate = with_entries(entry(source="x"))

        tested = compare(running, candidate)

        found = [f for f in tested.findings if "ledger entry" in f and "source" in f]
        self.assertEqual(1, len(found))
        self.assertIn("candidate", found[0])


class CandidateOnlyFields(unittest.TestCase):
    def test_every_field_only_the_candidate_serves_is_a_finding(self):
        running = side(
            [without(row("Alice"), "balance")],
            without(totals(), "balance", "storageValue"),
            admin=without(admin(), "roundTrips", "roundTripAbstentions"),
        )
        candidate = side()

        tested = compare(running, candidate)

        self.assertCountEqual(
            [
                "row: field balance is served by the candidate side only",
                "totals: field balance is served by the candidate side only",
                "totals: field storageValue is served by the candidate side only",
                "admin: field roundTripAbstentions is served by the candidate side only",
                "admin: field roundTrips is served by the candidate side only",
            ],
            tested.findings,
        )


ACTIVE_ROW = Addition(scope="row", field="active")
NEXT_COLLECTION = Addition(scope="admin", field="nextCollectionFrom")


def step_adding(*additions):
    return ReleaseStep(name="1.0.0 to 1.1.0", additions=additions)


STEP = step_adding(ACTIVE_ROW, NEXT_COLLECTION)


def with_additions(rows, **figures):
    return side(rows, admin=admin(nextCollectionFrom=None), **figures)


class ExpectedAdditions(unittest.TestCase):
    def test_a_row_field_the_step_adds_ends_nothing_and_every_figure_is_still_compared(self):
        running = side([row("Alice")])
        candidate = with_additions([row("Alice", active=True, bankDeposited=7)])

        tested = compare(running, candidate, step=STEP)

        self.assertEqual(["Alice: bankDeposited differs, running 0, candidate 7"], tested.findings)

    def test_a_field_the_step_adds_is_no_finding_in_any_scope_the_comparison_reads(self):
        for scope, running, candidate in (
            ("row", side([row("Alice")]), side([row("Alice", rank=3)])),
            ("totals", side(), side(overview_totals=totals(rank=3))),
            ("admin", side(), side(admin=admin(rank=3))),
            ("ledger entry", with_entries(entry()), with_entries(entry(rank=3))),
        ):
            with self.subTest(scope=scope):
                tested = compare(running, candidate, step=step_adding(Addition(scope=scope, field="rank")))

                self.assertEqual([], tested.findings)

    def test_a_ledger_entry_that_differs_beside_the_field_the_step_adds_is_still_a_finding(self):
        running = with_entries(entry())
        candidate = with_entries(entry(rank=3, quantity=2))

        tested = compare(running, candidate, step=step_adding(Addition(scope="ledger entry", field="rank")))

        self.assertEqual(
            [
                'Alice storage ledger: 1 more of {"item": "Eisen", "quantity": 1} in the running side only',
                'Alice storage ledger: 1 more of {"item": "Eisen", "quantity": 2} in the candidate side only',
            ],
            tested.findings,
        )

    def test_a_ledger_entry_field_the_step_adds_that_a_candidate_entry_leaves_out_is_a_finding(self):
        running = with_entries(entry(), entry())
        candidate = with_entries(entry(rank=1), entry())

        tested = compare(running, candidate, step=step_adding(Addition(scope="ledger entry", field="rank")))

        self.assertEqual(
            ["ledger entry: field rank, an expected addition of the step from 1.0.0 to 1.1.0, is left out of 1 of 2 candidate entries"],
            tested.findings,
        )

    def test_a_ledger_entry_field_the_step_adds_that_no_candidate_entry_serves_is_one_finding(self):
        running = with_entries(entry())
        candidate = with_entries(entry())

        tested = compare(running, candidate, step=step_adding(Addition(scope="ledger entry", field="rank")))

        self.assertEqual(
            ["ledger entry: field rank, an expected addition of the step from 1.0.0 to 1.1.0, is not served by the candidate side"],
            tested.findings,
        )

    def test_a_field_only_the_candidate_serves_that_the_step_does_not_name_still_ends_the_comparison(self):
        running = side([row("Alice")])
        candidate = with_additions([row("Alice", active=True, rank=3, bankDeposited=7)])

        tested = compare(running, candidate, step=STEP)

        self.assertEqual(["row: field rank is served by the candidate side only"], tested.findings)

    def test_a_field_the_step_names_in_another_scope_is_no_expected_addition(self):
        running = side([row("Alice")])
        candidate = side([row("Alice", active=True, nextCollectionFrom=None)])

        tested = compare(running, candidate, step=STEP)

        self.assertCountEqual(
            [
                "row: field nextCollectionFrom is served by the candidate side only",
                "admin: field nextCollectionFrom, an expected addition of the step from 1.0.0 to 1.1.0, is not served by the candidate side",
            ],
            tested.findings,
        )

    def test_an_addition_the_candidate_does_not_serve_is_a_finding(self):
        running = side([row("Alice")])
        candidate = with_additions([row("Alice")])

        tested = compare(running, candidate, step=STEP)

        self.assertEqual(
            ["row: field active, an expected addition of the step from 1.0.0 to 1.1.0, is not served by the candidate side"],
            tested.findings,
        )

    def test_an_addition_the_step_names_twice_counts_once(self):
        running = side([row("Alice")])
        candidate = side([row("Alice")])

        tested = compare(running, candidate, step=step_adding(ACTIVE_ROW, ACTIVE_ROW))

        self.assertEqual(
            ["row: field active, an expected addition of the step from 1.0.0 to 1.1.0, is not served by the candidate side"],
            tested.findings,
        )

    def test_a_named_field_only_the_running_side_serves_is_no_addition_and_ends_the_comparison(self):
        running = side([row("Alice", active=True)])
        candidate = with_additions([row("Alice", bankDeposited=7)])

        tested = compare(running, candidate, step=STEP)

        self.assertCountEqual(
            [
                "row: field active is served by the running side only",
                "row: field active, an expected addition of the step from 1.0.0 to 1.1.0, is not served by the candidate side",
            ],
            tested.findings,
        )

    def test_a_named_field_both_sides_serve_is_a_finding_and_compared_like_any_other(self):
        running = side([row("Alice", active=False)])
        candidate = with_additions([row("Alice", active=True)])

        tested = compare(running, candidate, step=STEP)

        self.assertCountEqual(
            [
                "row: field active, an expected addition of the step from 1.0.0 to 1.1.0, is served by the running side too",
                "Alice: active differs, running False, candidate True",
            ],
            tested.findings,
        )

    def test_an_addition_in_a_scope_the_comparison_does_not_read_is_a_finding(self):
        running = side([row("Alice")])
        candidate = side([row("Alice")])

        tested = compare(running, candidate, step=step_adding(Addition(scope="rows", field="active")))

        self.assertEqual(
            ["rows: field active, an expected addition of the step from 1.0.0 to 1.1.0, names no scope the comparison reads"],
            tested.findings,
        )

    def test_an_addition_in_an_unread_scope_that_the_step_names_twice_is_one_finding(self):
        unread = Addition(scope="rows", field="active")
        running = side([row("Alice")])
        candidate = side([row("Alice")])

        tested = compare(running, candidate, step=step_adding(unread, unread))

        self.assertEqual(
            ["rows: field active, an expected addition of the step from 1.0.0 to 1.1.0, names no scope the comparison reads"],
            tested.findings,
        )


class AdminValues(unittest.TestCase):
    def test_run_instants_are_not_compared(self):
        running = side(admin=admin(lastSuccessfulRecompute="2026-10-10T08:00:00Z"))
        candidate = side(admin=admin(lastSuccessfulRecompute="2026-10-10T09:00:00Z"))

        tested = compare(running, candidate)

        self.assertEqual([], tested.findings)

    def test_name_lists_are_compared_as_multisets(self):
        running = side(admin=admin(unknownItemNames=["Zwerg", "Älf"]))
        candidate = side(admin=admin(unknownItemNames=["Älf", "Zwerg"]))

        tested = compare(running, candidate)

        self.assertEqual([], tested.findings)

    def test_an_admin_name_list_served_as_anything_but_a_list_is_a_finding_and_no_crash(self):
        for field in ("unknownItemNames", "failedAvatarNames"):
            with self.subTest(field=field):
                running = side(admin=admin())
                candidate = side(admin=admin(**{field: None}))

                tested = compare(running, candidate)

                self.assertEqual([f"admin: {field} is served as NoneType by the candidate side, a list is expected"], tested.findings)

    def test_a_name_only_one_side_lists_is_a_finding(self):
        running = side(admin=admin(unknownItemNames=["Zwerg"]))
        candidate = side(admin=admin(unknownItemNames=[]))

        tested = compare(running, candidate)

        self.assertEqual(1, len(tested.findings))
        for expected in ("unknownItemNames", "Zwerg", "running"):
            self.assertIn(expected, tested.findings[0])

    def test_round_trips_served_as_anything_but_a_list_are_a_finding_on_either_side(self):
        trip = {"avatar": "Älf", "item": "Drachenzunder", "quantity": 150}
        for field in ("roundTrips", "roundTripAbstentions"):
            for served, kind in ((None, "NoneType"), ({}, "dict"), ("x", "str"), (0, "int")):
                for label in ("running", "candidate"):
                    with self.subTest(field=field, served=served, side=label):
                        sides = {name: side(admin=admin(**{field: [trip]})) for name in ("running", "candidate")}
                        sides[label]["admin"][field] = served

                        tested = compare(sides["running"], sides["candidate"])

                        self.assertEqual([f"admin: {field} is served as {kind} by the {label} side, a list is expected"], tested.findings)

    def test_a_round_trip_only_one_side_lists_is_a_finding_for_each_side(self):
        running = side(admin=admin(roundTrips=[{"avatar": "Älf", "item": "Drachenzunder", "quantity": 150}]))
        candidate = side(admin=admin(roundTrips=[{"avatar": "Älf", "item": "Drachenzunder", "quantity": 151}]))

        tested = compare(running, candidate)

        self.assertEqual(
            [
                'admin: roundTrips lists {"avatar": "Älf", "item": "Drachenzunder", "quantity": 150} in the running side only',
                'admin: roundTrips lists {"avatar": "Älf", "item": "Drachenzunder", "quantity": 151} in the candidate side only',
            ],
            tested.findings,
        )

    def test_a_round_trip_abstention_only_one_side_lists_is_a_finding(self):
        running = side(admin=admin(roundTripAbstentions=[{"avatar": "Bambor", "item": "Drachenzunder"}]))
        candidate = side(admin=admin(roundTripAbstentions=[]))

        tested = compare(running, candidate)

        self.assertEqual(
            ['admin: roundTripAbstentions lists {"avatar": "Bambor", "item": "Drachenzunder"} in the running side only'],
            tested.findings,
        )

    def test_round_trips_listed_in_another_order_are_no_finding(self):
        trips = [{"avatar": "Älf", "item": "Drachenzunder", "quantity": 150}, {"avatar": "Bambor", "item": "Eisen", "quantity": 2}]
        running = side(admin=admin(roundTrips=trips))
        candidate = side(admin=admin(roundTrips=list(reversed(trips))))

        tested = compare(running, candidate)

        self.assertEqual([], tested.findings)


if __name__ == "__main__":
    unittest.main()
