Feature: Accounts for the members, and the admin
  Every avatar the guild ledgers name gets one account, after the collection that first reads
  it; the account begins with a random password no one is shown, so its first password to log
  in with comes from the admin's reset ("Resetting a password on the admin page"), and later
  collections leave the account as it is. An avatar named "admin", in any mix of capital and
  small letters, gets no account, since that name logs in with the admin key ("The admin key"); the
  service's log says so and writes the avatar's name in double quotes.
  Every account has the role "member" until the admin, on the admin page, gives it the trader role
  ("The trader role") or the admin role ("Giving and taking the admin role on the admin page"), or
  the operator does so by hand; a role given or taken takes effect at the member's next login, and a
  restart ends every login. A member
  sees every member's figures and ledgers; the admin page, and what the health report shows beyond
  its verdict, are for the admin role only. In these features, "<name> has chosen the password P"
  says only which password the account holds, not after which reset it was chosen, and is no
  login; "<name> has chosen P in place of the password the reset issued" is the choice itself, made
  on the login page, and counts as a login.

  Rule: Every avatar the guild ledgers name gets one account

    Scenario Outline: Each avatar, first read from either ledger by the first collection or by <later>, has one account
      Aurora stands in both ledgers and Brynja only in the storage ledger, both read by the first
      collection; Boreas is read by a later one.

      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      And the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 02.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |
        | 03.01.2026 12:00 | Brynja | 1     | Eisenbarren | 100      | Einlagerung |
      And the daily collection ran at 04.01.2026 05:00
      And the guild bank ledger also holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 04.01.2026 12:00 | Boreas | 750    | Einzahlung |
      And the admin has logged in as "admin" with the admin key the service's log names
      And <collection>
      When the admin opens the admin page
      Then the admin page lists exactly the accounts "Aurora, Boreas, Brynja"

      Examples:
        | later                                  | collection                                                                                             |
        | the next daily collection              | the daily collection ran at 05.01.2026 05:00                                                           |

      Examples:
        | later                                | collection                                                                                             |
        | a collection started on the admin page | the admin started a collection on the admin page at 04.01.2026 13:00 and that collection has finished |

    Scenario: The password a reset issued to one account does not log in to another
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
        | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
      And the daily collection has run
      And the admin has reset the password of every account
      When a member logs in as "Boreas" with the password the reset issued to Aurora
      Then the page says "Name oder Passwort stimmt nicht."

    Scenario Outline: A later collection leaves an account that holds <which> as it was
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      And the daily collection ran at 02.01.2026 05:00
      And the admin has reset the password of every account
      And <state>
      And the daily collection ran at 03.01.2026 05:00
      When a member logs in as "Aurora" with <password>
      Then the page is headed "<heading>"

      Examples:
        | which                         | state                                                      | password                                         | heading               |
        | the password its reset issued | Aurora's account still holds the password the reset issued | the password the reset issued                    | Neues Passwort wählen |
        | the password the member chose | Aurora has chosen the password "Sommer-2026!"              | the password "Sommer-2026!"                      | Übersicht             |

    Scenario Outline: An avatar named "<avatar>" gets no account, and the name stays the admin key's
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar   | Betrag | Vorgang    |
        | 01.01.2026 12:00 | <avatar> | 100    | Einzahlung |
      When the daily collection runs
      Then the operator finds the line 'No account for the avatar "<avatar>": the name admin logs in with the admin key.' in the service's log
      And the operator finds a login as "admin" with the admin key the service's log names opening the admin's status figures
      And the operator finds the list of accounts, asked for with the admin key, empty

      Examples:
        | avatar |
        | Admin  |
        | ADMIN  |

  Rule: A member sees every member's figures; the admin page and the health report's details are the admin's

    Background:
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
        | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
      And the daily collection ran at 03.01.2026 05:00
      And Aurora has chosen the password "Sommer-2026!"
      And Boreas has chosen the password "Winter-2026!"
      And Boreas's account has the role "admin"

    Scenario Outline: A member whose account has the role "<role>" opens another member's ledger
      Given Aurora's account has the role "<role>"
      And a member has logged in as "Aurora" with the password "Sommer-2026!"
      When the member opens the bank ledger of "Boreas"
      Then the ledger shows a movement of 750 gold

      Examples:
        | role   |
        | member |

      Examples:
        | role   |
        | trader |

    Scenario Outline: A login as <name> reading <surface> <outcome>
      Given <who> has logged in as "<name>" with the password "<password>"
      When <reading>
      Then <result>

      Examples:
        | who       | name   | password     | surface           | outcome                   | reading                                                   | result                                                                                                                       |
        | a member  | Aurora | Sommer-2026! | the admin page    | is told it is reserved    | the member opens the admin page                           | the page says "Diese Seite ist dem Admin vorbehalten."                                                                       |
        | the admin | Boreas | Winter-2026! | the admin page    | sees it                   | the admin opens the admin page                            | the admin page reads "Stand: 03.01.2026 05:00"                                                                               |
        | a client  | Boreas | Winter-2026! | the health report | finds the dates beside it | the client asks the service for its health with its login | the operator finds the health report dating the last successful scrape and the last successful recompute at 03.01.2026 05:00 |

    Scenario Outline: A login to an account with the role "<role>" that asks for <what>, skipping the page, is refused
      Given Aurora's account has the role "<role>"
      And a client has logged in as "Aurora" with the password "Sommer-2026!"
      When the client asks for <what> with its login
      Then the operator finds the request refused for lacking the admin's role

      Examples:
        | role   | what                                  |
        | member | the admin's status figures            |
        | member | the list of accounts                  |
        | member | the reset of the password of "Boreas" |

      Examples:
        | role   | what                      |
        | member | the guild's usage figures |

      Examples:
        | role   | what                          |
        | member | the role "admin" for "Aurora" |

      Examples:
        | role   | what         |
        | member | a collection |

      Examples:
        | role   | what                                  |
        | trader | the admin's status figures            |
        | trader | the list of accounts                  |
        | trader | the reset of the password of "Boreas" |
        | trader | the guild's usage figures             |
        | trader | the role "admin" for "Aurora"         |
        | trader | a collection                          |

    Scenario: A reset a member's login asked for leaves the other member's password as it was
      Given a client has logged in as "Aurora" with the password "Sommer-2026!"
      When the client asks for the reset of the password of "Boreas" with its login
      Then the operator finds a login as "Boreas" with the password "Winter-2026!" opening the overview's figures
