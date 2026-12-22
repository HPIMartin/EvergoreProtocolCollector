Feature: Restock thresholds and their warnings
  The guild's traders restock what the guild runs short of. A trader, and the admin, sets a restock
  threshold for an item on the page "Schwellen" ("Setting a restock threshold"); a login to an
  account is written "a member", whatever its role, unless it acts as the admin. A threshold
  belongs to an item with its quality and its variant, as the stock reading keeps them ("Reading
  the guild's stock with every collection"), under the name the game writes. Every member's stock
  page lists under "Nachkaufen", above the Stadtlager, each item whose quantity in the Stadtlager
  and the Gildenlager together lies under its threshold, with that quantity as "Bestand" and its
  "Schwelle"; a quantity at its threshold lies not under it, and an item neither storage holds
  counts 0. Without such an item the page shows no "Nachkaufen". "Nachkaufen" showing "exactly"
  some rows shows these and no others, in any order unless the step says "in this order"; a list
  that "lists these items in this order" claims their order and nothing about other items. The
  warnings count against the stock the page shows, so after a failed reading they count against
  the older stock, and the page's notice of the failed reading stands above "Nachkaufen" too
  ("The guild's stock page"). "Nachkaufen" and the page "Schwellen" both list their items in German
  alphabetical order of the names, an item's qualities from the highest down and its plain variant
  before "+1". A threshold holds for every page loaded after it was saved, a restart of the service
  included. A login reads the warnings through the service's interface for programs, as it reads
  the stock; on the dashboard they stand on the stock page only: neither the admin page nor the
  health report names one, and the operator asks for the health report with the admin key, as "The
  service's health check: its verdict" says. The choice of the items the storages' tables show
  leaves the warnings as they are ("What the stock page shows"). Where a scenario changes what
  the game's storages hold after the Background's reading, the collection it names reads the
  change. Out of scope here: whether anything else outside the stock page tells of a warning, such
  as a message, which nothing in the service sends; and the order of an item's quality beside the
  same item without one, and of names that differ only in capital letters.

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
    And the game's Stadtlager holds:
      | Gegenstand  | Qualität | Variante | Menge |
      | Eisenbarren |          |          | 400   |
      | Kurzschwert | 100      | +1       | 2     |
      | Kurzschwert | 80       |          | 1     |
    And the game's Gildenlager holds:
      | Gegenstand  | Qualität | Variante | Menge |
      | Eisenbarren |          |          | 150   |
      | Kristall    |          |          | 240   |
    And the game's Gildenkasse holds 0 Gold
    And the daily collection ran at 03.01.2026 05:00
    And Aurora has chosen the password "Sommer-2026!"
    And Boreas has chosen the password "Winter-2026!"

  Rule: Every member's stock page warns of an item whose stock in both storages together lies under its threshold

    Scenario Outline: A threshold <who> sets warns a member of an item whose stock in both storages together lies under it
      The Stadtlager holds 400 "Eisenbarren" and the Gildenlager 150, together 550, one under 551;
      only the Gildenlager holds "Kristall", 240, under 300. Aurora's account has the role "member".

      Given <login>
      And <setter> has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 551      |
        | Kristall    |          |          | 300      |
      And <reader login> as "Aurora" with the password "Sommer-2026!"
      When <reader> opens the stock page
      Then the stock page shows under "Nachkaufen" exactly:
        | Gegenstand  | Qualität | Variante | Bestand | Schwelle |
        | Eisenbarren |          |          | 550     | 551      |
        | Kristall    |          |          | 240     | 300      |
      And the stock page reads "Nachkaufen" above "Stadtlager"

      Examples:
        | who                            | login                                                                                                          | setter     | reader login                 | reader           |
        | a trader                       | Boreas's account has the role "trader" and a member has logged in as "Boreas" with the password "Winter-2026!" | the member | another member has logged in | the other member |
        | an account with the admin role | Boreas's account has the role "admin" and the admin has logged in as "Boreas" with the password "Winter-2026!" | the admin  | a member has logged in       | the member       |
        | the admin key's login          | the admin has logged in as "admin" with the admin key the service's log names                                  | the admin  | a member has logged in       | the member       |

    Scenario Outline: A threshold of <threshold> for 550 "Eisenbarren" in both storages together warns of nothing, <why>
      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle    |
        | Eisenbarren |          |          | <threshold> |
      When the member opens the stock page
      Then the stock page reads no "Nachkaufen"

      Examples:
        | threshold | why                                                       |
        | 550       | the stock standing at it                                  |
        | 500       | although each storage alone holds less than the threshold |

    Scenario: Each quality and variant of an item is held against its own threshold
      The Stadtlager holds 2 "Kurzschwert" of quality 100 with "+1", under 3, and 1 of quality 80,
      at 1; the three together, at the 3 of the first threshold, would warn of nothing.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Kurzschwert | 100      | +1       | 3        |
        | Kurzschwert | 80       |          | 1        |
      When the member opens the stock page
      Then the stock page shows under "Nachkaufen" exactly:
        | Gegenstand  | Qualität | Variante | Bestand | Schwelle |
        | Kurzschwert | 100      | +1       | 2       | 3        |

    Scenario: An item that neither storage holds any more warns with a stock of 0
      The Gildenlager is emptied after the reading of 03.01.; the reading of 04.01. finds no
      "Kristall" in either storage.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand | Qualität | Variante | Schwelle |
        | Kristall   |          |          | 100      |
      And the game's Gildenlager holds nothing
      And the daily collection ran at 04.01.2026 05:00
      When the member opens the stock page
      Then the stock page shows under "Nachkaufen" exactly:
        | Gegenstand | Qualität | Variante | Bestand | Schwelle |
        | Kristall   |          |          | 0       | 100      |

    Scenario Outline: A threshold <change> <outcome>
      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      And the member has <saved> on the page "Schwellen"
      When the member opens the stock page
      Then <result>

      Examples:
        | change                            | outcome                                   | saved                                                    | result                                                                                                                |
        | changed from 600 to 700           | warns with its new "Schwelle"             | saved "700" as the threshold of "Eisenbarren"            | the stock page shows under "Nachkaufen" exactly: "Eisenbarren", no quality, no variant, "Bestand" 550, "Schwelle" 700 |
        | changed from 600 to 500           | warns of nothing where the old one warned | saved "500" as the threshold of "Eisenbarren"            | the stock page reads no "Nachkaufen"                                                                                  |
        | removed by saving the field empty | warns of nothing where the old one warned | saved the threshold of "Eisenbarren" with an empty field | the stock page reads no "Nachkaufen"                                                                                  |

    Scenario: After a failed reading the warnings count against the older stock the page shows
      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      And the daily collection ran at 04.01.2026 05:00 and could not read the guild's stock
      When the member opens the stock page
      Then the stock page reads "Der Bestand konnte am 04.01.2026 05:00 nicht gelesen werden." above "Nachkaufen"
      And the stock page shows under "Nachkaufen" exactly:
        | Gegenstand  | Qualität | Variante | Bestand | Schwelle |
        | Eisenbarren |          |          | 550     | 600      |

    Scenario: A threshold saved before a restart of the service still warns after it
      A restart ends every login, so Boreas logs in again after it.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      And the service has been restarted since
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      When the member opens the stock page
      Then the stock page shows under "Nachkaufen" exactly:
        | Gegenstand  | Qualität | Variante | Bestand | Schwelle |
        | Eisenbarren |          |          | 550     | 600      |

    Scenario Outline: <list> stands in German alphabetical order, an item's qualities from the highest down and its plain variant before "+1"
      After the reading of 03.01. the Stadtlager holds the six items below, one of each, in the
      order the game lists them, and the Gildenlager nothing; "Ätherkristall" sorts as
      "Atherkristall".

      Given the game's Stadtlager holds:
        | Gegenstand    | Qualität | Variante | Menge |
        | Zunder        |          |          | 1     |
        | Kurzschwert   | 80       |          | 1     |
        | Kurzschwert   | 100      | +1       | 1     |
        | Kurzschwert   | 100      |          | 1     |
        | Eisenbarren   |          |          | 1     |
        | Ätherkristall |          |          | 1     |
      And the game's Gildenlager holds nothing
      And the daily collection ran at 04.01.2026 05:00
      And Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand    | Qualität | Variante | Schwelle |
        | Zunder        |          |          | 5        |
        | Kurzschwert   | 80       |          | 5        |
        | Kurzschwert   | 100      | +1       | 5        |
        | Kurzschwert   | 100      |          | 5        |
        | Eisenbarren   |          |          | 5        |
        | Ätherkristall |          |          | 5        |
      When the member opens <page>
      Then <list> lists these items in this order:
        | Gegenstand    | Qualität | Variante |
        | Ätherkristall |          |          |
        | Eisenbarren   |          |          |
        | Kurzschwert   | 100      |          |
        | Kurzschwert   | 100      | +1       |
        | Kurzschwert   | 80       |          |
        | Zunder        |          |          |

      Examples:
        | list                          | page                 |
        | the stock page's "Nachkaufen" | the stock page       |
        | the page "Schwellen"          | the page "Schwellen" |

  Rule: A warning stands on the stock page only

    Scenario Outline: An item under its threshold is named nowhere on <surface>
      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      When <reading>
      Then <result>

      Examples:
        | surface           | reading                                      | result                                                                           |
        | the admin page    | the admin opens the admin page               | the admin page names no finding and reads no "Eisenbarren" and no "Nachkaufen"   |
        | the health report | the operator asks the service for its health | the health report names no finding and the operator finds no "Eisenbarren" in it |
