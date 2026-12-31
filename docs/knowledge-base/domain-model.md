# 03: Domain Model

All domain types live framework-free under `…/domain` and `…/businessLogic`. (`…` =
`src/main/java/dev/schoenberg/evergore/protocolParser`.)

## Core concepts

| Concept | Type | Notes |
|---------|------|-------|
| **Avatar** | `String` (a member's name) | Not a class; identified by name throughout. |
| **TransferType** | enum `businessLogic/base/TransferType` | `EINLAGERUNG` (deposit / "place") or `ENTNAHME` (withdrawal). Uses a **visitor** (`TransferTypeVisitor<T>` with `place()` / `withdrawal()`) instead of `switch`/`instanceof`. |
| **Entry** | record `domain/Entry(avatar, Instant date, List<Item> items, TransferType type)` | A single parsed protocol line group: who did what, when, in which direction. |
| **Item** | record `domain/Item(int quantity, String name, int quality)` | A raw parsed item line (name as scraped, quality %, quantity). |
| **BankEntry** | `businessLogic/banking/BankEntry(date, avatar, int amount, TransferType)` | A bank (gold) transaction. |
| **StorageEntry** | `businessLogic/storage/StorageEntry(date, avatar, quantity, name, quality, TransferType)` | A storage (item) transaction. |
| **EvergoreItem** | enum `domain/EvergoreItem` | The **item catalog** (see below). The heart of the value logic. |
| **ExactGold** | record `domain/ExactGold(long thousandths)` | An amount of gold counted in whole thousandths. Its arithmetic is exact and refuses an overflow and a percentage that ends between two thousandths with an `ArithmeticException`; `inWholeGold()` rounds a half away from zero. |
| **MetaInformation / MetaInformationKey** | `businessLogic/metaInformation/*` | Typed key/value store for computed results & the collection timestamp (`last_updated_at`). |
| **KeptCollection** | record `businessLogic/collection/KeptCollection(startedAt, kind, protocols, recompute, stock, endedAt)` | One collection of the service, daily or started by hand (`CollectionKind`). Each of the three steps holds an outcome and the moment it ended once it ended: the protocols `STORED`, `NOT_READ` or `NOT_STORED`, with the movements added to each ledger (`MovementsAdded`) where stored; the recompute `SUCCEEDED` or `FAILED`; the stock `READ` or `NOT_READ`. An end is kept only where all three steps have an outcome. `end()` is the kept end, or, where none was kept and every step has an outcome, the moment of the stock step. `succeeded()`: protocols stored, recompute succeeded and an `end()`, whatever the stock reading did; a collection the service's stop cut off never succeeded. |

## Parser characterization pins (author-confirmed)

- A headline of type `Einzahlung` parses to `TransferType.EINLAGERUNG`, same as `Einlagerung`:
  `Einzahlung` occurs in real protocols but warrants no distinct behavior (decision 2026-07-17,
  see [open-questions.md](../open-questions.md)).
- The parser strips a trailing `+1` off an item line before dedup, so `3 X +1` and `5 X` merge into
  one `Item(8, "X", 100)`: a `+1` item is value-equal to its base, so merging loses nothing
  (decision 2026-07-17).
- An item line whose amount or quality is no parseable number (empty, or beyond `int`) is skipped
  and logged, never thrown: a single corrupt line must not abort the whole ingest.
- A recognized entry whose item lines all fail the item regex (e.g. a thousands separator,
  `1.000 Gold`) is kept and logged, not dropped: it contributes nothing downstream, so the warning
  is the only trace it leaves.
- Every dropped block head is logged, whichever way it failed (unknown transfer type vs. malformed
  headline): a block head loud enough to open an entry must never vanish silently.
- A block opens at the game's timestamp shape with two digits per field, or with one or two digits
  per field (`Constants.STORAGE_ENTRY_BOUNDARY`), while an entry is read only from the game's
  two-digit form (`STORAGE_ENTRY_PATTERN`): a headline with single-digit fields, a garbled separator
  included (`2/01/2026 12:00 Carl …`, `2.01X2026 12:00 Carl …`), is dropped as malformed and logged,
  never read as an item line of the entry above, which would book its items on another member. The
  game zero-pads, so the wider boundary guards against a format change rather than accepting one;
  `STORAGE_ENTRY_PATTERN` also ends the scrape's paging and stays two-digit.
- The one-or-two-digit shape allows any separator after the day except a digit or a blank, because
  an item line puts a blank after its leading digits: with any character there, `5 5.2026 1:30 …` or
  `2000 2026 10:10` would open a block and cut its entry short. The price: a single-digit headline
  with a blank after its day reads as an item line (`2 12.2001 13:37 Carl …` books 2 of an item
  named `12.2001 13:37 Carl …` on the entry above), and one whose separators otherwise break the
  shape (`2//12.2001 13:37 Carl …`, or two blanks before the time) opens no block, so its items land
  on the entry above without a warning. The two-digit shape keeps any separator, so a
  two-digit-quantity item line that reads like a date and time, `10 12 2026 10:10 …`, still opens a
  block of its own.
- The transfer type is recognized only as a whitespace-delimited token, so the greedy avatar group
  cannot backtrack into a type word inside an avatar name: `… Entnahmefreund Auszahlung`,
  `… Anna Entnahmeübersicht` and `… XX-Entnahme-XX` are unknown types and get dropped instead of
  minting an `Entnahme` by the wrong avatar. A character-class boundary is not enough for this:
  `\b` counts an umlaut as a boundary and a "no letter or digit follows" check counts punctuation
  as one, so either lets a fenced type word through. An avatar name may still contain a type word.
- The recognized type words live once, in `Constants.TRANSFER_TYPE_WORDS`; the headline regex is
  built from that list, so nothing can hold a second, drifting copy of them.

## EvergoreItem: the item catalog

A large enum capturing the game's craftable and gatherable items, a few hundred of them. Each value:

```java
EvergoreItem(String ingameName, int marketValue, Category category, Recipe recipe)
```

- **`ingameName`**: the exact German name as it appears in the scraped protocol (the parser
  matches on this).
- **`marketValue`**: base gold value (Goldwert). For the simple ammunition types it is the price the
  **market stall charges**, confirmed by the author 2026-09-10 against the game: `PFEILE` 3, `BOLZEN` 12,
  `MAGIEESSENZ` 4, exactly the catalog's numbers. So a member can buy those for `marketValue` rather
  than craft them, which is what makes a 60 % credit a real loss of gold for whoever buys them; their
  entries are marked `SOLD_BY_THE_GAMES_TRADER` and a deposit of them credits in full ("The value
  math" below).
- **The game prices the catalog, and the wiki is only a convenience.** Two of the game's own pages
  carry a price: the guild storage lists what it holds per piece at that piece's quality, so a value
  is read from a holding at quality 100 and a stored blueprint carries the gold value of the item it
  makes; the market's offer overview (`market_all_articles`) states each offer's base value beside
  the stand's asking price. Over a **complete paged read** of both on 2026-09-22 (the storage's 560
  rows across all 43 pages of its 28 selections, and all 232 offers across 12 pages) the two price
  **483 of the catalog's 601 entries**, the storage reaching 433 of them and the market 229. Only a
  complete read carries that figure: the first page of each storage selection names 251 of the 437
  item names the storage prices in full. **Not one of the 671
  recorded prices deviates from the catalog**, and the 178 names both pages price carry the same
  value on each, so the two sources corroborate rather than merely repeat. Every one of those prices
  is recorded in `src/test/resources/gameCatalog/game-facts.tsv` and held against the catalog by
  `GameFactsGuardTest` ([testing.md](testing.md)). The wiki's `Waren` table is where the numbers
  originally came from and still fills gaps the game's pages cannot reach, but it is not
  authoritative: it is wrong on 4 of the 99 gem-gear values that were checkable against the game
  when both were read on 2026-09-11, pricing `Quarz-Prunkaxt` at `1000` against the game's `12000`,
  and it carries none of the `Mystisch*` quest consumables the ledger holds. `Einfacher Wollverband`
  (`32`, on both the market and in the storage) and `Luft-Spiralstab` (`16300`, on the market) are
  read from the game and agree with the catalog, so neither rests on the wiki.
- **The wiki is no authority for spelling, so the name is the game's.** Six catalog names differ
  from the wiki's:
  - the three raw stones, which it writes `Marmorstein`, `Granitstein` and `Schieferstein`;
  - the three essences, which it writes in the plural;
  - all six carry the value it gives them, so only the name differs;
  - the game's blueprints, its `Steine` page and the ledger itself say `Marmor`, `Granit` and
    `Schiefer`;
  - a name only the wiki uses matches no ledger row, so it values every movement of a real item at
    zero and says nothing.
- **One item, several spellings.**
  - A name is resolved against the catalog exactly first, then with a trailing magic affix
    (`des`/`der <X>`) stripped.
  - A blueprint, a name with a trailing ` (Plan)`, resolves as the item it makes: the name without
    the mark is tried the same way (`BlueprintMark`, `CatalogLookup`); a blueprint of an item the
    catalog has never seen stays unknown, with its mark.
  - The affix is normalised away because its space is open, every base item times every affix, and
    because the game prices `Streitaxt des Wegelagerers` at exactly `Streitaxt`s `1800`.
  - A second **fixed** spelling, such as the ` [2H]` the ledger adds to `Obsidian-Pike` but not to
    `Obsidian-Kriegshammer`, is recorded as an alternative name on the entry itself.
  - Deriving it by toggling the suffix instead would price 35 names the catalog has never seen,
    `Kriegshammer` and `Sense` among them, off their two-handed twin.
  - It would also drop them out of the unknown-name report (34 against the catalog as it now
    stands), which is the signal the rest of the catalog work depends on.
- **Two families are catalogued at zero on purpose.** `Übungsstück-*` trains a craft without
  spending materials and sells only at the market stall for almost nothing; `Mystisch*` items are quest
  rewards. They are entries rather than gaps so a catalog hole stays distinguishable from a
  deliberate zero, and `/health` counts them apart as `zeroValuedItemCount`/`zeroValuedItemNames`.
- **Gem-forged gear follows a price ladder, which is a finding and not a rule the code applies.**
  Within one gem every one-handed weapon shares a price, as does every staff and every ranged
  weapon, and the armour values repeat across gem families (`Rubin-Plattenhandschuhe` and
  `Jade-Handschuhe` both `14 200`). The ratios between slots are close but not exact, so the
  ladder is never used to invent a value: an item carries the price the game gave it or none
  (measured 2026-09-11). The 13 gem pieces the ledger holds and no complete read priced therefore
  have no catalog entry; they are recorded as unpriced by the game as of 2026-09-22 in the game
  facts ([testing.md](testing.md)) and stay in `/health`'s unknown names until the game prices them.
- **`category`**: one of the `Category` values (weapon/armor families, `ROHSTOFFE`,
  `JAGDBEUTEN` (hunt loot), `EDELSTEINE` (gems), `HANDWERKSMATERIAL`, …). Each category carries
  two percentages, `placementPercent` (what a deposit credits) and `withdrawalPercent` (what a
  withdrawal costs), and the category decides both, except that an entry marked
  `SOLD_BY_THE_GAMES_TRADER` (`EvergoreItem.Trade`) credits in full whatever its category
  (`EvergoreItem.placementPercent()`).
- **`recipe`**: a `Recipe`, one of three types the compiler tells apart rather than two equal
  instances of one class (`sealed interface Recipe permits Recipe.Published, Recipe.NotCraftable,
  Recipe.Unread`). `Recipe.Published(amount, Ingredient…)` names what the recipe consumes, where
  each `Ingredient(amount, EvergoreItem)` references other catalog items and `amount` is how many
  units the recipe yields. `NOT_CRAFTABLE` (`Recipe.NotCraftable`) is a claim about the game: it
  does not craft this at all (ores, gems, hunt loot). `UNKNOWN_RECIPE` (`Recipe.Unread`) is a claim
  about us: it is craftable and we have not read what it consumes. One sentinel type for both
  would report 55 recorded recipes as absent and make the round-trip detection's answers unsafe, so
  the catalog says which of the two it means (author decision 2026-09-12). A reader switches over
  the three cases exhaustively and never compares a `Recipe` by `==` or by value. **The recipes are
  the game's production chains, not an input to the valuation** (author decision 2026-09-10): the
  round-trip detection is their one production reader ("The round-trip detection:
  `RoundTripDetector`" below), which uses them to tell a crafter's legitimate restock from a member
  cycling the same goods.
- **Gem-forged gear is crafted from a blueprint learned as an item, which the academy never lists,
  so its ingredients are `UNKNOWN_RECIPE` rather than absent.** The academy's craft chambers list
  **424 blueprints across all 17 crafts** (`academy_craft&selection=51..67`, read 2026-09-12 and again 2026-09-22) and
  **not one is gem-forged**; the blueprints exist as items instead, learnable at nine levels between
  `Stufe 3` and `Stufe 24`, and reach the guild storage, which prices them through one. The
  complete 2026-09-22 read prices **96 of the catalog's 98 gem-forged entries**; the two it does not
  reach are `Achat-Lederbeinlinge`, which has never appeared in any read, and `Lapis-Bogen`, which
  the guild simply did not hold or offer that day. Which gem names are priced therefore moves with
  the guild's stock and is no statement about the catalog. The
  academy is the one surface that shows a blueprint's ingredients, and it shows no gem one, so no
  reachable surface attests a gem recipe. All 98 gem-prefixed entries therefore
  carry `UNKNOWN_RECIPE`, including `Achat-Lederbeinlinge` and `Achat-Lederstulpen`, whose
  ingredient lists the catalog once asserted and no source supports.
- **Practice pieces carry the recipes the academy states, and are meant to come out worthless.**
  - All 55 `Übungsstück-*` entries name what they consume, read from the academy's own
    `Lehrlingsbausatz` blueprints.
  - `Übungsstück-Adamantaxt` is 2 `ADAMANTBARREN` + 1 `SCHMIEDEOEL` + 2 `SCHLEIFSTEIN` and is worth
    `0`.
  - That is the point of the family: it trains a craft by spending material on something with no
    value.
  - `Übungsstück-Kupferschwert` consumes material worth `200` and returns nothing, so withdrawing
    that material charges its apprentice `120` and the craft gives none of it back.
- **Two independent sources agree on the whole production graph** (measured 2026-09-13): the
  academy's 424 blueprints and the catalog's 424 recipes are the **same** 424, name for name, yield
  for yield and quantity for quantity.
  - The 369 that predate the practice pieces were transcribed from the wiki on 2026-09-10, before
    the academy was ever scraped, and match it exactly, so the agreement is corroboration rather
    than circularity.
  - The list reaches well past what the scraping character could make: its blueprints require craft
    `Stufe` up to `24` while that character stands at `Level 3`.
  - The 2026-09-22 read finds the same 424 blueprints.
  - `GameFactsGuardTest` holds every one of them against the catalog's recipe for that item, yield
    and quantities included, rather than against a cardinality.
- **No item whose value is meant to reflect its inputs is worth less than the ingredients its
  recipe consumes** (`EvergoreItemTest`): a product priced under its own inputs means one of the
  two numbers is wrong. The rule names the deliberate-zero families it excludes, `Übungsstück-*`
  and `Mystisch*`, rather than passing by accident because a recipe was withheld. It reaches the
  catalog's own production chains and claims nothing about gem gear, which carries none: nine
  tier-1 gem armour pieces are priced below the `2500` five tier-1 gems cost, four of those prices
  read straight from the game, and whether the game really prices them under their inputs cannot be
  settled until a gem blueprint's ingredients are read.

### The value math (verified against `EvergoreItemTest`)

The members read this rule on the explanation page (`frontend/src/app/explanation/explanation.json`);
a change here changes the page in the same commit (handbook §8).

The rule has two sources, and the difference matters. The **60 % price in both directions** and the
**zero credit for mined, hunted and gem deposits** are the guild's own rule, announced to its members
in 2020; the source document is the author's local copy of those announcements, deliberately outside
the repo (gitignored beside `zugang.txt`), so the rule itself is recorded here. The **100 % credit for
goods bought at the market stall** and the **60 % credit for boards and bars** are author decisions
of 2026-09-10, and the **100 % credit for the ammunition the market stall sells** one of
2026-09-27, that knowingly depart from that announcement, each for a reason given below.

**Withdrawal cost**: what *taking an item out* costs the member, for every category:
```
getWithdrawalValue() = marketValue × category.withdrawalPercent %      // 60 % everywhere
```
- `KUPFERERZ`: 20 × 0.6 = **12** ✓
- `KRISTALL` (gem): 500 × 0.6 = **300** ✓

**Deposit credit**: what *putting an item in* credits the member, decided by its category, and for
the three sorts the market stall sells by the entry:
```
getStorageValue() = marketValue × placementPercent() %     // the category's, or 100 for SOLD_BY_THE_GAMES_TRADER
```

| Share credited | Categories | Source | Why |
|---|---|---|---|
| **0** | `ROHSTOFFE`, `JAGDBEUTEN`, `EDELSTEINE` | announced | Mined or hunted, so they cost the member only time; depositing them **is** the guild's tax, which is what lets the guild run without levying one in gold |
| **1.0** | `HANDWERKSMATERIAL` | **departs from the announcement**, which names only raw materials and gems as exceptions | Bought at the market stall with the member's own gold, and gold is measured 1:1, so a 60 % credit confiscates 40 % of every purchase and leaves the trader role unable to come out positive however well it haggles |
| **1.0** | `PFEILE`, `BOLZEN`, `MAGIEESSENZ` (marked `SOLD_BY_THE_GAMES_TRADER`; their categories are `MUNITION_*`) | **departs from the announcement**, which credits all ammunition at 60 % | The market stall sells them at their catalog value, so a member who bought them paid it in gold and a 60 % credit confiscates 40 % |
| **0.6** | everything else | announced | The guild's price for goods, the same in both directions, so moving something out and back is neutral and crafting earns the margin between ingredients and product |
| **0.6** | `VERARBEITETE_ROHSTOFFE` | **departs from the announcement**, which counts boards and bars as raw materials and says their gain is not credited to the character | The announcement gives two reasons for excluding them and the second is a limit of the sheet it was written for ("wir diese aktuell nicht gesondert in unserer Übersicht behandeln"), which no longer applies; their recipes also consume bought trader goods, so a zero credit would take that gold |

The full credit of the three ammunition sorts:

- The ledger cannot tell a bought one from a crafted one, but it knows which sorts the market
  stall sells; measured on the 03.09.2026 snapshot, 91 % of what was deposited of them is the guild
  trader's.
- The credit is decided per entry, because the three share their categories with sorts that can
  only be crafted, which stay at 60 %.

- `MAGISCHE_AETHERBINDE` (`BANDAGEN`, market value 257): 257 × 0.6 = **154.2** ✓
- `MAGIESPLITTER` (`HANDWERKSMATERIAL`, market value 60): 60 × 1.0 = **60** ✓
- `EISENBARREN` (`VERARBEITETE_ROHSTOFFE`, market value 120): 120 × 0.6 = **72** ✓
- `PFEILE` (`MUNITION_BOEGEN`, sold at the market stall, market value 3): 3 × 1.0 = **3** ✓, beside
  `JAGDPFEILE` (`MUNITION_BOEGEN`, crafted only, market value 5): 5 × 0.6 = **3** ✓

**How the guild's rule 2 is implemented, without a rule of its own.** The announcement lets a member
withdraw crafting material **free** as long as every product comes back. The software has no notion
of a withdrawal belonging to a later deposit, and needs none: charging the withdrawal at 60 % and
crediting the deposit of what it became cancels out, so a crafter who returns the products comes out
at least whole, and better by the craft margin. The condition holds in the other direction too: a
member who withdraws and never deposits keeps the charge, which is what "and only if" asks for. What
the software genuinely cannot see is which of the two happened, so a withdrawal that was a **sale**
rather than an input reads identically to one that will come back.

**Why crafting pays.** A crafting gain is what the product credits less `0.6 ×` its ingredients'
market value, because `withdrawalPercent` is 60 in every category: an ingredient's credit tier changes
what *depositing* it would earn, never what *withdrawing* it costs. For a product credited at 60 %
that is `0.6 × (the product's market value less its ingredients')`; a product credited in full
earns more, its whole market value less 60 % of its inputs. The guild announced the gain with one
worked example, and the full credit for its product departs from it:
- 6 `BUCHENHOLZ` + 5 `FEDERN` withdrawn cost 6·12 + 5·15 = 147; the 135 `PFEILE` they craft credit
  135 · 3 = 405, a gain of **258**. The announcement credits the arrows at 60 %, 135 · 1.8 = 243, a
  gain of 96.

A second example, derived here rather than announced, pins the same rule one production step down:
5 `EISENERZ` + 2 `STEINKOHLE` withdrawn cost 5·24 + 2·60 = 240, the 5 `EISENBARREN` credit
5 · 72 = 360, a gain of **120**, larger only because that recipe's margin is larger.

> **Note on hunt loot (`JAGDBEUTEN`):** its deposit credit of 0 is the guild's deliberate tax, not a
> gap. The recompute counts an avatar's **hunt days** instead and values no loot: the days on which
> he deposited hunt loot or gems ("How the metrics are computed" below; decisions 2026-12-24 and
> 2026-12-31, [open-questions.md](../open-questions.md)).

**What the guild's position is made of.** The four figures the overview states, and the identity that
makes them checkable against the table's own total row:

```
Gildenbank            = bank deposited - bank withdrawn                  (measured gold)
Gildenlagerwert       = storage credited + donation - craftSubsidy - storage withdrawn
Gildenspende          = donation
Handwerkssubventionen = craftSubsidy
Nach Abzügen (net)    = Gildenbank + Gildenlagerwert - Gildenspende + Handwerkssubventionen
```

The identity holds **exactly on the exact values**, per avatar and in the guild total. Each figure is
then rounded to whole gold on its own (`Contribution.inWholeGold()` below), so on the shown figures it
holds **within two gold**: the net and the three modelled figures carry up to half a gold of rounding
each, `Gildenbank` none. It holds only where the figures are *known*: the two flows are stored per
avatar, so an avatar the recompute has never reached carries neither, and the guild's `Gildenspende`,
`Handwerkssubventionen` and `Gildenlagerwert` are then **absent for the whole guild** rather than
summed over the avatars that do carry them. That state is reachable and its window is named under
the deploy in [build-run-deploy.md](build-run-deploy.md); the header says it cannot answer, and the
table's total row says the same, so the two never disagree. The measured figures have one home,
the guild position in [testing-production-parity.md](testing-production-parity.md), "The guild position on real data".

> **Why the split loses nothing:** `credited + donation - craftSubsidy` equals the deposit's goods
> value to the thousandth, because every value is counted in whole thousandths of a gold
> (`ExactGold`) and the split only adds and subtracts.

> **Where the 100 % credit can be gamed:** a `HANDWERKSMATERIAL` deposit, and one of the three
> ammunition sorts the market stall sells, credits 100 % while its withdrawal costs 60 %, so
> cycling the same goods earns 40 % of their value out of nothing.
> Detecting that is the round-trip detection below ("The round-trip detection: `RoundTripDetector`");
> the guild's rule is trust-based, and the software's job is
> to make a breach visible rather than to prevent it. The unknown-item fallback `UNDEFINED` therefore
> sits in `ROHSTOFFE`, the one tier that cannot over-credit: a name the catalog does not know must
> never inherit the trader tier by default.

## How the metrics are computed: `EvergoreDataEvaluator`

`application/EvergoreDataEvaluator` is the **aggregation use case**. Every `evaluateData()` call is
a **full recompute** (design decision 2026-07-17, see [open-questions.md](../open-questions.md)):
per avatar, sums start at **zero** and aggregate over **every stored entry** for that avatar
(`BankRepository.getAllFor(avatar)` / `StorageRepository.getAllFor(avatar)`, no time cutoff), then
**overwrite** the stored meta values (no accumulation onto whatever was there before):

- **Bank:** sum entry `amount` into `placement` (EINLAGERUNG) or `withdrawal` (ENTNAHME), via
  `TransferTypeBankEntryVisitor`.
- **Storage:** for each entry, look up its `EvergoreItem` by name (tried as written against every name
  an entry answers to, then with a magic affix stripped, taking an arbitrary one of the entries that
  carry it, so two may never share a name; unknown name
  → `UNDEFINED`, valued 0, **logged at WARN**; every miss is collected into the `EvaluationResult`
  returned by `evaluateData()` and surfaced via `/health`'s `lastRun` detail as `unknownItemCount` +
  distinct `unknownItemNames`, so a catalog gap is loud, not silent; since evaluation is a full
  recompute, the misses are collected across **the entire stored history of every avatar the
  run could read**, recomputed each run, not just those new since the previous run, and the count
  is the number of distinct names listed beside it; an avatar whose
  ledger read throws reports none, because both ledger adapters materialise their result before
  returning it, so the throw precedes every item lookup; the repository interface does not require
  that), then add `itemValue × quantity × quality %` into `placement` / `withdrawal`, where
  `itemValue` is `getStorageValue()` for deposits and `getWithdrawalValue()` for withdrawals
  (`TransferTypeStorageEntryVisitor`). **Quality scales value linearly.**
  - Only equipment carries a quality in the game (weapons, staves, armour, shields; every sub-100
    quality in the 2026-10-10 snapshot is equipment).
  - With whole prices and equipment priced in hundreds, every exact figure is a multiple of 0.2
    gold, never exactly half a gold.
  - That rests on the game alone: the parser and the valuation accept a quality on any item.
  - Thousandths hold every value exactly whatever item carries the quality: a price is whole gold, a
    credit or charge 0, 60 or 100 % of it, and a quality whole percent.
  - `EvergoreItemTest` keeps every equipment price a whole hundred.
- **A blueprint movement stored under both names counts twice while the game shows it, once
  after** (`BlueprintTwins`, author answer 2026-12-08, open-questions.md):
  - a stored row under the cut name, such as `Kristall-Schwert`, whose twin under the name with
    ` (Plan)` is stored too (same instant, avatar, quantity, quality and type) counts only while
    that twin is among the ` (Plan)` movements the last successful read of the protocols found
    (`ShownBlueprintMovements`);
  - only a row of a movement at or before the newest one stored when the first read of the
    release that keeps ` (Plan)` starts (the instant the meta store holds as
    `legacy_movements_until`, author decisions 2026-12-08 and 2026-12-09) pairs: a row of a later
    movement, the night before that first read included, is a real item and always counts;
  - twins pair one to one: the n-th row under the cut name pairs with the n-th stored twin, and
    a row without a twin always counts, as does every row under a name with ` (Plan)`;
  - a night whose read fails leaves the shown movements as they were, so the rows keep counting as
    the night before;
  - both rows stay in the ledgers; only the sums and the round-trip detection read the rows that
    count;
  - a name no row of which counts still reaches the unknown names: they come from every stored row.
- **The same resolved storage entries feed the round-trip detection.** Each avatar's ledger is
  resolved into `ResolvedStorageEntry`s once, valued as above and, the rows that count only,
  handed to `RoundTripDetector.detect(avatar, entries)`; its `RoundTripReport` is collected into the run's
  `EvaluationResult` as `roundTrips` and `roundTripAbstentions`, per run, over the full recompute,
  the same way an unknown item or a failed avatar is. An avatar whose ledger read throws contributes
  neither, because the throw precedes both the valuation and the detection.
- **A deposit is valued twice**, and the gap is split into the two flows it is made of:
  - into `placement` with what it credits the member;
  - against `getWithdrawalValue()` as the guild's own price for the same goods, into **`donation`**
    where the credit falls short of that price (mined, hunted and gem deposits, which credit
    nothing);
  - and into **`craftSubsidy`** where it exceeds it (trader goods and the ammunition the market
    stall sells, credited at 100 % of a price the guild values at 60 %);
  - exactly one of the two can be non-zero per deposit;
  - a withdrawal counts into `withdrawal` alone.
- **A hunt day is a calendar day in `Constants.APP_ZONE` on which the avatar deposited an item that
  `EvergoreItem.makesAHuntDay()`**, counted over every stored movement:
  - the item's category decides, `JAGDBEUTEN` (cotton, linen, wool and silk included) or
    `EDELSTEINE`, never its credit of 0, which `ROHSTOFFE` and an unknown name share;
  - a day counts once, whatever the number of deposits and their quantity;
  - the same date in two years is two days;
  - a withdrawal makes none;
  - a withdrawal takes none back, so loot taken out and brought back counts;
  - an avatar without such a deposit has 0.
- Results are keyed per avatar (`getBankPlacement(avatar)`, `getBankWithdrawal`,
  `getStoragePlacement`, `getStorageWithdrawal`, `getStorageDonation`, `getStorageCraftSubsidy`),
  the bank sums in whole gold, the storage sums in thousandths, and `getHuntDays` as a plain count:
  - they are handed to `MetaInformationRepository.add` as **one batch for the whole run**, which
    the adapter writes in **one transaction**;
  - a reader can see the state before the recompute or the state after it, never a mixture of
    both;
  - the run computes first and writes last, so the transaction spans the write alone and no reader
    is blocked for the duration of the aggregation.
- **One avatar's failure costs that avatar, not the guild** (decision 2026-09-03): a repository call
  that throws while an avatar is being recomputed is caught per avatar, logged at `error`, and the
  avatar's name is collected into the `EvaluationResult` and surfaced via `/health`'s `lastRun`
  detail as `failedAvatarCount` + `failedAvatarNames`, the same way an unknown item is. That avatar
  keeps its previously stored sums, and one whose very first recompute fails has none to keep, so
  he stays not yet computed (`AvatarContributions` below); every healthy avatar still refreshes in
  the same batch. Writing
  the whole run as one batch would otherwise have widened one bad ledger row from "one avatar goes
  stale" to "no avatar ever updates again", since a single unguarded `timeStamp` dereference in
  `getAllFor(avatar)` throws before the batch is written. Two consequences, both deliberate: the
  guild-wide total then adds a stale contribution to current ones (his kept flows included, or, for
  sums stored before the flows existed, none, so the guild's three modelled figures answer nothing
  until he recomputes), and that avatar's row can show a
  **last activity newer than its own sums**, because the activity columns are read live from the
  ledger while the sums come from the last recompute that reached him. Confining that to one row is
  the point: when the evaluator still wrote each avatar immediately, an unreadable row aborted the
  run where it stood, leaving that avatar **and every avatar after him in collation order** stale
  while the earlier ones were already current (falsifier probe against the pre-change code,
  2026-09-03). `/health` names the avatar for the operator, and the row itself carries the second consequence: it
  states that its sums are older than the last collection, and from when they are
  ([frontend.md](frontend.md)).
- The `last_updated_at` key records **when data was last collected from the game**, not how complete the
  recompute was (author clarification 2026-09-03). It is part of the same batch, derived from the
  same instant the per-avatar recompute keys carry, and is written on **every** run that completed, including one in which
  an avatar failed: a scrape happened either way. It is an operator's datum rather than a per-row
  freshness claim; "how current is this member's row" is answered by that row's own
  `sums_recomputed_at_<avatar>` instant, and "when did the member last move something" by its two
  **last-activity** columns.
  - It holds the run's instant cut to the minute, as epoch millis.
  - `/api/v1/admin/status` serves it, the overview does not.
- The `sums_recomputed_at_<avatar>` key records **when that avatar's stored sums were last
  recomputed**, as **epoch millis**, written in the same batch as his four sums. An
  avatar whose recompute fails keeps the instant of the last run that reached him, and one no run
  has reached gets none: he has no sums for an instant to date, and is not yet computed rather than
  outdated. A failed avatar whose four sums are stored **without** an instant (sums written before
  these keys existed) is seeded with the newest instant the avatars with stored sums held before
  that run, so he comes to read as outdated instead of current (decision 2026-10-06). The seed has
  two limits. First, he reads as current until a run stamps an avatar with stored sums after the
  run whose instant seeds him, which can be the seeding run itself; before that, the run that
  stamps the first instants has none to seed from, and a run in which every avatar fails stamps
  nobody with its own instant. Second, the seeded date is a bound, not the date of his sums, which
  predate it.
- The run asks whether sums are stored by the keys' presence (`storesSumsOf`), never by their
  values, and asks it before it reads a failed avatar's instant, so a stored sum that cannot be
  read, or an unreadable instant of an avatar without sums, does not stop the run ahead of the
  per-avatar guard; the avatar's next successful recompute overwrites such a sum, and until then the
  overview, which reads every stored sum, cannot be served. "Older than the last collection" is
  decidable server-side as "older than the newest of these keys among the avatars whose sums are
  stored", with no second run-level key to keep in step. Neither the comparison nor the seed reads `last_updated_at`, which is cut to the
  minute.

This makes evaluation **idempotent** (a second run yields identical sums) and **self-healing per
avatar**: a failing avatar's own sums are withheld and recomputed cleanly on the next run that
reaches him, whatever a prior run wrote. It is not self-healing at the guild level, because the
collection timestamp advances on every completed run while that avatar's sums do not: what the run
did and did not refresh is answered per avatar by the recompute instants, and by name for the
operator in `/health`'s `failedAvatarNames`, never by the timestamp.

This maps directly to the Google Sheet's columns 1–4 (see [google-sheet.md](google-sheet.md)).
Column 5, the net (the sheet's **Summe**), is **derived on the read side and never stored**
(decision 2026-09-02): a fifth meta key would persist what its four summands already say and drift
from them on any partial recompute.

The read side takes **one `MetaInformationSnapshot` per response** (`MetaInformationRepository.snapshot()`,
one statement over the whole store) and answers every avatar's four sums, the derived net, the
guild-wide total **and** `last_updated_at`, which only the admin status serves, out of it. Together with the recompute's single transaction
this makes the **computed sums** one consistent state of the meta store rather than up to four reads
per avatar that a concurrent recompute could interleave (decision 2026-09-03). There is deliberately
**no** per-key read on the port, so no read can tear a recompute. The scope of that
guarantee is the meta store only: the two **last-activity** columns are separate live queries against
the ledger tables (`latestTimestampPerAvatar`), so a ledger write landing between the snapshot and
those queries can show an activity timestamp newer than the sums beside it. The columns are
independent readings by design, and no figure is derived from both.

- `businessLogic/contribution/Contribution` carries the four sums and answers
  `net() = bankDeposited − bankWithdrawn + storageDeposited − storageWithdrawn`, the formula the
  sheet's own column 5 was verified against.
  - It carries the avatar's hunt days beside them, a count no figure in gold takes in.
  - It carries none where the recompute that wrote his sums did not count them yet.
  - The guild's hunt days are the members' added up.
  - The guild has none while one member's are missing.
- `Contribution.inWholeGold()` answers a `WholeGoldContribution`: every figure it carries (the two
  storage sums, the net, both flows, the storage value and the figure before the guild's share) is
  worked out from the exact record and rounded to whole gold **once**, halves away from zero
  (decisions 2026-09-27 and 2026-09-30). The read surface takes the guild total the same way: the
  exact records added up, then rounded, never the rounded rows added. The unrounded record stays the
  domain's truth; only the read surface rounds. "Exact" is a whole number of thousandths of a gold
  (`ExactGold`), in the recompute and on the read side, so 0.7 in and 0.2 out leave 0.5, which rounds
  to 1. The price: a shown figure can differ from the sum of
  the shown figures beside or above it, a row's net from its columns by up to one gold, the guild
  row from the sum of the shown rows by up to half a gold per row and half a gold more. The measured
  figures: the guild position in [testing-production-parity.md](testing-production-parity.md), "The guild position on real data".
- `AvatarContribution` names the avatar behind one such record; `Contribution.sumOf` adds a
  collection of contributions into the guild's own, which `GuildContributions.total()` answers for
  the overview's total row.
- `businessLogic/contribution/AvatarContributions` assembles one entry per **known** avatar
  (`KnownAvatars`, German collation) out of the stored keys, so an avatar who only ever moved items
  keeps his row. An avatar whose four ledger sums are not all stored
  (`MetaInformationSnapshot.storesSumsOf`, the one definition of "computed") has **no contribution**
  (`Optional.empty()`) and no stale instant, never zeros: no recompute has reached him, whatever
  recompute instant is stored for him, and that instant does not date the last collection either,
  which is the newest instant of the avatars whose sums are stored (decisions 2026-09-23 and
  2026-10-06). `total()` is empty as
  soon as one avatar has none, so no guild figure leaves him out without saying so. A member a
  scrape meets for the first time therefore turns every guild figure into "not yet computed" from
  the moment his first ledger row is stored, during the scrape, until a recompute reaches him: for
  the rest of that run as a rule, and with no bound while his own recompute keeps failing (author
  choice 2026-10-06), a state `/health` names in `failedAvatarNames`.

### The round-trip detection: `RoundTripDetector`

`businessLogic/roundTrip/RoundTripDetector` answers the "Where the 100 % credit can be gamed" note
above: it reports, per avatar and per watched item, the quantity withdrawn and deposited
again within **48 hours** (`RoundTripDetector.WINDOW = Duration.ofHours(48)`, author decision
2026-09-22). It walks one avatar's `ResolvedStorageEntry` list sorted by timestamp, withdrawals
before deposits at an equal timestamp (the game stamps to the minute, so a same-minute out-and-in
is exactly the cycle the rule is about). An item is watched when its deposit credits more than its
withdrawal costs (`EvergoreItem.creditsMoreThanItsWithdrawalCosts()`): the `HANDWERKSMATERIAL`
goods and the three ammunition sorts the market stall sells. A withdrawal of a watched item
opens a lot of that quantity; a deposit of the same item consumes the avatar's open lots for that item **oldest first**,
after dropping lots the window has already passed (a deposit exactly 48 h after the withdrawal still
matches, one minute later does not), and the consumed quantity is reported as one `RoundTrip` per
avatar/item pair, summed over the walk, only when positive; a `RoundTrip` refuses a quantity below
one where it is built, so an arithmetic slip fails the recompute instead of reaching the admin page. Quality is ignored; only quantities
move. An item that is not watched opens no lot and closes none: a raw-material round trip costs the
member rather than minting, and an item credited at 60 % comes out even, so neither is reported.

**A crafter who withdraws material and deposits the product it becomes is not a round trip.** A
deposit of a *different* item whose `recipe` is `Recipe.Published` and names the watched item as an
ingredient consumes what the recipe has used for **all** of that product the avatar has deposited so
far, `ceil(depositedSoFar × ingredient.amount / recipe.amount)` (computed in `long`; a result beyond
an `int` throws `ArithmeticException`, which fails that avatar's recompute and names it in `/health`
rather than printing an impossible figure), less what earlier deposits of it already used up, from that item's open lots, oldest first, same window rule, before any later
same-item deposit can match them; nothing is reported for that consumption. Counting cumulatively is
what makes a craft logged as two deposit lines consume exactly what one line for the same quantity
would, so splitting a deposit can neither hide nor invent a round trip. A product that is watched
itself, one of the three ammunition sorts, first answers its own open lots as above, and only the
quantity beyond them counts as deposited product and consumes its recipe's ingredients (author
decision 2026-10-01): the same sort coming back is the plainest reading of the ledger, and counting
it as crafted first would let withdrawn `Federn` hide a round trip of `Pfeile`. A product the game does not craft (`NOT_CRAFTABLE`)
consumes nothing, so a withdrawal followed by an unrelated deposit and then the same withdrawal
amount coming back is still reported in full. The detector reads all three `Recipe` cases through an
exhaustive `switch`, so a fourth case the compiler adds later cannot fall through silently.

**A deposited product whose recipe is `UNKNOWN_RECIPE` (`Recipe.Unread`) makes the detector abstain
rather than accuse.** 98 gem-forged entries have no readable recipe ("Gem-forged gear is crafted
from a blueprint learned as an item" above), so the detector cannot tell whether such a deposit
consumes a currently open withdrawal or not. Rather than guess either way, it checks every item that
has an open lot at that moment (after dropping the ones the window has already passed): each one it
finds becomes an abstained avatar/item pair, reported as a `RoundTripAbstention(avatar, item)`
instead of a `RoundTrip`, however the rest of the walk goes for that pair; an item with no open lot
at that moment is untouched. An open lot of the three ammunition sorts is abstained like any other
(author decision 2026-10-01): no surface shows a gem blueprint's ingredients, so nobody can rule
out that it consumes ammunition. `RoundTripDetector.detect` therefore answers a
`RoundTripReport(roundTrips, abstentions)`. Silence would read as innocence, so the abstention is
listed rather than dropped: it is the measure of what a read gem recipe would buy.

## The guild's stock in the game

Read on 2026-12-07 through `GameCatalogScrapeCheck`, with the scraper's account at the guild rank
`Anwärter`; the recorded pages: [testing.md](testing.md), "The recorded stock pages".

- **Two storages in one town.** The town's storage pages show the Stadtlager and the guild's
  Gildenlager ([glossary.md](glossary.md)).
  - `stock_out_town`: the Stadtlager, 460 rows.
  - `stock_out_guild`: the Gildenlager, 114 rows.
  - `stock_out` ("Alle Lager"): both, 574 rows.
  - The storage protocol the collection reads, `town_protocol&selection=3`, is the Stadtlager's.
- **Paging:** 20 rows to a page, addressed as `&selection=<n>&pos=<p>`.
  - `selection=0` is every category.
  - Each page carries `(Gesamt: N)`, the row count of the selection.
  - The stock reading takes `N` of the first page and fails the storage where a later page names
    another `N`.
  - It refuses a first page whose `N` exceeds 10,000 rows before it asks another page: a bound the
    reading chose (over twenty times the 460 of the larger storage, `StockPaging`), no limit of the
    game.
  - A complete read took 23 Stadtlager pages and 6 Gildenlager pages.
- **Categories:** the three pages share the `selection` numbers, each link with its row count.
  - `31` Rohstoffe, `32` Handwerksmaterial, `33` Bauteile, `34` Edelsteine, `35` Baupläne,
    `39` Bandagen.
  - `41` to `43` ammunition; `1` to `25` weapons, staffs, armour and shields.
  - Every page carries the **category menu**, from the line `Auswahl der Kategorie (alle anzeigen)`
    down to the paging line: one line `<name> (<rows>)` per category, 30 on each of the two storages,
    those without a row (`Sprengstoffe (0)`, `Dietriche (0)`) included, then the line `Lagerstand …
    (max. 640000 kg)`, which is no entry.
    - The names are the game's own headings: `Schwerter`, `Schwerter [2H]`, `Dolche`, `Äxte`,
      `Äxte [2H]`, `Keulen`, `Keulen [2H]`, `Stangenwaffen [2H]`, `Bögen`, `Armbrüste`, `Feuerstäbe`,
      `Wasserstäbe`, `Erdstäbe`, `Luftstäbe`, `Munition - Bögen`, `Munition - Armbrüste`,
      `Munition - Magiestäbe`, `Leichte Rüstung (Stoff)`, `Leichte Rüstung (Leder)`,
      `Schwere Rüstung (Metall)`, `Leichte Schilde`, `Schwere Schilde`, `Rohstoffe`,
      `Handwerksmaterial`, `Bauteile`, `Edelsteine`, `Baupläne`, `Sprengstoffe`, `Dietriche`,
      `Bandagen`; a name may hold parentheses.
    - The counts add up to the paging line's `N`, 460 and 114 on the recorded pages, except for an
      item the game counts under no category.
    - The game lists such an item before all others.
    - It counts such an item in `N` alone: on 2026-12-24 the Stadtlager held 447 rows and 446
      counted ones, the row over being a practice piece, `Übungsstück-Adamantrüstung +1`.
    - The row of the practice piece names no kind and shows no quality.
    - The rows of `selection=0` stand in the menu's order, except that the three categories whose
      name starts with `Munition` come last, although the menu names them after `Luftstäbe`.
    - No row names its category; its position over all pages of the storage, against the counts
      cumulated in that order, does.
- **The rows** stand between the paging line that holds `(Gesamt: N)` and the line
  `Hilfe & Informationen`.
  - Above them the page carries the reading character's gold on a line of its own (`1098 Gold`),
    in the shape of an item line.
  - The category menu above them counts each category over the whole storage, not the page
    (`Handwerksmaterial (29)`).
- **A row** is four lines of the page's text, five in the Gildenlager:
  - the item line, in the shape of a protocol's item line: `2 Kurzschwert (100) +1`, `1084 Zwirn`,
    `2 Kristall-Schwert (Plan)`;
  - the item's properties, for a good its kind first: `Handwerksmaterial (Verarbeitung ab Stufe 0)`;
  - weight and value, for gear `4.000 kg, Schwerter, Stufe 1 1200 Gold`, with
    `, Hergestellt von <maker> für <member>` before the gold where a member made it, for a good
    `108.400 kg 100 Gold / Stk.`;
  - the access mark and the owner: `Lagerzugriff <owner>` or `Kein Lagerzugriff <owner>`;
  - in the Gildenlager, the owner's guild tag on a line of its own: `[Boten]`.
- **Quality:** gear carries a quality in parentheses and may carry a variant `+1`.
  - Rohstoffe, Handwerksmaterial, Edelsteine, Baupläne and Bauteile carry neither.
  - Ammunition and bandages carry no quality and may carry `+1`.
- **One holding, several rows:** a good stood on one row per storage; one gear item at one quality
  and variant stood on up to 9 rows, split by owner and maker.
  - A name can stand in both storages: gems, blueprints and `Mystische Essenz` did.
- **What the stock reading keeps** (`StockPageReader`): a holding is the sum of the rows of one
  storage, item, quality and variant.
  - The item line is read as a protocol's is (`ItemLine`), the variant `+1` kept apart from the
    item without it and a blueprint's ` (Plan)` in its name, but the whole line must read: text
    after what `ItemLine` takes (`5 Kristall (abc)`, `3 Ring +2`) is no row it can read.
  - A row the game never shows is no row either: a quantity of 0 (`0 Zwirn`), no item name
    (`5  (3)`), empty parentheses (`3 X ()`) or a quality above 100 (`3 X (150)`).
  - A row it cannot read, a quantity that adds up past the `int` range, or rows that do not add up
    to the page's `(Gesamt: N)`, fail the whole reading and name the storage.
  - The holding keeps the game's category of its rows (`StockHolding.category`, `StockCategories`),
    read from the menu of the storage's pages as above: `Eisenbarren` stands under `Rohstoffe`,
    ammunition under `Munition - Bögen`, a blueprint under `Baupläne`, whatever it makes.
    - An item in both storages stands under its category in each, two holdings.
    - Where the menu counts fewer rows than `N`, the first rows are the ones it leaves out, and
      their items are kept as counted under none (`StockHolding.COUNTED_UNDER_NONE`), apart from an
      item whose category is unknown.
    - Categories that do not fit a storage's rows cost that storage all its categories and never its
      stock: every item of it is kept with its category unknown.
      - The other storage keeps its own categories.
      - The service's log names the storage in a warning.
      - No failure is dated.
    - They do not fit where:
      - the counts add up to more rows than `N`;
      - a page with rows has no menu;
      - a later page's menu counts otherwise than the first page's;
      - one item (name, quality and variant) stands under two categories, or under one and under
        none, since `stock_holding` keeps one row per storage, item, quality and variant;
      - a row names a kind that does not fit its category, or names one while counted under none.
    - Most rows name their kind:
      - gear, on the line `<weight> kg, <kind>, Stufe …`: `Schwerter` fits `Schwerter` and
        `Schwerter [2H]`, `Dolche` `Dolche`, `Äxte` and `Keulen` their two, `Stangenwaffen`
        `Stangenwaffen [2H]`, `Bögen`, `Armbrüste`, `Feuermagie` `Feuerstäbe`, `Wassermagie`
        `Wasserstäbe`, `Erdmagie` `Erdstäbe`, `Luftmagie` `Luftstäbe`, `Leichte Rüstungen`
        `Leichte Rüstung (Stoff)`, `Leichte Rüstung (Leder)` and `Leichte Schilde`, `Schwere
        Rüstungen` `Schwere Rüstung (Metall)` and `Schwere Schilde`, `Bandagieren` `Bandagen`;
      - a good, on its second line `<kind> (Verarbeitung ab Stufe n)`: `Rohstoff` fits `Rohstoffe`,
        `Handwerksmaterial`, `Edelstein` `Edelsteine`, `Bauteil` `Bauteile`;
      - an item line ending in ` (Plan)` fits `Baupläne` alone.
    - Ammunition names no kind the check uses, and neither do the blueprints' craft lines
      (`Schmieden (Dolche)`), so an unknown kind is no contradiction.
- **A stock's course** (`StockCourse`): the quantities of one item over the kept readings, newest
  first, each with the Stadtlager's and the Gildenlager's quantity apart.
  - The item is its name, quality and variant exactly; an absent quality or variant matches only
    an absent one.
  - A quality of -1 and an empty variant match nothing: they are the stored columns' stand-ins for
    "absent" (`ItemKeyColumns`), so an asker never reaches the plain item through them.
  - A kept reading without the item counts 0 in both storages, and one that holds it in a single
    storage counts 0 in the other.
  - The category plays no part: an item whose category changes between two readings keeps one
    course, and a reading kept without categories counts like any other.
  - An item no kept reading holds has no course; an item held once and gone has one, which counts
    0 from then on.
  - `recentFrom` is the newest reading's moment less 30 calendar days on the Berlin clock, the
    days `ActivityLine` counts too: the wall-clock time stays, so an instant shifts by an hour across
    a change of the clock.
    - The two agree everywhere but in the hour the change to winter time doubles: `ActivityLine`
      compares wall clocks and so cuts a reading of the second pass that lies before its line, where
      the course keeps it.
    - A wall-clock time the change to summer time skips gives the moment the clock skips (02:30 on
      29 March 2026 gives 03:00 summer time, 01:00 UTC), so every reading from that moment on counts.
    - A wall-clock time the change to winter time doubles gives its first pass (02:30 on 25 October
      2026 gives 02:30 summer time, 00:30 UTC), so no reading of the doubled hour is cut.
- **What the stock page shows** (`StockPageShowing`):
  - a holding is shown where someone chose so for its item, the item with its quality and its
    variant, whatever the storage;
  - where nobody chose, it is shown when its category is exactly `Handwerksmaterial` or unknown, as
    in a stock kept before the readings held categories or a storage kept without them;
  - where nobody chose, an item the game counts under none is left out;
  - where someone chose to show such an item, it stands under no heading;
  - a choice (`StockPageChoice`: item, shown) is kept by the port `StockPageChoices`, one per item,
    and stays when the item leaves the stock;
  - the rule judges a holding, so an item whose storages list it under two categories can be shown
    in one and left out in the other; the item's own answer (the tick on the page "Schwellen") is
    `shown` where any of its holdings is shown.
- **What the protocols' item-line reading drops** (`EntryFactory`):
  - the variant: it matches `+1` and keeps no trace of it, as the parser pin above intends for the
    protocols;
    - 7 keys of storage, item and quality stood both with and without `+1`, which that reading
      merges.
- **A blueprint's ` (Plan)` stays on the protocols' item lines:** `2 Kristall-Schwert (Plan)` reads
  as 2 of `Kristall-Schwert (Plan)`, an item of its own that `CatalogLookup` values as the item it
  makes ([open-questions.md](../open-questions.md), 2026-12-07).
  - A line `1 Kristall-Schwert (Plan)` and a line `1 Kristall-Schwert` of one entry stay two items.
  - 99 stock rows were blueprints; the catalog holds no blueprint entry.
- **Names the catalog lacked**, matched as `CatalogLookup` matches (exact, alternative name, affix
  stripped): three blueprints, `Onyx-Hose (Plan)`, `Quarz-Prunkschwert (Plan)` and
  `Smaragd-Plattenhandschuhe (Plan)`.
- **Numbers:** a quantity and a gold value carry no thousands separator (`36518 Sternenstaub`,
  `124009471 Gold`); a weight has three decimals after a dot (`4.000 kg`).
- **Owners:** every row names one: a member, `Kein Besitzer` (31 Stadtlager rows) or a player
  outside the guild.
  - `Kein Lagerzugriff` marked 4 Stadtlager rows and 112 of the 114 Gildenlager rows.
- **Handwerksmaterial** held 29 goods, valued at 25 to 500 gold a piece; the guild trader held 26 of
  them.
- **The guild bank's balance** stands on `bank_guild`, the bank's "Gildenkasse" tab, on the line
  that opens with `Gildenkasse` and a number: `Gildenkasse 124009471 Gold Gold`.
  - `Gildenkasse` also stands in the page's heading, its tab line and its help text.
  - `GildenkassePageReader` takes that line alone; a page with none or with two fails the reading
    and names the Gildenkasse.
  - The reading character's own gold stands on a line of the same shape: `Charakter 1098 Gold Gold`.
  - The town's finance page (`town_admin`) shows the same balance beside the town's.
  - `guild_leadership` is closed to the account: "Nur Gildenleiter und Stellvertreter".
- **The game's clock** heads every page's body: `Zyrthania, Montag 07. Dezember 2026, 21:28:09`.

## Identity / equality quirks

- `BankEntry` and `StorageEntry` are records, so equality is value-based (all fields); this is
  load-bearing for the ingest window dedup (`surplusOverStored` matches scraped vs. stored rows
  by equality).

See [architecture.md](architecture.md) for how these types flow through the system, and
[glossary.md](glossary.md) for the German terms.
