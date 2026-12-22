import math
import sqlite3
from pathlib import Path

from candidate_rules import THOUSANDTHS_PER_GOLD

BANK_SUMS = ("bank_placement", "bank_withdrawal")
STORAGE_SUMS = ("storage_placement", "storage_withdrawal", "storage_donation", "storage_craft_subsidy")
OLD_SPELLING = {"bank_withdrawl": "bank_withdrawal", "storage_withdrawl": "storage_withdrawal"}
PREFIXES = BANK_SUMS + STORAGE_SUMS + tuple(OLD_SPELLING)
FLOATING_POINT_ERROR_IN_THOUSANDTHS = 0.1


def read_exact_sums(database):
    stored = list(_stored_sums(database))
    read_storage_sum = _reading_of_storage_sums({prefix for prefix, _, _ in stored})
    sums = {}
    for prefix, member, value in stored:
        name = OLD_SPELLING.get(prefix, prefix)
        sums.setdefault(member, {})[name] = int(value) if name in BANK_SUMS else read_storage_sum(value)
    return sums


def _stored_sums(database):
    for key, value in _meta_rows(database):
        for prefix in PREFIXES:
            if key.startswith(prefix + "_"):
                yield prefix, key[len(prefix) + 1 :], value


def _reading_of_storage_sums(prefixes):
    old = prefixes & set(OLD_SPELLING)
    new = prefixes & set(OLD_SPELLING.values())
    if old and new:
        raise ValueError("the store holds sums under both spellings of withdrawal, so the unit of its storage sums is unknown")
    if not old and not new and prefixes & set(STORAGE_SUMS):
        raise ValueError("the store holds storage sums and no withdrawal, so the unit of its storage sums is unknown")
    return _thousandths_of_gold if old else _thousandths


def _thousandths_of_gold(text):
    exact = float(text) * THOUSANDTHS_PER_GOLD
    if not math.isfinite(exact) or abs(exact - round(exact)) > FLOATING_POINT_ERROR_IN_THOUSANDTHS:
        return exact
    return round(exact)


def _thousandths(text):
    try:
        return int(text)
    except ValueError:
        return float(text)


def read_recompute_instants(database):
    prefix = "sums_recomputed_at_"
    return {key[len(prefix) :]: int(value) for key, value in _meta_rows(database) if key.startswith(prefix)}


def _meta_rows(database):
    connection = sqlite3.connect(Path(database).resolve().as_uri() + "?mode=ro", uri=True)
    try:
        return connection.execute("SELECT key, value FROM metaInformation").fetchall()
    finally:
        connection.close()
