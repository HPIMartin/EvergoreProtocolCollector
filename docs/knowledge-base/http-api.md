# The HTTP API

What the running service answers, beside [build-run-deploy.md](build-run-deploy.md), which holds
how it is built, run and configured.

## HTTP endpoints

The access is **default-deny** (author decision 2026-08-04): a valid login is required everywhere
except the paths configured under `evergore.security.public-paths`; a `?token=…` in an address opens
nothing:
- `LoginReadingFilter` (order 2, ahead of the rate limit) reads the `epc_session` cookie through
  `ValidLogins`, which checks the signature and the in-memory generation of the account, and puts
  the login on the request;
- `AccessFilter` (order 5) lets a public path or a request with a login through, except `/api/v1/admin`
  and below, which only a login with the admin role opens, and `/api/v1/thresholds` and below (the
  thresholds and the choice of what the stock page shows), which only a login with the trader role or
  the admin role opens: a member's login is answered **403** (`RoleMissing`), before a body is read;
- every other request is answered **401**, except a browser navigation, a `GET` with
  `Accept: text/html` to a page of the dashboard (`SpaNavigationPaths.isSpaOwned`, so `/`, a page
  the dashboard does not have and the guild's old link included): it is answered **302** to
  `/login?next=<canonical path and query, URL-encoded>`;
- the decision is made on the **canonicalized** path (`PathCanonicalizer`), so `/assets/../overview`
  is protected like `/overview`;
- consequence for the SPA: even its shell and files need a login; a page is reached through the login
  page, and an API call whose login has ended answers **401**, which sends the SPA to the login page.

**A foreign `Origin` on a request to a local host is answered 403 by Micronaut** (author decision
2026-12-06, [open-questions.md](../open-questions.md)):

- the source is the drive-by-localhost refusal of Micronaut's `CorsFilter`;
- it applies when both hold:
  - the resolved host is the machine itself: `localhost` or a name under it, `127.…`, `0.0.0.0`, or
    an IPv6 literal of the loopback or the unspecified address (`[::1]`, `[::]`,
    `[::ffff:127.0.0.1]`);
  - the `Origin`'s host is neither `localhost` nor `127.0.0.1` nor `[::1]`;
- it answers **403** with an empty body, behind the service's own filters: without a login a path that
  needs one is answered 401;
- its switch, `micronaut.server.cors.localhost-pass-through`, stays at its default;
- protection against a cross-site request stays the login cookie's `SameSite=Lax`;
- behind the reverse proxy the `Host` is the service's public name, so a member's browser is not
  refused;
- `ForeignOriginTest` pins it: the `Host` `localhost`, `localhost:8080` or `127.0.0.1` with a
  foreign `Origin` is answered 403, a public `Host` with its own `Origin` passes;
- the other hosts named above are measured, not pinned.

**Public means login-free, nothing else** (author decision 2026-08-14): the rate limit and the
audit log apply to every path, so `evergore.security.public-paths` is the *only* list of paths with
a special status. There is no second, code-side list that could drift out of sync with it.

`LoginPots` bounds what it tracks:

- a pot is forgotten when its count ran out unblocked or its block is over;
- a queue ordered by that moment finds such a pot without a sweep;
- once the IPs or the accounts it holds exceed `max-tracked-clients` the least recently used pot is
  dropped;
- a running block therefore survives normally and yields only to the configured bound, which takes
  that many distinct IPs to reach;
- pots never leave the registry;
- `RateLimitFilter` asks a single question per request with a login (`turnsAway(address, account)`),
  which links, counts, blocks and answers under one lock, so an offender cannot be evicted between
  exceeding its budget and being blocked;
- a request without a login asks `turnsAwayAddress(address)` first, which counts nothing.

`AnonymousBuckets` bounds its per-IP map without a sweep over the whole map:

- whenever a new IP appears it forgets the buckets that are full again (a fresh one is identical)
  from the least recently seen on and stops at the first that is not, so a new IP examines few
  buckets however many are tracked;
- once `max-tracked-clients` is reached the least recently seen client is dropped;
- it asks one question per request, `admits(clientIp)`, under one lock;
- a bucket never refills below nothing: when the clock steps back it refills nothing;
- an empty bucket stays shut until the clock has caught up with the moment of its last refill and
  an interval has passed.

A **malformed request target** (an invalid percent-escape such as `/overview%zz`) reaches the filters
and is answered **400** only afterwards: the invalid escape breaks the request URI, so no path-based
decision can be made, and Micronaut hands the filters a stand-in request without any header for it.
`UnreadableRequestFilter` answers that stand-in **400** ahead of the access filter, so the root not being
public cannot turn it into a 401 or a redirect. Neither the audit log nor the rate
limiter reads the path, which is why both still see the request. That it is **counted** is pinned
by `RateLimitFilterTest`; that it is **logged** follows from filter order (the
audit filter sits at order 1, ahead of the counter that demonstrably runs) plus the audit line being
built from client IP and user-agent only, pinned literally by `RequestAuditLogFilterTest`. A framework
upgrade that answers such a target ahead of the filter chain turns that test red.

Known limit: a **WebSocket upgrade with a malformed target** (`GET /%zz` with `Upgrade: websocket`)
never reaches the filters: Micronaut answers it 400 with an empty body (500 on Micronaut 4) and
closes the connection, so it is neither logged with its client nor counted nor turned away, a
blocked client's included (measured on Micronaut 4.10.26 and 5.2.11; the gap past the rate limit,
backlog **C35**).

Known limit: behind the named reverse proxy a malformed target is logged and counted at the proxy's
address, not at the client's, since the stand-in request carries no `X-Forwarded-For` (measured on
Micronaut 4.10.26 and 5.2.11; the same row).

A request whose **head the server cannot read** (a request line or header block over Netty's limit, a
malformed request line or header line, an unreadable `Content-Length`) is rejected by Netty's decoder
before any filter runs. `HeadLineSlicer` (ahead of the HTTP codec) and `UnreadableHeadReplacer`
(behind it) turn such a head into a stand-in request (`UnreadableRequest`) that passes the filter chain.
`UnreadableHeadCustomizer` installs both on every connection that carries the HTTP codec.
`UnreadableHeadRegistration` registers the customizer.

- the audit log writes its line for it;
- the rate limit counts it;
- `UnreadableRequestFilter` (order 4, ahead of the access check) answers it after both;
- a blocked client gets 429;
- a head over the limit is answered 413;
- any other unreadable head is answered 400;
- the answer's status line says HTTP/1.1;
- the answer closes the connection;
- a request pipelined behind a rejected head is not answered;
- a request pipelined behind a rejected head is not counted;
- the stand-in never carries the rejected target or its query;
- no query string reaches the log;
- no client can send a stand-in, because the filter recognizes the native Netty type;
- the audit line names the client's address;
- the audit line names the browser for heads as browsers send them;
- for some unusual heads the audit line lacks the browser;
- an incomplete head is not answered until the rescue has exceeded the header budget
  (`micronaut.server.netty.max-header-size`);
- an incomplete head is not counted until the rescue has exceeded the header budget;
- a head the client cuts off by closing or half-closing its side, before the rescue has exceeded the
  header budget, is not answered;
- a head the client cuts off by closing or half-closing its side, before the rescue has exceeded the
  header budget, is not counted;
- once the rescue has exceeded the header budget, the head is answered without its blank line;
- once the rescue has exceeded the header budget, the head is counted without its blank line;
- what the rescue charges to the header budget is pinned by `RecentLinesTest`,
  `HeaderRescueTest` and `UnreadableHeadRescueTest` ([testing-unit-tests.md](testing-unit-tests.md));
- a client that never sends the blank line, before the rescue has exceeded the header budget, keeps
  its connection until `micronaut.server.idle-timeout` closes it;
- the stand-in's headers stay within `micronaut.server.netty.max-header-size`;
- the handlers split the bytes of a head into one pipeline message per line;
- a body of a known length (`Content-Length`) passes to the codec in one message per read, up to its
  last byte;
  - its end is counted by the body bytes the codec reads;
- a chunked body passes to the codec as it was read, until the codec has read its end;
- the bytes up to 0x20 before a head (line ends, spaces, tabs, other control bytes) pass to the codec
  as they were read;
  - so a long run of line ends meets the codec's request-line limit as with Netty alone;
  - after a chunked body the first such line passes alone, the rest as it was read;
  - the codec still skips lines of only carriage returns and line feeds;
  - a line before a request line that holds a space, a tab or another control byte is rejected by the
    codec and answered 400;
    - Why: Netty's decoder no longer skips such a line from 4.2.15 on, against request-boundary
      confusion (CVE-2026-50020);
    - at a connection's start and after a body of a known length, the stand-in carries the browser
      of the head behind the line, a run of such lines over the header budget included;
  - while the rescue of a rejected head collects, they count against its budget instead;
  - when the codec rejects them before a request line, at a connection's start or after a body of a
    known length, the rescue skips them and that request line;
- once the stand-in of a rejected head is passed on, or the codec has rejected a chunk, every further
  byte of the connection passes to the codec as it was read;
- the codec rejects these framings, and the stand-in answers them 400 with the browser:
  - an HTTP/1.0 request with any `Transfer-Encoding`;
  - an HTTP/1.1 request that declares both `Transfer-Encoding: chunked` and a `Content-Length`;
  - a `Transfer-Encoding: identity` beside a `Content-Length`;
  - a `Transfer-Encoding` that names `chunked` twice;
  - Why: Netty 4.2.22's decoder refuses them, against conflicting framing (CVE-2026-42581, the first
    two from 4.2.13 on);
- known limit: an unreadable head the codec rejects in the same read as the end of a chunked body
  is answered and counted at once, without the rest of its head and before its blank line;
- known limit: such a head can leave the browser out of its audit line;
- known limit: a head that starts in that read and is rejected in a later one can leave the browser
  out of its audit line;
- known limit: after a chunked body, a run of lines with a space, a tab or another control byte over
  the header budget, in a later read, leaves the browser out of the audit line;
  - the rescue there reads the request line as a header and charges the run to its budget;
- known limit: such a later-rejected head can carry a header cut from lines the slicer did not see
  whole;
- known limit: a header line over the limit, whose read the network splits within the last
  header-budget bytes before it, leaves the browser out of the audit line;
- known limit: a rejected second header line, over the limit or ended by a bare line feed, leaves
  the browser out of the audit line;
- known limit: a header folded over two lines next to the rejected line leaves the browser out of
  the audit line;
- known limit: a head in Safari's order, whose cookie line before the `User-Agent` is far over the
  limit and arrives over several reads, leaves the browser out of the audit line;
- known limit: two identical headers the decoder had read stay twice in the stand-in;
- known limit: the status line says HTTP/1.1 even where the server without the rescue answers
  HTTP/1.0;
- known limit: a long rejected request line arriving over several reads can leave the browser out of
  the audit line;
- whether it does depends on where the reads split and on the header bytes before the `User-Agent`.

`RateLimitFilterTest` pins the throttling of five such raw shapes ([testing-integration-tests.md](testing-integration-tests.md)).

| Method · Path | Purpose |
|---|---|
| `GET /api/v1/avatars` | JSON overview: each member's figures and the guild's totals. Contract in [frontend.md](frontend.md). |
| `GET /api/v1/avatars/{avatar}/bank?page=N&size=M&sort=C&direction=D` | JSON bank entries for one avatar, newest first unless sorted. |
| `GET /api/v1/avatars/{avatar}/storage?page=N&size=M&sort=C&direction=D` | JSON storage entries for one avatar, newest first unless sorted. |
| `GET /overview`, `/stock`, `/thresholds`, `/avatars/{avatar}/bank`, `/avatars/{avatar}/storage`, `/explanation`, `/admin` | SPA client routes. No controller owns them: `/overview`, `/stock`, `/thresholds`, `/explanation` and `/avatars/**` fall through to the shell with a login, as does `/admin`; without one, a navigation to them is redirected to the login page, so a bookmark works once logged in. |
| `GET /`, `/index.html`, `/assets/**` | The SPA shell and its bundle, all behind a login: a navigation (`GET`, `Accept: text/html`) to `/` or to any page of the dashboard without one is answered **302** to `/login?next=<path and query>` (`AccessFilter`), the guild's old `?token=` link included; a request for `/index.html` or a file under `/assets/` is answered 401. An unknown navigation path **with a login** falls back to the shell; a missing asset, `/assets` and `/assets/` themselves and an unknown `/api` path keep their 404. A `HEAD` on a static file is answered with the file's headers, and the connection stays open. |
| `GET /favicon.ico` | Favicon: behind a login like the rest of the dashboard. |
| `GET /login`, `/login/`, `/login/**` | The login page (`LoginPageController` serves its `login.html` at `/login` and `/login/`) and its own bundle under `/login/assets/`: public, but rate-limited and logged; an unknown path below `/login` keeps its 404, the dashboard's fallback never answers it; an `Accept` that admits no HTML is answered 406. |
| `GET /health` | Micronaut management health endpoint, open without a login: the liveness/last-run monitor hook, its details for an admin login only (what it reports and to whom: bullets below the table). |
| `GET /api/v1/stock`, `GET /api/v1/stock?at=<instant>` | JSON, behind any login (a member's too): the guild's newest stock reading, or with `at` the one that started at exactly that instant (an ISO instant as `Instant.parse` reads it, to the millisecond), `{readAt, gildenkasse, holdings}`: `readAt` is the instant the reading started, in UTC and to the millisecond (`2026-01-02T04:00:00Z`, `2026-01-02T04:00:00.123Z`), `gildenkasse` the Gildenkasse's gold, `holdings` `[{storage, item, quality, variant, category, quantity, shown}]` with `storage` `"stadtlager"` or `"gildenlager"`, `item` as the game writes it (a blueprint with its ` (Plan)`), `quality` and `variant` (`"+1"`) left out where the game gives none, `category` the heading the game lists the item under (`"Rohstoffe"`, `"Munition - Bögen"`, `"Baupläne"`), left out for a holding the game counts under none and for one whose category is unknown (a reading kept before the service read categories, or a storage whose categories did not fit its rows), `quantity` summed over the game's rows, and `shown` (`true` or `false`) whether the stock page shows the holding by the choices made now, for a reading asked for by `at` too (the rule: [domain-model.md](domain-model.md), "The guild's stock in the game"); no holding is left out, and no owner and no access mark. A bare **404** while no reading is kept and where none started at the instant `at` names (one between two milliseconds included); a bare **400** where `at` is no instant (empty, a date, a number, text) or lies beyond the range a reading's moment can have in milliseconds (past about the year 292 million, either way). |
| `GET /api/v1/stock/moments` | JSON `{"moments": [...]}`, behind any login: the `readAt` of every kept reading, newest first, empty before the first reading. |
| `GET /api/v1/stock/last-failure` | JSON `{"failedAt": <instant or null>}`, behind any login: the moment the guild stock's last failed reading failed (in UTC, to the millisecond), `null` while none failed; the service reads it from the collections it kept, so it outlasts a restart. |
| `GET /api/v1/stock/warnings` | JSON `{"warnings": [{item, quality, variant, quantity, threshold}]}`, behind any login (a member's too): the items of the newest kept stock reading whose `quantity`, the Stadtlager's and the Gildenlager's together, lies strictly under their `threshold`. An item that holds a threshold and that neither storage holds is listed with `quantity` 0. The items are in German alphabetical order of the names, an item's qualities from the highest down and its plain variant before `+1`; `item`, `quality` and `variant` as in `GET /api/v1/stock`. The list is empty (a 200, no 404) while nothing warns and before the first reading, which holds no threshold either: a threshold is set only for an item the page "Schwellen" offers. A failed reading keeps no stock, so after one the warnings count against the older stock. |
| `GET /api/v1/stock/course?item=<name>&quality=<n>&variant=<text>` | JSON `{"recentFrom": <instant>, "readings": [{readAt, stadtlager, gildenlager}]}`, behind any login (a member's too): the course of one item over every kept reading, newest first. `item` is the name as the game writes it (a blueprint with its ` (Plan)`), taken as sent, `quality` (a whole number) and `variant` (`+1`) only for an item that has them, the plain item being asked for by leaving them out; each is matched exactly, so an item of another quality or variant is another course. `readAt` is the reading's start in UTC to the millisecond, `stadtlager` and `gildenlager` the item's quantity in each storage, 0 in a reading that does not hold it there. `recentFrom` is the newest reading's moment less 30 calendar days on the Berlin clock (the wall-clock hour stays across a change of the clock, so the instant shifts by an hour; a wall-clock time the change to summer time skips gives the moment the clock skips, one the change to winter time doubles gives its first pass); the page only compares instants with it. A bare **404** where no kept reading holds the item with exactly this quality and variant, before the first reading too, and for a `quality` of `-1` or an empty `variant`, which the stored rows use for "none"; a bare **400** where `item` is missing or empty or `quality` is no whole number (text, a fraction, a sign other than `-`, blanks, past the `int` range). An item held once and gone has a course, which counts 0 from then on. |
| `GET /api/v1/thresholds` | JSON `{"items": [{item, quality, variant, threshold, shown}]}`, behind a login with the trader role or the admin role (a member's login is answered 403): the items the page "Schwellen" offers, each once, in German alphabetical order of the names, an item's qualities from the highest down (an item with no quality after them) and its plain variant before `+1`. They are the items of the newest kept stock reading, the Stadtlager's and the Gildenlager's together, and every item that holds a threshold; a failed reading keeps no stock, so after one the items are the older reading's. `item`, `quality` and `variant` are written as in `GET /api/v1/stock` (`quality` and `variant` left out where the game gives none), `threshold` is a whole number from 1 to 1,000,000 or `null` where the item holds none; before the first reading the items are those that hold a threshold, none at first. `shown` is `true` or `false` where a storage of the newest kept reading holds the item (whether the stock page shows it, by the choice made for it or else by the rule; `true` where any of its holdings is shown) and an explicit `null` where none does, even where someone chose for it. |
| `PUT /api/v1/thresholds/shown` | JSON body `{"item", "quality", "variant", "shown"}` (`quality` and `variant` left out or `null` for an item without them, `shown` the boolean `true` or `false`), behind the same roles as the thresholds (a member's login is answered 403 and no login 401, both before the body is read) and only for a body sent as JSON (any other media type is a **415**): **204** once the choice for the item is kept, changed where one was made. A **400** with `{"refusal": "item-not-in-stock"}` where no storage of the newest kept reading holds the item with its quality and variant, and a bare **400** where the body is unreadable (no JSON, no object, no `item` text, a `quality` that is no whole number, a `variant` that is no text, a `shown` that is missing, `null` or no boolean, `"true"`, `1` and `0` included). A refused request leaves every choice as it was, and a choice leaves every threshold as it was. |
| `PUT /api/v1/thresholds` | JSON body `{"item", "quality", "variant", "threshold"}` (`quality` and `variant` left out or `null` for an item without them), behind a login with the trader role or the admin role (a member's login is answered 403 before the body is read): **204** once the threshold of the item is kept, changed, or removed where `threshold` is `null`. A **400** with `{"refusal": "not-a-threshold"}` where `threshold` is no whole number from 1 to 1,000,000 (JSON numbers with a fraction or an exponent, such as `2.0` or `1e3`, a text and a number beyond 64 bits included), a **400** with `{"refusal": "item-not-offered"}` where the item with its quality and variant is none the page offers (a removal included), and a bare **400** where the body is unreadable (no JSON, no object, no `item` text, a `quality` that is no whole number, a `variant` that is no text, no `threshold` key). A refused request leaves every threshold as it was. |
| `GET /api/v1/admin/status` | JSON admin status, behind a login with the admin role (a member's login is answered 403) (keys and semantics: bullets below the table). |
| `GET /api/v1/admin/accounts` | JSON list `[{name, role, own, rests, lastLogin}]` of every account in German order of name, behind a login with the admin role (a member's login is answered 403): `role` is `"member"`, `"trader"` or `"admin"`, `own` marks the account of the asking login (never one for the admin key's login, which is no account), `rests` marks an account whose avatar moved nothing for 30 days, `lastLogin` is an instant or `null` for an account that never logged in; no password and no hash. |
| `POST /api/v1/admin/accounts/{name}/reset` | Resets the password of one account, behind a login with the admin role (a member's login is answered 403): **200** with `{"password": "<the new password>"}` and `Cache-Control: no-store`, **404** for a name without an account (the name `admin` has none). The password is new and random, stored only as its hash with the state issued, and ends every login of that account. |
| `POST /api/v1/admin/collection` | Starts a collection by hand, behind a login with the admin role (no login is answered 401, a member's login 403), no body: **202** once it is accepted, the collection then runs in the background; **409** `{"refusal": "running"}` while a collection, daily or by hand, runs; **409** `{"refusal": "too-early"}` within the hour after the start of the last collection, daily or by hand (a rate limit stays 429) |
| `POST /api/v1/admin/accounts/{name}/role` | Sets the role of one account, behind a login with the admin role (a member's login is answered 403), body `{"role": "member"}`, `{"role": "trader"}` or `{"role": "admin"}`: **204** once the account holds that role, **400** `{"refusal": "unknown-role"}` for a body that names no role, a list, or a role other than `member`, `trader` and `admin` (`Admin` is refused), **404** for a name without an account (the name `admin` has none; none is created), **403** `{"refusal": "own-admin-role"}` for a login that asks to set its own account to any role but admin. A change of the role ends every login of that account; the role the account already holds changes nothing and ends no login. |
| `GET /api/v1/admin/usage` | JSON usage figures, behind a login with the admin role (a member's login is answered 403): `{lastThirtyDays, allTheTime, recordedSince, lostSinceStart}`; each window holds `accounts` (every account in German order of name, `{name, counts}`), `guild`, `adminKey` and `ledgersOfOthers` (`[{member, ledgers: [{ledger: "bank"\|"storage", avatar, count}]}]`: the members in German order who opened a ledger of another member, each with those ledgers by avatar in German order, the bank before the storage of an avatar; the member's own ledgers, a ledger of a name without an account and every ledger of the admin key are in none, and the admin key has no entry), each counts object `{logins, pageLoads, logouts, daysUsed, latestUse, overview, stock, thresholds, bankOwn, bankOthers, storageOwn, storageOthers, explanation, passwordChange, admin, noView, beforeDeductions, overviewSorted, ledgerSorted, ledgerPaged}`, the last fifteen counting the views and options reported (`POST /api/v1/usage/events`): a ledger is the member's own when the name the record kept folds to the account's and another's otherwise or without a name, `beforeDeductions` counts the switches to "Vor Abzügen" and none back, the sorts and the pages count whatever column or step; the last 30 days start at the same Berlin time 30 calendar days back, `daysUsed` counts Berlin days, so up to 31 in that window, `latestUse` is over all the time or `null`; `recordedSince` is the Berlin day of the first record or `null`, `lostSinceStart` the records lost since the start. |
| `POST /api/v1/usage/events` | One report of what a member did on the page, behind a login (**401** without one, the admin key's report is recorded under `admin`): a JSON object of exactly one of these shapes, a view `{"view":"overview"}`, `"stock"`, `"thresholds"`, `"explanation"`, `"admin"`, `"password"` or `"none"`, `{"view":"bank","avatar":"<name>"}` or `"storage"` (a name of 1 to 64 code points without a control character, U+2028, U+2029, `<` or `>`), or an option `{"option":"lastColumn","figure":"balance"\|"contribution"}`, `{"option":"overviewSort","column":"<a column of the overview>","direction":"ascending"\|"descending"}`, `{"option":"ledgerSort","ledger":"bank"\|"storage","column":"<a column of that ledger>","direction":…}`, `{"option":"ledgerPage","step":"next"\|"previous"}`. **204** once it is taken; **413** above 4 KiB, with no declared length or under an encoding (the limit of the login, "The login API"); **400** for anything else (a missing, an extra or a non-text field, any other value, a body that is no JSON object, an empty body), with nothing recorded; the record carries the service's clock, nothing of the client's. For a ledger the record keeps the avatar as its account spells it, and nothing of a name that names no account; whether it is the member's own is decided when the figures are read. |
| `POST /api/v1/usage/notice` | A member's answer to the notice about the usage records, without a body, behind a login (**401** without one): **204** once the answer is kept, a second answer of the same account included, which adds no record; **403**, bare, for the admin key, whose login has no account and sees no notice; a write that fails is a bare **500**, so the page does not take the answer for kept. The answer is a record of kind `NOTICE_UNDERSTOOD` that `GET /api/v1/me` reads back (`notice`, "The login API" below), written at once through `UsageRecordRepository`, not through the usage queue. |
| `POST /api/v1/login`, `POST /api/v1/login/new-password` | A login by name and password, and its second step after a reset: public, but rate-limited and logged (answers: "The login API" below). |
| `GET /api/v1/me`, `POST /api/v1/logout`, `POST /api/v1/password` | Who is logged in, logging out, and changing the password: behind a login (answers: "The login API" below). |
| `/swagger/**`, `/redoc/**`, `/rapidoc/**`, `/swagger-ui/**` | OpenAPI UIs: behind a login, rate-limited and logged. |

- **`/health`** shows its details to the admin role only:
  - an admin login, an account with the admin role or the console admin key's, sees everything
    below;
  - every other caller, with no login, a member's or a trader's login, a forged one or an ended one, gets the
    verdict alone: `{"status":"UP"}`;
  - the verdict carries no `name` and no `details` key, not even as null;
  - `HealthReportJsonModule` leaves out what is null and puts `status` first, `details` second;
  - the mechanism is Micronaut's `endpoints.health.details-visible: AUTHENTICATED`, fed by
    `AdminPrincipalBinder`, which binds the endpoint's `Principal` argument only for a login with
    the admin role, since the service has no micronaut-security to supply one;
  - the deploy script reads the first top-level `status`, which the verdict alone keeps.
- **`/health`** reports:
  - UNKNOWN (no recompute attempted since the service started, whatever the kept collections date),
    UP (the latest recompute succeeded) or DOWN (the latest recompute failed, even after an earlier
    success), plus the `lastSuccessfulRecompute` timestamp;
  - while UNKNOWN it carries the run dates it has from the kept collections;
  - its findings start empty, so while UNKNOWN it carries none;
    - the one exception: an `Error` in the first recompute leaves it UNKNOWN, and the stock step that
      still runs then names its unknown items;
  - while UNKNOWN it carries no details where it has no date;
  - a scrape and a recompute are tracked independently, and a failed scrape does not block the
    recompute that follows it, so the `lastRun` detail also carries
    `lastSuccessfulScrape`/`lastScrapeFailure`/`lastRecomputeFailure` when present, telling "could
    not scrape" apart from "could not recompute";
  - a failed reading of the guild's stock is dated as `lastStockReadingFailure`, a date and no count, so it
    lists no finding, and it changes neither the verdict nor the other failure dates;
  - when the last run hit unknown catalog items, `unknownItemCount` and the distinct
    `unknownItemNames`, in German order, the unknown names of the newest kept reading of the guild's
    stock (`GuildStockReading`, an item as the game writes it, a blueprint with its ` (Plan)`) joined
    with those of the last recompute; the stock's names stay through a failed recompute and a failed
    reading and are replaced at each stock step, in memory only;
  - when an avatar's ledger could not be read, `failedAvatarCount` and `failedAvatarNames` naming it;
  - when the `RoundTripDetector` reported a trader good withdrawn and deposited again within 48
    hours, `roundTripCount` and `roundTrips` naming the avatar/item/quantity;
  - when it abstained rather than judge a pair because a deposited product's recipe is unread,
    `roundTripAbstentionCount` and `roundTripAbstentions` naming the avatar/item pair.
- **`/health`'s `lastSuccessfulRecompute` still advances on an avatar failure:** it reports that a
  recompute ran, not that every avatar's sums refreshed, and the failed names beside it carry that
  second question.
- **`/api/v1/admin/status`** answers `{lastUpdated, lastSuccessfulScrape, lastScrapeFailure,
  lastSuccessfulRecompute, lastRecomputeFailure, lastStockReadingFailure, unknownItemNames,
  failedAvatarNames, roundTrips, roundTripAbstentions, collectionRunningSince,
  nextCollectionFrom, collections}`:
  - `lastStockReadingFailure` is the instant the last failed reading of the guild's stock failed,
    `null` before one did, and the admin page shows it as „Letzter Fehler beim Lagerbestand“;
  - `collectionRunningSince` is the start of the collection that runs now, daily or by hand, else
    `null`;
  - `nextCollectionFrom` is the moment from which a start by hand is accepted, only while the hour
    after the last start has not passed and no collection runs, else `null`;
  - both keys come from one reading, so an answer carries at most one of them;
  - both are in memory and `null` again after a restart;
  - `collections` is the newest 14 collections the service kept, newest first (`[]` before the first), each
    `{startedAt, kind, endedAt, outcome, failedSteps, bankAdded, storageAdded}`:
    - `kind` is `DAILY` or `BY_HAND`;
    - `outcome` is `SUCCEEDED`, `FAILED`, `RUNNING` or `CUT_OFF`;
    - `failedSteps` names, in the order the steps run, `PROTOCOLS_NOT_READ`, `MOVEMENTS_NOT_STORED`,
      `FIGURES_NOT_RECOMPUTED` and `STOCK_NOT_READ` of a collection that ended;
    - `failedSteps` is empty for a collection that runs or was cut off;
    - a `SUCCEEDED` collection may name `STOCK_NOT_READ`;
    - the admin page words the codes of `kind`, `outcome` and `failedSteps`;
    - `endedAt` is the end kept, or, where none was kept and every step has an outcome, the moment of the
      stock step;
    - `endedAt` is `null` while the collection runs and for a cut-off one;
    - `bankAdded` and `storageAdded` are the movements the collection added to each ledger;
    - they are `0` and `0` for an ended collection whose protocols were not read or not stored;
    - they are `null` while it runs, and for a cut-off one unless it had stored its movements;
    - the row whose start is `collectionRunningSince` of the same answer is `RUNNING`, whatever it holds;
    - a row without an end is `RUNNING` also where its start is the running collection's, read again after
      the list, else `CUT_OFF`;
    - it is persisted, so it outlasts a restart;
  - `lastUpdated` is persisted: the meta store's last-completed-evaluation stamp, shown on `/admin`,
    not on the members' overview;
  - the five run dates (`lastSuccessfulScrape`, `lastScrapeFailure`, `lastSuccessfulRecompute`,
    `lastRecomputeFailure`, `lastStockReadingFailure`) come from the same `LastRunStatus` `/health` reads:
    - at the start each is the latest moment of a step with that outcome over all collections the
      service kept;
    - the cut-off collections count too;
    - so the dates outlast a restart;
    - each later run replaces them in memory;
  - the two name lists and the two round-trip arrays are in memory only, so they are empty again after
    a restart until the next recompute;
  - unlike `/health` it states the facts without deriving a verdict from them;
  - unlike `/health` it renders every key, `null` included, so a missing outcome is visible rather
    than absent; the two round-trip arrays are the exception: they serve `[]` rather than `null`
    when empty, like every other array on this endpoint;
  - `roundTrips` is `[{avatar, item, quantity}]` and `roundTripAbstentions` is `[{avatar, item}]`,
    both sorted by avatar then item, `item` being the catalog's `ingameName`.

## The login API

`POST /api/v1/login` takes the JSON body `{"name": …, "password": …, "next": …}` with an optional
`next` (`LoginController`, the use case `LogIn`, [architecture.md](architecture.md), "Logging in"):

- the name matches the avatar's:
  - in any capitals;
  - after surrounding whitespace is dropped;
  - after both are brought to Unicode NFC, so a decomposed umlaut matches the composed one, while
    `ß` and `SS` stay two names;
- the password is brought to NFC too and then matches only exactly;
- **the return target** (`ReturnTarget`) is the one rule where the member goes after the login: it
  answers `next` only when it is a path and query of this service, else `/`, the overview:
  - it starts with exactly one `/`, a backslash counting as a slash, both as written and after
    one percent-decoding;
  - it carries no control character;
  - anything else, a full address, `//…`, `/\…` and their percent-encoded forms included, and a
    missing `next`, give `/`;
- a right chosen password answers **200** `{"step":"logged-in","next":"<target>"}` and sets the
  session cookie
  `epc_session=<login>; Max-Age=604800; Path=/; HttpOnly; SameSite=Lax`, followed by `; Secure`
  where the request came over HTTPS through the reverse proxy:
  - the value is the signed login, which ends exactly 7 days after it was made;
  - `Max-Age` is relative, so no `Expires` is sent and the browser keeps the cookie whatever the
    service's clock reads;
  - `Secure` stands exactly when `ClientScheme` says the request came over HTTPS through the named
    reverse proxy ([architecture.md](architecture.md), "Layers & responsibilities (condensed)");
  - the same rule holds for every cookie the service sets: the login, the admin key's login, the
    new password after a reset, the password change and the logout;
  - a request over plain HTTP gets the cookie without `Secure`, so a login over plain HTTP still
    works ([risks.md](../risks.md));
- a right password the service issued answers **200** `{"step":"choose-new-password"}` and sets no
  cookie: a login is issued only together with a new password;
- an unknown name and a wrong password both answer **401** `{"refusal":"wrong-name-or-password"}`:
  - they take the same time, so the answer does not tell which names have an account;
  - a missing name or password counts as empty;
- a right password of an account that rests answers **403** `{"refusal":"resting"}` and sets no
  cookie (`RestingAccounts`, "Resting accounts" in the feature files):
  - the answer is the same for the chosen and for the issued password;
  - only the right password is told so, a wrong one gets the answer above;
  - a login made before the account came to rest stays valid until it ends;
- a body over 4 KiB, one whose length is not declared and one under any `Transfer-Encoding` or
  `Content-Encoding` is answered **413** before anything reads it (`LoginBodyLimitFilter`, filter
  order 6):
  - the paths it applies to are the login's, `/api/v1/password` and `/api/v1/usage/events`;
  - the limit is the size of the decoded body;
  - nothing here decodes;
- every error answer is a status with no body, so a malformed body is a bare **400** and an
  unexpected failure a bare **500** (`BareErrorResponseProcessor`); the cause stays in the log;
- the password check runs on the IO pool, like every controller.

`POST /api/v1/login/new-password` takes the JSON body
`{"name": …, "issuedPassword": …, "newPassword": …, "next": …}` with an optional `next`, the
second step after `choose-new-password` (`ChooseNewPassword`). Its checks run in this order:

1. the account exists, still holds the password the service issued, and `issuedPassword` is it:
   - otherwise **401** `{"refusal":"wrong-name-or-password"}`, the answer of a wrong password
     above;
   - the answer is the same for an account whose password was already chosen;
   - an account that rests is refused here before the new password is judged: **403**
     `{"refusal":"resting"}`, the issued password staying valid;
2. the new password is judged:
   - it keeps the password rule (at least 8 characters, among them a digit and a special
     character), else **400** `{"refusal":"breaks-the-rule"}`;
   - it differs from the issued one, else **400** `{"refusal":"same-as-before"}`;
3. then it replaces the issued password, and only while it is still the issued one:
   - the loser of two requests with the same issued password at once gets the answer of step 1;
   - the winner is answered as a right chosen password is: **200**
     `{"step":"logged-in","next":"<target>"}` and the session cookie.

- A refused choice changes nothing: the issued password still logs in to the second step.
- The same 4 KiB limit holds here too.
- The same IO pool holds here too.
- A missing field counts as empty here too.

**Changing the password.** `POST /api/v1/password` takes `{"currentPassword": …, "newPassword": …}`
under a login (`PasswordController`, the use case `ChangePassword`, [architecture.md](architecture.md),
"Changing the password"):

- a missing field counts as empty;
- the same 4 KiB limit holds as for the login (`LoginBodyLimitFilter`):
  - it holds for `POST /api/v1/usage/events` as well ("HTTP endpoints");
  - a report over it is answered **413**;
- the same IO pool holds as for the login.

The checks run in this order:

1. the login of the console admin key has no account: **403** `{"refusal":"no-account"}`;
2. the service checks the current password again, for a client that skips the page: a wrong or
   missing one is **400** `{"refusal":"wrong-current-password"}`;
3. the new password keeps the rule, else **400** `{"refusal":"breaks-the-rule"}`, and differs from
   the current one, else **400** `{"refusal":"same-as-before"}`;
4. then it replaces the hash (state `CHOSEN`), ends every login of the account made before and
   answers **204** with the cookie of a fresh login for this browser:
   - the fresh login ends when the login it replaces ends;
   - so the change keeps this browser logged in until then and ends the others;
   - the fresh login keeps the role of the login it replaces;
   - the change extends nothing and records no last login;
   - a login that another change ended while this one was being checked answers **401**, like any
     ended login;
   - such a change changes nothing: the hash is replaced only while the account's generation is
     still the login's;
   - a refused change changes nothing.

**Who is logged in, and logging out** (`SessionController`, both behind a login, else **401**):

- `GET /api/v1/me` answers `{"name":"Aurora","canChangePassword":true,"notice":true,"role":"member"}`: the
  account's name as the login names it, whether it can change a password, whether the notice about
  the usage records stands for it, and the login's role under the wire names of the admin page's
  accounts list (`RoleWireNames`: `"member"`, `"trader"`, `"admin"`):
  - `notice` is true while the account has no record of kind `NOTICE_UNDERSTOOD` (`UsageNotice`);
  - the console admin key's login has no account, cannot change a password and sees no notice
    (`{"name":"admin","canChangePassword":false,"notice":false,"role":"admin"}`);
- `POST /api/v1/logout` answers **204**:
  - the cookie is cleared, `epc_session=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax`, followed by
    `; Secure` where the logout request came over HTTPS through the reverse proxy;
  - the clearing line follows the logout request's own way: the service does not note which way a
    login came (author decision 2026-12-06, [open-questions.md](../open-questions.md));
  - that login ends at once: the service remembers its `jti` in memory until its expiry
    (`LogOut`);
  - so a copy of it opens nothing;
  - another login of the same account stays valid.

**The console admin key.** At every start the service logs exactly one line

```
Console admin key, valid until the next restart: <key>
```

with a new random key of 43 characters (32 bytes, Base64url without padding), so the machine's
operator always has an admin login, also before any account holds the admin role:

- the operator reads the line from the container's log (`docker logs <container>`) and logs in
  through `POST /api/v1/login` with the name `admin`, in any capitals, and the key as the password,
  answered like a right chosen password (**200** `{"step":"logged-in","next":"<target>"}` and the
  cookie);
- the key must be typed exactly, its capitals included; under any other name, or with any other
  password under `admin`, the answer is the wrong-password one above;
- the key's login has the admin role and no account, so it has no password to change:
  `/api/v1/login/new-password` refuses the name `admin` as a wrong password;
- the key lives in memory only:
  - it is never written anywhere but that line;
  - the next restart draws a new one;
  - the old key logs in no more;
- a member's account gets the admin role on the admin page, after the first collection has created
  the accounts (`POST /api/v1/admin/accounts/{name}/role`, "HTTP endpoints"):
  - the key's login gives the first one;
  - an account that holds the role gives it on;
  - the key gives it again should no account hold it;
- the operator may still give it by hand on the production database:
  - the statement is `UPDATE account SET role = 'ADMIN' WHERE name_key = '<the folded name>'`;
  - the trader role is given the same way with `'TRADER'`, the member role with `'MEMBER'`, and the
    table's `CHECK` (widened by `V9`) refuses any other value;
  - the role is a claim of the signed login, so it takes effect at that member's next login;
  - a change by hand ends no login;
  - a change on the admin page ends every login of that account.
