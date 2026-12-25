# Deploy to the home server

How a release reaches the home server. The release checklist that orders the steps:
[build-run-deploy.md](build-run-deploy.md), "Release & deploy".

`deploy/epc-deploy` drives a release from the work machine over ssh. The numbered steps below are
its specification: each check it carries is there because that step once failed silently.

```sh
EVERGORE_CREDENTIALS_USERNAME=… EVERGORE_CREDENTIALS_PASSWORD=… \
  EVERGORE_SECURITY_API_TOKEN=<any non-blank value> \
  EVERGORE_REVERSE_PROXY_ADDRESS=<the reverse proxy's address, or blank> \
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
    - where it announces none (0.4.0), it checks `/` and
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
  tag, the three secrets and the reverse proxy's address are parameters or environment variables,
  and a missing one stops the run before it reaches any machine. The repository is public.
- **`EVERGORE_REVERSE_PROXY_ADDRESS` must be set in the caller's environment**, for the deploy and
  the rollback alike:
  - blank is allowed and believes no reverse proxy;
  - unset refuses the run before it reaches any machine;
  - a value holding a newline is refused, since no environment file can carry it;
  - a value that is not blank must be one network address as the service reads it (no port, no
    brackets, no zone, no IPv4-mapped address), or the run stops before it reaches any machine;
  - a value of blanks alone names no proxy, as the service reads it;
  - a named proxy beside a port published beyond loopback (on every address, `0.0.0.0` or `::`)
    refuses the run before anything changes, since Docker hands connections of other senders in
    from the bridge gateway too, the proxy's own address;
    - so the proxy's address is named only at the guild's move, together with the
      `127.0.0.1:8080:8080` binding (author decision 2026-12-06,
      [open-questions.md](../open-questions.md));
  - the value goes into the container's 0600 env file beside the three secrets and `TZ=UTC`
    (step 5);
  - a rollback carries it too, and an older release ignores it;
  - the dry run prints it;
  - what the service does with it, and its limit: [build-run-deploy.md](build-run-deploy.md),
    "Runtime configuration & secrets".
- **`--backup` and `--database-file` are file names, not paths.** They are concatenated onto the
  mount directory, so a value carrying a slash or a `..` would let a rollback copy a file from
  outside the mount over the live database.
- **The secrets never enter a command line** on either machine: they travel over the ssh channel
  into a 0600 file on the host and are removed again once the container is up (step 5).
- **`--dry-run` is a rehearsal, not a print-out.** Every read really runs: container, port binding,
  policy, mount, and the write probe, which appends nothing. Every mutation is printed with its resolved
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
  - A port bound to `127.0.0.1` alone keeps that check valid, since `localhost` reaches it.
  - A port bound to another single address is refused before anything changes, since
    `localhost` cannot reach it (step 5).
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
  [build-run-deploy.md](build-run-deploy.md), "Which stand is running?"). `EPC_DEPLOY_SSH=deploy/ssh-with-password` with `EPC_DEPLOY_SSH_PORT`,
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
    - a 0.4.0 container does not boot without it;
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
  3. Recreate `epc` with exactly the parameters `epc-deploy` uses (deploy step 5: image, the
     running container's `-p` binding with its host address, `--restart unless-stopped`, the 0600
     env file with the three secrets, `EVERGORE_REVERSE_PROXY_ADDRESS` and `TZ=UTC`), only the
     `-v <new>:/database` changed.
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
- Outside a VS Code terminal the devcontainer's credential helper fails (exit 255), and the build and
  `./verify vuln` stop at their first pull.
  - `DOCKER_CONFIG=<an empty directory>` for those commands pulls the public images without a login.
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
     must echo the name, and `docker ps --filter 'name=^epc$'` must print the header line alone. A
     `No such container` is easy to read past, and the copy then runs against a live database.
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
     the devcontainer trap in [build-run-deploy.md](build-run-deploy.md), "Run via Docker") and the
     app would start on an empty database.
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
   and labels from [build-run-deploy.md](build-run-deploy.md), "Versioning & release tags", ships it with `docker save | ssh … docker load`, and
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
     -e EVERGORE_REVERSE_PROXY_ADDRESS=<the reverse proxy's address, or blank> \
     -v "<host>/database:/database" evergore-protocol-collector:<version>
   ```

   - The service reads **no token**: a member logs in with the avatar's name and a
     password of their own ([http-api.md](http-api.md), "The login API"), and a
     variable `EVERGORE_SECURITY_API_TOKEN` left over from an older stand is ignored, the service starts without it.
   - The **Evergore login is mandatory**: either variable unset or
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
   - The service runs in any zone ([architecture.md](architecture.md)); `V13` reads the timestamp
     texts a release before `V4` wrote under this setting as UTC.
   - The fixed `--name` is what makes every command in [build-run-deploy.md](build-run-deploy.md), "Which stand is running?" and in the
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
   - **The script keeps the binding's host address too:**
     - it reads the host address of the `8080/tcp` binding with its port and passes the binding on
       unchanged;
     - `-p 127.0.0.1:<port>:8080` stays loopback-only;
     - an IPv6 host address is carried in brackets;
     - `8080` published on two host addresses, or a host address it cannot read, is refused before
       anything changes;
     - a host address other than loopback (`127.0.0.1`, `::1`) or every address (`0.0.0.0`, `::`)
       is refused before anything changes, since the check at `localhost` cannot reach it;
     - since the guild's move to the HTTPS address on 2026-12-11 (build-run-deploy.md, "Which stand
       is running?"), the binding is `127.0.0.1:8080:8080` and the reverse proxy's address is
       named.
   - **Timeline** (measured 2026-08-16 on both machines): the server answers after ~1 s, the first
     collection starts 30 s after startup (`evergore.collector.initial-delay`), and extraction plus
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
     ([testing-production-parity.md](testing-production-parity.md), "Recompute delta on real data"). **Every count of names is the number of distinct names in the list beside it**,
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
     - the client IP is the connection's address in canonical form, or the member's address the
       named reverse proxy forwards ([architecture.md](architecture.md), "Layers & responsibilities
       (condensed)"); an IPv6 address counts by its /64 ([build-run-deploy.md](build-run-deploy.md),
       "The rate limit");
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
     -e EVERGORE_REVERSE_PROXY_ADDRESS=<the reverse proxy's address, or blank> \
     -v "<host>/database:/database" evergore-protocol-collector:<previous version>
   ```

   - **An image built before the credentials moved out** carries `zugang.txt` inside and ignores the
     two variables, so passing them to such a rollback target is harmless but pointless. Rolling
     *forward* again without them fails at startup, which is the intended noise.

   - **A rollback moves two things back, and the step from `0.6.0` to `0.5.1` needs both.**
     - The *image* alone does not run on the database `0.6.0` ran on: `V13` dropped the timestamp
       texts of both ledgers, which `0.5.1` reads at its first access to the database
       ([build-run-deploy.md](build-run-deploy.md), "Schema migrations (Flyway)").
     - The *database* going back brings those texts back and puts the schema to what the backup
       holds: for the copy the `0.6.0` deploy took, `V8`, the schema `0.5.1` ran on.
     - A backup taken after that deploy holds those texts no more and does not serve the step.
     - The restore discards every row written since the copy was taken, among them:
       - the stock readings, which the game cannot serve again;
       - the restock thresholds;
       - the choices of what the stock page shows;
       - the trader roles.
     - A later deploy of this release runs its migrations from `V9` on again over the restored file.
     - The script prints both halves for the step from `0.6.0` to `0.5.1`.
     - That text holds for the step from `0.6.0` to `0.5.1` only, the one step proven (decision
       2026-10-11).
     - So the script reads the `org.opencontainers.image.version` label of the image `--image`
       names and refuses, before anything is stopped, one that is not exactly `0.5.1`.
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
