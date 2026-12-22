Feature: The trader role
  The trader role is for the guild's traders, the members who trade for the guild ("Crafting is not
  a round trip"). The admin gives and takes it on the admin page, beside each account under
  "Rolle", where it reads "Händler" ("Giving and taking the admin role on the admin page"); the
  operator may also give it by hand, and a role an account holds when a scenario begins was given
  that way. A trader sees what a member sees, reads and sets the guild's restock thresholds
  ("Setting a restock threshold"), chooses which items the stock page shows ("What the stock page
  shows"), and is no admin: the admin page, the health report's details and everything only the
  admin may ask of the service stay closed to a trader's login ("Accounts for the members, and the
  admin", "Finding one's way through the dashboard", "The service's health check: its verdict").
  Asked who is logged in, the service names each login with its role. Out of scope here: what a
  trader whose role the operator took by hand may still set until that login ends.

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
    And the daily collection ran at 03.01.2026 05:00
    And Boreas has chosen the password "Winter-2026!"

  Rule: The service names a login by its role

    Scenario Outline: Asked who is logged in, the service names the role of the login of <whom>
      Given <login>
      When the client asks the service who is logged in with its login
      Then the operator finds the login named "<name>" with the role "<role>"

      Examples:
        | whom                              | login                                                                                                          | name   | role   |
        | an account with the role "member" | Boreas's account has the role "member" and a client has logged in as "Boreas" with the password "Winter-2026!" | Boreas | member |
        | an account with the role "trader" | Boreas's account has the role "trader" and a client has logged in as "Boreas" with the password "Winter-2026!" | Boreas | trader |
        | an account with the role "admin"  | Boreas's account has the role "admin" and a client has logged in as "Boreas" with the password "Winter-2026!"  | Boreas | admin  |
        | the admin key                     | a client has logged in as "admin" with the admin key the service's log names                                   | admin  | admin  |
