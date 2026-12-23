Feature: A stock's course over time
  The stock page shows what the guild held at its newest stock reading ("The guild's stock page").
  An item of that page opens its course: how much of it the Stadtlager and the Gildenlager each
  held at every reading the service kept, so the guild sees whether a stock runs down or grows. An
  item opens its course from its row in a storage's table and from its row under "Nachkaufen"
  ("Restock thresholds and their warnings"); the course stands on the stock page itself, right
  under that row, headed "Verlauf:" and the item. A course belongs to an item with its quality and
  its variant, as the reading keeps them; the game's category is no part of that, so a reading kept
  before the service read the categories counts like any other. A course always covers both
  storages, whichever table it was opened from. It lists each reading under "Zeitpunkt", the moment
  the reading started, with the quantity in the "Stadtlager" and in the "Gildenlager", and above
  the list a chart draws the same quantities as one line per storage and names its scale at its
  ends alone: 0 and the highest quantity it shows, the first and the last moment it shows. A
  reading is kept whole or not at all, so a kept reading without the item counts 0, while a reading
  that failed kept nothing ("A stock reading that fails") and is no reading of the course: it has
  no row and no point, only a wider distance between its neighbours, over which the lines run
  straight on, and never counts 0. What the page says of a failed last reading is in "The guild's
  stock page". A course first shows the "Letzte 30 Tage", counted back from the newest kept reading
  and not from today, so a stock that has not been read for long still shows its last course;
  "Alles" shows every kept reading, until the course is closed or another is opened. A list that
  shows "exactly" some readings shows these and no others. Where a scenario names no stock, the
  game's storages hold nothing and its Gildenkasse 0 Gold. Out of scope here: the course of the
  Gildenkasse; the course of an item without a row on the stock page, such as one that left both
  storages and has no threshold; a course of both storages added together; a trend, an average or a
  forecast; a mark at the moments of failed readings, of which the service keeps only the last one;
  a link that leads to a course; a count of the opened courses in the usage records; and a page per
  item.

  Rule: The course shows the quantity in each storage at every kept reading, with its moment

    @wip
    Scenario: A member sees how much of an item each storage held at every reading, the newest first, and both storages as lines in the chart
      Between the first and the second reading 500 "Zwirn" moved from the Stadtlager to the
      Gildenlager, which held none before.

      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 1500  |
      And the game's Gildenlager holds nothing
      And the daily collection ran at 01.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 1000  |
      And after that collection the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 500   |
      And the daily collection ran at 02.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 1200  |
      And the daily collection ran at 03.01.2026 05:00
      When a member opens the course of "Zwirn" from the Stadtlager
      Then the course is headed "Verlauf: Zwirn"
      And the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 03.01.2026 05:00 | 1.200      | 500         |
        | 02.01.2026 05:00 | 1.000      | 500         |
        | 01.01.2026 05:00 | 1.500      | 0           |
      And the course's chart draws a line "Stadtlager" and a line "Gildenlager" through exactly these points, from left to right:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 01.01.2026 05:00 | 1.500      | 0           |
        | 02.01.2026 05:00 | 1.000      | 500         |
        | 03.01.2026 05:00 | 1.200      | 500         |

    @wip
    Scenario: The chart places a reading by its moment and its quantity, so the lines run a longer way over a night whose reading failed
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 200   |
      And the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 100   |
      And the daily collection ran at 01.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the daily collection ran at 02.01.2026 05:00
      And the daily collection ran at 03.01.2026 05:00 and could not read the guild's stock
      And the daily collection ran at 04.01.2026 05:00
      When a member opens the course of "Zwirn" from the Gildenlager
      Then the chart's points of 02.01.2026 05:00 and 04.01.2026 05:00 stand twice as far apart as those of 01.01.2026 05:00 and 02.01.2026 05:00
      And at 01.01.2026 05:00 the chart's point of the Gildenlager stands half as high above the line of 0 as the point of the Stadtlager
      And at 02.01.2026 05:00 the chart's point of the Gildenlager stands twice as high above the line of 0 as the point of the Stadtlager
      And between 02.01.2026 05:00 and 04.01.2026 05:00 both lines run straight on, with no point between

    Scenario Outline: "Kurzschwert" <which> has a course of its own, opened from <table>
      Given the game's Stadtlager holds:
        | Kategorie | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter | Kurzschwert | 100      | +1       | 2     |
        | Schwerter | Kurzschwert | 100      |          | 3     |
        | Schwerter | Kurzschwert | 80       |          | 4     |
      And the game's Gildenlager holds:
        | Kategorie | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter | Kurzschwert | 100      | +1       | 10    |
        | Schwerter | Kurzschwert | 100      |          | 20    |
        | Schwerter | Kurzschwert | 80       |          | 30    |
      And the daily collection ran at 01.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Kategorie | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter | Kurzschwert | 100      | +1       | 5     |
        | Schwerter | Kurzschwert | 100      |          | 6     |
        | Schwerter | Kurzschwert | 80       |          | 7     |
      And after that collection the game's Gildenlager holds:
        | Kategorie | Gegenstand  | Qualität | Variante | Menge |
        | Schwerter | Kurzschwert | 100      | +1       | 40    |
        | Schwerter | Kurzschwert | 100      |          | 50    |
        | Schwerter | Kurzschwert | 80       |          | 60    |
      And the daily collection ran at 02.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has chosen on the page "Schwellen" what the stock page shows:
        | Gegenstand  | Qualität | Variante | Zeigen |
        | Kurzschwert | 100      | +1       | ja     |
        | Kurzschwert | 100      |          | ja     |
        | Kurzschwert | 80       |          | ja     |
      And the admin has set these thresholds on the page "Schwellen":
        | Gegenstand  | Qualität | Variante | Schwelle |
        | Kurzschwert | 100      | +1       | 100      |
        | Kurzschwert | 100      |          | 100      |
        | Kurzschwert | 80       |          | 100      |
      When the admin opens the course of "Kurzschwert" <which> from <table>
      Then the course is headed "<heading>"
      And the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 02.01.2026 05:00 | <second>   | <second G>  |
        | 01.01.2026 05:00 | <first>    | <first G>   |

      Examples:
        | which                       | table           | heading                     | first | first G | second | second G |
        | of quality 100 with "+1"    | "Nachkaufen"    | Verlauf: Kurzschwert 100 +1 | 2     | 10      | 5      | 40       |
        | of quality 100 without "+1" | the Gildenlager | Verlauf: Kurzschwert 100    | 3     | 20      | 6      | 50       |
        | of quality 80 without "+1"  | the Stadtlager  | Verlauf: Kurzschwert 80     | 4     | 30      | 7      | 60       |

    Scenario: A reading without the item counts 0, the newest one included, and a reading that failed is not listed
      The guild held "Zwirn" on 02.01. only; on 03.01. the stock could not be read. No storage's
      table lists "Zwirn" any more, so its row stands under "Nachkaufen" alone.

      Given the game's Stadtlager holds nothing
      And the game's Gildenlager holds nothing
      And the daily collection ran at 01.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the daily collection ran at 02.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has set these thresholds on the page "Schwellen":
        | Gegenstand | Qualität | Variante | Schwelle |
        | Zwirn      |          |          | 60       |
      And the daily collection ran at 03.01.2026 05:00 and could not read the guild's stock
      And after that collection the game's Stadtlager holds nothing
      And the daily collection ran at 04.01.2026 05:00
      When the admin opens the course of "Zwirn" from "Nachkaufen"
      Then the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 04.01.2026 05:00 | 0          | 0           |
        | 02.01.2026 05:00 | 50         | 0           |
        | 01.01.2026 05:00 | 0          | 0           |

    @wip
    Scenario: An item gone for more than 30 days still has a chart, with both lines at 0
      The guild last held "Zwirn" on 01.01., 45 days before the newest reading. A login lasts 7 days,
      so the admin logs in anew before opening the course.

      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the game's Gildenlager holds nothing
      And the daily collection ran at 01.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has set these thresholds on the page "Schwellen":
        | Gegenstand | Qualität | Variante | Schwelle |
        | Zwirn      |          |          | 60       |
      And after that collection the game's Stadtlager holds nothing
      And the daily collection ran at 31.01.2026 05:00
      And the daily collection ran at 15.02.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      When the admin opens the course of "Zwirn" from "Nachkaufen"
      Then the course's chart draws a line "Stadtlager" and a line "Gildenlager" through exactly these points, from left to right:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 31.01.2026 05:00 | 0          | 0           |
        | 15.02.2026 05:00 | 0          | 0           |
      And the only quantity the course's chart names is 0

    Scenario: A course includes the readings kept before the service read the game's categories
      Given the service holds the stock of 01.01.2026 05:00, kept before it read the game's categories, with 0 Gold in the Gildenkasse, holding:
        | Lager       | Gegenstand | Qualität | Variante | Menge |
        | Stadtlager  | Zwirn      |          |          | 50    |
        | Gildenlager | Zwirn      |          |          | 20    |
      And the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 40    |
      And the game's Gildenlager holds nothing
      And the daily collection ran at 02.01.2026 05:00
      When a member opens the course of "Zwirn" from the Stadtlager
      Then the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 02.01.2026 05:00 | 40         | 0           |
        | 01.01.2026 05:00 | 50         | 20          |

    @wip
    Scenario Outline: With a single reading <where>, the course says so and draws no chart
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the game's Gildenlager holds nothing
      And <before>
      And the daily collection ran at 15.02.2026 05:00
      When a member opens the course of "Zwirn" from the Stadtlager
      Then the course reads "In diesem Zeitraum wurde der Bestand nur einmal gelesen."
      And the course draws no chart
      And the course offers "Letzte 30 Tage" and "Alles" as its "Zeitraum"
      And the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 15.02.2026 05:00 | 50         | 0           |

      Examples:
        | where               | before                                       |
        | ever kept           | no collection has ever run                   |
        | in the last 30 days | the daily collection ran at 01.01.2026 05:00 |

  @wip
  Rule: The course first shows the last 30 days before the newest reading, and every reading on request

    The reading of 01.01. at 04:59 lies 30 days and one minute before the newest one, of 31.01. at
    05:00, and the reading of 01.01. at 05:00 exactly 30 days. The oldest reading found the most,
    2.000 in the Gildenlager; without it the most is 1.500, in the Stadtlager from 15.01. on, so the
    chart's scale tells too which readings it shows. The stock could not be read on 15.02.; counted
    back from that day, the last 30 days would hold the newest reading alone.

    Background:
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 1000  |
        | Handwerksmaterial | Salz       |          |          | 30    |
      And the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 2000  |
      And the daily collection ran at 01.01.2026 04:59
      And after that collection the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the daily collection ran at 01.01.2026 05:00
      And after that collection the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 1500  |
        | Handwerksmaterial | Salz       |          |          | 30    |
      And the daily collection ran at 15.01.2026 05:00
      And the daily collection ran at 31.01.2026 05:00
      And the daily collection ran at 15.02.2026 05:00 and could not read the guild's stock

    Scenario: A course opens on "Letzte 30 Tage", a reading exactly 30 days before the newest included and one a minute older left out
      When a member opens the course of "Zwirn" from the Stadtlager
      Then the course shows its "Zeitraum" as "Letzte 30 Tage"
      And the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 31.01.2026 05:00 | 1.500      | 50          |
        | 15.01.2026 05:00 | 1.500      | 50          |
        | 01.01.2026 05:00 | 1.000      | 50          |
      And the course's chart draws a line "Stadtlager" and a line "Gildenlager" through exactly these points, from left to right:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 01.01.2026 05:00 | 1.000      | 50          |
        | 15.01.2026 05:00 | 1.500      | 50          |
        | 31.01.2026 05:00 | 1.500      | 50          |
      And the only quantities the course's chart names are 0 at its foot and 1.500 at its top
      And the only moments the course's chart names are 01.01.2026 05:00 below its left end and 31.01.2026 05:00 below its right end

    Scenario: Switched to "Alles", the course shows every kept reading, in the list and in the chart
      Given a member has opened the course of "Zwirn" from the Stadtlager
      When the member switches the course to "Alles"
      Then the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 31.01.2026 05:00 | 1.500      | 50          |
        | 15.01.2026 05:00 | 1.500      | 50          |
        | 01.01.2026 05:00 | 1.000      | 50          |
        | 01.01.2026 04:59 | 1.000      | 2.000       |
      And the course's chart draws a line "Stadtlager" and a line "Gildenlager" through exactly these points, from left to right:
        | Zeitpunkt        | Stadtlager | Gildenlager |
        | 01.01.2026 04:59 | 1.000      | 2.000       |
        | 01.01.2026 05:00 | 1.000      | 50          |
        | 15.01.2026 05:00 | 1.500      | 50          |
        | 31.01.2026 05:00 | 1.500      | 50          |
      And the only quantities the course's chart names are 0 at its foot and 2.000 at its top
      And the only moments the course's chart names are 01.01.2026 04:59 below its left end and 31.01.2026 05:00 below its right end

    Scenario Outline: A switch to "Alles" holds for the open course only, and <next> opens on "Letzte 30 Tage"
      Given a member has opened the course of "Zwirn" from the Stadtlager
      And the member has switched the course to "Alles"
      And the member has <meanwhile>
      When the member opens the course of "<item>" from the Stadtlager
      Then the course shows its "Zeitraum" as "Letzte 30 Tage"
      And the course lists exactly these readings, in this order:
        | Zeitpunkt        | Stadtlager | Gildenlager   |
        | 31.01.2026 05:00 | <later>    | <Gildenlager> |
        | 15.01.2026 05:00 | <later>    | <Gildenlager> |
        | 01.01.2026 05:00 | <first>    | <Gildenlager> |

      Examples:
        | next                                | meanwhile            | item  | first | later | Gildenlager |
        | the same item's course, once closed | closed the course    | Zwirn | 1.000 | 1.500 | 50          |
        | another item's course               | left the course open | Salz  | 30    | 30    | 0           |

  Rule: A course opens on the stock page, under the row it was opened from, one at a time

    Scenario Outline: A course opened from <table> stands right under the item's row there
      "Zwirn" has a row in all three tables: the storages hold 50 and 20, together 70, under its
      threshold of 100.

      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 20    |
      And the daily collection ran at 01.01.2026 05:00
      And the admin has logged in as "admin" with the admin key the service's log names
      And the admin has set these thresholds on the page "Schwellen":
        | Gegenstand | Qualität | Variante | Schwelle |
        | Zwirn      |          |          | 100      |
      When the admin opens the course of "Zwirn" from <table>
      Then the stock page shows one course, that of "Zwirn", right under its row <place>

      Examples:
        | table           | place              |
        | the Stadtlager  | in the Stadtlager  |
        | the Gildenlager | in the Gildenlager |
        | "Nachkaufen"    | under "Nachkaufen" |

    Scenario: Opening another item's course closes the one that was open, in another table too
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the game's Gildenlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Salz       |          |          | 30    |
      And the daily collection ran at 01.01.2026 05:00
      And a member has opened the course of "Zwirn" from the Stadtlager
      When the member opens the course of "Salz" from the Gildenlager
      Then the stock page shows the course of "Salz", and no other

    Scenario: A member closes a course
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the daily collection ran at 01.01.2026 05:00
      And a member has opened the course of "Zwirn" from the Stadtlager
      When the member closes the course
      Then the stock page shows no course

    Scenario: A course that cannot be loaded says so, and the stock stays on the page
      Given the game's Stadtlager holds:
        | Kategorie         | Gegenstand | Qualität | Variante | Menge |
        | Handwerksmaterial | Zwirn      |          |          | 50    |
      And the daily collection ran at 01.01.2026 05:00
      And the course of an item cannot be loaded
      When a member opens the course of "Zwirn" from the Stadtlager
      Then the course reads "Die Daten konnten nicht geladen werden. Bitte später erneut versuchen."
      And the stock page shows the Stadtlager holding exactly:
        | Gegenstand | Qualität | Variante | Menge |
        | Zwirn      |          |          | 50    |
