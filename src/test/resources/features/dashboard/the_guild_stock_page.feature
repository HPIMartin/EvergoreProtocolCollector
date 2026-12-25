Feature: The guild's stock page
  Every login reaches from the frame the stock page, the dashboard's page "Bestand" ("Finding one's
  way through the dashboard"); "a stock page of the Stadtlager" in the collection features is a page
  of the game's own storage list. The stock page shows the guild's newest stock reading ("Reading
  the guild's stock with every collection"): under "Stand" the moment the reading started; the gold
  in the Gildenkasse; and, for the Stadtlager and the Gildenlager each, the items it shows ("What
  the stock page shows" tells which) with their quality, their variant and their quantity, under
  the headings of the game's categories, in the order the game lists them. As in "Reading the
  guild's stock with every collection", the protocols and their recompute take no time in these
  scenarios, and neither does a reading, so a reading starts, and a failed one fails, at its
  collection's moment unless a scenario says otherwise. An item stands under the name the reading
  keeps, as the game writes it; the page recognises no name through the price list. A storage the
  page "shows holding exactly" some rows shows these and no others, in any order unless the step
  says "in this order"; an empty cell is a quality or a variant the item does not have, and the page
  leaves it empty. A table that names no "Kategorie" claims nothing about the headings. Where a
  scenario names no stock, the game's storages hold nothing and its
  Gildenkasse 0 Gold. A reading that fails keeps nothing ("A stock reading that fails"); the page
  then says so above the older stock, which it still shows with that stock's own moment, so an old
  stock never reads as new; a text "above" another stands before it on the page. The page dates a
  failed reading at the moment it failed, as the admin page does. A page that cannot load the stock
  shows the failure as the overview does ("Guild contribution overview"). The service forgets a
  failed reading when it restarts, and the collection that follows the start reads the stock anew;
  what the page says between the two is not pinned. The page shows no figure per member. An item
  opens its course over time on this page ("A stock's course over time"). Out of scope here, for
  later strands or not at all: an item's value in gold; sorting the page's tables by a column; and
  what failed in a failed reading, which only the service's log names.

  Rule: The page shows a reading with its moment, the Gildenkasse and both storages

    Scenario Outline: The <storage> holding nothing says so, beside the other storage's items and a Gildenkasse of 0 Gold
      Given the game's <storage> holds nothing
      And the game's <other> holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 250   |
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the stock page
      Then the stock page reads "<storage>: keine Gegenstände"
      And the stock page reads no "<other>: keine Gegenstände"
      And the stock page shows the <other> holding exactly:
        | Gegenstand | Qualität | Variante | Menge |
        | Zwirn      |          |          | 250   |
      And the stock page reads "Gildenkasse: 0 Gold"

      Examples:
        | storage     | other       |
        | Stadtlager  | Gildenlager |
        | Gildenlager | Stadtlager  |

  Rule: A storage lists its items in the order the game lists them

    Scenario: A storage of 150 items lists every one of them, in the order the game lists them over its pages
      The game lists a storage 20 rows to a page, so it serves these 150 items over 8 pages; the
      page shows all of them and cuts none off.

      Given the game's Stadtlager holds 150 different items of Handwerksmaterial, one of each, which the game lists from "Artikel 001" to "Artikel 150"
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the stock page
      Then the stock page shows the Stadtlager holding exactly 150 items, in this order, from "Artikel 001" to "Artikel 150"

  Rule: Each storage lists the items the page shows under the headings of the game's categories
    Which items the page shows, and how "Zeigen" on the page "Schwellen" tells and changes it, is in
    "What the stock page shows"; the admin chooses here, so that items other than Handwerksmaterial
    are shown. A heading stands once above the items of its category; the tables name it at each of
    its items, as "Kategorie". The categories stand in the order in which the game lists them,
    ammunition last, and a category of which the page shows no item has no heading. An empty
    "Kategorie" is an item that stands under no heading.

    Scenario: The page shows its items under their categories, with the stock's moment and the Gildenkasse, each name as the game writes it
      "Streitaxt des Wegelagerers" carries a magic affix, "Kristall-Schwert (Plan)" is a blueprint and
      the price list does not know "Unobtainium" ("The names in the guild's stock"); the page shows
      each as the game writes it.

      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand                 | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert                | 100      | +1       | 2     |
        | Äxte              | Streitaxt des Wegelagerers | 100      |          | 1     |
        | Handwerksmaterial | Zwirn                      |          |          | 1500  |
        | Handwerksmaterial | Unobtainium                |          |          | 4     |
      And the game's Gildenlager holds:
        | Kategorie  | Gegenstand              | Qualität | Variante | Menge |
        | Edelsteine | Kristall                |          |          | 240   |
        | Baupläne   | Kristall-Schwert (Plan) |          |          | 2     |
      And the game's Gildenkasse holds 3000 Gold
      And the daily collection ran at 02.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand                 | Qualität | Variante | Zeigen |
        | Kurzschwert                | 100      | +1       | ja     |
        | Streitaxt des Wegelagerers | 100      |          | ja     |
        | Kristall                   |          |          | ja     |
        | Kristall-Schwert (Plan)    |          |          | ja     |
      When the admin opens the stock page
      Then the stock page reads "Stand: 02.01.2026 05:00"
      And the stock page reads "Gildenkasse: 3.000 Gold"
      And the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand                 | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert                | 100      | +1       | 2     |
        | Äxte              | Streitaxt des Wegelagerers | 100      |          | 1     |
        | Handwerksmaterial | Zwirn                      |          |          | 1.500 |
        | Handwerksmaterial | Unobtainium                |          |          | 4     |
      And the stock page shows the Gildenlager holding exactly:
        | Kategorie  | Gegenstand              | Qualität | Variante | Menge |
        | Edelsteine | Kristall                |          |          | 240   |
        | Baupläne   | Kristall-Schwert (Plan) |          |          | 2     |

    Scenario: The headings and their items stand in the order the game lists them, an item the reading adds together at its first row's place
      The game lists an item in a row per owner, and the reading keeps no owner: the two rows of
      "Kurzschwert" of quality 100 with "+1" become one, 1 + 2 = 3, at the first row's place.
      Nobody chooses "Mystischer Bolzen", which is no Handwerksmaterial, so its category has no
      heading.

      Given the game's Stadtlager holds:
        | Kategorie            | Gegenstand        | Qualität | Variante | Menge |
        | Schwerter            | Kurzschwert       | 100      | +1       | 1     |
        | Schwerter            | Kurzschwert       | 80       |          | 1     |
        | Schwerter            | Kurzschwert       | 100      | +1       | 2     |
        | Handwerksmaterial    | Zwirn             |          |          | 5     |
        | Handwerksmaterial    | Salz              |          |          | 4     |
        | Munition - Bögen     | Mystischer Pfeil  |          |          | 7     |
        | Munition - Armbrüste | Mystischer Bolzen |          |          | 9     |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand       | Qualität | Variante | Zeigen |
        | Kurzschwert      | 100      | +1       | ja     |
        | Kurzschwert      | 80       |          | ja     |
        | Mystischer Pfeil |          |          | ja     |
      When the admin opens the stock page
      Then the stock page heads the Stadtlager's items with exactly "Schwerter", "Handwerksmaterial" and "Munition - Bögen", in this order
      And the stock page shows the Stadtlager holding exactly, in this order:
        | Kategorie         | Gegenstand       | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert      | 100      | +1       | 3     |
        | Schwerter         | Kurzschwert      | 80       |          | 1     |
        | Handwerksmaterial | Zwirn            |          |          | 5     |
        | Handwerksmaterial | Salz             |          |          | 4     |
        | Munition - Bögen  | Mystischer Pfeil |          |          | 7     |

    Scenario: Of the items the game counts under no category the page shows only those put on it, above the first heading
      The game lists practice pieces before all other items and counts them under none of its
      categories. The admin put one of the two on the page; nobody chose for the other, which is all
      the Gildenlager holds. The Gildenlager's categories fit its rows all the same, so the page does
      not show it as it would an item of a storage kept without categories.

      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand                 | Qualität | Variante | Menge |
        |                   | Übungsstück-Adamantrüstung |          | +1       | 3     |
        |                   | Übungsstück-Kupferschwert  |          |          | 1     |
        | Schwerter         | Kurzschwert                | 100      | +1       | 2     |
        | Handwerksmaterial | Zwirn                      |          |          | 5     |
      And the game's Gildenlager holds:
        | Kategorie | Gegenstand                 | Qualität | Variante | Menge |
        |           | Übungsstück-Adamantrüstung |          | +1       | 1     |
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand                | Qualität | Variante | Zeigen |
        | Übungsstück-Kupferschwert |          |          | ja     |
        | Kurzschwert               | 100      | +1       | ja     |
      When the admin opens the stock page
      Then the stock page heads the Stadtlager's items with exactly "Schwerter" and "Handwerksmaterial", in this order
      And the stock page shows the Stadtlager holding exactly, in this order:
        | Kategorie         | Gegenstand                | Qualität | Variante | Menge |
        |                   | Übungsstück-Kupferschwert |          |          | 1     |
        | Schwerter         | Kurzschwert               | 100      | +1       | 2     |
        | Handwerksmaterial | Zwirn                     |          |          | 5     |
      And the stock page reads "Gildenlager: alle Gegenstände ausgeblendet"

    Scenario: A reading that lost one storage's categories lists that storage's items under no heading, the other storage's under theirs, and is no failed reading
      The categories of the Stadtlager do not fit its rows ("Reading the guild's stock with every
      collection"), so the page cannot tell its Handwerksmaterial and shows all of it. Both storages
      hold "Kristall", and nobody chose for it. The reading starts at 05:02 and ends at 05:05, so a
      failure named for it would stand above the stock.

      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
        | Edelsteine        | Kristall   |          |          | 3     |
      And the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 30    |
        | Edelsteine        | Kristall   |          |          | 240   |
      And the game's Gildenkasse holds 0 Gold
      And the game counts more rows under the Stadtlager's categories than its pages announce
      And the daily collection ran at 02.01.2026 05:00, its protocols and their recompute taking 2 minutes and its reading of the stock 3 minutes
      When a member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie | Gegenstand | Qualität | Variante | Menge |
        |           | Zwirn      |          |          | 50    |
        |           | Kristall   |          |          | 3     |
      And the stock page shows the Gildenlager holding exactly:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 30    |
      And the stock page reads "Stand: 02.01.2026 05:02"
      And the stock page reads no "Der Bestand konnte"

    Scenario: The page "Schwellen" shows "Zeigen" as "ja" for an item one storage's table shows and the other's leaves out, and as "nein" for one the game counts under no category
      The categories of the Stadtlager do not fit its rows, so the page shows its "Kristall" and not
      the Gildenlager's. Nobody has chosen for any item.

      Given the game's Stadtlager holds:
        | Kategorie  | Gegenstand | Qualität | Variante | Menge |
        | Edelsteine | Kristall   |          |          | 3     |
      And the game's Gildenlager holds:
        | Kategorie  | Gegenstand                 | Qualität | Variante | Menge |
        |            | Übungsstück-Adamantrüstung |          | +1       | 1     |
        | Edelsteine | Kristall                   |          |          | 240   |
      And the game's Gildenkasse holds 0 Gold
      And the game counts more rows under the Stadtlager's categories than its pages announce
      And the daily collection ran at 02.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      When the admin opens the page "Schwellen"
      Then the page "Schwellen" shows for the stock page exactly:
        | Gegenstand                 | Qualität | Variante | Zeigen |
        | Kristall                   |          |          | ja     |
        | Übungsstück-Adamantrüstung |          | +1       | nein   |

    Scenario: A stock kept without categories shows every item but those taken off the page, under no heading
      A stock kept before the service read the game's categories holds none, so the page cannot tell
      its Handwerksmaterial; it is the newest stock until the next reading succeeds.

      Given the service holds the stock of 02.01.2026 05:00, kept before it read the game's categories, with 2500 Gold in the Gildenkasse, holding:
        | Lager       | Gegenstand  | Qualität | Variante | Menge |
        | Stadtlager  | Kurzschwert | 100      | +1       | 2     |
        | Stadtlager  | Zwirn       |          |          | 50    |
        | Stadtlager  | Salz        |          |          | 30    |
        | Gildenlager | Kristall    |          |          | 240   |
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand | Qualität | Variante | Zeigen |
        | Zwirn      |          |          | nein   |
      When the admin opens the stock page
      Then the stock page heads no item with a category
      And the stock page shows the Stadtlager holding exactly:
        | Gegenstand  | Qualität | Variante | Menge |
        | Kurzschwert | 100      | +1       | 2     |
        | Salz        |          |          | 30    |
      And the stock page shows the Gildenlager holding exactly:
        | Gegenstand | Qualität | Variante | Menge |
        | Kristall   |          |          | 240   |

    Scenario: For a stock kept without categories the page "Schwellen" shows "Zeigen" as "ja" at every item nobody has chosen for
      Given the service holds the stock of 02.01.2026 05:00, kept before it read the game's categories, with 2500 Gold in the Gildenkasse, holding:
        | Lager       | Gegenstand | Qualität | Variante | Menge |
        | Stadtlager  | Zwirn      |          |          | 50    |
        | Gildenlager | Kristall   |          |          | 240   |
      And the admin has logged in as "admin" with the admin key the service's log names
      When the admin opens the page "Schwellen"
      Then the page "Schwellen" shows for the stock page exactly:
        | Gegenstand | Qualität | Variante | Zeigen |
        | Kristall   |          |          | ja     |
        | Zwirn      |          |          | ja     |

    Scenario: The first reading with categories after a stock without them shows, of the items nobody has chosen for, only the Handwerksmaterial
      The page showed every item of the stock without categories. The admin took "Zwirn" off it and
      set a threshold for "Eisenbarren", which is no choice of what the page shows.

      Given the service holds the stock of 02.01.2026 05:00, kept before it read the game's categories, with 2500 Gold in the Gildenkasse, holding:
        | Lager      | Gegenstand  | Qualität | Variante | Menge |
        | Stadtlager | Kurzschwert | 100      | +1       | 2     |
        | Stadtlager | Eisenbarren |          |          | 400   |
        | Stadtlager | Zwirn       |          |          | 50    |
        | Stadtlager | Salz        |          |          | 30    |
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand | Qualität | Variante | Zeigen |
        | Zwirn      |          |          | nein   |
      And the admin has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert | 100      | +1       | 2     |
        | Rohstoffe         | Eisenbarren |          |          | 400   |
        | Handwerksmaterial | Zwirn       |          |          | 50    |
        | Handwerksmaterial | Salz        |          |          | 30    |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 03.01.2026 05:00
      When the admin opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 30    |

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
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 12    |
      And the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 250   |
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00
      And the daily collection ran at 03.01.2026 05:00 and could not read the guild's stock
      When a member opens the stock page
      Then the stock page reads "Der Bestand konnte am 03.01.2026 05:00 nicht gelesen werden." above "Stand: 02.01.2026 05:00"
      And the stock page reads no "Stand: 03.01.2026 05:00"
      And the stock page reads "Gildenkasse: 2.500 Gold"
      And the stock page shows the Stadtlager holding exactly:
        | Gegenstand | Qualität | Variante | Menge |
        | Zwirn      |          |          | 12    |
      And the stock page shows the Gildenlager holding exactly:
        | Gegenstand | Qualität | Variante | Menge |
        | Salz       |          |          | 250   |

    @wip
    Scenario: After a restart of the service the page names the failed reading above the older stock
      Given the daily collection ran at 02.01.2026 05:00
      And the daily collection ran at 03.01.2026 05:00 and could not read the guild's stock
      And the service has been restarted since
      When a member opens the stock page
      Then the stock page reads "Der Bestand konnte am 03.01.2026 05:00 nicht gelesen werden." above "Stand: 02.01.2026 05:00"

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
