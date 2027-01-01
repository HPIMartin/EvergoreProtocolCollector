# Roadmap: Evergore Protocol Collector

> Milestone order and per-milestone acceptance for the open work. Items, priorities, effort and
> per-item acceptance stay canonical in [backlog.md](backlog.md) (IDs here are pointers to
> still-live items); decisions and their why in [open-questions.md](open-questions.md). This file
> adds only the cut into milestones, their order, and the milestone-level "done". A completed
> milestone is removed, same rule as backlog rows (git is history). Every milestone lands through
> the agent pipeline and the review gateway
> ([multi-agent-playbook.md](knowledge-base/multi-agent-playbook.md), handbook §7); landings stay
> author-serialized.
>
> **Ordering rule** (each decision and its why in [open-questions.md](open-questions.md)):
>
> - the next release and the work it carries go first;
> - then what the author placed right after it;
> - then safe operation (author answers 2026-12-04);
> - then what changes what the numbers are;
> - then the bottlenecks;
> - then product build-out and operations;
> - the skills milestone follows 1.0.
>
> The explanation page changes in the same commit as any rule it explains, so a rule that lands
> after it extends the page instead of waiting for it. A parked set stays explicitly out of this
> stage.

## Order

| # | Milestone | Items | Why this position |
|---|-----------|-------|-------------------|
| M17 | 0.5.0: members log in | the login, the admin page's user management, member links and manual scrape trigger, the usage records and the release tooling are on `main`; the typed password is kept out of the log; then the release; beside it, and no condition of it, the hand-over of what lives only in the Claude account (H29); their order: backlog "Next, in order" | **After 0.4.0** (author decisions 2026-10-14 and 2026-10-15): auth is the feature 0.5.0 carries. The release waits for these conditions and for no other row (author answer 1a, 2026-11-27), and it keeps the way back to 0.4.0 open (author answer 1a, 2026-10-25) |
| M19 | What 0.5.0 left | TypeScript 7 (H28); the reader's place (E37), the `useLoad` guard (B48), recurring round trips flagged (E30), the unreadable meta value (B36), the collection that runs at the close (F38), the SPA's lint inputs (H19), the browser grid on the agent seat (H14), the comparison's report (B43), the deploy self-test's gaps (F28, F29, F30), the usage records' small gaps (B51); their order: backlog "Next, in order" | **After the 0.5.0 tag** (author answers 1a, 3a, 4a and 5a, 2026-11-27): none of them is a condition of the release, and a landing with code costs every strand in its gate a walk; TypeScript 7 waits for `typescript-eslint`, and the other rows fill gaps or run on the author's laptop |
| M24 | 0.7.0: safe operation and fresh dependencies | safe operation (M22) ships in this release; of the figures within reach (M23), the guild's latest movements and search and filter in a ledger; the hunt-loot estimate as a count of hunt days; of ops, security and environment (M12), the dependency refresh, the scan at zero with its gate (C8) and Micronaut 5; the pass cases without a recorded mutation; the dependency bot's updates opened since 2026-12-08; the acceptance steps that wait; the split of testing.md and build-run-deploy.md by sections; of what the bottlenecks release (M10), the aggregation in SQL; of product build-out (M11), the time filter; the use of each crafting good over time windows (E55); the retirement of the sheet's doc (G147); their order: backlog "Next, in order" | **After the 0.6.0 tag** (author answers 2026-12-24 on its features, its libraries and Micronaut 5; the two knowledge-base docs and the acceptance steps that wait are the planner's proposal): the release changes no figure 0.6.0 serves, so the release comparison proves the refreshed libraries and the jump 1:1; Micronaut 5 comes here, since the scan reaches zero on no Micronaut 4; a goal of the release is the feature replacement of the Google Sheet (author word 2026-12-24) |
| M22 | Safe operation | the weekly backup (F33); the alert on a silent collection (F34); the collection history on the admin page | **The backup and the alert are conditions of 1.0** (author answer 2026-12-04): the database is the only history and the game serves about 30 days; the collection history is no condition |
| M8 | The numbers hold up | the opening balance (E18); the consent text in the ledger (F8) | The header named the figures, which is what makes what they omit a defect; the opening balance updates the explanation page in the same commit as its rule; it asks for a counted stock, so it follows the stock reading (order of 2026-12-04) |
| M9 | Clear the last bottleneck | the slow-read warning (F19) | The bound of 1 s on the home server rests on an estimate, so a ledger page that crosses it should show in the log |
| M10 | What the bottlenecks release | the aggregation in SQL (D18) | Measured request-path cost; it ships with 0.7.0 (M24), ahead of the time filter |
| M11 | Product build-out | the time filter (E12) → the member of the month (E13); failure pages with a picture (E27); the collation of punctuation (F13) | The time filter inherits the SQL aggregation's query shape, so it follows it; it ships with 0.7.0 (M24) |
| M23 | The figures within reach | a member's own standing as the start page (E41); a figure explained by a click (E42); search and filter in a ledger (E43); a page per item (E44); the guild's latest movements (E45); a member's own usage records (E46); four analyses (E47) | The ideas the author chose on 2026-12-04; 1.0 does not wait for them, so they follow the sheet's parity, but for the guild's latest movements and search and filter in a ledger, which ship with 0.7.0 (M24) |
| M12 | Ops, security & environment | removing the bundled webdrivers (F1); Dependabot for docker and gradle (H11); a real `Configuration` (C1); vulnScan at zero (C8); CI on every pull request (A4); a Selenium Firefox service (H2) | Removing the webdrivers before the author's history rewrite; the dependency refresh, the scan at zero and its gate ship with 0.7.0 (M24), as does Micronaut 5 |
| M14 | The guild's skills | reading the ranking (E31) → skill levels every 7 days (E32) → a skills page (E33); skill progress marked (E34) | **After 1.0** (author decision 2026-09-30; "Where 1.0 is cut" below). The ranking is read before anything is built on it; the progress mark waits on about six months of readings |

## Where 1.0 is cut

1.0 waits for the conditions below (author answer 2026-12-04); the sheet itself goes earlier, its
features replaced with 0.7.0 (author word 2026-12-24):

- the opening balance (E18);
- the time filter (E12) and the hunt-loot estimate, in place as the count of hunt days, which
  0.7.0 carries (M24);
- safe operation: HTTPS, in place since the guild's move on 2026-12-11, the weekly backup (F33) and the alert on a silent collection (F34);
- the failure pictures (E27) come before it, as their row says;
- the guild's skills (M14) follow it.

1.0 follows 0.7.0 as a small release of its own, which carries the opening balance and the failure
pictures (author answer 2026-12-24).

## M17: 0.5.0, members log in

Slice: every guild member logs in with an own account, the admin manages the accounts on the admin
page, and the author sees who uses the app and how.

- [x] The release comparison and the deploy check speak the login.
- [x] A comparison of 0.4.0 against 0.5.0 compares every figure.
- [x] No password a member types stands in the service's log.
- [x] The snapshot migration check is seen red and green on a copy of the production snapshot.
- [x] Until 0.5.0 is tagged, no migration alters, renames or drops an existing table or column or
      converts stored values.
- [x] 0.5.0 is deployed and tagged.
- [ ] The hand-over of what lives only in the Claude account is done (backlog H29).

## M19: What 0.5.0 left

Slice: the admin link in the navigation, the rows the release did not wait for and the
dependency bot's open updates.

- [x] The navigation offers „Admin“ to an admin's login and not to a member's.
- [x] Ten cold `./verify all` runs in a row pass.
- [x] The dependency bot's minor and patch updates of the frontend and of the devcontainer features
      have landed.
- [ ] The SPA builds on TypeScript 7, or the jump is rejected by decision (backlog H28).
- [ ] A ledger keeps the reader's place when it reloads (backlog E37).
- [ ] `useLoad`'s guard against a superseded failure has its test (backlog B48).
- [ ] The admin page names a member whose suspected round trips recur (backlog E30).
- [ ] A stored meta value that cannot be read costs only its own avatar, on the overview and in the
      recompute (backlog B36).
- [x] A run that cannot save one guild ledger stores the new movements of neither.
- [x] A scheduled run still in its initial delay starts no collection once the context closes.
- [ ] A collection running when the context closes does not go on against the closing database
      (backlog F38).
- [x] A transaction leaves no statement open on its connection.
- [x] A connection whose rollback failed never returns to the pool.
- [ ] The SPA's lint task runs again after a change to any file Prettier reads (backlog H19).
- [ ] The SPA's layer zones hold when `eslint` runs from the repository root (backlog H19).
- [ ] The browser grid runs on the agent seat (backlog H14).
- [ ] The comparison's report says what it compared (backlog B43).
- [ ] The deploy self-test's last refusal gaps are pinned (backlog F28).
- [ ] An ssh port the deploy would ignore is refused (backlog F29).
- [ ] `deploy/self-test` exits 1 on any failure (backlog F30).
- [ ] The usage records' small gaps are closed (backlog B51).

## M24: 0.7.0, safe operation and fresh dependencies

Slice: a lost database costs one week, a silent collection is noticed, two pages show what the
ledgers hold, the Google Sheet's features are replaced, and the service runs on Micronaut 5 with
every figure as 0.6.0 serves it.

- [ ] Safe operation (M22) has landed.
- [ ] Of the figures within reach (M23), the guild's latest movements and search and filter in a
      ledger have landed.
- [x] Each member's hunt days are counted and shown.
- [ ] Of what the bottlenecks release (M10) and of product build-out (M11), the aggregation in SQL
      and the time filter have landed.
- [ ] A trader sees the use of each crafting good over time windows (backlog E55).
- [ ] The sheet's doc is retired (backlog G147).
- [ ] Of ops, security and environment (M12), Micronaut 5 and the dependency refresh have landed.
- [ ] The vulnerability scan stands at zero and refuses any finding (backlog C8).
- [x] The dossier check refuses a pass case without a red run or a recorded mutation, before the
      release's first feature gate.
- [x] The dependency bot's updates opened since 2026-12-08 have landed, jsdom 31 among them.
- [x] No acceptance step looks an element up before the page shows it.
- [x] No knowledge-base doc stands over its size threshold.
- [ ] The release comparison against 0.6.0 names no difference beyond the expected additions, so far
      `huntDays` in each row and in the totals of the overview and `collections` in the admin
      status.
- [ ] 0.7.0 is deployed and tagged.

## M22: Safe operation

Slice: a lost database costs one week, and a collection that falls silent is noticed.

- [ ] The database is copied every week without anyone's act (backlog F33).
- [ ] A failed or missed collection raises an alert (backlog F34).
- [x] The admin page lists the last collections and keeps them over a restart.

## M8: The numbers hold up

Slice: the figures the header named are complete, and the rule behind them is decided where the
ledger cannot decide it.

- [ ] The consent-banner text is purged from the ledger and the path that let it in is closed
      (backlog F8).
- [ ] One opening entry per avatar books the counted stock at a chosen instant, marked as such on the
      wire and in the view, and the recomputed sums equal that stock (backlog E18).
- [ ] Avatar name matching folds case in the ledger lookups and the meta keys, not only in the union,
      beside the opening entries (backlog E18).

## M9: Clear the last bottleneck

Slice: a ledger read that grows past its bound shows in the log.

- [ ] A ledger read over 1 s logs one warning, and a read under it none (backlog F19).

## M10: What the bottlenecks release

Slice: the measured costs come down.

- [ ] The recompute reads pre-grouped sums instead of loading whole ledgers into the JVM; per-avatar
      values stay identical on the production snapshot, and the round-trip detection keeps the
      per-entry rows it needs (backlog D18).

## M11: Product build-out

Slice: the dashboard answers windowed questions, and the work the value model rates at zero gets
its due.

- [ ] A windowed aggregation answers per-avatar sums for an arbitrary `[from,to]`; the filter
      round-trips through the URL on all three views (backlog E12, absorbing the date-range
      reporting). It shares its query shape with the aggregation in SQL (D18), which is why it
      follows it.
- [ ] "Gildenmitglied des Monats": four awards per calendar month, last completed month and running
      standing (backlog E13).
- [ ] A load failure and a dead link each show a picture of their own, the "link dead" among
      them, before 1.0 (backlog E27).
- [ ] Names sort with one punctuation order in Java and in the SPA, or the difference is accepted
      by decision (backlog F13).

## M23: The figures within reach

Slice: a member finds the own figure, what it is made of and what happened last without reading
ledgers page by page.

- [ ] A member lands on the own standing (backlog E41).
- [ ] A figure opens what it is made of (backlog E42).
- [ ] A ledger narrows to an item and to a movement kind (backlog E43).
- [ ] An item has a page of its own (backlog E44).
- [ ] One page lists the guild's latest movements (backlog E45).
- [ ] A member sees the own usage records (backlog E46).
- [ ] Each analysis the author picks has a row of its own (backlog E47).

## M12: Ops, security & environment

Slice: the stand deploys, scans and authenticates the way a showcase should, and the framework
reaches its current major.

- [ ] The bundled webdriver binaries and the local-browser machinery are gone (backlog F1).
  - The author's history rewrite follows, once **no** worktree is open, no pushed `claude/` branch
    or open pull request remains, and both machines clone afresh.
  - The author moves every protected release tag.
- [ ] Dependabot configures a `gradle` ecosystem (backlog H11).
- [ ] Dependabot configures a `docker` entry for the root `Dockerfile` (backlog H11).
- [ ] One dependency refresh pass has run (backlog H11).
- [ ] `Configuration` is real and immutable (C1); `vulnScan` is at zero and gated (C8).
- [ ] Every pull request head is built by CI, and the landing refuses a head without its green named
      check (backlog A4), after the gate mechanics.
- [ ] A `selenium/standalone-firefox` service backs an integration test, and the server-booting
      tests split into their own Gradle set (H2).
- [x] The service runs on Micronaut 5, its endpoints 1:1 against the production snapshot but for the
      answers the decision rows of 2026-12-31 name.

## M14: The guild's skills

Slice: every member's skill levels are read from the game each week and shown on a page of their
own, replacing the hand-kept skills sheet. **After 1.0.**

- [ ] What the game's ranking shows is read once and written down, before the collection is built on
      it (backlog E31).
- [ ] The levels are read at the start and every 7 days after, and each reading is kept with its
      date (backlog E32).
- [ ] The overview links a skills page that shows the newest reading per skill and as a member ×
      skill matrix, switchable (backlog E33).
- [ ] A member's level carries a progress mark once about six months of readings exist (backlog
      E34). **Last in this milestone**, and gated on time rather than work.

## Ongoing (no milestone; pull into any gap)

- **Mechanical error prevention, the showcase's thesis.** Why: the learnings repeatedly show a
  session forgetting a written rule.
  - The tool-level enforcement hooks (G7), whose working-directory-drift guard addresses a failure
    mode that has already cost work.
  - The remaining holes in the pre-commit scans, a prefix-squattable host path and a quoted path the
    comment scan misses (G13).
  - Agent-environment polish (G11), including the shared probe result directory that makes
    concurrent falsifier runs flaky and the two worktree costs of the dissolved build-performance
    analysis.
  - The SessionStart hook that injects the lessons deterministically (G10).
  - The Gradle daemons' memory under parallel strands (H13).
  - The other gate, agent-tool and doc rows of Epic G, pulled when a gate meets one.
- **Test-suite hygiene:** the test debt two feature gates
  left (B34, B38), style alignment (B8), the shared boot fixture (B18), the parser's residual
  shapes (B22), deterministic fixture ids (B23), the cause of the unreadable-head test's failures
  (B47).
- **Code hygiene:** exception/logging hygiene and dead code (D11).
- **Craftsmanship, when a gap allows:** catalog refactor (D6), full repackaging (D3) last, on top
  of a tested core.
- **Creative:** weekly guild report / delivery channel (F3).

## Parked: explicitly not in this stage (decision 2026-09-04)

Kept in the backlog with their rationale, not deleted; revisit only on a new reason.

- **Static-analysis / Sonar gate** (G6): waits on a condition that is not arriving.
- **Multi-guild / multi-world** (F4): speculative, since there is one guild and no second consumer.
- **A phone layout for the SPA** (E48): far back by the author's word (2026-12-04).
