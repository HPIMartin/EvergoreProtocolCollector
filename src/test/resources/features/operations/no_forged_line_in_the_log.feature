Feature: A name in a ledger's address puts no line of its own into the service's log
  The operator reads the service's log line by line, each line one thing the service did ("Request
  throttling and the request log"). A member's ledger is asked for by an address that names the
  avatar, and a client can put a line break into that name; the service keeps the name inside the
  line in which it names the avatar whose entries it looks for, so the log holds no line a client
  wrote. The client's text "INFO forged line" below is meant to look like a line of the log. Not
  covered here: how the service writes a name's line break, quotation mark, backslash or a
  character that turns the direction of the text around, and the names from the game, which the
  service writes into its log without a line break as well; tests pin these.

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
    And the daily collection has run
    And Aurora has chosen the password "Sommer-2026!"

  Scenario Outline: A name with a line break in the address of the <ledger> ledger starts no line of the service's log
    Given a client has logged in as "Aurora" with the password "Sommer-2026!"
    When the client asks for the <ledger> ledger of "Aurora" followed by a line break and "INFO forged line" with its login
    Then the operator finds no line in the service's log that begins with "INFO forged line"
    And the operator finds "INFO forged line" in exactly one line of the service's log, and that line names "Aurora"

    Examples:
      | ledger  |
      | bank    |
      | storage |

  Scenario Outline: The <ledger> ledger asked for under a plain name is named in the service's log
    Given a client has logged in as "Aurora" with the password "Sommer-2026!"
    When the client asks for the <ledger> ledger of "Aurora" with its login
    Then the operator finds the line 'Looking for entries for "Aurora"' in the service's log

    Examples:
      | ledger  |
      | bank    |
      | storage |
