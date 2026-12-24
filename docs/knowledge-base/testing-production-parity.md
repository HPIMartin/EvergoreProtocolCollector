# Testing: parity with production

The release comparison and the measurements on real data, beside [testing.md](testing.md), which
keeps the production-snapshot harness and the recorded game pages.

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
    - a side whose log announces no key (0.4.0) is asked with `?token=`;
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
    - The spelling of a store's withdrawal keys tells its unit (`release/exact_sums.py`):
      - `bank_withdrawl_` and `storage_withdrawl_`: the four storage sums stand in gold, as decimals;
      - `bank_withdrawal_` and `storage_withdrawal_`: they stand in thousandths of a gold, as whole
        numbers.
    - A sum in gold is read as the nearest thousandth, where it lies within 0.1 thousandth of it.
      - Why: such a distance is the floating-point error of its additions.
    - The bank sums are whole gold under either spelling.
    - A store that holds both spellings, or storage sums without a withdrawal, crashes the
      comparison (exit status 4), since its unit is unknown.
- **Rules over the exact sums** (decisions 2026-10-10 and 2026-10-14):
  - Both sides are held to the rules `0.3.0` serves by, `release/candidate_rules.py`.
  - Every row and guild figure a side serves is the rounding of that side's exact sums, rounded
    once, halves away from zero; any other figure is a finding.
  - Every exact sum of a member both sides list is compared; any difference, one thousandth of a
    gold included, is a finding.
- **What it compares:**
  - a stored sum that is not finite is a finding that ends the comparison there;
  - so is one that is no whole number of thousandths;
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
  - The step from `0.5.1` to `0.6.0` names no field (`RELEASE_STEP` in `release/release_step.py`).
    - Why: `0.6.0` adds its fields to routes the comparison does not read, and an addition named
      outside its scopes is a finding.
  - A step names each addition by its scope (row, totals, admin or ledger entry) and its field.
  - A name the step lists twice counts once.
  - An added field a step names, served by the candidate side only, is no finding.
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
  - The release that carries the blueprint rule (`BlueprintTwins`) shows none over a snapshot read
    before it: no stored row has a name with ` (Plan)`, so no row under a cut name has a twin.
    - After its first collections, a blueprint movement stored under the cut name (one at or before
      the newest stored when the first collection starts) that the game
      serves again with ` (Plan)` counts twice for as long as the game shows it, up to the 30
      days it serves: [build-run-deploy.md](build-run-deploy.md), "Notable runtime risks", names it.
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
  - The stub's candidate side serves the fields the step adds, read from `RELEASE_STEP`.
  - Its running side serves none of them.
  - `STUB_ADDITIONS_SIDES` lists the sides that serve them instead (default `candidate`).
  - The driver tests of a step that adds fields write a step of their own, `1.0.0 to 1.1.0`, into
    their copy of `release/`.
    - Why: a release step that names no field would leave those rules without a driver test.
  - `STUB_CONVERTS_SIDES` lists the sides that convert their copy to thousandths under the keys
    spelled `withdrawal`.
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
(`Thyla Vom Moos`), and the asymmetric meta case (`Valtan Glutherz`, placement `0.0` / withdrawal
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

**Scripted, the `0.5.1` release against `0.5.0` (2026-12-11).** Both sides on copies of the
15.10.2026 snapshot (`V3` in `flyway_schema_history`); running = `v0.5.0`, candidate = a build of
the release strand whose `src/`, `frontend/`, `release/` and `build.gradle.kts` are the released
tip `9f2690c0`'s. **No finding.**

- Expected on the candidate side only: the admin status's `lastStockReadingFailure`.
- Not compared: the admin status's five run instants, which differ by construction.

**Scripted, the `0.6.0` release against `0.5.1` (2026-12-24).** Both sides on copies of the
22.12.2026 snapshot, which `0.5.1` wrote (`V8` in `flyway_schema_history`); running = `v0.5.1`,
candidate = a build of the release strand whose `src/`, `frontend/` and `build.gradle.kts` are the
released tip `9e1f318a`'s. **No finding.**

- Compared: 8,390 bank and 270,064 storage entries, every row and guild figure.
- Expected on the candidate side only: nothing.
- Not compared: the stock and the thresholds, whose routes the comparison does not read, and the
  admin status's five run instants, which differ by construction.

**Rounding alone, the 03.09.2026 snapshot (2026-10-10).** Running = `v0.2.0`, candidate = `main`
as it stood on 2026-09-30, which rounds every figure once and predates the full ammunition credit.
**No finding.**
7 of 42 rows differ by one gold in `Nach Abzügen` and `Vor Abzügen`, and so do four guild figures:
`Einlagerung`, `Nach Abzügen`, `Vor Abzügen` and `Gildenlagerwert`. One exact storage sum drifts in
its last bit and moves no shown figure.

### Recompute delta on real data

The meta sums are recomputed from all stored entries instead of being accumulated behind a
watermark, so the first run on a long-lived database corrects accumulated drift. Measured on the
production snapshot via the opt-in harness ([testing.md](testing.md), "The production-snapshot harness"),
whose snapshot stays gitignored:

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
  read of the game priced, recorded as `unpriced` with that read's date in the game facts ([testing.md](testing.md), "The recorded game facts");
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
  storage withdrawal sits `+27 922 355.4` below the recompute in *both* pre-deploy snapshots, two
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
- The index sets the order of a read that names none: `getAllFor(avatar)` returns an avatar's rows in
  time order.
  - No sum rests on that order, since the recompute adds in exact gold.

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

- At `V3` every order reads by the index (`SEARCH … USING INDEX storageEntries_avatar_timeStamp_idx`).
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
  collection's 42 s there against 16 s here ([deploy-home-server.md](deploy-home-server.md)).
- The bound: the last page sorted by the item name must answer within 1 s on the home server
  (author decision 2026-10-11, [open-questions.md](../open-questions.md)).
- A read over the bound is to be logged (slow-read warning, backlog **F19**).
