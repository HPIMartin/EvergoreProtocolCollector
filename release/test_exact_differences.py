import unittest

from compare_sides import compare
from sample_sides import ledgers_holding, side_of, storage_entry

STORED = {
    "bank_placement": 100,
    "bank_withdrawal": 30,
    "storage_placement": 30000,
    "storage_withdrawal": 2000,
    "storage_donation": 1000,
    "storage_craft_subsidy": 6000,
}


class ExactSums(unittest.TestCase):
    def test_an_ammunition_credit_the_candidate_adds_a_second_time_is_a_finding(self):
        ledgers = ledgers_holding(storage_entry("Pfeile", quantity=10, quality=100))
        credited_twice = dict(STORED, storage_placement=42000, storage_craft_subsidy=18000)
        running = side_of({"Alice": STORED}, ledgers=ledgers)
        candidate = side_of({"Alice": credited_twice}, ledgers=ledgers)

        tested = compare(running, candidate)

        self.assertIn("Alice: exact storage_placement differs, running 30000, candidate 42000 thousandths of a gold", tested.findings)
        self.assertIn("Alice: exact storage_craft_subsidy differs, running 6000, candidate 18000 thousandths of a gold", tested.findings)

    def test_a_drift_of_one_thousandth_in_an_exact_storage_sum_is_a_finding(self):
        drifted = dict(STORED, storage_placement=30001)
        running, candidate = side_of({"Alice": STORED}), side_of({"Alice": drifted})

        tested = compare(running, candidate)

        self.assertEqual(
            ["Alice: exact storage_placement differs, running 30000, candidate 30001 thousandths of a gold"],
            tested.findings,
        )

    def test_a_difference_in_a_bank_sum_names_no_thousandths(self):
        running, candidate = side_of({"Alice": STORED}), side_of({"Alice": dict(STORED, bank_placement=101)})

        tested = compare(running, candidate)

        self.assertIn("Alice: exact bank_placement differs, running 100, candidate 101", tested.findings)


if __name__ == "__main__":
    unittest.main()
