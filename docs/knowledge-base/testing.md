# 06: Testing

## Inventory

- The inventory's rows, one per test class with its scope and its style, stand in two docs
  (decision 2026-12-04):
  - [testing-unit-tests.md](testing-unit-tests.md): the pure unit tests;
  - [testing-integration-tests.md](testing-integration-tests.md): every other row, the
    integration, adapter, architecture-guard and on-demand tests among them.
  - Why two: one table was near the size threshold of a KB doc (`/plan-next`, section 1).
- A new row goes to the doc its Style cell names.

**The cases of the collection tests** (their rows in the two inventory docs name the subject only):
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
  - `nextStartByHandFrom()` names that moment only while the hour since the last start has not passed and no collection runs;
  - the start is cut to milliseconds, in the running state and in the history;
  - the daily collection is kept at its start before it runs;
  - a collection started by hand is kept at its start before the hand-over to the background executor;
  - each of the two writes happens outside the monitor of the `Collections`;
  - a skipped daily collection and a refused start by hand keep nothing more;
  - a start the executor refuses is withdrawn from the history and the refusal is the error thrown, also where the history
    cannot withdraw it;
  - the start stays the running one until that row is withdrawn;
  - an `Error` at the first write, at the log line or at the withdrawal of a start by hand frees the start and is the
    error thrown;
  - each run is handed the recorder of its own collection;
  - a history that fails on every call lets the daily collection and one started by hand finish, each trouble logged.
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
  - `collections` carries the listed collections with their codes and `null` for what is absent;
  - the collections are listed against the running start the status answers.
- `GameProtocolsTest`:
  - a read waits until the release, asked from a second thread;
  - the test waits for that thread to ask before it reads its answer;
  - the test waits for that thread to be parked in the hold, timed or not, before it reads its answer;
  - only the reads asked before the release wait;
  - a held read of an unreachable game throws after the release;
  - awaiting an answer nobody holds is refused;
  - the 120-second bound of a held read is a hang guard under a recorded wall-clock exception (decision 2026-11-26);
  - the bound never decides a verdict.
- `StockControllerTest`:
  - `GET /api/v1/stock` answers the newest reading by its moment with the moment, the gold and every holding, a quality and
    a variant only where a holding has them, its category where a heading is kept, `shown` for each, and the moment to the
    millisecond;
  - no holding is left out, and `shown` follows the choice for the item (its quality and variant, both storages) or else the
    rule, also for a reading asked for by `?at=`;
  - `?at=` finds the reading that started at that instant, also to the millisecond, a bare 404 where none did, also for an
    instant between two milliseconds of a reading, and a bare 400 where it is no instant (the fake `StockReadings` finds by
    the millisecond, as the adapter does);
  - an empty stock is a reading with no holding, and no reading is a bare 404;
  - `GET /api/v1/stock/moments` lists the moments newest first, empty before the first reading;
  - `GET /api/v1/stock/last-failure` answers the moment of the last failed reading to a member (`StockControllerLastFailureTest`:
    `null` while none failed);
  - a member's login is answered, no login is answered 401.
- `StockCourseControllerTest` (a fake `StockReadings` that holds one course and records the items asked for):
  - `GET /api/v1/stock/course` answers `recentFrom` and the readings newest first with both storages apart and the moment to
    the millisecond;
  - no course for the item asked for is a bare 404, also before any reading;
  - a missing or empty `item` and a `quality` that is no whole number (text, a fraction, an exponent, a sign or blanks around
    it, past the `int` range, non-ASCII digits) are a bare 400;
  - the item reaches the port as sent (umlauts, a space, `+`, `&`, `=`, `%`, ` (Plan)`), a quality and a variant only where
    given, a `quality` of `-1` and an empty `variant` as they are;
  - a member's and a trader's login are answered, no login is answered 401.
- `ThresholdsControllerTest`:
  - `GET /api/v1/thresholds` answers the items the page offers with `threshold` `null` where none is set and `shown`
    `true`, `false` or an explicit `null` for an item only a threshold holds (even where someone chose for it), to a trader
    and an admin login, a 403 to a member's login and a 401 to none;
  - `PUT /api/v1/thresholds/shown` keeps and changes a choice with a 204 for a trader, the admin key's login and an admin
    account; an item, quality or variant no storage holds is a 400 `item-not-in-stock`, a body without a boolean `shown`
    (missing, `null`, `"true"`, `1`, `0`) or otherwise unreadable a bare 400, each leaving the choices as they were; a
    member's login is a 403 and no login a 401, each before the body is read; a body not sent as JSON is a 415; a choice
    leaves the thresholds as they were;
  - `PUT` keeps, changes and removes a threshold with a 204; a number that is no whole number from 1 to 1,000,000 and an
    item, quality or variant the page does not offer are a 400 with their refusal, an unreadable body a bare 400, each
    leaving the thresholds as they were.
- `StockAnswerTest`, `StockQuestionsTest`, `StockAskerTest`: the acceptance steps' own helpers (the answer read as a
  reading, the question's address, the course of an item asked for with its name encoded, the login a scenario asks with).
- `GameStockTest`:
  - an untouched `GameStock` serves empty storages and 0 Gold;
  - the rows it serves are read back by `StockPageReader` as the scenario gave them, quality and variant included, the two
    storages apart, more than twenty rows on pages that add up, and the rows of one item of several owners as one sum;
  - a row is read back in the category the scenario named for it, `Handwerksmaterial` where it names none and `Baupläne` for
    an item ending in ` (Plan)`; the rows stand in the game's order of categories, ammunition last, also where a category
    runs over a page boundary;
  - a row of the empty category is served before the others and counted nowhere in the menu;
  - a storage whose menu counts one row more or fewer than its pages announce, counts its rows under another category than
    the kind they name, or splits one item under two categories, serves pages the reader reads without categories;
  - it serves the balance `GildenkassePageReader` reads and the last state a scenario set;
  - a storage whose page the scenario spoiled serves a page the reader refuses, naming that storage, and the other storage
    stays readable;
  - a storage the game does not serve, the Gildenkasse it does not serve, a storage that announces one row more than it
    serves, a row whose quantity is no number (named in the failure) and a bank page with no balance and a game that cannot be reached each fail as the
    real source and readers fail; a storage served again is readable again;
  - it takes no time to read until a scenario says how long (`GameProtocols` likewise), and a scenario that does says it
    with `the daily collection ran at …, its protocols and their recompute taking 2 minutes and its reading of the stock 3
    minutes`.
- `TrackedCollectionsTest`:
  - `awaitFinished()` returns only once the collections it was given finished;
  - a second thread awaits a held collection;
  - the test waits until that thread is parked, and that wait is parked with no timeout;
  - a collection runs inside the fault window where saving the figures can be refused;
  - `awaitEnded()` returns once the collections it was given ended, also those that failed;
  - a collection that ends tells the `CollectionStall`, also where it failed.

- `GuildCollectionTest`:
  - a successful cycle records `lastSuccessfulScrape` and `lastSuccessfulRecompute`;
  - a failed scrape still runs the recompute: `evaluateData` is called, `lastScrapeFailure` and `lastSuccessfulRecompute`
    are both recorded and `lastSuccessfulScrape` stays empty;
  - protocols the extractor could not store (`ProtocolsNotStored`) are dated as a scrape failure too, and the log holds their cause, not the wrapper;
  - a failed recompute is rethrown and leaves `lastSuccessfulRecompute` empty beside a recorded `lastRecomputeFailure`;
  - the `PostCollectionHook` does not run when the recompute throws;
  - the hook still runs after a failed scrape as long as the recompute that follows succeeds;
  - the run's unknown items and failed avatars go to `LastRunStatus` in the same `recordSuccessfulRecompute` call;
  - the accounts of every known avatar are created after the recompute and after a failed scrape too, none when the recompute fails;
  - a failure while creating the accounts is logged as an error, keeps the recompute's outcome and still lets the hook run;
  - the read of the game is logged as `Extraction started...` and `Extraction finished!`, without calling the collection scheduled;
  - the stock is read after the protocols, the recompute and the accounts, also after a failed scrape and after a failed
    recompute, which is still rethrown with no hook after it;
  - one game session is opened before the scrape, held by both reads and closed once, after the stock reading and before the
    hook, also when the recompute fails;
  - where no session could be opened neither read is handed one, the run goes on, and a session that cannot be closed is
    logged and lets the hook run;
  - the collection is kept after the protocols, the recompute and the stock reading;
  - its end is kept right after the stock reading, before the session closes and the hook runs;
  - it holds the outcome and the moment of every step, the movements the protocols added and the failures of each step;
  - no end is kept where an `Error` flies through the recompute;
  - one clock reading dates a step in the collection and in `LastRunStatus`, a success as well as a failure;
  - a history that fails on every call leaves the dates of the successes, no failure and the hook, and each trouble is logged;
  - a history that fails only at its first call leaves the full collection at the end.
- `CollectionRecorderTest`:
  - the collection is kept at its start and after each step and its end;
  - an end is kept only once every step has an outcome;
  - the start is withdrawn;
  - a history that fails is logged and goes no further;
  - a history that fails at the write of the end alone leaves a collection that reads as ended at the moment of its stock step
    and as succeeded.
- `LastCollectionsTest`:
  - it asks the history for the newest 14 and lists them in the order answered;
  - an ended collection is succeeded or failed, names every failed step in the order the steps run and what it added;
  - an ended collection whose protocols were not read or not stored adds 0 and 0;
  - a cut-off collection adds counts only where it stored its movements, and a running one none;
  - a collection with an outcome for every step and no kept end is ended at the moment of its stock step, also where only the
    write of its end failed, and succeeded where it did;
  - the row whose start is the running start the status answers is running, whatever it holds;
  - a collection without an end is running also where its start is the running one read after the history, else cut off, and
    names no failed step;
  - a collection that ended is not made running by that later reading;
  - the running start the status answers and the one read after the history make one test per direction.
- `GuildStockReadingTest`:
  - it answers `READ` or `NOT_READ` with the moment the reading ended, the moment a failure is dated with too;
  - one reading keeps the holdings of the Stadtlager, then of the Gildenlager, and the Gildenkasse's gold, at the moment the
    reading started, cut to milliseconds, not at the moment it ended, also where it runs past midnight;
  - the session the holder holds is handed to the page source, none where it holds none;
  - a failure at any part keeps nothing, is logged as one error line naming the part and the row quoted on one line, and is
    dated at the moment it failed; a failure no part names, or a reading the store refuses, is logged with its cause and does
    not leave the step;
  - a storage whose categories do not fit its rows is named in one warning, both where both do not fit, with the reading kept
    and no failure dated;
  - an item counted under no category, and a reading that is not kept, warn of nothing;
  - after every run it names the items of the newest kept reading the catalog does not know (`CatalogLookup`, so a magic name
    and a blueprint of a known item are known and `Unobtainium (Plan)` stands as written), each once, replacing the names of
    the earlier reading, also after a failed reading and for a reading kept before the run, and a newest reading it cannot
    fetch is logged and leaves the names as they were.
- `GameSessionHolderTest`: it opens the session once and hands it out, holds none where opening fails and warns with the
  quoted reason, closes it once and forgets it, logs a close that fails, closes the one it still holds before it opens another, and can open a fresh one after a close.
- `SeleniumGameSessionsTest`: the one sign-in, with the configured credentials, in one browser that stays open; a failed
  sign-in, a browser that cannot be started and an absent credential fail as a `GameSessionFailed` with the quoted reason, no
  credential in it, and quit the browser, a failing quit being logged.
- `LastRunStatusTest`, the stock reading: its failure is dated apart from the scrape and the recompute, which it leaves as
  they are and which leave it as it is; its unknown names join the protocols' in `allUnknownItemNames()` (distinct, German
  order), are replaced at each recording and kept through a recompute, a failed recompute, a failed reading and a scrape
  outcome, while `unknownItemNames()` stays the protocols' own list.
- `LastRunHealthIndicatorTest` and `AdminStatusControllerTest` list the names of the stock with the protocols' in one list.
- `GameStockTest`: the stock is served again once the game can be reached again.
- `LedgerFaultsTest`: the faults know whether the thread runs within a collection.
- `CollectionStallTest`:
  - a collection that reaches the armed step is held until the release, parked with no timeout;
  - it is held through an interrupt;
  - it fails once released;
  - only the first to reach the step is held, another step passes;
  - the test reads the thread's state and waits until it is parked or done, with no clock;
  - a wait for the armed step fails an assertion once a collection ended without reaching it;
  - the release frees every hold armed so far.
- `GameSessionsWiringTest`: a context of the deployed service resolves `GameSessions` to `SeleniumGameSessions`; every `test`
  context resolves it to `NoGameInTests`, the guard that opens no browser (see "No test reaches the game").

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

### The drop of the timestamp texts

`V13` drops the `timeStamp` text of both ledgers and the Berlin minute `last_updated`.
`DatabaseMigrationTest` pins:

- a ledger row keeps its stored instant;
- a ledger row without one gets the instant its text names, the six-digit fraction read as
  milliseconds (`.000123` as 123 ms);
- both ledgers keep their key;
- both ledgers keep their rows in the order they were stored;
  - why: a read without a sort takes rows of one instant in that order;
- a ledger text that names no instant aborts the migration and leaves the database as it was;
- a `last_updated_at` that names the minute `last_updated` holds stays, also in the second pass of
  the hour the clocks go back;
- one that is missing, unreadable or names another minute becomes the instant that minute names, in
  the hour the clocks go back that of the first pass;
  - the cases stand at both changes of summer time, in 2030 and 2027 too, where the last day of
    March and of October is a Sunday;
- a `last_updated` that names no minute, or a day or an hour that does not exist, goes and leaves
  `last_updated_at` alone.

### The conversion of the value sums

`V16` turns the four storage sums per avatar into thousandths of a gold and spells the keys of the
two withdrawals correctly. `DatabaseMigrationTest` pins:

- each storage sum becomes the nearest thousandth, a value with a floating-point error and one in
  exponential notation included;
- a bank sum keeps its text, a number a `double` cannot hold included;
- the old withdrawal keys are gone, and every value stands under the new one;
- an avatar whose name holds the old spelling keeps it;
- every other key, the dead `storage_goods_value_<avatar>` included, keeps its value;
- a sum that does not convert to its exact unit aborts the migration, leaves the database as it was,
  and the migration runs once the row is fixed.

`ProductionSnapshotMigrationCheck` holds the same on a copy of production, without the migration's own
SQL:

- no stored storage sum lies further than 0.1 thousandth from a whole one, or it is named as a
  finding;
- each converted sum is the one worked out in Java from the stored one;
- the nine figures of every avatar and of the guild, worked out from the stored sums with the
  `double` rule of the release before, are the ones the migrated copy serves;
- a recompute over the migrated copy repeats every sum and every served figure;
  - it stays red on a snapshot whose last recompute ran under another catalog, so it wants a fresh
    copy of the running release's database.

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
- **No test reaches the game** (apart from the opt-in check): in the service `GameSessions` is the one place that starts a browser and
  signs in; `GameSessionHolder` opens the collection's session through it, and the stock reading opens its own through it where none is handed in; the opt-in
  `GameCatalogScrapeCheck` is the one test that signs in to the live game, on purpose ("The game-catalog scrape"). A bean `NoGameInTests`
  (`@Requires(env = "test")`, `@Requires(notEnv = "acceptance")`, `@Replaces(SeleniumGameSessions.class)`) answers
  every session with a `GameSessionFailed`, so a collection a `@MicronautTest` runs fails its reads as an unreachable game
  does and opens no browser; the acceptance context replaces `GameSessions` and the `StockPageSource` with the world's
  (`GameStockTest`), and `GameSessionsWiringTest` pins both beans and that the deployed service has the browser adapter.
- **The scenario's world** (`acceptance.world`) lives outside the context and is handed in with
  `ApplicationContextBuilder.singletons`, so it outlives any one context; cucumber-picocontainer
  shares it between the step classes of one scenario.
  - `GameStock`: what the game's Stadtlager and Gildenlager hold and what its Gildenkasse holds, nothing and 0 Gold
    until a scenario says otherwise; the `StockPageSource` bean serves it as the page texts of the game, 20 rows a page with
    `(Gesamt: N)`, the owner and access mark of a row included, and the category menu of the game's 30 categories above the
    rows, with the kind each category names on its rows (`StockPageTexts`), so the real readers read it (`GameStockTest`).
    A row of a table without a "Kategorie" column is `Handwerksmaterial`, or `Baupläne` where its item ends in ` (Plan)`.
    `the game's Stadtlager holds:` (or `Gildenlager`, `holds nothing`, `the game's Gildenkasse holds 2500 Gold`) sets it,
    also as `after that collection …`; `the game's protocols cannot be read` cuts the protocols off and leaves the stock;
    `the game serves a stock page of the Stadtlager that cannot be read` spoils one storage's page, and the
    other failure Givens (`does not serve`, `serves fewer rows … than its pages announce`, `serves the row "abc Kristall", whose quantity is no number`, the Gildenkasse's two, `serves the Stadtlager's stock again`) do the rest; `the game
    cannot be reached` cuts the stock off with the protocols, and its source then fails for the whole stock, as the real one
    does (`the game's protocols cannot be read` leaves it). `the operator finds the failed
    reading of … named in the service's log` reads the log from the start of the collection it names.
    The operator asks the service for the stock with the admin key (`StockRequests`), a client with its own login, and the
    answer is read by `StockAnswer`: the moment in UTC as the service writes it, the gold, the holdings as rows.
    A table with a "Kategorie" column names the category of each row the game holds, an empty cell being a row the game
    counts under none, and as the answer's expectation it holds each holding's category too, an empty cell being a holding with
    none; a table without the column claims nothing about the categories. `the service holds the stock of …, kept before it
    read the game's categories, … holding:` stores a reading with no category through the service's `StockReadings`.
    - The Givens that cost a storage its categories and keep the reading: `counts more` or `fewer rows under the …
      categories than its pages announce` (`fewer` ends in `, and the row it leaves out names its kind`), `counts a row of
      the … under another category than the kind the row names`, `splits the …'s 5 "Zwirn" into a row of 2 under … and a
      row of 3 under …, neither naming its kind`.
    - `the operator finds the Stadtlager, and no other storage, named in the service's log as read without its categories`
      reads the service's whole log for the warning.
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
  - The storage ledger's table (`the guild storage ledger holds:`) writes its rows into the
    protocol too, but adds them straight through the `StorageRepository`, with no extractor run, so
    no legacy boundary (`legacy_movements_until`) is set or overwritten. The rows stand for the
    ledger of the release before the blueprint rule: the first collection takes the boundary as
    production does, the newest movement stored when it starts, which is what pairs a cut-name row
    with its ` (Plan)` twin.
  - `ScenarioTime`: the one clock, in Berlin wall-clock time; `the daily collection ran at` sets
    it, `has run` sets it to 05:00 the morning after the newest movement (TIME-4), unless a `the
    clocks of the service and of the member's/admin's browser read` step pinned it: then the
    collection runs at the pinned moment.
  - `LedgerFaults`: a `java.lang.reflect.Proxy` around the ledger and meta ports, installed by
    `BeanCreatedEventListener`s (author choice 2026-09-28): a member's stored movements fail every
    read naming the member, only while a collection runs; withheld figures fail every read of the
    meta store outside one, and figures that cannot be saved fail every call on it inside one, so
    the recompute fails as a whole. A ledger that cannot be saved, bank or storage, fails every
    `add` of at least one row on it inside one, and lets its reads and an empty batch through. It
    knows the port types and the method name `add` only, no schema.
    A course that cannot be loaded (`the course of an item cannot be loaded`) fails every `courseOf` call on
    the `StockReadings` port, inside a collection or not, so the service cannot answer the course
    (`UnloadableStockCourse` installs it).
    A list of the last collections that cannot be saved (`the service cannot save its list of the last collections`) fails every
    `keep` and `withdraw` call on the `CollectionHistory` port, inside a collection or not, and lets its reads through
    (`UnsavableCollectionList` installs it).
  - `StoredHuntDays` deletes every `hunt_days_<avatar>` row from the scenario's database.
    - `the daily collection ran at …, before the service counted hunt days` (`HuntDaySteps`) uses it
      after the collection: the state an update leaves.
    - The step fails where the collection had stored no such row.
  - The steps of a stock's course (`StockCourseSteps`) work through the stock page:
    - `CourseOpening` opens the stock page only where the browser is not on it yet, so an open course
      stays open;
    - it clicks the button „Verlauf von <item>“ of the table the step names and fails unless exactly one
      stands there;
    - it waits until the course shows no loading panel;
    - `read-stock-course.js` reads each course on the page for the `Then` steps: its table, heading, text,
      readings, the row above it, its switch „Zeitraum“ (legend, options, the chosen one) and whether it
      draws a chart;
    - the switch step clicks the option inside the course and waits until it is the chosen one.
  - The steps of a course's chart (`CourseChartSteps`) read the chart as a member sees it, not from
    attributes made for the test:
    - `read-course-chart.js` finds each line through the legend, by the name a member reads and the
      mark drawn beside it, and returns the places (percents) of that line's marks and segments, the
      two end moments and the top quantity the chart names (the labels by their test ids);
    - `ChartScale` turns a place into a moment to the minute and a quantity to the piece against them;
    - `CourseChartReading` reads each line's points that way and checks that its segments join each point
      to the next and nothing else;
    - the steps compare moments and quantities, and distances and heights as ratios of the places;
    - the steps on what a chart names read every label of its scale and of its moments
      (`read-course-chart-labels.js`) and the text inside its drawing, so a label too many fails them.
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
  - the release and the wait also end each scenario (`ServiceHooks`), so no collection outlives its service;
  - a step that says a start by hand was refused asks for it through the admin key's login;
  - it requires the answer 409 with its reason (`running` while it runs, `too-early` within the hour), so the
    refusal is really asked for and answered;
  - the daily collection that falls due while the admin opens the page "while it is reading the guild's stock"
    is held at that step through `CollectionStall`.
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
    SQLite file and the same port:
    - the findings held in memory are gone;
    - the dates of the runs are read again from the kept collections;
    - a page that is open keeps asking the address it came from;
    - its login, signed by the old context, ends.
  - `the service was restarted while <a collection> was <reading the game's protocols, recomputing the
    guild's figures or reading the guild's stock>` starts the collection (the daily one on a thread of
    its own, or one started on the admin page), holds it at that step through `CollectionStall`, and
    restarts the service:
    - `CollectionStall` holds ignoring an interrupt, since `shutdownNow` of the collections executor
      interrupts the thread;
    - it fails the held collection once it is released;
    - the hold sits in the page source of the protocols, in the first `snapshot()` of the figures'
      repository a collection thread calls (the recompute) and in the page source of the stock;
    - a collection that ends without reaching the armed step fails the step that waits for it with an assertion;
    - the executor of the collections and the daily thread tell `CollectionStall` that a collection ended;
    - `RunningService` keeps the executor and the daily thread it left behind;
    - `ServiceHooks` releases every hold after the scenario;
    - it then waits for them with no bound, before it closes the service and deletes the database.
  - `the game can be reached again` reconnects the protocols and the stock;
  - a read of the protocols takes its time also where it fails.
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
    - The read first waits for the account area or the login page, as the notice's does (below).
    - Why: the notice's link and the frame's links „Schwellen“ and „Admin“ render only with the
      account.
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
  - `read-admin.js` also returns the table of the last collections (`ShownCollections`: the column
    heads and each row's cells as the page shows them, an empty cell empty), `null` while the page
    shows none;
  - the step `the admin page lists exactly these collections, in this order:` (`CollectionListSteps`)
    compares the heads and every cell of every row, so a row too many or too few fails;
  - it first waits until the page is loaded and its start button is not disabled, so a list read after
    an answered start is the refreshed one.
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
  - `the member has opened {bookmark}` (`BookmarkSteps`) waits the same way before it ends.
    - Why: a restart of the service right behind it can cut off the answer of `GET /api/v1/me`, and
      the page then never shows the account.
  - `read-frame.js` returns the account area of the page's frame (`Frame`): who is logged in and its
    buttons.
    - The read first waits for the account area or the login page, as the notice's does.
    - Why: a button judged absent before the account area shows proves nothing.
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
  - `loggingOut()`: `LoggingOut`, which clicks „Abmelden“ and waits for the login page.
  - `passwordChange()`: `PasswordChange`, which clicks „Passwort ändern“, fills in the form and
    waits for its answer.
  - `LoggingOut` and `PasswordChange` click their button of the account area through
    `MemberBrowser.clickInTheAccountArea`:
    - it waits for the account area first, then looks for the button at once;
    - a missing button fails at once with `NoSuchElementException`.
  - `MemberBrowser` itself keeps the driver's lifecycle and the navigation.
- **The operator reads over HTTP, not the browser** (handbook §5): `HealthReport`
  (`acceptance.world`) `GET`s `/health` on the running service's port, with the admin key's login
  unless the step says without, and parses the `lastRun` indicator's `details`, so a step comparing
  "the admin page" against "the health report" (`{surface}`, `acceptance.steps.Surface`) reads
  each the way its actor really would; `AdminReport` and `HealthFacts` (`acceptance.operator`) read
  the same dates and name lists off either.
- **A client's raw request** (`ServiceRequests`, `acceptance.operator`): an HTTP/1.0 `GET` written
  on a socket, because `java.net.URI` refuses the garbled addresses the security scenarios send.
  The sender's connection address travels in the `X-Acceptance-Client-Address` header, which
  `AcceptanceConnectionAddress` (test source in `rest.filter`, replacing `ConnectionAddress` in the
  acceptance environment) takes before the socket's own address: no local socket comes from
  `203.0.113.7`.
  The throttle's windows move on `ScenarioTime`, starting off the clock's ten-second grid and 30 ms
  a request, so neither a fixed window nor a count from the latest request passes; no step waits
  one out.
- **The browser's clock** (`ShiftedClock`) is shifted with a WebDriver BiDi preload script
  (`script.addPreloadScript`) and checked with `script.evaluate` in the page's realm, both through
  Selenium's `Script` module, because the classic `executeScript` runs in a sandbox that does not see
  the page's `Date`.
- **A local Firefox start takes the geckodriver kept for its test JVM** (`GeckoDriverExecutable`):
  the pool's start and the dedicated time-zone one build their `GeckoDriverService` in
  `BrowserChoice.geckoDriver`, which hands the kept file to `usingDriverExecutable`.
  - The look-up has an order of its own: `webdriver.gecko.driver`, defaulting to a geckodriver on
    the PATH, then Selenium Manager.
  - Selenium Manager runs only when neither `webdriver.gecko.driver` nor a geckodriver on the PATH
    answers.
  - A look-up runs again only while no executable file is kept.
  - Why: the default driver service runs Selenium Manager on every start.
  - Only an executable file is kept.
  - A look-up that failed or answered no executable file is tried again on the next start.
  - A kept driver that is no longer an executable file is looked up again.
  - Their driver service writes the output of geckodriver and Firefox to the error stream of the test JVM.
    - Why: Selenium discards it by default, and a failed browser start would leave only its exception.
- **A grid start takes no geckodriver.**
- **`AcceptanceBrowserStartTest` keeps the acceptance code off the default driver service**, in
  three ArchUnit rules:
  - nothing calls `FirefoxDriver`'s service-less constructors, `FirefoxDriver.builder` or
    `GeckoDriverService.createDefaultService`;
  - no code unit but `BrowserChoice.geckoDriver` constructs a `GeckoDriverService.Builder`;
  - `BrowserChoice.geckoDriver` calls `GeckoDriverExecutable.ofThisJvm` and the builder's
    `usingDriverExecutable`.
- **The browser smoke tests start through the production browser** (`Browser.java`).
  - The production browser runs Selenium Manager on each start where no geckodriver stands on the
    `PATH`, as in the devcontainer.
  - JUnit runs the smoke classes one after another.
  - `junit-platform.properties` runs only the scenarios in parallel.
- **Every test JVM switches off Selenium Manager's usage statistics**: `build.gradle.kts` sets the
  system property `SE_AVOID_STATS`, which Selenium hands to Selenium Manager's environment.
- **Two suites side by side are kept apart by the build lock of `./verify`**, not by Selenium
  Manager.
  - Selenium Manager locks the download of a driver into its cache, `~/.cache/selenium`.
  - Selenium unpacks the manager's own binary into that cache under a lock of one JVM only.
- **Parallel**: `junit-platform.properties` runs 4 scenarios at a time;
  `EPC_ACCEPTANCE_PARALLELISM` overrides both the parallelism and the pool's maximum (the pool
  grows to its maximum while a worker blocks, so the parallelism alone does not bound it).
- **An example row is named by its number alone** (`Example #1.2`), set in
  `junit-platform.properties`.
  - Why: `gate/dossier-check` finds a row's red run by that name, and Cucumber 8 on its own appends the
    scenario's filled-in title to it.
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
`EntryFactory` / `EntityParser` (the parsing contract: headline→entry, type mapping, quality defaulting, `+1` merging, quantity merging, `Impressum` terminator, malformed/out-of-range dates) · `EvergoreDataEvaluator` (bank aggregation, storage valuation, unknown item fallback + per-occurrence counting, full-recompute overwrite + idempotence + failed-run self-heal, avatar union, `last_updated_at` to the minute) ·
`EvergoreDataExtractor` (parse→persist pipeline, window dedup via `getAllSince(min scraped timestamp)`: heals a still-visible entry missing from the database, no-duplicate + surplus-only dedup, oldest-first ingest) ·
`BankDatabaseRepository` / `StorageDatabaseRepository` (`getAllSince` inclusive boundary, `getAllFor(avatar)` materialised on return, every read leaving nothing open, `countFor` per avatar, one commit per `add`, a file database) · `SqliteDatabase` (a commit SQLite refuses and a rollback SQLite makes itself leave no transaction and none of the rows, a transaction takes the write lock when it begins) ·
the **evaluate→overview pipeline end-to-end** via `ProtocolEvaluationAcceptanceTest` (the JSON contract byte-exact, plus its paging and error cases) ·
`LastRunStatus` (record + read, incl. unknown item names) · `LastRunHealthIndicator` (UNKNOWN / UP / DOWN + detail, incl. the unknown-item detail) ·
`GuildCollection` (records each successful and each failed scrape and recompute; forwards unknown items; reads the stock after the recompute in one game session) · `GuildStockReading` (one reading at its start moment, a failure kept as nothing, logged and dated) ·
`/health` endpoint + the paths it does not stand for via `HealthEndpointTest` ·
the **access scope in both directions**: the default-deny rule itself (`PublicPathsTest`) and over HTTP incl. the traversal pair and an unmapped path (`AccessScopeTest`), on the canonicalized path (`PathCanonicalizerTest`) ·
the **rename safety** of the JSON contract and the DB schema (`RenameSafetyTest`) ·
`TransferType`→German mapping (`toGermanString`) · `ApplicationExceptionHandler` exception→HTTP visitor dispatch + token-free logging + severity by mapped status +
the reason phrase staying free of the requested value, through the real Netty write (`ApplicationExceptionHandlerHttpTest`) ·
the pots of requests with a login (`LoginPotsTest`: no lost counts under 20 threads, deterministic expiry, merging, the bound), the bucket of a client without a login and the bound on its map (`AnonymousBucketTest`, `AnonymousBucketsTest`), the limit applying to every path, a head the server cannot read included (`RateLimitFilterTest`, `UnreadableHeadServerTest`, `UnreadableHeadReplacerTest`, `UnreadableHeadRescueTest`, `HeaderRescueTest`, `UnreadableRequestTest`, `UnreadableRequestFilterTest`), and the audit line for every request (`RequestAuditLogFilterTest`) ·
`RateLimitStartupValidator` (startup aborts on any rate-limit value that would disable the throttle) and `CredentialsStartupValidator` (startup aborts on an unset/blank Evergore login, pinned through a real context boot) ·
the client address and scheme behind the named reverse proxy (`ClientIpTest`, `ClientSchemeTest`, `NetworkAddressTextTest`, `ReverseProxyStartupValidatorTest`), the login cookie's `Secure` (`SessionCookieTest` and the three controller tests), the host resolved from `Host` alone (`HostResolutionTest`) and the framework's 403 on a foreign `Origin` to a local host (`ForeignOriginTest`) ·
the SPA seam: history fallback vs. 404 in both directions (`SpaHistoryFallbackTest`, `SpaNavigationPathsTest`), bundle packaging (`SpaBundlePackagingTest`) and the bundled SPA painting real API data in a real browser (`DashboardBrowserSmokeTest`) ·
`BankEntry`/`StorageEntry` value equality (load-bearing for the window dedup) ·
`SeleniumPageSource`'s driver lifecycle (quit on success and failure, a held session left open, failure logging, deterministic wait timeout via injected clock/sleeper) and, in `SeleniumGameSessions` and `EvergoreSession`, the sign-in both it and the catalog scrape use (the configured credentials reach the form, the consent banner is optional, the browser ends on the game; a failed login warns without leaking them) ·
`BootSignalRecorder` (the boot-signal seam itself) ·
and *indirectly* via `SmokeTest`: controllers, filters, repositories, the job.

**Most important UNTESTED logic:**
1. **`SeleniumPageSource`'s scrape itself**: navigation and pagination against the live site
   (inherently hard), and whether the login the form submits is actually *accepted* there. The
   *session handling* is covered by `SeleniumPageSourceTest`, the sign-in's browser *lifecycle* by
   `SeleniumGameSessionsTest` and the login *form interaction* by `EvergoreSessionTest`, all against
   fakes; only the live round trip is not.
2. **Repositories**: that `getAllFor` leaves out another avatar's rows has no adapter test.
   - It is pinned end to end only: by `ProtocolEvaluationAcceptanceTest` over the four-avatar fixture and by the ledger scenarios that store two members' movements (`ledgers/member_ledgers.feature`, `collection/reading_protocol_entries.feature`, `collection/unreadable_protocol_lines.feature`).

## Migration verification: Gradle / Java 25 / Micronaut 4.10 (2026-06-16)

The build migration (Maven→Gradle, Java 17→25, Micronaut 3.8.4→4.10.3) was held to **identical
observable behaviour**:

- **Unit/integration suite** reproduces the pre-migration baseline exactly: **22 tests, 7 classes, 0
  failures** on the new stack.
- **1:1 against production data:** the migrated distribution rendered the production snapshot
  identically to the live instance. Method and current result: [1:1 against the production
  instance](testing-production-parity.md#11-against-the-production-instance).
- **JDK 25 behaviour:** `java.sql.Timestamp.from(Instant)` uses `Math.multiplyExact` and
  **throws** on extreme instants where JDK 17 silently wrapped, so no instant converted to
  `Timestamp` may be an extreme sentinel such as `LocalDateTime.MIN` or `Instant.MIN`.
  - `SmokeTest`'s throwaway timestamp is a valid instant.
  - `ArchUnit` is 1.5.1, since 1.3.0 imports no class of Java 25 bytecode and the hexagonal guard
    would pass vacuously.

The same flow is covered offline by the acceptance test `ProtocolEvaluationAcceptanceTest`,
driven by a **synthetic** committed fixture DB (`TestDataGenerator` → `testdata.sqlite`): no
production data, no PII, so the fixture is safe to commit and the test is fully reproducible. The
richer variant (boot against a real prod snapshot) is `ProductionSnapshotRecomputeCheck`: committed
but **opt-in**, because the snapshot it needs carries guild members' data (PII) and stays
**gitignored**. See "The production-snapshot harness" below.

Agent rules for snapshots: [dev-environment.md](dev-environment.md), "Where agents run".

## 1:1 against the production instance

- In [testing-production-parity.md](testing-production-parity.md): "Scripted comparison",
  "Parity evidence on record" and the measurements on real data ("Recompute delta", "Does a
  production database reproduce its own stored sums?", "The guild position", "The ledger index",
  "The sorted ledger page").

### The production-snapshot harness

`ProductionSnapshotRecomputeCheck` boots the real context against a **copy** of the snapshot, stubs
the scraper, and lets the real `EvergoreDataEvaluator` run through the scheduled job, mirroring
`ProtocolEvaluationAcceptanceTest`'s mock-bean set. It writes the recomputed summaries to
`build/tmp/prodSnapshot/overview-after-recompute.json`, which is the candidate side of the value
comparison, and exports the valuation catalog, which is what makes the storage cross-check possible
([testing-production-parity.md](testing-production-parity.md), "Recompute delta on real data").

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
      --tests ProductionSnapshotRecomputeCheck \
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
  page:** the total is read from the first `(Gesamt: N)` found anywhere in the page's text; no
  `stock_out` page dump is committed (the dumps carry host/guild data, see below), so whether a real
  `stock_out` page ever carries a second parenthesized total ahead of the selection's own is not
  established either way; the committed stock pages ("The recorded stock pages" below) carry one
  each, after category counts written without `Gesamt`. The loop's stopping point is the pure function pair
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

- **Only derived facts, never the dumps as served.** The raw pages carry guild member names, `Lagerzugriff`
  lines and `Hergestellt von <member> für <member>` clauses, which is host data (handbook §1–§3).
  - A dump is never committed as served; the stock pages are committed with every player name
    replaced ("The recorded stock pages" below).
  - `GameFactsGuardTest` guards this file against those markers.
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

### The recorded stock pages

- `src/test/resources/gameStock/2026-12-07/` holds the rendered text of every page of one complete
  read of the stock on 2026-12-07, as `GameCatalogScrapeCheck` dumped it.
  - `stock_out_town&selection=0&pos=1..23`, `stock_out_guild&selection=0&pos=1..6` and
    `bank_guild`.
  - Text only, the form production reads (`body` text); the HTML is not kept, since its support
    link carries a per-session token.
  - Every player name is replaced by an invented one, one name per player across all pages
    (open-questions.md, 2026-12-07).
    - Why: the repository is public, and the pages name each row's owner and maker.
  - Items, quantities, values, the guild bank's balance and the game's clock stay as served.
  - Each page ends without a final newline, as the rendered text does.
- `src/test/resources/gameStock/stock-facts.tsv` is that read as data, one line per row of the game:
  `kind place item quality variant quantity category source read`.
  - A `stock` line's `place` is `Stadtlager` or `Gildenlager`; quality and variant are empty where
    the row has none.
  - `category` is the kind a good names (`Rohstoff`, `Handwerksmaterial`, `Edelstein`, `Bauplan`,
    `Bauteil`), empty for every other row.
  - The one `balance` line holds the Gildenkasse's gold.
  - No owner and no access mark is kept.
  - One key of place, item, quality and variant can stand on several lines; a summed holding is
    the sum of those lines.
  - It was derived from the HTML of the same read, not from the committed text, so a reader of the
    text has an expectation made apart from it.
  - Its 574 `stock` lines match the pages' totals, `(Gesamt: 460)` and `(Gesamt: 114)`.
- `RecordedStockPagesTest` reads the pages of each storage with `StockPageReader` and holds the
  holdings it returns to the facts, summed per place, item, quality, variant and category.
  - The pages reach the reader as text, as the nightly stock reading hands them in.
  - The facts name no category; the test holds the row counts of the menu per category
    (`domain-model.md`, "The guild's stock in the game") in the order of the rows and gives each
    row of the facts its category by position, and a second case holds the first and the last item
    of each category to the recorded pages.
- `SeleniumStockPageSourceTest` serves the same pages per URL from a `RecordingWebDriver`
  (`RecordedStockPages`), so the pages asked for are held to the pages of the read.
- A storage that holds nothing is unrecorded: the tests serve it as a page with `(Gesamt: 0)`
  (the assumption); a real empty storage whose page carries no paging line fails the reading and
  names the storage.
- **Re-reading the stock** names every page: the check auto-pages only `stock_out&selection=<n>`.
  - `stock_out_town` and `stock_out_guild` take `&selection=0&pos=<p>` per page, up to
    `ceil(N / 20)` for the first page's `(Gesamt: N)`.
  - The guild bank is `bank_guild`.

### The recorded signed-out page

- `src/test/resources/gameSignedOut/2026-12-11/page-bank-guild.txt` holds the rendered text of the
  page the game answers a browser that is not signed in, recorded on 2026-12-11.
  - What was asked: a fresh browser through the project's driver, no sign-in, was sent to
    `<game URL>/zyrthania?page=bank_guild`.
  - What the game delivered: its login page, at `https://evergore.de/login`, titled
    `Login | Evergore`.
  - `page=stock_out_guild&selection=0&pos=1` and `page=stock_out_town&selection=0&pos=1` land on the
    same address with the same text, so one page stands for all three.
  - The first line is the address the browser landed on, then a blank line, then the body text; the
    file ends without a final newline, as the rendered text does.
  - The page names no player.
- `SeleniumGameSessionTest`, `SeleniumStockPageSourceTest` and `SeleniumPageSourceTest` read it
  through `RecordingWebDriver` (`RecordedSignedOutPage`): the driver answers the guild bank page
  with a redirect to the recorded address and serves the recorded text there.
- **Not recorded:** the page the game answers a session whose login the game itself ended while
  the browser was held. It is assumed to answer like the never-signed-in browser above; no text is
  invented for it.
- **Assumed, not recorded:** that a login page with a query string, a fragment or a deeper path
  (`/login?redirect=bank_guild`, `/login#x`, `/login/x`) also stands for a signed-out session; the
  tests use made-up addresses of those shapes, over the recorded text.
- Only the landed address decides: `usable()` never reads the body text, which the driver serves
  for fidelity to the recording. `RecordedSignedOutPageTest` pins the reader of the file (the
  address and the start of the text).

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
- **The tests' HTTP clients stop waiting for a server that hangs**, a recorded wall-clock exception
  for this class of waits (decision 2027-01-01):
  - `TestClient` after 60 s;
  - `RawHttpClient` and `ServiceRequests` after 30 s;
  - each bound is a hang guard and never decides a pass (handbook §6).
- **What the one JVM must not hold: closed contexts.** The suite starts a context per scenario and
  per boot test, about 840 in one `./verify all`, on Gradle's default `-Xmx512m`. Measured
  2026-12-06 on the agent seat (8 cores, 31 GiB) at 99338e46, with the JDK's own `jcmd
  GC.class_histogram` after a full GC every 15 s, JFR's old-object samples with GC-root paths and
  a heap dump: the live set grew from 12 MB to 334 MB in a passing run of 7 min, and at its end
  842 `DefaultApplicationContext` were still live beside 9 `NettyHttpServer`. Two paths held them:
  - Micronaut 4.10.9 kept a bean's executable methods in a static field of its generated
    definition, shared by every context of the JVM, and on each context start wrapped the
    annotation metadata of a method with a property expression (`HealthResultFilter.doFilter`,
    the health `monitor()`) around the previous wrapper, each holding its context's environment:
    one chain through every context ever started, ~0.25 MB per context. Micronaut 5.2 gives each
    bean definition its own copy of such methods, so no test bean releases them.
  - `EvergoreDataCollectorJob` waited out its initial delay inside the scheduled method, and the
    boot tests keep that delay beyond the suite. At the measurement a close only cancelled later
    runs, so each such context left one thread asleep for good (46 to 68 threads). The scheduler
    now holds the first run for the delay ([build-run-deploy.md](build-run-deploy.md), "Scheduled
    job"), so no thread waits during it, the close cancels the pending run, and no test bean is
    needed for this path.
    - A wait inside the job, ended by its `@PreDestroy`, still left a thread now and then: a job
      that the scheduled thread created while `close()` ran missed the destroy pass, and its wait
      held the closed context (author answer 16a, 2026-12-12).
  - With both paths released the live set stays flat: measured on 2026-12-31 on Micronaut 5.2.11,
    121 to 144 MB from minute 3 on with at most 16 contexts live at once, and 121 MB at the end
    with none left. The peaks above it are transient: the ArchUnit import early in the run (~200
    MB, freed after) and the Argon2 hashes of the "as deployed" contexts (64 MiB each, up to four
    scenarios at once). The heap stays at the default. `ClosedContextReleaseTest` starts and
    closes five contexts and allows at most one still reachable; it collects for up to 20 s, a
    wait on the wall clock by author decision 2026-12-07, since a closed server's Netty event
    loops hold it and its context through their quiet period, which ends after the close returns.
    It pins the initial delay in the scheduler: with a job that sleeps the delay out inside its
    scheduled method, as before the strand, five of five stay reachable.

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
- **A test the author excepted to wait on real time says so in its entry** (its row in the two
  inventory docs, or its case in the list under "Inventory" in this file): "waits on the wall clock,
  by author decision", with the reason.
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
