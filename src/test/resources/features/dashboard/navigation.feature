Feature: Finding one's way through the dashboard
  The dashboard has the overview, the stock page "Bestand", a page explaining its figures and, for
  every member, a bank ledger and a storage ledger. Every page carries a frame at its top: the bar of
  links, the name the member is logged in as, the button for changing the password, except under the
  admin key, and the logout button; a page's own content can hold further links. Every page can be
  bookmarked. The overview's content links, under the guild's four figures, to the explanation page,
  and from a member's name and last-activity dates to the ledgers behind them. To a login that holds
  the admin role, the admin key's included, the frame also offers "Admin", which leads to the admin
  page; a member's login sees no link to the admin page anywhere, and neither does a trader's ("The
  trader role").

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar     | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora     | 1000   | Einzahlung |
      | 02.01.2026 12:00 | Hans Meyer | 100    | Einzahlung |
      | 03.01.2026 12:00 | Ärger      | 100    | Einzahlung |
    And the guild storage ledger holds:
      | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
      | 04.01.2026 12:00 | Brynja | 10    | Eisenbarren | 100      | Einlagerung |
    And the daily collection ran at 05.01.2026 05:00
    And Aurora has chosen the password "Sommer-2026!"

  Scenario: A bookmark of the overview shows the overview
    When a member opens a bookmark of the overview
    Then the page is headed "Übersicht"

  Scenario: The overview leads to the explanation of its figures
    Given a member has opened the overview
    When the member follows "Wie entstehen diese Zahlen?"
    Then the page is headed "So entstehen eure Zahlen"

  Scenario: The frame of a ledger links to the overview, the stock page and both of that member's ledgers
    Given a member has logged in as "Aurora" with the password "Sommer-2026!"
    When the member opens the storage ledger of "Aurora"
    Then the page's frame offers exactly these links, in this order:
      | link      | leads to                       | marked as current |
      | Übersicht | the overview                   | no                |
      | Bestand   | the stock page                 | no                |
      | Bank      | the bank ledger of "Aurora"    | no                |
      | Lager     | the storage ledger of "Aurora" | yes               |

  Scenario: A member's last-activity dates lead to the ledgers behind them
    When a member opens the overview
    Then in Aurora's row the "Letzte Bankaktivität" leads to the bank ledger of "Aurora"
    And in Brynja's row the "Letzte Lageraktivität" leads to the storage ledger of "Brynja"

  Scenario: An activity cell without a date leads nowhere
    When a member opens the overview
    Then in Aurora's row the "Letzte Lageraktivität" shows "–" and leads nowhere

  Scenario Outline: A member's name leads to their bank ledger: "<member>"
    Given a member has opened the overview
    When the member follows the name of "<member>" in the overview
    Then the page is headed "Bank von <member>"
    And the ledger shows a movement of <gold> gold

    Examples:
      | member     | gold  |
      | Aurora     | 1.000 |
      | Hans Meyer | 100   |
      | Ärger      | 100   |

  Scenario: A link to a page the dashboard does not have says so
    When a member opens a link to a page the dashboard does not have
    Then the page says there is no view for that link

  Scenario Outline: The frame of a member whose account has the role "<role>" on <page> offers the overview and the stock page as its only links
    Today a trader's frame offers no "Schwellen"; the trader's outline under the rule of "Schwellen"
    below adds it right after "Bestand" and replaces this outline's rows of the role "trader" when it
    is armed.

    Given Aurora's account has the role "<role>"
    And a member has logged in as "Aurora" with the password "Sommer-2026!"
    When the member opens <page>
    Then the page's frame offers exactly these links, in this order:
      | link      | leads to       | marked as current   |
      | Übersicht | the overview   | <Übersicht current> |
      | Bestand   | the stock page | <Bestand current>   |

    Examples:
      | role   | page                 | Übersicht current | Bestand current |
      | member | the overview         | yes               | no              |
      | member | the stock page       | no                | yes             |
      | member | the explanation page | no                | no              |
      | member | the admin page       | no                | no              |

    @wip
    Examples:
      | role   | page                 | Übersicht current | Bestand current |
      | member | the page "Schwellen" | no                | no              |

    Examples:
      | role   | page                 | Übersicht current | Bestand current |
      | trader | the overview         | yes               | no              |
      | trader | the stock page       | no                | yes             |
      | trader | the explanation page | no                | no              |
      | trader | the admin page       | no                | no              |

  Scenario Outline: No link on <page> leads to the admin page for a member whose account has the role "<role>"
    Given Aurora's account has the role "<role>"
    And a member has logged in as "Aurora" with the password "Sommer-2026!"
    When the member opens <page>
    Then no link on the page leads to the admin page

    Examples:
      | role   | page                 |
      | member | the overview         |
      | member | the stock page       |
      | member | the explanation page |
      | member | the admin page       |
      | trader | the overview         |
      | trader | the stock page       |
      | trader | the explanation page |
      | trader | the admin page       |

    @wip
    Examples:
      | role   | page                 |
      | member | the page "Schwellen" |
      | trader | the page "Schwellen" |

  Rule: The frame offers "Admin" after "Übersicht" and "Bestand" to a login that holds the admin role, and to no other
    The admin key's login holds the admin role as an account with the admin role does. The link is a
    way to the page, not its lock: the service still tells a member's login on the admin page that
    it is reserved for the admin, as "Accounts for the members, and the admin" says. A member's frame
    stays without "Admin", as the member's frame outline and the outline of no link to the admin
    page, both above this rule, say. On a ledger "Admin" stands
    right after "Bestand", before that member's "Bank" and "Lager". What a page loaded before shows
    once the role is taken is not pinned; following „Admin“ then meets the admin page's own guard.

    Scenario Outline: The frame of the admin key's login on <page> offers "Übersicht", "Bestand" and "Admin"
      Today the frame offers no "Schwellen"; the outline of the same frame below adds it right after
      "Bestand" and replaces this one when it is armed.

      Given the admin has logged in as "admin" with the admin key the service's log names
      When the admin opens <page>
      Then the page's frame offers exactly these links, in this order:
        | link      | marked as current   |
        | Übersicht | <Übersicht current> |
        | Bestand   | <Bestand current>   |
        | Admin     | <Admin current>     |

      Examples:
        | page                 | Übersicht current | Bestand current | Admin current |
        | the overview         | yes               | no              | no            |
        | the stock page       | no                | yes             | no            |
        | the admin page       | no                | no              | yes           |
        | the explanation page | no                | no              | no            |

    Scenario: The frame of an account with the admin role on the overview offers "Übersicht", "Bestand" and "Admin"
      Today the frame offers no "Schwellen"; the outline of the same frame below adds it right after
      "Bestand" and replaces this one when it is armed.

      Given Aurora's account has the role "admin"
      And the admin has logged in as "Aurora" with the password "Sommer-2026!"
      When the admin opens the overview
      Then the page's frame offers exactly these links, in this order:
        | link      | marked as current |
        | Übersicht | yes               |
        | Bestand   | no                |
        | Admin     | no                |

    Scenario: On a ledger the admin's frame offers "Admin" between "Bestand" and that member's ledgers
      Today the frame offers no "Schwellen"; the scenario of the same frame below adds it right after
      "Bestand" and replaces this one when it is armed.

      Given the admin has logged in as "admin" with the admin key the service's log names
      When the admin opens the storage ledger of "Aurora"
      Then the page's frame offers exactly these links, in this order:
        | link      | marked as current |
        | Übersicht | no                |
        | Bestand   | no                |
        | Admin     | no                |
        | Bank      | no                |
        | Lager     | yes               |

    @wip
    Scenario Outline: The frame of <whose> on <page> offers "Übersicht", "Bestand", "Schwellen" and "Admin"
      Given <login>
      When the admin opens <page>
      Then the page's frame offers exactly these links, in this order:
        | link      | marked as current   |
        | Übersicht | <Übersicht current> |
        | Bestand   | <Bestand current>   |
        | Schwellen | <Schwellen current> |
        | Admin     | <Admin current>     |

      Examples: the admin key's login
        | whose                 | login                                                                         | page                 | Übersicht current | Bestand current | Schwellen current | Admin current |
        | the admin key's login | the admin has logged in as "admin" with the admin key the service's log names | the overview         | yes               | no              | no                | no            |
        | the admin key's login | the admin has logged in as "admin" with the admin key the service's log names | the stock page       | no                | yes             | no                | no            |
        | the admin key's login | the admin has logged in as "admin" with the admin key the service's log names | the page "Schwellen" | no                | no              | yes               | no            |
        | the admin key's login | the admin has logged in as "admin" with the admin key the service's log names | the admin page       | no                | no              | no                | yes           |
        | the admin key's login | the admin has logged in as "admin" with the admin key the service's log names | the explanation page | no                | no              | no                | no            |

      Examples: an account with the admin role
        | whose                          | login                                                                                                          | page         | Übersicht current | Bestand current | Schwellen current | Admin current |
        | an account with the admin role | Aurora's account has the role "admin" and the admin has logged in as "Aurora" with the password "Sommer-2026!" | the overview | yes               | no              | no                | no            |

    @wip
    Scenario: On a ledger the admin's frame offers "Admin" between "Schwellen" and that member's ledgers
      Given the admin has logged in as "admin" with the admin key the service's log names
      When the admin opens the storage ledger of "Aurora"
      Then the page's frame offers exactly these links, in this order:
        | link      | marked as current |
        | Übersicht | no                |
        | Bestand   | no                |
        | Schwellen | no                |
        | Admin     | no                |
        | Bank      | no                |
        | Lager     | yes               |

    Scenario: With the admin key's login the admin reaches the admin page through "Admin"
      Given the admin has logged in as "admin" with the admin key the service's log names
      And the admin has stayed on the overview after logging in
      When the admin follows "Admin"
      Then the admin page reads "Stand: 05.01.2026 05:00"

    Scenario: With an account with the admin role the admin reaches the admin page through "Admin"
      Given Aurora's account has the role "admin"
      And the admin has logged in as "Aurora" with the password "Sommer-2026!"
      And the admin has stayed on the overview after logging in
      When the admin follows "Admin"
      Then the admin page reads "Stand: 05.01.2026 05:00"

  @wip
  Rule: The frame offers "Schwellen" right after "Bestand" to a login that holds the trader role or the admin role, and to no other
    The admin's frame offers it under the rule of "Admin" above; a member's frame stays without it,
    as the member's frame outline above says. The link is a way to the page "Schwellen", not its lock: the
    page tells a member's login that it is reserved ("Setting a restock threshold"). On a ledger
    "Schwellen" stands before that member's "Bank" and "Lager".

    Scenario Outline: The frame of a member whose account has the role "trader" on <page> offers "Übersicht", "Bestand" and "Schwellen" as its only links
      Given Aurora's account has the role "trader"
      And a member has logged in as "Aurora" with the password "Sommer-2026!"
      When the member opens <page>
      Then the page's frame offers exactly these links, in this order:
        | link      | leads to             | marked as current   |
        | Übersicht | the overview         | <Übersicht current> |
        | Bestand   | the stock page       | <Bestand current>   |
        | Schwellen | the page "Schwellen" | <Schwellen current> |

      Examples:
        | page                 | Übersicht current | Bestand current | Schwellen current |
        | the overview         | yes               | no              | no                |
        | the stock page       | no                | yes             | no                |
        | the page "Schwellen" | no                | no              | yes               |
        | the explanation page | no                | no              | no                |
        | the admin page       | no                | no              | no                |

    Scenario: On a ledger the frame of a member whose account has the role "trader" offers "Schwellen" between "Bestand" and that member's ledgers
      Given Aurora's account has the role "trader"
      And a member has logged in as "Aurora" with the password "Sommer-2026!"
      When the member opens the storage ledger of "Aurora"
      Then the page's frame offers exactly these links, in this order:
        | link      | leads to                       | marked as current |
        | Übersicht | the overview                   | no                |
        | Bestand   | the stock page                 | no                |
        | Schwellen | the page "Schwellen"           | no                |
        | Bank      | the bank ledger of "Aurora"    | no                |
        | Lager     | the storage ledger of "Aurora" | yes               |

    Scenario: With the admin key's login the admin reaches the page "Schwellen" through "Schwellen"
      Given the admin has logged in as "admin" with the admin key the service's log names
      And the admin has stayed on the overview after logging in
      When the admin follows "Schwellen"
      Then the page is headed "Schwellen"
