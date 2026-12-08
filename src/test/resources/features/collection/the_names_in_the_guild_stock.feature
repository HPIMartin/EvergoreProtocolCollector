@wip
Feature: The names in the guild's stock
  A stock reading keeps each item under the name the game writes, a magic name such as "des
  Wegelagerers" and a blueprint's " (Plan)" included ("Reading the guild's stock with every
  collection"). Those names go through the same recognition as the protocols' names ("Recognising
  items by the names the game uses"): a magically named item is known as the plain item, and a
  blueprint is known as the item it makes, so a blueprint is unknown only where that item is, and is
  then named as it stands. A name the price list does not know joins the unknown items the last
  recompute found in the protocols, on the health report and on the admin page, in one list in German
  alphabetical order, each name once; it comes from the newest kept reading only, so a name that stood
  only in an earlier reading is no longer named. As in the other stock scenarios, the operator asks
  with the admin key and every time is German wall-clock time.

  Rule: A name in the stock is recognised as a name in the protocols is

    Scenario Outline: An item "<item>" in the stock <outcome> on <surface>
      Given the game's Stadtlager holds:
        | Gegenstand | Qualität  | Variante | Menge |
        | <item>     | <quality> |          | 1     |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When <reading>
      Then <finding>

      Examples:
        | item                       | quality | outcome                         | surface           | reading                                      | finding                                                         |
        | Streitaxt des Wegelagerers | 100     | is recognised as the plain item | the health report | the operator asks the service for its health | the health report names no finding                              |
        | Streitaxt des Wegelagerers | 100     | is recognised as the plain item | the admin page    | the admin opens the admin page               | the admin page names no finding                                 |
        | Kristall-Schwert (Plan)    |         | is known as the item it makes   | the health report | the operator asks the service for its health | the health report names no finding                              |
        | Kristall-Schwert (Plan)    |         | is known as the item it makes   | the admin page    | the admin opens the admin page               | the admin page names no finding                                 |
        | Unobtainium (Plan)         |         | is named as an unknown item     | the health report | the operator asks the service for its health | the health report names "Unobtainium (Plan)" as an unknown item |
        | Unobtainium (Plan)         |         | is named as an unknown item     | the admin page    | the admin opens the admin page               | the admin page reads "Unbekannte Items: Unobtainium (Plan)"     |

  Rule: The stock's unknown names join the protocols', from the newest reading only

    Scenario Outline: Unknown names from the protocols and the stock stand in one list on <surface>, each once
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang  |
        | 01.01.2026 12:00 | Aurora | 1     | Unobtainium | 100      | Entnahme |
        | 01.01.2026 12:00 | Aurora | 1     | Bernstaub   | 100      | Entnahme |
      And the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Marmorstein |          |          | 1     |
        | Unobtainium |          |          | 1     |
        | Zunder      |          |          | 1     |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When <reading>
      Then <surface> lists the unknown items in this order: "Bernstaub", "Marmorstein", "Unobtainium", "Zunder"

      Examples:
        | surface           | reading                                      |
        | the health report | the operator asks the service for its health |
        | the admin page    | the admin opens the admin page               |

    Scenario Outline: A name unknown only in an earlier reading is no longer named on <surface>
      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Unobtainium |          |          | 1     |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the daily collection ran at 03.01.2026 05:00
      When <reading>
      Then <surface> names no finding

      Examples:
        | surface           | reading                                      |
        | the health report | the operator asks the service for its health |
        | the admin page    | the admin opens the admin page               |
