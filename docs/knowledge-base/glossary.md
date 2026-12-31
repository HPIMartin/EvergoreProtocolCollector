# 08: Glossary (German ↔ English)

- The game and all scraped data are German.
- Code identifiers are mostly English.
- A German domain term that is a proper noun (an item name, a transfer type) stays verbatim in the
  code.
- Use this when reading the protocol, the `EvergoreItem` catalog, or the Google Sheet.

## Game & guild

| German | English / meaning |
|--------|-------------------|
| Evergore | The browser game (evergore.de) |
| Avatar | A player's character = a guild member (identified by name) |
| Gilde | Guild |
| Gildenhändler | Guild trader: a member who trades for the guild, taking stock from the guild storage and selling it on, at the market stall too |
| Händler (Rolle) | Trader: the role `trader` of an account, between member (Mitglied) and admin, which the admin or the operator by hand gives an account; it names the role the service keeps, not the in-game trade of the Gildenhändler |
| Marktstand | Market stall: the game's own trader, an NPC with fixed prices, endless stock and room to haggle |
| Handwerksmaterial vom Marktstand | The "trader goods": crafting material (`HANDWERKSMATERIAL`) bought at the market stall |
| Gildenbank / Bank | Guild bank (holds gold) |
| (Gilden)Lager | Guild storage / warehouse (holds items) |
| Stadtlager | The town's storage: the storage protocol the collection reads covers it; most of what the guild stores stands there |
| Gildenlager | The guild's own storage in the town, shown beside the Stadtlager; it holds the guild's blueprints and most of its gems |
| Bauplan (` (Plan)`) | Blueprint: an item the game names with ` (Plan)` behind the name of the item it makes (`Kristall-Schwert (Plan)`); the protocols keep the mark, and the price list values the blueprint as the item it makes |
| Gildenkasse | The game's name for the guild bank, on the bank page's tab of that name with its balance; the nightly stock reading keeps that balance with the stock |
| Lagerbestand | The stock: what the Stadtlager and the Gildenlager hold, read from the game's storage pages in every collection and kept as a reading with its moment |
| Welt / Server (z.B. "zyrthania") | Game world / server shard |
| Zugang | Access / login credentials (the game account the scraper signs in with) |
| Impressum | "Imprint": page footer; used by the parser as an end-of-content marker |
| Nachricht | In-game message between avatars |
| Eingang | Inbox of in-game messages |
| Ausgang | Sent folder of in-game messages |

## Transactions

| German | English / meaning |
|--------|-------------------|
| Transaktionsbericht | Transaction report: the scraped protocol of bank/storage movements |
| Einlagerung | Deposit **into storage** (`TransferType.EINLAGERUNG`, "place") |
| Entnahme | Withdrawal, **both from storage and from the bank** (`TransferType.ENTNAHME`) |
| Einzahlung | Deposit **into the bank** (gold) |
| Auszahlung | Not protocol text: the Google Sheet's column label for a bank withdrawal (the protocol itself words this **Entnahme**) |
| Summe | The Google Sheet's label for a member's net of the four sums (deposits − withdrawals), the software's `net` |
| erzeugter Gildenmehrwert | "Generated guild added value": the Google Sheet's value added of a member's storage deposits; no figure of the software |
| letzte Lager-/Bankaktivität | Last storage / bank activity timestamp |
| Jagdtage (one: Jagdtag) | Hunt days: the overview's count of the days on which an avatar placed hunt loot or gems in the storage; the rule is in [domain-model.md](domain-model.md) |
| geschätzte Jagdeinlagerungen | "Estimated hunt deposits": the Google Sheet's label for its count of an avatar's hunt days, the software's Jagdtage |

## Item catalog (`EvergoreItem.Category`)

| German | English / meaning |
|--------|-------------------|
| Goldwert / Marktwert (`marketValue`) | Gold / market value of an item |
| Rezept (`Recipe`) / Zutat (`Ingredient`) | Crafting recipe / ingredient |
| Handwerksmaterial | Crafting material |
| Rohstoffe | Raw resources (ores, wood, stone) |
| verarbeitete Rohstoffe | Processed resources (bars, planks, cloth, bricks) |
| Jagdbeuten | Hunt loot (pelts, dusts) |
| Edelsteine | Gems |
| Bandagen | Bandages |
| Bauteile | Building parts |
| Armbrüste / Bögen / Dolche / Keulen / Äxte / Schwerter / Stangenwaffen | Crossbows / bows / daggers / clubs / axes / swords / polearms |
| Erd-/Feuer-/Wasser-/Luftstäbe | Earth/fire/water/air (magic) staves |
| leichte Rüstung (Leder/Stoff) | Light armor (leather / cloth) |
| schwere Rüstung (Metall) | Heavy armor (metal) |
| Schilde | Shields |
| Munition | Ammunition |
| `[2H]` | Two-handed weapon variant |
| Qualität (quality) | Item quality %, scales its value linearly |

## Common item words (appear inside names)

Beinlinge=greaves · Handschuhe=gloves · Harnisch=cuirass · Haube=hood · Helm=helmet ·
Hose=trousers · Schuhe=shoes · Stiefel=boots · Stulpen=bracers · Wappenrock=tabard ·
Barren=ingot · Bretter=planks · Ziegel=bricks · Tuch=cloth · Leder=leather.
