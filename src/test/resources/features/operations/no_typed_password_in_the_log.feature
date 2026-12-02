Feature: The service's log holds no password a member types
  The operator reads the service's log, which names every request the service counts ("Request
  throttling and the request log"), and finds there no password a member typed: not at a login,
  whether it opens the overview, is refused, is told the account rests or is turned away for too
  many requests; not at the choice of a new password, whether the service takes it or refuses it,
  neither the password the reset issued nor the new one; not at a change, whether the service takes
  it or refuses it. That a reset writes no password it issued into the log is in "The password a
  reset issued is shown once"; the admin key, which the log names on purpose, is in "The admin key".
  Not covered here: a password written in another form than the member typed it; a password a
  client sends skipping the service's pages; a password a page refuses before sending it, such as a
  new password entered differently the second time; and a choice or a change turned away for too
  many requests. Calix's movement of 01.01. at 00:00 lies more than 30 days before Boreas's of
  31.01., so his account rests ("Resting accounts").

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 00:00 | Calix  | 300    | Einzahlung |
      | 30.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      | 31.01.2026 12:00 | Boreas | 750    | Einzahlung |
    And the daily collection has run
    And the admin has reset the password of every account
    And Aurora has chosen the password "Sommer-2026!"

  Rule: The service's log holds no password a member typed, whether the service took it or not

    Scenario Outline: <event> leaves no password the member typed in the service's log
      Given <typing>
      When the operator reads the service's log
      Then the operator finds <typed> nowhere in the log

      Examples:
        | event                                             | typing                                                                                                                                                                                                                                                            | typed                                                                         |
        | A login that opens the overview                   | a member has logged in as "Aurora" with the password "Sommer-2026!"                                                                                                                                                                                               | the password "Sommer-2026!"                                                   |
        | A login refused for a wrong password              | a member has tried to log in as "Aurora" with the password "Winter-2026!"                                                                                                                                                                                         | the password "Winter-2026!"                                                   |
        | A login refused for a name without an account     | a member has tried to log in as "Zephyr" with the password "Herbst-2026!"                                                                                                                                                                                         | the password "Herbst-2026!"                                                   |
        | A login told the account rests                    | a member has entered the name "Calix" and the password the reset issued on the login page and been told the account rests                                                                                                                                         | the password the reset issued to Calix                                        |
        | A login turned away for too many requests         | the member's browser has spent the 10 requests without a login it may send at once, the login page among them, and the member has been asked to wait at a login as "Aurora" with the password "Sommer-2026!" 5 seconds after the first request                    | the password "Sommer-2026!"                                                   |
        | The choice of a new password after a reset        | a member has entered the name "Boreas" and the password the reset issued on the login page and chosen "Herbst-2026!" as the new password                                                                                                                          | the password the reset issued to Boreas and the password "Herbst-2026!"       |
        | A choice the service refuses after a second reset | a member has entered the name "Boreas" and the password the reset issued on the login page, the admin has reset the password of "Boreas" again, which ends the password the member entered, and the member has tried to choose "Herbst-2026!" as the new password | the password the first reset issued to Boreas and the password "Herbst-2026!" |
        | A change the service takes                        | a member has logged in as "Aurora" with the password "Sommer-2026!" and changed the password from "Sommer-2026!" to "Winter-2026!"                                                                                                                                | the password "Sommer-2026!" and the password "Winter-2026!"                   |
        | A change refused for a wrong current password     | a member has logged in as "Aurora" with the password "Sommer-2026!" and tried to change the password from "Herbst-2026!" to "Winter-2026!"                                                                                                                        | the password "Herbst-2026!" and the password "Winter-2026!"                   |
