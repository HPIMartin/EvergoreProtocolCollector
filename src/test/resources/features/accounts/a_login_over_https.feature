Feature: A login over HTTPS
  The members reach the service over HTTPS through the reverse proxy that "The service behind the
  reverse proxy" describes. The guild reaches the service at its HTTPS address since the move of
  2026-12-11. Before the move the guild reached it at its old address, which reaches the service
  directly, over plain HTTP, without the reverse proxy; the operator's scenarios call it "directly
  at the service". The reverse proxy also passes on a request that reached it over plain HTTP, and
  says that it did. The operator needs a login that arrived over HTTPS to be kept by the browser for
  HTTPS only, so it never crosses the network in clear text, with every other mark a login at the
  guild's old address carries, and a login at the guild's old address to keep working: a browser
  throws away a login kept for HTTPS only that reaches it over plain HTTP. The service believes that
  a request came over HTTPS only when the reverse proxy says so, as "The service behind the reverse
  proxy" says. Logging in, the admin key's login, a choice of a new password after a reset and a
  change of the password each hand the browser a login, the change in place of the one it was made
  with. Logging out asks the browser to forget the login, marked for HTTPS only exactly when the
  logging out arrived over HTTPS through the reverse proxy. A browser logs out the way it logged in,
  so these are the marks its login was kept with; the service does not note which way a login came.
  The operator's scenarios set the service up behind the reverse proxy by naming the proxy's network
  address; the member's scenario says that the guild's new address, the HTTPS address, is set up,
  which the operator does by naming the proxy's network address, and that the guild has not yet
  moved to it, the state before the move of 2026-12-11.

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
    And the daily collection has run
    And Aurora has chosen the password "Sommer-2026!"

  Rule: A login is kept for HTTPS only when it arrived over HTTPS through the reverse proxy

    Background:
      Given the operator has named "192.0.2.10" as the network address of the reverse proxy

    Scenario Outline: A login a client gets by <way> <how> is <mark>
      Given <before>
      When <asking> <how>
      Then the operator finds the login the service hands the browser <mark>
      And the operator finds that login kept for as long, out of reach of the page's scripts, not sent along with what another site's page sends on its own, and for the same pages of the service as a login made directly at the service

      Examples: by logging in
        | way        | before                                                        | asking                                                        | how                                       | mark                      |
        | logging in | Aurora's account holds the password she chose, "Sommer-2026!" | a client logs in as "Aurora" with the password "Sommer-2026!" | through the reverse proxy over HTTPS      | marked for HTTPS only     |
        | logging in | Aurora's account holds the password she chose, "Sommer-2026!" | a client logs in as "Aurora" with the password "Sommer-2026!" | through the reverse proxy over plain HTTP | not marked for HTTPS only |
        | logging in | Aurora's account holds the password she chose, "Sommer-2026!" | a client logs in as "Aurora" with the password "Sommer-2026!" | directly at the service                   | not marked for HTTPS only |

      Examples: by logging in with the admin key
        | way                           | before                                    | asking                                                                 | how                                  | mark                      |
        | logging in with the admin key | the service's log has named its admin key | a client logs in as "admin" with the admin key the service's log names | through the reverse proxy over HTTPS | marked for HTTPS only     |
        | logging in with the admin key | the service's log has named its admin key | a client logs in as "admin" with the admin key the service's log names | directly at the service              | not marked for HTTPS only |

      Examples: by choosing a new password after a reset
        | way                                   | before                                       | asking                                                                                                            | how                                       | mark                      |
        | choosing a new password after a reset | the admin has reset the password of "Boreas" | a client gives the name "Boreas" and the password the reset issued and chooses "Herbst-2026!" as the new password | through the reverse proxy over HTTPS      | marked for HTTPS only     |
        | choosing a new password after a reset | the admin has reset the password of "Boreas" | a client gives the name "Boreas" and the password the reset issued and chooses "Herbst-2026!" as the new password | through the reverse proxy over plain HTTP | not marked for HTTPS only |
        | choosing a new password after a reset | the admin has reset the password of "Boreas" | a client gives the name "Boreas" and the password the reset issued and chooses "Herbst-2026!" as the new password | directly at the service                   | not marked for HTTPS only |

      Examples: by changing the password, whichever way the login it replaces arrived
        | way                                                           | before                                                                                                        | asking                                                                                         | how                                       | mark                      |
        | changing the password, after a login over plain HTTP,         | a client has logged in as "Aurora" with the password "Sommer-2026!" through the reverse proxy over plain HTTP | the client sets "Herbst-2026!" as Aurora's new password with her login, giving "Sommer-2026!", | through the reverse proxy over HTTPS      | marked for HTTPS only     |
        | changing the password, after a login over HTTPS,              | a client has logged in as "Aurora" with the password "Sommer-2026!" through the reverse proxy over HTTPS      | the client sets "Herbst-2026!" as Aurora's new password with her login, giving "Sommer-2026!", | through the reverse proxy over plain HTTP | not marked for HTTPS only |
        | changing the password, after a login directly at the service, | a client has logged in as "Aurora" with the password "Sommer-2026!" directly at the service                   | the client sets "Herbst-2026!" as Aurora's new password with her login, giving "Sommer-2026!", | directly at the service                   | not marked for HTTPS only |

  Rule: Logging out asks the browser to forget the login marked for HTTPS only when the logging out arrived over HTTPS through the reverse proxy

    Background:
      Given the operator has named "192.0.2.10" as the network address of the reverse proxy

    Scenario Outline: Logging out <how> asks the browser to forget a login <mark>
      Given a client has logged in as "Aurora" with the password "Sommer-2026!" <how>
      When the client logs out <how>
      Then the operator finds the client's browser asked to forget a login <mark>
      And the operator finds the login to forget named out of reach of the page's scripts
      And the operator finds the login to forget named not sent along with what another site's page sends on its own
      And the operator finds the login to forget named for the same pages of the service the login was kept for
      And the operator finds the login to forget given an end that has already passed

      Examples:
        | how                                       | mark                      |
        | directly at the service                   | not marked for HTTPS only |
        | through the reverse proxy over HTTPS      | marked for HTTPS only     |
        | through the reverse proxy over plain HTTP | not marked for HTTPS only |

  Rule: Until the guild moves to its new address, a login at the guild's old address keeps working

    Scenario: While the guild has not yet moved to its new address, a member who logs in at the guild's old address reaches the overview
      The new address is set up, but the member still uses the old one, opened from the member's own
      computer as the guild opens it, not on the home server itself.

      Given the guild's new address is set up and the guild has not yet moved to it
      When a member logs in as "Aurora" with the password "Sommer-2026!" at the guild's old address
      Then the page is headed "Übersicht"
