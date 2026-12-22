LEDGER_SUMS = ("bank_placement", "bank_withdrawal", "storage_placement", "storage_withdrawal")
THOUSANDTHS_PER_GOLD = 1000


def whole_gold_of(thousandths):
    if thousandths < 0:
        return -whole_gold_of(-thousandths)
    return (thousandths + THOUSANDTHS_PER_GOLD // 2) // THOUSANDTHS_PER_GOLD


def is_computed(stored):
    return all(key in stored for key in LEDGER_SUMS)


def member_figures(stored):
    if not is_computed(stored):
        return None
    net = _net_of(stored["bank_placement"], stored["bank_withdrawal"], stored["storage_placement"], stored["storage_withdrawal"])
    figures = {
        "bankWithdrawn": stored["bank_withdrawal"],
        "bankDeposited": stored["bank_placement"],
        "storageWithdrawn": whole_gold_of(stored["storage_withdrawal"]),
        "storageDeposited": whole_gold_of(stored["storage_placement"]),
        "net": whole_gold_of(net),
        "donation": None,
        "craftSubsidy": None,
        "balance": None,
    }
    if _has_guild_share(stored):
        donation = stored["storage_donation"]
        craft_subsidy = stored["storage_craft_subsidy"]
        figures["donation"] = whole_gold_of(donation)
        figures["craftSubsidy"] = whole_gold_of(craft_subsidy)
        figures["balance"] = whole_gold_of(net + donation - craft_subsidy)
    return figures


def guild_figures(stored_in_served_order):
    if not all(is_computed(stored) for stored in stored_in_served_order):
        return {figure: None for figure in GUILD_FIGURES}
    bank_placement = sum(stored["bank_placement"] for stored in stored_in_served_order)
    bank_withdrawal = sum(stored["bank_withdrawal"] for stored in stored_in_served_order)
    storage_placement = sum(stored["storage_placement"] for stored in stored_in_served_order)
    storage_withdrawal = sum(stored["storage_withdrawal"] for stored in stored_in_served_order)
    net = _net_of(bank_placement, bank_withdrawal, storage_placement, storage_withdrawal)
    figures = {
        "bankWithdrawn": bank_withdrawal,
        "bankDeposited": bank_placement,
        "storageWithdrawn": whole_gold_of(storage_withdrawal),
        "storageDeposited": whole_gold_of(storage_placement),
        "net": whole_gold_of(net),
        "donation": None,
        "craftSubsidy": None,
        "balance": None,
        "storageValue": None,
    }
    if all(_has_guild_share(stored) for stored in stored_in_served_order):
        donation = sum(stored["storage_donation"] for stored in stored_in_served_order)
        craft_subsidy = sum(stored["storage_craft_subsidy"] for stored in stored_in_served_order)
        figures["donation"] = whole_gold_of(donation)
        figures["craftSubsidy"] = whole_gold_of(craft_subsidy)
        figures["balance"] = whole_gold_of(net + donation - craft_subsidy)
        figures["storageValue"] = whole_gold_of(storage_placement + donation - craft_subsidy - storage_withdrawal)
    return figures


GUILD_FIGURES = (
    "bankWithdrawn",
    "bankDeposited",
    "storageWithdrawn",
    "storageDeposited",
    "net",
    "donation",
    "craftSubsidy",
    "balance",
    "storageValue",
)


def _has_guild_share(stored):
    return "storage_donation" in stored and "storage_craft_subsidy" in stored


def _net_of(bank_placement, bank_withdrawal, storage_placement, storage_withdrawal):
    return (bank_placement - bank_withdrawal) * THOUSANDTHS_PER_GOLD + storage_placement - storage_withdrawal
