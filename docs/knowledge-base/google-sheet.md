# 02: The Google Sheet (the thing being replaced)

- **Source:** the guild's Google Sheet (CSV export, reverse-engineered). Snapshot: **July 2022**.
- **Document ID:** kept out of the repo (local notes, alongside the Evergore credentials).
- **Reading the sheet:** use the gviz CSV endpoint
  `https://docs.google.com/spreadsheets/d/<DOC_ID>/gviz/tq?tqx=out:csv&gid=<GID>`. The plain
  `/export?format=csv` redirect expires first; gviz is reliable.
- The CSV export only sees the one visible tab; the workbook holds eight (read 2026-12-24).

## What the sheet is

- A **guild contribution dashboard**: one row per guild member (Avatar).
- A "Datum von / bis" (date from/to) range at the top defines the time window; snapshot covers
  up to 10.07.2022.
- The guild tag visible in the sheet is **`[Boten]`**.

## Column model (reverse-engineered)

Each row: avatar name plus 11 value columns. Headers are merged/German; mapping below derived by
**checking arithmetic against data** (confidence noted).

| Col | Header group | Meaning | Sign | Confidence |
|----:|--------------|---------|------|------------|
| 0 | (none) | **Avatar** (member name) | (n/a) | certain |
| 1 | Transaktionsbericht | **Bank-Einzahlung**: gold paid *into* the guild bank | + | high |
| 2 | Transaktionsbericht | **Bank-Auszahlung**: gold taken *out* of the bank | − | high |
| 3 | Transaktionsbericht | **Einlagerung**: gold-value of items deposited to storage | + | high |
| 4 | Transaktionsbericht | **Entnahme**: gold-value of items withdrawn from storage | − | high |
| 5 | Transaktionsbericht ("Summe") | **Net of the four sums = col1 + col2 + col3 + col4** | ± | **verified** |
| 6 to 8 | erzeugter Gildenmehrwert | **Value added of the storage deposits**, absolute, as a share of the deposits (`col6 / col3`, capped 100%) and as a share of the withdrawals | +, % | read from the workbook's formulas |
| 9 | geschätzte Jagdeinlagerungen | **Count of the avatar's hunt days**: the days on which it deposited hunt loot or gems | int | read from the workbook's formulas |
| 10 | letzte Lageraktivität | **Last storage activity** timestamp (`dd.MM HH:mm`) | (n/a) | high |
| 11 | letzte Bankaktivität | **Last bank activity** timestamp (empty if member never used the bank) | (n/a) | high |

### Verification of the core formula (col5)

`Summe = Bank-Einzahlung + Bank-Auszahlung + Einlagerung + Entnahme`
(withdrawals negative: deposits minus withdrawals). Checked against rows:

- **Alessia:** 57 938 + 0 + 45 120 − 200 608 = **−97 550** ✓
- **Bambor:** 58 410 + 0 + 169 254 − 226 494 = **1 170** ✓
- **Evildead:** 45 217 + 0 + 292 118 − 239 370 = **97 965** ✓
- **Fugger:** 0 − 247 053 + 1 171 710 − 1 978 211 = **−1 053 554** ✓
- **Aargh** (storage-only, no bank): 0 + 0 + 44 208 − 44 208 = **0** ✓ (and col11 is empty)

### Verification of col7

`col7 ≈ col6 / col3` (capped 100%):

- **Bambor:** 92 082 / 169 254 = **54%** ✓
- **Evildead:** 151 792 / 292 118 = **52%** ✓
- **Aargh:** 19 314 / 44 208 = **44%** ✓

## Sheet ↔ software mapping (the gap)

| Sheet concept | Software status |
|---------------|-----------------|
| Bank-Einzahlung / -Auszahlung (col1/2) | ✅ Computed by `EvergoreDataEvaluator` (bank placement / withdrawal), stored in `MetaInformation`, shown in `/overview`. |
| Entnahme value (col4) | ✅ Computed by `EvergoreDataEvaluator` (storage withdrawal, quality-scaled), stored in `MetaInformation`, served as `storageWithdrawn`, on the sheet's own rule of 60 % of market value. |
| Einlagerung value (col3) | ⚠️ Computed and served as `storageDeposited`, on the same category rule the sheet was built on, with **three deliberate divergences** (author decisions 2026-09-10 and 2026-09-27, see [open-questions.md](../open-questions.md)): goods bought at the market stall (`HANDWERKSMATERIAL`) credit 100 % of market value rather than 60 %, so a trader's own gold is not confiscated; the ammunition the market stall sells (`PFEILE`, `BOLZEN`, `MAGIEESSENZ`) credits 100 % rather than 60 %, for the same reason; and boards and bars (`VERARBEITETE_ROHSTOFFE`) credit 60 % rather than nothing, because the sheet excluded them for want of treating them separately. The rule itself is in [domain-model.md](domain-model.md). |
| Summe (col5) | ✅ Derived per request by `Contribution.net()` over the four sums and served as `net`, shown as *Nach Abzügen*; stored nowhere, so it cannot drift from its summands. |
| (no sheet column) | ➕ `donation` and `craftSubsidy`, what a member gave for nothing and what the guild credited above its own price, plus the *Vor Abzügen* figure the overview switches to. The sheet had no column for either: together they are the gap its col5 silently carried. |
| erzeugter Gildenmehrwert + % (col6/7/8) | ❌ No figure of the software, whose deposit credit follows the guild's 2020 announcement ([domain-model.md](domain-model.md)). |
| geschätzte Jagdeinlagerungen (col9) | ❌ Not implemented; planned as the count of hunt days (decision 2026-12-24, [open-questions.md](../open-questions.md)). |
| letzte Lager-/Bankaktivität (col10/11) | ✅ Queried from the ledger rows per avatar (`latestTimestampPerAvatar`) and served as `lastStorageActivity` / `lastBankActivity`; `null` for a ledger the avatar never used, the case the sheet leaves blank. |
| Date-range filter (Datum von/bis) | ❌ Software recomputes sums from all stored entries each run; no arbitrary date-range reporting yet. |

**Bottom line:** software reproduces the sheet's columns 1, 2, 4, 5 and 10/11 exactly, per avatar
and as a guild-wide total row, and column 3 on the sheet's own rule save the divergences named
above. Full parity = the count of hunt days (col9), date-range queries and the use of each crafting
good over time windows, which the workbook holds in a tab of its own.

## Unknowns to confirm with the author

1. Whether the sheet is a source for the recipes of `Achat-Lederbeinlinge` and
   `Achat-Lederstulpen`: its price list names ingredients for both, and the catalog marks both
   recipes as unknown.
   - Every other item, market value and recipe of the sheet's price list stands in the catalog
     (held against it on 2026-12-24), the two corrected values, the three renamed raw stones and
     one misspelt name aside.
   - Both recipes left the catalog on 2026-09-12 by the author's decision, each making its item
     worth less than its ingredients ([open-questions-archive.md](../open-questions-archive.md)).
