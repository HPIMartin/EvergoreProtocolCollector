Feature: Finding one's way through the dashboard
  The dashboard has the overview, a page explaining its figures and, for every member, a bank ledger
  and a storage ledger. Every page carries a frame at its top: the bar of links, the name the member
  is logged in as, the button for changing the password, except under the admin key, and the logout
  button; a page's own content can hold further links. Every page can be bookmarked. The overview's
  content links, under the guild's four figures, to the explanation page, and from a member's name
  and last-activity dates to the ledgers behind them. No page of the dashboard links to the admin
  page; the admin opens it directly.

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

  Scenario: The frame of a ledger links to the overview and to both of that member's ledgers
    Given a member has logged in as "Aurora" with the password "Sommer-2026!"
    When the member opens the storage ledger of "Aurora"
    Then the page's frame offers exactly the links:
      | link      | leads to                       | marked as current |
      | Übersicht | the overview                   | no                |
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

  Scenario Outline: A member's frame on <page> offers the overview as its only link, and no link on the page leads to the admin page
    Given a member has logged in as "Aurora" with the password "Sommer-2026!"
    When the member opens <page>
    Then the page's frame offers exactly the links:
      | link      | leads to     | marked as current |
      | Übersicht | the overview | <current>         |
    And no link on the page leads to the admin page

    Examples:
      | page                 | current |
      | the overview         | yes     |
      | the explanation page | no      |
      | the admin page       | no      |

  Scenario: The frame of the admin page offers the overview as its only link
    Today the admin's frame offers "Übersicht" alone; under the rule below it gains "Admin".

    When the admin opens the admin page
    Then the page's frame offers exactly the links:
      | link      | leads to     | marked as current |
      | Übersicht | the overview | no                |

  @wip
  Rule: The frame offers "Admin" beside "Übersicht" to a login that holds the admin role, and to no other
    The admin key's login holds the admin role as an account with the admin role does. The link is a
    way to the page, not its lock: the service still tells a member's login on the admin page that
    it is reserved for the admin, as "Accounts for the members, and the admin" says. A member's frame
    stays without "Admin", as "A member's frame on <page> offers the overview as its only link, and
    no link on the page leads to the admin page" says. On a ledger "Admin" stands right after
    "Übersicht", before that member's "Bank" and "Lager".

    Scenario Outline: The frame of <login> on <page> offers "Admin" beside "Übersicht"
      Given <logging in>
      When the admin opens <page>
      Then the page's frame offers exactly these links, in this order:
        | link      | marked as current   |
        | Übersicht | <Übersicht current> |
        | Admin     | <Admin current>     |

      Examples:
        | login                          | logging in                                                                                                     | page                 | Übersicht current | Admin current |
        | the admin key's login          | the admin has logged in as "admin" with the admin key the service's log names                                  | the overview         | yes               | no            |
        | the admin key's login          | the admin has logged in as "admin" with the admin key the service's log names                                  | the admin page       | no                | yes           |
        | the admin key's login          | the admin has logged in as "admin" with the admin key the service's log names                                  | the explanation page | no                | no            |
        | an account with the admin role | Aurora's account has the role "admin" and the admin has logged in as "Aurora" with the password "Sommer-2026!" | the overview         | yes               | no            |

    Scenario: On a ledger the admin's frame offers "Admin" between "Übersicht" and that member's ledgers
      Given the admin has logged in as "admin" with the admin key the service's log names
      When the admin opens the storage ledger of "Aurora"
      Then the page's frame offers exactly these links, in this order:
        | link      | marked as current |
        | Übersicht | no                |
        | Admin     | no                |
        | Bank      | no                |
        | Lager     | yes               |

    Scenario Outline: With <login> the admin reaches the admin page through "Admin"
      Given <logging in>
      And the admin has stayed on the overview after logging in
      When the admin follows "Admin"
      Then the admin page reads "Stand: 05.01.2026 05:00"

      Examples:
        | login                          | logging in                                                                                                     |
        | the admin key's login          | the admin has logged in as "admin" with the admin key the service's log names                                  |
        | an account with the admin role | Aurora's account has the role "admin" and the admin has logged in as "Aurora" with the password "Sommer-2026!" |
