# Risk Register: Evergore Protocol Collector

> What can hurt the project or its data, and the countermeasure. Backlog IDs point to still-live
> items; per-item detail stays in [backlog.md](backlog.md). A risk that is mitigated to acceptance
> or has been handled is removed (git is history). Re-check when the
> [roadmap](roadmap.md) changes. L/I = likelihood/impact: H/M/L.

## Data (the SQLite DB is the only history)

| Risk | L | I | Countermeasure |
|------|---|---|----------------|
| The game serves only ~30 days of logs; DB loss or a >30-day scrape outage is irreversible | M | H | The author's monthly manual backup, which a nightly copy without a button is planned to replace (backlog F33), and whose restore re-scrapes the 30-day window ([open-questions-archive.md](open-questions-archive.md), 2026-07-17); no scrape refills the accounts, so a restore brings back only those of the last copy: the next collection makes an account made since anew, with a new issued password, and a password chosen since is lost; every migration is proven row for row before its deploy ([build-run-deploy.md](knowledge-base/build-run-deploy.md), "Schema migrations (Flyway)") |
| No scrape refills the usage records, so a DB loss loses every login, page load and logout since the last copy, and „Aufgezeichnet seit“ stays at the copy's oldest record | M | L | The author's monthly manual backup bounds the loss to a month; the admin page names the day the records start, so the gap shows |
| The production DB file is named `temp.sqlite`, inviting careless deletion | L | H | Rename once config is really bindable (backlog C1); until then a known trap |
| A database directory open to every account lets any account on the host rewrite or delete the history | L | H | The ownership and mode of the deploy's step 3 ([deploy-home-server.md](knowledge-base/deploy-home-server.md)) |

## External dependency: the game

| Risk | L | I | Countermeasure |
|------|---|---|----------------|
| An Evergore HTML/layout change breaks parser or scraper; a silent failure burns the 30-day window | M | H | Fail-loud scraping stays in scope; no single malformed protocol line aborts the ingest, and every dropped block head is logged; an alert on a silent collection is planned (backlog F34) |
| The login flow changes (bot protection) or the game shuts down | L | H | Accepted (hobby project): the DB remains as archive |
| ToS/PII stance for scraping and storing other members' activity is undecided (open question D-11) | L | M | Decide and log before any exposure beyond the guild; data stays behind a login; the nightly stock reading puts the stance to the author before its code (backlog E39) |

## Security

| Risk | L | I | Countermeasure |
|------|---|---|----------------|
| A secret or host detail lands in the public showcase repo | L | H | Hard no-secrets rule (handbook §7), deny-listed secret reads, gitignored `*.local.*`/`zugang.txt`; staged-content scan hooks (backlog G13); leak protocol: purge and rotate |
| The 2023 `selenium/standalone-firefox:109.0` image carries browser/OS CVEs | M | M | Planned: Dependabot's `docker` ecosystem on the root `Dockerfile` plus one refresh pass (backlog H11); until then the pin ages unwatched |
| An agent pushes what it should not, with the author's rights on the PC or with the agent machine's deploy key ([git-state.md](knowledge-base/git-state.md), "What GitHub enforces") | L | H | Layered push guards from the managed policy down to the rulesets, their residue accepted ([working-with-ai-agents.md](knowledge-base/working-with-ai-agents.md), "Permissions & autonomy"); open work: the line between the machines (backlog G39) |
| The unattended agent seat runs a Docker daemon of its own inside its container, so an agent could try to escape the container through it | L | H | Sysbox runs the daemon without a host socket, and the container reaches no local network ([dev-environment.md](knowledge-base/dev-environment.md), "Docker on the agent seat") |
| On the PC's case-insensitive checkout, a fetched ref that differs from `main` only in case (a branch `Main`, a tag `MAIN`) takes the place of `origin/main` or `main` | L | H | The sync's case check after every fetch (handbook §7); a background fetch after that check stays open until the PC's refs are case-sensitive (open question D-21) |
| The guild reaches the service over plain HTTP, so a password and the login cookie cross the network in clear text, and a cookie set over plain HTTP carries no `Secure` flag; anyone on the path can read a login and use it until it ends | M | H | The service sets `Secure` on a login that came over HTTPS through the named reverse proxy ([build-run-deploy.md](knowledge-base/build-run-deploy.md), "The login API"); the risk closes with the guild's move to the HTTPS address after the release 0.5.1 (backlog C16, F32); until then a login ends 7 days after it was made and at every restart, and the author has handed no member an account yet ([open-questions.md](open-questions.md), 2026-12-04) |
| The guild moves behind the reverse proxy before the service reads the forwarded address, so the rate limit counts the whole guild as one client and one member's block turns everyone away | L | M | The service reads the forwarded address from the named proxy ([architecture.md](knowledge-base/architecture.md), "Layers & responsibilities (condensed)"); the move waits for the deploy of 0.5.1 (backlog C16, F32), and the proxy's address is named at the move together with the `127.0.0.1` binding; the deploy refuses an unset address |
| A sender Docker hands in from the bridge gateway, the reverse proxy's address, sets `X-Forwarded-For` or `X-Forwarded-Proto` and is believed: every local process on the home server, and, while the port is published beyond loopback, a client Docker relays, as over IPv6 | L | M | Every process on the home server runs under the author's administration ([build-run-deploy.md](knowledge-base/build-run-deploy.md), "Runtime configuration & secrets"); the reverse proxy's address is named only at the guild's move, beside the `127.0.0.1` binding, and the deploy refuses it beside a port published beyond loopback ([deploy-home-server.md](knowledge-base/deploy-home-server.md)) |
| Each IPv6 address counts on its own, so a client holding a /64 changes its address per request and escapes the anonymous bucket that throttles login attempts, directly as behind the reverse proxy, which leaves guessing a password unthrottled | L | H | Counting IPv6 clients by their /64 is the next strand after the release 0.5.1 (backlog C25) |
| An issued password stands in clear text in the agent's session transcript (the admin sends it with an agent in a browser session) and in the member's in-game "Eingang" until the first login | M | M | The forced change at the next login makes it worthless, and a lost or exposed password is replaced by another reset ([build-run-deploy.md](knowledge-base/build-run-deploy.md), "HTTP endpoints") |
| Text the author did not write reaches an agent's context and is acted on as an instruction | L | H | Only the author's own chat turn or pull request comment is an instruction, with the deny floor and the `ask` tier as the backstop ([working-with-ai-agents.md](knowledge-base/working-with-ai-agents.md), "Instruction sources") |

## Process: solo, AI-assisted

| Risk | L | I | Countermeasure |
|------|---|---|----------------|
| Long hobby pauses lose context between sessions | H | M | `/pause` parks state as `[wip]` and updates the backlog status; `/resume-work` reorients from repo and git; the KB carries the knowledge |
| Fake-green tests or hallucinated APIs pass a solo review | M | H | An independent falsifier panel and reviewer gate, escalated for risky domains ([multi-agent-playbook.md](knowledge-base/multi-agent-playbook.md)) |
| KB drift misleads KB-first agents | M | M | Rotating doc-reviewer sweep at every gate, which reports false text; the committed citation guard |
| The planned history rewrite (after the bundled webdrivers are removed) breaks clones and dangles commit-hash references in durable docs | H | L | The author rewrites history only after announcing it and after durable docs swap their commit hashes for symbol references (backlog F1) |
| Parallel worktree strands collide on shared files (build scripts, settings) | M | L | Scoped strands land one at a time through the gateway (handbook §7); a repo-wide reformat runs only between strands |

## Latent tech debt

| Risk | L | I | Countermeasure |
|------|---|---|----------------|
| Micronaut 5 jump regressions | M | M | Deferred until 1:1 is re-proven; the acceptance net gates it (backlog H9, the ops and environment milestone, roadmap M12) |
| The pending Dependabot major, TypeScript 6 to 7, rots unmerged | M | L | Revisited when TypeScript 7.1 turns stable or typescript-eslint's native path (typescript-eslint #12803) lands, which even then needs TypeScript 6 beside it; Oxlint is the alternative ([open-questions.md](open-questions.md), 2026-10-13) |
