Feature: A stock reading that fails
  A reading of the guild's stock is kept whole or not at all, so every kept reading counts as a
  complete inventory. When the game cannot be reached, does not serve a storage's stock or the
  Gildenkasse, serves fewer rows of a storage's stock than its pages announce, or serves a page or a
  row that cannot be read, the service keeps no reading of that collection and names the failure in
  its log, a row that cannot be read with its text. A reading whose categories do not fit its rows is
  dropped too. The protocols and their recompute come before the stock, and a failed reading leaves them as they would be without it: the service stays up ("The
  service's health check: its verdict"), and the movements the collection collected stay in the
  ledgers ("Collecting the guild protocols from the game"). The scrape the admin page dates ("Letzter
  Scrape") is the read of the game's protocols and the storing of their new movements. The admin page and the health report date a failed
  reading of the stock as a failure of its own ("Letzter Fehler beim Lagerbestand" on the admin page),
  beside the scrape failure and the recompute failure, leave the dates of the scrape and the recompute
  as they are, and list no finding for it; after a failed reading they report a failure, and it stays
  dated after a later successful reading ("The admin page: how the collections are going"). What a
  reading keeps is in "Reading the guild's stock with every collection"; as there, the operator asks
  with the admin key and the scenarios give every time as German wall-clock time.

  Rule: A stock that cannot be read whole is not kept, and an earlier reading stays the newest

    Scenario Outline: When <failure>, the newest stock stays the earlier one and the log names the failed reading of <part>
      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the game's Gildenlager holds:
        | Gegenstand | Qualität | Variante | Menge |
        | Kristall   |          |          | 250   |
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00
      And <failure>
      And the daily collection ran at 03.01.2026 05:00
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at 02.01.2026 05:00 with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager       | Gegenstand  | Qualität | Variante | Menge |
        | Stadtlager  | Eisenbarren |          |          | 12    |
        | Gildenlager | Kristall    |          |          | 250   |
      And the operator finds the moments of the guild's stock readings, asked for with the admin key, to be "02.01.2026 05:00"
      And the operator finds the failed reading of <part> at 03.01.2026 05:00 named in the service's log

      Examples:
        | failure                                                                             | part                                          |
        | the game cannot be reached                                                          | the stock                                     |
        | the game does not serve the Stadtlager's stock                                      | the Stadtlager                                |
        | the game serves fewer rows of the Stadtlager's stock than its pages announce        | the Stadtlager                                |
        | the game serves a stock page of the Stadtlager that cannot be read                  | the Stadtlager                                |
        | the game does not serve the Gildenlager's stock                                     | the Gildenlager                               |
        | the game serves fewer rows of the Gildenlager's stock than its pages announce       | the Gildenlager                               |
        | the game's Gildenlager serves the row "abc Kristall", whose quantity is no number   | the Gildenlager with the row "abc Kristall"   |
        | the game's Stadtlager serves the row "abc Eisenbarren", whose quantity is no number | the Stadtlager with the row "abc Eisenbarren" |
        | the game does not serve the Gildenkasse                                             | the Gildenkasse                               |
        | the Gildenkasse's balance cannot be read                                            | the Gildenkasse                               |

      Examples: the game's categories do not fit the storage's rows ("Reading the guild's stock with every collection")
        Above a storage's rows the game counts them per category, and most rows name their item's
        kind themselves, such as "Edelstein" for an item under "Edelsteine".

        | failure                                                                                    | part            |
        | the game counts more rows under the Stadtlager's categories than its pages announce        | the Stadtlager  |
        | the game counts fewer rows under the Stadtlager's categories than its pages announce       | the Stadtlager  |
        | the game counts a row of the Stadtlager under another category than the kind the row names | the Stadtlager  |
        | the game counts fewer rows under the Gildenlager's categories than its pages announce      | the Gildenlager |

  Rule: The admin page and the health report date a failed reading as a failure of its own

    Scenario Outline: A collection whose stock could not be read is dated on <surface> as a failed reading of the stock, its read of the protocols and its recompute as successful
      Given the daily collection ran at 02.01.2026 05:00
      And the game serves a stock page of the Stadtlager that cannot be read
      And the daily collection ran at 03.01.2026 05:00
      When <reading>
      Then <surface> dates the last failed reading of the guild's stock at 03.01.2026 05:00
      And <surface> dates the last successful scrape and the last successful recompute at 03.01.2026 05:00
      And <surface> names no finding

      Examples:
        | surface           | reading                                      |
        | the admin page    | the admin opens the admin page               |
        | the health report | the operator asks the service for its health |

  Rule: A failed reading is dated at the moment it failed, not when its collection or the reading started

    Scenario Outline: <surface> dates a failed reading at the moment it failed, after the protocols and the reading's own minutes
      Given the daily collection ran at 02.01.2026 05:00
      And the game serves a stock page of the Stadtlager that cannot be read
      And the daily collection ran at 03.01.2026 05:00, its protocols and their recompute taking 2 minutes and its reading of the stock 3 minutes
      When <reading>
      Then <surface> dates the last failed reading of the guild's stock at 03.01.2026 05:05

      Examples:
        | surface           | reading                                      |
        | the admin page    | the admin opens the admin page               |
        | the health report | the operator asks the service for its health |

      Examples: the stock page, which dates it in "Der Bestand konnte am 03.01.2026 05:05 nicht gelesen werden." ("The guild's stock page")
        The game's "stock page of the Stadtlager" is a page of the game's own storage list; "the stock
        page" the member opens is the dashboard's page "Bestand".

        | surface        | reading                       |
        | the stock page | a member opens the stock page |
