import hashlib
import sqlite3
import unittest
from pathlib import Path

from exact_sums import read_exact_sums, read_recompute_instants
from temp_directories import temp_directory


def meta_store(test, rows):
    directory = temp_directory(test)
    path = directory / "temp.sqlite"
    connection = sqlite3.connect(path)
    connection.execute("CREATE TABLE metaInformation (key VARCHAR, value VARCHAR)")
    connection.executemany("INSERT INTO metaInformation VALUES (?, ?)", rows)
    connection.commit()
    connection.close()
    return path


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def refusal_of(path):
    try:
        read_exact_sums(path)
    except ValueError as refusal:
        return str(refusal)
    return "read without a refusal"


class ExactSums(unittest.TestCase):
    def test_a_store_in_gold_under_the_old_keys_is_read_in_thousandths_under_the_keys_of_today(self):
        path = meta_store(
            self,
            [
                ("bank_placement_Älf Beispiel", "10485363"),
                ("bank_withdrawl_Älf Beispiel", "120"),
                ("storage_placement_Älf Beispiel", "2733625.2"),
                ("storage_withdrawl_Älf Beispiel", "9889929.600000001"),
                ("storage_donation_Älf Beispiel", "2.79223554E7"),
                ("storage_craft_subsidy_Älf Beispiel", "155.39999999999998"),
                ("sums_recomputed_at_Älf Beispiel", "1760000000000"),
                ("last_updated", "10.10.2026 08:00"),
            ]
        )

        tested = read_exact_sums(path)

        self.assertEqual(
            {
                "Älf Beispiel": {
                    "bank_placement": 10485363,
                    "bank_withdrawal": 120,
                    "storage_placement": 2733625200,
                    "storage_withdrawal": 9889929600,
                    "storage_donation": 27922355400,
                    "storage_craft_subsidy": 155400,
                }
            },
            tested,
        )
        self.assertEqual({int}, {type(value) for value in tested["Älf Beispiel"].values()})

    def test_a_store_in_thousandths_is_read_as_it_stands(self):
        path = meta_store(
            self,
            [
                ("bank_placement_Bob", "500"),
                ("bank_withdrawal_Bob", "100"),
                ("storage_placement_Bob", "4200"),
                ("storage_withdrawal_Bob", "3600"),
            ],
        )

        tested = read_exact_sums(path)

        self.assertEqual(
            {"Bob": {"bank_placement": 500, "bank_withdrawal": 100, "storage_placement": 4200, "storage_withdrawal": 3600}}, tested
        )
        self.assertEqual({int}, {type(value) for value in tested["Bob"].values()})

    def test_a_gold_sum_further_from_a_thousandth_than_a_floating_point_error_stays_a_fraction(self):
        path = meta_store(self, [("storage_withdrawl_Bob", "1.0005")])

        tested = read_exact_sums(path)

        self.assertEqual({"Bob": {"storage_withdrawal": 1000.5}}, tested)

    def test_a_gold_sum_is_read_as_the_thousandth_it_lies_within_a_tenth_of_a_thousandth_of(self):
        path = meta_store(self, [("storage_withdrawl_Near", "1.00009"), ("storage_withdrawl_Far", "1.00011")])

        tested = read_exact_sums(path)

        self.assertEqual(1000, tested["Near"]["storage_withdrawal"])
        self.assertAlmostEqual(1000.11, tested["Far"]["storage_withdrawal"])

    def test_a_sum_that_is_not_finite_is_read_as_it_is_in_either_unit(self):
        for key in ("storage_withdrawl_Bob", "storage_withdrawal_Bob"):
            for value in ("NaN", "Infinity", "-Infinity"):
                with self.subTest(key=key, value=value):
                    path = meta_store(self, [(key, value)])

                    tested = read_exact_sums(path)

                    self.assertEqual(repr(float(value)), repr(tested["Bob"]["storage_withdrawal"]))

    def test_a_store_that_holds_both_spellings_of_withdrawal_is_refused(self):
        path = meta_store(self, [("storage_withdrawl_Alice", "4.2"), ("storage_withdrawal_Bob", "4200")])

        refusal = refusal_of(path)

        self.assertIn("both spellings of withdrawal", refusal)

    def test_a_store_whose_storage_sums_come_without_a_withdrawal_is_refused(self):
        path = meta_store(self, [("storage_placement_Bob", "4200")])

        refusal = refusal_of(path)

        self.assertIn("no withdrawal", refusal)

    def test_a_sum_that_is_not_stored_is_absent(self):
        path = meta_store(self, [("bank_placement_Bob", "5")])

        tested = read_exact_sums(path)

        self.assertEqual({"Bob": {"bank_placement": 5}}, tested)

    def test_a_member_with_only_a_recompute_instant_has_no_sums(self):
        path = meta_store(self, [("sums_recomputed_at_Bob", "1")])

        tested = read_exact_sums(path)

        self.assertEqual({}, tested)

    def test_the_recompute_instant_of_every_member_is_read_in_epoch_millis(self):
        path = meta_store(
            self,
            [
                ("sums_recomputed_at_Älf Beispiel", "1760000000000"),
                ("sums_recomputed_at_Bob", "5"),
                ("bank_placement_Bob", "5"),
            ],
        )

        tested = read_recompute_instants(path)

        self.assertEqual({"Älf Beispiel": 1760000000000, "Bob": 5}, tested)

    def test_the_store_is_left_as_it_was(self):
        path = meta_store(self, [("bank_placement_Bob", "5")])
        before = digest(path)

        read_exact_sums(path)

        self.assertEqual(before, digest(path))


if __name__ == "__main__":
    unittest.main()
