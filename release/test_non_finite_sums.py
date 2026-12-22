import unittest

from compare_sides import compare
from sample_sides import side_of

STORED = {
    "bank_placement": 500,
    "bank_withdrawal": 100,
    "storage_placement": 10500,
    "storage_withdrawal": 2500,
    "storage_donation": 500,
    "storage_craft_subsidy": 250,
}


class InexactSums(unittest.TestCase):
    def test_a_stored_sum_that_is_not_finite_is_a_finding_naming_the_member_and_the_key(self):
        for label, value in (("nan", float("nan")), ("inf", float("inf")), ("-inf", float("-inf"))):
            for side_name in ("running", "candidate"):
                with self.subTest(value=label, side=side_name):
                    running = side_of({"Alice": STORED})
                    candidate = side_of({"Alice": STORED})
                    {"running": running, "candidate": candidate}[side_name]["exact"]["Alice"] = {
                        **STORED,
                        "storage_withdrawal": value,
                    }

                    tested = compare(running, candidate)

                    self.assertEqual(
                        [f"Alice: exact storage_withdrawal is {label} on the {side_name} side"], tested.findings
                    )

    def test_a_stored_sum_that_is_no_whole_number_of_thousandths_is_a_finding_naming_the_member_and_the_key(self):
        running = side_of({"Alice": STORED})
        candidate = side_of({"Alice": STORED})
        running["exact"]["Alice"] = {**STORED, "storage_withdrawal": 1000.5}

        tested = compare(running, candidate)

        self.assertEqual(
            ["Alice: exact storage_withdrawal is 1000.5 thousandths of a gold on the running side, which is no whole number"], tested.findings
        )


if __name__ == "__main__":
    unittest.main()
