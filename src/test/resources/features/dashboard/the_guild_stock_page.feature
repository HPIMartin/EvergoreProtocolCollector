@wip
Feature: The guild's stock page
  Every login reaches from the frame the stock page, the dashboard's page "Bestand" ("Finding one's
  way through the dashboard"); "a stock page of the Stadtlager" in the collection features is a page
  of the game's own storage list. The stock page shows the guild's newest stock reading ("Reading
  the guild's stock with every collection"): under "Stand" the moment the reading started; the gold
  in the Gildenkasse; and, for the Stadtlager and the Gildenlager each, the items with their
  quality, their variant and their quantity, in the order the game lists them. As in "Reading the
  guild's stock with every collection", the protocols and their recompute take no time in these
  scenarios, and neither does a reading, so a reading starts, and a failed one fails, at its
  collection's moment unless a scenario says otherwise. An item stands under the name the reading
  keeps, as the game writes it; the page recognises no name through the price list. A storage the
  page "shows holding exactly" some rows shows these and no others, in any order unless the step
  says "in this order"; an empty cell is a quality or a variant the item does not have, and the page
  leaves it empty. Where a scenario names no stock, the game's storages hold nothing and its
  Gildenkasse 0 Gold. A reading that fails keeps nothing ("A stock reading that fails"); the page
  then says so above the older stock, which it still shows with that stock's own moment, so an old
  stock never reads as new; a text "above" another stands before it on the page. The page dates a
  failed reading at the moment it failed, as the admin page does. A page that cannot load the stock
  shows the failure as the overview does ("Guild contribution overview"). The service forgets a
  failed reading when it restarts, and the collection that follows the start reads the stock anew;
  what the page says between the two is not pinned. The page shows no figure per member. Out of
  scope here, for later strands or not at all: the restock thresholds and their warnings; the choice
  of the items the page shows, and the game's category headings; a stock's course over time; an
  item's value in gold; sorting the page's tables by a column; and what failed in a failed reading,
  which only the service's log names.

  Rule: The page shows a reading with its moment, the Gildenkasse and both storages

    Scenario: A member sees the stock with its moment, the Gildenkasse and both storages, each name as the game writes it
      "Streitaxt des Wegelagerers" carries a magic affix, "Kristall-Schwert (Plan)" is a blueprint and
      the price list does not know "Unobtainium" ("The names in the guild's stock"); the page shows
      each as the game writes it.

      Given the game's Stadtlager holds:
        | Gegenstand                 | Qualität | Variante | Menge |
        | Eisenbarren                |          |          | 1500  |
        | Kurzschwert                | 100      | +1       | 2     |
        | Streitaxt des Wegelagerers | 100      |          | 1     |
        | Unobtainium                |          |          | 4     |
      And the game's Gildenlager holds:
        | Gegenstand              | Qualität | Variante | Menge |
        | Kristall                |          |          | 240   |
        | Kristall-Schwert (Plan) |          |          | 2     |
      And the game's Gildenkasse holds 3000 Gold
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the stock page
      Then the stock page reads "Stand: 02.01.2026 05:00"
      And the stock page reads "Gildenkasse: 3.000 Gold"
      And the stock page shows the Stadtlager holding exactly:
        | Gegenstand                 | Qualität | Variante | Menge |
        | Eisenbarren                |          |          | 1.500 |
        | Kurzschwert                | 100      | +1       | 2     |
        | Streitaxt des Wegelagerers | 100      |          | 1     |
        | Unobtainium                |          |          | 4     |
      And the stock page shows the Gildenlager holding exactly:
        | Gegenstand              | Qualität | Variante | Menge |
        | Kristall                |          |          | 240   |
        | Kristall-Schwert (Plan) |          |          | 2     |

    Scenario Outline: The <storage> holding nothing says so, beside the other storage's items and a Gildenkasse of 0 Gold
      Given the game's <storage> holds nothing
      And the game's <other> holds:
        | Gegenstand | Qualität | Variante | Menge |
        | Kristall   |          |          | 250   |
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the stock page
      Then the stock page reads "<storage>: keine Gegenstände"
      And the stock page reads no "<other>: keine Gegenstände"
      And the stock page shows the <other> holding exactly:
        | Gegenstand | Qualität | Variante | Menge |
        | Kristall   |          |          | 250   |
      And the stock page reads "Gildenkasse: 0 Gold"

      Examples:
        | storage     | other       |
        | Stadtlager  | Gildenlager |
        | Gildenlager | Stadtlager  |

  Rule: A storage lists its items in the order the game lists them

    Scenario: A storage lists its items in the order the game lists them, an item the reading adds together at its first row's place
      The game lists an item in a row per owner, and the reading keeps no owner: the two rows of
      "Kurzschwert" of quality 100 with "+1" become one, 1 + 2 = 3, at the first row's place.

      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Kurzschwert | 100      | +1       | 1     |
        | Eisenbarren |          |          | 5     |
        | Kurzschwert | 80       |          | 1     |
        | Kurzschwert | 100      | +1       | 2     |
        | Kristall    |          |          | 4     |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the stock page
      Then the stock page shows the Stadtlager holding exactly, in this order:
        | Gegenstand  | Qualität | Variante | Menge |
        | Kurzschwert | 100      | +1       | 3     |
        | Eisenbarren |          |          | 5     |
        | Kurzschwert | 80       |          | 1     |
        | Kristall    |          |          | 4     |

    Scenario: A storage of 150 items lists every one of them, in the order the game lists them over its pages
      The game lists a storage 20 rows to a page, so it serves these 150 items over 8 pages; the
      page shows all of them and cuts none off.

      Given the game's Stadtlager holds 150 different items, one of each, which the game lists from "Artikel 001" to "Artikel 150"
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the stock page
      Then the stock page shows the Stadtlager holding exactly 150 items, in this order, from "Artikel 001" to "Artikel 150"

  Rule: The page says when it holds no stock, and when its stock is older than a failed reading

    Scenario Outline: With no stock read <when>, the page says so and shows no stock
      Given <state>
      When a member opens the stock page
      Then the stock page reads "Der Bestand wurde noch nicht gelesen."
      And the stock page reads no "Stand:"
      And the stock page reads no "Gildenkasse"
      And the stock page reads no "Stadtlager"
      And the stock page reads no "Gildenlager"
      And <failure notice>

      Examples:
        | when                            | state                                                                             | failure notice                                                                      |
        | before any collection           | no collection has ever run                                                        | the stock page reads no "Der Bestand konnte"                                        |
        | because the only reading failed | the daily collection ran at 02.01.2026 05:00 and could not read the guild's stock | the stock page reads "Der Bestand konnte am 02.01.2026 05:00 nicht gelesen werden." |

    Scenario: After a failed reading the page says so above the older stock, which keeps its own moment
      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the game's Gildenlager holds:
        | Gegenstand | Qualität | Variante | Menge |
        | Kristall   |          |          | 250   |
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00
      And the daily collection ran at 03.01.2026 05:00 and could not read the guild's stock
      When a member opens the stock page
      Then the stock page reads "Der Bestand konnte am 03.01.2026 05:00 nicht gelesen werden." above "Stand: 02.01.2026 05:00"
      And the stock page reads no "Stand: 03.01.2026 05:00"
      And the stock page reads "Gildenkasse: 2.500 Gold"
      And the stock page shows the Stadtlager holding exactly:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the stock page shows the Gildenlager holding exactly:
        | Gegenstand | Qualität | Variante | Menge |
        | Kristall   |          |          | 250   |

    Scenario: A reading that succeeds after a failed one shows its moment without naming the failed reading
      Given the game's Stadtlager holds nothing
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00 and could not read the guild's stock
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the stock page
      Then the stock page reads "Stand: 03.01.2026 05:00"
      And the stock page reads "Gildenkasse: 0 Gold"
      And the stock page reads "Stadtlager: keine Gegenstände"
      And the stock page reads "Gildenlager: keine Gegenstände"
      And the stock page reads no "Der Bestand konnte"
      And the stock page reads no "Der Bestand wurde noch nicht gelesen."

    Scenario Outline: A collection whose <step> failed but whose stock was read shows that stock without naming a failed reading
      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And <trouble>
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the stock page
      Then the stock page reads "Stand: 02.01.2026 05:00"
      And the stock page reads no "Der Bestand konnte"

      Examples:
        | step                     | trouble                             |
        | read of the protocols    | the game's protocols cannot be read |
        | recompute of the figures | the guild's figures cannot be saved |
