# 05: Build, Run, Deploy

## Build

- **Tool:** Gradle (Kotlin DSL, `build.gradle.kts`), `io.micronaut.application` plugin, Micronaut
  platform `4.10.3`, **Java 25** (Gradle toolchain, auto-provisioned via the foojay resolver),
  runtime Netty. Main class `…​.Application`. Build and test: `./verify all` (the one entry point,
  below), which wraps `./gradlew clean build --no-build-cache`.
- **Key deps:** Selenium 4.7.2, ORMLite-JDBC 6.1, sqlite-jdbc 3.41.2.2, flyway-core 11.20.3 (schema
  migrations), micronaut-openapi (Swagger/RapiDoc/ReDoc), `micronaut-management` (health endpoint +
  indicators), snakeyaml (not bundled by Micronaut 4). Test only: micronaut-test-junit5, JUnit
  5 (+ `junit-platform-launcher`), unirest-java 3.11.11 (used by `SmokeTest`), AssertJ 3.27.7,
  ArchUnit 1.4.1 (reads Java 25 bytecode).
- **Entry point / deployable:** the Gradle wrapper (`./gradlew`, distribution pinned in
  `gradle/wrapper/`) is the single entry point, no host toolchain needed beyond a JDK. Deployable
  is the application distribution (`./gradlew installDist` →
  `build/install/protocolParser/bin/protocolParser` + `lib/`), not a fat jar.
- **Build performance (`gradle.properties`):** `org.gradle.caching` and `org.gradle.parallel` are on,
  with `org.gradle.jvmargs=-Xmx3g -XX:MaxMetaspaceSize=768m` for the daemon that parallel execution
  needs. The local build cache (`~/.gradle/caches/build-cache-1`) is **shared by every worktree**:
  both compute the same cache key, so entries are portable, not path-bound. A fresh worktree at an
  already-built commit builds green in **11s** with `compileJava`,
  `checkstyle*`, `spotless*`, the `:frontend` tasks, `test` and `jacocoTestReport` all `FROM-CACHE`.
  Gradle stores an entry only when a task really *executes*, so a task that has stayed UP-TO-DATE
  since caching was enabled has nothing stored yet: the **first** cold worktree still runs it and
  only the next one hits. `~/.gradle` sits on a named Docker
  volume, so it survives devcontainer rebuilds (see [dev-environment.md](dev-environment.md)).
- **Wrapper integrity:**
  - `gradle-wrapper.properties` carries `distributionSha256Sum` next to `distributionUrl`;
  - the wrapper aborts if the downloaded distribution does not match, so a tampered or swapped
    distribution is refused;
  - bump both together on a Gradle upgrade;
  - take the new sum from `<distributionUrl>.sha256`, which Gradle publishes per distribution.
- **Warnings are errors:** every `JavaCompile` runs `-Xlint:all` and `-Werror`, except the throwaway
  probes' compile (below), so any compiler/lint warning fails the build. Excluded deliberately:
  `-serial` (obsolete `serialVersionUID` ceremony)
  and `-processing` (Micronaut/ORMLite/JUnit/ArchUnit annotations no processor claims, inherent to
  the stack, not our code). The code is otherwise warning-clean.
- **Java 25 native access:** Netty calls restricted `System::loadLibrary`, which the JVM warns
  about at boot (and will *block* in a future release). `--enable-native-access=ALL-UNNAMED` is set
  for the test JVM and baked into the distribution's start script (`applicationDefaultJvmArgs`), so
  both tests and the Docker runtime start clean and stay forward-compatible.
- **Formatting:** `config/eclipse/formatter.xml`, a single shared Eclipse JDT profile (tabs,
  `lineSplit=180`, empty bodies compact, enum constants one-per-line, method chains wrap
  one-per-`.` when >180, no blank before a method's closing `}`), is the source of truth for
  **VS Code** (`java.format.settings.url` + `…profile`), **Eclipse**, **IntelliJ**
  (Eclipse-formatter adapter) and the **Gradle build**.
  - Spotless applies it (`eclipse().configFile(...)`) plus `removeUnusedImports` + `importOrder`
    (java → external → `dev.schoenberg` → static last) + `trimTrailingWhitespace` +
    `endWithNewline`, wired into `check`: `./gradlew build` fails on any deviation;
    `./gradlew spotlessApply` fixes.
  - The **Gradle scripts** (`build.gradle.kts`, `settings.gradle.kts`, `frontend/build.gradle.kts`)
    are covered by a `kotlinGradle` block carrying the whitespace basics only:
    `leadingSpacesToTabs()` + `trimTrailingWhitespace()` + `endWithNewline()`. Deliberately *no*
    Kotlin formatter (ktlint/ktfmt): each of them indents with spaces while this codebase is
    tab-indented, and reconciling that needs an `.editorconfig`, which is declined (below).
  - VS Code does format + organize-imports on save (`.vscode/settings.json`); star imports are
    forbidden (`java.sources.organizeImports.starThreshold: 999999` → always explicit), which is
    how a new file stays wildcard-free while editing it.
  - The formatter wraps `if`-bodies but cannot *insert* `{ }`, and `removeUnusedImports` deletes
    imports but cannot *expand* `…*` (that needs type information, which Spotless has none of);
    always-braces and explicit imports are enforced separately by the Checkstyle gate
    (next bullet).
  - Universal whitespace basics (trim, final newline) are native VS Code `files.*` settings (no
    `.editorconfig`).
  - Formatter-engine decision (Eclipse JDT, single shared profile) recorded in
    [open-questions.md](../open-questions.md).
- **Linting, Checkstyle (single-purpose):** `config/checkstyle/checkstyle.xml` (the deliberately
  minimal Gradle/Checkstyle default path) holds two rules, `NeedBraces` and `AvoidStarImport`, each
  one enforcing something the formatter cannot express (it wraps `if`/`for`/`while` bodies but
  cannot *insert* `{ }`; it drops unused imports but cannot expand `…*`). Layout stays solely with
  the formatter; the two tools are disjoint (no rule lives in both, avoiding parallel upkeep).
  - Wired via the Gradle `checkstyle` plugin (toolVersion `10.21.0`, `severity=error`) into
    `check`, so `./gradlew build` fails on any braceless control statement and on any
    `import …*;` (both gates proven red before they landed: a deliberate braceless `if`, and the
    wildcard imports the tree carried until the commit before this one expanded them).
  - Same config drives the IDE: the **vscode-checkstyle** extension (`shengchen.vscode-checkstyle`,
    recommended via `.vscode/extensions.json`, auto-installed in the devcontainer) points at it
    (`java.checkstyle.configuration`) for live inline squiggles; the engine version there is the
    extension's own bundle (both rules are version-stable, so build and IDE need not pin the
    same engine).
  - The Checkstyle tasks run with an **empty classpath** (`classpath = files()`): the active rules are
    not type-aware, and the default classpath would drag `classes → processResources →
    :frontend:npmBuild` into every `pre-commit` run. The gate itself is unaffected, it still fails on a
    braceless `if` and on a star import, neither of which needs the classpath to spot.
  - Checkstyle only *reports*, no auto-fix; add braces via the redhat.java "Add braces" quick-fix
    and expand a star import with organize-imports on save (the IDE has the type information).
  - Stays scoped to these two gaps; a general linter stays out because it would overlap with the
    reviewer agent and a future Sonar-style static-analysis gate (backlog G6).
- **Frontend build (`:frontend` Gradle subproject):** a React/TypeScript SPA built with Vite, wired
  into the root build via a `frontendDist` Gradle configuration (`:frontend`'s `build/dist`
  consumed into `processResources` under `static/ui`, so the SPA ships inside the main jar; the
  login page is a second Vite build into `build/dist/login`, so it lands under `static/ui/login`,
  [frontend.md](frontend.md), "Build integration"). Node
  is pinned in `gradle.properties` (`nodeVersion`) and downloaded per-machine by the `node-gradle`
  plugin; `npm ci` installs from the lockfile. `npmBuild` feeds `assemble`; `npmTest` (Vitest) and
  `npmLint` (ESLint + Prettier) feed `check`, so `./gradlew build` gates the frontend too. Details,
  structure and conventions: [frontend.md](frontend.md).
- **Coverage, JaCoCo (report-only):** the `jacoco` plugin produces an HTML coverage report at
  `build/reports/jacoco/test/html/index.html`; `test` finalizes `jacocoTestReport`, so every
  `./gradlew build` regenerates it. No threshold is enforced (`jacocoTestCoverageVerification` is
  not wired): the report guides test work without gating a young suite (a threshold would come
  later with the static-analysis gate (backlog G6)).
- **Throwaway probes, `src/probe/java` (gitignored, on-demand):**
  - `./gradlew probe` compiles and runs that source set as a JUnit suite. Its compile and runtime
    classpath is the **test** classpath plus `sourceSets.test.output`, so a probe can use
    `@MicronautTest`, the `@MockBean` boot setup, `LoggerSpy`, `RawHttpClient` and the repository
    stubs exactly as a test does.
  - `probeAnnotationProcessor` extends `testAnnotationProcessor`: without it Micronaut's processor
    never runs over the probe and `@MicronautTest` finds no beans.
  - **Deliberately not wired into `check`/`build`**, and out of the format gates' reach
    (`spotless` `targetExclude`; `checkstyle.sourceSets` drops this one source set through a live
    `matching {}` view, so one added later is gated by default, and `check` never depends on
    `checkstyleProbe`, which would pull `compileProbeJava` in with it): a
    failing, unformatted or uncompilable probe leaves `./gradlew build` green, and `/src/probe/` is
    gitignored, so `git add -A` cannot commit one. That combination is what makes a leftover probe
    harmless hygiene instead of a step in the review gate (decision in
    [open-questions.md](../open-questions.md)).
  - JVM args and the JUnit platform come from the shared `tasks.withType<Test>` block, so `probe`
    boots with `--enable-native-access=ALL-UNNAMED` like `test`; `forkEvery` stays unset here too.
  - `compileProbeJava` drops `-Werror` (it keeps `-Xlint:all`): a probe measuring a deprecated API is
    a normal probe, and the task reaches no `build` graph, so nothing else loosens.
  - The task pins `failOnNoDiscoveredTests` (Gradle 9.5.1 defaults it to `true`; pinned so a default
    flip cannot re-open the hole), so a run that discovers **no** test fails instead of reporting a
    green one nobody ran. It is task-scoped: a `@Test`-less class beside a discovered sibling still
    passes, and an empty `src/probe/java` leaves the task `NO-SOURCE` for Gradle to skip.
  - `./gradlew clearProbes` deletes `src/probe` with everything in it, so a falsifier agent gets rid
    of its own probes without ever running `rm` (the `rm` rule keeps no exception, handbook §7);
    nothing under `src/probe/` is reviewed or shipped.
- **Dependency vulnerability scan, Trivy (on-demand):**
  - `./gradlew vulnScan` generates a CycloneDX SBOM of the resolved dependency graph
    (`org.cyclonedx.bom` plugin → `build/reports/cyclonedx/bom.json`) and scans it with **Trivy**
    (`trivy sbom`), printing the CVE report to the console.
  - Also `dependsOn` a `:frontend:vulnScan` task that scans the npm dependency graph directly
    (`trivy fs --scanners vuln --skip-dirs node_modules .`, picking up `package-lock.json`); one
    `./gradlew vulnScan` covers both dependency graphs.
  - Trivy pulls its vulnerability DB from an OCI registry on first run (small, fast, no account or
    API key) and caches it under `~/.cache/trivy`.
  - Non-gating by default: without `vulnScan.failOnSeverity` neither task ever fails. Both stay
    on-demand, not wired into `build`/`check` (gating belongs to CI/delivery, never the local
    build).
  - Dependabot's version updates do not reach the Gradle graph: `.github/dependabot.yml` has no
    `gradle` ecosystem (its ecosystems: "CI / dev environment" below).
  - **Tunable params → `gradle.properties`** (committed, central): `vulnScan.failOnSeverity` is a
    comma-separated Trivy severity list (e.g. `HIGH,CRITICAL`); when set, both tasks report only
    those severities and exit non-zero on a finding (a CI/delivery gate, since the scan never runs
    in `build`). Absent/blank = report-only. The scan needs no secrets; the `*.local.*` gitignore
    rule stays in place for future ones.
  - **Toolchain:** the `trivy` binary comes from the devcontainer feature
    `ghcr.io/dhoeric/features/trivy` (present after a container rebuild; any `trivy` on the `PATH`
    works, e.g. from the [official install script](https://trivy.dev/latest/getting-started/installation/)).

## The verify script (the one entry point)

`./verify`, a committed POSIX-sh script at the repo root, is what developers, agents and the git
hooks call; Gradle is the roof underneath it and drives the frontend's npm tasks (`:frontend:npm*`),
so the script needs no second stack of its own.

| Subcommand | Runs | Who calls it |
|---|---|---|
| `./verify format` | `./gradlew --quiet --console=plain spotlessCheck checkstyleMain checkstyleTest` | `hooks/format-gate`, on every commit-path hook |
| `./verify focus <path>` | a `frontend/` path → `npm test -- <path>` (Vitest) in `frontend/`; a `src/test/resources/features/*.feature` path → the acceptance suite with `-Dcucumber.features=<path>` and every tag; a `src/main/` or `src/test/` path → `./gradlew test --no-build-cache --tests <class>`; any other path is a usage error (exit 2) | the TDD inner loop; the falsifiers' counter-tests |
| `./verify bdd` | the acceptance suite (`--tests '*RunAcceptanceScenariosTest'`) with `-Dcucumber.filter.tags='@wip'`; no `@wip` scenario is a clean pass | the TDD loop while the scenarios are still tagged |
| `./verify all` | `./gradlew clean build --no-build-cache --console=plain` (Java and frontend tests, lint, format, the armed scenarios), then the count of `TEST-*.xml` under `build/test-results/` | before every gate, after every rebase |
| `./verify outdated` | refuses, since no Gradle freshness task is installed; Dependabot's ecosystems: "CI / dev environment" below | the modernisation track, on demand |
| `./verify vuln` | `./gradlew vulnScan` (Trivy over both dependency graphs, below), report-only | on demand; gating is a delivery decision |
| `./verify stop` | `./gradlew --stop` against the worktree's own daemon registry | after a batch of builds; before the worktree is removed; it returns before the daemon has exited |

- Exit code 0 or 1; a usage error exits 2. A relative `focus` path resolves against the caller's
  directory. `all` prints the executed test-class count, so a cached or skipped run cannot pass as a
  green one ([testing.md](testing.md), "Proving a run really executed").
  - `stop` takes no lock and works without `./gradlew`; it exits 0 where nothing runs.
- `focus`, `bdd`, `all` and `vuln` take the machine-wide lock `/tmp/epc-build.lock` (`flock`) once
  their arguments and tools have checked out, and hold it until the run ends, so only one of them
  runs on the machine at a time (a gate build beside another failed its frontend stage, decision
  2026-09-30). A later one prints `[verify] waiting for /tmp/epc-build.lock: …` and waits its turn;
  `format`, which the commit hooks run, `stop` and `outdated` never wait.
  - A run started inside a process that already holds the lock (`flock /tmp/epc-build.lock
    ./verify …`, or one `./verify` run under another) finds the held descriptor among the ones it
    inherited (`/proc/<pid>/fdinfo` lists its lock) and goes on instead of waiting for itself.
    - It finds the descriptor only where every process in between kept it open: a program that
      closes inherited descriptors (Python's `subprocess` by default, a JVM) makes the inner run
      wait for the outer one for good.
  - Where `flock` or `/proc/<pid>/fdinfo` is missing, the script prints one note and runs without
    the lock.
  - The file is opened for reading only, so one that another user (a root session) created still
    serves; an unreadable one stops the run with `[verify] cannot read …`, exit 1.
  - The run that took the lock releases it when it ends, also where a process it started lives on
    with the descriptor.
  - A HUP, INT or TERM releases it once the foreground tool has ended; the run then ends by that
    same signal.
  - A run killed by `SIGKILL` leaves the lock to the processes holding the descriptor, until the
    last of them ends.
  - `fuser -v /tmp/epc-build.lock` lists every process that has it open, holders and waiters
    alike.
  - The lock serializes the runs of one container.
    - Why: each container has its own `/tmp`, so two containers hold two locks.
  - Never delete the file while a build runs: the next run would start beside the holder. A run that
    waited on the deleted file notices and queues on the new one.
  - A direct `./gradlew` or `npm` run takes no lock.
- Every Gradle run the script starts appends `-Dorg.gradle.daemon.registry.base="<worktree>/registry.local.d"`
  to `GRADLE_OPTS`, after the caller's own options and quoted, since `gradlew` splits the variable
  at spaces: the worktree's daemons register only there (gitignored by `*.local.*`, outside `build/`
  so `clean` leaves a running daemon's registry alone), and a `stop` reaches no other worktree's
  build or commit hook. Gradle starts no daemon on a relative registry path (`Cannot convert
  relative path … to an absolute file`), so `gradle.properties` cannot carry it; a direct
  `./gradlew` run still registers in the shared `~/.gradle/daemon`.
- The `test` task forwards `cucumber.filter.tags` and `cucumber.features` into the test JVM and
  relaxes `failOnNoDiscoveredTests` for exactly those runs; `junit-platform.properties` holds the
  default filter `not @wip and not @characterization`.

## Git hooks (local enforcement)

The repo ships the process template's POSIX-sh hook suite in `hooks/`, activated via
`core.hooksPath` (hooks are **not** shared by clone). Ensure they're active, and that a push
without a refspec fails (`push.default`, handbook §7), with:

```sh
git config core.hooksPath hooks
git config push.default nothing
```

The devcontainer `postCreate` runs both automatically, but only on the **next container
rebuild** (the devcontainer image is built outside the devcontainer; see
[dev-environment.md](dev-environment.md)), so run them once by hand in an existing checkout. The
path is relative on purpose: git resolves it against the worktree it runs in, so every worktree is
gated by its own `hooks/`.

**Commit from inside the devcontainer.** A session on the Windows host fails the format leg:
`./verify format` runs Gradle, which the host does not have.

The mechanics of the suite (which hook refuses and which records, the breach record and the stamp,
what `content-gate` scans per language family) live in [`hooks/README.md`](../../hooks/README.md).

This project's configuration and legs on top of the shipped suite:

- **`content-gate` config block:** production source is `src/main/` and `frontend/src/` (a
  `*.test.*` file or anything under `src/test/` counts as test, so a test may carry a non-secret
  test token); the host-path allowlist admits `/home/vscode/` (the devcontainer user) and
  `/home/app/` (the production image's application home); no `print_allow_paths` (nothing here has
  stdout as its interface). The comment scan covers every extension the gate lists, so beside
  `.java`, `.ts` and `.tsx` an added comment line in `build.gradle.kts` is refused too; the
  existing stock stands until a commit edits it. Known residue: a TypeScript regular-expression
  literal containing `//`.
  - `comment_exempt_dirs` names `stacks/`, `agent/` and this project's `deploy/` and `release/`,
    plus `gate/` and `land/`: their scripts keep their comments (handbook §3).
  - `email_allow` keeps the shipped value ([`hooks/README.md`](../../hooks/README.md)).
  - A test source is exempt from the quoted credential scan, so a test may carry a test password;
    the unquoted password value of a test's `.properties` or `.yml` file is still refused, and a
    quoted one in a test config file is not scanned (named limit, `hooks/README.md`).
  - What counts as a test source is defined in [`hooks/README.md`](../../hooks/README.md), at the
    production-source bullets.
- **`commit-msg`:** the ticket-key leg is off (`ticket_key_re` empty); the project has no ticket
  system ([open-questions.md](../open-questions.md)).
- **`sync-main`:** `landing_model` is `hub`.
- **`pre-push`:** `branch_prefix` is `claude/`, `mainline` is `main`.
- **`format-gate`:** calls `./verify format` (above) whenever the wrapper is present and
  executable; a throwaway repository without one commits, which is what lets `hooks/self-test`
  stub it.
- **The self-test legs** live in `hooks/self-test-legs`, which `pre-commit` and `pre-applypatch`
  call; each leg runs the self-test of a copy of the staged tree, never the work tree's.
  - A commit that leaves nothing of the folder in the index skips its leg; a link staged at the
    folder refuses.
  - This project's `deploy` and `release` legs are two `run_leg` calls at its end
    ([`hooks/README.md`](../../hooks/README.md), "Adding a leg").
- **The deploy leg:** whenever a commit touches `deploy/`, `sh deploy/self-test` must exist and
  pass, the same shape as the `hooks/` and `stacks/` legs, so neither a weakened deploy check nor
  its deletion can land; `hooks/self-test` holds the leg's cases.
- **The gate leg:** whenever a commit touches `gate/`, `sh gate/self-test` must exist and pass, the
  same shape, so neither a weakened gate dossier check nor its deletion can land
  ([multi-agent-playbook.md](multi-agent-playbook.md), "The gate dossier"); `hooks/self-test`
  holds the leg's cases.
- **The release leg:** whenever a commit touches `release/`, `sh release/self-test` must exist and
  pass, the same shape, so neither a weakened release comparison nor its deletion can land
  ([testing.md](testing.md), "1:1 against the production instance"); `hooks/self-test` holds the
  leg's cases.
- **The land leg:** whenever a commit touches `land/` or `.github/workflows/land.yml`,
  `sh land/self-test` must exist and pass, the same shape, so neither a weakened landing nor its
  deletion can land ("The landing workflow" below); `hooks/self-test` holds the leg's cases.
  <!-- MODULE agent-seat -->
  - It needs `jq`, so a host without it commits such a change in the container.
  <!-- /MODULE agent-seat -->
- **The agent leg:** whenever a commit touches `agent/`, `sh agent/self-test` must exist and pass,
  the same shape, so neither a weakened agent tool (the shell-shape guard, `agent/push`,
  `agent/gh`, `agent/github-token`) nor its deletion can land
  ([dev-environment.md](dev-environment.md), "Where agents run"); `hooks/self-test` holds the
  leg's cases.
  <!-- MODULE guard -->
  - It needs `python3` 3.9 or newer for the shell-shape guard
    ([dev-environment.md](dev-environment.md), "Python for the guard"), so a host without one
    commits such a change in the container.
  <!-- /MODULE guard -->
  <!-- MODULE agent-seat -->
  - It needs `jq` and `openssl` too, and refuses without them before any case runs.
  <!-- /MODULE agent-seat -->
- **The agent image leg:** whenever a commit touches `.devcontainer/agent/`,
  `sh .devcontainer/agent/self-test` must exist and pass, as for `agent/` above, so neither a
  weakened agent image nor its deletion can land ([dev-environment.md](dev-environment.md), "The
  agent image"); `hooks/self-test` holds the leg's cases.
  <!-- MODULE agent-seat -->
  - It needs `git` and `ssh-keygen`, and refuses without them before any case runs.
  <!-- /MODULE agent-seat -->
<!-- MODULE agent-seat -->
- **`hooks/pre-push`** gates every push, the author's and an agent's alike: what it refuses and its
  limits, [`hooks/README.md`](../../hooks/README.md), `pre-push`.
<!-- /MODULE agent-seat -->
- **The SHARED-section leg** compares `CLAUDE.md` with `agent-entry-template.md` whenever a commit
  touches either, and the wrapper has to record the template's version ([README.md](README.md),
  step 0).
- **`hooks/self-test`** proves all of it blocks (history asserted, never printed text) and runs on
  every commit that touches `hooks/`; it needs no Gradle, so a host session can run it:
  `sh hooks/self-test`.

`--no-verify` bypasses the hooks; reserve it for a genuine emergency on the author's word. The hooks are a git-level
safety net complementing the harness-level checks (`.claude/`); the full `./verify all` (with
tests) remains the gate for landing on `main`.

## The landing workflow (`/land`)

The author lands a reviewed strand by commenting `/land <sha>` on its pull request; the workflow
pushes exactly that commit onto the target as a fast-forward (handbook §7, the review gateway). The
author has set it up, as the author states it, and a missing piece fails the run before any push:

- the App with its key in the environment `landing`;
- the App's repository permission "Workflows: Read & write";
  - Why: the landing token carries it ("Credential" below).
- the App as a bypass of the `main` and `agent-namespace` rulesets ([git-state.md](git-state.md),
  "What GitHub enforces");
- `LAND_TARGET`, which reads `main`.

- **Pieces:** `.github/workflows/land.yml` (trigger, token, fetch), `land/land` (every decision),
  `land/github-api` (the REST calls), `land/self-test` (one case per rule, run against a local bare
  remote and a stubbed API; `sh land/self-test`, no network, needs `jq`).
- **Trigger:** `issue_comment`, created. GitHub runs that event with the workflow file and `land/`
  of the default branch, so a `claude/` branch cannot rewrite the landing it is landed by; the job
  fetches `land/` from `github.sha`, the default branch's head, never from the pull request.
- **It ignores, with no answer,** a comment that is not new, not on a pull request, not by the
  repository owner, not a `User`'s, or posted through an app (`performed_via_github_app` set: an
  agent's comment through the Claude GitHub App in the owner's name).
  - A `/land` followed by a no-break or other Unicode space passes the job's `if` and is then
    ignored with no answer.
- **It lands only when all of these hold**, and answers every refusal of the owner's command on the
  pull request:
  - the run is the workflow run's first attempt (`GITHUB_RUN_ATTEMPT` is 1);
    - Why: a re-run replays the stored comment under the first run's `land/`, so it is refused and
      asks for a new `/land`.
  - the `branch_prefix` line of `land/land` is not empty;
  - the comment reads `/land`, one space and all 40 lowercase hex digits, on one line;
    - Why: an agent can craft a second commit sharing a short prefix, so a prefix is refused.
  - nothing follows the digits but ASCII white space;
  - the pull request is open, its head branch matches `claude/<topic>`, passes
    `git check-ref-format`, lives in this repository and is not the target, and its base is the
    target;
  - the head commit is the commented SHA, and the fetched branch still holds it;
  - every check run on the head is completed as success, neutral or skipped, and the combined
    status is success where any status exists;
    - the check runs fit on one page of 100, and an answer of the wrong shape is refused as
      unreadable;
    - a head with no check run lands while the `required_check` line of `land/land` is empty (CI
      with a named check: **A4**);
  - the target is an ancestor of the head.
- **It then** runs `git push origin <sha>:refs/heads/<target>` without force, deletes the head
  branch leased on `<sha>` (a branch that moved after the landing is kept and named), and answers
  with the result. Tags are never pushed.
- **An answer that names check runs** reduces each name to letters, digits, spaces and `._()+-`
  inside a code span.
  - Why: a run's name carries no landing line, mention or link into the App's answer.
- **Target:** the repository variable `LAND_TARGET`, `claude/land-probe` or `main`; any other value
  refuses. `claude/land-probe` is the probe: with `LAND_TARGET` set to it, a pull request based on
  it proves the workflow end to end without touching `main`.
  - An unset or empty `LAND_TARGET` stops `land/land` with exit 2 before it reads the event, so the
    pull request gets no answer.
- **Required check:** the `required_check` line of `land/land`, empty until the CI that builds every
  pull request head names one (**A4**).
  - The run must come from the app `required_check_app` names, `github-actions`.
  - A named limit: a workflow the seat pushes on a strand's branch runs as `github-actions` too and
    can post a run of that name.
  - `required_check` names the pipeline's last job.
    - Why: `land/land` reads only the runs that exist when the command runs.
- **The owner's comments pass the app check** from the browser and from GitHub Mobile.
  - Both carry an empty `performed_via_github_app`.
- GitHub marks a pull request landed this way as merged.
- **Credential:** a token minted by `actions/create-github-app-token` (pinned by commit) from an
  author-owned GitHub App, repository variable `LAND_APP_CLIENT_ID` and secret
  `LAND_APP_PRIVATE_KEY`, both in the environment `landing`, whose deployment branch rule admits
  `main` alone: a workflow running from a `claude/` branch never reads the key. The App passes the
  `main` ruleset only as its bypass, which is the author's to grant ([git-state.md](git-state.md),
  "What GitHub enforces"). The workflow's own `GITHUB_TOKEN` gets no permission. git
  authenticates through an `http.extraheader` passed in `GIT_CONFIG_*` variables and masked in the
  log, so no credential sits in a remote URL.
  - The token carries the App's Workflows write permission: `land.yml` mints it with
    `permission-workflows: write`.
    - Why: GitHub refuses an App's push that changes `.github/workflows/` without it.
  - A named limit: the bypass covers each whole ruleset, so the App's token could force-push or
    delete `main`; only `land/land` keeps its push a fast-forward.
  - `land/github-api` hands the token to curl in a header file of mode 0600, never on a command
    line.
- **Serialized:** one landing at a time.
  - The job, not the workflow, joins the group `land`.
    - Why: a comment that is no `/land` cancels no waiting landing.
  - GitHub keeps one job waiting and cancels an older waiting one for a newer one.
  - Any owner comment that starts with `/land`, in any case, passes the job's `if`, so a waiting
    `/land` it replaces is commented again.
  - A waiting landing whose base the first one moved is refused as not a fast-forward.

## Run via Docker (primary path)

- **`Dockerfile`** is multi-stage:
  - *build stage* `eclipse-temurin:25-jdk`: copies `frontend/`, `gradle.properties` (needed for
    the pinned `nodeVersion`) and **`config/`** alongside the Java sources, then runs
    `./gradlew clean check installDist` (not `clean test installDist`: `test` matches nothing
    under `:frontend`, so `check` is what gates the image on the frontend's tests and lint too).
    `config/` is not optional: `check` runs Checkstyle and Spotless, which read
    `config/checkstyle/checkstyle.xml` and `config/eclipse/formatter.xml`, and both fail the image
    build with "Unable to create Root Module" / "File signature can only be created for existing
    regular files" when the directory is missing.
  - The build stage has **no Gradle cache**, so every image build downloads the Gradle distribution
    and all dependencies again (measured: ~4 min for the Gradle leg alone). The wrapper makes
    exactly **one** download attempt with a 10 s read timeout, so a slow network fails the build
    with `Downloading …/gradle-9.5.1-bin.zip failed: timeout (10000ms)` / `Attempt 1/1 failed`.
    That is transient: repeat the build.
  - *runtime stage* `selenium/standalone-firefox:109.0` (Firefox + geckodriver for the `DOCKER`
    browser mode) with the **JDK 25 copied from the build stage** (Ubuntu base has no
    openjdk-25), the distribution copied to `/opt/protocolParser`,
    `ENTRYPOINT /opt/protocolParser/bin/protocolParser`, `WORKDIR /` so the SQLite path
    `database/temp.sqlite` resolves against the mounted `/database`. The image holds **no secret**:
    the Evergore login arrives as environment variables at `docker run`.
  - `.dockerignore` keeps the build context lean: excludes DBs / the gitignored benchmark, plus
    `frontend/node_modules`, `frontend/build` and `frontend/.gradle`.
- **`buildAndRun.bat`** (gitignored, machine-specific): `docker build` → `docker run -p 8080:8080
  -v "<host>/database:/database"`. The container serves on **8080** and persists SQLite to a
  mounted host `database/` dir. Being gitignored, it cannot carry the tagging rules: the image tag
  and the OCI labels it has to pass are specified in "Versioning & release tags" below.
- *Note:* the production image **can** be built from inside the devcontainer: the
  `docker-outside-of-docker` feature puts a `docker` CLI on the host daemon. When a
  `.devcontainer/` change takes effect: [dev-environment.md](dev-environment.md), "The devcontainer
  (`.devcontainer/`)". The new-stack **app behaviour is verified 1:1** by the scripted
  comparison of the release against its predecessor on snapshot copies (see testing.md, "Scripted
  comparison").
- **Build context vs. mount source (the devcontainer trap):** the two are resolved by *different*
  filesystems. The **build context** is read by the `docker` CLI, so `docker build .` inside the
  devcontainer sends the devcontainer's files and works as expected. A **`-v` source** is resolved
  by the **daemon**, which does not know the devcontainer's `/workspaces/...` paths: it silently
  creates a new empty directory there instead of failing, and the app then starts against an **empty
  database** and begins collecting from scratch. So from the devcontainer the mount source must be
  the workspace path **as the Docker host sees it** (a Windows path here), and the pre-flight check
  below is not optional.
- **The runtime does not run as root:** `selenium/standalone-firefox` runs as `seluser`, **uid 1200**.
  The mounted `database/` directory *and* `temp.sqlite` inside it must be writable by that uid, or
  SQLite cannot write. A directory created by another user (the devcontainer's `vscode`, uid 1000,
  writes `755`/`644`) is readable but not writable, which is why the check below writes rather than
  reads.

## Versioning & release tags

- **One number in three places:** `version` in `build.gradle.kts` is the source, the git tag is
  `v<version>`, the image tag is `evergore-protocol-collector:<version>`. So a running container's
  image tag names its source commit: `git checkout v<that tag>`.
- **The image name is lowercase and therefore not `rootProject.name`:** a Docker repository name may
  not contain uppercase letters (`invalid tag "protocolParser:…": repository name must be
  lowercase`), so the image is named `evergore-protocol-collector` after the repository, while the
  Gradle project and the distribution keep `protocolParser` and the container on the home server
  runs as `epc`.
- **SemVer, no `-SNAPSHOT`:** nothing is published to an artifact repository, so a snapshot suffix
  would gate nothing. `version` holds the number of the **next** release, and the commit that sets
  that number only *declares* it. One version commit per release.
- **The tagged commit is the released state, not the version commit:** the tag goes on the commit
  the deployed image's `revision` label names (read it off the container, "Which stand is
  running?"). That is the tip of `main` at release time, the stand that passed the release gate
  (green `clean build --no-build-cache`, buildable image, the scripted 1:1 comparison in
  [testing.md](testing.md)), with two exceptions:
  - the release's own documentation landed after it, as at `0.2.0`, where the deployed revision
    sits a few `[doc]` commits behind the tip;
  - the author deploys the gated tip although `main` moved on during the gate, as at `0.3.0`
    (decision 2026-10-13).
- **The version commit may sit far behind the tagged commit** and carry none of the released state.
- **Tagging the version commit instead would name a stand nobody built or ran.**
  - At `0.1.0`, the version commit carries a broken image build and credential handling the release
    replaced.
- **Consequence: a build off an untagged `main` commit is not identified by its version alone**
  (between releases `version` still names the release being prepared). Such a build is tagged
  `evergore-protocol-collector:<version>-<short sha>`; a **bare**
  `evergore-protocol-collector:<version>` tag is reserved for the tagged release commit, so it
  always means exactly one source state.
- **Tagging is the author's act at release time, on the released tip** (agents document it, never
  run it):

  ```sh
  git tag -a v0.2.0 -m "Release 0.2.0"
  git push origin v0.2.0      # tags are the author's to push, like main
  ```

  Annotated, not lightweight, so the tag carries its own author and date.
- **The image build bakes version and commit in as OCI labels.** `buildAndRun.bat` is gitignored and
  machine-specific, so this is the contract it implements:

  ```sh
  docker build -t evergore-protocol-collector:<version> \
    --label org.opencontainers.image.version=<version> \
    --label org.opencontainers.image.revision=$(git rev-parse HEAD) .
  ```

  The labels answer "which stand runs" even for an interim image, where the tag alone cannot. The
  base image contributes an empty `authors` label of its own; ignore it.
- **Never delete the previous release's image** on the home server: it *is* the rollback target.
  `docker image prune -a` and `docker rmi` on the old tag remove the ability to roll back.

## Release & deploy

The release checklist and the one exception to delivering only CI-produced artifacts. The steps
live in "Versioning & release tags" above and in "Which stand is running?" and "Deploy to the home
server" below.

**The release checklist, in order**

1. Gate: the release revision is green in `./verify all`, and its image builds ("Versioning &
   release tags", the release gate).
2. Dry run: `deploy/epc-deploy deploy --dry-run` ("Deploy to the home server").
3. Rehearsal of the deploy and the rollback ("Deploy to the home server", "Rehearsing on the work
   machine").
4. Release comparison of the previous release against the candidate ([testing.md](testing.md),
   "Scripted comparison").
5. Rollback statement: what a rollback moves back, for the one step it was proven on ("Deploy to
   the home server", step 7).
6. Deploy, behind the pre-flights of `deploy/epc-deploy` ("Deploy to the home server", the
   "Order" bullet).
7. Verify ("Deploy to the home server", step 6).
8. Tag, the author's act ("Versioning & release tags").
9. The running state recorded in a trailing `[doc]` commit ("Which stand is running?").
10. The cut of the two dated logs, in the release's trailing `[doc]` strand (author decision
    2026-12-04): the rows the intros of [open-questions.md](../open-questions.md) and
    [process-learnings.md](../process-learnings.md) let go move verbatim into their archives.
    - Why: the logs grow with every strand, and every session reads them at its start.

**Delivering without CI**

- The default is handbook §7's rule: deliver only CI-produced artifacts ("Always able to build,
  not always allowed to deliver").
- The project has no CI and no registry, so it ships an image built on the work machine, and only
  when all three hold:
  - it was built from a revision that passed the release gate;
  - it carries the version and revision labels ("Versioning & release tags");
  - after the transfer, its layer digests and those labels are compared on both machines before
    the running container is touched ("Deploy to the home server", step 4).

**Schema changes expand only**

- The new column or table goes beside the old, never in its place (`V4`'s `timeStampEpochMillis`
  beside `timeStamp`, "Schema migrations (Flyway)" below).
- The release writes both, the old exactly as the previous release writes it.
- At every start the new release fills each value the new still lacks from the old.
- The old goes later as its own backlog row, once the release is stable (as the row that drops the
  old timestamp columns, **D26**).
  - Why: while the old stands, the previous release stays a working rollback target.

## Which stand is running?

```sh
docker inspect --type container -f '{{.Config.Image}}' epc
docker inspect --type container -f '{{index .Config.Labels "org.opencontainers.image.version"}} {{index .Config.Labels "org.opencontainers.image.revision"}}' epc
docker images evergore-protocol-collector    # which tags are available to roll back to
```

- **The home server runs `0.5.0`** since 2026-12-04, its deploy finished at 12:19 UTC (image
  revision `bf67da5`).
  - `pre-0.5.0`, the `0.4.0` image, is the rollback target.
- The container runs under the fixed name **`epc`** on the home server (see the deploy steps), so
  every command here and in the rollback needs no container id. The image keeps the long name; only
  the container is short.
- **`--type container` is not decoration.** `docker inspect` resolves a name against containers
  **first and images second**, and the home server has an *image* named after the service too. So a
  typo'd or renamed container does not fail: the command answers about the image and looks like a
  valid reply. The tells are an **empty** `.Config.Image` and an `.Id` carrying a `sha256:` prefix
  (a container's `.Id` is bare hex). Cost a snapshot in the `0.1.0` deploy: the `stop` that should have
  preceded it failed with `No such container` while the inspect before it had "answered".
- `.Config.Image` is the reference the container was **started with** (a name, possibly untagged);
  `.Image` is the resolved image **ID**. Read the first to learn what it claims to run, the second
  when you need something `docker tag` can take.
- The `revision` label is the authoritative answer: it is a commit sha and survives any tag
  confusion. An image built before the labels existed reports empty labels; that alone dates it as
  pre-`0.1.0`.
- On a host where the invoking user is not in the `docker` group, every command in this file needs
  `sudo`. Being in the group is not enough on its own: the user's Docker CLI context can point at
  another engine (Docker Desktop's `desktop-linux`), and `sudo docker` always reaches the system
  engine. Check with `docker context show`, or stay with `sudo`.

## Deploy to the home server

`deploy/epc-deploy` drives a release from the work machine over ssh. The numbered steps below are
its specification: each check it carries is there because that step once failed silently.

```sh
EVERGORE_CREDENTIALS_USERNAME=… EVERGORE_CREDENTIALS_PASSWORD=… \
  EVERGORE_SECURITY_API_TOKEN=<any non-blank value> \
  deploy/epc-deploy deploy --host <host> --ssh-user <user> --container <name> \
  --database-dir <the directory mounted at /database> --image evergore-protocol-collector:<version>
```

- **The check after the start (step 6) speaks both releases:**
  - `/api/v1/avatars` without a login or a token answers 401 on both;
  - the check then reads the console admin key off the container's log (`docker logs`) on the
    host:
    - where the log announces one (0.5.0 on):
      - it takes only a key that stands whole, 43 Base64url characters;
        - Why: a half-written announcement holds no key yet;
      - a half-written key takes the no-key path;
      - it logs in with it as `admin`;
      - it checks `/` and `/api/v1/avatars` with that login, each for 200;
    - where it announces none (0.4.0, the way back), it checks `/` and
      `/api/v1/avatars?token=` for 200;
    - where `docker logs` fails, the log is unreadable, not a log without a key: the deploy fails;
      - the failure names the unreadable log;
  - an answer in none of `no-key`, `unreadable-log` or three HTTP codes fails the deploy;
  - the failure names that answer;
  - a check that can make no temporary directory writes nothing;
  - the check answers `no-directory` in that case;
  - the key travels only through a pipe, a variable of the host's shell and a 0600 curl config;
  - the check removes the directory that holds the curl config when it ends and on a hangup, an
    interrupt, a termination or a broken pipe;
  - every curl of the check ends after 30 seconds;
  - the key reaches no command line and no output of the deploy;
  - a refused login fails the deploy;
  - the failure names a refused login with its status;
  - the failure prints the way back like every other failure after the replacement.

- **Nothing machine-specific is committed:** host, ssh user, container name, mount directory, image
  tag and the three secrets are parameters or environment variables, and a missing one stops the run
  before it reaches any machine. The repository is public.
- **`--backup` and `--database-file` are file names, not paths.** They are concatenated onto the
  mount directory, so a value carrying a slash or a `..` would let a rollback copy a file from
  outside the mount over the live database.
- **The secrets never enter a command line** on either machine: they travel over the ssh channel
  into a 0600 file on the host and are removed again once the container is up (step 5).
- **`--dry-run` is a rehearsal, not a print-out.** Every read really runs: container, port, policy,
  mount, and the write probe, which appends nothing. Every mutation is printed with its resolved
  arguments and skipped. The probe uses the image already on the host, since the release image has
  not been transferred.
- **Order:** build with the labels → read the running container → check the ssh user's access to
  the database → transfer and compare layers and labels → secure the rollback tag → mount
  pre-flight → prove the stop → back up → replace → verify.
  - A refusal before the transfer ends saying that nothing was transferred or stopped.
- **Rollback** is `deploy/epc-deploy rollback … --image <the pre- tag> --backup <name> --yes`. The
  deploy prints that exact line both when it finishes and when it fails; the rollback prints what
  each of its two halves means (step 7) and refuses without `--yes`.
- **The verification runs over ssh against `localhost:<published port>`**, so it does not depend on
  the work machine reaching the service. It does not prove the externally forwarded path.
- **`deploy/self-test` proves the checks still bite.** `docker`, `curl` and `ssh` are stubs and a
  real file stands in for the database; each check gets a good state that passes and a faked bad
  state that fails the run before it can do damage. Assertions read the journal of commands that
  reached the remote, the bytes of that file and the backup on disk, never what the script printed.
  `pre-commit` runs it for any commit touching `deploy/`, so a weakened check cannot land.
- **What the self-test does not prove:** the transport, the real filesystem permissions and real
  Docker semantics are stubbed, because the home server is not reachable from the work machine's
  agent session.
- **A guard is never weakened to get a release out.** The way past a refusal is the author's call,
  recorded as a decision row in [open-questions.md](../open-questions.md).
- **Every release starts with `--dry-run` as its own step.**
- **A release is scheduled with time to read a log.**
- **Password-based hosts:** the home server is reached by password only (its user has no
  authorized key) on its own port, and the deploy reaches the system engine through `sudo` (see
  "Which stand is running?"). `EPC_DEPLOY_SSH=deploy/ssh-with-password` with `EPC_DEPLOY_SSH_PORT`,
  `EPC_DEPLOY_SSH_PASSWORD` and `EPC_DEPLOY_SUDO=1` covers that: ssh asks the script itself for the
  password (`SSH_ASKPASS`), and every remote command starts with `sudo -k -S -v`, which consumes
  the password from the first stdin line before the command sees the rest. The password reaches
  no command line; `deploy/self-test` asserts that. The transport offers **no key**
  (`-o PubkeyAuthentication=no`): the host allows only a few sign-in attempts per connection and
  bans an address after repeated failures, and every key an agent offers would count as one. So a
  wrong password is fixed in `deploy.local.env` before the next run, never retried in a loop. Pin
  the host key first, because the transport
  runs with `StrictHostKeyChecking=yes`: `ssh-keyscan -p <port> <host> >> ~/.ssh/known_hosts`, then
  compare the fingerprint with `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub` on the server.
  - The devcontainer's `~/.ssh` does not survive a rebuild, so the key is pinned again after one.
  - Until then every run stops at its first remote command.
  - The script reports that stop with ssh's own reason (`Host key verification failed.`), before
    it probes the host for curl.
  - Any other connection that fails is reported the same way.
    - A missing `EPC_DEPLOY_SSH` sends plain `ssh` to port 22.
  - A first command that fails after ssh signed in is reported as such, with its exit status.
    - ssh's own failures exit 255; a refused sudo ticket does not.
- **The parameters live in `deploy.local.env`** (gitignored by `*.local.*`, mode 600 because it
  holds the password):
  - every `EPC_DEPLOY_*` variable from the usage text;
  - `EVERGORE_SECURITY_API_TOKEN`, any non-blank value, which the script demands;
    - a 0.4.0 container, the way back, does not boot without it;
    - the check of a 0.4.0 container uses it;
    - 0.5.0 ignores it;
  - the game login stays in `credentials.local.env`;
  - export both files into the environment and the script needs no option but `--image`.
- **The image build runs the whole `check`, so any test that reads repository files outside `src/`
  needs them in the build context.** `KbCitationGuardTest` reads `docs/knowledge-base`; the
  Dockerfile copies it and `.dockerignore` lets exactly that directory through. Without it the image
  build fails on a `NoSuchFileException` before the container is touched.
- **The build's progress is on stderr**, so the deploy log carries the whole BuildKit stream even
  though the script silences the build's stdout. A warm build takes ~2 min on the work machine.
- **A re-run of the same tag over a stand already running it stops at the rollback tag**: the
  `pre-<version>` tag names the previous image, not the running one. That is the intended refusal,
  not a defect.
- **The script refuses to move the database directory**: the mount pre-flight compares the running
  container's `/database` source with `--database-dir`, and a mismatch stops the run. That guards
  against a typo mounting an empty directory. A move is therefore its own manual step, done with
  the release that is already running (so the same-tag refusal above does not apply, and the image
  and its `pre-` tag stay as they are):
  1. `docker stop epc`, then copy the directory whole with owners and modes kept
     (`sudo rsync -a <old>/ <new>/`), so the backups and superseded copies come along and uid 1200
     can still write (deploy step 3); only `sudo` keeps an owner other than the copying user.
  2. `docker rename epc epc-old && docker update --restart no epc-old`: the old container stays as
     the rollback to the old directory, and nothing starts it by itself.
  3. Recreate `epc` with exactly the parameters `epc-deploy` uses (deploy step 5: image,
     `-p 80:8080`, `--restart unless-stopped`, the 0600 env file with the three secrets and
     `TZ=UTC`), only the `-v <new>:/database` changed.
  4. Verify as in deploy step 6 (health `200`, an api call without a login `401`).
  5. Set `EPC_DEPLOY_DATABASE_DIR` in `deploy.local.env` to the new directory, so the next
     deploy's pre-flight matches. `epc-old` does not bother the next deploy, which only touches
     `epc`; remove it once the new directory has run for a while.
- **The home server's database directory lives on the system disk.**
  - Its ownership and mode are those of deploy step 3.
- **The repository and the work machine hold the authoritative copies of the release files.**

**Rehearsing on the work machine** (repeat before every release; nothing on the home server is
touched):

- The work machine's daemon stands in for the host. Start the previous release's image as the
  predecessor (`docker run -d --name epc-rehearsal -p 18080:8080 --restart no --env-file <throwaway
  secrets> -v <shared dir>:/database evergore-protocol-collector:<previous>`), on a **copy** of a
  pre-migration snapshot in a directory both the daemon and the shell resolve under **one** path.
  From the devcontainer that is `/run/desktop/mnt/host/<drive>/<path>` (Docker Desktop's view of the
  Windows drive; symlink the same path inside the devcontainer onto `/workspaces/...`), `chmod 777`
  on the directory and `666` on the copy, and the modes stick.
  - The open mode stays on the work machine (decision 2026-10-19): the copy is a throwaway on a
    single-user machine, so no other account is there to keep out.
  - Whether ownership by uid 1200 holds on the Windows drive is not measured; the agent seat
    rehearses the home server's ownership and mode (below).
- Both sides run on one daemon, so the rehearsal cannot show what differs between the work
  machine's Docker and the host's, such as the image store each one uses.
- `EPC_DEPLOY_SSH` points at a shim that drops the target and runs the command locally with `sh -c`,
  rewriting `http://localhost:` to `http://host.docker.internal:` in the command **and** in the text
  a `mktemp` placement receives on stdin (the curl config carries the URL), never in the image
  stream. A published port is not `localhost` inside the devcontainer.
- Throwaway credentials are enough for the `0.2.0` line: a failed scrape still runs the recompute,
  so `/health` turns `UP`. The `0.1.0` image does **not** recompute after a failed scrape and stays
  `UNKNOWN`, so a rollback rehearsal onto it times out at the health poll with a serving container;
  judge that stand by its API answers instead.
- Image tag `evergore-protocol-collector:<version>-<short sha>`; the bare release tag stays reserved
  for the tagged commit.
- **On the agent seat** the agent container's own daemon stands in for the host
  ([dev-environment.md](dev-environment.md), "Docker on the agent seat"); it resolves a bind mount
  under the agent container's own path and publishes on its `localhost`.
  - So neither the `/run/desktop/mnt/host` path nor the `host.docker.internal` rewrite applies
    there, and the shim only drops the target.
  - The bind mount lies on a Linux filesystem, so the copy gets the home server's ownership and
    mode (deploy step 3); the seat has no `sudo`, so a throwaway container running as root sets
    them.

Runs against the Docker host daemon, from a host shell or from the devcontainer, whose `docker`
CLI targets that same daemon; on the agent seat against its own daemon (above). Steps 1–3 must be done **before** the running container is replaced.

1. **Back up the live database first.** Evergore serves only the last 30 days of logs, so
   `database/temp.sqlite` is the only history. A first run recomputes the meta sums from all stored
   entries and ingests still-visible entries missing from the database, both in place and not
   reversible: `cp database/temp.sqlite database/temp.sqlite.bak-<yyyymmdd>`.
   - Copy it with the container **stopped**, and prove the stop rather than assuming it: `docker stop`
     must echo the name, and `docker ps --filter name=epc` must come back empty. A `No such container`
     is easy to read past, and the copy then runs against a live database.
   - Any other look into the data reads such a copy, never the live file while the container runs
     ([architecture.md](architecture.md), "Lock waits").
   - One file is enough: the database runs in rollback-journal mode, so no `-wal`/`-shm` sidecar
     outlives a write and there is no second file to keep consistent with it.
   - The script stops when the `cp` of any copy fails.
   - The script stops when the size of either file cannot be read.
   - The copy is named `<database>.bak-<yyyymmdd>`.
   - The script verifies its size against the source.
   - It **refuses an existing file of that name** instead of overwriting it: a second run on the
     same day would otherwise replace the only copy from before the release first ran with a
     database the release has already written to, migrated or not.
   - The refusal comes right after the running container is read and the ssh user's access is
     checked (step 3), **before** the transfer and the stop, so a run that cannot proceed leaves
     the service up and moves no image.
     - Up to this refusal the run sends five commands to the host, and nothing else.
   - There is no option that skips the backup.
   - The backup is created by the ssh user's `cp`, so it belongs to that user and carries its
     umask (`644` or `640`), not the database's owner and `660` (step 3).
     - The directory's `770` keeps it from other accounts either way.
     - The restore copies onto the existing file and keeps its owner and `660`, so this only
       matters for a restore that has to create the file.
2. **Secure the rollback target:** confirm the currently running image carries a tag you can start
   again (`docker inspect --type container -f '{{.Config.Image}}' epc`). If it is untagged,
   `<none>`, or a tag the next build overwrites, tag it now; the tag goes into the **repository the
   image already has**, not the one the next release uses:

   ```sh
   docker tag "$(docker inspect --type container -f '{{.Image}}' epc)" <its repository>:pre-0.1.0
   ```

   An image the build orphans is still startable by id, but nothing left on the host says what it
   was. **This is the situation at the `0.1.0` release**, whose predecessor was built before the
   tagging scheme existed: it runs as the bare, untagged `evergore_protocol_collector`
   (**underscores**, the predecessor's repository name), so its rollback tag is
   `evergore_protocol_collector:pre-0.1.0` while the release image is
   `evergore-protocol-collector:0.1.0`. The two names sit in different repositories, which is what
   keeps the new build from overwriting the rollback target.

   - A container started by hand from an image id or a digest (`.Config.Image` reads `sha256:…` or
     `<repository>@sha256:…`) gets its rollback tag in the release image's repository.
   - The release image's repository is the one `--image` names.
   - That tag, `<repository>:pre-<version>`, is one the build never writes.
   - A running image behind a registry port (`host:5000/<repository>:<tag>`) keeps the port in its
     rollback tag.
3. **Check the mount before starting anything:** both failures below are silent, and both leave a
   *running, healthy-looking* container serving wrong data:

   ```sh
   docker run --rm --entrypoint /bin/bash -v "<host>/database:/database" \
     evergore-protocol-collector:<version> -c 'ls -l /database; touch /database/.probe && \
     echo DIR-OK && rm /database/.probe; : >> /database/temp.sqlite && echo FILE-OK'
   ```

   - `temp.sqlite` must be **listed**. An empty listing means the mount source did not resolve (see
     the devcontainer trap above) and the app would start on an empty database.
   - `DIR-OK` and `FILE-OK` must both appear. Without them the runtime user (`seluser`, uid 1200)
     cannot write and SQLite fails; fix the ownership on the host rather than starting the app to
     find out, and the script's refusal names the same commands:

     ```sh
     sudo chown 1200:<the ssh user's group> database database/temp.sqlite
     sudo chmod 770 database
     sudo chmod 660 database/temp.sqlite
     ```

     - uid 1200 owns both, so the app writes as their owner.
     - The group is the ssh user's own (its primary group), because the script's backup,
       superseded copy and restore run as that user's `cp`, without `sudo`.
     - Nothing is left for other accounts: a mode open to everyone (`777`, `666`) lets every
       account on the host rewrite or delete the only history.
     - A mode that shuts the ssh user out (`700`, `600`) breaks the backup and the restore.
     - Under such a mode that user's `test -e` reads a present file as absent.
     - The switch needs no restart: a running container keeps writing under the new owner, an
       open file included.
     - So the script checks the ssh user's access right after reading the running container,
       before the transfer and the stop.
     - It refuses a directory that user cannot enter or write and a database that user cannot read
       and write, and names the same commands.
     - It refuses a missing database apart, without the commands, since ownership cannot fix it.
     - The rollback also refuses a backup that is missing or that user cannot read.
   - **The redirection is `>>`, never `>`.** Both prove the same write permission, but `: >` opens
     the file with `O_TRUNC` and empties the live database **while printing `FILE-OK`**: the check
     would destroy exactly what it is run to protect, and the printed line would report success.
     `: >>` opens for append and writes nothing: size and mtime stay put.
4. **Build the image and get it onto the host.** The script builds on the work machine with the tag
   and labels from "Versioning & release tags", ships it with `docker save | ssh … docker load`, and
   then compares the layer digests and the version and revision labels the host reports for that tag
   against those of the build; a mismatch stops the deploy while the old container is still running.
   The image id is no basis, since it is the manifest-list digest in the containerd image store and
   the config digest in the classic store, so one image has two ids across the two machines. Both
   ids are printed as information. Building on the Docker host by hand
   (`buildAndRun.bat`, gitignored and machine-specific) is the alternative, and then there is no
   transfer to verify. The build context carries **no credentials**; the image is secret-free and
   the same image runs with any account.
5. **Replace the container:**

   ```sh
   docker stop epc && docker rm epc
   docker run -d --name epc -p 80:8080 \
     -e EVERGORE_CREDENTIALS_USERNAME=<evergore login> \
     -e EVERGORE_CREDENTIALS_PASSWORD=<evergore password> -e TZ=UTC \
     -v "<host>/database:/database" evergore-protocol-collector:<version>
   ```

   - The service reads **no token**: a member logs in with the avatar's name and a
     password of their own (the login API, below), and a variable `EVERGORE_SECURITY_API_TOKEN`
     left over from an older stand is ignored, the service starts without it.
   - The **Evergore login is mandatory too**, and for the same reason: either variable unset or
     blank and the app refuses to boot (`CredentialsStartupValidator`), instead of starting healthy
     and scraping logged-out 30 seconds later. An unset variable binds as an empty `Optional` and
     so reaches the validator, which names the variable. Neither value has a default; both must be
     set explicitly, and they are the credentials of the game account the scraper signs in with.
   - The two secrets are the **only** thing separating an image from a running stand. They are
     visible in `docker inspect` and in the shell history of this command, which is accepted here
     (single-admin home server); nothing writes them to the log. The script keeps them out of the
     shell history half of that by passing a 0600 `--env-file` instead of `-e VAR=value`, and
     deletes that file once the container is up; `docker inspect` still shows the values.
   - `TZ=UTC` pins the container's default zone.
   - The service runs in any zone ([architecture.md](architecture.md)); the fill at every start
     reads the text a release before `V4` wrote under this setting as UTC.
   - The fixed `--name` is what makes every command in "Which stand is running?" and in the
     rollback runnable as written.
   - **The published port is the target machine's choice, and it is not `8080` here.** The home
     server maps **`-p 80:8080`** (the container always serves on 8080 inside), and the router
     forwards the external port onto that 80. Read it off the running container **before** replacing
     it (`docker inspect --type container -f '{{json .HostConfig.PortBindings}}' epc`), because a
     wrong host port yields a healthy container that every existing URL misses. The same inspection
     answers the **restart policy** (`{{.HostConfig.RestartPolicy.Name}}`), which this command does
     not set: the home server runs with **`unless-stopped`** (read off the container 2026-09-21),
     so the service comes back after a host reboot and stays down only after an explicit stop. The
     script copies whatever policy it reads.
   - **Timeline** (measured 2026-08-16 on both machines): the server answers after ~1 s, the first
     collection starts 30 s after startup (`getCollectorInitialDelaySeconds`), and extraction plus
     evaluation together took **16 s** on the work machine and **42 s** on the home server. So
     `/health` turned `UP` **46 s** and **71 s** after container start. A wait of ~2.5 minutes
     is a conservative upper bound, not the expected value. `UNKNOWN` before that is the documented
     state, not a failure; past ~3 minutes, read the log instead of waiting.
   - **Timeline with the `V2` rebuild** (measured 2026-09-21 on the work machine, Docker Desktop,
     Windows-drive bind mount, 251,300 rows): startup 0.6 s; the rebuild starts at the collector's
     first database access, **30 s** after start, and ran **4 min 7 s**; a failing scrape then took
     2 min and the recompute 25 s, so `/health` turned `UP` after **430 s**; a second rebuild of the
     same file ran 5 min 15 s and `UP` came after **500 s**. The script's default
     `EPC_DEPLOY_HEALTH_TIMEOUT` of 900 s leaves headroom; the home server's slower CPU (42 s
     against 16 s for one collection) argues for raising it rather than trusting the margin.
   - **Timeline on the home server** (measured 2026-09-21, the `0.2.0` release over the real
     database, 39.8 MB): the 1.5 GB image transferred in **32 s**; startup 1.2 s; the `V2` rebuild
     ran at once and took **2.2 s**; extraction 14 s, recompute 3 s; `/health` turned `UP` **50 s**
     after start, on the deploy, the rollback and the re-deploy alike. The whole deploy, local build
     included, took 3 min 19 s. The minutes measured on the work machine are the bind mount's, not
     the migration's.
   - **`/health` is a composite.** Micronaut nests every indicator under `details`, each with a
     `status` of its own, and several read `UP` while the service itself is still `UNKNOWN`. The
     script reads the **first**, top-level status only; a check that greps the whole body passes on
     a service that has not run once.
6. **Verify**, in order:

   ```sh
   curl -s -o /dev/null -w '%{http_code}\n' http://<host>/health          # 200
   curl -s -o /dev/null -w '%{http_code}\n' -H 'Accept: text/html' http://<host>/   # 302 to the login page
   curl -s -o /dev/null -w '%{http_code}\n' http://<host>/api/v1/avatars  # 401
   ```

   - `/health` is open without a login, and the verdict alone is all it gives without the admin's
     login. It reports `UNKNOWN` until a recompute is first attempted, `UP` once
     the latest recompute succeeded, and `DOWN` if the latest recompute failed (even after an
     earlier success); with an admin login the recompute's timestamp sits at
     **`details.lastRun.details.lastSuccessfulRecompute`**, next to
     `unknownItemCount` and `unknownItemNames`. Neither is an error: they are the catalog gap
     (testing.md). **Every count of names is the number of distinct names in the list beside it**,
     and every name list is in German alphabetical order (`GermanOrder`). `zeroValuedItemCount` and
     `zeroValuedItemNames` sit beside them and carry what the catalog knows and deliberately values
     at nothing, so a catalog
     gap stays distinguishable from a deliberate zero. The admin status API deliberately does not
     carry the pair; `/health` is the operator surface for it. `roundTripCount` and `roundTrips`
     (`"<avatar>: <quantity> × <item ingameName>"` lines, in German order by avatar then item)
     carry the last run's
     `RoundTripDetector` findings, and `roundTripAbstentionCount`/`roundTripAbstentions` (`"<avatar>: <item ingameName>"` lines, in the same order) carry the avatar/item pairs it could not judge because a
     deposited product's recipe is unread; both are omitted when empty, the same as every other
     `lastRun` detail pair.
   - `/` answers a browser navigation without a login with a 302 to `/login?next=%2F`; with a login it
     serves the SPA shell (~480 bytes, `text/html`, carrying `<div id="root">` and the bundle
     `<script>`); the SPA then fetches the API with the login's cookie.
   - `/api/v1/avatars` with a login answers `{page, size, totalCount, items[]}` with
     `{avatar, bankDeposited, bankWithdrawn}` per item, `null` for a member no recompute has
     reached yet. Check `totalCount` against what the previous
     stand served, and `lastUpdated` from `/api/v1/admin/status`; that is the cheapest proof the
     mounted database is the intended one and not an empty new file.
   - **Rate limit:**
     - a request without a login draws from a bucket of 10 per client IP, which gains one every 10 s;
     - a request with a login counts in a pot of the client IPs and accounts its requests link, 30
       per 10 s, then a 1-minute block of every IP and account of the pot;
     - nothing is exempt, so the three checks above cost **three** counted requests and fit in
       either;
     - a client a pot turned away stays turned away for the minute, whatever it sends;
     - an empty bucket admits one request again every 10 s;
     - back off after a 429 instead of retrying.
7. **Rollback:** the previous release's tag (`docker images evergore-protocol-collector` lists the
   candidates; the pre-`0.1.0` predecessor lists under `evergore_protocol_collector`, see step 2):

   ```sh
   docker stop epc && docker rm epc
   cp database/temp.sqlite.bak-<yyyymmdd> database/temp.sqlite
   docker run -d --name epc -p 80:8080 \
     -e EVERGORE_CREDENTIALS_USERNAME=<evergore login> \
     -e EVERGORE_CREDENTIALS_PASSWORD=<evergore password> -e TZ=UTC \
     -v "<host>/database:/database" evergore-protocol-collector:<previous version>
   ```

   - **An image built before the credentials moved out** carries `zugang.txt` inside and ignores the
     two variables, so passing them to such a rollback target is harmless but pointless. Rolling
     *forward* again without them fails at startup, which is the intended noise.

   - **A rollback moves two things back, and they are separate decisions.**
     - The *image* going back is safe on the database this release ran on (see "Schema migrations"
       below).
     - The *database* going back puts the schema to what the backup holds: for the copy the `0.5.0`
       deploy took, `V3`, the schema `0.4.0` ran on.
     - It discards every row written since the copy was taken, the accounts and usage records
       included.
       - So every member needs a new password from the admin's reset after a later deploy.
     - A later deploy of this release runs `V4`, `V5` and `V6` again over the restored file.
     - A later deploy without the restore runs no migration.
       - It fills the instants `0.4.0` left empty ("Schema migrations (Flyway)" below).
     - The script prints both halves for the step from `0.5.0` to `0.4.0`.
     - That text holds for the step from `0.5.0` to `0.4.0` only, the one step proven (decision
       2026-10-11).
     - So the script reads the `org.opencontainers.image.version` label of the image `--image`
       names and refuses, before anything is stopped, one that is not exactly `0.4.0`.
     - `rollback_line` in `cmd_rollback` holds that line and is set with the text at each release.
     - A rollback to any other line, or onto an image without labels, follows the commands above
       by hand.
     - The script will not act without `--yes`.
   - Restore the backup **before** starting the old image: the new version may have written entries
     or meta sums the old one does not expect, and that write is not reversible.
   - The script copies the database it is about to overwrite to
     `<database>.superseded-<yyyymmddHHMMSS>` first. Those rows are in no backup, and a rollback
     decided in a hurry is exactly when they get lost.
   - `cp` onto an existing `temp.sqlite` keeps that file's owner and mode, but a `cp` that
     *creates* the file makes it the ssh user's, with the backup's mode, which uid 1200 cannot
     write.
   - Give such a file back to uid 1200 as step 3 says, and re-run the step 3 check after
     restoring.
   - The restored state is only observable in the **first 30 seconds**: the collection then runs
     again and writes the restored database forward. Verify `/api/v1/admin/status`'s `lastUpdated`
     right after startup.
   - **A re-deploy on the day of a rollback** meets the backup guard of step 1 (that day's
     `temp.sqlite.bak-<yyyymmdd>` exists). Move that backup aside as
     `temp.sqlite.bak-<yyyymmdd>-vor-rollback` (decision 2026-09-21) and run again: the run takes a
     fresh backup of the restored file, and the release's pending migrations run over it again.
   - **A rollback onto `0.1.0` reports `UP` only after a successful scrape**: that code does not
     recompute after a failed one. If the game is unreachable on rollback day the health poll runs
     to its timeout and the script declares the rollback failed while the old container serves; the
     four requests of step 6, run by hand against `localhost:<port>` on the host, are the judgement
     then. The `0.2.0` line recomputes on the stored rows and turns `UP` regardless.

A scrape failure is contained: Micronaut's task exception handler logs it, the app keeps serving,
and the database is left untouched, so a broken scrape degrades to stale data rather than downtime.

**Database compatibility:** the `bankEntries` / `storageEntries` columns and the `last_updated`,
`bank_placement_<avatar>` and `bank_withdrawl_<avatar>` meta keys are stable, and the
`storage_placement_<avatar>` / `storage_withdrawl_<avatar>` keys, the `timeStampEpochMillis` columns
(`V4`), the `last_updated_at` key, the `account` table (`V5`) and the `usage_record` table (`V6`)
are additive.

**Schema migrations (Flyway):** `SqliteDatabase.open` runs `src/main/resources/db/migration` before
it opens the connection source, so the first start of a new version migrates the live database. `V1` creates
the pre-Flyway tables `IF NOT EXISTS`, so it is a no-op on a database that already has them and
still repairs one that is missing a table; `V2` rebuilds all three tables with `NOT NULL` on every
column, copying every row into the new table; `V3` adds an index on `(avatar, timeStamp)` to each
ledger and touches no row; `V4` adds a nullable `timeStampEpochMillis` beside each ledger's `timeStamp`,
with an index on `(avatar, timeStampEpochMillis)`, and touches no row; `V5` creates the empty `account`
table with a unique index on its `name_key` and touches no other table; `V6` creates the empty
`usage_record` table with an index on `(account_key, at_epoch_millis)` and touches no other table.
What this means for a deploy:

- **Take the backup first** (step 1 of the deploy already does), because `V2` rewrites all three
  tables rather than altering them in place.
- The rebuild copies every row inside one transaction: it either completes or leaves the database as
  it was. `ProductionSnapshotMigrationCheck` proves that against a copy of the real snapshot and is
  the step to repeat before **every** deploy that carries a new migration:
  `./gradlew test --tests '*ProductionSnapshotMigrationCheck*' -DprodSnapshot.check=true
  -DprodSnapshot.file=<snapshot>`. Measured 2026-09-07 on 7,285 bank + 230,084 storage + 169 meta
  rows: counts unchanged, the SHA-256 over every row of every table identical before and after,
  `V1`/`V2` both recorded successful, a second run a no-op.
- **Budget minutes, not seconds, on a slow mount.** The copy is fsync-heavy: the same rebuild took
  ~1 s on a local disk and **~4 min** on this devcontainer's `/workspaces` bind mount, 4 min 7 s
  inside the container on the same drive, and **2.2 s** on the home server's old data disk over the
  live database (all measured 2026-09-21). The first
  boot blocks until it finishes, so do not kill the container because it looks hung; killing it is
  safe (the transaction rolls back) but buys nothing.
- **The file roughly doubles.** The rebuild leaves the old tables' pages as free pages and nothing
  vacuums: 39.4 MB became 77.8 MB on the 03.09.2026 snapshot (row counts unchanged, meta rows grew
  from 169 to 295 through the recompute's new keys). With the backup and a rollback's superseded
  copy beside it, the mount briefly holds about four times the pre-migration size.
- **`V3` takes seconds and does not grow a `V2`-rebuilt file.** Over a copy of the 03.09.2026
  snapshot at `V2` (7,688 bank + 243,443 storage + 169 meta rows, 2026-09-27) the check found counts
  and digests unchanged, `V3` recorded successful in 1.3 s on the bind mount, and a second run a
  no-op. The two indexes take 2,656 pages (10.9 MB), which fill free pages `V2` left behind, so the
  file stays at 77.8 MB; on a compact file they add the same 10.9 MB (39.4 MB → 50.3 MB).
  - Over a copy of `epc-20261010-214455.sqlite`, at `V2` as production holds it (7,849 bank +
    249,357 storage + 295 meta rows, 2026-10-10), the check passed:
    - counts and digests unchanged;
    - `V3` recorded successful in 0.2 s;
    - the file still 78.5 MB.
- **Every migration ends by filling each ledger row's missing instant from its text**
  (`afterMigrate__Fill_every_missing_instant_from_its_timestamp.sql`, a Flyway callback that runs at
  every start):
  - the text is read as UTC, the form a release before `V4` writes in the container's zone;
  - the six-digit fraction counts as milliseconds (`.000123` is 123 ms);
  - a row that has its instant keeps it;
  - a release before `V4` writes rows without one, so a start after a rollback fills them.
- A row that carries a `NULL` in any column but the instant **aborts the boot** instead of being
  dropped. That is
  the intended strict behaviour (engineering-handbook §3), and the production snapshot holds no such
  row in any of the three tables. The
  abort rolls back whole, so fixing the row and restarting migrates cleanly with no `flyway repair`
  in between.
- Rolling back to a pre-Flyway image is safe: the old code ignores the `flyway_schema_history` table
  and the `NOT NULL` constraints only reject writes it never makes.
- Rolling back to `0.2.0` over a database at `V3` is safe: its Flyway, the same version and
  configuration, ignores an applied migration it has no file for and starts.
  - It logs `Schema "main" has a version (3) that is newer than the latest available migration
    (2) !`.
  - Proven 2026-10-10: `v0.2.0`'s `ProductionSnapshotRecomputeCheck` booted the real context over
    a `V3` copy of `epc-20261010-214455.sqlite` and passed.
  - In that run it recomputed and wrote the meta sums.
  - `flyway_schema_history` kept its four rows.
  - Both indexes stayed.
- Rolling back to `0.3.0` over a database `0.4.0` ran on is safe: `0.4.0` adds no migration, so
  both lines find the schema at `V3` and migrate nothing.
  - Proven 2026-10-15 by `release/compare`, `v0.3.0` against the `0.4.0` candidate.
  - Both sides ran on a copy of the database the candidate side had written in the release
    comparison.
  - That comparison started from a snapshot `0.3.0` wrote.
  - `v0.3.0` logged `Schema "main" is up to date`.
  - It recomputed and wrote the meta sums.
  - The comparison found nothing.
  - `flyway_schema_history` kept its four rows.
  - Both indexes stayed.
- Rolling back to `0.4.0` over a database at `V6` is safe, and so is starting `0.5.0` again after
  it:
  - `0.4.0` ignores `V4` to `V6` as newer migrations;
    - it logs `Schema "main" has a version (6) that is newer than the latest available migration
      (3) !`;
  - it leaves the `account` and `usage_record` tables unread;
  - it writes ledger rows without their instant and updates `last_updated` but not
    `last_updated_at`;
  - the next start of `0.5.0` runs no migration;
  - that start fills those instants and `last_updated_at`.
  - Proven on a copy of the 15.10.2026 snapshot, one side after another on the same copy:
    - `0.5.0` applied `V4` to `V6`, without the game login, so it collected nothing;
    - `0.4.0`, with the login, collected 124 bank and 4,553 storage rows, each without its
      instant;
    - `0.5.0`, with the login, filled all 4,677, each the instant its text names;
    - no snapshot row was lost;
    - the old timestamp columns stand;
    - `release/compare` of `v0.4.0` against `0.5.0` over the copy found nothing.
  - A second run, with the login on all three starts (`0.5.0`, `0.4.0`, `0.5.0`), found the same.
    - There `0.4.0`, three minutes after `0.5.0`, had nothing new to collect.
- The first boot migrates from whichever thread gets there first, the scheduled collector or an
  early request; `migrate()` serializes them, so the rebuild runs once and the other threads wait.
- If `V2` does refuse, the log names the column. Find the rows on the backup with
  `SELECT * FROM bankEntries WHERE id IS NULL OR timeStamp IS NULL OR avatar IS NULL OR amount IS
  NULL OR type IS NULL;` (the same shape for the other two tables), decide per row whether it is
  repairable or junk, fix it in the live file and start again.

## Runtime configuration & secrets

Almost everything is hard-coded in `helper/config/Configuration.java` (⚠️ **not** env-driven yet):

| Setting | Current value | Notes |
|---------|---------------|-------|
| `browser` | `"docker"` | Selenium driver selection (`Browser` enum: FIREFOX/CHROME/EDGE/DOCKER). |
| `server` | `"zyrthania"` | **Target game world.** Scrape URL = `https://evergore.de/<server>?page=…` (`Constants.SERVER`). Switching worlds = change this. |
| Evergore login | `evergore.credentials.username` / `.password`, **both required**, env-injected as `EVERGORE_CREDENTIALS_USERNAME` / `EVERGORE_CREDENTIALS_PASSWORD` (bound by the `CredentialsConfiguration` `@ConfigurationProperties` record) | The game account `SeleniumPageSource.tryToLogin` signs in with (startup rule: bullets below the table). |
| `evergoreFolder` | `c:\evergore` | Windows path; unused on the Linux container scrape path. |
| DB path | `database/temp.sqlite` | JDBC `jdbc:sqlite:database/temp.sqlite`; under Docker → mounted `/database/temp.sqlite`. |
| Public paths | `evergore.security.public-paths` in `application.yml`: `/login`, `/login/**`, `/api/v1/login`, `/api/v1/login/new-password`, `/health` (bound by the `SecurityConfiguration` `@ConfigurationProperties` record) | The **only** login-free surface; Ant patterns, matched against the canonicalized path by `PublicPaths`. Everything not listed needs a login, so a new controller is protected by default. Empty or unset ⇒ everything is protected (fail closed), which makes a misconfiguration a visible redirect to the login page on `/` rather than a silent hole. |
| Rate limit | `evergore.rate-limit.*`: `max-requests-per-interval` `30`, `interval` `10s`, `block-duration` `1m`, `max-tracked-clients` `10000`, `anonymous-burst` `10`, `anonymous-refill-interval` `10s` (bound by the `RateLimitConfiguration` `@ConfigurationProperties` record) | Request throttle in `RateLimitFilter`: `max-requests-per-interval`, `interval` and `block-duration` are a pot's of requests with a login, the two `anonymous-*` settings a client IP's bucket of requests without one, `max-tracked-clients` bounds the IPs and accounts tracked (details: bullets below the table). |
| Password hash | `evergore.password-hash.*`: `memory-kibibytes` `65536`, `iterations` `3`, `parallelism` `1`, `max-concurrent` `2` (bound by the `PasswordHashConfiguration` `@ConfigurationProperties` record, the defaults declared on the record, not in `application.yml`) | The Argon2id cost of `Argon2idPasswordHasher` (64 MiB, 3 iterations, one lane) and how many hashes or checks run at once: a further one waits for a permit and is never refused, so the heap holds at most `max-concurrent` times 64 MiB of them. A `max-concurrent` below `1` fails the start (`PasswordHashStartupValidator`), naming the property. The test profile sets `1024` and `1`. |
| Usage writing | `evergore.usage-writing.*`: `capacity` `10000`, `batch-size` `500`, `close-bound` `10s` (bound by the `UsageWritingConfiguration` `@ConfigurationProperties` record, the defaults declared on the record, not in `application.yml`) | How many usage records wait for their write at most (one more is dropped and counted), how many one write takes, and how long the close of the context waits for the writer before it counts what is left as lost. |

- **The Evergore login is mandatory at startup:** either value unset or blank and the app refuses to
  boot (`CredentialsStartupValidator` logs an error naming the variable and throws; an unset variable
  binds as an empty `Optional` and reaches it), so a missing login cannot degrade into a silent
  logged-out scrape. No value lives in the repo or in the image.
- **The rate limit** (`RateLimitFilter`, filter order 3, behind the audit log and the login reading and ahead of the access
  filter):
  - a request is anonymous when it has no valid login: none at all, an altered, ended or logged-out
    one; a request to the login's own paths (`/api/v1/login` and below, `LoginPaths`) is anonymous
    too, whatever cookie it carries, so no member guesses another's password out of a pot;
  - an anonymous request draws from a token bucket of its IP (`AnonymousBuckets`, one
    `AnonymousBucket` per IP):
    - the bucket holds `anonymous-burst` requests at once;
    - it gains one request every `anonymous-refill-interval`, counted from the IP's first request;
    - it never saves up beyond the burst;
    - an empty bucket answers **429** (`TooManyRequests`);
  - a request with a login counts in a pot (`LoginPots`, one `LoginPot` each) that holds the IPs and
    accounts its requests link:
    - the same account from another IP joins the pot;
    - another account from the same IP joins the pot;
    - a request that links two pots merges them into one count;
  - a pot may send `max-requests-per-interval` requests in a count that starts with its first
    request and runs for `interval`; the next request turns away every IP and every account of the
    pot for `block-duration` → **429**, and a turned-away IP is turned away for its requests
    without a login too;
  - a pot is forgotten once its count has run out with nothing turned away, or once the minute it
    was turned away for is over; its IPs and accounts are counted apart again from then on;
  - it applies to **every** path;
  - the budgets leave room for a page load, which is the shell, the bundle, the favicon and an API
    call, about 5 requests:
    - the anonymous bucket of 10 carries a cold load of the login page about twice;
    - the pot of 30 carries a load of the overview several times over;
    - below about 10 the SPA would throttle itself;
  - `max-tracked-clients` bounds the IPs and the accounts the pots hold and the buckets
    (see `LoginPots` and `AnonymousBuckets` below);
  - `RateLimitStartupValidator` refuses to boot on any value that would silently disable the
    throttle: a request budget, an `anonymous-burst` or a client budget below `1`, or a
    non-positive `interval`, `block-duration` or `anonymous-refill-interval`;
  - it is config-driven, with no hard-coded constants; the test profile raises the limit so the
    suite isn't throttled.
- **Environment YAMLs hold overrides only** (author decision 2026-08-15). Micronaut merges the
  property sources, so `application-<env>.yml` is an overlay on `application.yml`, not a replacement:
  a key it repeats with the same value is duplication that silently rots when the base changes.
  `application-test.yml` therefore carries the raised request budget and anonymous burst and the
  small password-hash cost, `application-ratelimit.yml` the lowered budget and burst, and nothing
  else.
- **`application.yml`** holds Micronaut concerns (app name, Swagger static routes, Netty
  `max-order: 3`) plus the **rate-limit defaults** (`evergore.rate-limit.*`, bound to
  `RateLimitConfiguration`) and the **public-path list** (`evergore.security.public-paths`),
  **no `server.port`** → defaults to **8080**. The settings bound
  from the *environment* are the two secrets of the **Evergore login**
  (`evergore.credentials.username` / `.password` ← `EVERGORE_CREDENTIALS_USERNAME` /
  `EVERGORE_CREDENTIALS_PASSWORD`, via `CredentialsConfiguration`). Neither has a value in
  `application.yml`, so none lives in the repo; `application-test.yml` carries dummy values because
  every boot test would otherwise fail the startup validation.
  - It also sets the server's thread selection (`micronaut.server.thread-selection`) and the fixed
    IO pool (`micronaut.executors.io`), see [architecture.md](architecture.md), "Layers &
    responsibilities (condensed)".
- **`logback.xml`**: single colored STDOUT appender, root level `info`. Nothing logs a request URI's
  query string, so a credential in an address (the guild's old `?token=…` link) never reaches the log: `RequestAuditLogFilter` logs only
  client IP and user-agent, and the exception handler logs `request.getPath()`, which excludes the
  query (pinned by `ApplicationExceptionHandlerTest`). An expected client error (401, 403, 404, 429) is
  one `info` line; only a server error logs at `error` with its stack trace, so probing the login
  cannot bury real errors in traces.

## HTTP endpoints

The access is **default-deny** (author decision 2026-08-04): a valid login is required everywhere
except the paths configured under `evergore.security.public-paths`; a `?token=…` in an address opens
nothing:
- `LoginReadingFilter` (order 2, ahead of the rate limit) reads the `epc_session` cookie through
  `ValidLogins`, which checks the signature and the in-memory generation of the account, and puts
  the login on the request;
- `AccessFilter` (order 5) lets a public path or a request with a login through, except `/api/v1/admin`
  and below, which only a login with the admin role opens: a member's login is answered **403**
  (`RoleMissing`);
- every other request is answered **401**, except a browser navigation, a `GET` with
  `Accept: text/html` to a page of the dashboard (`SpaNavigationPaths.isSpaOwned`, so `/`, a page
  the dashboard does not have and the guild's old link included): it is answered **302** to
  `/login?next=<canonical path and query, URL-encoded>`;
- the decision is made on the **canonicalized** path (`PathCanonicalizer`), so `/assets/../overview`
  is protected like `/overview`;
- consequence for the SPA: even its shell and files need a login; a page is reached through the login
  page, and an API call whose login has ended answers **401**, which sends the SPA to the login page.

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
  `HeaderRescueTest` and `UnreadableHeadRescueTest` ([testing.md](testing.md));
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
  - so a long run of them meets the codec's request-line limit as with Netty alone;
  - while the rescue of a rejected head collects, they count against its budget instead;
  - when the codec rejects them before a request line, the rescue skips them and that request line;
- once the stand-in of a rejected head is passed on, or the codec has rejected a chunk, every further
  byte of the connection passes to the codec as it was read;
- known limit: an unreadable head the codec rejects in the same read as the end of a chunked body
  is answered and counted at once, without the rest of its head and before its blank line;
- known limit: such a head can leave the browser out of its audit line;
- known limit: a head that starts in that read and is rejected in a later one can leave the browser
  out of its audit line;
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

`RateLimitFilterTest` pins the throttling of five such raw shapes ([testing.md](testing.md)).

Known limit of a readable head: a request pipelined behind `GET /health` is counted but not
answered (measured on Micronaut 4.10.9).

| Method · Path | Purpose |
|---|---|
| `GET /api/v1/avatars` | JSON overview: per-avatar bank totals. Contract in [frontend.md](frontend.md). |
| `GET /api/v1/avatars/{avatar}/bank?page=N&size=M&sort=C&direction=D` | JSON bank entries for one avatar, newest first unless sorted. |
| `GET /api/v1/avatars/{avatar}/storage?page=N&size=M&sort=C&direction=D` | JSON storage entries for one avatar, newest first unless sorted. |
| `GET /overview`, `/avatars/{avatar}/bank`, `/avatars/{avatar}/storage`, `/explanation`, `/admin` | SPA client routes. No controller owns them: `/overview`, `/explanation` and `/avatars/**` fall through to the shell with a login, as does `/admin`; without one, a navigation to them is redirected to the login page, so a bookmark works once logged in. |
| `GET /`, `/index.html`, `/assets/**` | The SPA shell and its bundle, all behind a login: a navigation (`GET`, `Accept: text/html`) to `/` or to any page of the dashboard without one is answered **302** to `/login?next=<path and query>` (`AccessFilter`), the guild's old `?token=` link included; a request for `/index.html` or a file under `/assets/` is answered 401. An unknown navigation path **with a login** falls back to the shell; a missing asset and an unknown `/api` path keep their 404. |
| `GET /favicon.ico` | Favicon: behind a login like the rest of the dashboard. |
| `GET /login`, `/login/`, `/login/**` | The login page (`LoginPageController` serves its `login.html` at `/login` and `/login/`) and its own bundle under `/login/assets/`: public, but rate-limited and logged; an unknown path below `/login` keeps its 404, the dashboard's fallback never answers it. |
| `GET /health` | Micronaut management health endpoint, open without a login: the liveness/last-run monitor hook, its details for an admin login only (what it reports and to whom: bullets below the table). |
| `GET /api/v1/admin/status` | JSON admin status, behind a login with the admin role (a member's login is answered 403) (keys and semantics: bullets below the table). |
| `GET /api/v1/admin/accounts` | JSON list `[{name, role, own, rests, lastLogin}]` of every account in German order of name, behind a login with the admin role (a member's login is answered 403): `role` is `"member"` or `"admin"`, `own` marks the account of the asking login (never one for the admin key's login, which is no account), `rests` marks an account whose avatar moved nothing for 30 days, `lastLogin` is an instant or `null` for an account that never logged in; no password and no hash. |
| `POST /api/v1/admin/accounts/{name}/reset` | Resets the password of one account, behind a login with the admin role (a member's login is answered 403): **200** with `{"password": "<the new password>"}` and `Cache-Control: no-store`, **404** for a name without an account (the name `admin` has none). The password is new and random, stored only as its hash with the state issued, and ends every login of that account. |
| `POST /api/v1/admin/collection` | Starts a collection by hand, behind a login with the admin role (no login is answered 401, a member's login 403), no body: **202** once it is accepted, the collection then runs in the background; **409** `{"refusal": "running"}` while a collection, daily or by hand, runs; **409** `{"refusal": "too-early"}` within the hour after the start of the last collection, daily or by hand (a rate limit stays 429) |
| `POST /api/v1/admin/accounts/{name}/role` | Gives or takes the admin role of one account, behind a login with the admin role (a member's login is answered 403), body `{"role": "member"}` or `{"role": "admin"}`: **204** once the account holds that role, **400** `{"refusal": "unknown-role"}` for a body that names no role, a list, or a role other than `member` and `admin` (`Admin` is refused), **404** for a name without an account (the name `admin` has none; none is created), **403** `{"refusal": "own-admin-role"}` for a login that asks to set its own account to member. A change of the role ends every login of that account; the role the account already holds changes nothing and ends no login. |
| `GET /api/v1/admin/usage` | JSON usage figures, behind a login with the admin role (a member's login is answered 403): `{lastThirtyDays, allTheTime, recordedSince, lostSinceStart}`; each window holds `accounts` (every account in German order of name, `{name, counts}`), `guild`, `adminKey` and `ledgersOfOthers` (`[{member, ledgers: [{ledger: "bank"\|"storage", avatar, count}]}]`: the members in German order who opened a ledger of another member, each with those ledgers by avatar in German order, the bank before the storage of an avatar; the member's own ledgers, a ledger of a name without an account and every ledger of the admin key are in none, and the admin key has no entry), each counts object `{logins, pageLoads, logouts, daysUsed, latestUse, overview, bankOwn, bankOthers, storageOwn, storageOthers, explanation, passwordChange, admin, noView, beforeDeductions, overviewSorted, ledgerSorted, ledgerPaged}`, the last thirteen counting the views and options reported (`POST /api/v1/usage/events`): a ledger is the member's own when the name the record kept folds to the account's and another's otherwise or without a name, `beforeDeductions` counts the switches to "Vor Abzügen" and none back, the sorts and the pages count whatever column or step; the last 30 days start at the same Berlin time 30 calendar days back, `daysUsed` counts Berlin days, so up to 31 in that window, `latestUse` is over all the time or `null`; `recordedSince` is the Berlin day of the first record or `null`, `lostSinceStart` the records lost since the start. |
| `POST /api/v1/usage/events` | One report of what a member did on the page, behind a login (**401** without one, the admin key's report is recorded under `admin`): a JSON object of exactly one of these shapes, a view `{"view":"overview"}`, `"explanation"`, `"admin"`, `"password"` or `"none"`, `{"view":"bank","avatar":"<name>"}` or `"storage"` (a name of 1 to 64 code points without a control character, U+2028, U+2029, `<` or `>`), or an option `{"option":"lastColumn","figure":"balance"\|"contribution"}`, `{"option":"overviewSort","column":"<a column of the overview>","direction":"ascending"\|"descending"}`, `{"option":"ledgerSort","ledger":"bank"\|"storage","column":"<a column of that ledger>","direction":…}`, `{"option":"ledgerPage","step":"next"\|"previous"}`. **204** once it is taken; **413** above 4 KiB, with no declared length or under an encoding (the limit of the login, "The login API"); **400** for anything else (a missing, an extra or a non-text field, any other value, a body that is no JSON object, an empty body), with nothing recorded; the record carries the service's clock, nothing of the client's. For a ledger the record keeps the avatar as its account spells it, and nothing of a name that names no account; whether it is the member's own is decided when the figures are read. |
| `POST /api/v1/usage/notice` | A member's answer to the notice about the usage records, without a body, behind a login (**401** without one): **204** once the answer is kept, a second answer of the same account included, which adds no record; **403**, bare, for the admin key, whose login has no account and sees no notice; a write that fails is a bare **500**, so the page does not take the answer for kept. The answer is a record of kind `NOTICE_UNDERSTOOD` that `GET /api/v1/me` reads back (`notice`, "The login API" below), written at once through `UsageRecordRepository`, not through the usage queue. |
| `POST /api/v1/login`, `POST /api/v1/login/new-password` | A login by name and password, and its second step after a reset: public, but rate-limited and logged (answers: "The login API" below). |
| `GET /api/v1/me`, `POST /api/v1/logout`, `POST /api/v1/password` | Who is logged in, logging out, and changing the password: behind a login (answers: "The login API" below). |
| `/swagger/**`, `/redoc/**`, `/rapidoc/**`, `/swagger-ui/**` | OpenAPI UIs: behind a login, rate-limited and logged. |

- **`/health`** shows its details to the admin role only:
  - an admin login, an account with the admin role or the console admin key's, sees everything
    below;
  - every other caller, with no login, a member's login, a forged one or an ended one, gets the
    verdict alone: `{"status":"UP"}`;
  - the verdict carries no `name` and no `details` key, not even as null;
  - `HealthReportJsonModule` leaves out what is null and puts `status` first, `details` second;
  - the mechanism is Micronaut's `endpoints.health.details-visible: AUTHENTICATED`, fed by
    `AdminPrincipalBinder`, which binds the endpoint's `Principal` argument only for a login with
    the admin role, since the service has no micronaut-security to supply one;
  - the deploy script reads the first top-level `status`, which the verdict alone keeps.
- **`/health`** reports:
  - UNKNOWN (no recompute attempted yet), UP (the latest recompute succeeded) or DOWN (the latest
    recompute failed, even after an earlier success), plus the `lastSuccessfulRecompute` timestamp;
  - a scrape and a recompute are tracked independently, and a failed scrape does not block the
    recompute that follows it, so the `lastRun` detail also carries
    `lastSuccessfulScrape`/`lastScrapeFailure`/`lastRecomputeFailure` when present, telling "could
    not scrape" apart from "could not recompute";
  - when the last run hit unknown catalog items, `unknownItemCount` and the distinct
    `unknownItemNames`;
  - when an avatar's ledger could not be read, `failedAvatarCount` and `failedAvatarNames` naming it;
  - when the `RoundTripDetector` reported a trader good withdrawn and deposited again within 48
    hours, `roundTripCount` and `roundTrips` naming the avatar/item/quantity;
  - when it abstained rather than judge a pair because a deposited product's recipe is unread,
    `roundTripAbstentionCount` and `roundTripAbstentions` naming the avatar/item pair.
- **`/health`'s `lastSuccessfulRecompute` still advances on an avatar failure:** it reports that a
  recompute ran, not that every avatar's sums refreshed, and the failed names beside it carry that
  second question.
- **`/api/v1/admin/status`** answers `{lastUpdated, lastSuccessfulScrape, lastScrapeFailure,
  lastSuccessfulRecompute, lastRecomputeFailure, unknownItemNames, failedAvatarNames, roundTrips,
  roundTripAbstentions, collectionRunningSince, nextCollectionFrom}`:
  - `collectionRunningSince` is the start of the collection that runs now, daily or by hand, else
    `null`;
  - `nextCollectionFrom` is the moment from which a start by hand is accepted, only while the hour
    after the last start has not passed and no collection runs, else `null`;
  - both keys come from one reading, so an answer carries at most one of them;
  - both are in-memory like the outcomes and `null` again after a restart;
  - `lastUpdated` is persisted: the meta store's last-completed-evaluation stamp, shown on `/admin`,
    not on the members' overview;
  - the four outcome instants, the two name lists and the two round-trip arrays are in-memory, the
    same `LastRunStatus` `/health` reads, so they are empty again after a restart until the next
    run;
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
  `epc_session=<login>; Max-Age=604800; Path=/; HttpOnly; SameSite=Lax`:
  - the value is the signed login, which ends exactly 7 days after it was made;
  - `Max-Age` is relative, so no `Expires` is sent and the browser keeps the cookie whatever the
    service's clock reads;
  - no `Secure` flag, since the service runs over plain HTTP ([risks.md](../risks.md));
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

- `GET /api/v1/me` answers `{"name":"Aurora","canChangePassword":true,"notice":true}`: the account's
  name as the login names it, whether it can change a password, and whether the notice about the
  usage records stands for it:
  - `notice` is true while the account has no record of kind `NOTICE_UNDERSTOOD` (`UsageNotice`);
  - the console admin key's login has no account, cannot change a password and sees no notice
    (`{"name":"admin","canChangePassword":false,"notice":false}`);
- `POST /api/v1/logout` answers **204**:
  - the cookie is cleared, `epc_session=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax`;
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
  - the role is a claim of the signed login, so it takes effect at that member's next login;
  - a change by hand ends no login;
  - a change on the admin page ends every login of that account.

## Scheduled job

- `EvergoreDataCollectorJob`: `@Scheduled(fixedDelay = "24h")`, configurable initial delay
  (`Configuration.getCollectorInitialDelaySeconds()`).
- Runs, through `GuildCollection`, `EvergoreDataExtractor.loadData()` then `EvergoreDataEvaluator.evaluateData()`, recording each
  step's own outcome in `LastRunStatus` (injected `Clock`) independently: a scrape failure is logged
  and does not stop the recompute that follows it, but a recompute failure is rethrown, so the
  `PostCollectionHook` only runs after a successful recompute.
- After a successful recompute it runs `CreateAccounts.forEveryKnownAvatar()` in a `try`/`catch` of
  its own: a failure there is logged as an error and neither stops the job nor changes what the
  recompute recorded.
- The delay is the job's alone: `GuildCollection` and its tests know none.

## CI / dev environment

- **No real CI.** The one workflow, `.github/workflows/land.yml`, lands pull requests ("The landing
  workflow" above) and builds nothing. `.github/` also has `dependabot.yml` (`devcontainers`
  ecosystem for the root, `docker` for `/.devcontainer` (the features lock does not cover the
  base image) and `npm` for `/frontend`, all weekly; each ecosystem's minor and patch updates come
  as one grouped pull request, a major alone) and
  `.github/rulesets/`, a reconstruction of the three live rulesets ([git-state.md](git-state.md),
  "What GitHub enforces").
- **Dependency updates:** a Dependabot update (`.github/dependabot.yml`) lands like any other
  change.
  - It lands as a strand commit through the hooks, the gate and the fast-forward, never by the
    merge button.
    - Why: the merge button skips the hooks and the gate, and lands outside every landing model
      of handbook §7.
  - The strand reproduces the update with the project's own tools instead of checking out or
    cherry-picking the bot's branch, which is data ([working-with-ai-agents.md](working-with-ai-agents.md),
    "Instruction sources").
  - It takes the bot's newest grouped update, plus every newer version the declared ranges allow
    when the strand lands.
  - It raises each declared range to the version it locks.
    - Why: the bot's in-range pull requests are then superseded, and none opens again right after
      the landing.
  - It claims handbook §5's build/infra exemption in its plan, as §5 requires.
  - The bot's pull request is superseded; `/plan-next` (check 4) names it.
  <!-- MODULE agent-seat -->
  - The seat closes it in that check, with `agent/gh pr close <number>`.
  <!-- /MODULE agent-seat -->
- **The `npm` ecosystem ignores a semver-major `@types/node`** until the Node runtime's major
  rises (`nodeVersion` in `gradle.properties`): types for a higher major allow APIs the pinned
  runtime lacks.
- `.devcontainer/`: Java dev container (digest-pinned bookworm base + apt tools, `java` feature with
  **JDK 25**, Maven off, Gradle via the wrapper); see [dev-environment.md](dev-environment.md).
  Dev only. `.devcontainer/agent/` builds the agent machine's image on top of it (same doc, "The
  agent image").

## The browser grid (acceptance scenarios in other browsers)

A Selenium Grid on the Docker daemon the devcontainer reaches (`docker-outside-of-docker`), so the
acceptance scenarios run in Firefox, Chrome and Edge ([testing.md](testing.md), "The acceptance
runner"). Test-only; the production scrape keeps its own browser.

- `grid/compose.yaml`: `selenium/hub` and one `selenium/node-{firefox,chrome,edge}` each, all on
  one pinned release tag, 4 sessions per node, on the network `epc-grid`. `SE_NODE_GRID_URL`
  makes a node announce the hub, not itself, as the WebDriver BiDi endpoint, so the websocket
  goes through the hub the devcontainer can reach.
- `grid/grid up` starts it, waits for the healthy state and connects the devcontainer to
  `epc-grid` under the alias `epc-devcontainer`, the name a browser in the grid opens the
  scenario's service by; `grid/grid down` reverses both.
- Run against it: `EPC_ACCEPTANCE_GRID=http://selenium-hub:4444 EPC_ACCEPTANCE_BROWSER=chrome
  ./verify bdd` (or `focus`/`all`); `EPC_ACCEPTANCE_BROWSER` is `firefox` (the default), `chrome`
  or `edge`. The `test` task forwards the variables as system properties; without a grid only the
  local `firefox` runs. One browser per run: never two Gradle runs per worktree.
- Not on the agent seat: `grid/grid` connects its own container to `epc-grid`, and the agent
  container is no container of its inner daemon (backlog **H14**).
- Not in the grid: Opera, whose node image stopped at Selenium 3 (2021), and Safari, which runs
  only on macOS (`safaridriver`).
- The test JVM sets `otel.logs.exporter=none`: Selenium 4.7.2 switches off OpenTelemetry's trace
  and metrics exporters for a `RemoteWebDriver` but not the log exporter, whose OTLP default then
  fails the session for want of the exporter.

## Notable runtime risks

- **A member a scrape meets for the first time blanks every guild figure until a recompute reaches
  him.** From his first stored ledger row on, all four header figures and the guild row read "Noch
  nicht berechnet." and his own row says so too: for the rest of that run as a rule, and with no
  bound while his own recompute keeps failing (author choice 2026-10-06). `/api/v1/admin/status`
  names him in `failedAvatarNames`; the mechanism is in [domain-model.md](domain-model.md).
- **The overview's three modelled figures answer nothing until the first recompute of a new jar
  completes.** The two guild-share sums per avatar are written by the recompute alone, so between the
  container starting and that run finishing (the collector's initial delay plus a full scrape)
  `Gildenlagerwert`, `Gildenspende` and `Handwerkssubventionen` render "Noch nicht berechnet." while
  the bank figure and every row's four ledger sums show numbers. The window is minutes; if that first
  run throws, it lasts until the next one, up to 24 h at the job's `fixedDelay`. Nothing on the page
  is wrong during it, and a member can still read his own row. Watch `/api/v1/admin/status` after a
  deploy rather than the header.
- **A meta store carries one dead key family per avatar after this release**
  (`storage_goods_value_<avatar>`, 42 rows on the production snapshot). Nothing reads them and the
  recompute never refreshes them, so they are inert; a **rollback to the previous jar would read
  them and serve stale values**, frozen at the last run before the upgrade. Clear them by hand if a
  rollback is ever kept rather than reverted.
- Scraping depends on live evergore.de markup/selectors and a valid login → brittle by nature.
- Bundled `gecko-*-win.exe` drivers are Windows-only and version-pinned; the container uses its
  own Firefox/driver. Consider Selenium Manager / WebDriverManager.
- A login that is *present but wrong* (typo, rotated password) still passes the startup check, which
  only tests for a value. It then fails at scrape time: the login wait times out, `tryToLogin` logs
  one `warn` naming the login, and the outer wait fails the run with `Failed to scrape Evergore`.
