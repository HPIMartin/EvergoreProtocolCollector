import unittest

from compare_sides import compare
from release_step import Addition, ReleaseStep
from sample_sides import side, side_of

STORED = {
    "bank_placement": 500,
    "bank_withdrawal": 100,
    "storage_placement": 10500,
    "storage_withdrawal": 2500,
    "storage_donation": 500,
    "storage_craft_subsidy": 250,
}
STEP = ReleaseStep(
    name="1.0.0 to 1.1.0",
    additions=(Addition(scope="row", field="active"), Addition(scope="admin", field="nextCollectionFrom")),
)


def identical_sides():
    return side_of({"Alice": STORED}), side_of({"Alice": STORED})


def plain_sides():
    return side(), side()


class Rendering(unittest.TestCase):
    def test_findings_are_listed_and_the_verdict_names_the_exit_status(self):
        running, candidate = identical_sides()
        candidate["overview"]["items"][0]["bankDeposited"] = 7

        report = compare(running, candidate)

        tested = report.render()
        self.assertIn("Alice: bankDeposited differs, running 500, candidate 7", tested)
        self.assertIn("FAIL", tested)
        self.assertEqual(1, report.exit_code)

    def test_a_passing_report_says_pass(self):
        running, candidate = plain_sides()

        tested = compare(running, candidate).render()

        self.assertIn("PASS", tested)
        self.assertNotIn("FAIL", tested)

    def test_the_admin_run_instants_are_said_to_be_not_compared(self):
        running, candidate = identical_sides()

        tested = compare(running, candidate).render()

        self.assertIn("The five run instants of the admin status are not compared", tested)

    def test_the_report_says_that_no_deviation_is_expected(self):
        running, candidate = identical_sides()

        rendered = compare(running, candidate).render()

        self.assertIn("Expected deviations: none, every difference between the two sides is a finding.", rendered.splitlines())

    def test_the_report_names_the_fields_the_step_adds_as_expected_and_no_longer_says_none_is(self):
        running, candidate = identical_sides()
        candidate["overview"]["items"][0]["active"] = True
        candidate["admin"]["nextCollectionFrom"] = None

        rendered = compare(running, candidate, step=STEP).render()

        self.assertIn(
            "Expected additions of the step from 1.0.0 to 1.1.0, each served by the candidate side only: "
            "row field active, admin field nextCollectionFrom; every other difference between the two sides is a finding.",
            rendered.splitlines(),
        )
        self.assertNotIn("Expected deviations: none", rendered)
        self.assertIn("PASS", rendered)

    def test_a_report_that_ends_on_a_sum_that_is_not_finite_still_names_the_expected_additions(self):
        running, candidate = identical_sides()
        candidate["overview"]["items"][0]["active"] = True
        candidate["admin"]["nextCollectionFrom"] = None
        candidate["exact"] = {"Alice": {**STORED, "bank_placement": float("nan")}}

        rendered = compare(running, candidate, step=STEP).render()

        self.assertIn("row field active, admin field nextCollectionFrom", rendered)
        self.assertIn("FAIL", rendered)

    def test_a_report_that_ends_on_a_sum_that_is_not_finite_still_lists_an_addition_the_candidate_does_not_serve(self):
        running, candidate = identical_sides()
        candidate["overview"]["items"][0]["active"] = True
        candidate["exact"] = {"Alice": {**STORED, "bank_placement": float("nan")}}

        rendered = compare(running, candidate, step=STEP).render()

        self.assertIn(
            "  - admin: field nextCollectionFrom, an expected addition of the step from 1.0.0 to 1.1.0, "
            "is not served by the candidate side",
            rendered.splitlines(),
        )

    def test_an_addition_the_step_names_twice_is_named_once_as_expected(self):
        running, candidate = identical_sides()
        candidate["overview"]["items"][0]["active"] = True
        twice = ReleaseStep(name="1.0.0 to 1.1.0", additions=(Addition(scope="row", field="active"),) * 2)

        rendered = compare(running, candidate, step=twice).render()

        self.assertIn(
            "Expected additions of the step from 1.0.0 to 1.1.0, each served by the candidate side only: "
            "row field active; every other difference between the two sides is a finding.",
            rendered.splitlines(),
        )

    def test_a_step_whose_additions_were_all_findings_names_none_as_expected(self):
        running, candidate = identical_sides()

        rendered = compare(running, candidate, step=STEP).render()

        self.assertIn(
            "Expected additions of the step from 1.0.0 to 1.1.0, each served by the candidate side only: "
            "none; every other difference between the two sides is a finding.",
            rendered.splitlines(),
        )


if __name__ == "__main__":
    unittest.main()
