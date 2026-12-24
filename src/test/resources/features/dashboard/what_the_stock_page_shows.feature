Feature: What the stock page shows
  The stock page leads with what the guild restocks ("The guild's stock page"). Until someone
  chooses, it shows the items the game lists under Handwerksmaterial and no others. A trader, and
  the admin, chooses for each item of the newest stock whether the page shows it, by "Zeigen" on
  the page "Schwellen" ("Setting a restock threshold"); a login to an account is written "a
  member", whatever its role, unless it acts as the admin. A choice belongs to an item with its
  quality and its variant, as a threshold does, and holds for both storages and for every member's
  page loaded after it was made. Of a storage kept with its categories, an item nobody has
  chosen for, one a later reading finds first or one the game counts under no category included, is
  shown only when the game lists it under Handwerksmaterial. A choice stays when its item leaves the stock, and holds when the item comes
  back. Only another choice changes it: a threshold set or removed neither makes a choice nor
  changes one. In the tables "Zeigen" is "ja" where the stock page shows the item, in one storage's
  table at least, and "nein" where it does not. It is empty for an item no storage holds: the page "Schwellen" offers such an item
  for its threshold only, and offers no choice for it, even where someone chose for it before.
  "Kategorie" is the heading the game lists an item under and the stock page shows it under. A
  storage whose items are all left out reads "alle Gegenstände ausgeblendet", so it never reads as
  empty. A choice leaves the warnings as they are: an item under its threshold stands under
  "Nachkaufen" whether or not the storages' tables show it ("Restock thresholds and their
  warnings"). The service's answer to programs still holds every item of a reading ("Reading the
  guild's stock with every collection"). After a failed reading the page "Schwellen" and the
  service take choices for the items of the older stock the stock page shows. Where a scenario
  changes what the game's storages hold after the Background's reading, the collection it names
  reads the change. The page "Schwellen" that "shows for the stock page exactly" some rows shows
  these and no others, in any order. That only a trader and the admin may choose, and that the
  service refuses a member even past the page, is in "Setting a restock threshold". Out of scope
  here: choosing a whole category at once; how many items the page leaves out; which of two choices
  for one item made at the same moment wins; and what the page shows of a stock or a storage kept
  without categories, which is in "The guild's stock page".

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
    And the game's Stadtlager holds:
      | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
      | Schwerter         | Kurzschwert | 100      | +1       | 2     |
      | Schwerter         | Kurzschwert | 100      |          | 1     |
      | Schwerter         | Kurzschwert | 80       |          | 1     |
      | Rohstoffe         | Eisenbarren |          |          | 400   |
      | Handwerksmaterial | Zwirn       |          |          | 50    |
      | Handwerksmaterial | Salz        |          |          | 30    |
      | Edelsteine        | Kristall    |          |          | 3     |
    And the game's Gildenlager holds:
      | Kategorie  | Gegenstand | Qualität | Variante | Menge |
      | Edelsteine | Kristall   |          |          | 240   |
    And the game's Gildenkasse holds 0 Gold
    And the daily collection ran at 03.01.2026 05:00
    And Aurora has chosen the password "Sommer-2026!"
    And Boreas has chosen the password "Winter-2026!"

  Rule: Of a storage kept with its categories, an item nobody has chosen for is shown when the game lists it under Handwerksmaterial, and only then

    Scenario: Before any choice the stock page shows only the Handwerksmaterial
      When a member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
        | Handwerksmaterial | Salz       |          |          | 30    |

    Scenario: An item a later reading finds first is shown only when it is Handwerksmaterial, although a trader has chosen for others
      The reading of 04.01. finds "Gladius" and "Nähgarn", which no earlier reading held.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Kurzschwert | 80       |          | ja     |
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert | 80       |          | 1     |
        | Schwerter         | Gladius     | 100      |          | 1     |
        | Handwerksmaterial | Nähgarn     |          |          | 20    |
      And the daily collection ran at 04.01.2026 05:00
      When the member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert | 80       |          | 1     |
        | Handwerksmaterial | Nähgarn     |          |          | 20    |

  Rule: A storage whose items are all left out says so and never reads as empty

    Scenario: A storage whose items are all left out, its Handwerksmaterial taken off by a trader or none of its items Handwerksmaterial, reads "alle Gegenstände ausgeblendet"
      "Zwirn" and "Salz" are all the Handwerksmaterial the Stadtlager holds; the Gildenlager holds
      only "Kristall". Nobody has chosen for any other item.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand | Qualität | Variante | Zeigen |
        | Zwirn      |          |          | nein   |
        | Salz       |          |          | nein   |
      When the member opens the stock page
      Then the stock page reads "Stadtlager: alle Gegenstände ausgeblendet"
      And the stock page reads "Gildenlager: alle Gegenstände ausgeblendet"
      And the stock page reads no "Stadtlager: keine Gegenstände"
      And the stock page reads no "Gildenlager: keine Gegenstände"

  Rule: A trader's and an admin's choice changes what every member's stock page shows

    Scenario Outline: What <who> chooses, another member's stock page shows, each quality and variant on its own and in both storages
      Aurora's account has the role "member".

      Given <login>
      And <chooser> has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Kurzschwert | 100      | +1       | ja     |
        | Kristall    |          |          | ja     |
        | Zwirn       |          |          | nein   |
      And <reader login> as "Aurora" with the password "Sommer-2026!"
      When <reader> opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert | 100      | +1       | 2     |
        | Handwerksmaterial | Salz        |          |          | 30    |
        | Edelsteine        | Kristall    |          |          | 3     |
      And the stock page shows the Gildenlager holding exactly:
        | Kategorie  | Gegenstand | Qualität | Variante | Menge |
        | Edelsteine | Kristall   |          |          | 240   |

      Examples:
        | who                            | login                                                                                                          | chooser    | reader login                 | reader           |
        | a trader                       | Boreas's account has the role "trader" and a member has logged in as "Boreas" with the password "Winter-2026!" | the member | another member has logged in | the other member |
        | an account with the admin role | Boreas's account has the role "admin" and the admin has logged in as "Boreas" with the password "Winter-2026!" | the admin  | a member has logged in       | the member       |
        | the admin key's login          | the admin has logged in as "admin" with the admin key the service's log names                                  | the admin  | a member has logged in       | the member       |

    Scenario: The last choice for an item counts, whatever threshold the item gets or loses after it
      After the last choice "Eisenbarren" gets a threshold and loses it, and "Zwirn" gets one.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Kurzschwert | 80       |          | ja     |
        | Eisenbarren |          |          | nein   |
        | Zwirn       |          |          | ja     |
        | Salz        |          |          | nein   |
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Kurzschwert | 80       |          | nein   |
        | Eisenbarren |          |          | ja     |
        | Zwirn       |          |          | nein   |
        | Salz        |          |          | ja     |
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
        | Zwirn       |          |          | 100      |
      And the member has saved the threshold of "Eisenbarren" with an empty field on the page "Schwellen"
      When the member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Rohstoffe         | Eisenbarren |          |          | 400   |
        | Handwerksmaterial | Salz        |          |          | 30    |

    Scenario: A choice stays when its item leaves the stock, and holds when the item comes back
      The reading of 04.01. finds only "Salz" in the Stadtlager; the reading of 05.01. finds
      "Eisenbarren" and "Zwirn" there again.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Eisenbarren |          |          | ja     |
        | Zwirn       |          |          | nein   |
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 30    |
      And the daily collection ran at 04.01.2026 05:00
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Rohstoffe         | Eisenbarren |          |          | 200   |
        | Handwerksmaterial | Zwirn       |          |          | 10    |
        | Handwerksmaterial | Salz        |          |          | 30    |
      And the daily collection ran at 05.01.2026 05:00
      When the member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Rohstoffe         | Eisenbarren |          |          | 200   |
        | Handwerksmaterial | Salz        |          |          | 30    |

    Scenario: A choice made before a restart of the service holds after it
      A restart ends every login, so Boreas logs in again after it.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand | Qualität | Variante | Zeigen |
        | Zwirn      |          |          | nein   |
      And the service has been restarted since
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      When the member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 30    |

    Scenario: After a failed reading a trader's choices for items of the older stock change what the stock page shows
      Given Boreas's account has the role "trader"
      And the daily collection ran at 04.01.2026 05:00 and could not read the guild's stock
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Eisenbarren |          |          | ja     |
        | Zwirn       |          |          | nein   |
      When the member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Rohstoffe         | Eisenbarren |          |          | 400   |
        | Handwerksmaterial | Salz        |          |          | 30    |

  Rule: The page "Schwellen" shows for each item of the stock whether the stock page shows it

    Scenario: "Zeigen" on the page "Schwellen" tells for each item of the stock whether the stock page shows it, chosen for or not, and is empty for an item no storage holds
      The reading of 04.01. finds neither "Eisenbarren", which Boreas put on the stock page, nor the
      "Kurzschwert" of quality 80, for which nobody chose; the page "Schwellen" offers both for their
      thresholds alone. "Kristall" stays in the Gildenlager.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
        | Kurzschwert | 80       |          | 1        |
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Eisenbarren |          |          | ja     |
        | Kurzschwert | 100      | +1       | ja     |
        | Zwirn       |          |          | nein   |
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert | 100      | +1       | 2     |
        | Schwerter         | Kurzschwert | 100      |          | 1     |
        | Handwerksmaterial | Zwirn       |          |          | 50    |
        | Handwerksmaterial | Salz        |          |          | 30    |
      And the daily collection ran at 04.01.2026 05:00
      When the member opens the page "Schwellen"
      Then the page "Schwellen" shows for the stock page exactly:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Eisenbarren |          |          |        |
        | Kristall    |          |          | nein   |
        | Kurzschwert | 100      | +1       | ja     |
        | Kurzschwert | 100      |          | nein   |
        | Kurzschwert | 80       |          |        |
        | Salz        |          |          | ja     |
        | Zwirn       |          |          | nein   |

  Rule: The service takes a choice only for an item a storage holds, and a choice it refuses changes nothing

    Scenario Outline: A choice <what>, sent by a trader's client skipping the page, is refused <reason>
      The reading of 04.01. finds no "Eisenbarren" in either storage; the page "Schwellen" offers it
      for its threshold alone.

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter         | Kurzschwert | 100      |          | 1     |
        | Handwerksmaterial | Zwirn       |          |          | 50    |
      And the daily collection ran at 04.01.2026 05:00
      And a client has logged in as "Boreas" with the password "Winter-2026!"
      When the client <request> with its login, skipping the page
      Then the operator finds the request refused <reason>

      Examples:
        | what                                      | request                                            | reason                              |
        | for an item the guild never held          | puts "Unobtainium" on the stock page               | for naming an item no storage holds |
        | for an item that only holds a threshold   | puts "Eisenbarren" on the stock page               | for naming an item no storage holds |
        | for a quality of an item no storage holds | puts "Kurzschwert" of quality 90 on the stock page | for naming an item no storage holds |
        | that is no choice at all                  | sends something that is no choice at all           | as unreadable                       |

    Scenario Outline: A refused choice <how>, skipping the page "Schwellen", changes nothing the stock page shows
      Aurora's account has the role "member". The reading of 04.01. finds "Unobtainium", which no
      earlier reading held.

      Given Boreas's account has the role "trader"
      And a client logged in as "<name>" with the password "<password>" has asked with its login to <asked>
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Rohstoffe         | Eisenbarren |          |          | 400   |
        | Handwerksmaterial | Zwirn       |          |          | 50    |
        | Handwerksmaterial | Salz        |          |          | 30    |
        | Handwerksmaterial | Unobtainium |          |          | 4     |
      And the daily collection ran at 04.01.2026 05:00
      When a member opens the stock page
      Then the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn       |          |          | 50    |
        | Handwerksmaterial | Salz        |          |          | 30    |
        | Handwerksmaterial | Unobtainium |          |          | 4     |

      Examples:
        | how                                                    | name   | password     | asked                                 |
        | by a member's login to put an item on the stock page   | Aurora | Sommer-2026! | put "Eisenbarren" on the stock page   |
        | by a member's login to take an item off the stock page | Aurora | Sommer-2026! | take "Zwirn" off the stock page       |
        | by a trader's login for an item no storage holds yet   | Boreas | Winter-2026! | take "Unobtainium" off the stock page |

  Rule: A choice changes only what the storages' tables show

    Scenario: Items under their threshold stand under "Nachkaufen" although the storages' tables leave them out, one a trader took off and one that is no Handwerksmaterial
      Nobody has chosen for "Eisenbarren".

      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Eisenbarren |          |          | 600      |
        | Zwirn       |          |          | 100      |
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand | Qualität | Variante | Zeigen |
        | Zwirn      |          |          | nein   |
      When the member opens the stock page
      Then the stock page shows under "Nachkaufen" exactly:
        | Gegenstand  | Qualität | Variante | Bestand | Schwelle |
        | Eisenbarren |          |          | 400     | 600      |
        | Zwirn       |          |          | 50      | 100      |
      And the stock page shows the Stadtlager holding exactly:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 30    |

    Scenario: An item a trader has taken off the stock page stays in the service's answer to programs
      Given Boreas's account has the role "trader"
      And a member has logged in as "Boreas" with the password "Winter-2026!"
      And the member has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand | Qualität | Variante | Zeigen |
        | Zwirn      |          |          | nein   |
      When the operator asks the service for the guild's newest stock
      Then the operator finds 50 "Zwirn" in the Stadtlager in that answer
