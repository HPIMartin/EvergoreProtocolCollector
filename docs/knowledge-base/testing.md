# 06: Testing

## Inventory

| Test | Scope | Style |
|------|-------|-------|
| `SmokeTest` | Boots the real Micronaut `EmbeddedServer`; mocks Selenium (`TestEvergoreDataExtractor extends EvergoreDataExtractor` with `super(null,…)`); points DB at `build/tmp/smokeTest.sqlite` (under the build directory, so rewriting it per run cannot invalidate the `processTestResources` inputs); **resets that file, and its `-journal`/`-wal`/`-shm` sidecars, from `TestConfiguration`'s static initializer**, next to the one place that names the path; sets job delay 0; asserts app starts + the job runs, a row seeded through each repository reads back byte-exact through `/api/v1/avatars` & `/api/v1/avatars/{a}/bank\|storage` (one avatar name per test, so the class is order-independent), unknown path → 4xx, and that the `PageSource` bean resolves to the `SeleniumPageSource` adapter. `@MockBean` for `Configuration`, the hooks, task-exception-handler. | `@MicronautTest` integration / smoke |
| `DashboardBrowserSmokeTest` | The one test that joins the two halves: boots the real server against the fixture DB (real evaluator, stubbed scraper) and drives **headless Firefox** at `/overview` and at a `/avatars/{a}/bank` **deep link**, then reads the rendered rows back through the SPA's `data-testid` hooks. Pins that the bundled SPA really reaches the API and paints its data: the overview shows all three avatars with de-DE grouped totals (`1.500`), its stat header states the guild's four figures (`1.750`, `822`, `120`, `0`, each derived from the fixture rather than from the served header), and the ledger shows its entries newest-first with Berlin wall-clock timestamps and the German transfer names. Everything else proves one half only, since the Vitest suite fakes `HttpGet` and the Java suite stops at the JSON. `assumeTrue`-skipped where no browser is on the `PATH`, like `DockerBrowserSmokeTest`. The `WebDriverWait` is a **hang guard, not a correctness condition**: it waits for a rendered row to exist, so slow hardware waits longer and a never-rendering page fails instead of passing. Registers the orphaned-browser sweep, like every class here that starts a browser. | integration (real browser + real server) |
| `DockerBrowserSmokeTest` | Starts the browser for the **configured** mode (`Configuration.browser` → `Browser.fromString`), loads a `data:` URL and reads an element back, so the scrape path's driver half is covered without the network or the live game. Selenium Manager resolves the driver itself (`~/.cache/selenium`, geckodriver 0.37.1 against Firefox ESR 140); a browser on the `PATH` is the only prerequisite. `assumeTrue`-skipped where none exists: the production image's build stage runs `check` on `eclipse-temurin:25-jdk` and must not gain a browser dependency. Registers the orphaned-browser sweep, like every class here that starts a browser. | integration (real browser, no server) |
| `OrphanedBrowserSweepTest` | Pins `OrphanedBrowserSweep`, the JUnit extension `DashboardBrowserSmokeTest`, `DockerBrowserSmokeTest` and `GameCatalogScrapeCheck` register and the acceptance runner's `@BeforeAll` hook calls: before a class starts a browser of its own it kills the geckodriver and Firefox processes of runs that are gone, then fails that class naming each one with its pid and age. A terminated JVM runs no `finally`, so an interrupted run leaks its browser and nothing says so; each leak holds around a gigabyte while every later build starts a browser of its own and passes. **The name picks the browser processes, ancestry decides which are leftovers**: geckodriver is a child of the JVM that started it and Firefox a child of geckodriver, so a browser with no living JVM among its ancestors belongs to no running test, and a run started beside this one is left alone. A name pattern cannot tell the two apart. The cases plant a copy of `perl` named `geckodriver`, sleeping through `-e 'sleep shift'`, detached through `setsid --fork` for the leftover and started as a direct child for the browser in use, so the two plants differ in ancestry alone. **Not a copy of `sleep`:** the image build's uutils `sleep` picks its tool by its file name, so a copy named `geckodriver` exits at once; `aFakeDriverUnderThisJvmOutlivesTheSettlingTime` and `aDetachedFakeDriverOutlivesTheSettlingTime` pin each plant's lifetime. The failure is self-clearing: it fires once, on the run that finds the leftover, and the run after it is green. **It removes no Firefox profile**: those sit under `build/tmp/browsers` (`BrowserProfileLocationTest`). | integration (real processes, no browser) |
| `BrowserProfileLocationTest` | Pins where a Firefox started through the production `Browser` keeps its profile: under this checkout's own `build/tmp/browsers`, read from the session capability `moz:profile`, and not in the system temp directory. **Why:** geckodriver makes a `rust_mozprofile*` directory per session in its temp directory and removes it only when the session ends cleanly, so in `/tmp` the leftovers of aborted runs add up until it is full (count: `open-questions.md`, 2026-11-28). Every `Test` task of `build.gradle.kts` therefore sets `TMPDIR` to the absolute path of `build/tmp/browsers` and creates the directory before the test JVM starts (`clean` removes `build/`); geckodriver and Firefox inherit it from the JVM, and `clean` or the removal of a worktree takes the leftovers along. The sweep removes none (author decision 2026-11-28, `open-questions.md`). The variable is set on the `Test` tasks alone, never for a whole session: `.devcontainer/agent/build` refuses a `TMPDIR` inside the checkout. Skipped where no firefox is on the `PATH`, like `DockerBrowserSmokeTest`. | integration (real browser) |
| `BrowserChoiceProfileLocationTest` | The same pin for the acceptance runner's own start, `BrowserChoice.start()`, which builds its own driver service (`AcceptanceBrowserStartTest`); skipped on the grid, where the browser runs elsewhere, and where no firefox is on the `PATH`, since `BrowserChoice.start()` aborts the test there. | integration (real browser) |
| `MetaInformationTest` | `MetaInformation<T>` delegates serialize/deserialize to its `MetaInformationKey<T>`. | pure unit |
| `MetaInformationKeyTest` | Pins the `sums_recomputed_at_<avatar>` key: its id, and that it serializes an `Instant` as **epoch millis** and reads that instant back unchanged. The load-bearing case is the Berlin **fall-back hour**: two instants an hour apart that share one wall-clock text serialize differently and read back distinctly, which is exactly what `last_updated`'s wall-clock format cannot do. | pure unit |
| `EntryFactoryTest` | `deduplicates()`: 3 raw lines collapse to 1 item by name+quality; a timestamped headline with no known transfer type is dropped **with a warning**. | pure unit (thin) |
| `EntityParserContractTest` | The parser contract, pinned line by line: headline → entry, `Einzahlung`→`EINLAGERUNG`, withdrawal entries, quality defaulting to 100 when absent, the value-neutral `+1` modifier (ignored, and merged with its unmodified counterpart), quantity merging for same name+quality, separation when quality differs, the `Impressum` terminator, one entry per headline, empty protocol → no entries, and the malformed/out-of-range-date paths (skipped without aborting the ingest, neighbouring entries still parsed, the malformed headline's items **not** folded into the preceding entry, a headline with a single-digit day, month, hour or minute dropped with a warning in the same way, one parameterized case per field, garbled separators and a headline with nothing after its time, while an item line that reads like a date and time (`2000 2026 10:10`, `5 5.2026 1:30 …`) stays an item of its entry and a line shaped almost like a headline (an empty or 3-digit field, a 3- or 5-digit year, a missing or wrong separator before or in the time) opens no entry and is not logged, a warning for **every** dropped block head, whether it fails on the transfer type or on the strict headline match), and the unparseable-item-line path (an amount or quality that is no parseable number skips **that line only**, with a warning; the entry's other items and the neighbouring entries survive), the no-parseable-items path (an entry whose item lines all fail the item regex warns), and the avatar/type-word path (one parameterized case per headline shape: an ASCII-letter suffix, an umlaut suffix, punctuation fencing the type word on both sides, and a headline with no separate type field at all, each minting no entry and warning, while a legitimate avatar name containing a type word still parses). | pure unit |
| `EvergoreItemTest` | The valuation rule, one case per credit tier (mined, hunted, gems, trader goods, the ammunition the market stall sells, ammunition that can only be crafted, crafted, processed raw material), plus an all-items golden-master rule: a withdrawal costs 0.6 of market value for **every** item. Which entries credit in full is pinned by name across the catalog: the goods bought at the market stall and the three sorts the market stall sells, so no other entry can inherit the full credit. Three round-trip cases pin what taking an item out and putting it straight back does, including the 40 % a trader good would earn. The guild's two announced worked examples are their own named cases, read from the recipes: 135 `PFEILE` gain 258 (the announcement's 96 credits them at 60 %), 5 `EISENBARREN` gain 120. Two cases pin the raw stones against the names the game uses and the prices the wiki table records, and `noTwoCatalogEntriesClaimTheSameName` holds the invariant the lookup needs. Catalog-wide rules guard the recipe graph on four fronts: what a recipe may be, what an entry may be worth, what a practice piece consumes, and whether a missing ingredient list means the game does not craft the item or that nobody has read it. On recipe shape, every entry either names what it consumes or says why it cannot, a recipe is unrewritable once published so no reader can poison the catalog for every other test sharing the JVM, and the number of production chains is pinned, so satisfying a rule by deleting a recipe cannot pass unseen. On value, only the deliberately worthless are craftable for nothing, nothing the value guards exclude carries a price of its own, no item whose value is meant to reflect its inputs is worth less than the ingredients its recipe consumes, every craftable is credited at least what its withdrawal charges, only gathered goods sit in a category that credits a deposit nothing, and every piece of equipment is priced in whole hundreds. The practice-piece front exists because the value rules deliberately exempt the deliberately worthless, so without it nothing would judge a practice piece's ingredients at all: each names the material it is trained on, is trained on material its own craft also uses, yields a single piece, and costs its apprentice exactly what withdrawing that material charges. The unread-recipe front pins both the entries that say so and how many there are, and that the two sentinels are types of their own rather than two equal instances of one class. | pure unit |
| `HexagonalArchitectureTest` | ArchUnit guard, four rules: `domain`+`businessLogic` depend on **no** framework/library packages (Micronaut, jakarta, Selenium, ORMLite/SQLite, Jackson, RxJava, Apache Commons, logback/SLF4J, Netty); the `application` use cases stay framework-free too; `application` depends only **inward**; the core (`domain`+`businessLogic`) likewise, and additionally not on `application`. Turns the hexagonal golden rule into a build failure (each rule verified non-vacuous by a temporary deliberate violation: forbidding `java.time` flags 22 core usages, a class literal from `rest.filter` in `Item` fails the core's inward-only rule). | architecture guard (ArchUnit + JUnit 5) |
| `UsageRecordsHoldNoAddressTest` | ArchUnit guard: no class in a `usage` package and none whose name holds "Usage" or "PageLoad" depends on `ClientIp`, so no usage record can carry a network address. | guard (ArchUnit + JUnit 5) |
| `GermanOrderTest` | Pure unit tests for the project's one German collation: an umlaut name sorts where German puts it (`Äxtchen` before `Zunder`), a name occurring twice is listed once, no names give an empty list, an own collator (`ownCollator()`) orders names with hyphen, space and apostrophe as the shared order does, and every call gives a collator of its own, so no two connections queue on one (verified by recorded mutations: Swedish rules, one shared collator). | pure unit |
| `RoundTripOrderTest` | Pure unit tests for the by-avatar-then-item order of round trips and abstentions, pinned with an umlaut avatar (`Ärger` before `Zorn`); the admin page and the health report both use it. | pure unit |
| `AdminStatusControllerTest` | Pure unit tests for the admin status wire: name lists in German order and each name once, round trips and abstentions by avatar then item in German order, and `lastUpdated` served from the stored instant, not from the Berlin minute beside it, in the second pass of the hour the clocks go back. | pure unit |
| `ReportedUseTest` | Pure unit tests over what the page reports as fields: each view, and each option with its figure, column, direction, ledger or step, is read as its usage kind and detail (`<column> <direction>`, `<ledger> <column> <direction>`); an unknown view or option, a missing or extra field, a value the page never offers, a column of the other ledger, and a ledger name that is empty, over 64 code points (64 astral ones are read) or holds a control character (DEL and a C1 control included), U+2028, U+2029, `<` or `>` are refused; every column of the ledger sort (`LedgerSortColumns`, which `SortRequest` reads too) is read, and so is every overview column of `frontend/src/app/overviewSortColumns.test.json`, the list the SPA's `frontend/src/app/App.test.tsx` holds to the column keys of its overview, which names no column the service refuses. | pure unit |
| `KnownAvatarsTest` | Pure unit tests for the single definition of "an avatar the service knows": both ledgers' avatars as one list sorted by **German collation** (`Anna` before `Ärger` before `Zorn`, so an umlaut name does not land behind `Z`), an avatar living in both ledgers named once, both sides sorted **together** rather than the storage side appended, and nobody while neither ledger has rows. Hand-written fakes: `BankRepositoryStub`, `StorageRepositoryStub`. | pure unit |
| `ContributionTest` | Pure unit tests over the four ledger sums and the goods value beside them: `net()` reproduces the **verified** sheet column 5 for the five member rows [google-sheet.md](google-sheet.md) documents (`@CsvSource`, one case per member), `sumOf` adds a collection of contributions into the guild's own and answers `NOTHING` for none at all, and `inWholeGold()` rounds every figure to whole gold once from its exact value, halves away from zero: the net, the storage value and the figure before the guild's share from the exact sums, never from the rounded ones. `GuildShare` carries the two flows between what a deposit credited and what it is worth to the guild, is absent while no recompute has produced them, and a guild total is absent as soon as one avatar's is (an empty guild still answers a share of nothing, which is a sum over no summands rather than an unknown one, and a case tells the two apart). No framework. | pure unit |
| `AvatarContributionsTest` | Pure unit tests over the assembler: all four stored sums of a known avatar are read, an avatar without all four stored sums keeps his entry but has no contribution and no stale instant rather than zeros (whichever of the four is missing, and even when a recompute instant is stored for him, which then dates the last collection for nobody, however new), `total()` is empty while one avatar has none and the sum of all of them otherwise, the German collation order of `KnownAvatars` is kept, and each ledger's newest entry becomes that avatar's last activity while a ledger he never used stays unanswered. Hand-written fakes: `BankRepositoryStub`, `StorageRepositoryStub`, `FakeMetaInformationRepository`. Also pins that one call reads the store through exactly **one** snapshot, and the staleness read on top of it: the newest per-avatar recompute instant is the last collection, a row older than it answers the instant its own sums come from, a row at it answers none, an avatar carrying no recompute instant at all answers none, and over the guild `containsStaleSums` is true exactly when one row lags | pure unit |
| `RoundTripDetectorTest` | Unit tests over `RoundTripDetector.detect`: a trader good withdrawn and deposited again inside the 48-hour window is reported; only the overlapping quantity is reported whichever side is smaller; a deposit exactly at the window boundary still matches, one minute later does not; a deposit matches the oldest open lot still inside the window rather than a newer or an expired one, which a second deposit pins: what the first left of the oldest lot expires, so neither a deleted expiry nor newest-first matching reaches the asserted total; items and avatars are kept apart; a same-minute withdrawal and deposit count as a round trip whatever their order in the input list; the three ammunition sorts the market stall sells are watched like trader goods, while a raw material and an ammunition that can only be crafted are never reported. A deposit of one of the three answers its own sort's open withdrawal first, and only the quantity beyond it counts as crafted and uses up its recipe's trader goods; an open withdrawal of one of them is abstained like any trader good when an unread-recipe deposit arrives. The crafting carve-out: a deposited product whose published recipe consumes the watched item uses up that much of an open withdrawal before a later same-item deposit can match it, so only the restocked share is reported, none at all when the recipe consumes exactly what was withdrawn, and a product the game does not craft between the two moves consumes nothing; a product deposit whose quantity times an ingredient's amount exceeds an `int` still consumes what its recipe used, and a consumption beyond an `int` is refused with an `ArithmeticException`; `staysSilentForACrafterWhoWithdrawsMaterialDepositsTheProductAndRestocksTheMaterial` pins the plain acceptance case. A deposit whose recipe is unread abstains the pair for every item with an open lot at that moment, reported as a `RoundTripAbstention` instead of a `RoundTrip`; an unread deposit with no open lot changes nothing; the abstention is per pair, so an unrelated trader good's own round trip started after the unread deposit is still reported. | pure unit |
| `RoundTripTest` | A `RoundTrip` of zero or a negative quantity is refused where it is built. | pure unit |
| `EvergoreDataEvaluatorTest` | Unit tests covering: bank aggregation (placement + withdrawl sums), storage valuation (craftable item with quantity and partial quality), `Erde-Eibenlanze` resolving by its real in-game spelling, unknown item fallback (zero value + WARN + counted per occurrence into `EvaluationResult`, and empty when everything resolves), the three raw stones valued under the names the game uses, credited nothing and booked as a donation on deposit and charged on withdrawal, with a near-miss spelling staying unknown rather than silently valuing at zero, full recompute (sums start at zero over all stored entries and **overwrite** stale meta values; a second run is idempotent), mid-run-failure self-healing (the failing avatar's own sums are withheld and recover on the next clean run), avatar union across both repos (all keys written per avatar), and `last_updated` being written in Berlin wall-clock time from the application `Clock`, with `last_updated_at` beside it, the run's instant cut to the minute, also in the second pass of the hour the clocks go back. Hand-written fakes: `FakeMetaInformationRepository`, `BankRepositoryStub`, `StorageRepositoryStub`, `LoggerSpy`. Also pins that one run hands the store **one** batch carrying every known avatar's four keys plus `last_updated` and `last_updated_at` (a regression guard against writing per avatar again, which is what let a request read a half-written recompute). Failure isolation: an avatar whose ledger read throws is reported in the `EvaluationResult` and logged at `error` while every healthy avatar still refreshes in the same batch, that avatar's stored sums stay untouched, and the collection timestamp `last_updated` is still stamped on such a run, because it records that a scrape happened rather than that every avatar recomputed. Recompute instants: one run stamps **one** instant for every avatar it refreshed, proven with a hand-written **ticking** `Clock` rather than a fixed one, because a fixed clock cannot tell one call from many, and a clock called per avatar makes every avatar but the last look stale; a second run re-stamps its own single instant. A failing avatar keeps the instant of the last run that reached him; a failing avatar carrying none is left without one when no sums are stored for him, even after an earlier run, and so is one with stored sums while no avatar carries an instant yet; one whose sums are stored is otherwise seeded from the newest instant of the avatars with stored sums, exact to the millisecond across the second pass of the Berlin fall-back hour, never from an instant left on an avatar without sums, never for three of four sums, and as the instant alone; such an avatar stays current until an avatar with stored sums is stamped after the run whose instant seeds him, which can be the seeding run itself; and while a new member's own recompute keeps failing, the guild total stays empty across runs until one reaches him; a stored sum that cannot be read, or an unreadable instant of a failed avatar without sums, stops no run, and the sum is overwritten. Round trips: a same-day trader-good round trip over the ledger is carried in the `EvaluationResult`, a clean ledger carries none, and an avatar whose ledger cannot be read contributes none while a healthy avatar's own round trip is still carried in the same run. | pure unit |
| `ExplanationExamplesTest` | Recomputes every example of the explanation page from its data file, `frontend/src/app/explanation/explanation.json`, which the SPA renders: each movement line is one its example's ledger holds, is priced and credited as the catalog does (and named as bought at the market stall exactly when a deposit is credited in full) and is taken into a figure; each amount of a figure is one of the bank movements of its row (a member's figure taking only that member's movements); each figure's terms are joined by one operator the page writes and take only earlier calculations, each calculation adds up both from left to right and multiplying first, and each figure a calculation ends on is the one the overview would show for the example's ledger, through `EvergoreDataEvaluator.evaluateData()` with the hand-written stubs and `AvatarContributions` (decision 2026-10-14). The data file is a declared input of the `test` task, so a changed example runs the test again. | pure unit |
| `EvergoreDataExtractorTest` | Unit tests covering: parsed bank/storage entries are persisted; a still-visible entry older than the stored max but missing from the database is healed (ingested) via `getAllSince(min scraped timestamp)`; an identical already-stored row (bank and storage) is not duplicated; a scraped identical pair with one already stored ingests only the surplus; two identical scraped rows both survive when neither is stored yet; entries are ingested oldest-first. `FakePageSource` returns canned `PageContents`; capturing extensions of `BankRepositoryStub`/`StorageRepositoryStub` assert the `getAllSince` argument (a wrong argument yields an empty result, so a mutant passing the wrong timestamp is caught). No browser, no framework. | pure unit |
| `MetaInformationSnapshotIsolationTest` | Runs a read **against a recompute that is still open**, on real SQLite and real threads, deterministic via two `CountDownLatch`es (no `sleep`, no wall-clock condition; the `await` timeouts are hang guards only): a key whose `serialize` blocks holds the write transaction open from **inside**, and a read through the **same** repository, the production topology (one per context, on the one `SqliteDatabase`), must see the pre-recompute generation **whole**, then the committed one whole. Verified non-vacuous twice: on one JDBC connection shared by every thread the reader sees `[1, 2]`, the torn read itself, and so it does with the transaction removed from `add`. | adapter integration |
| `ReadWaitsOutAWritersLockTest` | A read through the meta repository that lands on **another connection's `BEGIN EXCLUSIVE`** waits the lock out: it has not answered while the lock is held, and answers the seeded state once the lock is released, instead of failing with `SQLITE_BUSY`. It **waits on the wall clock**, by author decision (a real lock, chosen over an injected short bound and over a `PRAGMA`-only pin): the lock is held for 4 s, so it fails on sqlite-jdbc's implicit 3 s bound with ~1 s to spare and passes ~6 s under the 10 s bound (measured: the read answers after ~4.0 s). The `CountDownLatch` await and the join timeout are hang guards only. Verified non-vacuous: with the writer on `BEGIN IMMEDIATE`, which leaves reads free, the read answers while the lock is held, and only the not-answered assertion catches it. | adapter integration |
| `RefusedCommitTest` | An outside connection's open read transaction on the file makes SQLite refuse the commit of a ledger batch and of a meta `add`, on a busy timeout shortened to 100 ms through `Configuration.getDatabaseBusyTimeout()`, single-threaded and clock-free: each fails with `SQLITE_BUSY`, leaves no transaction behind (another connection takes `BEGIN EXCLUSIVE` without waiting) and none of its rows, neither in the file nor in a read through the service, and the next write is stored. A trigger's `RAISE(ROLLBACK, …)` stands in for a rollback SQLite makes itself, such as on a full disk: the write fails with that cause, not with the commit's `cannot commit - no transaction is active`, keeps that cause as its root with the rollback's own failure attached, and stores nothing. | adapter integration |
| `TransactionLifecycleTest` | `SqliteDatabase` on a pool of the test's own (`GermanOrderConnectionSource`), clock-free: after three committed and three failing transactions the pool manages one connection and keeps none saved on the thread; an `Error` the work throws stores nothing and leaves no transaction; a transaction inside another fails with SQLite's `cannot start a transaction within a transaction` and the outer one stores nothing. Verified non-vacuous by recorded mutations: dropping the release or the clearing of the saved connection fails the pool case, catching only `Exception` the `Error` case, and a nested call that joins the outer transaction the nested case. | adapter integration |
| `TransactionWriteLockTest` | A transaction takes the write lock when it begins, on a busy timeout shortened to 500 ms: while an outside connection holds `BEGIN IMMEDIATE`, the work handed to `inTransaction` never starts and the call fails with `SQLITE_BUSY`, clock-free; an empty ledger batch is no transaction and passes under that lock. | adapter integration |
| `LedgerTimesUnderSummerTimeTest` | The bank ledger with the JVM's default zone set to `Europe/Berlin` for each case, around 25.10.2026, the night the clocks go back: the timestamp column is written by `UtcDateStringType`, whatever ran before; a row stores its instant beside UTC text; both passes of 02:30 read back apart; the ingest window from the second pass leaves the first out; the latest movement and a page newest first take 02:15 in winter time over 02:45 in summer time. | adapter integration |
| `UtcDateStringTypeTest` | The old text column's persister; its cases: [Instants beside their text](#instants-beside-their-text). | pure unit |
| `LedgerReadsTheInstantTest` | Two bank rows whose text and instant disagree (text in January, instant in July; text in August, instant in February): an entry reads back at its instant, a page newest first, the ingest window from 1 March and the latest movement all follow the instants, so no read takes the text. | adapter integration |
| `AvatarSummariesSnapshotTest` | The same guarantee from the response's side, single-threaded: a meta repository whose every snapshot answers a later recompute generation must still yield **one** generation across all rows and the guild total. Pins that the read takes one snapshot for the whole page; a per-avatar snapshot would mix generations again. | pure unit |
| `MetaInformationDatabaseRepositoryTest` | Adapter tests for the meta store's write atomicity: a batch stores every entry, a batch whose last entry cannot be serialized stores **none** of the earlier ones, and a key that already held a value keeps it when the batch it sits in fails. `snapshot` leaves nothing open once it returns (another connection takes `BEGIN EXCLUSIVE` without waiting); verified non-vacuous by a snapshot that reads through an iterator it leaves open. Rollback is the proof that `add` is one transaction, so no reader can observe a half-written recompute; single-threaded and clock-free, no concurrency needed to pin it. A NULL value needs no case here: the column is `NOT NULL`. | adapter integration |
| `DatabaseMigrationTest` | Adapter tests for the Flyway setup on a file database: an empty database ends up with every table, the accounts' and the usage records' included, the usage records with their five columns and an index on `(account_key, at_epoch_millis)`; a database still carrying the pre-Flyway schema keeps **every row byte-for-byte** through the migration; after it, a `NULL` in **every** column of all three tables but the ledgers' instant column is refused with `NOT NULL constraint failed`, and so is a usage record without its account, its time or its kind, while one of a kind outside the fifteen listed is refused with `CHECK constraint failed` and each listed kind is taken; migrating twice changes neither schema nor rows; a database missing one of the three tables has it created and migrates anyway (the case a baseline *at* `V1` got wrong); a pre-existing `NULL` row aborts the migration, leaves the database as it was and migrates cleanly once the row is fixed; a table that exists but lacks a column aborts with `no such column` instead of dropping or altering it; and eight threads migrating the same fresh database at once still migrate it exactly once, the case that pins the `synchronized` block against `SQLITE_BUSY`; both ledgers get the `(avatar, timeStamp)` and the `(avatar, timeStampEpochMillis)` index on an existing database as on an empty one, and on each ledger the query plan reads an avatar's page in instant order by an index search, and counts it and finds every avatar's latest instant from an index alone (the literal `EXPLAIN QUERY PLAN` lines: a lost index fails all of them, a swapped column order or an index on `avatar` alone fails the page and the latest-movement cases, while the count is served by any index that leads with `avatar`, the planner taking the instant one); a ledger row without its instant, as a release before `V4` writes it, gets the instant its text names at the next migration, the six-digit fraction read as milliseconds (`.000123` as 123 ms), and a row that carries its instant keeps it, which a fill without its `IS NULL` guard fails; a database already carrying an index of the migration's name aborts the migration, keeps neither ledger index, and migrates once that index is dropped. The fill of `last_updated_at`: [Instants beside their text](#instants-beside-their-text). The row-for-row assertion is what proves the irreplaceable history survives. | adapter integration |
| `GermanOrderConnectionSourceTest` | Adapter tests on a file database for the pool that registers `GERMAN_ORDER`: through the default registration, two connections held at the same time both sort `Stahlbarren` before `Stahl-Rüstung` under it, and so does a connection the pool opens after it closed the last one (`setMaxConnectionsFree(0)`), and closing the source closes the connections it keeps; through a registration that calls `GermanOrderCollation.registerOn` and records what it returns, two connections held at the same time hold collations and collators of their own, and a connection sorts under the very collation registered on it (its SQL comparison is `BLOCKED` while the test holds that collation's collator). A connection whose registration fails is closed, whether the injected registration throws an `SQLException` or an unchecked exception. Verified by recorded mutations: registering only while the pool holds no connection fails the first case, registering only until the first close fails the second, not closing the refused connection fails the third, closing it only on an `SQLException` fails the fourth, one collation registered on every connection fails the own-collation case, registering a shared collation while answering a fresh one fails the sorts-under case, and a `close()` that keeps the pool's connections open fails the closing case. | adapter integration |
| `GermanOrderCollationTest` | Unit tests for the collation behind `GERMAN_ORDER`: every registration (on two in-memory connections) gets a collation and a collator of its own, it compares under that collator's lock (a thread comparing while the test holds that collator is `BLOCKED`), and a comparison on another connection finishes while one connection's collator is held, so concurrent name sorts never queue on a shared lock. Every wait for a thread's state is bounded. Verified by recorded mutations: one collation registered on every connection fails the registration case, one shared collator the first case, comparing through `GermanOrder.NAMES` the second, a lock shared by every collation the third. | unit |
| `BankDatabaseRepositoryTest` | Repository is usable without separate init (file DB); `getAllSince(timestamp)` includes the row exactly at the boundary, excludes older rows, includes newer rows; `getAllFor(avatar)` holds exactly the rows stored before it returned and none stored after, fails at the call, not later on access, on a stored row of an unknown transfer type, and leaves nothing open once it returns (another connection takes `BEGIN EXCLUSIVE` without waiting): the materialised read the recompute's unknown-item reporting relies on; every other read of the ledger base leaves nothing open either: a page, `getAllSince`, `countFor`, `getAllDifferentAvatars` and `latestTimestampPerAvatar`, pinned on this ledger alone since both ledgers share them; a stored withdrawal reads back as a withdrawal; `countFor` counts only the given avatar's rows and is zero for an unknown one; `latestTimestampPerAvatar` names the newest row per avatar and nobody at all for an empty ledger; a page sorted by the amount starts with the largest amount of the whole ledger, one sorted by the transfer puts deposits first and each kind newest first, one sorted by the time ascending starts with the oldest movement, and one sorted by the avatar stays newest first; the three are verified by recorded mutations of their column mapping; `add` writes several rows in **one** commit, read off SQLite's file change counter (header offset 24), which the pooled source's `create(Collection)` raised once per row; `add` fails and stores nothing when an entry cannot be converted, and a row a constraint refuses fails naming the constraint, leaves no lock behind, and stores none of its batch, read over a fresh connection. Every case runs on a file database: Flyway migrates over its own connection, which a `:memory:` database would not share. Verified non-vacuous: a lazily converting `getAllFor(avatar)` fails only the unknown-type case, an iterator it leaves open only the nothing-open case, and one such iterator in each of the other five reads only that read's nothing-open case, a stored form that is always `Einlagerung` only the withdrawal case, converting inside the batch only the unconvertible-entry case (by its count), a commit on the thread connection without a rollback only the refused-row case (by its lock check), a commit in place of the rollback only the refused-row case (by its rows), and a swallowed failure only those two; the batch inside one transaction passes by design. | adapter integration |
| `StorageDatabaseRepositoryTest` | `getAllSince(timestamp)` includes the row exactly at the boundary, excludes older rows, includes newer rows; `getAllFor(avatar)` holds exactly the rows stored before it returned and none stored after, fails at the call, not later on access, on a stored row of an unknown transfer type, and leaves nothing open once it returns (another connection takes `BEGIN EXCLUSIVE` without waiting): the materialised read the recompute's unknown-item reporting relies on; a stored withdrawal reads back as a withdrawal; `countFor` counts only the given avatar's rows and is zero for an unknown one; `latestTimestampPerAvatar` names the newest row per avatar and nobody at all for an empty ledger; a sorted page orders the whole ledger, not only itself: the largest quantity descending, the smallest quality ascending, deposits before withdrawals ascending, and by the avatar newest first, since every row is that avatar's; the time sorts by the moment in both directions across `2001-09-09T01:46:39Z`/`…40Z`, where epoch seconds and epoch millis each gain a digit, so a store that writes either as text fails it; rows tied on the column stand newest first, also across a page boundary, and pages of three over seven rows tied on everything but their quality, sorted by the quantity and by the time, hold every row once and in row-`id` order, read back over a fresh connection; item names sort in `GermanOrder` (`Apfel`, `Äpfel`, `Stahlbarren`, `Stahl-Rüstung`, `Zwiebel`), and items of one name stand newest first behind it; `add` writes several rows in **one** commit, read off SQLite's file change counter (header offset 24), which the pooled source's `create(Collection)` raised once per row; `add` fails and stores nothing when an entry cannot be converted, and a row a constraint refuses fails naming the constraint, leaves no lock behind, and stores none of its batch, read over a fresh connection. Every case runs on a file database: Flyway migrates over its own connection, which a `:memory:` database would not share. Verified non-vacuous: a lazily converting `getAllFor(avatar)` fails only the unknown-type case, an iterator it leaves open only the nothing-open case, a stored form that is always `Einlagerung` only the withdrawal case, converting inside the batch only the unconvertible-entry case (by its count), a commit on the thread connection without a rollback only the refused-row case (by its lock check), a commit in place of the rollback only the refused-row case (by its rows), and a swallowed failure only those two; the batch inside one transaction passes by design. The sort cases are verified by recorded mutations: ignoring the direction fails the time-descending case, mapping the avatar to the time fails the avatar case, dropping the `id` fails both page-boundary cases, and a time key running oldest first fails both tie cases. | adapter integration |
| `ContextShutdownClosesTheDatabaseTest` | Boots a **real `ApplicationContext`** on `ThrowawayDatabaseFactory` and closes it: the meta repository it built can no longer read, which proves the context closes the one `SqliteDatabase` it opened. Verified non-vacuous: without `preDestroy = "close"` on the factory method the read still answers. | real context boot |
| `ProtocolEvaluationAcceptanceTest` | End-to-end: copies the committed synthetic fixture DB (`testdata.sqlite`) to a `build/` working copy, boots the real Micronaut `EmbeddedServer` against it, stubs the scraper (`loadData()` no-op) while the **real** `EvergoreDataEvaluator` runs via the scheduled job, then asserts the overview totals for every avatar of **both** ledgers (including the storage-only one, whose row exists only because the overview lists the union) and the **byte-exact** bank and storage response bodies (so field names, key order, the ISO-8601 UTC instants and the `DEPOSIT`/`WITHDRAWAL` wire names are all pinned). `GET /api/v1/admin/status`'s `lastUpdated` gets one test per property there (parses as an instant, is the UTC form and not an offset form, reads back in the application zone as the stored wall-clock time). Plus the paging and error contract: a page past the end is 200 with `items: []` and the true `totalCount`, an unknown avatar is 404 while a **known** avatar with an empty ledger is 200 with `totalCount: 0` in **both** directions (`Calix` has bank but no storage rows, `Brynja` storage but no bank rows), and a `@ParameterizedTest` walks every out-of-bounds paging window over all three routes, each a 400. Plus the sort: a storage page sorted by the quantity descending and a bank page sorted by the amount descending each start with the ledger's largest figure, a storage page sorted by the name ascending lists its items by name (German order itself is pinned at the repository), a valid sort on an unknown avatar still answers 404, and a `@ParameterizedTest` answers 400 to a column of the other ledger, an unknown direction, an empty column, a column followed by SQL text, and an unknown sort on an unknown avatar (the sort is checked before the avatar). Plus storage **valuation** at the `MetaInformationRepository` bean level, which is the independent pin behind the four sums the overview body asserts, and an unknown endpoint answering 4xx. | `@MicronautTest` acceptance / e2e |
| `TestDataGenerator` | Run-on-demand writer (`./gradlew generateAcceptanceDb`) of the committed synthetic fixture `testdata.sqlite`: 4 avatars, one of them **storage-only** (`Brynja`, the case the overview's union exists for; her deposit is a **craftable** item, so her storage sum is non-zero, which puts `bankDeposited: 0` beside `storageDeposited: 370.08` in her row and pins that the bank columns stay bank-only while the storage columns really carry the storage half; a zero-value item would have made both true by accident); bank in both directions; storage with quality scaling and a zero-value item. Item names reference `EvergoreItem.*.ingameName`, so values stay derived, not invented. | fixture generator (`main`) |
| `EvaluationResultFixtureTest` | Pins that `EvaluationResultFixture` hands each of its five lists to the built `EvaluationResult` as the very list it was given (one test per component, `isSameAs` on a mutable list, because `List.copyOf` returns an immutable list as it is), so a test that hands in a special list (a blocking one, say) gets it in the result uncopied. Cannot start red (the fixture already passes through); proven by the mutation that wraps each list in `List.copyOf`, which fails all five. | pure unit |
| `LastRunStatusTest` | Pure unit tests, all read through `snapshot()`: the four scrape/recompute outcome pairs (`recordSuccessfulScrape`/`recordScrapeFailure`/`recordSuccessfulRecompute`/`recordRecomputeFailure`) each empty before any run, record a specific `Instant` and return it, a second record overwrites the first, and the four are recorded independently of each other; a successful recompute takes its unknown-item and failed-avatar names from the same `EvaluationResult`; no unknown item names initially; a later clean recompute **replaces** the previous run's unknown-item and failed-avatar names (an empty pair clears them); a recompute failure **preserves** the last successful run's instant and both name lists while flipping `recomputeHealthy` to `false`. A successful recompute also takes the round trips and abstentions of the same result. No framework. | pure unit |
| `LastRunStatusRecomputeIsolationTest` | Proves `LastRunStatus`'s recompute write is one atomic snapshot, not a torn read, two ways: (1) a writer thread's `recordSuccessfulRecompute` blocks while copying `failedAvatarNames` (the **last** value it copies before publishing), so a concurrent `snapshot()` lands genuinely mid-write (the blocking list reaches `recordSuccessfulRecompute` only because `EvaluationResultFixture` passes it through unchanged, pinned by `EvaluationResultFixtureTest`); it asserts every field still belongs to the run before it, never a mix of the new `unknownItemNames` with the old instant/`failedAvatarNames`, which a sequential-field writer would fail (verified by hand against a throwaway torn writer, then discarded); once released, the next `snapshot()` shows every field belonging to the new run. (2) An implementation-order-independent stress test races two writer threads (`WRITES_PER_WRITER_THREAD` recomputes each, tagged `A`/`B`) against a spinning reader, asserting on every read that the instant, `unknownItemNames` and `failedAvatarNames` all tag the same run. No framework. | pure unit |
| `LastRunHealthIndicatorTest` | Pure unit tests (with framework dep on `micronaut-management`): reports `UNKNOWN` with no detail map before any recompute; reports `UP` with `lastSuccessfulRecompute` detail key after a recompute; omits the unknown-item detail when the last run had none; reports the unknown-item count **and** names when present; every name list in German order with each count equal to the number of distinct names listed, and the round-trip lines in German order; a scrape failure recorded beside a successful recompute shows `lastScrapeFailure` but not `lastRecomputeFailure` while the status stays `UP`, and a recompute failure recorded beside an earlier successful recompute shows `lastRecomputeFailure` but not `lastScrapeFailure` while the status drops to `DOWN` (the latest attempt is what counts, not "ever succeeded"), pinning that `/health` tells the two apart; a first-ever recompute attempt that fails is `DOWN` with only the failure detail, not `UNKNOWN`. Round trips: reports `roundTripCount` and the sorted `roundTrips` description lines when the last run reported one, omitted when none did; the same pair for `roundTripAbstentionCount`/`roundTripAbstentions`. Subscribes to the `Publisher` inline via an anonymous `Subscriber`. | pure unit |
| `GuildCollectionTest` | Pure unit tests of the collection's steps (`GuildCollection`), with `Clock.fixed(…)` and local `FailableExtractor`/`FailableEvaluator` inner classes, no static state; its cases stand in the list below the table. | pure unit |
| `CollectionsTest` | Pure unit tests of the one owner of the running collection (`Collections`), with a stubbed `GuildCollection` that counts its runs, a `SettableClock` the test moves and a `HeldExecutor` that queues a task until the test runs it, no thread and no wait; its cases stand in the list below the table. | pure unit |
| `CollectionThreadsTest` | Pure unit tests: the thread of a collection started by hand is named `collection` and is a daemon, so a stopping service does not wait for it. | pure unit |
| `EvergoreDataCollectorJobTest` | Pure unit test: the initial delay restores the interrupt flag on interruption instead of swallowing it, proven via a positive-delay `Configuration` (interrupting the current thread first, `TimeUnit.SECONDS.sleep` with a positive argument throws immediately without an actual wait, `sleep(0)` does not throw at all and so cannot pin this). | pure unit |
| `HealthEndpointTest` | Boots the real Micronaut `EmbeddedServer`; mocks the extractor (no-op `loadData`), config (zero delay, test DB path), and hooks (BootSignalRecorder pattern). Asserts: `GET /health` returns **exactly 200** without a login; response body for the admin key's login contains `lastRun` + `lastSuccessfulRecompute`; `/healthz` is **not** served as the health endpoint (401, so a prefix match cannot inherit the exemption, and the router is held to the rule `PublicPathsTest` states at unit level). The access scope itself lives in `AccessScopeTest`, not here. | `@MicronautTest` integration |
| `CollectionControllerTest` | Boots the real `EmbeddedServer` with a stubbed `Collections` (counts the starts, answers what the test sets); its cases stand in the list below the table. | `@MicronautTest` integration |
| `AdminStatusEndpointTest` | Boots the real Micronaut `EmbeddedServer` against the fixture DB with the scraper stubbed; asserts `GET /api/v1/admin/status` answers 200 with the admin key's login, 403 with a member's login and 401 without one, and that after recording a scrape outcome and a recompute outcome (with its unknown items and failed avatars) on `LastRunStatus` the body carries a non-null `lastUpdated` and the matching outcome instants plus the deduplicated, sorted `unknownItemNames`/`failedAvatarNames`. A recompute carrying a round trip and an abstention serves them as `{avatar, item, quantity}`/`{avatar, item}` entries under `roundTrips`/`roundTripAbstentions`, `item` being the catalog's `ingameName`. | `@MicronautTest` integration |
| `AdminUsageControllerTest` | Boots the real Micronaut context on a copy of the test database and stores accounts and usage records through the real repositories: `/api/v1/admin/usage` answers each account's counts in both windows, the guild row, the admin key's row, the Berlin day of the first record and the records lost since the start, and an account without records with zeros and a latest use present as `null`; each counts object also answers the thirteen counts of the views and options, a ledger as own or another's, and each window names per member the ledgers of others it opened (the own ledgers and the admin key's left out). | `@MicronautTest` integration |
| `UsageEventsControllerTest` | Boots the real Micronaut context on a copy of the test database and reads the records through the real reader once the queue has written them (`awaitWritten`): `POST /api/v1/usage/events` answers 204 for a member's report and counts it under the folded name of the login, counts the admin key's report under `admin`, answers 400 for what the page never sends (an unknown view, an extra field such as `at`, an empty object, an array, a string, a non-text or null value, text that is no JSON, a body that stops short, an empty body) with nothing counted, and 401 without a login. | `@MicronautTest` integration |
| `AdminUsageControllerMappingTest` | Calls the controller over a report with records lost since the start: the answer carries the report's count, not a fixed one, and each window's ledgers of others, the ledger named `bank` or `storage`. | pure unit |
| `AdminStatusEmptyStateEndpointTest` | Boots the server against an **empty** database with the collector disabled and asserts `GET /api/v1/admin/status` answers byte for byte with every key present and `null`/empty, the "no run yet" counterpart to `AdminStatusEndpointTest`; the one test that pins that the admin surface renders a missing outcome rather than dropping the key, `roundTrips`/`roundTripAbstentions` the sole exception, serving `[]` rather than `null` (recorded mutation: the controller serving `null` for the pair instead). | `@MicronautTest` integration |
| `TransferTypeTest` | Locks `TransferType.toGermanString()` for both constants (`EINLAGERUNG`→"Einlagerung", `ENTNAHME`→"Entnahme"), the single source for the enum→German mapping. | pure unit |
| `ActivityLineTest` | Pure unit tests of the overview's 30-day line: a member whose later ledger activity lies exactly 30 days before the newest is active and one minute earlier dormant, the later of two ledgers decides, the newest of any avatar sets the cut, nobody is dormant while the ledgers hold no activity, and the 30 days are calendar days on the Berlin clock (exactly 30 wall-clock days across the autumn or the spring change is active, one minute more dormant, and a cut that falls into the hour a change skips or repeats is still a wall-clock cut). | pure unit |
| `Argon2idPasswordHasherTest` | Pure unit tests of the hasher on small parameters: the password it hashed verifies, any other does not, two hashes of one password differ and both verify, the encoded form carries the algorithm, the parameters and a 16-byte salt and a 32-byte hash and never the clear password, a hash made with other parameters verifies by its own, an encoded value it cannot read verifies nothing, a decomposed and a composed password are one password both ways, and the concurrency cap: with every permit held a hash and a verification wait (a thread queues on the semaphore) instead of being refused, and every hash and verification, an unreadable value included, gives its permit back. | pure unit |
| `AccountDatabaseRepositoryTest` | Adapter tests on a file database: an account is found by its folded name and keeps the avatar as the ledgers write it, `addIfAbsent` reports and adds once per name key whatever the capitals, the password and its state are replaced and nothing else (the named account only), an issued password is replaced as a chosen one only while it is the hash the check read, and a chosen one or a reissued one is not (`replaceIssuedPassword` answers `false`, so the loser of a race changes nothing), the role is replaced for the named account only and kept for a repository opened on the same file afterwards (`replaceRole` answers `false` for the role the account holds and for a name nobody holds), and the last login is stored as UTC epoch milliseconds. | adapter |
| `UsageRecordDatabaseRepositoryTest` | Adapter tests on a file database: every record of a batch is stored with its account key, its instant as UTC epoch milliseconds, its kind and its detail, a missing detail as `NULL`; each stored record gets the next id, across batches; a batch is one commit of the file (its change counter moves by one), and a batch holding a record the table refuses stores none of its records. The read side (`UsageRecordReader`) counts the records of each account and kind from a moment on, a record at that moment included and one a millisecond before it left out, and per account, kind and detail (a missing detail apart from every detail); and each account's days of use as calendar days in Berlin from a moment on: 23:30 and 00:30 are two days, the 25 hours of 25.10.2026 (the end of summer time) are one, and a notice understood makes no day; each account's latest use over all the time, a later notice understood left out; and the moment of the first record of any kind; an empty table gives neither; and whether an account has a notice understood among its records, an account with other records only or none having none. | adapter |
| `PasswordHashStartupValidatorTest` | Startup fails, naming `evergore.password-hash.max-concurrent` and logging an error, for a cap of `0` or below; a cap of one or more starts up. | pure unit |
| `PasswordHashConfigurationTest` | Boots a context without a profile and with the test profile: the defaults are 64 MiB, 3 iterations, one lane and two concurrent checks, the test profile sets the small cost. | adapter |
| `UsageRecordQueueWiringTest` | Boots the test context on a throwaway database with a writer thread that waits for the close to begin: the records waiting when the context closes are in the database file afterwards, so the queue closes before the database. | adapter, one writer thread |
| `UsageWritingConfigurationTest` | Boots a context without a profile: the usage writing takes the defaults build-run-deploy.md, "Runtime configuration & secrets", names. | adapter |
| `ReturnTargetTest` | Pure unit tests of the one rule where a member goes after the login: a path of this service, with its query or an encoded umlaut, is kept, and anything else (another origin, a scheme, a double slash, a backslash, an encoded slash or backslash, a control character, a malformed escape, nothing at all) leads to the overview. | pure unit |
| `PasswordRuleTest` | Pure unit tests of what a chosen password must hold, judged in NFC: eight code points, a digit and a special character, where a special character is a punctuation or symbol code point and no space of any kind, control, lone surrogate or combining mark is one; a decomposed letter counts as the one letter it shows; a replacement in another normal form of the password it replaces is the same password; a parity table of verdicts that any other copy of the rule must repeat. | pure unit |
| `LoginNameTest` | Pure unit tests of the login name's key: a typed name matches an avatar's regardless of capitals (umlauts included, `ß` and `SS` stay different), a decomposed umlaut matches the composed one both ways, surrounding blanks and a no-break space do not count, and the key is the lower case name in NFC whatever the JVM's default locale (a Turkish one included). | pure unit |
| `CreateAccountsTest` | Pure unit tests over in-memory accounts, a prefix hasher and ledger stubs: an avatar either ledger names gets one account that begins with a reset (state `ISSUED`, only the hash of a password of its own stored, the clear one handed nowhere), a reset draws the password after the one the creation drew from the generator both are handed, an existing account and the capitals of a name are left as they are and get no new password, an avatar first read by a later collection gets an account and the others none, an avatar named `admin` in any capitals gets none and the service logs the name once, an avatar whose hash or insert throws is logged and the others still get their accounts, and the hashing runs on the thread that calls it. | pure unit |
| `LoginTest` | Pure unit tests of whether a login is an account's own: the login of an account is the login of the account its name names in any capitals, of no other account, and a login that came from the admin key is no account's, whatever name it carries. | pure unit |
| `ChangeRoleTest` | Pure unit tests over in-memory accounts and a `LoggerSpy`: an account gets the role asked for and its logins end (and no other account's), the log names the avatar as stored, the role and who made the change (the admin key's login as `admin`, an account's login by its name) with each control character and line separator of either name written as `\uXXXX` (rows for LF, CR, U+2028, U+2029, NEL, ESC and VT), the role an account holds already changes nothing, ends no login and writes no line, a name without an account (`admin` among them) is refused and none is created, a login that asks to set its own account to member is refused while it may set another admin's account to member (recorded mutation: the own-login check off), an admin's login asking for the admin role it holds changes nothing, the own check holds for a login name with blanks or other capitals, and the admin key may take the admin role of an account named `admin` (recorded mutations: the check without the member role, the check without the account source, the check comparing names letter for letter, the asked name only lower-cased). | pure unit |
| `ChangeRoleOrderTest` | Pure unit test over in-memory accounts: a change of role stores the role before it raises the account's login generation, read as the generation at the write, so a login that starts in between cannot read the new generation with the old role (recorded mutation: the generation raised before the role is stored). | pure unit |
| `RandomPasswordGeneratorTest` | Pure unit tests: the generated password has sixteen characters, always passes `PasswordRule`, differs at every draw and holds no whitespace and no character that needs quoting. | pure unit |
| `ScenarioPasswordsTest` | The acceptance world's record of issued passwords: it answers the password issued to an avatar, the latest when another was issued, the first one when asked for it, and nothing for an avatar none was issued to. | pure unit |
| `JwtLoginsTest` | Pure unit tests of the signer of logins with a clock the test moves: it reads back the name, role, generation and source of what it issued, ends a login exactly 7 days after it was made (or at the expiry it was given), reads it one second before and refuses it at that moment and after, still reads it when the clock steps back 30 seconds, gives each login its own id, and refuses what the service did not sign as it is: another key, a random key of another instance, no or another algorithm, a missing or stripped signature, an altered name, role, source, generation or expiry, a claim of the wrong kind or naming no role or source, and values that are no login at all. | pure unit |
| `SignedLoginsBeanTest` | Boots the context twice on throwaway databases: the service reads the login it issued, and a login issued before a restart is no login after it. | adapter |
| `PasswordGeneratorWiringTest` | Boots the context on a throwaway database with a generator registered in it: the reset the factory builds issues the password of that generator, not one of its own. | adapter |
| `LoginEndpointTest` | Boots the server on its own fixture DB copy with accounts held through the repository and a fixed admin key: a right chosen password answers the logged-in step and a session cookie of 7 days (HttpOnly, `SameSite=Lax`, no `Secure`, no `Expires`) that carries a login ending 7 days after it was made and opens a protected path, a login another signer made opens nothing, the moment of the login is recorded as the last login, an issued password asks for a new one and sets no cookie, an unknown name, a missing password and a wrong password get the same 401, and a body over 4 KiB (also behind a double slash, gzipped, chunked or under a second transfer-encoding line) gets 413. | `@MicronautTest` integration |
| `LogInTest` | Pure unit tests over in-memory accounts, a prefix hasher and ledger stubs: a right chosen password logs in with a login named after the account, its role and generation and records the last login after the check; a right issued password asks for a new one; wrong passwords, unknown names and empty fields get one answer after one check; the console admin key logs in only under the name `admin`, exactly; an account that rests (30 days and one minute behind the newest movement, an admin's included) gets no login for a right password of either state, a wrong password on it gets the ordinary answer, and exactly 30 days still logs in; a change of the password that runs during the check leaves the login with the generation read before it. A login of an account is recorded as used, under its folded name, at the moment of the clock (`RecordedUsage` keeps the records); a change of the password that overtakes the check records none; the admin key's login is recorded under `admin`; a wrong password, an issued one and an account that rests record nothing; the login is recorded at the very moment written as the last login. | pure unit |
| `LoginGenerationsTest` | Pure unit tests: every account starts at generation 0, a bump raises only that account's generation, and by one per bump, and only while the generation is the expected one, and a second bump of the same account waits until the first change is done (recorded mutation: the same steps with no lock), and `bumpIf` runs its change and raises the generation only when the change reports that it changed something, and a second `bumpIf` of the same account waits until the first change is done (recorded mutation: the lock of that account replaced by a lock of its own). | pure unit |
| `ChooseNewPasswordTest` | Pure unit tests over in-memory accounts and a prefix hasher: the right issued password and a new one that keeps the rule log in with a login of the account and replace the hash as chosen, hashing after the check and before the transactions, a wrong issued password, an unknown name (after one check) and an account whose password was chosen already are refused as a wrong password, the issued password is judged before the new one, a new password that breaks the rule or equals the issued one is refused and leaves the issued password valid, the loser of a race for the same issued password gets the answer of a wrong password and no login, a reset that lands during the check keeps its password and gets the answer of a wrong password, a reset that lands between the choice and the start of its login leaves no last login, and the login carries the generation read before the check. | pure unit |
| `AdminKeyTest` | Pure unit tests of the console admin key: it is announced in one log line, is 43 characters of the URL alphabet without padding that open the login, differs at every draw, opens under the name `admin` in any capitals and surrounding space and under no other name, with no other password, only in its own capitals and neither as a prefix nor as an extension, and no avatar's name is the key's. | pure unit |
| `AdminKeyAnnouncementTest` | The announcement logs the key once when the service starts, through the `LoggerSpy`. | pure unit |
| `AdminKeyAtStartTest` | Starts a real application context with the `LoggerSpy` and finds exactly one admin key line of 43 characters in the log before anything asked for the key. | adapter |
| `LoginPageEndpointTest` | Boots the server on its own fixture DB copy: the login page and its own files are served with no login, a dashboard page opened without a login is sent on to the login page, an API request without a login is refused with 401 instead, and an unknown path below the login page answers without the dashboard. | `@MicronautTest` integration |
| `GameProtocolsTest` | The acceptance game's held answer (`GameProtocols`), asked from a second thread with no sleep; its cases stand in the list below the table. | pure unit |
| `TrackedCollectionsTest` | The acceptance executor of the collections: `awaitFinished()` returns only once the collections it was given finished, and a collection runs inside the fault window where saving the figures can be refused; its cases stand in the list below the table. | pure unit |
| `ScenarioTimeTest` | The acceptance world's clock: `has run` moves it unless a `the clocks … read` step pinned it, and an explicit set moves it even then. | pure unit |
| `ServiceLogTest` | Pure unit tests of the acceptance world's reader of the service's log: it names the admin key the service announced, the key of the latest start when the service was started more than once, and fails when the service named no key. | pure unit |
| `ApplicationExceptionHandlerTest` | Unit tests asserting each `ProtocolParserException` subclass maps to its HTTP status via the visitor, plus the `onUnknown` branch, plus that the logged path carries **no** token query parameter, plus the log severity per mapped status (client error → one `info` line, server error → `error` with the exception) and that a failing response mapping is still logged with its trace before it propagates. `accept` is `abstract`, so a new exception subclass is a compile error rather than a silent fallback. | pure unit |
| `ApplicationExceptionHandlerHttpTest` | Boots the server against its own fixture DB copy and drives the not-found path through the **real Netty write**, which the pure unit test cannot reach: an unknown avatar answers 404 with the default `Not Found` reason phrase (no echo of the requested name), and an unknown avatar whose percent-encoded name carries `CRLF` still answers 404, where a control character in the reason phrase would answer 500. | `@MicronautTest` integration |
| `ApiReadsOffTheEventLoopTest` | Boots the server with one event-loop thread and stub repositories that record each read's thread: every `/api/v1` route reads on a platform thread that is no event loop, `GET /health` answers while a bank read waits on a latch standing in for a writer's lock, and a request beyond the IO pool waits in the pool's queue; the login and its new-password step read the account, hash and write on such a thread, and so does the change of the password (`POST /api/v1/password`: read, verify, hash, replace) and the admin's reset (read, hash, replace), account list, usage figures and change of a role (read, replace; recorded mutation: `thread-selection` set to `MANUAL`). | `@MicronautTest` integration |
| `ProductionSnapshotRecomputeCheck` | **Opt-in, on-demand** (`-DprodSnapshot.check=true`): boots the real context against a *copy* of a local production snapshot (`temp.sqlite`, gitignored) with the scraper stubbed, so the real `EvergoreDataEvaluator` recomputes the meta sums on real data and the delta can be inspected before a deploy. Writes the summaries response verbatim to `build/tmp/prodSnapshot/overview-after-recompute.json` (decision 2026-08-08) and asserts the artifact carries every avatar rather than a first page of them, which holds up to the API's `MAX_SIZE` of 1000 avatars and fails rather than truncates beyond it; also exports the valuation catalog and asserts item names are unique (the lookup takes an arbitrary entry carrying the name, see [domain-model.md](domain-model.md)). Holds every meta sum the snapshot stored against the one recomputed from the same rows and writes the pair to `metaSums-stored-vs-recomputed.tsv`; it asserts that every stored key was compared and that none was dropped, so a failed read cannot pass as an empty diff. It does **not** assert equality: the diff is the measurement, not a gate. It does assert that every served figure, per row and in the totals, is its recomputed exact value rounded once, halves away from zero, which the old rule of adding rounded figures fails on this snapshot, and that the header identity reconciles within two gold. Details: [1:1 against the production instance](#11-against-the-production-instance). | `@MicronautTest` on-demand check |
| `ProductionSnapshotMigrationCheck` | **Opt-in, on-demand** (`-DprodSnapshot.check=true`, same flag as the recompute check): runs the real `DatabaseMigration` over a *copy* of the local production snapshot and holds every row of all three tables against a SHA-256 taken before it, so a migration that drops, reorders or rewrites a row fails instead of being noticed after the deploy. Also pins that every column but the ledgers' instant column comes out `NOT NULL`, that every ledger row's instant is the one its text names, recomputed in Java rather than by the migration's own SQL, that `last_updated_at` is the instant the stored `last_updated` minute names, left out of the meta table's count and digest, that no `*_strict` table is left behind, that a second run is a no-op, and that the migrated copy carries the tables `account` (`V5`) and `usage_record` (`V6`), all four ledger indexes and the two indexes of those tables, and reads the busiest avatar's ledger page of either ledger by an index search. Run it before every deploy that carries a new migration. Each of its two tests migrates its own copy, so a snapshot older than `V2` pays the table rebuild twice. Measured 2026-09-07: 237,538 rows, digests identical, ~4 min per rebuild on a slow bind mount; 2026-09-27 over a `V2` copy of the 03.09.2026 snapshot (251,300 rows): digests identical, both indexes present, `V3` in 1.3 s. 2026-12-02 over a copy of the 15.10.2026 snapshot (`database/20261015`): green on `main` at `b6480a66` (`V5`, `V6` applied, both tests in 8.2 s); with `V6` left out red in both tests, on the missing `usage_record` table and its index `usage_record_account_key_at_epoch_millis_idx`. | on-demand check |
| `GameCatalogScrapeCheck` | **Opt-in, on-demand** (`-DgameCatalog.scrape=true`, driven by `./run-game-scrape.sh`): signs in to the live game and dumps each page named in `gameCatalog.pages` into `build/tmp/gameCatalog/` as rendered text, HTML and a link table, so a catalogued price or recipe can be settled against the game instead of against memory. A named `stock_out` selection with no `pos=` is fetched in full, page by page. It signs in through `EvergoreSession` and builds its browser through `Driver`, exactly as production does, so it holds no login knowledge of its own. It reads and navigates only, submitting no form beyond the login the production scraper already performs. The one instrument behind every catalog value; how to drive it and where the prices and recipes sit is below | on-demand check |
| `MetaSumComparisonTest` | Pure unit tests over the snapshot comparison tool: `StoredMetaSums` reads every `metaInformation` key of a database **read-only** and leaves out a key stored as `NULL`; `MetaSumComparison` calls a key unchanged when its *number* is unchanged even if its text differs, carries both sides plus their ratio for a changed one, reports no ratio where the stored value was `0`, and counts only the keys both sides hold. Hand-built maps plus one throwaway SQLite file under `build/tmp/test/` | pure unit |
| `OnDemandCheckOptInTest` | Pins every on-demand check's switch in one place: the build really forwards each opt-in property into the test JVM (an absent property would leave that check unrunnable with nothing to distinguish that from a passing run), each check is switched on by its own property being true, and an ordinary run leaves every one of them off. It discovers the checks by their `@EnabledIfSystemProperty` annotation and pins how many it finds, so a check the discovery misses fails the suite instead of going unpinned. A hand-kept map keyed by property could not hold `ProductionSnapshotMigrationCheck` at all, which shares `prodSnapshot.check` with the recompute check | pure unit |
| `LoginPotsTest` | Pure unit tests for the registry of pots, with an injected `Clock` and a budget of three requests: a pot admits its budget and turns away the next request, a fresh count starts once the count is over (and not one second before), the same account from another address and another account from the same address join the pot while another account from another address counts apart, two pots one request links count together, every address and every account of a turned-away pot is turned away for the block duration (and an address of it is asked for its requests without a login too), a request in the block does not push the block out, a pot whose count ran out is forgotten and so is a turned-away one when its block is over (their addresses count apart again) while a turned-away one with its count over is kept, the count runs from the pot's first request, the bound on tracked addresses and accounts (least recently used pot first), the turn-away is logged once and concurrent requests lose no count. | pure unit |
| `AnonymousBucketTest` | Pure unit tests for the token bucket of one IP with an injected `Clock`: the burst is admitted at once, the next request is turned away, one request returns when the refill interval is over and not one second before, only one per interval, the interval counts from the first request and not from the last, a long pause saves up no more than the burst, `isFull()` is true until a request is spent and again once the interval gave it back, and a clock that steps back while the bucket is empty admits nothing (1000 requests), never calls it full and stays shut until the clock has caught up and an interval has passed. | pure unit |
| `AnonymousBucketsTest` | Pure unit tests for the bounded per-IP map of buckets: each IP draws from a bucket of its own, a bucket that is full again is forgotten when a new IP appears, from the least recently used on and not further than the first that is not full, an empty one is not, a new IP among 100 tracked ones reads the clock a few times only, the least recently used IP goes once `max-tracked-clients` is reached, and 100 distinct IPs leave the map at its bound. | pure unit |
| `RateLimitFilterTest` | Boots the server in the `ratelimit` environment (`rebuildContext = true`) against its own fixture DB copy: a request with the admin key's login counts apart from the requests without one and is turned away with 429 on its own limit; without a login `/login` is blocked with 429 once the configured burst is exceeded, and so are `/`, `/index.html` and a **bundled** asset (resolved from the packaged `assets/` dir, not hard-coded), the last three answered 401 until then; being refused does not mean uncounted. A POST to `/api/v1/login` or `/api/v1/login/new-password` counts in the address's bucket whatever member's cookie it carries, and stays out of that member's pot. A `//probe` is counted like any other path instead of being skipped as the SPA root, so its third request hits 429 rather than a third 401. A burst of malformed targets (`/overview%zz`, sent over `RawHttpClient`) is answered 400, 400, 429: the filters do not read the path, so an invalid escape is counted like anything else. Five heads the server cannot read, each sent raw over `RawHttpClient` (an oversized request line, an oversized header block, a malformed request line, a malformed header line, an unreadable `Content-Length`), are counted like any request: the first two answer 413 or 400, the third 429. This also pins that the listener is registered in the running server. Two incomplete oversized heads that the client half-closes (read to EOF) get no answer at all and are not counted: two `/login` requests after them still answer 200, 200. | `@MicronautTest` integration |
| `UnreadableHeadServerTest` | Boots the server in the `ratelimit` environment (`rebuildContext = true`, its own fixture DB copy, the `LoggerSpy` of `SpiedLoggerFactory` injected as the `Logger` bean of each context, Micronaut's default idle timeout) and talks to it over `RawHttpClient`. A rejected head with a well-formed `GET /favicon.ico` behind it in the same write gets exactly one status line (413) carrying `connection: close`, the socket reads EOF (the stand-in closes the connection; the client's 30-second hang guard fails a connection that stays open), and a `/favicon.ico` request afterwards still answers 200 (the pipelined request was not counted). An oversized request line, `Host`, a `User-Agent` and 100 padding header lines of about 115 bytes, no blank line and the socket kept open by the client (what follows the rejected line exceeds the header budget) is answered 413 with exactly one status line, closes the connection and logs exactly one audit line naming the browser. Two such heads, each read until the server closes, are counted against the rate limit of 2: both answer 413 and a well-formed `GET /favicon.ico` afterwards answers 429. A plain head (`GET / HTTP/1.1` and a `Host` line, no oversized line) that the client cuts off by closing its side of the connection gets no answer (the socket reads EOF with zero bytes) and is not counted: two `/favicon.ico` requests afterwards answer 200, 200. A browser head with an oversized target carrying `?token=SECRET`, written in 1460-byte pieces with a flush between them, answers 413 and logs exactly one audit line with `127.0.0.1` and the browser, and no logged line contains `token=`. | `@MicronautTest` integration |
| `UnreadableHeadIdleTimeoutServerTest` | Boots the server in the `ratelimit` environment (`rebuildContext = true`, its own fixture DB copy, `micronaut.server.idle-timeout` of 3 seconds for this class alone) and talks to it over `RawHttpClient`. A head over the limit that never gets its blank line, before the rescue has exceeded the header budget, is neither answered nor counted (the side beyond the budget is pinned by `UnreadableHeadServerTest`): the socket reads EOF with zero bytes after at least 2.5 seconds, the server's idle timeout, and two `/favicon.ico` requests afterwards answer 200, 200. | `@MicronautTest` integration |
| `UnreadableHeadReplacerTest` | `EmbeddedChannel` tests of the replacer behind a real `HttpServerCodec`, with the slicer ahead of it (`HeadChannel` builds that pipeline): a request the codec read passes on as the same object, a head it rejects becomes a bodyless `GET /bad-request` stand-in with status 413 or 400 that never carries the rejected target or query. Three characterization tests pin which request the codec hands over for a failed request line (its own placeholder), for a failed header line (the one it was reading, without the held header: a head with `Host`, `User-Agent` and a line over the limit hands over `Host` only) and for a line without a colon (with the header before it already read). | pure unit |
| `UnreadableHeadRescueTest` | The same pipeline, for the header lines around the rejected line: the stand-in carries the right headers however the bytes are chunked (a failing header line that arrives in pieces included), never the rejected request line however the client spaced it (the line before a rejected header line is re-read only after a header the decoder carried; the accepted cost, the first header lost when the second header line is rejected before the decoder reads it, is pinned for an oversized second line and for a second line ended by a bare line feed) and a rescued header identical to one the decoder carried (same name and value) is not added twice, the stand-in stays within the header budget however large the lines around the rejection and leaves the largest headers out first so a small `User-Agent` survives a big cookie, a header line ended by a bare line feed is left out as the server would (and the header before such a line is not carried, the decoder rejects it before reading that header), a header line holding a control character the server does not trim, in the middle of the head or at its blank line, is left out, a two-byte line the server rejects is no blank line, a head failing at its blank line is passed on at once (the header right before a blank line ended by a bare line feed is carried), and a header folded over two lines is not carried right before the rejected line and carried without its continuation line right after a rejected request line. Exactly one stand-in is passed on however much the client pipelines behind the rejected head (an oversized request line, `User-Agent` and blank line, then two well-formed requests in the same chunk). The stand-in waits for the blank line and is passed on with what was read when the header budget runs out, never when the channel closes first. The part of a rejected header line the decoder had read counts against that budget when the slicer kept it (`RecentLinesTest`: a part longer than its capacity is kept as nothing), although only the bytes after the rejecting read follow it. | pure unit |
| `HeadLineSlicerBodyTest` | The same pipeline: the bytes that are no head reach the codec as they were read, not one message per line, and the head after each body is sliced again and rescued, except a head the codec rejects in a chunked body's last read (answered without its browser) or one that starts there and is rejected in a later read (the browser may be left out, a header cut), the known limits in build-run-deploy.md. | pure unit |
| `HeaderRescueTest` | Pure unit tests over the collector without Netty: it reads the header lines after the rejected line up to the blank line, skips the rest of a rejected request line still open (counted against the budget), finishes a failing header line from the start the slicer kept and the rest that arrives (counted against the budget too, and skipped when nothing of its start was kept), ignores a line that is no header line, trims spaces and tabs from the value and no other control character, and leaves out a header line ended by a bare line feed (a bare line feed still ends the head). An exceeded budget completes it with what was read, a line that fills the budget exactly does not. | pure unit |
| `UnreadableRequestTest` | Pure unit tests over the stand-in's header budget: `Connection: close` is charged up front and every header costs name, value and four bytes, so with a 64-byte budget `User-Agent: Firefox/128.0` and an 11-byte `X-B` value fit exactly and a 12-byte one does not; when the headers exceed the budget the largest ones are left out first, whatever their order. The stand-in's trailers refuse a framing header such as `Content-Length`, as the trailers of any request Netty builds. | pure unit |
| `UnreadableHeadCustomizerTest` | The per-connection customizer takes its header budget from its supplier when the pipeline is built, installs once when the pipeline is built twice, and leaves a connection without the HTTP codec and the stream of a request alone. | pure unit |
| `RecentLinesTest` | Pure unit tests over the slicer's memory of the line before the current one and of the current line: the slices of one line are joined, a line longer than the header budget is kept as nothing, and each slice is told apart as mid-line, line end or the blank line that ends the head (a two-byte line is no blank line unless it is a carriage return and a line feed). | pure unit |
| `UnreadableHeadRegistrationTest` | Boots a context with a small `micronaut.server.netty.max-header-size` (no server, throwaway database path) and shows that the customizer the registration hands out takes that value as its header budget; it proves the budget wiring only, the listener's wiring is pinned by `RateLimitFilterTest`. | real context boot |
| `UnreadableRequestFilterTest` | The filter over a real `NettyHttpRequest` wrapping an `UnreadableRequest`: a 413 stand-in is answered 413 and a 400 stand-in 400, neither proceeding down the chain; any other request proceeds. The stand-in comes from `UnreadableRequests`, a test helper in the stand-in's package, since its factory is package-private. The test compile classpath carries `org.jetbrains:annotations` because Micronaut's `ByteBody` names its `@Contract` and `-Werror` fails the compile without it. | pure unit |
| `RequestAuditLogFilterTest` | Pure unit tests over a `LoggerSpy` and a recording filter chain: one `info` line with client IP and user-agent per request, for the SPA shell and a bundled asset as much as for the API, never carrying the `?token=` query, and the request always proceeds. | pure unit |
| `SpaHistoryFallbackTest` | Boots the server against its own fixture DB copy and pins the fallback in **both** directions: an unknown navigation path, a client route carrying a dot (in a middle segment and in the last one) and each of the three dashboard deep links (`/overview`, `/avatars/{a}/bank\|storage`, `@ParameterizedTest`) return 200 with the byte-identical bundled `index.html` and `Cache-Control: no-cache`, the start address `/` returns it with `Cache-Control: private, max-age=0`, while a missing asset (dotted **and** dotless), a missing swagger path, an unknown `/api` path and a traversal resolving below `/assets` keep the default 404. | `@MicronautTest` integration |
| `SpaNavigationPathsTest` | Pure unit tests for the rule behind that fallback: the SPA owns unknown navigation paths including dotted avatar names, but not the reserved mappings (`/api`, `/assets`, `/health`, the OpenAPI UIs, `/login` and below with `/loginhelp` staying SPA-owned) nor a path whose last segment carries a lowercase file extension; a prefix only matches on a segment boundary (`/apiary/tour` stays SPA-owned). | pure unit |
| `AccessScopeTest` | Boots the server and proves the default-deny scope over HTTP in both directions: the API, `/index.html`, a **bundled** asset resolved from the shipped `index.html`, `/favicon.ico`, the OpenAPI UIs, the admin status and an **unmapped** path are all 401 without a login, and so with the guild's old `?token=` in the address; the login page, its own bundled file and `/health` answer 200 without one; with a login the service issued, the same addresses answer 200 and a navigation to `/`, `/overview`, a ledger or a client route is the 200 shell. A navigation without a login (`Accept: text/html`) is a 302 to `/login?next=…` for `/`, a page the dashboard does not have, `/admin`, a path that climbs out of `/assets`, `/login` or `/health` (plain, percent-encoded, in other capitals) and a leading `//`, while an API address asked for as html stays 401. Also pins the framework boundary over five malformed targets: they answer **400 instead of 401**, because the invalid escape breaks the request URI and Micronaut hands the filters a header-less stand-in, which `UnreadableRequestFilter` answers 400. That is a **characterization test of Micronaut, not of our code** (our canonicalizer never receives a path), kept as the canary for a framework upgrade changing the behaviour. | `@MicronautTest` integration |
| `PublicPathsTest` | Pure unit tests for the default-deny matcher: an exactly configured path and anything below a configured `/**` are public; an unconfigured path, the API and a path that merely extends a configured one (`/healthz`, `/assetsomething`) are not; an empty **and** a missing configuration protect everything, so a misconfiguration fails closed. | pure unit |
| `AccessFilterTest` | Pure unit tests over a recording filter chain: a public path and a request the login reading filter gave a login pass; a request without a login, one carrying the guild's old token and a path that climbs out of a public one are answered 401 and logged, except a browser navigation (`GET`, `Accept: text/html`) to a page of the dashboard, which is a 302 to `/login?next=` with the canonical path and query URL-encoded; an API address, a file, a `POST` and a request that does not ask for html stay 401; a member's login on `/api/v1/admin` and below (also when the path climbs there out of a public one) is refused with `RoleMissing`, an admin login passes, and a path that only starts like it stays open. | pure unit |
| `AlteredLoginsTest` | Pure unit tests of the acceptance runner's forger of logins: a login that claims the admin's role and one that names another account keep the signature of the original, one carries another signature over the same header and payload, and one has no signature at all, so each is a login the service must read as no login. | pure unit |
| `HealthDetailsTest` | Boots the real `EmbeddedServer` like `HealthEndpointTest` and asks `/health` with each login: the admin key's and an account with the admin role see `details`; a member's login, no login and a login the service did not issue get the verdict alone (`{"status":"UP"}`); the admin's answer names `status` before `details`. | `@MicronautTest` integration |
| `AdminPrincipalBinderTest` | Pure unit tests: the binder hands the `Principal` argument of the health endpoint the account of an admin login, and nothing for a member's login or a request without one. | pure unit |
| `LoginReadingFilterTest` | Pure unit tests over a recording filter chain and a signing double: the login of the `epc_session` cookie lands on the request; no cookie, a value the service did not sign, a cookie of another name and a login of an account that moved on to a new generation leave it without one; the request passes on either way. | pure unit |
| `ValidLoginsTest` | Pure unit tests of which signed logins stand: one whose account generation has not moved on, in any capitals of the name, and the admin key's login whatever an account named alike does, and none for a login that logged out. | pure unit |
| `ChangePasswordTest` | Pure unit tests over in-memory accounts and a prefix hasher: a right current password replaces the hash as chosen, bumps only that account's generation and issues a login of the new generation and of the role of the login it replaces that ends when the login it replaces ends and records no last login; a wrong or missing current password, a new one that breaks the rule or equals the current one change nothing, the current password is judged before the new one, the new password is hashed after the check and before the transactions, and the console admin key's login is refused for lacking an account before any check; a change whose login another change ended while it was checked is refused as an ended login and changes nothing, and leaves the winner's hash and generation as they are. | pure unit |
| `PasswordEndpointEndedLoginTest` | Boots the server on an empty database with a `ChangePassword` that answers a login another change ended, and asserts `POST /api/v1/password` answers **401** without a `Set-Cookie` header (recorded mutation: the mapping answering 204). | `@MicronautTest` integration |
| `LogOutTest` | Pure unit tests with a clock the test moves: a login that logged out has ended, another login of the same account has not, and a logged-out login is forgotten at the first logout after its expiry but not before it; a logout is recorded under the folded name of the account, at the moment of the clock, once for a login however often it is ended. | pure unit |
| `UsageRecordQueueTest` | Unit tests over `RecordingUsageRecords`, a repository that keeps each batch, and a writer thread the test's `ThreadFactory` makes: closing the queue writes every record recorded before it, in the order they came; while the repository holds the first batch, the records that wait are written after it in batches up to the batch size, in the order they came; while it holds that batch, the queue takes records up to its capacity, and drops and counts the one over it; a batch whose write fails is logged with its count and its cause and counted as lost, and the next record is written; a record recorded after the close is counted as lost and not written; closing awaits the end of the writer thread through the `ThreadEnd` it was started with, within the close bound; when a `ThreadEnd` reports the bound passed while a write hangs, the close returns, logs a warning with the count of records not written (the hanging batch and those waiting) and counts them as lost. Awaiting the written records returns only once the write of a record recorded before has ended: the awaiting thread waits while that write hangs, and while the write of the batch it was taken with hangs; it returns once the writer thread has died, before it, in the write before it or in the write of its own batch. A close after the writer thread died counts and warns of the records left waiting, and of the records of the write that ended it. | unit, one writer thread |
| `UsageReportsTest` | Pure unit tests over in-memory accounts, a recording `UsageRecording` and a fixed clock: a readable report is recorded under the folded name of the login at the moment of the clock and answered taken, an option with its detail, a reported ledger with the account's spelling of the name (bank and storage alike) and with no detail for a name that names no account, the admin key's report under `admin`, and a report the page never sends records nothing and is answered refused. | pure unit |
| `UsageNoticeTest` | Pure unit tests over a reader that says which accounts answered (`CannedUsageReader`), a recording repository (`RecordingUsageRecords`) and a fixed clock: a member's answer is written at once, as one batch of one `NOTICE_UNDERSTOOD` record under the folded name of the login at the moment of the clock, and answered kept; an account that answered already gets no second record and the same answer; the admin key's answer is refused and writes nothing (recorded mutation: the guard's condition never holds); the notice stands for an account that has not answered, not for one that has, and not for the admin key; a write that fails fails the answer too (recorded mutation: the failure is swallowed and the answer says kept). | pure unit |
| `UsageNoticeControllerTest` | Boots the real Micronaut context on a copy of the test database: `GET /api/v1/me` says `"notice":true` for a member whose account has no `NOTICE_UNDERSTOOD` record, `false` for one that has it and `false` for the admin key; `POST /api/v1/usage/notice` answers a member's answer 204 and the notice stands no more, a second answer of the account (its name spelled in capitals) adds no second record, the admin key's answer is refused with 403 and keeps nothing, and an answer without a login is refused with 401, at the path as it is, with a trailing slash and climbing out of `/assets` (recorded mutation: the path made public and the controller reading no login). | `@MicronautTest` integration |
| `UsageFiguresTest` | Pure unit tests over in-memory accounts and a reader that answers what each test sets for the moment it is asked from (`CannedUsageReader`): every account stands in German order, one without records with nothing counted, in both windows; the last 30 days start at the same Berlin time 30 calendar days back, across a change to summer time too, and all the time at the epoch; the days of use come per window, in Berlin, and the latest use over all the time stands in both; the guild row adds up the accounts, counts the days any member used the app once and names the latest use of any member, the admin key's records in none of it; the admin key has a row of its own in each window; each view and option is counted per account in each window, "Vor Abzügen" only for the switch to `balance`, a ledger as the member's own when its name folds to the account's and as another's otherwise or without a name, the guild row adds the members' views and the admin key's stay out of it, and the admin key's ledgers all count as another's; each window names per member the ledgers of others opened, members and avatars in German order, the bank before the storage of an avatar, the records of a ledger added up, the own ledgers, the ones without a name and the admin key's left out; the report gives the Berlin day of the first record and the count of records lost since the start (`LostUsageRecords`). | pure unit |
| `PathCanonicalizerTest` | Pure unit tests for the one path form all path decisions share: resolves `..` (plain, percent-encoded, and hidden behind an encoded separator), decodes exactly once so `%252e` stays literal text, drops `.` and empty segments, clamps `..` at the root, drops a trailing slash, keeps a dot / decoded space / `+` inside a segment, does **not** let a leading `//` swallow the first segment, and keeps a segment with a malformed escape (`%zz`, a lone `%`) as literal text instead of throwing, so the function is total and every caller fails closed. | pure unit |
| `RawHttpClient` | Sends a request target (`statusOf`), a whole request (`statusOfRequest`), a whole request that the client then half-closes, answer read to the end of the stream (`answerToHalfClosedRequest`), a whole request whose answer is read until the server closes the connection (`answerUntilTheServerCloses`) or a whole request in pieces of a given size with a flush and a 40 ms pause between them on a socket with `TCP_NODELAY` (`statusOfRequestSentInPieces`), byte for byte over a socket. The pause and `TCP_NODELAY` make the server read the pieces separately; they are fidelity, not a correctness condition, because the assertions hold whether or not the pieces coalesce. Needed where a client library refuses to send it, measured rather than assumed: Unirest (and Apache HttpClient under it) **refuses** a malformed percent-escape client-side with `IllegalArgumentException`, so `/overview%zz` cannot be sent through it at all, and it cannot send a head the server cannot read. A leading `//` needs no raw socket, Unirest sends that unchanged. Its read timeout is a hang guard, never a correctness condition. | helper (no `@Test`) |
| `SortRequestTest` | Pure unit tests for the sort parameters of a ledger read: every bank and every storage column is named as the wire names its field, both directions in words, the default is the time newest first, and a column the ledger lacks, an unknown direction or a column name in another case is a 400 (`HttpStatusException`). Verified non-vacuous: making the default column the avatar fails only the default case. | unit |
| `AvatarSummariesControllerTest` | Pure unit tests over the stubbed repositories: the overview lists an avatar that only ever moved items, `totalCount` counts every known avatar while a page shows only part of them, an avatar without stored sums is served with all five sums `null` rather than zeros, beside the computed rows, and `totals` serves every figure as `null` while one avatar is so, a seeded avatar's four ledger sums plus the derived net are served as whole gold, the envelope's `totals` cover **every** known avatar rather than only the served page and are rounded from the guild's exact sums rather than added from the rounded rows, the figure before the guild's share (per row and in `totals`) and the guild's storage value are served rounded from their exact values and absent while the flows are, and each summary carries the last activity of both ledgers. Staleness on the wire: a refreshed row serves no instant, a row the last collection missed serves the instant its sums come from, and `totals.containsStaleSums` states that the guild contains such a row even on a page that does not show it. Uses `KnownAvatars` over the two repository stubs plus `FakeMetaInformationRepository`. | pure unit |
| `AvatarSummariesEmptyStateTest` | Boots the server against an **empty** database with the collector disabled and asserts the overview body byte for byte: `{"page":0,"size":100,"totalCount":0,...,"items":[]}`. It proves that an uncollected store still answers every contract key: `totals` with all its figures and an empty page as a visible empty array rather than missing keys. It pins no `null` literal, so it cannot tell `jackson.serialization-inclusion: ALWAYS` from `NON_NULL`; the explicit `null` of a member not yet computed is guarded only end to end, by the armed not-yet-computed scenarios. The pinned body carries `totals`' `containsStaleSums: false`, so the flag is proven present rather than omitted on a store that never ran. | `@MicronautTest` integration |
| `BareErrorAnswersTest` | Boots the server on its own fixture DB copy with the `LoggerSpy` and a test-only controller that throws: an unhandled exception answers a bare 500 with no body and its message (a JDBC URL, a path) reaches only the log at error, a malformed login body a bare 400 logged as a warning and not as an error, and a body that is no gzip under a gzip transfer encoding a quiet 400. | integration |
| `LoginBodyLimitFilterTest` | Pure unit tests over a recording filter chain: a body of exactly 4 KiB proceeds and one byte more is 413 on the paths of the login, on the password change and on the usage reports, in every spelling of the path; any list or line of `Transfer-Encoding` that names chunked, any `Transfer-Encoding` or `Content-Encoding` at all and a body with no declared length are 413; a body of zero bytes with a declared length proceeds; other paths are left alone. | pure unit |
| `RenameSafetyTest` | ArchUnit guard, three rules: every non-static field under `rest/controller/api/wire` carries `@JsonProperty`, every `@DatabaseField` declares a non-empty `columnName`, every `@DatabaseTable` a non-empty `tableName`. Turns "a rename must never change a published contract or the schema" into a build failure; the column rule found the two `id` fields that relied on the field-name default. | architecture guard (ArchUnit + JUnit 5) |
| `SpaBundlePackagingTest` | Guards that `/static/ui/index.html` is on the test runtime classpath, i.e. the SPA bundle really is packaged into the jar by `processResources`. | pure unit (packaging guard) |
| `RateLimitStartupValidatorTest` | Startup fails, naming the offending property, for each value that would silently disable the throttle: a request budget of `0`, a zero or missing `interval`, a zero or negative `block-duration`, a client budget of `0` or negative, an `anonymous-burst` of `0` or negative and a zero or missing `anonymous-refill-interval`. The working configuration and the smallest anonymous settings start up and the `onApplicationEvent` entry point propagates the same failure. Keeps the config guard out of the constructor (handbook §3), the way `CredentialsStartupValidator` does. | pure unit |
| `CredentialsStartupValidatorTest` | Startup fails with the property name (`evergore.credentials.username`/`.password`) in the message for an empty, blank and absent username or password; a set pair starts up; the `onApplicationEvent` entry point propagates the same failure; the logged error names the environment variable that sets the value and never the value itself. Three tests boot a **real `ApplicationContext`** (without the `test` environment for the unset ones), one with a blank login and one each without the username and the password, so the listener wiring is pinned too, not just the validator method: a lost `@Singleton` would fail them, and an unset variable is pinned to end in the same message as a blank one, not in a binding failure. The boots run on `ThrowawayDatabaseFactory`. | pure unit + three real context boots |
| `BootSignalRecorderTest` | `awaitCollection()` unblocks both on `recordCollectionFinished()` and on `recordException()` (real threads, no timeouts), and the `dataLoaded`/`exceptionOccurred` queries flip false→true. Pins the boot-signal seam itself. | pure unit (concurrency) |
| `NoApplicationTextInHttpStatusTest` | ArchUnit guard, one rule: no class calls a reason-phrase-carrying `status(…)` overload. Covers all **six** that micronaut-http's response API offers, enumerated from the jar: `HttpResponse.status(HttpStatus\|int, String)`, `MutableHttpResponse.status(HttpStatus\|int, CharSequence)` and the `HttpResponseFactory.status(HttpStatus\|int, String)` the static helpers delegate to (missing that pair leaves a reachable bypass). `HttpStatus` is an enum and has no reason setter, so those six are the complete set. Each leg verified non-vacuous by a temporary probe calling all six; the rule flags every call by file and line. | architecture guard (ArchUnit + JUnit 5) |
| `BankEntryEqualityTest` / `StorageEntryEqualityTest` | Value equality of the two entry records: equal when all fields match, different for each single field in turn (timestamp, avatar, amount/quantity, name, quality, transfer type). The window-dedup in `EvergoreDataExtractor` compares entries by value, so this is load-bearing, not record boilerplate. | pure unit |
| `KbCitationGuardTest` | Guards every `docs/knowledge-base/*.md` file for a phantom backtick class reference: extracts candidate class names per `KbClassReferenceExtractor`'s inclusion rules (pinned by `KbClassReferenceExtractorTest`; a bare single-word class citation like `Configuration` is a disclosed blind spot the rule does not cover), resolves each against `KnownJavaSymbols`' classpath-backed lookup (the project's own compiled classes, every dependency jar, and the JDK, read from the test runtime classpath by listing class-file/module entry names, no bytecode parsing), and fails naming every unresolved `file:line: token`. Verified non-vacuous by injecting a temporary phantom reference into a `@TempDir` fixture. Scoped to Java `src/` references only: the documented React/TypeScript frontend symbols the extractor's rules still pick up in `frontend.md` never resolve against that scan, so they are named in an explicit disclosed-gap set (itself pinned to only ever accept `frontend.md`-rooted entries) rather than silently swallowed by skipping the file. The `test` task declares `docs/knowledge-base` as an input, so a change there alone reruns it. | architecture guard (ArchUnit + JUnit 5) |
| `SeleniumPageSourceTest` | Drives `SeleniumPageSource` against a `RecordingWebDriver` fake, using **injected `Clock` and `Sleeper`** so wait timeouts never touch real time: the driver is quit after a successful scrape **and** after a failing one (try/finally), the scrape failure propagates and is logged, both-fail contract is pinned (scrape failure propagates; both failures logged), and a timeout waits deterministically without real-time dependency. The login it delegates is covered here only at its seam: a failing sign-in logs exactly one `warn` that names the login and carries neither credential, and an absent username or password never reaches the login form. | pure unit (fake driver, injected clock/sleeper) |
| `GameFactsGuardTest` | Holds the catalog against `src/test/resources/gameCatalog/game-facts.tsv`, the committed record of what the game itself said (see "The recorded game facts" below). Every recorded price must be the catalog's price and every recorded recipe the catalog's recipe, and the failure names each divergence with the page it was read from and the date. It also pins that the guard really reaches every fact (671 price rows, 424 recipe rows, none skipped for want of a catalog entry), the headline counts the catalog rests on (the storage prices 433 entries, the market 229, together 483 of 601), that every row says where and when it was read, and that no guild member or storage-access line survived into the file. | pure unit (committed data file) |
| `CatalogLookupTest` | Pins `CatalogLookup`, the one description of how a scraped name resolves to a catalog entry: the catalog's own name, a recorded second spelling, a trailing magic affix stripped, an affix sitting before a ` [2H]` suffix, and nothing at all for a name the catalog has never seen. `EvergoreDataEvaluator` and `GameFactsGuardTest` both resolve through it, so neither can drift from the other. | pure unit |
| `EvergoreSessionTest` | Drives `EvergoreSession`, the one description of how the game is signed in, against the same fake: the configured username and password reach the fields the login form names for them, the browser is left on the game rather than on the world portal it passes through, the consent banner is clicked before the form is touched and its absence changes nothing, the world portal is optional (a login that goes straight to the game still arrives, and the portal's confirmation button is left alone when no portal was shown), and `openPage` waits for the page it asked for instead of reading whatever the browser still shows. Both the production scraper and `GameCatalogScrapeCheck` go through this class, so these cases cover the check's login too. | pure unit (fake driver, injected clock/sleeper) |
| `RunAcceptanceScenariosTest` | The cucumber-jvm suite: `@Suite` + `@IncludeEngines("cucumber")` over the classpath resource `features` (`src/test/resources/features/`, one `.feature` per capability, product language, handbook §5); glue package `dev.schoenberg.evergore.protocolParser.acceptance`; the default tag filter in `junit-platform.properties` excludes `@wip` and `@characterization`, and `./verify bdd` / `./verify focus <feature>` override it through the `test` task's forwarded system properties. Carries the catch-up's and the login's scenarios, all armed; what a scenario runs against: "The acceptance runner" below. | acceptance (cucumber-jvm on the JUnit platform) |
| `StepKeywordTest` | Dry-runs every scenario, `@wip` included, through cucumber's own step matching (`--dry-run`, the `message` formatter) and fails when one step definition is matched under two keywords, naming the pattern and the keywords (handbook §5, TIME-8): cucumber binds a step without its keyword, so a precondition reused as an action compiles and runs. Asserts it read step definitions at all, so an empty dry run cannot pass. | acceptance guard (cucumber dry run) |
| `KbClassReferenceExtractorTest` | Pins the candidate rules `KbCitationGuardTest` extracts by: a compound-PascalCase name in backticks is a candidate, a dotted member access yields only its leading segment, and a token without a lowercase letter, a single-word token and the stoplisted names that are no project class are not. | pure unit |
| `KnownJavaSymbolsTest` | `KnownJavaSymbols` resolves a class of the project's own source and a dependency class the source never uses, and does not resolve a made-up name. | pure unit |
| `FilterChainOrderTest` | Pins the order of the seven HTTP filters: the audit log, reading the login, the rate limit, the answer to an unreadable request, the access check, the login body limit, and last recording a page load. | pure unit |
| `PageLoadRecordingFilterTest` | Pure unit tests over a filter chain that answers with a given status: a navigation with a login answered with the page is recorded as a page load, under the folded name of the login's account, at the moment of the clock (`RecordedUsage` keeps the records); an address of the API, of a file, `/health` or `/login`, a request that does not want HTML, one that is no `GET`, a navigation answered with anything but the page, and one without a login record nothing; a navigation answered with 304 counts, the page shown from the browser's cache. | pure unit |
| `LedgerNameTest` | `LedgerName` encodes a member's name into the ledger path the way the SPA does, for spaces, umlauts, punctuation and the reserved characters `&`, `?`, `#` and `+`. | pure unit |
| `GeckoDriverExecutableTest` | Pins `GeckoDriverExecutable`: parallel first starts look the driver up once; a look-up that failed, answered no executable or answered a non-executable file is tried again, and so is a kept driver that lost its executable bit or vanished; a driver pinned by its system property is taken before one on the PATH, which is taken without a look-up; with neither, the driver is looked up. | pure unit |
| Fakes & stubs | `LoggerSpy` (records info/warn/error messages), `FakeMetaInformationRepository` (in-memory map), `EvaluationResultFixture` (builds an `EvaluationResult` one component method at a time, an empty list for each component it is not told, and passes every list through unchanged), `BankRepositoryStub` / `StorageRepositoryStub` (thin subclasses of the generic `LedgerRepositoryStub`), `RecordingWebDriver` (scriptable Selenium `WebDriver`: click targets, elements a page does not carry, and a `stopNavigating` that freezes the browser where it is), `MutableClock`/`CountingSleeper` (wait timeouts without real time), `ThrowawayDatabaseFactory` (opt-in through the `test.throwaway-database-path` property: a context booted with it keeps its `Configuration` on that file under `build/tmp/test/`, never on `database/temp.sqlite`, and an initial delay no suite outlasts, because the scheduled job outlives `close()` and would otherwise open a real Firefox and try to sign in to the live game once its 30 s ran out, orphaning the browser when the JVM exits; measured 2026-09-23: a JVM kept alive 45 s past the two startup-validator classes spawned two geckodrivers ~37 s after their boots without it, none with it), `SpiedLoggerFactory` (opt-in through `test.spied-logger`: a `LoggerSpy` replaces the `Logger` bean, so a test injects the spy of its own context; a `@MockBean` logger fails where the service logs at its start, because under `rebuildContext = true` the context, and that first call, comes before the test instance and binds the previous instance's spy), `FixedRandom` (fills every draw with ones, so a drawn admin key is known) and `FixedAdminKeyFactory` (opt-in through `test.fixed-admin-key`: the admin key drawn from it), `SqliteFile` (raw SQL on the throwaway file behind a repository test, over a connection of its own, an exclusive lock taken without waiting, the commits a piece of work cost, off the file change counter, and a column's committed values over a fresh connection). Hand-written, no mocking framework. | helpers (no `@Test`) |

**The cases of the collection tests** (their rows above name the subject only):
- `CollectionsTest`:
  - the daily collection runs through the use case, logs `Daily collection started.` and leaves a failure of the run to the scheduler;
  - a collection started by hand runs on the background executor, not in the caller;
  - it logs `Collection started by hand.` when accepted;
  - a start by hand is refused while the daily collection runs (the stubbed run calls back into the use case) or while one started by hand runs,
    and only one run happens;
  - `runningSince()` names the start of the running collection, daily or by hand, and is empty once it ended;
  - a failed collection started by hand logs `Collection started by hand failed.` with the error and ends, as a failed daily one does;
  - a daily collection that falls due while one runs is skipped with `Daily collection skipped: a collection is already running.`,
    leaves the running one as it is and is not made up (the next daily one runs);
  - a start by hand is accepted 60 and refused 59 minutes after the start of the last collection, daily or by hand,
    and `TooEarly` names the moment from which it is accepted;
  - a collection that failed still counts for the hour, a refused start by hand and a skipped daily collection count as no start;
  - `nextStartByHandFrom()` names that moment only while the hour since the last start has not passed and no collection runs.
  - a start by hand that comes between the check and the mark of the daily collection is refused;
  - a daily collection that comes between the check and the mark of a start by hand is skipped;
  - the second thread starts from the clock's reading inside the owner's lock;
  - the test waits until that thread is blocked on that lock, with no timeout;
  - where the lock has moved to another object, that wait fails an assertion instead of spinning forever.
  - a start by hand that the executor refuses frees the owner;
  - such a start rethrows the refusal, also for an executor that was shut down;
  - such a start logs `Collection started by hand failed.` with the refusal before the refusal is rethrown;
  - such a start counts as no start;
  - an `Error` of the executor frees the owner too;
  - the next start after it is accepted.
  - `state()` names the running start and no next start while a collection runs, and the next start and no running start once it
    ended within the hour.
  - `state()` reads the two as one state while another thread ends the collection;
  - the test lets that thread start from the read of the running start;
  - the test waits until that thread is blocked on the owner's lock, with no timeout.
- `CollectionControllerTest`:
  - `POST /api/v1/admin/collection` answers 202 and starts one collection;
  - only the admin role starts one: no login 401, a member's login 403, then the admin's 202 with one start in all;
  - a collection running answers 409 `running`, a start within the hour 409 `too-early`.
- `AdminStatusControllerTest`, the collection fields (its other cases stand in its row):
  - `collectionRunningSince` and `nextCollectionFrom` are read from a stubbed `Collections`, each `null` while the other is set.
  - the two collection fields come from one `Collections.state()` reading, not from two.
- `GameProtocolsTest`:
  - a read waits until the release, asked from a second thread;
  - the test waits for that thread to ask before it reads its answer;
  - the test waits for that thread to be parked in the hold, timed or not, before it reads its answer;
  - only the reads asked before the release wait;
  - a held read of an unreachable game throws after the release;
  - awaiting an answer nobody holds is refused;
  - the 120-second bound of a held read is a hang guard under a recorded wall-clock exception (decision 2026-11-26);
  - the bound never decides a verdict.
- `TrackedCollectionsTest`:
  - `awaitFinished()` returns only once the collections it was given finished;
  - a second thread awaits a held collection;
  - the test waits until that thread is parked;
  - a collection runs inside the fault window where saving the figures can be refused.

- `GuildCollectionTest`:
  - a successful cycle records `lastSuccessfulScrape` and `lastSuccessfulRecompute`;
  - a failed scrape still runs the recompute: `evaluateData` is called, `lastScrapeFailure` and `lastSuccessfulRecompute`
    are both recorded and `lastSuccessfulScrape` stays empty;
  - a failed recompute is rethrown and leaves `lastSuccessfulRecompute` empty beside a recorded `lastRecomputeFailure`;
  - the `PostCollectionHook` does not run when the recompute throws;
  - the hook still runs after a failed scrape as long as the recompute that follows succeeds;
  - the run's unknown items and failed avatars go to `LastRunStatus` in the same `recordSuccessfulRecompute` call;
  - the accounts of every known avatar are created after the recompute and after a failed scrape too, none when the recompute fails;
  - a failure while creating the accounts is logged as an error, keeps the recompute's outcome and still lets the hook run;
  - the read of the game is logged as `Extraction started...` and `Extraction finished!`, without calling the collection scheduled.

**The shell suites beside the build** (each leg and its refusals:
[build-run-deploy.md](build-run-deploy.md), "Git hooks"):

- `hooks/self-test-legs` runs the template's legs and two of the project's, each on a copy of the
  staged tree:
  - `deploy`, which runs `sh deploy/self-test` whenever a commit touches `deploy/`;
  - `release`, which runs `sh release/self-test` whenever a commit touches `release/`.
- `hooks/self-test` holds the template's cases and the project's appended ones:
  - a commit that deletes a key file passes;
  - a credential literal added to a tracked file leaves no commit;
  - a rebase that commits a credential literal into a nested path or the root commit is recorded;
  - `content-gate` passes a commit that adds only the template baseline;
  - the host-path allowlist lets the production image's `/home/app/` through;
  - the deploy and release legs refuse a failing or removed self-test, pass a passing one and run
    nothing for a commit outside their folder;
  - `content-gate` passes a comment in a script under `deploy/` or `release/`.
- `gate/self-test` holds the template's cases and the project's appended ones:
  - a path git quotes, in a fold of a lens report, in a strand that changes a `src` path and in a
    doc-only strand;
  - `grid/compose.yaml` read as a frontend build file;
  - the `release/` Python test paths the dossier check counts as tests;
  - the project's own `gate/authentication-surface` read against the repository.

### Instants beside their text

- `UtcDateStringTypeTest` writes UTC with the milliseconds as six ASCII digits:
  - in a zone with summer time;
  - under a locale with digits of its own (`fa-IR`).
- `UtcDateStringTypeTest` reads:
  - the six-digit fraction as milliseconds;
  - a text without a fraction as whole seconds;
  - a text before the epoch.
- `LedgerReadsTheInstantTest`: a row without its instant fails the read with a message naming the
  row.
- `DatabaseMigrationTest`, the fill of `last_updated_at`:
  - a stored `last_updated` gets the instant its Berlin minute names when `last_updated_at` is
    missing, unreadable or names another minute;
  - in the hour the clocks go back the fill takes the earlier pass;
  - an instant in the second pass that names the same minute stays;
    - a fill comparing against the earlier pass fails it;
  - a `last_updated` that names no minute is logged and leaves `last_updated_at` alone.

## Boot-signal seam

- `SmokeTest`, `ProtocolEvaluationAcceptanceTest`, and `HealthEndpointTest` need state written by a
  context bean at startup (the `@Scheduled` collector finished, data was loaded, an exception
  fired) and read back in the test body.
- They observe it through an injected, DI-shared **`BootSignalRecorder`** (`@Singleton` scope via a
  test `@Factory`), **not** `static` flags: this bridges the `@MockBean`/context lifecycle and the
  JUnit test-instance lifecycle without global mutable state. The mock-bean helpers get the
  recorder by constructor injection and write to it; the test injects the same instance and reads
  it.
- A `@TestInstance(PER_CLASS)` + instance-fields alternative was tried and broke `SmokeTest` (the
  startup signal went unobserved, causing a timeout).
- The recorder owns `awaitCollection()`, deduplicated across the tests. It blocks on a
  `CountDownLatch` with **no timeout**: the test returns exactly when the collection finishes, so
  it is deterministic on any hardware (slow machines just wait longer, they never flake).
  `recordException()` releases the latch too, so a failed boot fails the `exceptionOccurred()`
  assertion instead of hanging forever.
- The acceptance + health tests call it from `@BeforeEach`: it's a shared, non-test-relevant
  precondition, not a per-test arrange (handbook §6). `SmokeTest.applicationIsStarting` is the
  exception: there the collection completing *is* the behaviour under test, so the await stays in
  the test body.
- `SmokeTest` awaits it in `@BeforeEach` too, for the tests that seed rows: the collector's **full
  recompute overwrites the meta sums**, so a seed written while the run is still going would be
  replaced, and the order of the two writes is otherwise undefined.

## The acceptance runner

What a scenario runs against (`dev.schoenberg.evergore.protocolParser.acceptance`, handbook §5):

- **A fresh service per scenario** (author choice 2026-09-28): the real Micronaut context and
  server on a random port, against its own SQLite file under `build/tmp/acceptance/`, started in
  `ServiceHooks`' `@Before` and closed in its `@After`. Environments `test` and `acceptance`; the
  test beans of the `acceptance.service` package carry `@Requires(env = "acceptance")`, so no
  `@MicronautTest` class sees them.
- **The scenario's world** (`acceptance.world`) lives outside the context and is handed in with
  `ApplicationContextBuilder.singletons`, so it outlives any one context; cucumber-picocontainer
  shares it between the step classes of one scenario.
  - `GameProtocols`: the game's bank and storage protocol pages, newest entry first; the
    `PageSource` bean reads them in place of `SeleniumPageSource`. `the game's bank protocol
    shows:` (or `storage`) replaces that page with its text line for line, lines no entry can hold
    included; a movement recorded into a page shown as text fails the step. `the game cannot be
    reached` makes the read throw, as a failed sign-in does.
  - The game can be slow to answer: `holdTheNextAnswer()` makes a read wait until `release()`.
    - `awaitAsked()` returns once a read waits, so a step knows the collection is running without a
      sleep.
    - A held read that finds the game unreachable throws after the release.
    - A held read nobody releases fails after 120 seconds.
  - A ledger table under `Given` (`the guild bank ledger holds:`) writes its rows into the
    protocol and stores them through the real `EvergoreDataExtractor` at once: "the ledger holds"
    means the stored ledger, whether or not a collection follows. A later collection reads the
    same pages, and the extractor's dedup keeps them stored once.
  - `ScenarioTime`: the one clock, in Berlin wall-clock time; `the daily collection ran at` sets
    it, `has run` sets it to 05:00 the morning after the newest movement (TIME-4), unless a `the
    clocks of the service and of the member's/admin's browser read` step pinned it: then the
    collection runs at the pinned moment.
  - `LedgerFaults`: a `java.lang.reflect.Proxy` around the ledger and meta ports, installed by
    `BeanCreatedEventListener`s (author choice 2026-09-28): a member's stored movements fail every
    read naming the member, only while a collection runs; withheld figures fail every read of the
    meta store outside one, and figures that cannot be saved fail every call on it inside one, so
    the recompute fails as a whole. It knows the port types only, no method or schema.
  - `ServiceLog`: every line the service writes through its `Logger` port, recorded by
    `RecordedLog` (a `BeanCreatedEventListener` wrapping the port) before it reaches SLF4J. "The
    service's log" in a scenario is this record; the framework's own logging is not in it. A
    collection against a reachable game fails its step unless it logs that it read the game, so a
    scrape that crashes cannot pass for one that found nothing.
  - `OperatorSettings`: the environment variables and throttle settings the operator starts the
    service with.
  - `ScenarioPasswords`: the passwords each reset issued to each avatar, in the order of the
    resets.
  - The world object, and so `ScenarioPasswords`, outlives a restart of the service.
  - A reset is a step that logs in as `admin` with the admin key the log names and asks the service
    for it.
  - `the admin has reset the password of every account` takes the names from the admin's list of
    accounts.
  - The account's creation hands no password to anyone, so no scenario has a password before a
    reset.
  - While the first browser's latest login is the admin's (`LoginForm.wasLastUsedByTheAdmin`),
    `the admin has reset the password of …` and `the admin resets …` go through the admin page
    (`AccountResets`).
  - The reset goes through the admin page so the password shown beside the name is the one a later
    step reads.
  - Once a member logged in on that browser the step asks the service's route as above, since the
    admin's login would replace the member's.
  - `the operator finds the password the reset issued to … nowhere in the answer/the log` looks
    in the body of the list of accounts the client asked for, or in the log as read by `the
    operator reads the service's log`.
  - `<name> has chosen the password P` is a state, not an action.
  - It stores P's hash through the production `PasswordHasher` and the account repository of the
    running service, state `CHOSEN`.
  - `<name> has chosen the password P` ends no login and logs no one in.
  - `<name> has chosen P in place of the password the reset issued` goes through the service as the
    member's choice does.
- **The daily collection is fired by hand**: `ManualTaskScheduler` replaces the `scheduled`
  `TaskScheduler`, records the fixed-delay job `@Scheduled` registers instead of starting it, and
  runs it when a step says the collection runs, through the same runnable the scheduler would
  call. The step asserts exactly one job ran; Micronaut's health monitor, the only other
  fixed-delay job, is switched off in this context (`micronaut.health.monitor.enabled`).
  A daily collection can be fired on a thread of its own:
  - `RunningService.startTheDailyCollectionInTheBackground` fires it on that thread;
  - a step that says a daily collection starts (and runs until a step finishes it) fires it that way;
  - a step that finishes it joins it (`RunningService.awaitTheDailyCollectionInTheBackground`);
  - the join rethrows what the collection failed with, an `Error` included.
- **A collection started by hand runs on `TrackedCollections`**, which replaces the `collections`
  executor in the acceptance context:
  - it runs each collection inside the fault window of `LedgerFaults` as the daily one does;
  - `awaitFinished()` waits for every collection it was given, so a step that says "finished" knows it is.
  - The fault window is per thread (`LedgerFaults`), so a page read during a held collection is no
    part of it.
  - `CollectionRuns` remembers each collection's start and the log's size at that moment, which the
    steps "N minutes after the start of the daily collection", "… of the collection started at
    13:00", "since the start of that collection" and "since the start of the collection of <moment>"
    read.
- **Starting a collection (`CollectionStartSteps`)**: a step that says a collection starts, started
  or falls due:
  - sets the scenario clock;
  - holds the game's next answer;
  - starts the collection, on the admin page through the button of the first browser, or of the second where it
    says "on another browser";
  - starts the daily collection on a thread of its own;
  - waits until it asks the game, so it runs;
  - "finishes" or "has finished" releases the game and waits for it;
  - a daily collection that falls due while one runs is fired at once and skipped;
  - the release and the wait also end each scenario (`ServiceHooks`), so no collection outlives its service.
  - the negative steps `the admin page offers no "X"`, `the admin page reads no "X"` and `the page opened before still offers no "X"` first check that the page is
    the loaded admin page, so a blank page fails them.
- **The service as the operator deploys it**: the startup scenarios and the throttle restart the
  service without the `test` environment, so `application.yml`'s throttle defaults hold and the
  secrets come from `OperatorSettings` through a property source with Micronaut's
  environment-variable convention, where a `Given` unsets or blanks one; the process's own
  environment is left out.
  - `the service's time zone is "<zone>"` sets the JVM's default zone, which an `@After` hook for
    `@time-zone` restores.
  - The step refuses a scenario not tagged `@time-zone`.
  - `junit-platform.properties` maps `@time-zone` to JUnit's global exclusive resource, so no other
    scenario runs beside one that changes the zone of the whole JVM.
  - A start the service refuses never reaches the server's start, so no port stays bound.
  - Micronaut counts the context as running only after its startup event, so the beans made before
    a refusal are left undestroyed.
  - `the service has been restarted since` closes the context and starts a new one on the same
    SQLite file and the same port, with the run outcomes held in memory gone: a page that is open
    keeps asking the address it came from, and its login, signed by the old context, ends.
  - The old port is bound again once the old server has let go of it, which `RunningService` waits
    for, up to 15 s.
- **Service work runs on a thread of its own** (`OwnThread`): Micronaut forks ForkJoin tasks while
  it starts, and on a worker of cucumber's parallel pool the join steals another scenario onto the
  same thread, which then shares the first one's world (measured: `Cannot stop. Current container
  state was: DISPOSED`, `No bean of type EvergoreDataExtractor`).
- **The member through the browser** (`MemberBrowser`): a pool of browsers (`Browsers`), each
  started once and reused by later scenarios, at most one per scenario running at a time, cleared
  to `about:blank` between scenarios and quit in `@AfterAll`. The pool and the geckodriver path
  its starts share (below) are the run-scoped static state the steps keep (author decisions
  2026-09-28 and 2026-10-16, [open-questions.md](../open-questions.md)):
  cucumber-picocontainer knows no run scope, and a browser per scenario costs a cold start of
  about 20 s. The pool does not tell browsers apart: it holds one choice per run (the
  `EPC_ACCEPTANCE_*` variables, read once), so a step that needs a second browser at the same time
  has to give the pool a key first. `MemberBrowser.leave()` returns a driver to the pool only after its
  cleanup succeeded; a driver whose cleanup failed is quit and dropped (`Browsers.discard`, which
  forgets it only once `quit` succeeded; `quitAll` quits every started driver, each in its own
  `try`, clears the set whatever happens, and rethrows the first failure with the others suppressed,
  so a `quit` that throws a runtime exception does not stop the others), and the cleanup failure stays the exception
  `leave()` throws, with a failed `quit` attached as suppressed.
- **A member's browser in its own real-world time zone** (`TimeZoneBrowser`,
  `BrowserChoice.startInTimeZone`) skips the pool rather than keying it.
  - geckodriver has no session capability for the browser process's time zone.
  - `GeckoDriverService.Builder.withEnvironment` sets `TZ` on the geckodriver process it starts.
  - geckodriver's child Firefox inherits that `TZ`.
  - Measured: the page's `resolvedOptions().timeZone` reads the given zone.
  - A dedicated `FirefoxDriver` is built once for the scenario that asks.
  - It is quit in `leave()` instead of returned to `Browsers`, since a `TZ` env var takes effect at
    process start only.
  - It runs on local Firefox only, since the grid has no equivalent wired up yet.
  - Right after it starts, `TimeZoneBrowser` asserts the browser's own `resolvedOptions().timeZone`
    equals the requested zone, so a silent fallback to the container's UTC fails loudly.
- **Reading a page:** one `executeScript` per view (`read-overview.js`, `read-ledger.js`,
  `read-navigation.js`, `read-admin.js` under `src/test/resources/acceptance/`) returns the rendered
  text as JSON.
  - `read-navigation.js` returns the page frame's links with their `href` and current mark.
  - `read-navigation.js` also returns every `href` on the page.
  - A note's text is read the way a reader of the `role=note` gets it (none inside `aria-hidden`).
  - A mark or a note a step names is also read the way the member sees it (`ShownNotes`,
    `find-note.js`): focused, then the text WebDriver reports as displayed, so a note the
    stylesheet never shows fails.
  - A colour a step names is read as the browser computes it (`ComputedColours`), anchored to the
    design tokens.
  - `colour-of-token.js` reads a token through a probe element.
  - `find-cell.js` finds a member's figure cell.
  - `find-stat.js` finds a figure of the guild's position.
  - `colour-of-figure.js` reads the colour of the element holding the figure's last text node, its
    text-fill colour where set, so a child element's colour or a text-fill colour overriding the
    cell or box cannot hide.
  - A credit or debit figure equals `--color-positive` or `--color-negative`.
  - An uncoloured figure equals `--color-text` and its parent's colour.
  - That parent equals `--color-text` too, so a rule painting a whole row fails.
  - The admin reads through the same `MemberBrowser`.
  - `read-admin.js` also returns the account list's rows (`ShownAccount`: name, role, the role
    choices the field offers (none beside the viewer's own account), `ruht` mark, latest login, the
    password a reset issued).
  - `read-admin.js` also returns the reset question the page asks; reading waits until the usage
    section has its table or its outcome.
  - `read-usage.js` returns the usage table (`UsageTable`): the window chosen, the column heads, and
    each row with its kind (account, guild, admin key) and cells, the lines below the table that
    name the ledgers of others the members opened (`usage-ledgers-line`) and the names under
    "Nie genutzt" (`usage-never-used`).
    - It returns none of those lines and names where the page draws none.
  - `read-notice.js` returns the notice about the usage records (`Notice`): its text, its buttons
    and every button of the page's content.
    - "The page says" reads the notice's text beside the status messages.
    - "The page does not say" reads the page the step's actor looks at (`ViewedBrowser`), not the
      first browser's.
  - Both reads first wait for the account area (`logged-in-as`) or the login page
    (`MemberBrowser.awaitTheAccountShown`).
    - `follow` waits for it too, then looks for the link at once.
    - A missing link fails at once with `NoSuchElementException`.
    - A wait that runs out there fails with an assertion that names the address and the text the
      page showed instead.
    - Why: the notice renders in the same commit as the account area, from the answer of
      `GET /api/v1/me`.
    - A notice judged absent before that answer is shown proves nothing.
  - `the admin opens the admin page` reuses the login the admin holds (`AdminsBrowser`, from
    `UsageActors`: the admin key's, or an admin account's on another browser), so a usage count
    sees no extra login; without one it logs in with the admin key, and a member's login in the
    same browser drops the admin's.
  - Before the admin opens the admin page and before the operator asks for the usage figures, the
    glue awaits the usage records written (`RunningService.awaitTheUsageWritten`, the queue's
    `awaitWritten`), so a slow write cannot turn a scenario red.
  - `UsageActors` keeps each actor's login moment and browser for the steps that act "N days
    after logging in"; a member who logs in "after the admin" does so on the second browser.
  - A scenario with up to three members lets them log in on the three browsers of a scenario
    (`MemberBrowser`, `SecondBrowser`, `ThirdBrowser`: "the member", "the other member", "the third
    member").
  - `ServiceHooks` leaves all three browsers.
  - A member's page load and every move in the page wait for the page's report to reach the service:
    - the wait makes what the member did count when the admin looks;
    - the count is the resource timing entries of `/api/v1/usage/events` the page has completed;
    - the count is kept per document (`ReportsSeen`: the document's `performance.timeOrigin` and
      its count);
    - a move that turns into a full navigation waits for the first report of the new document;
    - a page load (`openHref`, `reload`, `openExactly`, the login form) waits for one report;
    - a move (`follow`, `followTheLinkIn`, `followALinkFromAnotherSite`, a ledger's column header,
      the switch of the last column, a sort of a roster table) waits for one more than before it
      (`MemberBrowser.awaitAReportSince`);
    - the login page counts as done;
    - the login page reports nothing;
    - a step that lands on the login page waits for no report;
    - the buffer of resource timing entries is raised to 100000 at each reading;
    - the count does not stop at the browser's default of 250.
  - A wait for a report that runs out ends quietly:
    - the hang guard never decides there (handbook §6);
    - the step's own assertion or the admin's count decides.
  - A move that sends two reports (`/password` redirected to `/overview` for an account that cannot
    change its password) lets its second report satisfy the next step's wait early.
  - No scenario moves so before it counts.
  - `read-admin.js` also returns each findings list (`ShownFindingList`: heading, text, every link,
    and its `[data-testid=finding]` entries as `ShownFinding` with their `ShownLink` text and
    `href`).
  - `MemberBrowser.followTheLinkIn(list heading, entry text)` finds the entry by its own text under
    the list's heading and follows its link, awaiting the move.
  - `the admin has opened the admin page` (`RoleChangeSteps`) is the `Given` before the follow step
    `the admin follows the name in the entry {string} under {string} on the admin page`.
  - `the ledger shows a movement of {int} {string}` reads the quantity and item columns of the
    ledger the move reached.
  - No separate pool exists per actor (handbook §5).
- **`MemberBrowser` hands out its parts** through accessors.
  - `opening()`: `DashboardOpening`, which opens a page logged in with the admin key from the
    service's log (`ServiceLog.adminKeyNamed`) unless the browser already holds a login.
  - `loginForm()`: `LoginForm`, which logs in and chooses a password through the login page.
  - `accountResets()`: `AccountResets`, which asks the reset question beside an account on the open
    admin page, answers it by its button and resets (ask, confirm, wait for the password the page
    shows beside the name), all by the test ids of the account table.
  - The steps record the password read off the page in `ScenarioPasswords`.
  - A reset through the page and one through the service's route are told apart by nothing a later
    step reads.
  - `accountRoles()`: `AccountRoles`, which picks the role in the field beside an account and waits
    until the field is enabled again and shows it.
  - While the first browser's latest login is the admin's, `the admin has chosen … as the role of …`
    goes through the admin page (`AccountRoles`), and asks the service's route once a member logged
    in on that browser, as the reset does.
  - The scenario that reads a page before another browser changes the role opens it on the second
    browser and makes the other choice on the first, since a member's login on the first browser
    would replace the admin's.
  - `clock()`: `ShiftedClock`.
  - `timeZone()`: `TimeZoneBrowser`.
  - `colours()`: `ComputedColours`.
  - `notes()`: `ShownNotes`.
  - `noticeAnswering()`: `NoticeAnswering`, which presses the notice's button and waits until the
    notice is gone and the service says by `GET /api/v1/me` that it no longer stands:
    - it waits for the account area first, then looks for the button at once;
    - a missing button fails at once with `NoSuchElementException`;
    - the fire-and-forget answer has reached the service before a step logs out or restarts it;
    - a wait for the notice's end that runs out ends quietly, a hung fetch of `GET /api/v1/me`
      included (`ScriptTimeoutException`);
    - the hang guard never decides there (handbook §6);
    - the step that judges the notice afterwards decides.
  - `MemberBrowser` itself keeps the driver's lifecycle and the navigation.
- **The operator reads over HTTP, not the browser** (handbook §5): `HealthReport`
  (`acceptance.world`) `GET`s `/health` on the running service's port, with the admin key's login
  unless the step says without, and parses the `lastRun` indicator's `details`, so a step comparing
  "the admin page" against "the health report" (`{surface}`, `acceptance.steps.Surface`) reads
  each the way its actor really would; `AdminReport` and `HealthFacts` (`acceptance.operator`) read
  the same dates and name lists off either.
- **A client's raw request** (`ServiceRequests`, `acceptance.operator`): an HTTP/1.0 `GET` written
  on a socket, because `java.net.URI` refuses the garbled addresses the security scenarios send.
  The client's network address travels in the `X-Acceptance-Client-Address` header, which
  `AcceptanceClientIp` (test source in `rest.filter`, replacing `ClientIp` in the acceptance
  environment) takes before the socket's own address: no local socket comes from `203.0.113.7`.
  The throttle's windows move on `ScenarioTime`, starting off the clock's ten-second grid and 30 ms
  a request, so neither a fixed window nor a count from the latest request passes; no step waits
  one out.
- **The browser's clock** (`ShiftedClock`) is shifted with a WebDriver BiDi preload script
  (`script.addPreloadScript`) and checked with `script.evaluate` in the page's realm, because the
  classic `executeScript` runs in a sandbox that does not see the page's `Date`.
- **A local Firefox start takes the geckodriver kept for its test JVM** (`GeckoDriverExecutable`):
  the pool's start and the dedicated time-zone one build their `GeckoDriverService` in
  `BrowserChoice.geckoDriver`, which hands the kept file to `usingDriverExecutable`.
  - The look-up keeps Selenium's own order: `webdriver.gecko.driver`, defaulting to a geckodriver on
    the PATH, then Selenium Manager.
  - Selenium Manager runs only when neither `webdriver.gecko.driver` nor a geckodriver on the PATH
    answers.
  - A look-up runs again only while no executable file is kept.
  - Why: Selenium 4.7.2's `SeleniumManager.getBinary` publishes the binary it unpacks before the
    file is written and executable, so parallel first starts ran it half-written ("Text file
    busy", "Permission denied").
  - Selenium Manager then answers an empty path.
  - On the default driver service that empty path fails the start with an `IllegalStateException`
    at `Require.java:314`.
  - Only an executable file is kept.
  - A look-up that failed or answered no executable file is tried again on the next start.
  - A kept driver that is no longer an executable file is looked up again.
- **A grid start takes no geckodriver.**
- **`AcceptanceBrowserStartTest` keeps the acceptance code off the default driver service**, in
  three ArchUnit rules:
  - nothing calls `FirefoxDriver`'s service-less constructors, `FirefoxDriver.builder` or
    `GeckoDriverService.createDefaultService`;
  - no code unit but `BrowserChoice.geckoDriver` constructs a `GeckoDriverService.Builder`;
  - `BrowserChoice.geckoDriver` calls `GeckoDriverExecutable.ofThisJvm` and the builder's
    `usingDriverExecutable`.
- **The browser smoke tests start through the production browser** (`Browser.java`).
  - The production browser runs Selenium Manager on each start.
  - JUnit runs the smoke classes one after another.
  - `junit-platform.properties` runs only the scenarios in parallel.
- **Two suites side by side are kept apart by the build lock of `./verify`**, not by Selenium
  Manager.
  - Selenium Manager's cache, `~/.cache/selenium`, has no lock of its own.
- **Parallel**: `junit-platform.properties` runs 4 scenarios at a time;
  `EPC_ACCEPTANCE_PARALLELISM` overrides both the parallelism and the pool's maximum (the pool
  grows to its maximum while a worker blocks, so the parallelism alone does not bound it).
- **Where no browser exists** (the production image's build stage) a browser-driven scenario is
  skipped (`TestAbortedException`), like the browser smoke tests.
- **Measured** (2026-09-28, devcontainer, 12 cores, local headless Firefox unless named; what ran
  is in the decision row of that day, [open-questions.md](../open-questions.md)):

  | Run | Wall time |
  |-----|-----------|
  | `./verify bdd` (every `@wip` scenario) | 191 s, of which the suite 145 s |
  | the acceptance suite inside `./verify all` | 29 s (the whole gateway 535 s) |
  | the armed overview scenarios, one at a time | 74 s |
  | the same, 2 / 4 / 6 at a time | 48 s / 41 s / 42 s |
  | the same on the grid, 4 at a time: Firefox / Chrome / Edge | 43 s / 41 s / 42 s |

  - A worker's first scenario takes about 20 s, the browser's cold start and the first context;
    every later one 3 to 4 s. Beyond 4 at a time the cold starts dominate a run this short.
  - A scenario that ends on an undefined step still boots its service in `@Before`, so an
    unbuilt cluster costs `./verify bdd` about 2 s a scenario, half a second of wall time at 4 at
    a time.

## Coverage map

**Has tests:** `EvergoreItem` (value math per item kind **plus** two all-items golden-master rules over the whole catalog) · `MetaInformation` (serialization) ·
`EntryFactory` / `EntityParser` (the parsing contract: headline→entry, type mapping, quality defaulting, `+1` merging, quantity merging, `Impressum` terminator, malformed/out-of-range dates) · `EvergoreDataEvaluator` (bank aggregation, storage valuation, unknown item fallback + per-occurrence counting, full-recompute overwrite + idempotence + failed-run self-heal, avatar union, Berlin wall-clock `last_updated`) ·
`EvergoreDataExtractor` (parse→persist pipeline, window dedup via `getAllSince(min scraped timestamp)`: heals a still-visible entry missing from the database, no-duplicate + surplus-only dedup, oldest-first ingest) ·
`BankDatabaseRepository` / `StorageDatabaseRepository` (`getAllSince` inclusive boundary, `getAllFor(avatar)` materialised on return, every read leaving nothing open, `countFor` per avatar, one commit per `add`, a file database) · `SqliteDatabase` (a commit SQLite refuses and a rollback SQLite makes itself leave no transaction and none of the rows, a transaction takes the write lock when it begins) ·
the **evaluate→overview pipeline end-to-end** via `ProtocolEvaluationAcceptanceTest` (the JSON contract byte-exact, plus its paging and error cases) ·
`LastRunStatus` (record + read, incl. unknown item names) · `LastRunHealthIndicator` (UNKNOWN / UP / DOWN + detail, incl. the unknown-item detail) ·
`GuildCollection` (records each successful and each failed scrape and recompute; forwards unknown items) ·
`/health` endpoint + the paths it does not stand for via `HealthEndpointTest` ·
the **access scope in both directions**: the default-deny rule itself (`PublicPathsTest`) and over HTTP incl. the traversal pair and an unmapped path (`AccessScopeTest`), on the canonicalized path (`PathCanonicalizerTest`) ·
the **rename safety** of the JSON contract and the DB schema (`RenameSafetyTest`) ·
`TransferType`→German mapping (`toGermanString`) · `ApplicationExceptionHandler` exception→HTTP visitor dispatch + token-free logging + severity by mapped status +
the reason phrase staying free of the requested value, through the real Netty write (`ApplicationExceptionHandlerHttpTest`) ·
the pots of requests with a login (`LoginPotsTest`: no lost counts under 20 threads, deterministic expiry, merging, the bound), the bucket of a client without a login and the bound on its map (`AnonymousBucketTest`, `AnonymousBucketsTest`), the limit applying to every path, a head the server cannot read included (`RateLimitFilterTest`, `UnreadableHeadServerTest`, `UnreadableHeadReplacerTest`, `UnreadableHeadRescueTest`, `HeaderRescueTest`, `UnreadableRequestTest`, `UnreadableRequestFilterTest`), and the audit line for every request (`RequestAuditLogFilterTest`) ·
`RateLimitStartupValidator` (startup aborts on any rate-limit value that would disable the throttle) and `CredentialsStartupValidator` (startup aborts on an unset/blank Evergore login, pinned through a real context boot) ·
the SPA seam: history fallback vs. 404 in both directions (`SpaHistoryFallbackTest`, `SpaNavigationPathsTest`), bundle packaging (`SpaBundlePackagingTest`) and the bundled SPA painting real API data in a real browser (`DashboardBrowserSmokeTest`) ·
`BankEntry`/`StorageEntry` value equality (load-bearing for the window dedup) ·
`SeleniumPageSource`'s driver lifecycle (quit on success and failure, failure logging, deterministic wait timeout via injected clock/sleeper) and, in `EvergoreSession`, the sign-in both it and the catalog scrape use (the configured credentials reach the form, the consent banner is optional, the browser ends on the game; a failed login warns without leaking them) ·
`BootSignalRecorder` (the boot-signal seam itself) ·
and *indirectly* via `SmokeTest`: controllers, filters, repositories, the job.

**Most important UNTESTED logic:**
1. **`SeleniumPageSource`'s scrape itself**: navigation and pagination against the live site
   (inherently hard), and whether the login the form submits is actually *accepted* there. The driver
   *lifecycle* is covered by `SeleniumPageSourceTest` and the login *form interaction* by
   `EvergoreSessionTest`, both against the fake driver; only the live round trip is not.
2. **Repositories**: that `getAllFor` leaves out another avatar's rows has no adapter test.
   - It is pinned end to end only: by `ProtocolEvaluationAcceptanceTest` over the four-avatar fixture and by the ledger scenarios that store two members' movements (`ledgers/member_ledgers.feature`, `collection/reading_protocol_entries.feature`, `collection/unreadable_protocol_lines.feature`).

## Migration verification: Gradle / Java 25 / Micronaut 4.10 (2026-06-16)

The build migration (Maven→Gradle, Java 17→25, Micronaut 3.8.4→4.10.3) was held to **identical
observable behaviour**:

- **Unit/integration suite** reproduces the pre-migration baseline exactly: **22 tests, 7 classes, 0
  failures** on the new stack.
- **1:1 against production data:** the migrated distribution rendered the production snapshot
  identically to the live instance. Method and current result: [1:1 against the production
  instance](#11-against-the-production-instance).
- **JDK 25 behaviour:** `java.sql.Timestamp.from(Instant)` uses `Math.multiplyExact` and
  **throws** on extreme instants where JDK 17 silently wrapped, so no instant converted to
  `Timestamp` may be an extreme sentinel such as `LocalDateTime.MIN` or `Instant.MIN`.
  - `SmokeTest`'s throwaway timestamp is a valid instant.
  - `ArchUnit` is 1.4.1, since 1.3.0 imports no class of Java 25 bytecode and the hexagonal guard
    would pass vacuously.

The same flow is covered offline by the acceptance test `ProtocolEvaluationAcceptanceTest`,
driven by a **synthetic** committed fixture DB (`TestDataGenerator` → `testdata.sqlite`): no
production data, no PII, so the fixture is safe to commit and the test is fully reproducible. The
richer variant (boot against a real prod snapshot) is `ProductionSnapshotRecomputeCheck`: committed
but **opt-in**, because the snapshot it needs carries guild members' data (PII) and stays
**gitignored**. See the next section.

Agent rules for snapshots: [dev-environment.md](dev-environment.md), "Where agents run".

## 1:1 against the production instance

The release gate before deploying: run the previous release and the candidate on **copies of the
same production snapshot**, then compare what both serve. It catches drift that the synthetic
fixture cannot, because it uses the real data volume, the real item mix and the real avatar set.

The comparison is **scripted** (decision 2026-10-10) and **value-wise, not byte-wise** (decision
2026-08-08): both sides serve `/api/v1`, the script reads each side's wire output and its exact sums.

### Scripted comparison

- **Run it:**
  - `release/compare RUNNING_DIST CANDIDATE_DIST SNAPSHOT`, where a distribution is a directory
    holding `bin/protocolParser`.
  - The running release (build-run-deploy.md, "Which stand is running?") is built in its own
    worktree, detached on its release tag, by that worktree's own `./verify all`; its
    `./verify stop` stops the daemon.
  - The candidate is built from the strand.
  - A distribution is the unpacked `build/distributions/*.tar` that `./verify all` leaves behind.
  - Snapshot copies live only under `<worktree>/build/release-comparison/`.
  - That directory is replaced at the start of a run and left after it for inspection.
  - The original snapshot is copied once per side and never opened.
  - The copies are writable whatever the original's mode.
  - **Never build while a side runs from that `build/`.**
  - `./verify all` clears `build/`.
- **How the sides run:**
  - each on its own port, `18091` and `18092`, overridable with `RELEASE_COMPARE_RUNNING_PORT` and
    `RELEASE_COMPARE_CANDIDATE_PORT`;
  - each in its own process group, with `TZ=UTC`;
  - each listening on `127.0.0.1` only;
  - without the caller's Java options (`JAVA_OPTS`, `JAVA_TOOL_OPTIONS`, `JDK_JAVA_OPTIONS`,
    `_JAVA_OPTIONS`, `PROTOCOL_PARSER_OPTS`) and without any inherited `MICRONAUT_*`, `EVERGORE_*`
    or `DATASOURCES_*` variable, in any letter case and under any locale;
  - with a throwaway token and credentials per run, which travel in the environment, never in a
    command's arguments;
  - each asked the way its release reads (decision 2026-10-15):
    - a side whose own log, `app.log` in its directory, announces the console admin key
      (`Console admin key, valid until the next restart: <key>`, 0.5.0 on) is asked through a
      login:
      - the helper reads the key off that log itself;
      - it takes only a key that stands whole, 43 Base64url characters;
        - Why: a half-written announcement holds no key yet;
      - it logs in as `admin` with it (`POST /api/v1/login`);
      - it logs in once per wait and once per fetch;
      - it sends the session cookie;
    - a side whose log announces no key (0.4.0, the way back) is asked with `?token=`;
    - a token answered 401 once the log announces the key logs in and asks again;
      - Why: a key announced between the look at the log and the request is not read as a
        refusal;
    - a refused login ends the run at once;
    - a login answered without the session cookie is a refused login too;
    - the run names a refused login with its status;
    - the run names the missing cookie too;
    - the key stands in no command line, no output and no file of the comparison;
    - only the side's own `app.log` holds the key;
  - the script's own requests bypass any proxy the environment names.
- **The run:**
  - The scheduled job fails to scrape with the throwaway credentials and recomputes anyway.
  - The script waits for `lastSuccessfulRecompute` on each side's admin status in turn, at most
    `RELEASE_COMPARE_TIMEOUT` per side (default 900 s), asking every `RELEASE_COMPARE_POLL`
    (default 5 s).
  - A side that reports only `lastRecomputeFailure`, or that stops running, ends the run at once.
  - An admin status answered with an HTTP error ends the run at once (a 401, 403, 404 or 500, or a
    429 still refused after its retries);
    - Why: no recompute still pending answers with an HTTP error, so waiting would only reach the
      timeout.
    - The run names that status.
  - The other side stopping while the driver awaits the first ends the run at once too.
  - A side that does not answer yet (a refused connection, a socket timeout, a malformed body) is
    asked again.
  - Every request has a socket timeout, so a side that accepts and never answers cannot hold it.
  - The wait and the fetch each pace a side to 25 requests per 10 s (the limit is 30).
  - After a 429 the script waits 65 s and retries, at most 3 times.
  - Both sides are fetched, then stopped, and only then compared.
  - The stop sends TERM, then KILL after `RELEASE_COMPARE_GRACE` (default 10 s).
  - A side still starting gets as long again to lead its own process group before the TERM.
  - One that never does is killed by its pid.
- **What it reads:**
  - every page of `/api/v1/avatars` with its totals, every member's bank and storage ledger, and
    `/api/v1/admin/status`;
  - each copy's exact sums from `metaInformation`, read-only, after both sides are stopped; this
    couples the script to the internal meta key names (decision 2026-10-10).
- **Rules over the exact sums** (decisions 2026-10-10 and 2026-10-14):
  - Both sides are held to the rules `0.3.0` serves by, `release/candidate_rules.py`.
  - Every row and guild figure a side serves is the rounding of that side's exact sums, rounded
    once, halves away from zero; any other figure is a finding.
  - Every exact sum of a member both sides list is compared; any difference, the last bit included,
    is a finding.
- **What it compares:**
  - a stored sum that is not finite is a finding that ends the comparison there;
  - that both sides recomputed in this run: a side without `lastSuccessfulRecompute` is a finding;
  - so is a member whose `sums_recomputed_at_` in that side's copy predates the run's start;
  - a member with no stored sums on either side is exempt from that (decision 2026-10-10);
  - every row and totals figure, with its JSON type: a whole number served as a fraction is a
    finding;
  - the members each side lists, and their order;
  - a run in which neither side lists a member is a finding;
  - a member one side lists twice is a finding;
  - `totalCount` of the overview and of every ledger;
  - each ledger as a multiset of whole entries over every page, so a different order is no finding;
  - the field sets of rows, totals, admin status and ledger entries;
  - each row against the other rows of its side: a figure one row leaves out is a finding that
    ends the comparison there;
  - a row or totals field only one side serves ends the comparison there too, unless it is an
    expected addition of the release step (below);
  - `unknownItemNames` as a multiset;
  - the round trips and round-trip abstentions both sides serve, each as a multiset of whole entries;
  - `unknownItemNames`, `failedAvatarNames`, the round trips or the round-trip abstentions served
    as anything but a list on either side is a finding;
  - every member `failedAvatarNames` names on either side is a finding, also where both name it;
  - the five run instants of the admin status differ by construction and are not compared (the
    report says so).
- **Expected additions of the release step** (decision 2026-11-28):
  - The step from `0.4.0` to `0.5.0` names three fields the candidate adds: the row field `active`
    and the admin fields `collectionRunningSince` and `nextCollectionFrom` (`RELEASE_STEP` in
    `release/release_step.py`).
  - Each is named by its scope (row, totals, admin or ledger entry) and its field.
  - A name the step lists twice counts once.
  - Such a field, served by the candidate side only, is no finding.
  - The comparison runs on over the fields both sides serve.
  - A ledger entry is compared without the fields the step adds to entries.
  - A ledger entry field the step adds that a candidate entry leaves out is a finding.
  - An expected addition the candidate side does not serve is a finding.
    - Why: otherwise the list rots unnoticed.
  - So is an expected addition the running side serves too.
    - Why: the list belongs to one step and is emptied for the next.
  - So is an expected addition in a scope the comparison does not read.
  - A field only the running side serves is never an expected addition.
- **Expected deviations:** none beyond those additions (decision 2026-10-14).
  - Every other difference between the two sides is a finding.
- **Exit status:**
  - `0`: no finding.
  - `1`: at least one finding.
  - `2`: the call was refused before anything started:
    - a missing snapshot or distribution, or the same distribution for both sides;
    - a snapshot or distribution inside the work directory, which every run replaces;
    - a snapshot with a `-wal` or `-journal` file beside it (beside its target, when it is a link);
    - a call without exactly three arguments;
    - a port that is non-numeric, outside 1 to 65535 or equal to the other, or a non-numeric
      timeout, poll or grace;
    - a script outside a git worktree, reached through a link, or whose helper does not run;
    - a side of a previous run still alive, named by its process group.
  - `3`: a side showed no successful recompute in time, answered its admin status with an HTTP
    error, refused the login with the console admin key, stopped running, could not be fetched or
    could not be stopped (its process group is named).
  - `4`: the comparison itself crashed (a malformed capture, a copy without `metaInformation`).
  - Both sides are gone after every exit path, a hangup and a second interrupt included.
  - INT, TERM, HUP, QUIT, USR1, USR2 or ALRM ends the run with 128 plus its number once both sides
    are stopped.
- **The script's own proof:**
  - `sh release/self-test` runs the unit tests and the driver tests on a stub distribution, with
    synthetic data only.
  - The stub answers as a 0.5.0 side, with the key in its log and a login, where
    `STUB_LOGIN_SIDES` names it.
  - The stub answers as a 0.4.0 side, with the token, otherwise.
  - The stub's candidate side serves the three fields the step adds.
  - Its running side serves none of them.
  - `STUB_ADDITIONS_SIDES` lists the sides that serve them instead (default `candidate`).
  - `STUB_EXTRA_FIELD` (`row:<field>` or `admin:<field>`) has the candidate side serve one more
    field.
  - It takes about two minutes.
  - Interrupting it with INT, TERM or HUP, also twice, still stops every side its tests started.
  - It fails when it finds no test.
  - `pre-commit` runs it on the staged tree, through `hooks/self-test-legs`
    ([build-run-deploy.md](build-run-deploy.md), "Git hooks").
- **The report:**
  - It lists every finding first.
  - Then it names the expected additions of the release step that the candidate side alone
    served, or `none`.
    - A step that names no addition says instead that no deviation is expected.
  - Then it says that every other difference is a finding.
  - Then it says that the run instants are not compared.
  - It ends on `PASS` or `FAIL`.

### Parity evidence on record

The evidence is one full sweep over the whole avatar set, 165 responses per side, against one
identical snapshot, taken while both sides still rendered HTML:

- Every status code matches, including the 404s from the empty page-1 requests.
- `/overview` is byte-identical after LF normalisation.
- The detail pages carry **one** differing line each, the same line in all of them: the live
  instance ships the client-side paging script with the literal placeholder `?token=secret_token`,
  the candidate reads the token from the current URL. That is the intended fix that came with the
  config-driven API token. No rendered data differs.

What it does **not** cover: the JSON surface, because a byte diff was only possible while both
sides rendered the same pages.

**Value-wise sweep, JSON vs. HTML (2026-08-16, the `0.1.0` release gate).** Candidate = the release
image on a copy of the production snapshot; live = the old stand on the home server. Five avatars,
chosen for what the synthetic fixture cannot reach: the largest ledger pair (`Feonir`, 14.4k
entries), the **storage-only** avatar (`Gauß`, the 42nd in the union), an umlaut name with data on
both ledgers (`Zwölf`), a name with spaces whose storage meta is exactly `0.0` despite 1653 rows
(`Thyla Vom Moos`), and the asymmetric meta case (`Valtan Glutherz`, placement `0.0` / withdrawl
`354000.0`).

- **Every entry matches**, in both directions, for all seven fully compared ledgers (bank 850/43/461/1,
  storage 2019/1653/3): timestamp, amount or quantity/name/quality, and direction, as multisets.
  `totalCount` matches the live row count for each of them.
- The two ledgers too large to fetch whole (`Feonir` storage 136 pages, `Zwölf` storage 79) were
  **sampled** at first, middle and last page: all 537 live rows are present in the candidate.
- **The wire mapping is pinned by real data:** the candidate's UTC instant converted to
  `Europe/Berlin` equals the live wall-clock string exactly, `DEPOSIT`/`WITHDRAWAL` equal
  `Einlagerung`/`Entnahme`, and both sides sort newest-first.
- **The recompute delta reproduces:** 31 of 41 overview rows changed, **every one downward**, 10
  identical: the same shape as the measurement below, on which the ship-the-lowered-numbers
  decision rests.
- The live instance's own drift (it kept scraping) turned out to be **zero** here: both sides had
  ingested the same new entries, so the comparison holds with and without a cutoff at the snapshot's
  newest timestamp.
- Not covered: the other 37 avatars, and the interior pages of the two sampled ledgers.

**Scripted, the `0.3.0` candidate against `0.2.0` (2026-10-10).** Both sides on copies of the
08.10.2026 snapshot (7,838 bank and 248,842 storage rows, 42 members); running = `v0.2.0`,
candidate = `main` as it stood on 2026-10-09. **No finding.**

- Every ledger entry of every member, `totalCount`, both last-activity dates, `staleSumsFrom`,
  `Gildenspende` and `Gildenbank` are equal on both sides.
- **Full ammunition credit:** 20 members move. The guild's `Einlagerung` rises from `285.045.741`
  to `289.041.391`, `Handwerkssubventionen` from `40.433.502` to `44.429.153` and `Nach Abzügen`
  from `81.540.574` to `85.536.225`, the same `3.995.651` within a gold of rounding.
- **Rounded once:** `Entnahme`, `Vor Abzügen` and `Gildenlagerwert` show one gold less than
  `0.2.0`'s sum of rounded rows; four members' rows differ by one gold.
- **Last-bit drift:** one member's exact storage sum.
- The not-yet-computed rule did not occur: the recompute reached every member on both sides.
- Rerun on 2026-10-11 and again on 2026-10-12 at the final code: no finding. Its report accepts 11
  lines under "rounded once", 107 under the full ammunition credit, 5 under last-bit drift and 5
  listed wire fields, one line per accepted figure, exact sum or field.
- All 1,936 ammunition entries of the snapshot have quality 100, so only the synthetic cases
  exercise the credit's quality scaling.

**Scripted, `main` against `0.3.0` (2026-10-14).** Both sides on copies of the 10.10.2026
snapshot, which `0.2.0` wrote; running = `v0.3.0`, candidate = `main` at `31a0ce16`. **No finding.**

- `main`'s production code differs from the tag by refactorings only.
- Compared: 42 members, 7,849 bank and 249,357 storage entries, every row and guild figure, and
  the 252 exact sums of each side.
- Also compared: 104 round trips, 39 round-trip abstentions and 14 unknown item names.

**Scripted, the `0.4.0` release against `0.3.0` (2026-10-15).** Both sides on copies of the
15.10.2026 snapshot, which `0.3.0` wrote (`V3` in `flyway_schema_history`); running = `v0.3.0`,
candidate = the released tip `4231502a`. **No finding.**

- Compared: 42 members, 7,870 bank and 250,150 storage entries, every row and guild figure.
- Also compared: 104 round trips, 39 round-trip abstentions and 14 unknown item names.

**Scripted, the `0.5.0` release against `0.4.0` (2026-12-04).** Both sides on copies of the
15.10.2026 snapshot (`V3` in `flyway_schema_history`); running = `v0.4.0`, candidate = a build of
the release strand whose `src/`, `frontend/`, `release/` and `build.gradle.kts` are the released
tip `bf67da5f`'s. **No finding.**

- Compared: 7,870 bank and 250,150 storage entries, every row and guild figure.
- Expected on the candidate side only: the overview rows' `active` field and the admin status's
  `collectionRunningSince` and `nextCollectionFrom`.
- Not compared: the admin status's five run instants, which differ by construction.

**Rounding alone, the 03.09.2026 snapshot (2026-10-10).** Running = `v0.2.0`, candidate = `main`
as it stood on 2026-09-30, which rounds every figure once and predates the full ammunition credit.
**No finding.**
7 of 42 rows differ by one gold in `Nach Abzügen` and `Vor Abzügen`, and so do four guild figures:
`Einlagerung`, `Nach Abzügen`, `Vor Abzügen` and `Gildenlagerwert`. One exact storage sum drifts in
its last bit and moves no shown figure.

### Recompute delta on real data

The meta sums are recomputed from all stored entries instead of being accumulated behind a
watermark, so the first run on a long-lived database corrects accumulated drift. Measured on the
production snapshot via the opt-in harness described below, whose snapshot stays gitignored:

- **Bank:** 31 of 41 avatars change their deposit total, 2 their withdrawal total. Every changed
  value moves **down**, never up: the old accumulator over-counted by 5.24 % of deposits.
- **Storage:** all 42 avatars change; here most values move **up**, because the old accumulator also
  missed history. `GET /api/v1/avatars` serves these sums as `storageDeposited` and `storageWithdrawn`.
- **Both sides verified against an independent recomputation** and matched exactly: bank totals
  against a plain `SUM(amount) GROUP BY avatar, type`, storage totals against a catalog-driven sum
  over every stored row. The old values disagreed with that ground truth for 31 of 41 avatars, the
  new ones for none. The delta is the fix landing, not a regression.
- **Catalog gap, pre-existing:** the snapshot holds storage rows whose item name is not in
  `EvergoreItem`; they value at zero and are reported through `/health`'s `unknownItemNames`.
  Measured on the 03.09.2026 snapshot: **15 of its 513 distinct storage item names**, covering
  **31 of 243 443 rows** (0.013 %) and 1 263 units moved. Thirteen are gem-forged gear no complete
  read of the game priced, recorded as `unpriced` with that read's date in the game facts below;
  two are parser misses rather than items, a `Gold` row and a consent-banner sentence, both read
  into one 2024-05-29 entry. Re-measured 2026-09-22: the same 15 names over the same 31 rows, and
  the guild position below reproduces to the gold, so recording them moves no sum.
- **Closing the catalog against the game moves a third of the guild.** Measured on the 03.09.2026
  snapshot by running the recompute check on each side of the change: `Gildenspende` rises by
  `2 478 114`, storage deposits by `6 318 321` and storage withdrawals by `3 883 118`, so the net
  after deductions rises by `2 435 203` to the guild position below and **35 of 42** avatars
  change. One member crosses from a negative contribution to a positive one. Distinct unknown item
  names fall from **124 to 15** and the rows they cover from **1 684 to 31**; a further 17 names
  over 690 rows are known and deliberately worth nothing, which `/health` counts apart from the
  unknown ones.
- **The three raw stones' correction is measured, not asserted.** Two independent methods agree to the
  gold on the 03.09.2026 snapshot: a catalog-driven SQL sum over the `Marmor`, `Granit` and
  `Schiefer` rows, and the recompute check run once on each side of the correction. The guild
  `donation` rises by `2 478 114`, storage withdrawal by `371 016`, and the net after deductions
  falls by the same `371 016`, which puts `Gildenlagerwert` `2 107 098` higher; 3 of 42 avatars
  move, one of them carrying most of it. 591 storage rows gain a value, and the distinct
  unknown-item names `/health` reports fall from 124 to 121.
- **Not covered by this check:** the re-ingest of still-visible entries missing from the database
  needs a live scrape, so it is only exercised by `EvergoreDataExtractorTest`.

### Does a production database reproduce its own stored sums?

Measured 2026-09-04 with the opt-in check, once per local snapshot, each recomputed **from its own
rows**. The recompute is idempotent, so the code is its own reference here; the
committed comparison is `MetaSumComparison` over the `metaInformation` table, stored value against
recomputed value per key.

| snapshot | `last_updated` | meta keys changed | avatars matching on all four sums |
| --- | --- | --- | --- |
| `database/temp.sqlite` | 16.06.2026 | 113 of 168 | 0 of 42 |
| `temp.sqlite.bak-20260816` | 15.08.2026 | 114 of 168 | 0 of 42 |
| `temp.sqlite` | 03.09.2026 | **0 of 168** | **42 of 42** |

- The `0.1.0` deploy is 2026-08-16. Both snapshots that diverge were taken **before** it; the one
  taken **after** it reproduces every stored sum exactly. Only `last_updated` moves there, which the
  recompute rewrites. That is what proves the recompute ran rather than the diff being vacuous.
- **Re-measured 2026-09-23**, under the current catalog: of the 252 value keys the recompute
  writes (six per avatar, without `last_updated` and `sums_recomputed_at_*`), every bank key of the
  03.09.2026 snapshot reproduces, the 84 craft-subsidy and donation keys are absent from the
  snapshot, and 60 of its 84 storage placement and withdrawal keys differ. A release re-proves 1:1
  through the scripted comparison above.
- The pre-deploy divergence is a **frozen absolute amount, not a growing one**: `Fugger`'s
  `storage_withdrawl` sits `+27 922 355.4` below the recompute in *both* pre-deploy snapshots, two
  months and 10 000 storage rows apart. It is `0` in the post-deploy one.
- Same shape as the delta above: in the 15.08 snapshot bank deposits changed for 31 of 42 avatars
  and **every changed one moves down**, by at least 0.5 % (ratios `0.722` to `0.995`; the other 11
  are untouched at exactly `1.000`). Storage withdrawals changed for all 42.
- **The eight avatars stored at `0` beside real ledger rows share one trait, without exception:**
  their last storage row is in **2023** (`Gauß` 2023-01-24, `Ivory` and `Malak Almawet` 2023-05-08,
  `Mightypanda` 2023-06-07, `Maesch` 2023-06-19, `Koma` 2023-08-15, `Thyla Vom Moos` 2023-10-24,
  `Elazia Kapp` 2023-12-01), while all 34 avatars with a non-zero storage sum have theirs on
  **2024-04-22 or later**. Both storage sums are `0` for all eight; their bank sums are not (bar
  `Gauß`, who has no bank rows), so it is a storage-side condition. In the post-deploy snapshot all
  eight carry exactly the values the recompute yields. The ninth `storage_placement` zero
  (`Valtan Glutherz`, rows through 2026-08-14) does **not** share the trait and stays 0 on both
  sides.
- **Not measured, and not claimable from this:** whether the recompute computes the *right* number.
  Code and store carrying the same error would leave this diff empty by construction. That is
  not closed by the scripted comparison either: it holds a candidate against the previous release,
  so an error both carry passes it. The catalog gap above is a known instance: both sides
  value an unknown item at zero, so it reproduces perfectly and this check stays silent on it.
- **Not reproducible:** the per-avatar ratio band of `0.12`-`1.33` first reported from the 31.07.2026 file. No quantity tried (per key, per
  family, gross, deposits, withdrawals, net) yields a `0.12` lower bound on any surviving snapshot;
  per-avatar `net` ratios are unbounded because `net` crosses zero. The file that band came from
  (`last_updated` 31.07.2026) is not on disk, so that band cannot be re-derived. Its Fugger figures do reconcile:
  `66 141 289` → `94 063 645` is
  the **same** `+27 922 356` gap measured above.

### The guild position on real data (2026-09-10)

Measured with the same opt-in check after the valuation moved to the announced rule, against the
03.09.2026 snapshot, 42 avatars, read out of the check's own
`overview-after-recompute.json` rather than computed beside it. The table stands for the catalog as
closed against the game on 2026-09-11, for every figure rounded once from its exact value and for
the full credit of the ammunition the market stall sells (re-measured 2026-10-01):

| figure | value |
| --- | --- |
| Gildenbank (bank in less bank out, measured gold) | `119.334.247` |
| Gildenlagerwert (what the storage holds at the guild's own price) | `25.145.110` |
| Gildenspende (deposits the guild credits nothing for) | `107.075.238` |
| Handwerkssubventionen (what the guild credits above its own price) | `43.437.570` |
| Einlagerung, the table's total row | `283.286.443` |
| Nach Abzügen, the table's total row | `80.841.689` |
| Vor Abzügen, the table's total row | `144.479.357` |

- The identity `net = Gildenbank + Gildenlagerwert - Gildenspende + Handwerkssubventionen` holds
  exactly on the exact values and within two gold on the shown ones, which is what makes the header
  checkable against the table; the check's reconciliation asserts that tolerance. On this snapshot
  the guild total and 37 of the 42 rows reconcile exactly; the other 5, whose net rounds
  differently from their rounded storage sums, are one gold off.
- The guild's trader lands at `+1.456.343` (re-measured 2026-10-01) on about 90 Mio of goods moved,
  the break-even the 100 % credit is meant to produce, and the split says why: `38.758.510` of the
  guild's whole `43.437.570` subsidy is that one avatar's, against a donation of only `897.138`.
- The full credit of `Pfeile`, `Bolzen` and `Magieessenz` raised `Handwerkssubventionen`, the
  table's `Einlagerung` and `Nach Abzügen` by `3.995.648` each and left `Gildenlagerwert`,
  `Gildenspende` and `Vor Abzügen` where they were: `3.645.942` of it reached the trader, who moved
  from `-2.189.599`, and `349.706` the other members, whose 41 rounded rows add up to `349.704`.
- Before the deductions the guild's trader reads `-36.405.029` (re-measured 2026-10-01): that figure
  strips the trader's own full credit, the `38.758.510` of subsidy above, back to the guild's price,
  which is the arrangement working as announced.
- The explanation page explains this figure on an invented trader.
- By category on 2026-09-10 the trader withdrew `1.414.601` units of hunt loot (`117.180.150` at
  market, charged `70.308.090`) and deposited bought crafting material credited at its full market
  value (`87.781.420`).
- The trader crafts nothing, so the hunt loot is stock bought at 60 % to sell.
- What the ledger cannot see, measured beside it:
  - `5.500.000` gold the trader held rather than banked on 2026-09-10, by the author's count, which
    alone lifts the figure after the deductions to about `+6.960.000`;
  - `750.000` of `Sternenessenz`, ammunition the market stall does not sell, that stays credited at
    60 % whether bought or crafted.

### The ledger index on real data (2026-09-27)

Measured on copies of the 03.09.2026 snapshot (7,688 bank, 243,443 storage, 169 meta rows), one
migrated to `V2` as production runs it, one taken on through `V3` by
`ProductionSnapshotMigrationCheck`. The queries are the adapter's own shapes for the busiest avatar
(860 bank, 13,739 storage rows), page size 20; median of 200 warm runs, whole file in SQLite's page
cache, Python's `sqlite3` (SQLite 3.40.1; the application runs sqlite-jdbc's 3.41.2, whose plans are
the same lines) on the devcontainer's `/workspaces` bind mount.

| storage ledger | at `V2` | at `V3` | plan at `V3` |
| --- | --- | --- | --- |
| ledger page (`getAllFor(avatar, page, size)`) | 11.8 ms | 0.015 ms | `SEARCH … USING INDEX` |
| `countFor` | 8.0 ms | 0.30 ms (~27×) | `SEARCH … USING COVERING INDEX` |
| `latestTimestampPerAvatar` | 46.8 ms | 14.4 ms | `SCAN … USING COVERING INDEX`, no temp B-tree |

- The figures are query cost inside one open read transaction. A statement in autocommit, which is
  how the adapter runs, adds about 0.58 ms of file locking on this mount (a trivial statement:
  0.583 ms autocommit, 0.001 ms inside a transaction); measured in autocommit, the storage page
  reads 13.1 ms → 0.62 ms.
- The bank ledger, 32× smaller, gains the same way: page 0.42 → 0.011 ms, count 0.25 → 0.019 ms,
  latest 1.66 → 0.72 ms.
- At `V2`, every one of the six plans is a `SCAN` of the whole table, with a temp B-tree for the page
  and the grouped query.
- The table above measures the page without a sort; the sorted page is measured in the next
  section.
- The index sets the order of a read that names none: `getAllFor(avatar)` returns an avatar's rows in time order, so
  the recompute adds its `double` sums in that order: on the snapshot one recomputed sum,
  `storageWithdrawl` of one avatar, moves in its last bit (`…002E7` → `…001E7`), and the other 167
  of the keys the snapshot stores come out bitwise equal (the domain gate's probe through the real
  repository and catalog). The overview's whole gold is unchanged, and so is the snapshot recompute
  check's count of changed keys (its 60 are catalog changes the snapshot predates);
  only that one key's recomputed figure differs.

### The sorted ledger page on real data (2026-10-10)

Measured on copies of the snapshot `epc-20261010-214455.sqlite` (7,849 bank, 249,357 storage
rows): the copy as production holds it, at `V2`, read with `0.2.0`'s page query (time newest
first, no tie-break); and a copy taken through `V3` by `ProductionSnapshotMigrationCheck`, read
through the real `StorageDatabaseRepository` (pool, `GERMAN_ORDER` collation, row mapping). The
busiest avatar holds 14,121 storage rows, 142 pages at the SPA's page size of 100; median of 31
warm runs, sqlite-jdbc 3.41.2, the devcontainer's `/workspaces` bind mount; a throwaway probe test,
not committed.

| storage page, busiest avatar | page 1 | page 71 | page 142 (last) |
| --- | --- | --- | --- |
| `0.2.0` at `V2`, time newest first | 38.2 ms | | 46.6 ms |
| time newest first (the default) | 2.4 ms | 7.9 ms | 13.3 ms |
| quantity descending | 7.5 ms | 21.7 ms | 24.2 ms |
| item name ascending | 26.3 ms | 158.8 ms | 186.9 ms (max 214.6 ms) |
| item name descending | 23.6 ms | 159.1 ms | 185.9 ms (max 269.7 ms) |

- Every order reads by the index (`SEARCH … USING INDEX storageEntries_avatar_timeStamp_idx`).
- The default order adds `USE TEMP B-TREE FOR RIGHT PART OF ORDER BY` for the `id`.
- Every other column adds `USE TEMP B-TREE FOR ORDER BY`.
- `0.2.0`'s page at `V2` is a `SCAN` of the whole table plus a temp B-tree, which is why its first
  page costs more than any page of the default order.
- A deep page costs more because the sorter keeps every row up to the page's end.
- The name sort's extra cost is the Java collation: on one plain JDBC connection the same last
  page reads in 24.9 ms in SQLite's byte order and in 191.8 ms with `GERMAN_ORDER`.
- The busiest bank ledger (885 rows, 9 pages) reads every page in 1.4 ms or less, by the time and
  by the amount.
- `0.2.0` at `V2` read the same bank pages in 1.2 to 1.5 ms.
- `countFor` on the busiest storage ledger takes 0.56 ms.
- On the home server the last name page takes about half a second, an estimate scaled by one
  collection's 42 s there against 16 s here ([build-run-deploy.md](build-run-deploy.md)).
- The bound: the last page sorted by the item name must answer within 1 s on the home server
  (author decision 2026-10-11, [open-questions.md](../open-questions.md)).
- A read over the bound is to be logged (slow-read warning, backlog **F19**).

### The production-snapshot harness

`ProductionSnapshotRecomputeCheck` boots the real context against a **copy** of the snapshot, stubs
the scraper, and lets the real `EvergoreDataEvaluator` run through the scheduled job, mirroring
`ProtocolEvaluationAcceptanceTest`'s mock-bean set. It writes the recomputed summaries to
`build/tmp/prodSnapshot/overview-after-recompute.json`, which is the candidate side of the value
comparison, and exports the valuation catalog, which is what makes the storage cross-check above
possible.

- The class itself holds **no production data**: the PII sits in `temp.sqlite`, which stays
  gitignored. So the harness is committed and reviewable, and only the snapshot it feeds on is
  local.
- It is **opt-in, not disabled**: `@EnabledIfSystemProperty(named = "prodSnapshot.check", matches =
  "true")`. Without the opt-in it has nothing to run against, and a check that passes on one machine
  only must not become a build gate; with it, nothing has to be edited to take a measurement.
  `tasks.withType<Test>` forwards `prodSnapshot.check` **always** (defaulting to `false`) and
  `prodSnapshot.file` only when given, so a missing forward cannot masquerade as a passing run.
  `OnDemandCheckOptInTest` pins that for every on-demand check at once, finding them by their
  `@EnabledIfSystemProperty` annotation on the classpath rather than from a hand-kept list, and
  pinning how many it finds so a check cannot slip past the discovery. It still compiles under
  `-Werror`, so a refactor cannot rot it unnoticed.
- **To run it:**

  ```bash
  ./gradlew test \
      --tests '*ProductionSnapshotRecomputeCheck*' \
      -DprodSnapshot.check=true -DprodSnapshot.file=temp.sqlite
  ```

  `prodSnapshot.file` defaults to `temp.sqlite` and takes any path, so a second snapshot is measured
  by naming it, not by editing the check. **The path is a cache-key input, the file's content is
  not**: replacing the dump at the same path and re-running serves `:test FROM-CACHE` and writes no
  artifacts at all, so a re-measurement reads as a pass without touching a byte. Pass
  `--rerun --no-build-cache` whenever the figures themselves are the point. Artefacts land in `build/tmp/prodSnapshot/`. Opting in
  without a snapshot at that path fails on the missing file instead of passing empty.
- It writes only under `build/`, never to the snapshot. Always copy the snapshot; never open the
  original read-write.
- Every other copy of production data, a probe's or a gate agent's, also lives only under the
  worktree's own `build/`, never in `/tmp` or a session scratchpad: `clean` and
  `git worktree remove` take it away with the worktree, while a copy outside it outlives the
  session and carries the guild's personal data.

### The game-catalog scrape

`GameCatalogScrapeCheck` signs in to the live game and dumps the pages the item catalog is read
from, so a catalogued price can be checked against the game rather than against memory. It is the
only instrument that can settle what an item is worth; without it every later catalog entry is an
assertion. It reads and navigates, and submits no form beyond the login the production scraper
already performs. Opt-in on the same pattern as the snapshot harness, and pinned by the same
`OnDemandCheckOptInTest`.

- **It signs in the way production does, through `EvergoreSession`**, and builds its browser through
  `Driver` rather than reaching for `Browser` itself. The check therefore holds no field id, submit
  xpath, consent selector or wait duration of its own: a changed login is corrected in one place, and
  the check does not quietly skip `prepareLocalDriver` if `Configuration.browser` ever moves off
  `docker`. `EvergoreSession` is production's own sign-in with production as its primary caller, not
  a seam opened for the check.

- **To run it:**

  ```bash
  ./run-game-scrape.sh '-DgameCatalog.pages=stock_out&selection=7,academy_craft&selection=52'
  ```

  Quote the argument: real page parameters carry `&`, and unquoted the shell backgrounds the run.
  The script reads the credentials file (`zugang.txt` beside the main checkout, line 1 the user,
  line 2 the password; `EVERGORE_CREDENTIALS_FILE` overrides the location), exports them as
  `EVERGORE_CREDENTIALS_USERNAME`/`_PASSWORD`, and opts the check in. It resolves the file from
  `git rev-parse --git-common-dir`, so it works the same from a worktree as from the main checkout.
  Each page named in the comma-separated `gameCatalog.pages` is dumped three ways into
  `build/tmp/gameCatalog/`: `.txt` (the rendered text, which is what the values are read from),
  `.html` and `.tsv` (every link with its target, which is how the `selection` numbers are found).
- **It sweeps before it opens a browser**, like the browser smoke tests: an interrupted scrape leaks geckodriver and Firefox exactly the same way, so the next run kills and names what the last one left (`OrphanedBrowserSweepTest` in the inventory).
- **The credentials file is CRLF on the author's machine, and the script strips the `\r`.** Without
  that, `sed -n 1p` leaves a carriage return on the username, WebDriver normalises it to the Enter
  key, the login form submits before the password field is filled, and the run then sits silently in
  `waitForUrl` for the full minute before failing.
- **A repeat of the same scrape would otherwise not scrape.** Gradle finds `:test` up to date for an
  unchanged task input and reports `BUILD SUCCESSFUL` without opening a browser, while the previous
  run's dumps sit in `build/tmp/gameCatalog/` looking current (the directory is no declared output).
  The script passes `--rerun` for exactly that reason; changing `gameCatalog.pages` re-runs anyway.
- **Where the prices are.** The guild storage, `page=stock_out&selection=<n>&pos=<n>`: the
  `selection` numbers are the links on the first such page, and its `(Gesamt: N)` gives how many
  rows that selection holds, twenty to a page. Stock held at quality 100 and stored blueprints both
  carry the item's own gold value, so either serves as the price.
- **A `stock_out&selection=<n>` named with no `pos=` is read in full.** The fetch loop reads the
  `(Gesamt: N)` that sits in parentheses on the selection's first page and fetches every `pos` up
  to `ceil(N / 20)` itself, twenty rows to a page, capped at 100 pages (a row count beyond that is
  rejected before it is divided, so it fails loudly rather than risking an overflowed page count);
  a first page that carries no such total fails loudly too, rather than being read as one page and
  passing green. Naming `pos=` explicitly still fetches exactly that one page (a leading space
  before it, `&selection=7& pos=2`, still counts as explicit); the bare `stock_out` overview page
  (no `&selection=`) is always fetched once, unpaged, since it is the index the `selection` numbers
  are read from, not a selection itself. `academy_craft` and every other page outside `stock_out` is
  fetched exactly as named, unpaged. This does **not** cover `guild_protocol`/`town_protocol`, the
  two pages `SeleniumPageSource` itself pages through in production: those paginate by whether a
  page still carries a recognizable entry line, not by a `(Gesamt: N)` total, so this check's
  total-based paging does not apply to them; naming either here still reads page one only. Every
  dump name is checked against every other one actually written **within the same run**, so an
  auto-paged and an explicitly named `pos=` can never silently overwrite each other in one
  invocation; a stale dump from an earlier, larger run can still linger in `build/tmp/gameCatalog/`
  since nothing clears that directory between runs. **Known limitation, unverified against a real
  page:** the total is read from the first `(Gesamt: N)` found anywhere in the page's text; no page
  dump is committed (the dumps carry host/guild data, see below), so whether a real
  `stock_out` page ever carries a second parenthesized total ahead of the selection's own is not
  established either way. The loop's stopping point is the pure function pair
  `pagePositions(String)`/`pageRequestsFor(String, String)`, the auto-page/single-fetch decision is
  `isAPagedStorageSelection(String)`, and the collision guard is `recordDumpName(String)`; all are
  unit-tested directly (`GameCatalogScrapePagePositionsTest`, `GameCatalogScrapePageRequestsTest`,
  `GameCatalogScrapePagedSelectionTest`, `GameCatalogScrapeDumpNameGuardTest`) without a browser.
- **Where the recipes are.** `page=academy_craft&selection=51..67`, seventeen crafts holding 424
  blueprints between them (read 2026-09-12). It lists **every** blueprint with its ingredients
  regardless of the account's own skill level, which is why it is used instead of `page=craft`: that
  one is locked, the scraping account standing at level 0 in every craft. Take the `selection`
  numbers from any craft page's own `.tsv` rather than counting: the range starts at **51**, and a
  craft page omits its own link, so no single page lists all seventeen. **Gem-forged gear appears in
  none of them**: those are crafted from a blueprint learned as an item, not from an academy recipe,
  so the academy can never show their ingredients and this route cannot attest a gem recipe. So the
  catalog holds no `Achat-` recipe. A gem blueprint *is* visible in
  the guild storage, priced like the item it makes, but listed without its ingredients.
- **Two line formats carry a value, and both have to be read**:
  `<kg>, <category>, Stufe <n> <gold> Gold` and `<kg> <gold> Gold / Stk.`. Ammunition uses the
  second, without a category, which is how `Steinbrecher` and `Jagdpfeile` were first missed and
  left catalogued at zero.
- **The dump does not survive a clean build**: `build/tmp/gameCatalog/` goes with `build/`. Copy it
  aside before running one, or the evidence a catalog change rests on is gone.

### The recorded game facts

`src/test/resources/gameCatalog/game-facts.tsv` is the committed, diffable record of what the scrape
established, so a catalog value can be re-checked without signing into the game again. One fact per
line, tab separated, `kind item value ingredients source read`: a `price` row carries the gold value
and an empty ingredients column, a `recipe` row carries the yield in `value` and `5 Buchenholz + 1
Harz` in `ingredients`. `source` is the page parameter the fact was read from
(`stock_out&selection=4&pos=1`, `market_all_articles`, `academy_craft&selection=58`) and `read` the
date, **per line**, so a later partial re-scrape re-dates only the rows it touched.

- **Only derived facts, never the dumps.** The raw pages carry guild member names, `Lagerzugriff`
  lines and `Hergestellt von <member> für <member>` clauses, which is host data (handbook §1–§3) and
  is never committed. `GameFactsGuardTest` guards the file itself against those markers.
- **An `unpriced` row records an absence**: a name the ledger holds that neither complete paged
  read priced, with `stock_out+market_all_articles` as its source and that read's date, so "the
  game has not priced it" is a dated claim rather than a gap. `GameFactsGuardTest` names the 13
  such rows and fails once a price row or a catalog entry for one of them appears, which is when
  the row has to go. A price is never filled in from the wiki or the gem price ladder.
- **An item priced by two pages keeps both rows**, so the storage and the market corroborate each
  other instead of one silently replacing the other; 178 names are priced by both and none disagree.
- **A price is read from a holding at quality 100 only**, because the storage scales a holding's
  gold with its quality (an `Äther-Spitzhut` at quality 20 lists a fifth of its value).
- **Both value line shapes have to be read.** `<kg>, <category>, Stufe <n> <gold> Gold` is the
  common one, but raw materials, gems, crafting material and **ammunition** use
  `<kg> <gold> Gold / Stk.` with no category, and crafted gear inserts a third clause,
  `, Hergestellt von … für …`, before the gold. Missing the second shape is what once left
  `Steinbrecher` and `Jagdpfeile` catalogued below the game; missing the third hides 109 of the
  storage's 560 rows. The extraction is checked against the game's own `(Gesamt: N)` totals for
  exactly that reason: 560 of 560 storage rows and 232 of 232 market offers were read.
- **Re-deriving it means one complete paged run, not a question per value**: the storage's 28
  selections auto-paged, `market_all_articles&selection=0&pos=1..N` named explicitly (the check only
  auto-pages `stock_out`), and `academy_craft&selection=51..67`.

## The game's message form

Read on 2026-10-21, signed in as `Alessia` on the world `zyrthania`. The admin sends each password
a reset issues through this form, together with an agent; no code reads it, so this section is the
only record.

- **Where:** `?page=msg_new` under the game's URL, the link "Neue Nachricht" on `?page=msg`.
  - The folders: "Eingang" `?page=msg`, "Ausgang" `?page=msg&fid=2`, "Einstellungen"
    `?page=msg_settings`.
- **The form** is the page's only `form`.
  - `method="post"` with no `action`: it posts to the page itself.
  - Its fields:

    | Label | Selector | Recorded |
    |-------|----------|----------|
    | Empfänger | `input[name=recipient]` | `type=text`, `maxlength=50`, `autocomplete=off`, no suggestion list |
    | Betreff | `input[name=subject]` | `maxlength=50` |
    | Inhalt | `textarea[name=content]` | no `maxlength`; a line break arrives as one |
    | Senden | `input[type=submit][value=Senden]` | no `name`; its class is `btn` |
    | Nachricht als gesendet speichern | `input[type=checkbox][name=save]` | checked when the page opens |
    | Nachricht als Vorschau anzeigen, nicht versenden | `input[type=checkbox][name=preview]` | unchecked when the page opens |

- **Hidden fields:** `page=msg_new`, `action=msg_new`, `reply_id=0` and a `token` the page renders.
  - A message is sent by filling the rendered form, never by a hand-built post.
- **The outcome stands in `div.eg-notes`.**
  - An error is `font.CR` (red), a notice `font.CB` (blue).
  - The same box carries unrelated notices in `font.CB` too, such as the avatar's current work.
  - Only the exact text "Die Nachricht wurde abgeschickt." proves a send.
  - Any other line, red or blue, or none, means not sent.
- **Sent:** "Die Nachricht wurde abgeschickt." (`font.CB`).
  - The page then turns to "Eingang".
  - With `save` checked, the count beside "Ausgang" rises by one.
  - With `save` unchecked, that count stays, so it is no signal for a password message.
- **Unknown recipient:** "Der Empfänger existiert nicht." (`font.CR`).
  - No copy reaches "Ausgang", whose count stays.
  - The form comes back filled under a "Vorschau" box of the text.
- **The sender's own avatar as recipient:** "Ihr könnt keine Nachricht an euch selbst schreiben."
  (`font.CR`).
  - The form comes back the same way.
  - A test message from `Alessia` therefore needs another recipient, told in advance.
- **A preview checks no recipient:** with `preview` checked, an unknown name shows its text under
  "Vorschau" without an error, so only a real send proves a name.
- **After a preview, the form comes back armed.**
  - The text fields stay filled.
  - `preview` is unchecked.
  - `save` is checked again, even when it was unchecked before.
  - The next click on "Senden" sends.
  - That send files a copy in "Ausgang".
  - The state after an error was not read separately; it is treated the same way.
- **Lengths:** recipient and subject stop at 50 characters in the browser.
  - Previews of 4,995 and 20,000 characters of text came back whole.
  - The limit of a real send is not established.
  - A password message is a few dozen characters.
- **Sending a password:**
  - The recipient is pasted from the same row of the app that shows this password, never typed.
  - A misspelt name that belongs to another avatar is delivered without a warning.
  - The password goes into "Inhalt" only, never into "Betreff".
  - `save` is unchecked right before every click on "Senden".
  - Unchecked, the message is still sent.
  - The password passes through the agent's session transcript in clear text.
  - No screenshot of the filled form is kept.
  - The page is not reloaded after a send, which could post the form again.
  - At the first line other than "Die Nachricht wurde abgeschickt." the batch stops until the box
    is read.
- **The copy in the member's "Eingang" stays.**
  - It is a live credential until the member's first login.
  - The forced change at that login makes it worthless.
- **A member can ignore a sender** ("Nachrichten (Absender) Ignorieren" under "Einstellungen").
  - Whether the sender then sees an error is not established.
  - A member whose password never arrives is asked about that list outside the game.
- **Not established either:**
  - any limit on messages sent: none was met in a short burst of sends;
  - whether a recipient's name matches regardless of case.

## Test execution model (one JVM)

The whole suite runs in a **single test JVM**. `tasks.test` sets no `forkEvery`, and a
configuration-time `check` fails the build if it is ever set again.

- **Nothing needs the isolation.** There is no shared mutable state across test classes: every
  `@MicronautTest` overrides `Configuration.getDatabasePath()` in its own `@MockBean` subclass and
  owns a private SQLite file under `build/tmp/**`, and boot signals travel through the DI-scoped
  `BootSignalRecorder` (above), not statics. `Configuration.DATABASE_TEMP_SQLITE` is public and
  mutable but is an *instance* field of a `@Singleton` that nothing writes.
- **What forking cost.** Gradle hands every non-anonymous **class file** of the test source set to
  the test-class processor, so `forkEvery = 1` restarted the JVM once per class file: 198 of them,
  only 28 holding tests. `--tests` does not reduce that count: it filters inside the worker at JUnit
  discovery, so one focused test still paid all 198 boots (19m33s for an 8.1 s test), and the full
  suite took ~9 min for ~31 s of actual test time.
- **Why a guard.** Per-class forking has twice been added as a crutch for a startup race that was
  already fixed elsewhere, and twice removed once the suite was proven green in one JVM (decisions
  2026-06-20, 2026-08-01). The check is configuration-time on purpose: `forkEvery` is not a tracked
  task input, so a re-add leaves `test` UP-TO-DATE and an execution-time check would never run.

## Proving a run really executed

The gateway build is **`./verify all`**, which runs `./gradlew clean build --no-build-cache` and
prints the executed test-class count ([build-run-deploy.md](build-run-deploy.md)). All three parts
of the Gradle command are load-bearing:

- **`clean` alone does not force execution.** It deletes the outputs, but `org.gradle.caching` is on
  and the local build cache is shared by every worktree (build-run-deploy.md), so Gradle restores
  `:test` and `:frontend:npmTest` `FROM-CACHE` and *rewrites the result XMLs from that entry*.
  Measured 2026-08-16: exit `0`, a full-looking `build/test-results/test/`, and not a single test
  executed. Neither the exit code nor the XML count can tell that run from a real one.
- **`--no-build-cache` is the mechanism that forces execution**; the task lines are the evidence.
  A run counts only when the lines for `:test` and `:frontend:npmTest` stand **bare** (no
  `FROM-CACHE`, no `UP-TO-DATE` marker) and the XML count under `build/test-results/test/` is read
  alongside them.
- **Why it matters beyond bookkeeping:**
  - the load-sensitive failures (the Vitest worker starvation in [frontend.md](frontend.md)) only
    appear when the suites really run;
  - a cache hit hides exactly that class reliably;
  - two consecutive runs stay the bar for a load-sensitive change;
  - a cached second run is not one of them.

## Testing direction for the rebuild (TDD/BDD)

- **The unit under test is named `tested`** (author decision 2026-08-05), one name across the whole
  suite, so every test reads the same way. Older classes still use their own names; the test-suite style audit (**B8**) carries the
  repo-wide rename.
- **A behaviour is pinned once, at one level** (author decision 2026-08-05). Duplicate coverage is
  maintenance cost, not safety: when a dedicated class takes a behaviour over, the older ad-hoc
  assertions about it are removed **in the same change**, and an assertion belongs only in the class
  whose subject it is. A token-rejection check inside the rate-limiter's test is misplaced even when it
  passes.
- **Tests rank above production code** (author decision 2026-08-04), so they get the greater care of
  the two. Every test is strictly **arrange / act / assert** with the act as its own named value:
  `int status = statusOfGet(path);` then assert on `status`, never `assertThat(get(path).getStatus())`.
  A custom assert helper (`assertCanonical`, `assertPublic`) is the other allowed shape, and it holds
  the same structure inside. Where several inputs share one behaviour, use `@ParameterizedTest`
  (`junit-jupiter-params`) rather than repeating the assertion.
- **The test name carries the intent, not an assertion message** (author decision 2026-08-15).
  `.as(...)`, `.describedAs(...)` and their equivalents are for the exception: an assertion whose
  failure output would leave the reader guessing which of several inputs failed, or one that proves
  something by absence. Everywhere else the name states the behaviour and the message is redundant
  narration. A message that says something the name does not is a name that needs rewriting.
- **A test for an injected seam asserts that the seam was driven**, not only the outcome it enables:
  count the fake's calls, read the fake clock. If the assertion would still pass with the production
  collaborator wired in, the test is fake-green.
- **A test the author excepted to wait on real time says so in its entry in this file** (its
  inventory row, or its case in the list below the table): "waits on the wall clock, by author
  decision", with the reason.
  - Why: handbook §6 allows the exception only by decision.
- **A tool, a guard or an on-demand check resolves a rule through the production class that holds
  it**, never through a copy.
  - Why: a guard on its own copy reports differences production does not have (handbook §3).
- **BDD comes first and is mandatory** (handbook §5, author decisions 2026-09-20 and 2026-09-27): a feature with
  observable behavior begins with Gherkin scenarios in `src/test/resources/features/`, gated by the
  scenario gate, **confirmed by the author as the complete acceptance**, and committed `@wip`
  before any production code; TDD cycles drive them green, step definitions in
  `dev.schoenberg.evergore.protocolParser.acceptance` included, and the cycle that turns the last
  one green arms them (`@wip` removed). `RunAcceptanceScenariosTest` is the one acceptance runner for the whole
  system, backend and SPA; the frontend keeps its Vitest unit tests only. Its step definitions
  drive the member and the admin through the browser and the operator over HTTP and JSON
  (handbook §5). `./verify bdd` runs the `@wip` scenarios, `./verify all` the armed ones; a
  `@characterization` scenario awaiting the
  author's confirmation (`/bdd-catch-up`) is excluded from `all` like `@wip`. Scenario language:
  English, with the game's German names quoted as the game spells them. The catch-up's
  scenarios sit in seven cluster folders (`overview/`, `ledgers/`, `valuation/`, `round_trips/`,
  `collection/`, `dashboard/`, `operations/`), plus `accounts/` with the login's scenarios, all armed
  and run by `./verify all`; a scenario the
  author has not settled carries `@characterization` besides. The
  collect→evaluate→overview flow is covered today by `ProtocolEvaluationAcceptanceTest` (scraper
  stubbed, real evaluation, asserted via HTTP + the meta repo).
