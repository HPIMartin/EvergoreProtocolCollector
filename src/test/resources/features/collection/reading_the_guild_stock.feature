Feature: Reading the guild's stock with every collection
  With every collection, the daily one and one the admin starts on the admin page, the service reads
  after the protocols and their recompute, whether or not they succeeded, what the game's two storages
  in the guild's town hold, the Stadtlager and the Gildenlager, and the gold the Gildenkasse holds,
  and keeps each reading with its moment, so a stock is read and never computed from the protocols. A
  reading names, per storage, each item under the name the game writes, a blueprint with its "
  (Plan)", with its quality and its variant ("+1") where the game gives them, with the category the
  game lists it under where the game counts it under one, and the quantity summed over the game's rows; a row's owner and its access mark are not kept. Unlike the protocols, where
  "+1" counts as the same item without the mark ("Reading the entries of the game's protocols"), the
  stock keeps an item with "+1" apart from the same item without it. Gear has a quality, a good has
  none. Its moment is the moment the reading starts; in these scenarios the protocols and their
  recompute take no time, so a reading starts at its collection's moment unless a scenario says
  otherwise. The Gildenkasse's balance is what the game shows, not the overview's "Gildenbank", which
  is the gold paid in less the gold taken out since the first protocol. How the names are recognised
  is in "The names in the guild's stock"; a reading that fails is in "A stock reading that fails".
  Every login reads the stock through the service's interface for programs; the operator asks with the
  admin key unless a scenario says otherwise. A stock that "holds exactly" some rows holds these and
  no others, in any order; an empty cell is a quality or a variant the item does not have, and a
  table without a "Kategorie" column claims nothing about the categories. The
  scenarios give every time as German wall-clock time; the operator's request and the service's answer
  write it in UTC, so 02.01.2026 05:00 reads 2026-01-02T04:00:00Z. Where a scenario names no stock,
  the game's storages hold nothing and its Gildenkasse 0 Gold, and the reading succeeds. Out of scope
  here: the restock thresholds and the trader role.

  Rule: A collection keeps the stock it reads, with its moment

    Scenario: Rows of one item are added together per quality and variant, and the answer names no owner and no access mark
      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge | Besitzer      | Zugriff           |
        | Kurzschwert | 100      | +1       | 1     | Aurora        | Lagerzugriff      |
        | Kurzschwert | 100      | +1       | 2     | Boreas        | Kein Lagerzugriff |
        | Kurzschwert | 100      |          | 1     | Aurora        | Kein Lagerzugriff |
        | Kurzschwert | 80       |          | 1     | Kein Besitzer | Kein Lagerzugriff |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 0 Gold
      And the daily collection ran at 02.01.2026 05:00
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at 02.01.2026 05:00 with 0 Gold in the Gildenkasse, holding exactly:
        | Lager      | Gegenstand  | Qualität | Variante | Menge |
        | Stadtlager | Kurzschwert | 100      | +1       | 3     |
        | Stadtlager | Kurzschwert | 100      |          | 1     |
        | Stadtlager | Kurzschwert | 80       |          | 1     |
      And the operator finds none of "Aurora", "Boreas", "Kein Besitzer" and "Lagerzugriff" in that answer

    Scenario: Empty storages are kept as a stock without items
      Given the game's Stadtlager holds nothing
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at 02.01.2026 05:00 with 2500 Gold in the Gildenkasse and no item

    Scenario Outline: A reading keeps the moment it started, after the protocols, not the moment it ended, on <surface>
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 12    |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00, its protocols and their recompute taking 2 minutes and its reading of the stock 3 minutes
      When <asking>
      Then <reader> finds the stock read 2 minutes after that collection started, with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager      | Gegenstand | Qualität | Variante | Menge |
        | Stadtlager | Zwirn      |          |          | 12    |

      Examples:
        | surface              | asking                                                     | reader       |
        | the service's answer | the operator asks the service for the guild's newest stock | the operator |

      Examples: the stock page, which gives the moment under "Stand", the gold as "Gildenkasse: 2.500 Gold" and each storage in a table of its own ("The guild's stock page")
        | surface        | asking                        | reader     |
        | the stock page | a member opens the stock page | the member |

    Scenario Outline: A collection whose <step> failed still keeps the stock
      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And <trouble>
      And the daily collection ran at 02.01.2026 05:00
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at 02.01.2026 05:00 with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager      | Gegenstand  | Qualität | Variante | Menge |
        | Stadtlager | Eisenbarren |          |          | 12    |

      Examples:
        | step                     | trouble                             |
        | read of the protocols    | the game's protocols cannot be read |
        | recompute of the figures | the guild's figures cannot be saved |

  Rule: A reading keeps the category the game lists each item under
    The category is the game's own heading in its storage list, not the kind the price list gives an
    item: "Eisenbarren" stands under "Rohstoffe", ammunition for bows under "Munition - Bögen", and a
    blueprint under "Baupläne", whatever it makes. An empty "Kategorie" is an item the game
    counts under no category, or an item of a stock or a storage kept without categories.

    Scenario Outline: <which> keeps every item of both storages under the game's name and category, and the Gildenkasse's balance
      Given the game's Stadtlager holds:
        | Kategorie               | Gegenstand                 | Qualität | Variante | Menge |
        | Schwerter               | Kurzschwert                | 100      | +1       | 2     |
        | Schwerter [2H]          | Bastardschwert [2H]        | 100      | +1       | 1     |
        | Äxte                    | Streitaxt des Wegelagerers | 100      |          | 1     |
        | Leichte Rüstung (Stoff) | Leinen-Schuhe              | 100      |          | 1     |
        | Rohstoffe               | Eisenbarren                |          |          | 12    |
        | Handwerksmaterial       | Zwirn                      |          |          | 5     |
        | Handwerksmaterial       | Unobtainium                |          |          | 4     |
        | Edelsteine              | Kristall                   |          |          | 3     |
        | Munition - Bögen        | Mystischer Pfeil           |          |          | 7     |
      And the game's Gildenlager holds:
        | Kategorie            | Gegenstand              | Qualität | Variante | Menge |
        | Edelsteine           | Kristall                |          |          | 250   |
        | Baupläne             | Kristall-Schwert (Plan) |          |          | 2     |
        | Munition - Armbrüste | Mystischer Bolzen       |          |          | 9     |
      And the game's Gildenkasse holds 2500 Gold
      And <collection>
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at <moment> with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager       | Kategorie               | Gegenstand                 | Qualität | Variante | Menge |
        | Stadtlager  | Schwerter               | Kurzschwert                | 100      | +1       | 2     |
        | Stadtlager  | Schwerter [2H]          | Bastardschwert [2H]        | 100      | +1       | 1     |
        | Stadtlager  | Äxte                    | Streitaxt des Wegelagerers | 100      |          | 1     |
        | Stadtlager  | Leichte Rüstung (Stoff) | Leinen-Schuhe              | 100      |          | 1     |
        | Stadtlager  | Rohstoffe               | Eisenbarren                |          |          | 12    |
        | Stadtlager  | Handwerksmaterial       | Zwirn                      |          |          | 5     |
        | Stadtlager  | Handwerksmaterial       | Unobtainium                |          |          | 4     |
        | Stadtlager  | Edelsteine              | Kristall                   |          |          | 3     |
        | Stadtlager  | Munition - Bögen        | Mystischer Pfeil           |          |          | 7     |
        | Gildenlager | Edelsteine              | Kristall                   |          |          | 250   |
        | Gildenlager | Baupläne                | Kristall-Schwert (Plan)    |          |          | 2     |
        | Gildenlager | Munition - Armbrüste    | Mystischer Bolzen          |          |          | 9     |

      Examples:
        | which                                  | collection                                                                                            | moment           |
        | The daily collection                   | the daily collection ran at 02.01.2026 05:00                                                          | 02.01.2026 05:00 |
        | A collection started on the admin page | the admin started a collection on the admin page at 02.01.2026 13:00 and that collection has finished | 02.01.2026 13:00 |

    Scenario: An item the game counts under no category is kept without one, and every other item keeps its own
      The game lists practice pieces before all other items and counts them in its total, but under
      none of its categories; their rows name neither a kind nor a quality.

      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand                 | Qualität | Variante | Menge |
        |                   | Übungsstück-Adamantrüstung |          | +1       | 3     |
        | Schwerter         | Kurzschwert                | 100      | +1       | 2     |
        | Handwerksmaterial | Zwirn                      |          |          | 5     |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at 02.01.2026 05:00 with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager      | Kategorie         | Gegenstand                 | Qualität | Variante | Menge |
        | Stadtlager |                   | Übungsstück-Adamantrüstung |          | +1       | 3     |
        | Stadtlager | Schwerter         | Kurzschwert                | 100      | +1       | 2     |
        | Stadtlager | Handwerksmaterial | Zwirn                      |          |          | 5     |

    Scenario: A stock kept before the service read the game's categories is answered without them
      Given the service holds the stock of 02.01.2026 05:00, kept before it read the game's categories, with 2500 Gold in the Gildenkasse, holding:
        | Lager       | Gegenstand | Qualität | Variante | Menge |
        | Stadtlager  | Zwirn      |          |          | 50    |
        | Gildenlager | Kristall   |          |          | 240   |
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at 02.01.2026 05:00 with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager       | Kategorie | Gegenstand | Qualität | Variante | Menge |
        | Stadtlager  |           | Zwirn      |          |          | 50    |
        | Gildenlager |           | Kristall   |          |          | 240   |

  @wip
  Rule: Categories that do not fit a storage's rows cost that storage its categories, never its stock
    Above a storage's rows the game counts them per category, and most rows name their item's kind
    themselves, such as "Rohstoff" for an item under "Rohstoffe". A row left out of the categories fits
    only where it names no kind, as a practice piece's; one item under two categories of a storage
    does not fit either.

    Scenario Outline: When <misfit>, the reading keeps the <storage>'s items without categories and the other storage's with theirs
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand  | Qualität | Variante | Menge |
        | Rohstoffe         | Eisenbarren |          |          | 12    |
        | Handwerksmaterial | Zwirn       |          |          | 5     |
      And the game's Gildenlager holds:
        | Kategorie  | Gegenstand | Qualität | Variante | Menge |
        | Edelsteine | Kristall   |          |          | 250   |
      And the game's Gildenkasse holds 2500 Gold
      And <misfit>
      And the daily collection ran at 02.01.2026 05:00
      When the operator asks the service for the guild's newest stock
      Then the operator finds the stock read at 02.01.2026 05:00 with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager       | Kategorie     | Gegenstand  | Qualität | Variante | Menge |
        | Stadtlager  | <Eisenbarren> | Eisenbarren |          |          | 12    |
        | Stadtlager  | <Zwirn>       | Zwirn       |          |          | 5     |
        | Gildenlager | <Kristall>    | Kristall    |          |          | 250   |
      And the operator finds the <storage>, and no other storage, named in the service's log as read without its categories

      Examples:
        | misfit                                                                                                                                         | storage     | Eisenbarren | Zwirn             | Kristall   |
        | the game counts more rows under the Stadtlager's categories than its pages announce                                                            | Stadtlager  |             |                   | Edelsteine |
        | the game counts fewer rows under the Stadtlager's categories than its pages announce, and the row it leaves out names its kind                 | Stadtlager  |             |                   | Edelsteine |
        | the game counts a row of the Stadtlager under another category than the kind the row names                                                     | Stadtlager  |             |                   | Edelsteine |
        | the game splits the Stadtlager's 5 "Zwirn" into a row of 2 under "Rohstoffe" and a row of 3 under "Handwerksmaterial", neither naming its kind | Stadtlager  |             |                   | Edelsteine |
        | the game counts fewer rows under the Gildenlager's categories than its pages announce, and the row it leaves out names its kind                | Gildenlager | Rohstoffe   | Handwerksmaterial |            |

  Rule: An earlier reading stays readable with its moment

    Scenario Outline: Asked for <which>, <surface> answers the stock read at <moment>
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 12    |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 5     |
      And after that collection the game's Gildenkasse holds 3000 Gold
      And the daily collection ran at 03.01.2026 05:00
      When <asking>
      Then <reader> finds the stock read at <moment> with <gold> Gold in the Gildenkasse, holding exactly:
        | Lager      | Gegenstand | Qualität | Variante | Menge      |
        | Stadtlager | Zwirn      |          |          | <quantity> |

      Examples:
        | which                               | surface     | asking                                                                       | reader       | moment           | gold | quantity |
        | the newest stock                    | the service | the operator asks the service for the guild's newest stock                   | the operator | 03.01.2026 05:00 | 3000 | 5        |
        | the stock read at an earlier moment | the service | the operator asks the service for the guild's stock read at 02.01.2026 05:00 | the operator | 02.01.2026 05:00 | 2500 | 12       |

      Examples: the stock page, which gives the moment under "Stand", the gold as "Gildenkasse: 3.000 Gold" and each storage in a table of its own ("The guild's stock page")
        | which            | surface        | asking                        | reader     | moment           | gold | quantity |
        | the newest stock | the stock page | a member opens the stock page | the member | 03.01.2026 05:00 | 3000 | 5        |

    Scenario Outline: The service lists the moment of every reading, newest first, <when>
      Given the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at <first>
      And <second>
      When the operator asks the service for the moments of the guild's stock readings
      Then the operator finds the moments "<moments>"

      Examples:
        | when           | first            | second                                                                                                | moments                            |
        | in winter time | 02.01.2026 05:00 | the daily collection ran at 03.01.2026 05:00                                                          | 03.01.2026 05:00, 02.01.2026 05:00 |
        | in summer time | 15.07.2026 05:00 | the admin started a collection on the admin page at 15.07.2026 13:00 and that collection has finished | 15.07.2026 13:00, 15.07.2026 05:00 |

    Scenario: Before any collection the service lists no moment of a reading
      Given no collection has ever run
      When the operator asks the service for the moments of the guild's stock readings
      Then the operator finds no moment

    Scenario Outline: Asked for a stock <when>, the service answers that it holds no such stock
      Given <state>
      When the operator asks the service for <asked>
      Then the operator finds the answer that no such stock is kept

      Examples:
        | when                                            | state                                        | asked                                                                |
        | before any collection                           | no collection has ever run                   | the guild's newest stock                                             |
        | at a moment one minute after the only reading's | the daily collection ran at 02.01.2026 05:00 | the guild's stock read one minute after the start of that collection |

      Examples: an item's course ("A stock's course over time")
        So an item no reading ever held is told apart from an item the guild held once and holds no
        more, whose course counts 0.

        | when                                                | state                                                                               | asked                                            |
        | through the course of an item that no reading holds | the daily collection ran at 02.01.2026 05:00 and found 12 "Zwirn" in the Stadtlager | the course of "Unobtainium" in the guild's stock |

    Scenario: Asked for the stock at a moment it cannot read, the service answers that the moment cannot be read
      Given the daily collection ran at 02.01.2026 05:00
      When the operator asks the service for the guild's stock read at "gestern"
      Then the operator finds the answer that the moment cannot be read

  Rule: Every login reads the stock

    Scenario Outline: A client with a member's login reads <what>
      Given the guild bank ledger holds:
        | Zeitpunkt        | Avatar | Betrag | Vorgang    |
        | 01.01.2026 12:00 | Aurora | 100    | Einzahlung |
      And the game's Stadtlager holds:
        | Gegenstand  | Qualität | Variante | Menge |
        | Eisenbarren |          |          | 12    |
      And the game's Gildenlager holds nothing
      And the game's Gildenkasse holds 2500 Gold
      And the daily collection ran at 02.01.2026 05:00
      And Aurora has chosen the password "Sommer-2026!"
      When a client logged in as "Aurora" with the password "Sommer-2026!" asks for <what>
      Then the operator finds the stock read at 02.01.2026 05:00 with 2500 Gold in the Gildenkasse, holding exactly:
        | Lager      | Gegenstand  | Qualität | Variante | Menge |
        | Stadtlager | Eisenbarren |          |          | 12    |
      And the operator finds the moments of the guild's stock readings, asked for with Aurora's login, to be "02.01.2026 05:00"

      Examples:
        | what                                       |
        | the guild's newest stock                   |
        | the guild's stock read at 02.01.2026 05:00 |
