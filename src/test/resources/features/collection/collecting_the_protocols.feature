Feature: Collecting the guild protocols from the game
  Once a day, and whenever the admin starts a collection on the admin page ("Starting a collection
  on the admin page"), the service signs in to the game, reads the guild bank's and the guild
  storage's transaction protocols, adds every movement it has not stored yet to the guild ledgers,
  and then recomputes every member's figures from their whole history. The game only shows the
  recent past, so the ledgers are the guild's lasting record. What a run stored shows in the
  members' ledgers on the dashboard: a ledger that "shows exactly" some movements holds these and no
  others, newest first; movements of the same minute may stand in either order. The bank ledger's
  "Vorgang" column is left out here; how it names a deposit is settled in "A member's bank and
  storage ledgers".

  Scenario: A collection run stores the movements the game's protocols show
    Given the game's bank protocol shows:
      """
      01.01.2026 12:00 Aurora Einzahlung
      100 Gold
      """
    And the game's storage protocol shows:
      """
      02.01.2026 12:00 Aurora Einlagerung
      1 Eisenbarren
      """
    And the daily collection ran at 03.01.2026 05:00
    When a member opens the bank ledger and the storage ledger of "Aurora"
    Then the bank ledger of "Aurora" shows exactly:
      | Zeitpunkt        | Avatar | Betrag |
      | 01.01.2026 12:00 | Aurora | 100    |
    And the storage ledger of "Aurora" shows exactly:
      | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
      | 02.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |

  Scenario: Protocols without an entry add nothing
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 100    | Einzahlung |
    And the game's protocols show no entry
    And the daily collection ran at 02.01.2026 05:00
    When a member opens the bank ledger and the storage ledger of "Aurora"
    Then the bank ledger of "Aurora" shows exactly:
      | Zeitpunkt        | Avatar | Betrag |
      | 01.01.2026 12:00 | Aurora | 100    |
    And the storage ledger of "Aurora" says "Für Aurora ist hier kein Vorgang gespeichert."

  Scenario Outline: Movements a run collected stay in the ledger when <trouble>
    Given the game's storage protocol shows:
      """
      01.01.2026 12:00 Aurora Einlagerung
      1 Eisenbarren
      """
    And <trouble>
    And the daily collection ran at 02.01.2026 05:00
    When a member opens the storage ledger of "Aurora"
    Then the storage ledger of "Aurora" shows exactly:
      | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
      | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |

    Examples:
      | trouble                             |
      | the guild's figures cannot be saved |

    Examples: a stock reading that fails ("A stock reading that fails")
      | trouble                                                            |
      | the game serves a stock page of the Stadtlager that cannot be read |

    @wip
    Examples: a collection the service cannot keep in its list ("The admin page: the last collections")
      | trouble                                                  |
      | the service cannot save its list of the last collections |

  Rule: A run stores the new movements of both guild ledgers or of neither
    A run whose bank or storage ledger cannot be saved adds nothing to either ledger; both stay as
    they were before the run, so the figures recomputed after it never count the new movements of one
    ledger without those of the other.

    Scenario Outline: A run whose guild <ledger> ledger cannot be saved stores the new movements of neither ledger
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 100    | Einzahlung |
      And the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |
      And the game's bank protocol shows:
        """
        02.01.2026 12:00 Aurora Einzahlung
        50 Gold
        """
      And the game's storage protocol shows:
        """
        02.01.2026 12:00 Aurora Einlagerung
        1 Eisenbarren
        """
      And the guild <ledger> ledger cannot be saved
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the bank ledger and the storage ledger of "Aurora"
      Then the bank ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Betrag |
        | 01.01.2026 12:00 | Aurora | 100    |
      And the storage ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |

      Examples:
        | ledger  |
        | storage |
        | bank    |

  Rule: Each movement the game shows is stored once, however often a run reads it

    Scenario: A movement already stored is not stored again
      Given the game's bank protocol shows:
        """
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the daily collection ran at 02.01.2026 05:00
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the bank ledger of "Aurora"
      Then the bank ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Betrag |
        | 01.01.2026 12:00 | Aurora | 100    |

    Scenario: Two identical movements in the same minute are both kept
      Given the game's bank protocol shows:
        """
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the daily collection ran at 02.01.2026 05:00
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the bank ledger of "Aurora"
      Then the bank ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Betrag |
        | 01.01.2026 12:00 | Aurora | 100    |
        | 01.01.2026 12:00 | Aurora | 100    |

    Scenario: A movement an earlier run missed is added while the game still shows it
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 02.01.2026 12:00 | Aurora | 50     | Einzahlung |
      And the game's bank protocol shows:
        """
        02.01.2026 12:00 Aurora Einzahlung
        50 Gold
        01.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the bank ledger of "Aurora"
      Then the bank ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Betrag |
        | 02.01.2026 12:00 | Aurora | 50     |
        | 01.01.2026 12:00 | Aurora | 100    |

    Scenario: Movements the game no longer shows stay in the ledger
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 500    | Einzahlung |
      And the game's bank protocol shows:
        """
        02.01.2026 12:00 Aurora Einzahlung
        100 Gold
        """
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the bank ledger of "Aurora"
      Then the bank ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Betrag |
        | 02.01.2026 12:00 | Aurora | 100    |
        | 01.01.2026 12:00 | Aurora | 500    |

  Rule: Every run recomputes the figures from the whole history

    Scenario Outline: <which> brings a movement made after the last collection into the figures
      Boreas's movement of 12:00 comes after the daily collection of 05:00 and reaches the figures
      only through a later collection.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |
      And the daily collection ran at 02.01.2026 05:00
      And the guild storage ledger also holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 02.01.2026 12:00 | Boreas | 1     | Eisenbarren | 100      | Einlagerung |
      And <collection>
      When a member opens the overview
      Then the overview lists "Aurora, Boreas"

      Examples:
        | which                                  | collection                                                                                            |
        | The next daily collection              | the daily collection ran at 03.01.2026 05:00                                                          |
        | A collection started on the admin page | the admin started a collection on the admin page at 02.01.2026 13:00 and that collection has finished |

    Scenario: A second run recomputes the figures instead of adding to them
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |
      And the daily collection ran at 02.01.2026 05:00
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the overview
      Then Aurora's "Einlagerung" is 72

    Scenario: When the game cannot be reached, the stored movements are still recomputed
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |
      And the game cannot be reached
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the overview and the storage ledger of "Aurora"
      Then Aurora's "Einlagerung" is 72
      And the storage ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |

  Rule: A blueprint movement stored under the name without " (Plan)" is a movement of its own once the game serves it with " (Plan)"
    For the rule that each movement the game shows is stored once, the name with " (Plan)" and the
    name without it are two movements. It counts twice while the game shows it and once when the
    game no longer shows it; both rows stay in the ledger. What the game shows is what the last read
    a run stored in the guild ledgers found: a run that cannot read the game, or cannot save what it
    read, leaves it as it was.

    Scenario: A blueprint movement stored under the name without " (Plan)" is stored again when the game serves it with " (Plan)", and both rows stay once the game no longer shows it
      Today a member's ledger shows a blueprint under the name of the item it makes, "Kristall-Schwert"
      for "Kristall-Schwert (Plan)", and a stored movement keeps its name. A name with " (Plan)" is a
      movement of its own. By the second collection the game's protocol has moved on: it shows
      Boreas's later deposit and no longer Aurora's withdrawal.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand       | Qualität | Vorgang  |
        | 01.01.2026 12:00 | Aurora | 1     | Kristall-Schwert | 100      | Entnahme |
      And the game's storage protocol shows:
        """
        01.01.2026 12:00 Aurora Entnahme
        1 Kristall-Schwert (Plan)
        """
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's storage protocol shows:
        """
        02.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the storage ledger of "Aurora"
      Then the storage ledger of "Aurora" shows exactly:
        | Zeitpunkt        | Avatar | Menge | Gegenstand              | Qualität | Vorgang  |
        | 01.01.2026 12:00 | Aurora | 1     | Kristall-Schwert (Plan) | 100      | Entnahme |
        | 01.01.2026 12:00 | Aurora | 1     | Kristall-Schwert        | 100      | Entnahme |

    Scenario Outline: A blueprint movement stored under both names counts <count> <while>
      In the second row the game's protocol has moved on: it shows Boreas's later deposit and no longer
      Aurora's withdrawal.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand              | Qualität | Vorgang  |
        | 01.01.2026 12:00 | Aurora | 1     | Kristall-Schwert (Plan) | 100      | Entnahme |
        | 01.01.2026 12:00 | Aurora | 1     | Kristall-Schwert        | 100      | Entnahme |
      And the game's storage protocol shows:
        """
        <headline>
        <line>
        """
      And the daily collection ran at <collected>
      When a member opens the overview
      Then Aurora's "Entnahme" is <withdrawal>

      Examples:
        | count | while                            | headline                            | line                      | collected        | withdrawal |
        | twice | while the game shows it          | 01.01.2026 12:00 Aurora Entnahme    | 1 Kristall-Schwert (Plan) | 02.01.2026 05:00 | 3.360      |
        | once  | when the game no longer shows it | 02.01.2026 12:00 Boreas Einlagerung | 1 Eisenbarren             | 03.01.2026 05:00 | 1.680      |

    Scenario Outline: A night whose <trouble> leaves a blueprint movement under both names counting twice
      The second night's protocol no longer shows Aurora's blueprint movement; it would count once had
      that night's read been stored.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand              | Qualität | Vorgang  |
        | 01.01.2026 12:00 | Aurora | 1     | Kristall-Schwert (Plan) | 100      | Entnahme |
        | 01.01.2026 12:00 | Aurora | 1     | Kristall-Schwert        | 100      | Entnahme |
      And the game's storage protocol shows:
        """
        01.01.2026 12:00 Aurora Entnahme
        1 Kristall-Schwert (Plan)
        """
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's storage protocol shows:
        """
        02.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And <state>
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the overview
      Then Aurora's "Entnahme" is 3.360

      Examples:
        | trouble                | state                      |
        | read of the game fails | the game cannot be reached |

      Examples: a read that cannot be saved to the storage ledger
        | trouble                                          | state                                    |
        | read cannot be saved to the guild storage ledger | the guild storage ledger cannot be saved |

    Scenario Outline: A blueprint's row under the name without " (Plan)" that no longer counts still names its item on <surface> where the price list does not know it
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand         | Qualität | Vorgang  |
        | 01.01.2026 12:00 | Aurora | 1     | Unobtainium (Plan) | 100      | Entnahme |
        | 01.01.2026 12:00 | Aurora | 1     | Unobtainium        | 100      | Entnahme |
      And the game's storage protocol shows:
        """
        02.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And the daily collection ran at 03.01.2026 05:00
      When <reading>
      Then <surface> lists the unknown items in this order: "Unobtainium", "Unobtainium (Plan)"

      Examples:
        | surface           | reading                                      |
        | the health report | the operator asks the service for its health |
        | the admin page    | the admin opens the admin page               |

  Rule: A real item moved beside its blueprint keeps its own count beside the blueprint, whatever the game shows
    Only a movement at or before the newest one stored when the first collection that serves the
    name with " (Plan)" starts is held to the name without it as its twin; a movement after it is a
    real item, counted for good.

    Scenario: A real item moved beside its blueprint after the first collection keeps its count once the game no longer shows the movement
      Given the game's storage protocol shows:
        """
        01.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's storage protocol shows:
        """
        02.01.2026 12:00 Aurora Entnahme
        1 Kristall-Schwert (Plan)
        1 Kristall-Schwert (100)
        """
      And the daily collection ran at 03.01.2026 05:00
      And after that collection the game's storage protocol shows:
        """
        03.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And the daily collection ran at 04.01.2026 05:00
      When a member opens the overview
      Then Aurora's "Entnahme" is 3.360

    Scenario: A real item moved beside its blueprint in the night before the first collection keeps its count once the game no longer shows the movement
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Boreas | 1     | Eisenbarren | 100      | Einlagerung |
      And the game's storage protocol shows:
        """
        02.01.2026 02:00 Aurora Entnahme
        1 Kristall-Schwert (Plan)
        1 Kristall-Schwert (100)
        01.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's storage protocol shows:
        """
        03.01.2026 12:00 Boreas Einlagerung
        1 Eisenbarren
        """
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the overview
      Then Aurora's "Entnahme" is 3.360
