Feature: The admin page: how the collections are going
  The admin page tells the admin how the collections, daily or started on the admin page, are going:
  the date of the figures on show ("Stand"), when the game's protocols were last read and their new
  movements stored ("Letzter Scrape") and the
  figures last recomputed ("Letzte Neuberechnung"), and when either last failed, and when the
  reading of the guild's stock last failed ("Letzter Fehler beim Lagerbestand", "A stock reading
  that fails"). The health report gives the operator the same dates, so the scenarios dating the
  runs speak for both. What the last
  recompute found is in "The admin page: what the last recompute found". The page states facts;
  judging the service healthy or not is the health check's job. The run outcomes are kept only while
  the service runs; the figures' date is stored with the figures. All times are German wall-clock
  time, as the game shows them; the health report writes them in UTC, as "The service's health
  check: its verdict" explains. Who may open the page is in "Accounts for the members, and the
  admin". The operator asks for the health report with the admin key, as "The service's health
  check: its verdict" says.

  Rule: The page dates the figures on show with the last recompute that succeeded

    Scenario: Before the first collection the page says that nothing has run yet
      Given no collection has ever run
      When the admin opens the admin page
      Then the admin page reads:
        | Stand: noch kein Abgleich gelaufen                      |
        | Letzter Scrape: noch kein Scrape gelaufen               |
        | Letzte Neuberechnung: noch keine Neuberechnung gelaufen |
      And the admin page reports no failure
      And the admin page names no finding

    Scenario Outline: The figures' date follows the recompute, not the read of the game
      Given the daily collection ran at 02.01.2026 05:00
      And <trouble>
      And the daily collection ran at 03.01.2026 05:00
      When the admin opens the admin page
      Then the admin page reads "Stand: <Stand>"

      Examples:
        | trouble                             | Stand            |
        | the game cannot be reached          | 03.01.2026 05:00 |
        | the guild's figures cannot be saved | 02.01.2026 05:00 |

    Scenario: A recompute that fails on the service's very first run leaves the page without figures
      Given no collection has ever run
      And the guild's figures cannot be saved
      And the daily collection ran at 02.01.2026 05:00
      When the admin opens the admin page
      Then the admin page reads "Stand: noch kein Abgleich gelaufen"

    Scenario: After a restart the page knows the figures' date but not yet the run outcomes
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Unobtainium | 100      | Einlagerung |
      And the daily collection ran at 02.01.2026 05:00
      And the service has been restarted since
      When the admin opens the admin page
      Then the admin page reads:
        | Stand: 02.01.2026 05:00                                 |
        | Letzter Scrape: noch kein Scrape gelaufen               |
        | Letzte Neuberechnung: noch keine Neuberechnung gelaufen |
      And the admin page lists no unknown item

  Rule: The admin page and the health report date each step of a collection, daily or started on the admin page
    The health check's verdict on the same runs is in "The service's health check: its verdict".

    Scenario Outline: After a successful <which>, <surface> dates the read of the game and the recompute at that collection
      Given <collection>
      When <reading>
      Then <surface> dates the last successful scrape and the last successful recompute at <moment>
      And <surface> reports no failure

      Examples:
        | which            | collection                                   | moment           | surface           | reading                                      |
        | daily collection | the daily collection ran at 02.01.2026 05:00 | 02.01.2026 05:00 | the admin page    | the admin opens the admin page               |
        | daily collection | the daily collection ran at 02.01.2026 05:00 | 02.01.2026 05:00 | the health report | the operator asks the service for its health |

      Examples:
        | which                                | collection                                                                                            | moment           | surface           | reading                                      |
        | collection started on the admin page | the admin started a collection on the admin page at 02.01.2026 13:00 and that collection has finished | 02.01.2026 13:00 | the admin page    | the admin opens the admin page               |
        | collection started on the admin page | the admin started a collection on the admin page at 02.01.2026 13:00 and that collection has finished | 02.01.2026 13:00 | the health report | the operator asks the service for its health |

      @wip
      Examples: a collection the service cannot keep in its list ("The admin page: the last collections")
        | which                                                   | collection                                                                                                | moment           | surface           | reading                                      |
        | daily collection the service could not save in its list | the service cannot save its list of the last collections and the daily collection ran at 02.01.2026 05:00 | 02.01.2026 05:00 | the admin page    | the admin opens the admin page               |
        | daily collection the service could not save in its list | the service cannot save its list of the last collections and the daily collection ran at 02.01.2026 05:00 | 02.01.2026 05:00 | the health report | the operator asks the service for its health |

    Scenario Outline: A collection that <trouble> is dated as a scrape failure on <surface>, and the figures are still recomputed
      Given the daily collection ran at 02.01.2026 05:00
      And <state>
      And the daily collection ran at 03.01.2026 05:00
      When <reading>
      Then <surface> dates the last successful scrape at 02.01.2026 05:00
      And <surface> dates the last successful recompute at 03.01.2026 05:00
      And <surface> dates the last scrape failure at 03.01.2026 05:00

      Examples:
        | trouble                  | state                      | surface           | reading                                      |
        | could not reach the game | the game cannot be reached | the admin page    | the admin opens the admin page               |
        | could not reach the game | the game cannot be reached | the health report | the operator asks the service for its health |

      Examples: a collection whose new storage movements cannot be saved
        | trouble                                                | state                                                                                         | surface           | reading                                      |
        | could not save the new movements of the storage ledger | the game's storage protocol shows a new movement and the guild storage ledger cannot be saved | the admin page    | the admin opens the admin page               |
        | could not save the new movements of the storage ledger | the game's storage protocol shows a new movement and the guild storage ledger cannot be saved | the health report | the operator asks the service for its health |

    Scenario Outline: A recompute that failed as a whole is dated on <surface>, and the last successful recompute stays the run before
      Given the daily collection ran at 02.01.2026 05:00
      And the guild's figures cannot be saved
      And the daily collection ran at 03.01.2026 05:00
      When <reading>
      Then <surface> dates the last successful scrape at 03.01.2026 05:00
      And <surface> dates the last successful recompute at 02.01.2026 05:00
      And <surface> dates the last recompute failure at 03.01.2026 05:00

      Examples:
        | surface           | reading                                      |
        | the admin page    | the admin opens the admin page               |
        | the health report | the operator asks the service for its health |

    Scenario Outline: A recompute that fails on the service's very first run is dated on <surface> while no recompute has succeeded
      Given no collection has ever run
      And the guild's figures cannot be saved
      And the daily collection ran at 02.01.2026 05:00
      When <reading>
      Then <surface> dates the last successful scrape at 02.01.2026 05:00
      And <surface> dates no successful recompute
      And <surface> dates the last recompute failure at 02.01.2026 05:00

      Examples:
        | surface           | reading                                      |
        | the admin page    | the admin opens the admin page               |
        | the health report | the operator asks the service for its health |

    Scenario Outline: A <failure> stays dated on <surface> after the next successful collection
      Given the daily collection ran at 02.01.2026 05:00
      And <trouble>
      And the daily collection ran at 03.01.2026 05:00
      And <recovery>
      And the daily collection ran at 04.01.2026 05:00
      When <reading>
      Then <surface> dates the last successful scrape and the last successful recompute at 04.01.2026 05:00
      And <surface> dates the last <failure> at 03.01.2026 05:00

      Examples:
        | failure           | trouble                             | recovery                               | surface           | reading                                      |
        | scrape failure    | the game cannot be reached          | the game can be reached again          | the admin page    | the admin opens the admin page               |
        | scrape failure    | the game cannot be reached          | the game can be reached again          | the health report | the operator asks the service for its health |
        | recompute failure | the guild's figures cannot be saved | the guild's figures can be saved again | the admin page    | the admin opens the admin page               |
        | recompute failure | the guild's figures cannot be saved | the guild's figures can be saved again | the health report | the operator asks the service for its health |

      Examples: a stock reading that fails ("A stock reading that fails")
        | failure                             | trouble                                                            | recovery                                     | surface           | reading                                      |
        | failed reading of the guild's stock | the game serves a stock page of the Stadtlager that cannot be read | the game serves the Stadtlager's stock again | the admin page    | the admin opens the admin page               |
        | failed reading of the guild's stock | the game serves a stock page of the Stadtlager that cannot be read | the game serves the Stadtlager's stock again | the health report | the operator asks the service for its health |

  @wip
  Rule: The dates of the runs outlast a restart, what the last recompute found does not
    The collections the service keeps carry these dates ("The admin page: the last collections"). A
    collection cut off because the service stopped has not succeeded as a whole; the steps it had
    finished before, or that had failed, keep their dates.

    Scenario: After a restart the page keeps the figures' date, reports no failure where none happened and lists no finding
      The price list does not know "Unobtainium", so before the restart the page named it as an
      unknown item.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Unobtainium | 100      | Einlagerung |
      And the daily collection ran at 02.01.2026 05:00
      And the service has been restarted since
      When the admin opens the admin page
      Then the admin page reads "Stand: 02.01.2026 05:00"
      And the admin page reports no failure
      And the admin page names no finding

    Scenario Outline: After a restart <surface> dates the last <failure> and the last successes at the moments their steps ended, here where <trouble>
      The read of the protocols ends at 05:02, the recompute takes no time and ends at 05:02 too, and
      the reading of the stock ends at 05:05.

      Given the daily collection ran at 02.01.2026 05:00
      And <trouble>
      And the daily collection ran at 03.01.2026 05:00, its protocols taking 2 minutes and its reading of the stock 3 minutes
      And the service has been restarted since
      When <reading>
      Then <surface> dates the last <failure> at <failed>
      And <surface> dates the last successful scrape at <scrape>
      And <surface> dates the last successful recompute at <recompute>

      Examples:
        | failure                             | trouble                                                                                       | failed           | scrape           | recompute        | surface           | reading                                      |
        | scrape failure                      | the game's protocols cannot be read                                                           | 03.01.2026 05:02 | 02.01.2026 05:00 | 03.01.2026 05:02 | the admin page    | the admin opens the admin page               |
        | scrape failure                      | the game's protocols cannot be read                                                           | 03.01.2026 05:02 | 02.01.2026 05:00 | 03.01.2026 05:02 | the health report | the operator asks the service for its health |
        | scrape failure                      | the game's storage protocol shows a new movement and the guild storage ledger cannot be saved | 03.01.2026 05:02 | 02.01.2026 05:00 | 03.01.2026 05:02 | the admin page    | the admin opens the admin page               |
        | scrape failure                      | the game's storage protocol shows a new movement and the guild storage ledger cannot be saved | 03.01.2026 05:02 | 02.01.2026 05:00 | 03.01.2026 05:02 | the health report | the operator asks the service for its health |
        | recompute failure                   | the guild's figures cannot be saved                                                           | 03.01.2026 05:02 | 03.01.2026 05:02 | 02.01.2026 05:00 | the admin page    | the admin opens the admin page               |
        | recompute failure                   | the guild's figures cannot be saved                                                           | 03.01.2026 05:02 | 03.01.2026 05:02 | 02.01.2026 05:00 | the health report | the operator asks the service for its health |
        | failed reading of the guild's stock | the game serves a stock page of the Stadtlager that cannot be read                            | 03.01.2026 05:05 | 03.01.2026 05:02 | 03.01.2026 05:02 | the admin page    | the admin opens the admin page               |
        | failed reading of the guild's stock | the game serves a stock page of the Stadtlager that cannot be read                            | 03.01.2026 05:05 | 03.01.2026 05:02 | 03.01.2026 05:02 | the health report | the operator asks the service for its health |

    Scenario Outline: After a restart <surface> dates only the steps a cut-off collection had finished, here one cut off while <doing>
      The steps the collection of 13:00 had finished took no time, so they ended at 13:00.

      Given the daily collection ran at 02.01.2026 05:00
      And the service was restarted while a collection the admin had started on the admin page at 02.01.2026 13:00 was <doing>
      When <reading>
      Then <surface> dates the last successful scrape at <scrape>
      And <surface> dates the last successful recompute at <recompute>
      And <surface> reports no failure

      Examples:
        | doing                           | scrape           | recompute        | surface           | reading                                      |
        | reading the game's protocols    | 02.01.2026 05:00 | 02.01.2026 05:00 | the admin page    | the admin opens the admin page               |
        | reading the game's protocols    | 02.01.2026 05:00 | 02.01.2026 05:00 | the health report | the operator asks the service for its health |
        | recomputing the guild's figures | 02.01.2026 13:00 | 02.01.2026 05:00 | the admin page    | the admin opens the admin page               |
        | recomputing the guild's figures | 02.01.2026 13:00 | 02.01.2026 05:00 | the health report | the operator asks the service for its health |
        | reading the guild's stock       | 02.01.2026 13:00 | 02.01.2026 13:00 | the admin page    | the admin opens the admin page               |
        | reading the guild's stock       | 02.01.2026 13:00 | 02.01.2026 13:00 | the health report | the operator asks the service for its health |

    Scenario Outline: After a restart <surface> dates the <failure> that a collection had before it was cut off while reading the guild's stock
      The steps before the reading of the stock took no time, so each ended or failed at 13:00.

      Given the daily collection ran at 02.01.2026 05:00
      And <trouble>
      And the service was restarted while a collection the admin had started on the admin page at 02.01.2026 13:00 was reading the guild's stock
      When <reading>
      Then <surface> dates the last <failure> at 02.01.2026 13:00
      And <surface> dates the last successful scrape at <scrape>
      And <surface> dates the last successful recompute at <recompute>

      Examples:
        | failure           | trouble                             | scrape           | recompute        | surface           | reading                                      |
        | scrape failure    | the game's protocols cannot be read | 02.01.2026 05:00 | 02.01.2026 13:00 | the admin page    | the admin opens the admin page               |
        | scrape failure    | the game's protocols cannot be read | 02.01.2026 05:00 | 02.01.2026 13:00 | the health report | the operator asks the service for its health |
        | recompute failure | the guild's figures cannot be saved | 02.01.2026 13:00 | 02.01.2026 05:00 | the admin page    | the admin opens the admin page               |
        | recompute failure | the guild's figures cannot be saved | 02.01.2026 13:00 | 02.01.2026 05:00 | the health report | the operator asks the service for its health |

    Scenario Outline: After a restart <surface> still dates a <outcome> older than every collection the admin page lists
      The admin page lists the last 14 collections; the 16 since 02.01. leave that of 02.01. off the list.
      The one of 18.01. runs after the restart.

      Given <before>
      And the daily collection ran at 02.01.2026 05:00
      And <since>
      And the daily collection ran at 05:00 on each of the 15 days from 03.01.2026 to 17.01.2026
      And the service has been restarted since
      And the daily collection ran at 18.01.2026 05:00
      When <reading>
      Then <surface> dates the last <outcome> at 02.01.2026 05:00

      Examples:
        | outcome                             | before                                                             | since                                        | surface           | reading                                      |
        | successful scrape                   | no collection has ever run                                         | the game cannot be reached                   | the admin page    | the admin opens the admin page               |
        | successful scrape                   | no collection has ever run                                         | the game cannot be reached                   | the health report | the operator asks the service for its health |
        | successful recompute                | no collection has ever run                                         | the guild's figures cannot be saved          | the admin page    | the admin opens the admin page               |
        | successful recompute                | no collection has ever run                                         | the guild's figures cannot be saved          | the health report | the operator asks the service for its health |
        | scrape failure                      | the game cannot be reached                                         | the game can be reached again                | the admin page    | the admin opens the admin page               |
        | scrape failure                      | the game cannot be reached                                         | the game can be reached again                | the health report | the operator asks the service for its health |
        | recompute failure                   | the guild's figures cannot be saved                                | the guild's figures can be saved again       | the admin page    | the admin opens the admin page               |
        | recompute failure                   | the guild's figures cannot be saved                                | the guild's figures can be saved again       | the health report | the operator asks the service for its health |
        | failed reading of the guild's stock | the game serves a stock page of the Stadtlager that cannot be read | the game serves the Stadtlager's stock again | the admin page    | the admin opens the admin page               |
        | failed reading of the guild's stock | the game serves a stock page of the Stadtlager that cannot be read | the game serves the Stadtlager's stock again | the health report | the operator asks the service for its health |
