@wip
Feature: The admin page: the last collections
  Under "Letzte Sammlungen" the admin page lists the last 14 collections, daily or started on the
  admin page ("Starting a collection on the admin page"), the newest first. Each row gives the
  moment the collection started ("Beginn"), whether it was the daily one or started by hand
  ("Art"), how long it took ("Dauer"), how it ended ("Ausgang"), and how many movements it added to
  the guild bank ledger ("Neu in der Bank") and to the guild storage ledger ("Neu im Lager").
  "Dauer" runs from the start to the end of the reading of the guild's stock, in completed minutes:
  1 minute and 59 seconds read "1 min", anything shorter than a minute "unter 1 min". A movement is
  a row of a member's ledger, whatever its quantity: a deposit of 5 "Eisenbarren" and 1 "Kristall"
  adds two.

  A collection whose protocols were read and stored and whose figures were recomputed has succeeded
  ("gelungen"). It has succeeded too when the guild's stock could not be read, which the outcome names
  ("A stock reading that fails"), and when a single member's figures could not be refreshed ("The
  admin page: what the last recompute found") or an account could not be created, which the outcome
  does not name. One whose protocols could not be read, whose new movements could not be stored or
  whose figures could not be recomputed has failed ("gescheitert"), and the outcome names every step
  that failed, in the order the steps run; what exactly went wrong is in the service's log. A
  collection that has not ended is "läuft", whatever step has failed so far, its duration and what it
  added still empty, even once it has stored its movements. One cut off because the service stopped is
  "abgebrochen", names no failed step either and has not succeeded; its duration stays empty, and so
  does what it added unless it had stored its movements before. An empty cell is one the page leaves
  empty.

  The service keeps every collection for good, a restart loses none, and the page shows the newest 14.
  Collections from before the service kept them are not listed, and neither is one the service could
  not save in its list, whose movements stay in the ledgers all the same ("Collecting the guild
  protocols from the game"). The page shows the list as it stands when the admin opens it, and after
  it answers a start the admin asked for on it, accepted or refused. When the read of the protocols and
  the recompute last succeeded or failed, and when the reading of the stock last failed, is in "The
  admin page: how the collections are going". Who may open the page is in "Accounts for the members,
  and the admin".

  In these scenarios a collection a step says starts or falls due runs until a step says it has
  finished; any other takes no time unless a scenario says otherwise. A step of a collection whose
  time a scenario does not name, such as the recompute, takes none. The game's storages and its
  protocols hold nothing a scenario does not name.

  Rule: The page lists each collection with its start, its kind, its duration and what it added, the newest first

    Scenario: Two collections are listed, the newest first, each with the movements it added itself
      The second collection reads Aurora's deposit of gold and her two goods of 01.01. once more, which
      the first has stored, and adds only Boreas's one. Her 5 "Eisenbarren" are one movement, as in her
      storage ledger.

      Given the game's bank protocol shows:
        """
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the game's storage protocol shows:
        """
        01.01.2026 12:00 Aurora Einlagerung
        5 Eisenbarren
        1 Kristall
        """
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's storage protocol shows:
        """
        02.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        01.01.2026 12:00 Aurora Einlagerung
        5 Eisenbarren
        1 Kristall
        """
      And the daily collection ran at 03.01.2026 05:00
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art     | Dauer       | Ausgang  | Neu in der Bank | Neu im Lager |
        | 03.01.2026 05:00 | täglich | unter 1 min | gelungen | 0               | 1            |
        | 02.01.2026 05:00 | täglich | unter 1 min | gelungen | 1               | 2            |

    Scenario Outline: A collection <which> is listed as "<Art>" with a duration of "<Dauer>"
      Given the admin has logged in as "admin" with the admin key the service's log names
      And <collection>
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn   | Art   | Dauer   | Ausgang  | Neu in der Bank | Neu im Lager |
        | <Beginn> | <Art> | <Dauer> | gelungen | 0               | 0            |

      Examples:
        | which                                                            | collection                                                                                                                              | Beginn           | Art      | Dauer       |
        | that spent 2 minutes on the protocols and 3 on the guild's stock | the daily collection ran at 02.01.2026 05:00, its protocols and their recompute taking 2 minutes and its reading of the stock 3 minutes | 02.01.2026 05:00 | täglich  | 5 min       |
        | started on the admin page that took 59 seconds                   | the admin started a collection on the admin page at 02.01.2026 13:00 and it finished 59 seconds later                                   | 02.01.2026 13:00 | von Hand | unter 1 min |
        | started on the admin page that took exactly 1 minute             | the admin started a collection on the admin page at 02.01.2026 13:00 and it finished 1 minute later                                      | 02.01.2026 13:00 | von Hand | 1 min       |
        | started on the admin page that took 1 minute and 59 seconds      | the admin started a collection on the admin page at 02.01.2026 13:00 and it finished 1 minute and 59 seconds later                       | 02.01.2026 13:00 | von Hand | 1 min       |
        | started on the admin page that took longer than an hour          | the admin started a collection on the admin page at 02.01.2026 13:00 and it finished 80 minutes later                                   | 02.01.2026 13:00 | von Hand | 80 min      |

    Scenario: Of 15 collections the page lists the newest 14
      Given the daily collection ran at 05:00 on each of the 15 days from 02.01.2026 to 16.01.2026
      When the admin opens the admin page
      Then the admin page lists exactly 14 collections, one a day, from 16.01.2026 05:00 down to 03.01.2026 05:00

    Scenario: Before the first collection the page says that none has been recorded
      Given no collection has ever run
      When the admin opens the admin page
      Then the admin page reads "Letzte Sammlungen: noch keine Sammlung aufgezeichnet"

    Scenario: A collection the service could not save in its list is not listed
      Given the daily collection ran at 02.01.2026 05:00
      And the service cannot save its list of the last collections
      And the daily collection ran at 03.01.2026 05:00
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art     | Dauer       | Ausgang  | Neu in der Bank | Neu im Lager |
        | 02.01.2026 05:00 | täglich | unter 1 min | gelungen | 0               | 0            |

  Rule: The outcome names every step of a collection that failed

    Scenario Outline: When <trouble>, the collection is listed as "<Ausgang>"
      Given the game's bank protocol shows:
        """
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the game's storage protocol shows:
        """
        01.01.2026 12:00 Aurora Einlagerung
        1 Eisenbarren
        """
      And <trouble>
      And the daily collection ran at 02.01.2026 05:00, its protocols taking 2 minutes and its reading of the stock 3 minutes
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art     | Dauer | Ausgang   | Neu in der Bank | Neu im Lager |
        | 02.01.2026 05:00 | täglich | 5 min | <Ausgang> | <Bank>          | <Lager>      |

      Examples: the collection failed
        | trouble                                                                                                                                           | Ausgang                                                                                    | Bank | Lager |
        | the game's protocols cannot be read                                                                                                               | gescheitert: Protokolle nicht gelesen                                                      | 0    | 0     |
        | the guild bank ledger cannot be saved                                                                                                             | gescheitert: Vorgänge nicht gespeichert                                                    | 0    | 0     |
        | the guild storage ledger cannot be saved                                                                                                          | gescheitert: Vorgänge nicht gespeichert                                                    | 0    | 0     |
        | the guild's figures cannot be saved                                                                                                               | gescheitert: Zahlen nicht neu berechnet                                                    | 1    | 1     |
        | the game cannot be reached                                                                                                                        | gescheitert: Protokolle nicht gelesen, Bestand nicht gelesen                               | 0    | 0     |
        | the game cannot be reached and the guild's figures cannot be saved                                                                                | gescheitert: Protokolle nicht gelesen, Zahlen nicht neu berechnet, Bestand nicht gelesen   | 0    | 0     |
        | the guild bank ledger cannot be saved, the guild's figures cannot be saved and the game serves a stock page of the Stadtlager that cannot be read | gescheitert: Vorgänge nicht gespeichert, Zahlen nicht neu berechnet, Bestand nicht gelesen | 0    | 0     |

      Examples: the collection succeeded all the same
        | trouble                                                            | Ausgang                         | Bank | Lager |
        | the game serves a stock page of the Stadtlager that cannot be read | gelungen, Bestand nicht gelesen | 1    | 1     |
        | Aurora's stored movements cannot be read                           | gelungen                        | 1    | 1     |

  Rule: The list outlasts a restart of the service

    Scenario: After a restart the page lists the collections from before it, a failed one with its cause
      Given the game's bank protocol shows:
        """
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the daily collection ran at 02.01.2026 05:00
      And the game cannot be reached
      And the daily collection ran at 03.01.2026 05:00, its protocols taking 2 minutes and its reading of the stock 3 minutes
      And the service has been restarted since
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art     | Dauer       | Ausgang                                                      | Neu in der Bank | Neu im Lager |
        | 03.01.2026 05:00 | täglich | 5 min       | gescheitert: Protokolle nicht gelesen, Bestand nicht gelesen | 0               | 0            |
        | 02.01.2026 05:00 | täglich | unter 1 min | gelungen                                                     | 1               | 0            |

    Scenario: Figures recomputed before the service kept its collections show their date, while the page lists no collection and dates no run
      Given the guild's figures were recomputed at 02.01.2026 05:00, before the service kept its collections
      And the service has been restarted since
      When the admin opens the admin page
      Then the admin page reads:
        | Stand: 02.01.2026 05:00                                 |
        | Letzter Scrape: noch kein Scrape gelaufen               |
        | Letzte Neuberechnung: noch keine Neuberechnung gelaufen |
        | Letzte Sammlungen: noch keine Sammlung aufgezeichnet    |

    Scenario Outline: <Which> the service's restart cut off while it was <doing> is listed as "abgebrochen"
      Given the game's bank protocol shows:
        """
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the game's storage protocol shows:
        """
        01.01.2026 12:00 Aurora Einlagerung
        1 Eisenbarren
        """
      And the admin has logged in as "admin" with the admin key the service's log names
      And the service was restarted while <collection> was <doing>
      And the admin has logged in as "admin" with the admin key the service's log names since the restart
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn   | Art   | Dauer | Ausgang     | Neu in der Bank | Neu im Lager |
        | <Beginn> | <Art> |       | abgebrochen | <Bank>          | <Lager>      |

      Examples:
        | Which                        | collection                                                               | doing                           | Beginn           | Art      | Bank | Lager |
        | A daily collection           | the daily collection of 02.01.2026 05:00                                 | reading the game's protocols    | 02.01.2026 05:00 | täglich  |      |       |
        | A collection started by hand | a collection the admin had started on the admin page at 02.01.2026 13:00 | reading the game's protocols    | 02.01.2026 13:00 | von Hand |      |       |
        | A collection started by hand | a collection the admin had started on the admin page at 02.01.2026 13:00 | recomputing the guild's figures | 02.01.2026 13:00 | von Hand | 1    | 1     |
        | A collection started by hand | a collection the admin had started on the admin page at 02.01.2026 13:00 | reading the guild's stock       | 02.01.2026 13:00 | von Hand | 1    | 1     |

    Scenario Outline: A collection a restart cut off after <failure> is listed as "abgebrochen" and names no failed step
      Given the game's bank protocol shows:
        """
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the game's storage protocol shows:
        """
        01.01.2026 12:00 Aurora Einlagerung
        1 Eisenbarren
        """
      And <trouble>
      And the admin has logged in as "admin" with the admin key the service's log names
      And the service was restarted while a collection the admin had started on the admin page at 02.01.2026 13:00 was reading the guild's stock
      And the admin has logged in as "admin" with the admin key the service's log names since the restart
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art      | Dauer | Ausgang     | Neu in der Bank | Neu im Lager |
        | 02.01.2026 13:00 | von Hand |       | abgebrochen | <Bank>          | <Lager>      |

      Examples:
        | failure                         | trouble                               | Bank | Lager |
        | a failed read of the protocols  | the game's protocols cannot be read   |      |       |
        | a failed store of the movements | the guild bank ledger cannot be saved |      |       |
        | a failed recompute              | the guild's figures cannot be saved   | 1    | 1     |

    Scenario: A collection a restart cut off is listed as "abgebrochen" while the next one runs
      Given the service was restarted while the daily collection of 02.01.2026 05:00 was reading the game's protocols
      And the admin has logged in as "admin" with the admin key the service's log names since the restart
      When the admin starts a collection on the admin page at 02.01.2026 13:00
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art      | Dauer | Ausgang     | Neu in der Bank | Neu im Lager |
        | 02.01.2026 13:00 | von Hand |       | läuft       |                 |              |
        | 02.01.2026 05:00 | täglich  |       | abgebrochen |                 |              |

  Rule: A running collection is listed, and a start that was skipped or refused is not

    Scenario Outline: While <which> runs, the page lists it as "läuft"
      Boreas's item of 02.01. is new to the running collection; in the last row it has stored it already.

      Given the daily collection ran at 02.01.2026 05:00
      And after that collection the game's storage protocol shows:
        """
        02.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And the admin has logged in as "admin" with the admin key the service's log names
      When <starting>
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art     | Dauer       | Ausgang  | Neu in der Bank | Neu im Lager |
        | <Beginn>         | <Art>   |             | läuft    |                 |              |
        | 02.01.2026 05:00 | täglich | unter 1 min | gelungen | 0               | 0            |

      Examples:
        | which                                               | starting                                                                                                                    | Beginn           | Art      |
        | a collection started on the admin page              | the admin starts a collection on the admin page at 02.01.2026 13:00                                                         | 02.01.2026 13:00 | von Hand |
        | the daily collection                                | the daily collection falls due at 03.01.2026 05:00 and the admin opens the admin page while it runs                         | 03.01.2026 05:00 | täglich  |
        | the daily collection, its movements already stored, | the daily collection falls due at 03.01.2026 05:00 and the admin opens the admin page while it is reading the guild's stock | 03.01.2026 05:00 | täglich  |

    Scenario: A running collection whose protocols could not be read is listed as "läuft" and names no failed step yet
      Given the admin has logged in as "admin" with the admin key the service's log names
      And the game's protocols cannot be read
      When the daily collection falls due at 02.01.2026 05:00 and the admin opens the admin page while it is reading the guild's stock
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art     | Dauer | Ausgang | Neu in der Bank | Neu im Lager |
        | 02.01.2026 05:00 | täglich |       | läuft   |                 |              |

    Scenario: A start refused because another collection runs brings the list on the page up to date
      The page was opened before any collection had run, so its list was empty until the refusal.

      Given the admin has logged in as "admin" with the admin key the service's log names
      And the admin has opened the admin page at 02.01.2026 12:00, which offers "Jetzt sammeln"
      And the admin has started a collection on the admin page at 02.01.2026 13:00 on another browser
      When the admin starts a collection on the page opened before, while that collection runs
      Then the admin page lists exactly these collections, in this order:
        | Beginn           | Art      | Dauer | Ausgang | Neu in der Bank | Neu im Lager |
        | 02.01.2026 13:00 | von Hand |       | läuft   |                 |              |

    Scenario Outline: <start> is not listed
      Given the admin has logged in as "admin" with the admin key the service's log names
      And <started>
      When the admin opens the admin page
      Then the admin page lists exactly these collections, in this order:
        | Beginn   | Art   | Dauer   | Ausgang  | Neu in der Bank | Neu im Lager |
        | <Beginn> | <Art> | <Dauer> | gelungen | 0               | 0            |

      Examples:
        | start                                                  | started                                                                                                                                                                                                  | Beginn           | Art      | Dauer       |
        | A daily collection skipped because another was running | the admin started a collection on the admin page at 03.01.2026 04:30, the daily collection fell due at 03.01.2026 05:00 while it was running and was skipped, and it finished 50 minutes after its start | 03.01.2026 04:30 | von Hand | 50 min      |
        | A start by hand refused because another was running    | the admin started a collection on the admin page at 02.01.2026 13:00, a start by hand was refused while it was running, and it finished 50 minutes after its start                                       | 02.01.2026 13:00 | von Hand | 50 min      |
        | A start by hand refused for coming within the hour     | the daily collection ran at 02.01.2026 05:00, and a start by hand was refused 30 minutes after it for coming within the hour                                                                             | 02.01.2026 05:00 | täglich  | unter 1 min |
