Feature: Setting a restock threshold
  A trader, and the admin, sets the restock thresholds the stock page warns by ("Restock thresholds
  and their warnings") on the page "Schwellen", which the frame offers to a login holding the trader
  role or the admin role, the admin key's included ("Finding one's way through the dashboard"); a
  login to an account is written "a member", whatever its role, unless it acts as the admin. The
  page "Schwellen" offers every item of the newest stock reading the stock page shows, so after a
  failed reading those of the older stock, the Stadtlager's and the Gildenlager's together and of
  any category in the game or of none, and every item that holds a threshold, each once, with its threshold;
  an empty "Schwelle" is an item without a threshold. Beside each item a storage holds, "Zeigen"
  tells whether the stock page shows it and changes that by itself ("What the stock page shows").
  An item of an older reading that holds no
  threshold is offered no more, a threshold stays when its item leaves the stock, and an item the
  guild never held gets one once a reading finds it. The page "Schwellen" that "offers exactly"
  some rows offers these and no others, in any order; their order is in "Restock thresholds and
  their warnings". An item is the item with its quality and its variant, under the name the game
  writes, so "Kurzschwert" of quality 100 with "+1" and "Kurzschwert" of quality 80 hold thresholds
  of their own. A threshold is a whole number from 1 to 1.000.000; the page takes it in digits,
  with or without the dots that group thousands, a dot standing only before each group of three
  digits, shows it grouped, and removes a threshold whose field is saved empty. The list of
  thresholds is the page's: only a login with the trader role or the admin role reads or changes
  it, and a member sees the threshold of an item under it on the stock page. The service itself
  refuses a threshold from a login without either role, and one that is no whole number from 1 to
  1.000.000 or names an item the page does not offer, whatever sends it; a threshold it refuses
  leaves the thresholds as they were. Out of scope here: what the page says before the first stock
  reading; whether it takes blanks around the digits or a leading zero; what an empty field saved
  for an item without a threshold does; what a trader whose role the operator took by hand may
  still set until that login ends ("The trader role"); and which of two saves of one threshold at
  the same moment wins.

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

  Rule: The page "Schwellen" offers every item of the newest reading and every item that holds a threshold

    Scenario: The page "Schwellen" offers the items of the newest reading once, both storages together, and an item that holds a threshold after it left the stock, but no item of an older reading without one
      After the reading of 03.01. the Stadtlager no longer holds the "Kurzschwert" of quality 80 and
      the Gildenlager no longer holds "Kristall"; the reading of 04.01. finds "Eisenbarren" in both
      storages, and "Zunder" in the Stadtlager and "Silberbarren" in the Gildenlager, which no
      earlier reading held.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
        | Kurzschwert | 80       |          | 1        |
      And the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 400   |
        | Kurzschwert | 100      | +1       | 2     |
        | Zunder      |          |          | 3     |
      And the game's Gildenlager holds:
        | Gegenstand   | Qualität | Variante | Menge |
        | Eisenbarren  |          |          | 150   |
        | Silberbarren |          |          | 5     |
      And the daily collection ran at 04.01.2026 05:00
      When the member opens the page "Schwellen"
      Then the page "Schwellen" offers exactly:
        | Gegenstand   | Qualität | Variante | Schwelle |
        | Eisenbarren  |          |          | 600      |
        | Kurzschwert  | 100      | +1       |          |
        | Kurzschwert  | 80       |          | 1        |
        | Silberbarren |          |          |          |
        | Zunder       |          |          |          |

    Scenario: After a failed reading the page "Schwellen" offers the items of the older stock the stock page shows
      Given Boreas's account has the role "trader"
      And the daily collection ran at 04.01.2026 05:00 and could not read the guild's stock
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      When the member opens the page "Schwellen"
      Then the page "Schwellen" offers exactly:
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          |          |
        | Kristall    |          |          |          |
        | Kurzschwert | 100      | +1       |          |
        | Kurzschwert | 80       |          |          |

  Rule: Only a trader and the admin see the page "Schwellen", set thresholds and choose what the stock page shows, and the service refuses a member even past the page

    Scenario: A login to an account with the role "member" that opens the page "Schwellen" is told it is reserved and is offered no item and no threshold
      Given Aurora's account has the role "member"
      And a member has logged in as "Aurora" with the password "Sommer-2026!"
      When the member opens the page "Schwellen"
      Then the page says "Diese Seite ist den Händlern und dem Admin vorbehalten."
      And the page offers no item and no threshold

    Scenario Outline: A login to an account with the role "member" that <does>, skipping the page, is refused
      No threshold is set here; the service refuses the request for its role before it looks at what
      it asks.

      Given Aurora's account has the role "member"
      And a client has logged in as "Aurora" with the password "Sommer-2026!"
      When the client <request> with its login, skipping the page
      Then the operator finds the request refused for lacking the trader's or the admin's role

      Examples:
        | does                                    | request                                 |
        | sets a threshold on an item without one | sets the threshold of "Kristall" to 100 |
        | removes a threshold                     | removes the threshold of "Eisenbarren"  |
        | asks for the thresholds                 | asks for the guild's restock thresholds |

      Examples: the choice of what the stock page shows ("What the stock page shows")
        | does                             | request                              |
        | puts an item on the stock page   | puts "Eisenbarren" on the stock page |
        | takes an item off the stock page | takes "Kristall" off the stock page  |

  Rule: A threshold is a whole number from 1 to 1.000.000 for an item the page "Schwellen" offers

    Scenario Outline: The page "Schwellen" <outcome> "<entry>" as the threshold of "Eisenbarren"
      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      When the member saves "<entry>" as the threshold of "Eisenbarren" on the page "Schwellen"
      Then <result>
      And the page "Schwellen" shows "<kept>" as the threshold of "Eisenbarren"

      Examples:
        | entry     | outcome | result                                                                 | kept      |
        | 1.000.000 | takes   | the page shows no refusal                                              | 1.000.000 |
        | 1000000   | takes   | the page shows no refusal                                              | 1.000.000 |
        | 1.500     | takes   | the page shows no refusal                                              | 1.500     |
        | 1         | takes   | the page shows no refusal                                              | 1         |
        | 0         | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |
        | -5        | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |
        | +5        | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |
        | 2,5       | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |
        | viel      | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |
        | 1.000.001 | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |
        | 1.5       | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |
        | 10.00     | refuses | the page says "Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000." | 600       |

    Scenario Outline: A threshold <what>, sent by a trader's client skipping the page, is refused <reason>
      The service's interface writes numbers as programs do, so "2.5" is two and a half.

      Given Boreas's account has the role "trader"
      And a client has logged in as "Boreas" with the password "Winter-2026!"
      When the client sets <threshold> with its login, skipping the page
      Then the operator finds the request refused <reason>

      Examples:
        | what                                            | threshold                                           | reason                                                 |
        | of 0                                            | the threshold of "Eisenbarren" to 0                 | as no whole number from 1 to 1.000.000                 |
        | of 1000001                                      | the threshold of "Eisenbarren" to 1000001           | as no whole number from 1 to 1.000.000                 |
        | with a fraction                                 | the threshold of "Eisenbarren" to 2.5               | as no whole number from 1 to 1.000.000                 |
        | that is no number                               | the threshold of "Eisenbarren" to the text "viel"   | as no whole number from 1 to 1.000.000                 |
        | of an item the page does not offer              | the threshold of "Unobtainium" to 100               | for naming an item the page "Schwellen" does not offer |
        | of a quality of an item the page does not offer | the threshold of "Kurzschwert" of quality 90 to 100 | for naming an item the page "Schwellen" does not offer |
        | that is no threshold at all                     | something that is no threshold at all               | as unreadable                                          |

  Rule: A threshold the service refuses leaves the thresholds as they were

    Scenario Outline: A threshold <how>, skipping the page, leaves the thresholds as they were
      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      And a client logged in as "<name>" with the password "<password>" has asked with its login to <asked>
      When the operator asks for the guild's restock thresholds with the admin key
      Then the operator finds them holding exactly "Eisenbarren", no quality, no variant, at 600

      Examples:
        | how                                                      | name   | password     | asked                                     |
        | changed by a member's login                              | Aurora | Sommer-2026! | set the threshold of "Eisenbarren" to 100 |
        | set on an item without one by a member's login           | Aurora | Sommer-2026! | set the threshold of "Kristall" to 100    |
        | removed by a member's login                              | Aurora | Sommer-2026! | remove the threshold of "Eisenbarren"     |
        | of 0 from a trader's login                               | Boreas | Winter-2026! | set the threshold of "Eisenbarren" to 0   |
        | of an item the page does not offer from a trader's login | Boreas | Winter-2026! | set the threshold of "Unobtainium" to 100 |
