# 04: Architecture

- Stack: Java · Micronaut (Netty) · ORMLite + SQLite · Selenium · OpenAPI/Swagger; exact versions in
  [`build.gradle.kts`](../../build.gradle.kts), the single source of truth (not duplicated here).
- Root package `dev.schoenberg.evergore.protocolParser` (`…` below).

## Data-flow (the one use case that matters)

```
@Scheduled (24h)  EvergoreDataCollectorJob  ▶  Collections.runDaily()  ▶  GuildCollection.run(CollectionRecorder)   (the steps below)
                                               (Collections keeps the collection at its start in CollectionHistory; each step
                                                below records its outcome and its moment in the CollectionRecorder)
        │
        ▼
   GameSessionHolder.open()   (one signed-in browser from the GameSessions port, SeleniumGameSessions; a
        │                      failed sign-in is logged and leaves no session: the protocols are then not read and
        │                      only the stock reading signs in on its own)
        ▼
   EvergoreDataExtractor.loadData()
        │  1. PageSource.load(the holder's current session) (port) → SeleniumPageSource (Selenium adapter)  ──Selenium──▶  evergore.de (reads through the session handed in, signs in nowhere; paginate bank + Lager protocols)
        │  2. EntityParser.parse → EntryFactory   (raw text ▶ domain Entry list, regex, dedup)
        │  3. map Entry ▶ BankEntry / StorageEntry
        │  4. dedup over the whole scraped window: fetch repo.getAllSince(min scraped timestamp) and
        │     ingest only the surplus over those stored rows (occurrence-counting, so two legitimate
        │     identical same-minute rows both survive); heals a still-visible row an earlier, buggy
        │     scrape failed to store, regardless of how old it is relative to the stored max; these
        │     reads, and that of the newest stored storage movement, all come before the first write
        │  5. one unit of the AtomicWrite port (→ SqliteAtomicWrite, one transaction) holds every write
        │     of the run, in this order: the bank batch via BankRepository, the legacy boundary, the
        │     storage batch via StorageRepository, then the movements of ShownBlueprintMovements
        │     replaced with the " (Plan)" movements this read found (all of them, stored before or not)
        │  6. a failure inside the unit stores none of it: both ledgers and the shown movements stay as
        │     the last successful run left them, and so does a read that fails before the unit
        │  7. it returns the rows it added to each ledger (MovementsAdded: a row is a movement, whatever
        │     its quantity); a failure after the parse, the reads of the stored rows included, is thrown
        │     as ProtocolsNotStored with its cause, one up to and including the parse as it is
        ▼
   (scrape success ▶ LastRunStatus.recordSuccessfulScrape(...); scrape failure ▶ recordScrapeFailure(...),
    logged with its cause (that of a ProtocolsNotStored, not the wrapper), not rethrown, so the
    recompute below runs regardless; the outcome STORED with the movements added, NOT_READ or
    NOT_STORED goes to CollectionRecorder.protocols with the moment LastRunStatus is dated with)
        ▼
   EvergoreDataEvaluator.evaluateData()
        │  per avatar, full recompute from ALL stored entries (no cutoff): sum bank + value storage
        │  (TransferType visitor + EvergoreItem); overwrites MetaInformationRepository
        │  a failing avatar is caught, named and skipped; last_updated_at stamped on every completed run
        ▼
   LastRunStatus.recordSuccessfulRecompute(when, EvaluationResult)  (one atomic snapshot)
   (recompute failure ▶ recordRecomputeFailure(...), rethrown)   (monitoring seam)
   (SUCCEEDED or FAILED goes to CollectionRecorder.recompute with that moment)
        ▼
   CreateAccounts.forEveryKnownAvatar()   (an account for every avatar the stored ledgers name that has
                                           none; a failure is logged and changes nothing above)
        ▼
   GuildStockReading.run()   (runs whatever became of the steps above, also when the recompute failed:
        │                     the Stadtlager, the Gildenlager and the Gildenkasse through the held session, kept as
        │                     one StockReading in StockReadings with the moment the reading started; a failure keeps
        │                     nothing, is logged with the part it failed at, is dated in LastRunStatus
        │                     (recordStockReadingFailure) and never leaves the step; it answers READ or
        │                     NOT_READ with the moment it ended, the moment of the failure's date too)
        ▼
   CollectionRecorder.stock(...) then .end(...)   (the end, right after the stock reading and before the session
        │                     closes, also when the recompute failed; no end where a step has no outcome, as after
        │                     an Error)
        ▼
   GameSessionHolder.close()   (in a finally, so also after a failed recompute)
        ▼
   PostCollectionHook   (no-op in prod; test seam, runs only after a successful recompute)

Independent read path:  HTTP ▶ filters (audit log, login reading, rate limit, unreadable-request answer, access, login body limit) ▶ AvatarSummariesController /
                        AvatarEntriesController ▶ read MetaInformation / repositories
                        ▶ wire records ▶ JSON

Monitoring read path:   GET /health  (open without a login; the details for the admin role) ▶ Micronaut management
                        ▶ LastRunHealthIndicator ▶ a verdict on the latest recompute + the lastRun
                        details, both read from LastRunStatus (UNKNOWN until a recompute ran since the
                        start, with the dates it holds from the kept collections)

Admin read path:        GET /api/v1/admin/status  (behind a login) ▶ AdminStatusController
                        ▶ lastUpdated read from AvatarContributions/MetaInformationRepository
                        (persisted) + the last run's facts read from LastRunStatus (in-memory, the
                        source /health reads); it serves the facts, /health keeps the verdict;
                        the newest 14 collections come from the use case LastCollections over the
                        CollectionHistory port (persisted), the row whose start is the running start the
                        answer carries is "running", and so is a row without an end whose start
                        Collections.runningSince() names when it is read again after the history

Password write path:    POST /api/v1/password  (behind a login) ▶ PasswordController ▶ ChangePassword
                        ▶ PasswordCheck (the current password) ▶ PasswordRule ▶ the new hash, state
                        CHOSEN, through AccountRepository inside LoginGenerations.bumpWhileAt, which
                        ends the account's other logins ▶ SignedLogins issues a fresh login for this browser with the
                        expiry of the one it replaces; one of the write paths to the account table
                        (with CreateAccounts, LoginStart, ChooseNewPassword, ChangeRole and ResetPassword)
```

- Each endpoint's verdict and fields: [http-api.md](http-api.md), "HTTP endpoints".

## Layers & responsibilities (condensed)

- **Entry/lifecycle:** `Application` (boots Micronaut) · `ApplicationFactory` (`@Factory` composition
  root: builds the one `SqliteDatabase` and the un-annotated repositories on it, the framework-free
  `application` use-cases, `FileLoader`, no-op hooks) · `EvergoreDataCollectorJob` (`@Scheduled`,
  its first run held by the scheduler for the initial delay, asks `Collections`, the one owner of
  the collection that runs, to run the daily collection through `GuildCollection`).
  - `Collections` holds, in memory only, the start of the one running collection, truncated to
    milliseconds like the table holds it.
  - It keeps each collection it starts in `CollectionHistory` through a `CollectionRecorder` of its own:
    - the daily collection is kept after `beginDaily`;
    - a start by hand is kept before the hand-over to the background executor;
    - a read right after the answer to a start by hand already lists it;
    - the write happens outside the `synchronized` methods;
    - a skipped daily collection and a refused start write nothing;
    - a start by hand is freed by `abandonStart` where an `Error` stops its first write, or a
      `RuntimeException` or an `Error` its log line or its hand-over;
    - the failure is the error thrown, or that of the withdrawal where it fails with an `Error`;
    - a `RuntimeException` at its first write is logged, and the collection goes on;
    - one stopped at its log line or at its hand-over is withdrawn from the history before its start is freed;
      - Why: a row whose start runs no longer and that has no end reads as cut off;
    - a withdrawal that fails frees the start all the same and leaves the row.
  - A start by hand runs on a background executor of its own (`ApplicationFactory`: one daemon thread
    named `collection`, `CollectionThreads`, shut down when the service stops).
  - `Collection started by hand.` is logged before the hand-over to that executor.
  - A start by hand answers `StartOutcome`: `Started`; `AlreadyRunning` with the start of the run;
    `TooEarly` with the moment from which a start is accepted.
  - A start by hand is accepted an hour after the start of the last collection, daily or by hand,
    counted from the start also when that run failed.
  - A refused start or a skipped daily collection counts as no start.
  - The last start is forgotten at a restart.
  - A failed run by hand is logged as `Collection started by hand failed.` and ends the run.
  - `Collections.state()` gives the running start and the next start by hand in one reading, so a status never mixes the two.
  - A start by hand that the executor refuses is taken back:
    - nothing runs;
    - the start counts as none.
  - The refusal of the executor is logged as `Collection started by hand failed.`, as a failed run is.
  - That failure line follows the line `Collection started by hand.`.
  - The refusal of the executor is rethrown to the caller.
  - A daily collection that falls due while one runs is skipped with a log line and not made up.
  - The schema belongs to Flyway: `SqliteDatabase.open` runs the versioned migrations in
    `src/main/resources/db/migration` before it opens the connection source, so no caller can reach
    an unmigrated database.
- **Application use-cases (framework-free):** `application/{EvergoreDataExtractor,EvergoreDataEvaluator}`
  (collect + evaluate coordinators) · `application/GuildStockReading` (the stock reading of every
  collection, above) · `application/GameSessionHolder` (opens the one game session of a collection
  through `dataExtraction/GameSessions`, and closes it; `EvergoreDataExtractor` and `GuildStockReading` hand its session to their page sources) · `application/CollectionRecorder` (one per collection: holds its `KeptCollection`, each step end replaces it and
  calls `CollectionHistory.keep`; every call to the history is guarded, a `RuntimeException` is logged as an error and
  goes no further, so a list that cannot be saved fails no collection and no date in `LastRunStatus`) · `application/LastRunStatus` (monitoring seam: what the
  last run reached, see the pipeline above; it starts with the five run dates the port `CollectionHistory.runDates()` answers over all
  kept collections, read once when the service builds the bean (`LastRunStatus.startedFrom`: a read that fails is logged and the status starts without dates), and a flag that no recompute was attempted since the start, which alone keeps
  `/health` UNKNOWN; its findings start empty) · `application/CreateAccounts` (the account step of the
  pipeline) · `application/{LogIn,ChooseNewPassword,AdminKey}` (a login by name and password, its
  second step after a reset, and the console's admin key, below). Plain objects, wired in `ApplicationFactory`.
- **Extraction pipeline:** `helper/selenium/{Browser,Driver,FileLoader,InstalledGeckoDriver,BrowserProcess}` ·
  `dataExtraction/website/SeleniumPageSource` (Selenium adapter: pagination; reads through the session
  handed to `load` and never closes it, signs in nowhere, and fails the scrape where none is handed in
  or the one handed in is unusable; implements `PageSource`) ·
  `dataExtraction/website/SeleniumGameSessions` (the one place that starts a browser and signs in,
  login, cookie banner; implements `GameSessions`; a failure is a `GameSessionFailed` carrying the
  quoted reason) · `PageContents` (DTO) · `parser/{EntityParser,EntryFactory,ItemLine}` (text ▶
  `Entry`, regex from `Constants`; `ApplicationFactory` builds the `EntityParser` around the `Logger`
  bean and injects it into the extractor) ·
  `dataExtraction/website/SeleniumGameSession` (a signed-in browser, implements `GameSession`; its
  `usable()` below) ·
  `parser/{StockPageReader,StockPaging}` (the stock pages ▶ `StockHolding`) ·
  `parser/GildenkassePageReader` (the guild bank page ▶ gold). Coordinator `EvergoreDataExtractor` (delta filter) lives in
  `application`.
  - `dataExtraction/website/SeleniumGameSession`, the held browser, `usable()`:
    - asks the game for its `bank_guild` page and is true while the game answers it with that page, not with its login page;
    - the login page is the game's `/login` address, alone or followed by `?`, `#` or `/`: the answer takes it without waiting out the timeout, and any other address is waited out (a minute) and reads unusable;
    - the ask navigates the held browser and costs one `bank_guild` request;
    - it never meets another reader of the held session: `Collections` lets one collection run at a time, by the running state `beginDaily` and `beginByHand` take under its monitor and `end` clears, and `GuildCollection.run` reads the protocols and then the stock one after the other on its thread.
  - `SeleniumGameSession.close()` fails where the browser's process still runs after the quit (`BrowserProcess`), and its callers log that failure.
    - Why: the `quit()` of Selenium 4.52.0 returns without a failure when the browser or its driver hangs, and leaves the browser running.
    - A quit after the driver's process died fails and leaves the browser running too, and the two idle daemon threads of Selenium's `Driver Service Executor` for good (measured on 4.35.0 and 4.52.0); none of them holds the service's process at its end.
  - `dataExtraction/website/SeleniumStockPageSource`, the Selenium adapter of the stock reading:
    - implements `StockPageSource`: `StockPages`, the page texts of the Stadtlager, the Gildenlager and the guild bank, page by page through a `GameSession`;
    - reads through the session handed to it (`GuildStockReading` hands in the one the `GameSessionHolder` holds);
    - signs in on its own through `GameSessions` where none is handed in or the one handed in is unusable;
    - quits only the browser it started itself;
    - a failure is a `StockReadFailure` naming the part it could not get.
- **Persistence:** the adapters implementing the businessLogic and application ports, all built on
  one database:
  - `database/SqliteDatabase`, one per context, opens the file once and hands out pooled
    connections:
    - none to a second thread while one holds it;
    - a transaction keeps its own connection until it ends, so a read on another thread cannot land
      inside it;
    - a transaction runs on one connection with its own `BEGIN`, `COMMIT` and `ROLLBACK`, each
      through a statement that is closed once it ran;
      - why: ORMLite's `executeStatement` never closes the one it creates, so each transaction left
        two statements on its pooled connection until the pool retired it;
    - any failure inside it, a commit SQLite refuses or an `Error` included, rolls it back before
      the connection goes back to the pool, unless the rollback itself fails;
      - why: sqlite-jdbc's `setAutoCommit(true)` marks the connection as autocommitting before its
        `commit`, so after a refused commit the pool's rollback-on-release never fires;
      - a connection whose rollback fails, with whatever it throws, is closed, so the pool drops it ("dropping already closed
        connection") and the open transaction, with its write lock, ends with it;
        - why: returned as it was, it would fail every later transaction on it, and the same
          autocommit report keeps the pool from rolling it back on release;
    - the caller sees that failure, with a failed rollback attached to it, not one from the
      rollback;
    - a transaction inside another one fails, since SQLite starts no transaction within a
      transaction;
    - `inOneTransaction` runs the writes handed to it as one transaction, and each `inTransaction`
      call inside them joins it instead of starting one:
      - a flag of the thread marks the join while those writes run, and is set back to what it was
        when they end, on success and on failure;
      - a unit inside another one joins the outer one, which stays joinable after it;
      - outside such a unit a transaction inside another one still fails;
    - the context closes the database when it stops.
  - **Lock waits:**
    - reads and write-first statements wait up to **10 s**
      (`Configuration.getDatabaseBusyTimeout()`) on another connection's lock before they
      fail with `SQLITE_BUSY`;
      - why: a read outlasts an unusually long write instead of answering 500 (sqlite-jdbc's
        implicit bound is 3 s);
    - a commit also waits up to 10 s for an outside reader to finish;
    - a transaction takes the write lock when it begins (`BEGIN IMMEDIATE`), so under another
      writer's lock it waits up to the same bound before its work starts;
      - why: a deferred transaction that reads before it writes, such as the recompute's batch,
        fails at once there (SQLite answers `SQLITE_BUSY` without waiting);
    - only writes open a transaction;
    - every writer in-process takes this one lock, the scheduled job and the login among them:
      - the login writes the last login (none when a reset or a change overtook its check), and
        after a reset or a change the new password's hash, each in one short transaction of its
        own, every hash and check done before it begins;
      - while the job's recompute batch or the ledger writes of its run hold the write lock, that
        transaction waits up to the 10 s bound and the login's answer waits with it;
      - a batch longer than the bound fails the login with a 500, and the member tries again;
      - a password change holds the in-memory lock of its own account while that transaction
        runs, so a second change of the same account waits behind it, wait included;
      - no other account's change and no read of a generation waits on that lock;
      - the job's own transactions likewise wait behind a login's, which lasts one update.
    - a collection's ledger writes take the write lock once per run, in the one transaction of
      step 5 of the data flow above:
      - so, at both sizes measured, the lock is held for less time per run in total, and longer at
        a stretch, than by the same writes in four transactions of their own;
        - four transactions hold only on a first run: after it the legacy boundary writes
          nothing, so the steady state is three;
      - measured 2026-12-11 at version 0.5.1 on a fresh file, no other connection contending, the
        median of 30 runs on 8 cores at a load of about 5:
        - 300 bank and 300 storage rows: four transactions hold the lock 38.7 ms in total and
          15.8 ms at the longest, the one transaction 25.0 ms;
        - 5 and 5 rows: 19.8 ms in total and 5.6 ms at the longest, against 6.8 ms;
      - both lie far below the 10 s bound that a login's transaction waits up to.
      - One machine, one probe run: orders of magnitude, not guarantees.
        - The file was fresh and empty, so its indexes were shallower than production's.
        - It ran on a dev host, not on the deploy host's disk.
        - No batch was larger than 300 and 300 rows, as a first run or a run after a long
          outage may be.
  - `database/SqliteAtomicWrite` implements the port `application/AtomicWrite` (`run`) through
    `SqliteDatabase.inOneTransaction`, so the writes handed to it, across repositories, commit
    together or not at all.
  - `database/LedgerDatabaseRepository` is the one ledger base:
    - the seven ledger operations live here once, over the `LedgerDatabaseEntry` row (the columns
      both ledger rows share);
    - so does the transfer-type conversion through `TransferTypeDatabaseConverter` (enum ⇄ German DB
      strings "Einlagerung"/"Entnahme");
    - `database/{bank,storage}/*` add only their row and the mapping between that row and its entry
      record;
    - the avatar of each lookup is bound as ORMLite's `SelectArg` (author decision 2026-12-06).
  - **A ledger write is one batch:**
    - `add` converts the whole list first, so an entry that cannot be converted stores nothing;
    - it then writes the list in one `SqliteDatabase` transaction with one commit;
      - why: on the pool ORMLite's `create(Collection)` commits every row (300 rows: 43 s against
        210 ms);
    - an empty list opens no transaction, so a ledger write with nothing new needs no write lock;
    - a batch that fails stores none of its rows, whether a constraint refuses one, its commit is
      refused or SQLite rolls it back itself;
    - a row a constraint refuses fails its whole batch every run until it leaves the game's 30-day
      window;
    - rows of that batch older than it that leave the window meanwhile are lost.
  - **A ledger page is read in a total order** (decision 2026-10-05):
    - the chosen column in the chosen direction, then the instant newest first, then the row `id`
      ascending;
      - why: a page boundary inside a run of ties neither repeats a row nor drops one;
    - the instant is left out when the time is the chosen column;
    - the `id` is a random UUID, so rows that tie on everything before it stand in a stable but
      arbitrary order;
    - the port names the column by a key per ledger (`BankSortKey`, `StorageSortKey`);
    - each ledger maps its keys to its own column constants (`columnOf`);
      - why: no column name from a request reaches the SQL;
    - the avatar, the same on every row of one avatar's ledger, sorts without the collation below.
  - **The item name sorts `COLLATE GERMAN_ORDER`,** so "Äpfel" sorts before "Zwiebel" rather than
    after it as SQLite's byte order would put it:
    - `GermanOrderConnectionSource` registers the collation on every connection the pool opens;
    - each registration compares with a collator of its own (`GermanOrder.ownCollator()`), the
      rules `GermanOrder` sorts by;
      - why: a `Collator` compares under a lock, so a shared one serializes concurrent sorts;
        - a synthetic probe, 16 sorts of 13,739 rows on 8 threads: 5.9 to 8.9 s shared, 0.55 s
          with one per connection;
    - the source subclasses ORMLite's pool because `makeConnection` is the only per-connection hook
      it offers;
    - it overrides `close()` to declare `SQLException`;
      - why: ORMLite's `close() throws Exception` raises `-Xlint:try` on every subclass, and the
        warning is fixed rather than suppressed (decision 2026-10-06);
    - ORMLite 6.1's `close()` throws only `SQLException`;
    - any other checked exception a later version throws is wrapped in one;
    - a connection whose registration fails is closed before the failure propagates, so the pool
      never loses an open connection to it;
    - the source keeps no record of the collations it registers;
      - why: a collation holds its connection, and any record would hold every connection the pool
        ever opened;
    - a test records them through the registration it hands the source instead.
  - `database/metaInformation/*`, the meta store:
    - it holds six sums per avatar, each under a key `<sum>_<avatar>` (`MetaInformationKey`):
      - `bank_placement` and `bank_withdrawal` in whole gold;
      - `storage_placement`, `storage_withdrawal`, `storage_donation` and `storage_craft_subsidy` in
        thousandths of a gold (migration `V16`; author answers 2026-12-22);
      - why two units: the bank moves whole gold alone, so its sums are exact as they are;
    - it holds the number of each avatar's hunt days beside them, under `hunt_days_<avatar>`
      ([domain-model.md](domain-model.md), "How the metrics are computed");
      - an avatar no recompute has reached since the count exists has no such row;
        - sums stored before it stand without it;
    - a stored sum that is no whole number fails the read instead of being served;
    - a recompute's batch is written in one `SqliteDatabase` transaction;
    - the first read of the release that keeps a blueprint's ` (Plan)` adds a row
      `legacy_movements_until`, the newest movement instant already stored when that read starts
      (the epoch where none was), through `ShownBlueprintMovementDatabaseRepository`, and no later
      read changes it; the row is only added, no migration touches an existing table for it, and
      `BlueprintTwins` pairs only rows of movements at or before it;
    - the key of each lookup, built from a scraped avatar's name, is bound as ORMLite's
      `SelectArg` (author decision 2026-12-07).
  - `database/account/*` implements the port `application/AccountRepository` over the `account`
    table (migration `V5`), one row per avatar the ledgers name:
    - columns: `id`, `avatar` (as the ledgers write it), `name_key` (the folded login name,
      unique), `password_hash`, `password_state` (`ISSUED` or `CHOSEN`), `role` (`MEMBER`,
      `TRADER` or `ADMIN`, default `MEMBER`; `V9` added `TRADER`) and `last_login_epoch_millis`;
    - the port holds what the login needs: find by name key, add if absent, replace the password
      with its state, record the last login;
    - every write is one `SqliteDatabase` transaction, a read stays on the pooled connection;
    - the rule for every repository: every value a repository puts into SQL is bound as ORMLite's
      `SelectArg`, so a name with a NUL character or a single quote is a value and never cuts the
      statement (author decision 2026-12-06); here that is the name key of each lookup and each
      update and the new values included;
    - `last_login_epoch_millis` is the one nullable column (handbook §3, strict data): the entity
      holds it as a `Long` and the repository answers an `Optional<Instant>`, so a missing login
      never reads as the epoch;
    - instants are UTC epoch milliseconds, as the ledgers' instant column.
  - `database/usage/*` implements the port `application/UsageRecordRepository` over the
    `usage_record` table (migration `V6`, rebuilt by `V10` for the kind `VIEW_STOCK` and by `V12`
    for the kind `VIEW_THRESHOLDS`):
    - columns: `id` (the table's `INTEGER PRIMARY KEY`, so each record gets the next one),
      `account_key`, `at_epoch_millis` (UTC epoch milliseconds), `what` (one of the
      seventeen kinds of `businessLogic/usage/UsageKind`, held by a `CHECK`) and `detail`;
    - `detail` is the one nullable column: the record holds it as an `Optional<String>`;
    - the account key the repository counts the answers to the notice for is bound as ORMLite's
      `SelectArg` (author decision 2026-12-06);
    - the port takes a batch of records, written in one `SqliteDatabase` transaction: a record the
      table refuses stores none of its batch;
    - the same adapter implements the read port `application/UsageRecordReader`, which the writer
      never needs:
      - the count of each account's records of each kind from a moment on, grouped in SQL;
      - each account's days of use in a zone, every kind but the notice understood
        (`UsageKind.uses()`) making a day: SQL has no zone rules, so the query reads the distinct
        quarters of an hour each account used, and Java names their days in the zone;
      - every zone offset in use today, and every change of one, falls on a quarter of an hour,
        so a quarter lies in one day, and the rows grow with the time, not with the use;
      - over all the time, each account's latest use, of the same kinds, and the moment of the
        first record of any kind.
  - `database/storage/ShownBlueprintMovementDatabaseRepository` implements the port
    `application/ShownBlueprintMovements` over the `shown_blueprint_movement` table (migration
    `V7`): the `" (Plan)"` storage movements the last successful read of the protocols found:
    - columns: `id`, `at_epoch_millis`, `avatar`, `quantity`, `item`, `quality` and `type`, the
      German word the ledgers store, held by a `CHECK`; every column but `id` is `NOT NULL`;
    - `replaceWith` empties the table and writes the new movements in one `SqliteDatabase`
      transaction, so a refused movement leaves the movements of the read before;
    - it puts no value into a statement's text: each value is an argument of the insert;
    - it keeps the legacy boundary through the `MetaInformationRepository` it is given, which
      `ApplicationFactory` builds as an instance of its own over the same database, not the
      context's bean, so the boundary stays out of what wraps the guild's figures.
  - `database/stock/StockReadingDatabaseRepository` implements the port `application/StockReadings`
    (`keep`, `newest`, `at`, `moments`, `courseOf`) over the tables `stock_reading` and `stock_holding`
    (migrations `V8` and `V14`), which hold the nightly readings of the guild's stock:
    - `keep` writes a reading and its holdings in one `SqliteDatabase` transaction, so a refused
      holding keeps nothing of its reading;
    - `courseOf` reads an item's quantity in each storage for every reading with two left joins on
      the unique key of `stock_holding`, newest first, so the cost grows with the readings, not with
      all holdings; a reading without the item counts 0 in both storages, an item no kept reading
      holds is no course, and a quality of -1 or an empty variant matches nothing
      (`ItemKeyColumns.standsForAbsent`);
    - `newest` and `moments` order by the reading's moment, newest first; `at` finds the reading
      that started at exactly that millisecond;
    - a holding comes back in the order it was kept in, with no quality (stored as `-1`) apart from
      quality `0`;
    - it puts no value into a statement's text: each value is an argument of the statement;
    - `stock_reading`: `id`, the instant the reading started in `read_at_epoch_millis`, unique, and
      `gildenkasse_gold`, not below 0;
    - `stock_holding`: `id`, `reading_id`, `storage` (`STADTLAGER` or `GILDENLAGER`), `item`, `quality`,
      `variant`, `quantity`, above 0, and `category`, the game's heading the item stands under;
      - a holding with no quality is stored with quality `-1`, and quality `0` is a quality of its own;
      - one with no variant is stored with the variant `''`;
      - one whose category is unknown is stored with the category `NULL`, as one kept before the
        readings held categories or one of a storage whose categories did not fit its rows;
      - one the game counts under no category is stored with the category `''`;
      - an unknown category and none are read back apart;
      - one reading holds an item of a storage at a quality and variant once;
    - `reading_id` names the `id` of the holding's reading and carries no foreign key, which SQLite
      does not enforce while foreign keys are off: `keep` alone keeps a holding with its reading;
    - every column but `id` and `category` is `NOT NULL`.
  - `database/stock/RestockThresholdDatabaseRepository` implements the port
    `application/RestockThresholds` (`all`, `set`, `remove`) over the table `restock_threshold`
    (migration `V11`), which holds the guild's restock thresholds:
    - a threshold belongs to an item with its quality and its variant and to no storage;
    - quality and variant are encoded as `stock_holding` encodes them (the shared
      `ItemKeyColumns`): no quality is stored as `-1`, quality `0` is a quality of its own, no
      variant as `''`;
    - columns: `id`, `item`, `quality`, `variant` and `threshold`;
    - `threshold` is a whole number from 1 to 1,000,000, held by a `CHECK`;
    - an item, quality and variant hold one threshold, held by a `UNIQUE`;
    - every column but `id` is `NOT NULL`;
    - `set` changes the row of the item or creates it;
    - `remove` deletes the row, and no row is no error;
    - `set` and `remove` each run in one `SqliteDatabase` transaction;
    - `all` answers every threshold in the order it was first set in;
    - the domain record `businessLogic/stock/RestockThreshold` refuses a threshold outside 1 to
      1,000,000 with an `IllegalArgumentException`;
    - its item is the record `StockItem` (name, quality, variant).
  - `database/stock/StockPageChoiceDatabaseRepository` implements the port
    `application/StockPageChoices` (`all`, `choose`) over the table `stock_page_choice` (migration
    `V15`), which holds what someone chose for each item of the guild's stock:
    - a choice belongs to an item with its quality and its variant and to no storage, and is the
      record `businessLogic/stock/StockPageChoice` (item, whether the stock page shows it);
    - the columns are `id`, `item`, `quality`, `variant` and `shown`, `1` or `0` by a `CHECK`;
      quality and variant are encoded as the thresholds encode them (`ItemKeyColumns`), an item,
      quality and variant hold one choice by a `UNIQUE`, and every column but `id` is `NOT NULL`;
    - `choose` changes the row of the item or creates it, in one `SqliteDatabase` transaction;
      `all` answers every choice in the order it was first made in;
    - the table shares no row and no statement with `restock_threshold`: a threshold set or
      removed leaves the choice, and a choice leaves the threshold.
  - `database/collection/CollectionHistoryDatabaseRepository` implements the port
    `application/CollectionHistory` (`keep`, `withdraw`, `newest`, `runDates`) over the table `collection`
    (migration `V17`):
    - the row is the record `businessLogic/collection/KeptCollection`
      ([domain-model.md](domain-model.md), "Core concepts"): the start, the kind, and for
      each of the three steps (the protocols, the recompute, the stock reading) an outcome with the
      moment the step ended, the movements the protocols added to each ledger where they were stored,
      and the end;
    - it holds one row per collection the service started, daily or by hand;
    - the outcome and the moment of a step are `NULL` together until the step ended;
    - the counts are present exactly where the protocols were stored;
    - both are held by `CHECK`s;
    - the start is `UNIQUE`, in epoch milliseconds;
    - `keep` writes the whole record, inserting its row or replacing the row of the same start, in
      one `SqliteDatabase` transaction;
      - a write that failed is healed by the next one;
      - the write of the end has no next one, but a row whose three steps have an outcome reads as
        ended at the moment of its stock step (`KeptCollection.end()`), so it still reads as succeeded
        where it did;
      - not healed: where the write of the stock step and the write of the end both fail, the row
        lacks its stock step and has no end though the collection ran to its end;
      - such a row reads as cut off;
      - the alert on a silent collection (**F34**) shares that limit;
    - `withdraw` deletes the row of a start, and nothing else is ever deleted;
    - `newest` answers the collections newest start first, at most as many as asked for;
    - `runDates` answers the latest moment of a step with each of the five outcomes the run dates name, over every kept collection.
- **Business logic (framework-free):** ports `BankRepository` and `StorageRepository` (each the
  generic `base/LedgerRepository` over its entry record, declaring nothing of its own),
  `MetaInformationRepository` · records `BankEntry`, `StorageEntry`, `MetaInformation` ·
  `TransferType` + visitor · `MetaInformationKey` (typed: `InstantKey`/`LongKey`/
  `ExactGoldKey`) · `contribution/{Contribution,AvatarContribution,AvatarContributions}` (the four
  ledger sums, their net and the guild total, assembled per known avatar) ·
  `account/{PasswordRule,PasswordRefusal}` (what a chosen password must hold, judged in the NFC form
  of `account/NormalForm`, where a special character is a punctuation or symbol code point, and why
  a new one is refused: it breaks the rule, or it is the one it replaces) · `account/{Account,Role,PasswordState}`
  (an avatar's account: its password hash and state, its role, its last login) · `account/Login`
  (what a signed login says: the account name, role, generation, its `account/LoginSource`, id and
  its two instants) · `account/LoginName` (a typed name
  matches an avatar's regardless of capitals, folded with `Locale.ROOT`, so the JVM's default locale
  never changes the key; the matching rule: [http-api.md](http-api.md), "The login
  API") · `Constants`.
- **Last activity comes from the ledgers, not from the meta store** (decision 2026-09-02):
  - both ledger ports answer `latestTimestampPerAvatar()` with **one grouped query** per ledger
    (`MAX(timeStampEpochMillis) GROUP BY avatar`), so the overview materializes one row per avatar instead of
    one per ledger entry;
  - both ledgers carry an index on `(avatar, timeStampEpochMillis)` (migration `V13`), which serves this query
    as a covering index and the per-avatar page and count as an index search, so none of the three
    scans the table;
  - `contribution/ActivityLine` draws the overview's 30-day line from those two maps (the newest
    activity of any avatar, less 30 calendar days on the Berlin clock, `Constants.APP_ZONE`, so a
    change of summer time moves no one across the line) and answers per avatar whether it is active; the overview
    serves the answer as `active`;
  - the domain types are real instants, so both passes of the hour the clocks go back stay apart;
  - the ledger times stay out of the meta store;
  - a ledger row stores its time once, as `timeStampEpochMillis`, the instant in milliseconds since
    the epoch;
  - every read, the ingest window, the sort, the latest movement and the entry itself, takes that
    instant.
- **The service runs in any time zone:**
  - no code reads the JVM's default zone;
  - the meta store keeps the moment of the last run as an instant;
  - the game's own times are read in `Constants.APP_ZONE`.
- **Domain (framework-free):** `Entry`, `Item`, `EvergoreItem` (catalog + value math).
- **REST** (what each endpoint answers: [http-api.md](http-api.md), "HTTP
  endpoints"; the JSON contract: [frontend.md](frontend.md)):
  - `rest/controller/api/*` is the JSON API under `/api/v1`: `AvatarSummariesController`,
    `AvatarEntriesController`, `AdminStatusController`, `AdminUsageController`, `LoginController`,
    `StockController` (the newest stock reading, the one that started at an instant and the moments of
    the readings, from the port `application/StockReadings`, and the moment of the last failed
    reading, `/last-failure`, from `application/LastRunStatus`, which starts with the kept collections' date, behind any login; no stock
    is a `NoElementFound`, a bare 404, an instant that cannot be read, or lies beyond the range of milliseconds, a bare 400;
    each holding carries `shown`, judged by `businessLogic/stock/StockPageShowing` over the choices
    of the port `application/StockPageChoices`, and none is left out);
  - `ThresholdsController` serves `GET` and `PUT /api/v1/thresholds` and `PUT /api/v1/thresholds/shown`:
    - its use case is `application/ManageRestockThresholds`, over the ports `StockReadings`,
      `RestockThresholds` and `StockPageChoices`;
    - `GET` answers the items the page "Schwellen" offers with their thresholds and whether the
      stock page shows them, `PUT` sets or removes one threshold, `PUT /shown` keeps one choice;
    - the offer is the newest reading's items plus every item that holds a threshold, sorted by
      `businessLogic/stock/StockItemOrder`;
    - `shown` of an offered item is present for an item a storage of the newest reading holds (the
      choice for it, else the rule, and `true` where either storage's holding is shown) and empty
      for an item offered for its threshold alone, even where someone chose for it;
    - a choice is taken only for an item a storage of the newest reading holds, else `ChoiceOutcome`
      `NOT_IN_STOCK` (a 400 `item-not-in-stock`); it never reads or writes a threshold, and a
      threshold set or removed never reads or writes a choice;
    - it holds no authentication logic, the role check is the `AccessFilter`'s, which covers every
      path below `/api/v1/thresholds`;
  - `StockCourseController` serves `GET /api/v1/stock/course`, behind any login:
    - it reads the port `application/StockReadings` (`courseOf`) and holds no use case of its own;
    - it answers the course of one item, `businessLogic/stock/StockCourse`, with `recentFrom` that
      the course itself counts; no course is a `NoElementFound`, a bare 404, an `item` that is missing
      or empty or a `quality` that is no whole number a bare 400;
    - what `courseOf` reads and what it counts as no course is the adapter's, above;
  - `StockWarningsController` serves `GET /api/v1/stock/warnings`, behind any login:
    - its use case is `application/ReadRestockWarnings`, over the two ports `StockReadings` and `RestockThresholds`;
    - it answers the items of the newest reading whose quantity in both storages together lies
      under their threshold;
  - `AdminStatusController` keeps the operator's facts apart from the login-protected member-facing
    overview;
  - `rest/controller/api/wire/*` holds the published contract types plus `TransferTypeWireNames`;
  - `FaviconController` serves the favicon;
  - `LoginPageController` serves the login page's own bundle at `/login`;
  - `SpaHistoryFallbackController` serves the SPA shell for unknown navigation paths;
  - `SpaNavigations` tells whether a request is a navigation (a `GET` that wants HTML of a path
    `SpaNavigationPaths` gives the SPA), for this fallback, the access check's redirect and the
    page load;
  - the filter `RequestAuditLogFilter` writes one `info` line per request:
    - its form is `Client IP: <address> Agent: "<browser>"`;
    - the browser goes through `LogText.quoted`;
    - a request without a browser gives the bare word `null`;
  - the filter `RateLimitFilter` throttles: a request with a login in the pots of IPs and accounts
    `LoginPots` holds, any other request per IP in the buckets `AnonymousBuckets` holds;
  - the filter `UnreadableRequestFilter` answers the stand-in request of a head the server cannot
    read;
  - the filter `LoginReadingFilter` puts the valid login of the `epc_session` cookie on the request;
  - the filter `AccessFilter` lets a public path or a login through, the admin's paths
    (`/api/v1/admin`) to a login with the admin role only and the restock thresholds' paths
    (`/api/v1/thresholds`) to a login with the trader role or the admin role only;
  - the filter `LoginBodyLimitFilter` answers 413 to a body the paths of the login, of the
    password change and of the usage reports do not take (what it refuses:
    [http-api.md](http-api.md), "The login API");
  - the filter `PageLoadRecordingFilter`, the innermost, records a page load from the answer
    (below, "Recording the usage");
  - `ApplicationExceptionHandler` dispatches via the `TransferType`/exception visitors, no
    `instanceof`;
  - `BareErrorResponseProcessor` replaces Micronaut's `ErrorResponseProcessor`, so no error
    answer carries a body, whichever exception or framework check raised it (the answers:
    [http-api.md](http-api.md), "The login API"); a 5xx logs its cause at error
    on the server, a 400 logs a warning, and `UndecodableBodyHandler` answers a body its declared
    encoding does not decode with a quiet 400;
  - its mapped status picks the log severity, so an expected client error is one `info` line and
    only a server error logs its stack trace;
  - these three handlers write the request's path into their log lines through `LogText.quoted`.
- **Controllers run off the event loop** (author decisions 2026-10-16,
  [open-questions.md](../open-questions.md)): `micronaut.server.thread-selection: IO` hands every
  controller method to Micronaut's IO pool.
  - Why: a read that waits on an outside writer's lock, up to the 10 s `busy_timeout`, costs its
    own request, not every connection its event-loop thread serves.
  - The management endpoints such as `/health` run on that pool too.
  - The setting covers a new controller the moment it exists, with no annotation to remember.
  - The setting takes Micronaut's own filter methods to that pool too (Micronaut 5, its guide,
    "HTTP server thread selection now applies across more request stages"):
    - every answer passes its `CorsFilter`, so every answer waits for a free thread of the pool;
    - a request with an `Origin` header passes its preflight check before the service's filters,
      which then run on the pool;
    - the service's filters run on the event loop for every other request.
  - The handlers under `rest/netty/` run on the event loop.
  - Blocking work, such as a database read, therefore belongs in a controller or below it, never in
    a filter.
- **The IO pool is fixed** (`micronaut.executors.io.type: fixed`; author decision 2026-10-16,
  [open-questions.md](../open-questions.md)).
  - Why: an unbounded pool would let any client start a platform thread per request while an
    outside lock lasts.
  - Its size is Micronaut's default, twice the machine's cores.
  - Requests beyond the pool wait in its queue.
  - While an outside writer's lock holds as many reads as the pool has threads, every further
    answer waits until the lock lifts, `/health` and a filter's refusal included.
- **The IO pool's threads are platform threads, not the virtual threads of
  `TaskExecutors.BLOCKING`** (author decision 2026-10-16, [open-questions.md](../open-questions.md)).
  - Why: SQLite waits for a lock in native code, which pins a virtual thread's carrier.
- **The access scope is default-deny** (author decision 2026-08-04): every path needs a login except
  the ones configured under `evergore.security.public-paths`.
  - Why: a new controller is protected the moment it exists, with no list to remember.
  - An empty or missing configuration protects everything (fail closed).
  - `PublicPaths` matches the configured paths with Micronaut's `AntPathMatcher`, so `/assets/**`
    is one entry.
- **Every path-based decision runs on the canonicalized path** (`PathCanonicalizer`).
  - Why: a `..` segment cannot make a protected path look public, and a leading `//` cannot be
    read as an authority.
  - The access filter therefore stays mapped on `/**`: a narrower `@Filter` pattern is matched
    against the raw path and would never reach the canonicalizing code.
  - `PathCanonicalizer`, `PublicPaths` and `SpaNavigationPaths` are injected `@Singleton`s, not
    static utilities (handbook §1).
- **The audit log and the rate limit know no exception** (author decision 2026-08-14): both filters
  run for every path.
  - Why: the configured `public-paths` stay the one list of paths with a special status.
- **`LoginPots` owns the maps of IPs and accounts to their pot;** a `LoginPot` never leaves that
  class. `AnonymousBuckets` owns the per-IP map of `AnonymousBucket`s the same way.
  - How it bounds the map and why its decision cannot evict a client mid-block:
    [http-api.md](http-api.md), "HTTP endpoints".
- **A request's client address and scheme believe a forwarded header only from the named reverse
  proxy** (author decision 2026-12-05, [open-questions.md](../open-questions.md)):
  - `ConnectionAddress` answers the address the connection comes from;
  - `ReverseProxy` holds the proxy's address from `evergore.reverse-proxy.address`
    (`ReverseProxyConfiguration`), read once when `ReverseProxyFactory` builds it; unset or blank
    names no proxy;
  - a connection comes from the proxy only when its address equals the proxy's in canonical form
    (`NetworkAddressText`), so `2001:DB8::10` and `2001:db8:0:0:0:0:0:10` are one address;
  - `ClientIp` answers the connection's address in canonical form unless the connection comes
    from the proxy, so a member's address without a zone counts under one spelling whichever way
    they come;
  - from the proxy, `ClientIp` answers the last entry of all `X-Forwarded-For` lines
    (`LastHeaderEntry`), read strictly as one IP address;
  - from the proxy, an entry that is no IP address, or no `X-Forwarded-For` at all, counts at the
    proxy's address;
  - `ClientScheme` says a request came over HTTPS only when it comes from the proxy and the last
    `X-Forwarded-Proto` entry is `https`, in any capitals;
  - `Forwarded` and `X-Real-IP` are never read;
  - Why: whatever comes before the last entry, and any header from another sender, is the
    client's own word.
  - The rate limit and the request log take `ClientIp`, so behind the proxy each member is counted
    and logged at their own address.
  - `ClientIp`, the request log and the pots' "Blocked:" line keep the whole address (author
    decision 2026-12-11, [open-questions.md](../open-questions.md)); how the rate limit counts an
    IPv6 address: [build-run-deploy.md](build-run-deploy.md), "The rate limit".
  - The proxy check above compares whole addresses, not /64 networks, so a machine in the proxy's
    own IPv6 network is not believed (author decision 2026-12-11,
    [open-questions.md](../open-questions.md)).
  - The login cookie's `Secure` follows `ClientScheme` ([http-api.md](http-api.md),
    "The login API").
  - The setting, what the proxy sends and the limit of this trust:
    [build-run-deploy.md](build-run-deploy.md), "Runtime configuration & secrets".
- **Monitoring:** `monitoring/LastRunHealthIndicator` (adapter implementing `HealthIndicator`,
  exposed at `GET /health` via `micronaut-management`), fed by `application/LastRunStatus` (above);
  its verdict and details: [http-api.md](http-api.md), "HTTP endpoints".
- **Password hashing:** the port `application/PasswordHasher` (`hash`, `verify`) with the adapter
  `helper/security/Argon2idPasswordHasher` (Bouncy Castle):
  - a random 16-byte salt per hash from `SecureRandom`, a 32-byte hash;
  - the encoded form is `$argon2id$v=19$m=…,t=…,p=…$<salt>$<hash>`, so the parameters travel with
    the hash and a later change of `evergore.password-hash.*` still verifies the old ones;
  - the hashes are compared with `MessageDigest.isEqual`;
  - a value that is not in that form verifies nothing;
  - the password is brought to NFC (`businessLogic/account/NormalForm`) before it is hashed or
    verified, so a decomposed and a composed umlaut are one password;
  - a `Semaphore` of `evergore.password-hash.max-concurrent` permits (default 2) wraps each Argon2id
    run, which allocates about 64 MiB: a further check waits and is never refused.
- **Accounts for the members:** `application/CreateAccounts` gives every avatar `KnownAvatars` names
  an account that begins with a reset, on the job's own thread:
  - the password comes from the port `application/PasswordGenerator`
    (`helper/security/RandomPasswordGenerator`: 16 characters from `SecureRandom`, always passing
    `PasswordRule`);
  - only its hash is stored, with the state `ISSUED`;
  - the clear password goes nowhere: no one is shown it;
  - the first password to log in with comes from the admin's reset (`application/ResetPassword`);
  - an avatar that already has an account, whatever the capitals, is left as it is and gets no new
    password;
  - an avatar whose folded name is `admin` gets none, and the service logs
    `No account for the avatar "<Avatar>": the name admin logs in with the admin key.`;
  - an avatar whose hash or insert throws is logged with its name at error and the other avatars
    still get their accounts;
  - both lines write the name through `LogText.quoted`.
- **Signed logins:** the port `application/SignedLogins` (`issue(name, role, generation)` for an
  account, `issueForTheAdminKey(name)` for the admin key, `read(value)` answering an
  `Optional<Login>`) with the adapter `helper/security/JwtLogins` (Auth0 java-jwt):
  - the value is a JWT signed with HMAC-SHA256;
  - the key is 32 bytes `ApplicationFactory` draws from `SecureRandom` at every start;
  - a restart ends every login, because the key is gone;
  - the key is never configured and never logged;
  - the claims are the name (`sub`), `role`, `gen` (the generation), `src` (`ACCOUNT` or
    `ADMIN_KEY`, whether an account's password or the admin key made the login), a unique `jti`,
    and `iat` and `exp` from the injected `Clock`, with `exp` exactly 7 days after `iat` unless the
    caller names the expiry (`issue(name, role, generation, expiresAt)`, which a change of the
    password uses);
  - the admin key's login carries the name `admin`, the role `ADMIN` and the generation 0;
  - the verifier pins the algorithm and refuses a value signed with another key, with another
    algorithm or with none, one whose claims were altered, one at or after its `exp`, and anything
    that is no JWT, each as an empty answer rather than an exception;
  - the verifier does not check `iat` against the clock, so a step back of the clock logs no one
    out, and `exp` still bounds every login;
  - a value signed with the right key whose `role`, `src` or `gen` claim is of the wrong kind, or
    names no role or no source, is refused the same way: the read checks each claim, it catches no
    `NullPointerException`.
- **Logging in:** `application/LogIn` checks a name and a password, `application/ChooseNewPassword`
  takes the new password after a reset (what the endpoints answer and the order of their checks:
  [http-api.md](http-api.md), "The login API"):
  - both check the password through `application/PasswordCheck`, which looks the account up by the
    folded name key (`LoginName`) and runs exactly one Argon2id check;
  - an unknown name is checked against a hash of no password, drawn once at the start, so it costs
    the same check as a wrong password;
  - `application/LoginStart` issues a signed login with the account's name and role and the
    generation read from `application/LoginGenerations` before the check, an in-memory count per
    account that starts at 0;
  - `LogIn` and `ChooseNewPassword` read that generation before the password check and sign with
    it, so a login that a change of the password overtakes during its check carries the old
    generation and ends with that change;
  - `LoginStart` records the last login, with the `Clock`'s instant, only while the generation the
    check saw is still the account's, so a login that a reset or a change overtakes during its
    check leaves no last login;
  - the generation check and the last-login write are not atomic, so a reset landing between them,
    or during the reset's own write, can still leave a last login;
  - that last login opens nothing;
  - `LogIn` starts a login for a right chosen password; for a right issued password it starts none
    and asks for a new password;
  - `ChooseNewPassword` hashes the new password, replaces the hash with the state `CHOSEN` and
    starts a login;
  - the replacing is one update that holds only `WHERE` the state is still `ISSUED` and the
    stored hash is still the one the check read (`AccountRepository.replaceIssuedPassword`), so a
    reset that lands during the check, which stores a new issued hash, is never overwritten;
  - both ask `application/RestingAccounts` after the right password and before the rest:
    - it reads the newest movement of each ledger;
    - it puts the account's avatar to the same `ActivityLine` the overview splits its roster with;
    - an account whose member stands in the dormant table rests and gets no login, not even for
      its issued password;
    - a login made before the account came to rest stays valid until it ends;
  - every hash and password check runs before the transactions, never inside them;
  - a name that folds to `admin` is the admin key's (`application/AdminKey`), never an account's:
    - `LogIn` starts the key's login only for the exact key;
    - the key is compared with `MessageDigest.isEqual`;
    - the key's login records no last login;
    - `ChooseNewPassword` finds no account under that name and refuses.
- **Changing the password:** `application/ChangePassword` takes the login the request carries
  (what the endpoint answers and the order of its checks:
  [http-api.md](http-api.md), "The login API"):
  - the current password is checked through `PasswordCheck`;
  - the new one is hashed before the transactions;
  - `LoginGenerations.bumpWhileAt` replaces the hash and raises the account's generation as one
    step, only while the generation is still the login's;
  - a login another change ended meanwhile gets `LoginEnded` and changes nothing;
  - `SignedLogins` issues the fresh login for the browser that changed it, with the generation
    that step produced.
- **Changing a role:**
  - `application/ChangeRole` gives an account the role the login of the admin asked for;
  - a name without an account, the name `admin` among them, is refused (`NoAccount`);
  - a login that asks to set its own account to any role but admin, the member and the trader
    role alike, is refused (`OwnAdminRole`, `Login.isTheLoginOf`);
    - the admin key's login is no account's, so the key may always give the admin role again;
  - it runs `AccountRepository.replaceRole` through `LoginGenerations.bumpIf`;
    - every open login of that account ends once the role changed;
  - the role an account holds already changes nothing (`Unchanged`);
    - it ends no login;
    - it writes no log line.
  - a change writes one line, `Role of "<Avatar>" set to <member|trader|admin> by "<name of the login>".`,
    at info;
  - both names go through `LogText.quoted`, so a name never breaks the line, is never read as an
    escape and never turns the text around;
  - `LoginGenerations.bumpIf` runs a change and raises the account's generation only when that
    change happened;
    - the logins of that account end and the logins of another account stand;
  - `AccountRepository.replaceRole` stores the role of an account and reports whether it changed
    anything;
    - it writes only where the stored role differs (`WHERE`).
  - what the endpoint answers: [http-api.md](http-api.md), "HTTP endpoints".
- **Logging out:** `application/LogOut` keeps the `jti` of every login that logged out in memory
  until that login's own expiry and prunes the expired ones at each logout:
  - `application/ValidLogins` treats such a login as no login, so only that login ends: another
    login of the same account, on another browser, stays;
  - what `/api/v1/me` and `/api/v1/logout` answer: [http-api.md](http-api.md),
    "The login API".
- **The admin key:** `application/AdminKey` is drawn by `ApplicationFactory` from `SecureRandom`:
  - `helper/security/AdminKeyAnnouncement` writes it on the `StartupEvent` through `Logger`;
  - its format, the log line and its lifetime: [http-api.md](http-api.md), "The
    console admin key".
- **Writing the usage records:** `application/UsageRecordQueue` takes each record into a queue and
  returns, and a thread of its own, from the `ThreadFactory` it is started with, writes what waits
  through `UsageRecordRepository`:
  - each write takes the next record and those waiting behind it, up to the batch size of
    `UsageWriting`, in the order they came;
  - at most the capacity of `UsageWriting` records wait, held by a semaphore that taking a record
    never blocks on: a record over it is dropped and counted (`lostSinceStart`), so a request never
    waits on the queue;
  - a batch whose write fails is logged as an error with its count and counted as lost, and the
    thread writes on;
  - closing it queues an end mark and awaits the end of that thread, which writes every record
    queued before the mark, within the close bound of `UsageWriting`, through the `ThreadEnd` it
    was started with, so a test decides when the bound has passed without a clock;
  - once the bound has passed, the close returns, warns with the count of records not written, the
    batch in its write and those waiting, and counts them as lost;
  - `awaitWritten` queues a mark and returns once the thread has passed it, so every record queued
    before it is written (or counted as lost); the acceptance glue awaits it before the admin or the
    operator reads the figures, so no scenario hinges on how fast the thread writes;
  - once the thread has ended, at the close or by dying, it passes every mark still waiting, and
    `awaitWritten` returns at once: the close and the end of the thread take the same lock as the
    queuing of a mark, so no mark waits behind the end;
  - the thread passes the marks it took with a batch once that batch's write is over, even when
    the write ends the thread;
  - `ApplicationFactory` starts it on a platform thread named `usage-writer` with the values of
    `UsageWritingConfiguration` and `Thread::join` as its `ThreadEnd`, and the context closes it
    before the `SqliteDatabase` it writes through, so the records waiting at a shutdown reach the
    file;
  - a record recorded once the close began is counted as lost; the close counts and warns of every
    record still waiting when it returns, one that raced the close behind the mark or one a writer
    thread that died left, and the batch in a write that ended the thread, so none goes
    uncounted.
- **Recording the usage:** each place that records hands a `UsageRecord` to the port
  `application/UsageRecording`, which the queue implements, so no request waits for its record:
  - `application/LoginStart` records a login of an account under its folded name (`LoginName`'s
    key), at the moment of the service's clock, unless a change of the password overtook its check,
    and a login of the admin key under `admin`;
  - `application/LogOut` records a logout under the folded name of the login's account, once per
    login;
  - `application/UsageReports` takes what the page reports (`POST /api/v1/usage/events`, the
    shapes: http-api.md, "HTTP endpoints") and records it under the folded name of the
    login's account:
    - the moment of the record is the service's clock;
    - `businessLogic/usage/ReportedUse` reads the fields as a view or an option;
    - `ReportedUse` refuses anything the page never sends;
    - no text of a client's own reaches a record;
    - for a ledger it keeps the avatar as the account spells it (`AccountRepository`);
    - it keeps nothing of a name that names no account;
    - the controller `UsageEventsController` answers 204 for a taken report and 400 otherwise;
  - `application/UsageNotice` keeps a member's answer to the notice about the records as a record of
    kind `NOTICE_UNDERSTOOD` under the folded name of the login's account:
    - it writes through `UsageRecordRepository` at once, in a short transaction, not through the
      queue;
    - an answer the member saw taken is never dropped for a full queue;
    - an account that has one already (`UsageRecordReader.hasAnsweredTheNotice`) writes no second
      record when it answers again;
    - the answer of such an account is the same;
    - two answers of one account at the same moment can write two records;
    - every read treats two such records as one;
    - the admin key has no account;
    - the answer of the admin key is refused and writes nothing;
    - `POST /api/v1/usage/notice` (`UsageNoticeController`) takes the answer:
      - it answers 204 for a kept one;
      - it answers 403 for the admin key;
    - `GET /api/v1/me` says whether the notice stands for the login;
  - `rest/filter/PageLoadRecordingFilter` records a page load under the folded name of the
    request's login once its answer is there:
    - a navigation (`SpaNavigations`) answered with 200, the SPA shell of an unknown path
      included;
    - a navigation answered with 304, a page the browser shows from its cache after asking.
- **The usage figures:** `application/UsageFigures` reads the port `UsageRecordReader`:
  - it lists every account (`AccountRepository`) in German order (`GermanOrder.NAMES`) with its
    `UsageCounts`, for the last 30 days and for all the time (`UsageReport`, `UsageWindow`; the
    windows and what each count holds: http-api.md, "HTTP endpoints",
    `GET /api/v1/admin/usage`);
  - each `UsageCounts` also holds the `UsageViews` of its account, counted from
    `UsageRecordReader.detailedCountsSince` (records per account, kind and detail):
    - a view or an option counts once per record;
    - "Vor Abzügen" counts only the switches to `balance`;
    - the sorts and the pages count for any detail;
    - a bank or storage view is the member's own when its detail, folded, is the account's key,
      and another's otherwise;
    - a record without a detail (a name that named no account) counts as another's;
  - each `UsageWindow` also names, per member, the ledgers of others the member opened
    (`LedgersOfOthers`, from the same detailed counts; `MemberLedgers`, `OpenedLedger`):
    - the members are in German order;
    - only a member who opened one has an entry;
    - a member's ledgers are by avatar in German order;
    - the bank comes before the storage of an avatar;
    - the records of one ledger of one avatar are added up;
    - a ledger counts as another's by the rule above;
    - the member's own ledgers are named nowhere;
    - the records without a detail (a name that named no account) are named nowhere;
    - the admin key is no member and has no entry;
  - the guild row adds up the accounts;
  - it counts the days any member used the app;
  - it names the latest use of the members;
  - the admin key is in none of it;
  - the views of the admin key are in none of the guild's;
  - the admin key (`AdminKey.NAME`) has a row of its own in each window;
  - the report adds the Berlin day of the first record and the queue's count of records lost
    since the start (port `LostUsageRecords`).
- **Cross-cutting:** `Logger` (own interface) + `helper/logger/Slf4jLogger` ·
  `helper/exceptionWrapper/*` (`silentThrow`) · `helper/fileLoader/*` (disc→resource→fallback) ·
  `helper/config/Configuration`.
  - `LogText.quoted(value)` (root package, so every layer may use it) is the one place that writes
    a value into a log line:
    - the value stands in double quotes, `null` as the bare word `null`;
    - a backslash and a double quote get a backslash before them;
    - each control character, line and paragraph separator, format character (U+202E, U+200B,
      U+FEFF among them) and unpaired surrogate is written as `\uXXXX`, so a value never breaks the
      line, is never read as an escape, and never turns the text around;
    - every log line that carries a value from a request, the game or the store writes it through it:
      the avatar of a ledger request, the path and the browser of a request, the headline and the
      item line of a protocol entry, an item name, an avatar whose sums cannot be recomputed and the
      reason of a failed login to the game;
    - the message of an exception the log prints carries such a value only through it too: the
      unknown transfer type a row holds and the
      reason of a failed login to the game, which `SeleniumGameSessions` throws as a
      `GameSessionFailed` with the quoted reason and without the game's own exception as its
      cause (the trace of that exception is lost, its text is in the quoted reason; author
      decision 2026-12-07).

## What's GOOD (keep this)

- **Framework-free core, mechanically enforced:** `domain`, `businessLogic`, `application` import
  nothing from `micronaut`, `selenium`, `ormlite`, `jakarta`, or `netty`; `application` and the
  core (`domain`, `businessLogic`) additionally depend only inward, the core never on adapters,
  config or the use-cases around it. `HexagonalArchitectureTest` (ArchUnit) fails the build on any
  violation: a build gate, not just a convention.
- **Persistence correctly inverted** (genuine Dependency-Inversion seam): `businessLogic` defines
  the repository *interfaces*, `database/*` implements them, application/REST depend only on the
  interfaces; `ApplicationFactory` binds interface→impl.
- **`FileLoader`, `Logger` are ports with adapters;** `PreDatabaseConnectionHook` and
  `PostCollectionHook` are deliberate test seams.
- **`TransferType` as a visitor** removes enum `switch`/`instanceof` for transfer direction.

## Hexagonal gap analysis

| Port (outbound) | Status |
|-----------------|--------|
| Persistence (bank / storage / meta) | ✅ Exists, done right |
| File / driver access (`FileLoader`) | ✅ Exists, done right |
| Logging (`Logger`) | ✅ Exists, done right |
| **Page source (scrape raw protocol)** | ✅ `PageSource` interface in `dataExtraction`; `EvergoreDataExtractor` depends on it; `SeleniumPageSource` implements it, reading through the session `load` is handed (the one `GameSessionHolder` holds, which `EvergoreDataExtractor` passes) and signing in nowhere. |
| Output / presentation | 🟡 Partial: the `api` controllers map repository records to `wire` records in place; no outbound presentation port. The rendering itself sits outside the service, in the SPA. |

- **The open violation: `Configuration` is config in name only** (making it real: backlog C1):
  - it holds hard-coded Java fields (browser, server, paths) and ignores `application.yml` and the
    environment;
  - the secrets are the exception, bound from the environment (`SecurityConfiguration`,
    `CredentialsConfiguration`).
- The target layering is handbook §1's
  ([engineering-handbook.md](engineering-handbook.md), "1. Architecture rules (hexagonal)").
