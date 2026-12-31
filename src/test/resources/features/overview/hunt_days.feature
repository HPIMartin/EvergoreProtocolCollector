@wip
Feature: The members' hunt days
  Depositing hunt loot ("Jagdbeuten", which cotton and linen belong to as pelts do) or gems
  ("Edelsteine") credits a member nothing: it is the guild's tax. So that the members who bring them
  show in the overview all the same, its column "Jagdtage" counts each member's hunt days, as the
  guild's sheet did: the days on which the member deposited hunt loot or gems in the guild storage,
  over every movement the ledger holds. Raw materials credit nothing either, but they are no hunt
  loot and make no hunt day. Hunt days are a count and no gold, so they change no other figure of
  the overview. The ledger does not say where goods come from, so loot a member bought, or took out
  and brought back, counts like loot they hunted.

  Rule: A day on which a member deposited hunt loot or gems counts once
    A day is a calendar day in German wall-clock time, the time the ledger shows, from 00:00 to
    23:59.

    Scenario: A member who deposited hunt loot on three days has three hunt days
      The quantity does not matter: Aurora deposited five on 01.01. Nor does the age: 01.01. and
      02.01. lie more than 30 days before 15.02.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 5     | Drachenhaut | 100      | Einlagerung |
        | 02.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
        | 15.02.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
      And the daily collection has run
      When a member opens the overview
      Then Aurora's "Jagdtage" is 3

    Scenario Outline: Deposits at <first> and at <second> make <days>
      "Drachenhaut" is hunt loot and "Kristall" a gem; both on one day make one hunt day.

      Given the guild storage ledger holds:
        | Zeitpunkt | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | <first>   | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
        | <second>  | Aurora | 1     | Kristall    | 100      | Einlagerung |
      And the daily collection has run
      When a member opens the overview
      Then Aurora's "Jagdtage" is <count>

      Examples:
        | first            | second           | days          | count |
        | 01.01.2026 23:59 | 02.01.2026 00:00 | two hunt days | 2     |
        | 02.01.2026 00:00 | 02.01.2026 23:59 | one hunt day  | 1     |

      Examples: in summer time
        | first            | second           | days         | count |
        | 15.07.2026 00:00 | 15.07.2026 23:59 | one hunt day | 1     |

  Rule: Only a deposit of hunt loot or gems makes a hunt day

    Scenario Outline: <movement> of "<item>" (<kind>) makes <days>
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand | Qualität | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 1     | <item>     | 100      | <movement> |
      And the daily collection has run
      When a member opens the overview
      Then Aurora's "Jagdtage" is <count>

      Examples:
        | movement    | item        | kind                                | days         | count |
        | Einlagerung | Drachenhaut | Jagdbeuten                          | one hunt day | 1     |
        | Einlagerung | Baumwolle   | Jagdbeuten                          | one hunt day | 1     |
        | Einlagerung | Kristall    | Edelsteine                          | one hunt day | 1     |
        | Einlagerung | Kupfererz   | Rohstoffe                           | no hunt day  | 0     |
        | Einlagerung | Jagdpfeile  | Munition Bögen                      | no hunt day  | 0     |
        | Einlagerung | Unobtainium | a name the price list does not know | no hunt day  | 0     |
        | Entnahme    | Drachenhaut | Jagdbeuten                          | no hunt day  | 0     |

    Scenario: Hunt loot a member took out and brought back on one day makes a hunt day
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Entnahme    |
        | 01.01.2026 13:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
      And the daily collection has run
      When a member opens the overview
      Then Aurora's "Jagdtage" is 1

    Scenario: A member who only moved gold has no hunt day
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Boreas | 100    | Einzahlung |
      And the daily collection has run
      When a member opens the overview
      Then Boreas's "Jagdtage" is 0

  Rule: The guild row adds up the members' hunt days
    A day on which two members deposited hunt loot or gems counts twice in the guild row, unlike
    "Tage genutzt" on the admin page, whose guild row counts such a day once ("Who uses the app,
    and when").

    Scenario: A day on which two members deposited hunt loot or gems counts for each of them in the guild row
      Aurora and Boreas both deposited hunt loot on 02.01.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
        | 02.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
        | 02.01.2026 12:00 | Boreas | 1     | Drachenhaut | 100      | Einlagerung |
      And the daily collection has run
      When a member opens the overview
      Then the overview shows:
        | Avatar | Jagdtage |
        | Aurora | 2        |
        | Boreas | 1        |
      And the guild row shows:
        | Avatar | Jagdtage |
        | Gilde  | 3        |

  Rule: Hunt days not counted yet show as a dash with a note, not as 0
    The figures of a collection that ran before the service counted hunt days hold no such count.
    The next collection that reaches the member adds it, counted from the ledger's first movement
    on. A note is a "!" in the cell itself, which shows its text when the member points at it. In a
    row no run has computed yet, and in the guild row holding it, the row's own mark gives the
    reason and the dash carries no note ("A member whose figures could not be refreshed").

    Scenario: Until a collection has counted them, a member's hunt days are missing while the gold figures stand
      The "Eisenbarren" is credited 72.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
        | 02.01.2026 12:00 | Aurora | 1     | Eisenbarren | 100      | Einlagerung |
      And the daily collection ran at 03.01.2026 05:00, before the service counted hunt days
      When a member opens the overview
      Then the overview shows:
        | Avatar | Einlagerung | Jagdtage |
        | Aurora | 72          | –        |
      And Aurora's "Jagdtage" carries the note "Für diese Zeile sind die Jagdtage noch nicht gezählt."

    Scenario: The next collection also counts the hunt days a member had before the service counted any
      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
      And the daily collection ran at 02.01.2026 05:00, before the service counted hunt days
      And the guild storage ledger also holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 02.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the overview
      Then Aurora's "Jagdtage" is 2

    Scenario: While one member's hunt days are not counted yet, the guild row gives no sum of them
      The collection of 04.01. counts Boreas, who has no hunt day, and cannot read Aurora's
      movements. The guild row's gold figure stands all the same. Aurora's figures are outdated as
      well, so the marks of "A member whose figures could not be refreshed" stand beside the notes
      here.

      Given the guild storage ledger holds:
        | Zeitpunkt        | Avatar | Menge | Gegenstand  | Qualität | Vorgang     |
        | 01.01.2026 12:00 | Aurora | 1     | Drachenhaut | 100      | Einlagerung |
        | 02.01.2026 12:00 | Boreas | 1     | Eisenbarren | 100      | Einlagerung |
      And the daily collection ran at 03.01.2026 05:00, before the service counted hunt days
      And Aurora's stored movements cannot be read
      And the daily collection ran at 04.01.2026 05:00
      When a member opens the overview
      Then the overview shows:
        | Avatar | Einlagerung | Jagdtage |
        | Aurora | 0           | –        |
        | Boreas | 72          | 0        |
      And the guild row shows:
        | Avatar | Einlagerung | Jagdtage |
        | Gilde  | 72          | –        |
      And the guild row's "Jagdtage" carries the note "Für mindestens eine Zeile sind die Jagdtage noch nicht gezählt."
