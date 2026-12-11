Feature: Giving and taking the admin role on the admin page
  Beside each account the admin page offers the field "Rolle" with "Mitglied" and "Admin"
  ("The admin page lists the accounts"); choosing the other one gives the account the admin role or
  takes it. A change of role ends every open login of that account, as a reset does, so the new role
  holds from the member's next login on; choosing the role the account already holds changes
  nothing. An admin cannot take their own admin role: beside their own account the page shows the
  role without a choice, and the service refuses such a change. Should no account hold the admin
  role any more, the admin key, which is no account, still logs in as the admin and gives it again.
  The service's log names each change and who made it, each name in double quotes; a refused change
  changes nothing and is not logged. On the admin page only the admin role changes a role
  ("Accounts for the members, and the admin"), and only to "member" or "admin"; the operator may
  still change it by hand. A role an account holds when a scenario begins was given by the operator
  by hand, which the service's log does not name. A role asked for a name without an account is
  refused as a reset is ("Resetting a password on the admin page"). In these scenarios "the admin"
  is the admin key's login unless a step names an account; a login to an account is written "a
  member", whatever its role, unless it acts as the admin.

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
      | 03.01.2026 12:00 | Calix  | 300    | Einzahlung |
    And the daily collection ran at 04.01.2026 05:00
    And Boreas has chosen the password "Winter-2026!"
    And the admin has logged in as "admin" with the admin key the service's log names

  Rule: The admin gives and takes the admin role, and the new role holds from the next login

    Scenario: Beside an account the field "Rolle" offers exactly "Mitglied" and "Admin"
      When the admin opens the admin page
      Then the admin page offers exactly "Mitglied" and "Admin" as the role of "Aurora"

    @wip
    Scenario: Beside an account the field "Rolle" offers exactly "Mitglied", "Händler" and "Admin"
      When the admin opens the admin page
      Then the admin page offers exactly "Mitglied", "Händler" and "Admin" as the role of "Aurora"

    @wip
    Scenario: A role the admin gave on the admin page names the next login a trader
      Given the admin has chosen "Händler" as the role of "Boreas" on the admin page
      And a client has logged in as "Boreas" with the password "Winter-2026!"
      When the client asks the service who is logged in with its login
      Then the operator finds the login named "Boreas" with the role "trader"

    Scenario: A choice of role applies at once, without a question first
      When the admin chooses "Admin" as the role of "Aurora" on the admin page
      Then the admin page gives "Admin" as the role of "Aurora"
      And the admin page has asked no question

    Scenario Outline: After the admin page set Boreas's role from "<before>" to "<role>", his next login <outcome>
      Given Boreas's account has the role "<before>"
      And the admin has chosen "<role>" as the role of "Boreas" on the admin page
      When <who> logs in as "Boreas" with the password "Winter-2026!" on another browser and opens the admin page there
      Then <result>

      Examples:
        | before | role     | who       | outcome                | result                                                                     |
        | member | Admin    | the admin | opens the admin page   | the admin page on that browser reads "Stand: 04.01.2026 05:00"             |
        | admin  | Mitglied | a member  | is told it is reserved | the page on that browser says "Diese Seite ist dem Admin vorbehalten."     |

      @wip
      Examples:
        | before | role     | who       | outcome                | result                                                                     |
        | admin  | Händler  | a member  | is told it is reserved | the page on that browser says "Diese Seite ist dem Admin vorbehalten."     |
        | trader | Admin    | the admin | opens the admin page   | the admin page on that browser reads "Stand: 04.01.2026 05:00"             |

    Scenario Outline: The <kind> role <change> on the admin page before a restart is still <change> after it
      Given Boreas's account has the role "<before>"
      And the admin has chosen "<role>" as the role of "Boreas" on the admin page
      And the service has been restarted since
      And the admin has logged in as "admin" with the admin key the service's log names since the restart
      When the admin opens the admin page
      Then the admin page gives "<role>" as the role of "Boreas"

      Examples:
        | kind  | change | before | role     |
        | admin | given  | member | Admin    |
        | admin | taken  | admin  | Mitglied |

      @wip
      Examples:
        | kind   | change | before | role     |
        | trader | given  | member | Händler  |
        | trader | taken  | trader | Mitglied |

  Rule: An account with the admin role changes a role like the admin key

    Scenario: An account with the admin role takes another admin's role
      Given Boreas's account has the role "admin"
      And Calix's account has the role "admin"
      And the admin has logged in as "Boreas" with the password "Winter-2026!" on another browser
      And the admin has chosen "Mitglied" as the role of "Calix" on the admin page on that browser
      When the admin opens the admin page on that browser
      Then the admin page gives "Mitglied" as the role of "Calix"

  Rule: A change of role ends every open login of the account, and only of that account

    Scenario Outline: The login of a member whose <kind> role was <change> asks the <which> browser to log in again
      Given Boreas's account has the role "<before>"
      And a member has logged in as "Boreas" with the password "Winter-2026!" on two browsers
      And the admin has chosen "<role>" as the role of "Boreas" on the admin page
      When the member opens the overview on the <which> browser
      Then the page is headed "Anmeldung"

      Examples:
        | kind  | change | before | role     | which  |
        | admin | given  | member | Admin    | first  |
        | admin | given  | member | Admin    | second |
        | admin | taken  | admin  | Mitglied | first  |
        | admin | taken  | admin  | Mitglied | second |

      @wip
      Examples:
        | kind   | change | before | role     | which  |
        | trader | given  | member | Händler  | first  |
        | trader | given  | member | Händler  | second |
        | trader | taken  | trader | Mitglied | first  |
        | trader | taken  | trader | Mitglied | second |

    Scenario: A change of role leaves another member's login standing
      Given Aurora has chosen the password "Sommer-2026!"
      And a member has logged in as "Aurora" with the password "Sommer-2026!"
      And the admin has chosen "Admin" as the role of "Boreas" on the admin page
      When the member opens the overview
      Then the page is headed "Übersicht"

    Scenario: Choosing the role an account already holds, from a page read before, leaves its logins standing
      Boreas got the admin role from the admin key on another browser after the admin opened the
      page, which still shows "Mitglied" beside him and so still offers "Admin" as a change.

      Given the admin has opened the admin page
      And the admin has chosen "Admin" as the role of "Boreas" on another browser
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the admin has chosen "Admin" as the role of "Boreas" on the page opened before
      When the member opens the overview
      Then the page is headed "Übersicht"

  Rule: An admin cannot take their own admin role

    Scenario: Beside the admin's own account the admin page shows the role without a choice
      Calix holds the admin role too, so Boreas is not the last admin; the page withholds the choice
      only because the account is his own.

      Given Boreas's account has the role "admin"
      And Calix's account has the role "admin"
      And the admin has logged in as "Boreas" with the password "Winter-2026!" on another browser
      When the admin opens the admin page on that browser
      Then the admin page shows "Admin" without a choice beside "Boreas"

    Scenario: An admin's login that asks to take its own admin role, skipping the page, is refused and keeps its login
      Given Boreas's account has the role "admin"
      And a client has logged in as "Boreas" with the password "Winter-2026!"
      When the client asks for the role "member" for "Boreas" with its login
      Then the operator finds the request refused for taking one's own admin role
      And the operator finds the client's login still opening the admin's status figures

  Rule: A refused change of role, or one to the role the account holds, changes nothing and is not logged

    Scenario Outline: A role asked for <how> leaves the role as it was and writes no line about a change of role in the service's log
      Given Aurora has chosen the password "Sommer-2026!"
      And <asking>
      When the operator asks for the list of accounts with the admin key and reads the service's log
      Then the operator finds that list giving "<name>" the role "<role>"
      And the operator finds no line in the service's log that begins with 'Role of "'

      Examples:
        | how                                         | asking                                                                                                                                           | name   | role   |
        | with a member's login                       | a client logged in as "Aurora" with the password "Sommer-2026!" has asked for the role "admin" for "Aurora" with its login                       | Aurora | member |
        | without a login                             | a client without a login has asked for the role "admin" for "Aurora"                                                                             | Aurora | member |
        | as the role the account holds               | the admin key's login has asked for the role "member" for "Aurora"                                                                               | Aurora | member |
        | by an admin for the admin role they hold    | Boreas's account has the role "admin" and a client logged in as "Boreas" with the password "Winter-2026!" has asked for the role "admin" for "Boreas" with its login | Boreas | admin  |
        | by an admin taking their own admin role     | Boreas's account has the role "admin" and a client logged in as "Boreas" with the password "Winter-2026!" has asked for the role "member" for "Boreas" with its login | Boreas | admin  |
        | as "superuser", which is no role,           | the admin key's login has asked for the role "superuser" for "Aurora"                                                                            | Aurora | member |

      @wip
      Examples:
        | how                                             | asking                                                                                                                                                                 | name   | role   |
        | by an admin setting their own account to trader | Boreas's account has the role "admin" and a client logged in as "Boreas" with the password "Winter-2026!" has asked for the role "trader" for "Boreas" with its login | Boreas | admin  |
        | with a trader's login                           | Boreas's account has the role "trader" and a client logged in as "Boreas" with the password "Winter-2026!" has asked for the role "trader" for "Aurora" with its login | Aurora | member |
        | as the trader role the account holds            | Aurora's account has the role "trader" and the admin key's login has asked for the role "trader" for "Aurora"                                                          | Aurora | trader |

    Scenario: A role other than "member" or "admin" is refused
      Given a client has logged in as "admin" with the admin key the service's log names
      When the client asks for the role "superuser" for "Aurora" with its login
      Then the operator finds the request refused for naming a role other than "member" or "admin"

    @wip
    Scenario: A role other than "member", "trader" or "admin" is refused
      Given a client has logged in as "admin" with the admin key the service's log names
      When the client asks for the role "superuser" for "Aurora" with its login
      Then the operator finds the request refused for naming a role other than "member", "trader" or "admin"

  Rule: The service's log names each change of role and who made it

    Scenario Outline: A change of role made by <who> is logged with its maker's name
      Given <change>
      When the operator reads the service's log
      Then the operator finds the line 'Role of "Aurora" set to <role> by "<by>".' in the service's log

      Examples:
        | who                   | by     | role   | change                                                                                                                                                 |
        | the admin key's login | admin  | admin  | the admin has chosen "Admin" as the role of "Aurora" on the admin page                                                                                 |
        | the admin key's login | admin  | member | Aurora's account has the role "admin" and the admin has chosen "Mitglied" as the role of "Aurora" on the admin page                                    |
        | Boreas, an admin      | Boreas | admin  | Boreas, whose account has the role "admin", has chosen "Admin" as the role of "Aurora" on the admin page                                               |

      @wip
      Examples:
        | who                   | by     | role   | change                                                                                                                                                 |
        | the admin key's login | admin  | trader | the admin has chosen "Händler" as the role of "Aurora" on the admin page                                                                               |
        | the admin key's login | admin  | member | Aurora's account has the role "trader" and the admin has chosen "Mitglied" as the role of "Aurora" on the admin page                                   |
