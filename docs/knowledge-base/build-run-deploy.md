# 05: Build, Run, Deploy

## Build

- **Tool:** Gradle (Kotlin DSL, `build.gradle.kts`), `io.micronaut.application` plugin, Micronaut
  platform `4.10.26`, **Java 25** (Gradle toolchain, auto-provisioned via the foojay resolver),
  runtime Netty. Main class `…​.Application`. Build and test: `./verify all` (the one entry point,
  below), which wraps `./gradlew clean build --no-build-cache`.
- **Key deps:** Selenium 4.35.0, ORMLite-JDBC 6.1, sqlite-jdbc 3.41.2.2, flyway-core 11.20.3 (schema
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
    (`org.cyclonedx.bom` plugin, `cyclonedxDirectBom` → `build/reports/cyclonedx-direct/bom.json`)
    and scans it with **Trivy** (`trivy sbom`), printing the CVE report to the console.
    - The SBOM holds every configuration of the build: beside what the app ships, the test
      classpath and the build's tools (Checkstyle, the annotation processors).
  - Also `dependsOn` a `:frontend:vulnScan` task that scans the npm dependency graph directly
    (`trivy fs --scanners vuln --include-dev-deps --skip-dirs node_modules .`, picking up
    `package-lock.json`); one `./gradlew vulnScan` covers both dependency graphs.
    - `--include-dev-deps` makes it read the lockfile's devDependencies, which Trivy leaves out by
      default.
      - Why: the SPA is built and tested with them, and most of its dependency updates land there.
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
| `./verify vuln` | `./gradlew vulnScan` (Trivy over both dependency graphs, below), report-only | on demand, at every `/plan-next` and before every release ("Release & deploy", step 1); gating is a delivery decision |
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
    - The service hands Selenium the geckodriver on the image's `PATH` (`InstalledGeckoDriver`), so
      Selenium Manager does not run there.
      - Why: it runs on every browser start otherwise, asks GitHub for a driver and reports usage
        statistics to `plausible.io` (author answer 2a, 2026-12-23).
    - The output of geckodriver and Firefox goes to the container's log (author answer 3a,
      2026-12-23).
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
live in "Versioning & release tags" above, in "Which stand is running?" below and in
[deploy-home-server.md](deploy-home-server.md).

**The release checklist, in order**

1. Gate: the release revision is green in `./verify all`, and its image builds ("Versioning &
   release tags", the release gate).
   - The vulnerability scan runs at the release revision (`./verify vuln`), and the author sees
     its findings by severity before the deploy (author instruction 2026-12-18).
   - It stays report-only until it gates ("Build" above, the bullet "Dependency vulnerability
     scan, Trivy (on-demand)").
2. Dry run: `deploy/epc-deploy deploy --dry-run` ([deploy-home-server.md](deploy-home-server.md)).
3. Rehearsal of the deploy and the rollback ([deploy-home-server.md](deploy-home-server.md), "Rehearsing on the
   work machine").
4. Release comparison of the previous release against the candidate ([testing.md](testing.md),
   "Scripted comparison").
5. Rollback statement: what a rollback moves back, for the one step it was proven on
   ([deploy-home-server.md](deploy-home-server.md), step 7).
6. Deploy, behind the pre-flights of `deploy/epc-deploy` ([deploy-home-server.md](deploy-home-server.md), the
   "Order" bullet).
7. Verify ([deploy-home-server.md](deploy-home-server.md), step 6).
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
    the running container is touched ([deploy-home-server.md](deploy-home-server.md), step 4).

**Schema changes expand only**

- The new column or table goes beside the old, never in its place (`V4`'s `timeStampEpochMillis`
  beside `timeStamp`, "Schema migrations (Flyway)" below).
- The release writes both, the old exactly as the previous release writes it.
- While both stand, the new release fills each value the new still lacks from the old at every
  start.
- The migration that drops the old fills what is still missing first, as `V13` does.
- The old goes later as its own backlog row, once the release is stable (as `V13` dropped the
  timestamp texts).
  - Why: while the old stands, the previous release stays a working rollback target.
  - The drop closes the way back to every release that reads the old.

## Which stand is running?

```sh
docker inspect --type container -f '{{.Config.Image}}' epc
docker inspect --type container -f '{{index .Config.Labels "org.opencontainers.image.version"}} {{index .Config.Labels "org.opencontainers.image.revision"}}' epc
docker images evergore-protocol-collector    # which tags are available to roll back to
```

- **The home server runs `0.6.0`** since 2026-12-24, its deploy finished at 18:52 UTC (image
  revision `9e1f318a`).
  - `pre-0.6.0`, the `0.5.1` image, is the rollback target, together with the copy of the database
    that deploy took.
  - The guild reaches it through the reverse proxy over HTTPS since its move on 2026-12-11 in the
    evening, right after the deploy of `0.5.1`, before the night run; the container's port binding is
    `127.0.0.1:8080:8080` since then.
- The container runs under the fixed name **`epc`** on the home server (see the deploy steps in [deploy-home-server.md](deploy-home-server.md)), so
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

- The deploy itself, `deploy/epc-deploy`, with its rehearsal ("Rehearsing on the work machine") and
  its steps 1 to 7: [deploy-home-server.md](deploy-home-server.md) (decision 2026-12-04).

**Database compatibility:** the `bankEntries` / `storageEntries` columns, their `timeStamp` text
excepted, and the `bank_placement_<avatar>` meta keys are stable, and the `timeStampEpochMillis` columns
(`V4`), the `last_updated_at` key, the `account` table (`V5`), the `usage_record` table (`V6`), the
`shown_blueprint_movement` table (`V7`) and the `stock_reading` and `stock_holding` tables (`V8`) are
additive, as are the `restock_threshold` table (`V11`), the nullable `category` column of
`stock_holding` (`V14`), which no row of an earlier reading holds, and the `stock_page_choice` table
(`V15`); `V9` rebuilds `account` with the wider
`role` check, every column kept, and `V10` and `V12` rebuild `usage_record` with the wider `what`
check, every row and the index kept; `V13` rebuilds both ledgers without their `timeStamp` text, every
row kept, and deletes the `last_updated` key; `V16` turns the four storage sums per avatar from gold
into thousandths of a gold and renames the keys `bank_withdrawl_<avatar>` and
`storage_withdrawl_<avatar>` to `bank_withdrawal_<avatar>` and `storage_withdrawal_<avatar>`.

**Schema migrations (Flyway):** `SqliteDatabase.open` runs `src/main/resources/db/migration` before
it opens the connection source, so the first start of a new version migrates the live database. `V1` creates
the pre-Flyway tables `IF NOT EXISTS`, so it is a no-op on a database that already has them and
still repairs one that is missing a table; `V2` rebuilds all three tables with `NOT NULL` on every
column, copying every row into the new table; `V3` adds an index on `(avatar, timeStamp)` to each
ledger and touches no row; `V4` adds a nullable `timeStampEpochMillis` beside each ledger's `timeStamp`,
with an index on `(avatar, timeStampEpochMillis)`, and touches no row; `V5` creates the empty `account`
table with a unique index on its `name_key` and touches no other table; `V6` creates the empty
`usage_record` table with an index on `(account_key, at_epoch_millis)` and touches no other table;
`V7` creates the empty `shown_blueprint_movement` table, which holds the blueprint movements the last
successful read of the protocols found, and touches no other table; `V8` creates the empty
`stock_reading` table (one row per nightly reading of the guild's stock: the instant it started,
unique, and the Gildenkasse's gold) and the empty `stock_holding` table (the holdings of a reading
per storage, item, quality and variant, the quality `-1` where an item has none, the variant `''` or
`+1`), and touches no other table; `V9` rebuilds the `account` table (SQLite cannot alter a `CHECK`)
so that `role` admits `'TRADER'` beside `'MEMBER'` and `'ADMIN'`, copying every row and recreating the
unique index on `name_key`, and touches no other table (no table references `account`); `V10`
rebuilds the `usage_record` table the same way so that `what` admits `'VIEW_STOCK'` (the view of the
stock page), copying every row with its `id` and recreating the index on `(account_key,
at_epoch_millis)`, and touches no other table; `V11` creates the empty `restock_threshold` table
(one row per item, quality and variant the guild restocks by, the threshold a whole number from 1 to
1,000,000, the quality `-1` where an item has none, the variant `''` or `+1`) and touches no other
table; `V12` rebuilds the `usage_record` table once more so that `what` admits `'VIEW_THRESHOLDS'`
(the view of the page "Schwellen"), copying every row with its `id` and recreating the index on
`(account_key, at_epoch_millis)`, and touches no other table; `V13` rebuilds both ledgers without
the `timeStamp` text and the index on it, `timeStampEpochMillis` now `NOT NULL`, copying every row in
the order it was stored and recreating the index on `(avatar, timeStampEpochMillis)`, brings
`last_updated_at` in step with `last_updated` and deletes that key, and touches no other table;
`V14` adds a nullable `category` column to `stock_holding` (`ALTER TABLE … ADD COLUMN`, the game's
heading an item stands under) and touches no row, so a reading kept before it answers its holdings
without a category; `V15` creates the empty `stock_page_choice` table (one row per item, quality and
variant someone chose for, `shown` `1` or `0`, the quality `-1` where an item has none, the variant
`''` or `+1`; it shares no row with a threshold) and touches no other table;
`V16` rewrites the six sums per avatar in `metaInformation`: the four storage sums as whole
thousandths of a gold, the two withdrawals under a key spelled `withdrawal`, and touches no other key
and no other table.
What this means for a deploy:

- **Take the backup first** (step 1 of the deploy in [deploy-home-server.md](deploy-home-server.md) already does), because `V2` rewrites all three
  tables and `V13` both ledgers rather than altering them in place.
- The rebuild copies every row inside one transaction: it either completes or leaves the database as
  it was. `ProductionSnapshotMigrationCheck` proves that against a copy of the real snapshot and is
  the step to repeat before **every** deploy that carries a new migration:
  `./gradlew test --tests ProductionSnapshotMigrationCheck -DprodSnapshot.check=true
  -DprodSnapshot.file=<snapshot> --rerun --no-build-cache`. Measured 2026-09-07 on 7,285 bank + 230,084 storage + 169 meta
  rows: counts unchanged, the SHA-256 over every row of every table identical before and after,
  `V1`/`V2` both recorded successful, a second run a no-op.
  - The class is named without a `*`: a pattern that ends in one also starts every acceptance
    scenario.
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
- **`V13` copies both ledgers once more:**
  - on a compact synthetic file (3,000 bank and 40,000 storage rows, 2026-12-22) it took 0.1 s;
  - that file grew from 10.1 MB to 15.3 MB;
  - on a copy of production of 22.12.2026 (8,390 bank and 270,064 storage rows, 2026-12-24):
    - in the devcontainer's own file system it took 1.5 s of the 1.7 s `V9` to `V16` took together;
    - on the bind mount of the rehearsal it took 2 min 8 s;
    - the file grew from 78.5 MB to 105.0 MB over `V9` to `V16`;
  - on the home server `V12` and `V13` together took under 2 s (2026-12-24).
- **`V13` fills each ledger row's missing instant from its text before it drops the text:**
  - the text is read as UTC, the form a release before `V4` writes in the container's zone;
  - the six-digit fraction counts as milliseconds (`.000123` is 123 ms);
  - a row that has its instant keeps it;
  - only a database a release before `V4` wrote to last holds a row without one.
- **`V13` sets `last_updated_at` from the Berlin minute `last_updated` before it deletes that key,**
  where the instant is missing, unreadable or names another minute:
  - in the hour the clocks go back it takes the first pass, the one a release before `V4` serves;
  - a `last_updated` that names no minute goes and leaves `last_updated_at` as it is.
- **`V16` converts a stored storage sum to the nearest thousandth of a gold:**
  - every exact value is a whole number of thousandths ([domain-model.md](domain-model.md)), so the
    rounding takes off the floating-point error alone;
  - a bank sum keeps its text: it is whole gold;
  - the dead keys `storage_goods_value_<avatar>` ("Notable runtime risks") stay as they are.
- **`V16` fails on a stored sum that does not convert to its exact unit** (NaN, Infinity, a text that
  is no number, a storage sum from 9 trillion gold on, above or below zero, a bank sum that is no
  whole number):
  - the log names `CHECK constraint failed: every_stored_sum_converts_to_its_exact_unit`;
  - the process keeps running and answers every address with a 500, `/health` included (measured
    2026-12-22), which is loud enough (author answer of that day);
  - the migration rolls back whole, so fixing the row and restarting migrates cleanly;
  - find the row with `SELECT key, value FROM metaInformation WHERE key GLOB 'storage_*' OR key GLOB
    'bank_*';`;
  - the next recompute overwrites the sum, so `0` is a safe repair.
- A row that carries a `NULL` in any column but the instant, and a ledger row that has neither an
  instant nor a text that names one, **fails the migration** instead of being dropped. That is
  the intended strict behaviour (engineering-handbook §3), and the production snapshot holds no row
  with such a `NULL` in any of the three tables. The
  failed migration rolls back whole, so fixing the row and restarting migrates cleanly with no
  `flyway repair` in between.
  - The server starts all the same and answers every request with a 500, `/health` included, since
    each access to the database runs into the failed migration (seen 2026-12-22 in a container).
- Rolling back to `0.5.0` over a database at `V8` is safe, and so is starting `0.5.1` again after
  it:
  - `0.5.0` ignores `V7` and `V8` as newer migrations;
    - it logs `Schema "main" has a version (8) that is newer than the latest available migration
      (6) !`;
  - it leaves the `shown_blueprint_movement`, `stock_reading` and `stock_holding` tables unread;
  - it keeps the meta key `legacy_movements_until` that `0.5.1` set;
  - the next start of `0.5.1` runs no migration.
  - Proven 2026-12-11 on a copy of the database the `0.5.1` side had written in the release
    comparison over the 15.10.2026 snapshot, one side after another on the same copy (`0.5.1`,
    `0.5.0`, `0.5.1`), without the game login, so none collected.
  - In that run a blueprint movement stored by `0.5.1` with ` (Plan)` after the boundary, and by
    `0.5.0` again under the name without it, counted twice in the storage placement of its member
    under `0.5.1`.
  - With the row of `0.5.0` removed, it counted once.
    - That `0.5.0` stores such a movement again was proven by a unit run of its extractor.
- **`0.6.0` closes the way back to every earlier release over the database it ran on:**
  - `0.5.1` ignores `V9` to `V13` as newer migrations, and by the same rule `V14` to `V16`
    (not run);
  - at its first access to the database its fill of the missing instants then reads the dropped text;
    - it fails with `no such column: timeStamp` and changes no row;
    - the server starts, but its job of the daily collection cannot be created, so it collects
      nothing;
  - `0.5.0` carries the same fill; it was not run;
  - a build before `V9` cannot read the role `TRADER` either.
  - The way back to `0.5.1` is the copy the deploy takes first, which holds `V8`
    ([deploy-home-server.md](deploy-home-server.md), step 7).
  - Proven 2026-12-22 on copies of a synthetic database `0.5.1` had written (3,000 bank and 40,000
    storage rows), without the game login, so none collected:
    - `0.6.0` applied `V9` to `V13`;
    - `0.5.1` over the result failed as above;
    - over the restored copy `0.5.1` started and recomputed;
    - `0.6.0` over that file applied `V9` to `V13` again and kept every ledger row.
  - Proven again 2026-12-24 by the scripted rollback on a copy of production of 22.12.2026, after
    `0.6.0` had applied `V9` to `V16` and collected once from the game:
    - `0.5.1` was `UP` after 100 s over the restored copy, with its ledger rows and stock readings;
    - the file set aside kept the rows `0.6.0` had added.
- **The way back to a release before `0.5.0` is closed:**
  - `0.4.0` starts on a database at `V13` and fails to recompute every member, with
    `no such column: 'timeStamp'` (same day, same copies);
  - no release before `0.5.0` was run on a database at `V8`, the schema of the copy the deploy of
    `0.6.0` takes.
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
| Evergore login | `evergore.credentials.username` / `.password`, **both required**, env-injected as `EVERGORE_CREDENTIALS_USERNAME` / `EVERGORE_CREDENTIALS_PASSWORD` (bound by the `CredentialsConfiguration` `@ConfigurationProperties` record) | The game account `SeleniumGameSessions` signs in with (startup rule: bullets below the table). |
| `evergoreFolder` | `c:\evergore` | Windows path; unused on the Linux container scrape path. |
| DB path | `database/temp.sqlite` | JDBC `jdbc:sqlite:database/temp.sqlite`; under Docker → mounted `/database/temp.sqlite`. |
| Public paths | `evergore.security.public-paths` in `application.yml`: `/login`, `/login/**`, `/api/v1/login`, `/api/v1/login/new-password`, `/health` (bound by the `SecurityConfiguration` `@ConfigurationProperties` record) | The **only** login-free surface; Ant patterns, matched against the canonicalized path by `PublicPaths`. Everything not listed needs a login, so a new controller is protected by default. Empty or unset ⇒ everything is protected (fail closed), which makes a misconfiguration a visible redirect to the login page on `/` rather than a silent hole. |
| Rate limit | `evergore.rate-limit.*`: `max-requests-per-interval` `30`, `interval` `10s`, `block-duration` `1m`, `max-tracked-clients` `10000`, `anonymous-burst` `10`, `anonymous-refill-interval` `10s` (bound by the `RateLimitConfiguration` `@ConfigurationProperties` record) | Request throttle in `RateLimitFilter`: `max-requests-per-interval`, `interval` and `block-duration` are a pot's of requests with a login, the two `anonymous-*` settings a client IP's bucket of requests without one, `max-tracked-clients` bounds the IPs and accounts tracked (details: bullets below the table). |
| Reverse proxy | `evergore.reverse-proxy.address`, env-injected as `EVERGORE_REVERSE_PROXY_ADDRESS`, blank when unset (bound by the `ReverseProxyConfiguration` `@ConfigurationProperties` record) | The one network address of the reverse proxy (what the service takes from it: [architecture.md](architecture.md), "Layers & responsibilities (condensed)"): an IPv4 dotted quad without leading zeros, or an IPv6 address in hex groups without brackets, zone, prefix or port. Unset or blank names no reverse proxy, and then no forwarded header is believed. Anything else refuses the start (`ReverseProxyStartupValidator`) with `Configuration property 'evergore.reverse-proxy.address' must be one network address, or unset or blank to believe no reverse proxy.` The author enters the value at deploy time; it stands in no repository file (its limit: bullets below the table). |
| Host resolution | `micronaut.server.host-resolution.host-header: Host` in `application.yml` | The host Micronaut resolves for a request comes from its `Host` header alone, so a client's `X-Forwarded-Host`, `Forwarded`, `X-Forwarded-Proto` or `X-Forwarded-Port` does not change it; Micronaut's default (`DefaultHttpHostResolver` with `ProxyHeaderParser`) would read them from any client. `HostResolutionTest` pins it for `X-Forwarded-Host` and `Forwarded`. Nothing under `src/main` reads `X-Forwarded-Host`, `Forwarded` or `X-Real-IP`. |
| Password hash | `evergore.password-hash.*`: `memory-kibibytes` `65536`, `iterations` `3`, `parallelism` `1`, `max-concurrent` `2` (bound by the `PasswordHashConfiguration` `@ConfigurationProperties` record, the defaults declared on the record, not in `application.yml`) | The Argon2id cost of `Argon2idPasswordHasher` (64 MiB, 3 iterations, one lane) and how many hashes or checks run at once: a further one waits for a permit and is never refused, so the heap holds at most `max-concurrent` times 64 MiB of them. A `max-concurrent` below `1` fails the start (`PasswordHashStartupValidator`), naming the property. The test profile sets `1024` and `1`. |
| Usage writing | `evergore.usage-writing.*`: `capacity` `10000`, `batch-size` `500`, `close-bound` `10s` (bound by the `UsageWritingConfiguration` `@ConfigurationProperties` record, the defaults declared on the record, not in `application.yml`) | How many usage records wait for their write at most (one more is dropped and counted), how many one write takes, and how long the close of the context waits for the writer before it counts what is left as lost. |
| Collector initial delay | `evergore.collector.initial-delay` `30s` in `application.yml` (read by the job's `@Scheduled(initialDelay = …)`, pinned by `CollectorInitialDelayTest`) | How long after the start the scheduler holds the first daily collection ("Scheduled job"). `application-test.yml` sets `3650d`, so no boot test scrapes; a boot test that awaits the first collection sets `0s` with `@Property`. |

- **The Evergore login is mandatory at startup:** either value unset or blank and the app refuses to
  boot (`CredentialsStartupValidator` logs an error naming the variable and throws; an unset variable
  binds as an empty `Optional` and reaches it), so a missing login cannot degrade into a silent
  logged-out scrape. No value lives in the repo or in the image.
- **The rate limit** (`RateLimitFilter`, filter order 3, behind the audit log and the login reading and ahead of the access
  filter):
  - a request is anonymous when it has no valid login: none at all, an altered, ended or logged-out
    one; a request to the login's own paths (`/api/v1/login` and below, `LoginPaths`) is anonymous
    too, whatever cookie it carries, so no member guesses another's password out of a pot;
  - the IP of both kinds of request is its `ThrottleKey`: an IPv6 address counts by its /64; an
    IPv4 address, an IPv4-mapped IPv6 address (`::ffff:203.0.113.7`) and a text that is no address
    each count by themselves, whole; the log keeps the whole address;
    - why the /64: a client holding one can change its address with every request;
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
- **What the reverse proxy sends** (Caddy, set up in the author's administration context):
  - it sets `X-Forwarded-For` and `X-Forwarded-Proto`;
  - it drops a client's own values of those two and of `Forwarded` and `X-Real-IP`;
  - it also sets `Via` and `X-Forwarded-Host`, which the service does not read;
  - `Host` passes unchanged.
- **A named limit of the reverse proxy's address:** every sender Docker hands in from the bridge
  gateway reaches the container under that same address: every local process on the home server,
  and, while the port is published beyond loopback, a client Docker relays, as over IPv6.
  - So any of them can set `X-Forwarded-For` or `X-Forwarded-Proto` and be believed.
  - Its likelihood and countermeasure: [risks.md](../risks.md), the row on a sender Docker hands in
    from the bridge gateway.
  - The deploy refuses a named proxy beside a port published beyond loopback, so the proxy is
    named only at the guild's move, beside the `127.0.0.1` binding
    ([deploy-home-server.md](deploy-home-server.md)).
- **Environment YAMLs hold overrides only** (author decision 2026-08-15). Micronaut merges the
  property sources, so `application-<env>.yml` is an overlay on `application.yml`, not a replacement:
  a key it repeats with the same value is duplication that silently rots when the base changes.
  `application-test.yml` therefore carries the raised request budget and anonymous burst, the
  small password-hash cost and the collector's initial delay of `3650d`,
  `application-ratelimit.yml` the lowered budget and burst, and nothing else.
- **`application.yml`** holds Micronaut concerns (app name, Swagger static routes, Netty
  `max-order: 3`) plus the **rate-limit defaults** (`evergore.rate-limit.*`, bound to
  `RateLimitConfiguration`) and the **public-path list** (`evergore.security.public-paths`),
  **no `server.port`** → defaults to **8080**. The settings bound
  from the *environment* are the two secrets of the **Evergore login**
  (`evergore.credentials.username` / `.password` ← `EVERGORE_CREDENTIALS_USERNAME` /
  `EVERGORE_CREDENTIALS_PASSWORD`, via `CredentialsConfiguration`) and the **reverse proxy's
  address** (`evergore.reverse-proxy.address` ← `EVERGORE_REVERSE_PROXY_ADDRESS`, via
  `ReverseProxyConfiguration`). None has a value in
  `application.yml`, so none lives in the repo; `application-test.yml` carries dummy values for the
  two secrets because every boot test would otherwise fail the startup validation.
  - It also sets the host resolution (`micronaut.server.host-resolution.host-header`, table above).
  - It also sets the collector's initial delay (`evergore.collector.initial-delay`, table above).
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
- it applies when the resolved host is `http(s)://localhost…` or `http(s)://127.…` and the
  `Origin`'s host is neither `localhost` nor `127.0.0.1`;
- it answers **403** with an empty body;
- its switch, `micronaut.server.cors.localhost-pass-through`, stays at its default;
- protection against a cross-site request stays the login cookie's `SameSite=Lax`;
- behind the reverse proxy the `Host` is the service's public name, so a member's browser is not
  refused;
- `ForeignOriginTest` pins it: the `Host` `localhost`, `localhost:8080` or `127.0.0.1` with a
  foreign `Origin` is answered 403, a public `Host` with its own `Origin` passes;
- a named limit, not pinned: the `Host` `[::1]` with a foreign `Origin` is not refused by that
  check.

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

`RateLimitFilterTest` pins the throttling of five such raw shapes ([testing.md](testing.md)).

Known limit of a readable head: a request pipelined behind `GET /health` is counted but not
answered (measured on Micronaut 4.10.9).

| Method · Path | Purpose |
|---|---|
| `GET /api/v1/avatars` | JSON overview: per-avatar bank totals. Contract in [frontend.md](frontend.md). |
| `GET /api/v1/avatars/{avatar}/bank?page=N&size=M&sort=C&direction=D` | JSON bank entries for one avatar, newest first unless sorted. |
| `GET /api/v1/avatars/{avatar}/storage?page=N&size=M&sort=C&direction=D` | JSON storage entries for one avatar, newest first unless sorted. |
| `GET /overview`, `/stock`, `/thresholds`, `/avatars/{avatar}/bank`, `/avatars/{avatar}/storage`, `/explanation`, `/admin` | SPA client routes. No controller owns them: `/overview`, `/stock`, `/thresholds`, `/explanation` and `/avatars/**` fall through to the shell with a login, as does `/admin`; without one, a navigation to them is redirected to the login page, so a bookmark works once logged in. |
| `GET /`, `/index.html`, `/assets/**` | The SPA shell and its bundle, all behind a login: a navigation (`GET`, `Accept: text/html`) to `/` or to any page of the dashboard without one is answered **302** to `/login?next=<path and query>` (`AccessFilter`), the guild's old `?token=` link included; a request for `/index.html` or a file under `/assets/` is answered 401. An unknown navigation path **with a login** falls back to the shell; a missing asset and an unknown `/api` path keep their 404. |
| `GET /favicon.ico` | Favicon: behind a login like the rest of the dashboard. |
| `GET /login`, `/login/`, `/login/**` | The login page (`LoginPageController` serves its `login.html` at `/login` and `/login/`) and its own bundle under `/login/assets/`: public, but rate-limited and logged; an unknown path below `/login` keeps its 404, the dashboard's fallback never answers it. |
| `GET /health` | Micronaut management health endpoint, open without a login: the liveness/last-run monitor hook, its details for an admin login only (what it reports and to whom: bullets below the table). |
| `GET /api/v1/stock`, `GET /api/v1/stock?at=<instant>` | JSON, behind any login (a member's too): the guild's newest stock reading, or with `at` the one that started at exactly that instant (an ISO instant as `Instant.parse` reads it, to the millisecond), `{readAt, gildenkasse, holdings}`: `readAt` is the instant the reading started, in UTC and to the millisecond (`2026-01-02T04:00:00Z`, `2026-01-02T04:00:00.123Z`), `gildenkasse` the Gildenkasse's gold, `holdings` `[{storage, item, quality, variant, category, quantity, shown}]` with `storage` `"stadtlager"` or `"gildenlager"`, `item` as the game writes it (a blueprint with its ` (Plan)`), `quality` and `variant` (`"+1"`) left out where the game gives none, `category` the heading the game lists the item under (`"Rohstoffe"`, `"Munition - Bögen"`, `"Baupläne"`), left out for a holding the game counts under none and for one whose category is unknown (a reading kept before the service read categories, or a storage whose categories did not fit its rows), `quantity` summed over the game's rows, and `shown` (`true` or `false`) whether the stock page shows the holding by the choices made now, for a reading asked for by `at` too (the rule: [domain-model.md](domain-model.md), "The guild's stock in the game"); no holding is left out, and no owner and no access mark. A bare **404** while no reading is kept and where none started at the instant `at` names (one between two milliseconds included); a bare **400** where `at` is no instant (empty, a date, a number, text) or lies beyond the range a reading's moment can have in milliseconds (past about the year 292 million, either way). |
| `GET /api/v1/stock/moments` | JSON `{"moments": [...]}`, behind any login: the `readAt` of every kept reading, newest first, empty before the first reading. |
| `GET /api/v1/stock/last-failure` | JSON `{"failedAt": <instant or null>}`, behind any login: the moment the guild stock's last failed reading failed (in UTC, to the millisecond), `null` while none failed since the service started; the service forgets it when it restarts. |
| `GET /api/v1/stock/warnings` | JSON `{"warnings": [{item, quality, variant, quantity, threshold}]}`, behind any login (a member's too): the items of the newest kept stock reading whose `quantity`, the Stadtlager's and the Gildenlager's together, lies strictly under their `threshold`. An item that holds a threshold and that neither storage holds is listed with `quantity` 0. The items are in German alphabetical order of the names, an item's qualities from the highest down and its plain variant before `+1`; `item`, `quality` and `variant` as in `GET /api/v1/stock`. The list is empty (a 200, no 404) while nothing warns and before the first reading, which holds no threshold either: a threshold is set only for an item the page "Schwellen" offers. A failed reading is kept nowhere, so after one the warnings count against the older stock. |
| `GET /api/v1/stock/course?item=<name>&quality=<n>&variant=<text>` | JSON `{"recentFrom": <instant>, "readings": [{readAt, stadtlager, gildenlager}]}`, behind any login (a member's too): the course of one item over every kept reading, newest first. `item` is the name as the game writes it (a blueprint with its ` (Plan)`), taken as sent, `quality` (a whole number) and `variant` (`+1`) only for an item that has them, the plain item being asked for by leaving them out; each is matched exactly, so an item of another quality or variant is another course. `readAt` is the reading's start in UTC to the millisecond, `stadtlager` and `gildenlager` the item's quantity in each storage, 0 in a reading that does not hold it there. `recentFrom` is the newest reading's moment less 30 calendar days on the Berlin clock (the wall-clock hour stays across a change of the clock, so the instant shifts by an hour; a wall-clock time the change to summer time skips gives the moment the clock skips, one the change to winter time doubles gives its first pass); the page only compares instants with it. A bare **404** where no kept reading holds the item with exactly this quality and variant, before the first reading too, and for a `quality` of `-1` or an empty `variant`, which the stored rows use for "none"; a bare **400** where `item` is missing or empty or `quality` is no whole number (text, a fraction, a sign other than `-`, blanks, past the `int` range). An item held once and gone has a course, which counts 0 from then on. |
| `GET /api/v1/thresholds` | JSON `{"items": [{item, quality, variant, threshold, shown}]}`, behind a login with the trader role or the admin role (a member's login is answered 403): the items the page "Schwellen" offers, each once, in German alphabetical order of the names, an item's qualities from the highest down (an item with no quality after them) and its plain variant before `+1`. They are the items of the newest kept stock reading, the Stadtlager's and the Gildenlager's together, and every item that holds a threshold; a failed reading is kept nowhere, so after one the items are the older reading's. `item`, `quality` and `variant` are written as in `GET /api/v1/stock` (`quality` and `variant` left out where the game gives none), `threshold` is a whole number from 1 to 1,000,000 or `null` where the item holds none; before the first reading the items are those that hold a threshold, none at first. `shown` is `true` or `false` where a storage of the newest kept reading holds the item (whether the stock page shows it, by the choice made for it or else by the rule; `true` where any of its holdings is shown) and an explicit `null` where none does, even where someone chose for it. |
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
  - UNKNOWN (no recompute attempted yet), UP (the latest recompute succeeded) or DOWN (the latest
    recompute failed, even after an earlier success), plus the `lastSuccessfulRecompute` timestamp;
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
    reading and are replaced at each stock step, in memory like the other outcomes;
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
  nextCollectionFrom}`:
  - `lastStockReadingFailure` is the instant the last failed reading of the guild's stock failed,
    `null` before one did, and the admin page shows it as „Letzter Fehler beim Lagerbestand“;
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

## Scheduled job

- `EvergoreDataCollectorJob`: `@Scheduled(initialDelay = "${evergore.collector.initial-delay}",
  fixedDelay = "24h")`; the setting is `30s` in `application.yml` ("Runtime configuration &
  secrets").
  - The scheduler holds the first run for the initial delay, so no thread waits on the job during
    it (author answer 16a, 2026-12-12).
  - A close of the context in the delay cancels the pending run, which then starts no
    collection. A run that is already running, or that starts while the context closes, is not
    stopped (the collection that runs at the close, backlog **F38**).
  - Why the scheduler and no wait inside the job: Micronaut's `ScheduledMethodProcessor` resolves
    the job on the scheduled thread at each run and never asks whether the context closes, so a job
    created while `close()` runs misses the destroy pass; a wait inside the job then outlived its
    context.
- Runs, through `GuildCollection`, the steps below, recording each step's own outcome in
  `LastRunStatus` (injected `Clock`) independently:
  - it opens one game session (`GameSessionHolder`): one browser, signed in once, that the protocols
    and the stock are read through and that is closed after the stock reading, after a failed recompute
    too; where it cannot be opened the failure is logged as a warning, the protocols are not read (a
    scrape failure) and only the stock reading signs in on its own, so the stock is read whatever
    became of the protocols (a stock reading whose own sign-in fails too is dated as a failed one);
  - `EvergoreDataExtractor.loadData()`: a scrape failure is logged and does not stop the recompute
    that follows it;
  - `EvergoreDataEvaluator.evaluateData()`: a recompute failure is rethrown, so the
    `PostCollectionHook` only runs after a successful recompute;
  - `GuildStockReading.run()` after the recompute and the accounts, whether or not they succeeded: it
    reads the Stadtlager, the Gildenlager and the Gildenkasse and keeps the reading with the moment
    it started, in milliseconds; where any part cannot be read it keeps nothing, logs the part (and
    the quoted row) at error level, records the failure's date in `LastRunStatus` as of the moment it
    failed and never throws.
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
- **A blueprint movement stored under its cut name before this release counts twice for up to about
  30 days.** The first collections of the release read the game's protocol again, which still shows
  the movement, now with ` (Plan)`: the stored row under the cut name and the new row of the blueprint
  both count until the game stops showing the movement (`BlueprintTwins`). A movement after the
  newest one stored when the first collection of the release starts is never paired, so a real item
  moved beside its blueprint after it, that night included, keeps its count.
- **A rollback of the image to `0.5.0` without the restore counts every blueprint movement the game
  shows during it twice, for good** ("Schema migrations (Flyway)" above).
- Scraping depends on live evergore.de markup/selectors and a valid login → brittle by nature.
- Bundled `gecko-*-win.exe` drivers are Windows-only and version-pinned; the container uses its
  own Firefox/driver. Consider Selenium Manager / WebDriverManager.
- A login that is *present but wrong* (typo, rotated password) still passes the startup check, which
  only tests for a value. It then fails at the sign-in: `SeleniumGameSessions` throws a `GameSessionFailed`
  with the quoted reason, `GameSessionHolder` logs a warning naming the login, the protocols are not read
  (a scrape failure), and the stock reading's own sign-in fails too and is dated as a failed reading.
