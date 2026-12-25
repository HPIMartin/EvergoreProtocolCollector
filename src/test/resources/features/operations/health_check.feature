Feature: The service's health check: its verdict
  The operator asks the service for its health, through monitoring and the deploy script. The
  verdict follows the last recompute of the guild's figures: unknown before any recompute was
  attempted since the service started, up while the last one succeeded, down once it failed. A
  failed read of the game alone does not bring the service down, since the figures are still
  recomputed from the stored movements, and a failed reading of the guild's stock does not either
  ("A stock reading that fails"). The dates the report gives beside the verdict are in "The
  admin page: how the collections are going", and what it names is in "The health report: what
  the last recompute found". Those dates and findings are for a login with the admin's role: the
  operator asks with the admin key the service names in its log at every start, while without the
  admin's login (no login, a member's login, or one the service did not issue or that has ended) the
  health check names its verdict and nothing else. "A recompute failed" means the run's figures
  could not be saved, on the service's first run. The scenarios give every time as German wall-clock
  time, as the game shows it; the report itself writes it in UTC, so 02.01.2026 05:00 reads
  2026-01-02T04:00:00Z.

  Rule: The verdict follows the last recompute of the guild's figures

    Scenario Outline: Asked <how> after <state>, the service reports its health as "<verdict>"
      Given <state>
      When <asking>
      Then the service reports its health as "<verdict>"

      Examples:
        | how                | state                                        | asking                                                          | verdict |
        | with the admin key | no collection has ever run                   | the operator asks the service for its health with the admin key | UNKNOWN |
        | without a login    | no collection has ever run                   | the operator asks the service for its health without a login    | UNKNOWN |
        | with the admin key | the daily collection ran at 02.01.2026 05:00 | the operator asks the service for its health with the admin key | UP      |
        | without a login    | the daily collection ran at 02.01.2026 05:00 | the operator asks the service for its health without a login    | UP      |
        | with the admin key | a recompute failed at 02.01.2026 05:00       | the operator asks the service for its health with the admin key | DOWN    |
        | without a login    | a recompute failed at 02.01.2026 05:00       | the operator asks the service for its health without a login    | DOWN    |

    Scenario Outline: After a restart the health is unknown until the next recompute, even after a recompute that <outcome>
      Given <state>
      And the service has been restarted since
      When the operator asks the service for its health
      Then the service reports its health as "UNKNOWN"

      Examples:
        | outcome   | state                                        |
        | succeeded | the daily collection ran at 02.01.2026 05:00 |

      @wip
      Examples: a recompute that failed before the restart
        | outcome | state                                  |
        | failed  | a recompute failed at 02.01.2026 05:00 |

    @wip
    Scenario Outline: The first recompute after a restart gives the verdict, here one that <outcome>
      Given <before>
      And the service has been restarted since
      And <since>
      And the daily collection ran at 03.01.2026 05:00
      When the operator asks the service for its health
      Then the service reports its health as "<verdict>"

      Examples:
        | outcome   | before                                       | since                                  | verdict |
        | succeeded | a recompute failed at 02.01.2026 05:00       | the guild's figures can be saved again | UP      |
        | failed    | the daily collection ran at 02.01.2026 05:00 | the guild's figures cannot be saved    | DOWN    |

    Scenario Outline: A collection that <trouble> leaves the service up
      Given the daily collection ran at 02.01.2026 05:00
      And <state>
      And the daily collection ran at 03.01.2026 05:00
      When the operator asks the service for its health
      Then the service reports its health as "UP"

      Examples:
        | trouble                  | state                      |
        | could not reach the game | the game cannot be reached |

      Examples: a stock reading that fails ("A stock reading that fails")
        | trouble                          | state                                                              |
        | could not read the guild's stock | the game serves a stock page of the Stadtlager that cannot be read |

    Scenario: A recompute that could not refresh one member leaves the service up
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |
        | 02.01.2026 12:00 | Boreas | 1     | Eisenbarren | 100      | Einlagerung |
      And Aurora's stored movements cannot be read
      And the daily collection has run
      When the operator asks the service for its health
      Then the service reports its health as "UP"

    Scenario: A failed recompute brings the service down, even after an earlier success
      Given the daily collection ran at 02.01.2026 05:00
      And the guild's figures cannot be saved
      And the daily collection ran at 03.01.2026 05:00
      When the operator asks the service for its health
      Then the service reports its health as "DOWN"

    Scenario: The next successful collection brings the service up again
      Given the daily collection ran at 02.01.2026 05:00
      And the game cannot be reached
      And the guild's figures cannot be saved
      And the daily collection ran at 03.01.2026 05:00
      And the game can be reached again
      And the guild's figures can be saved again
      And the daily collection ran at 04.01.2026 05:00
      When the operator asks the service for its health
      Then the service reports its health as "UP"

  Rule: Without the admin's login, the health check names its verdict and nothing else
    What an account with the admin role sees is in "Accounts for the members, and the admin".

    Scenario Outline: Asked <how> after a recompute that found an unknown item, the health check names its verdict and nothing else
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Unobtainium | 100      | Einlagerung |
      And the daily collection ran at 02.01.2026 05:00
      And Aurora has chosen the password "Sommer-2026!"
      When <asking>
      Then the operator finds the answer holding its verdict and nothing else

      Examples:
        | how                                                   | asking                                                                                                                    |
        | without a login                                       | the operator asks the service for its health without a login                                                              |
        | with a member's login                                 | a client logged in as "Aurora" with the password "Sommer-2026!" asks the service for its health                           |
        | with a login altered to claim the admin's role        | a client logged in as "Aurora" asks the service for its health with its login altered to claim the admin's role           |
        | with a login signed by someone other than the service | a client asks the service for its health with a login that names "Aurora" but is signed by someone other than the service |
        | with a login of "Aurora" that has run its 7 days      | a client asks the service for its health with a login of "Aurora" that has run its 7 days                                 |

      Examples:
        | how                   | asking                                                                                                                          |
        | with a trader's login | a client logged in as "Aurora", whose account has the role "trader", with the password "Sommer-2026!" asks the service for its health |
