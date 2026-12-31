# Blog Web Application

A Java servlet/JSP blog (WAR, Jakarta EE 11) for Tomcat 11, backed by MySQL. Phases 0–6 of `doc/plan.md` are done, and so is the optional phase 7 as the owner chose it (clean-up, the open findings and the reading extras: comment counts, related posts, a sidebar, a monthly archive, pinned posts and an about page). Phase 8, the remaining features the owner asked for, is done: part 1 added meta and Open Graph tags, share links, reading time, author pages with a bio, an avatar and counts, editing one's own comments and an archive grouped by year; part 2 gave the reading pages readable addresses and added a sitemap and `robots.txt`; part 3 put comments under CC BY 4.0, added a "Copy link" button, held new members' comments for an admin's approval and let members ask to become writers; part 4 gave every post a language (marked on its title and text, and a filter "All · English · Русский" on every list and the RSS feed) and let members like posts and save them to a private "Saved" list. Image upload, email notifications and password reset by email are not built (the owner's decision); the plan describes the state and what is left. `doc/cloud-plan.md` proposes how to run the blog on Google Cloud at `blog.crutches.cloud` (Cloud Run, Cloud SQL over Private Service Connect, a load balancer with Cloud Armor and Cloud CDN, OpenTofu, Binary Authorization and a deploy workflow); its first parts are done: sessions live in MySQL (a hand-written store, cookie `BLOG_SESSION`), so several Tomcat instances share them, the application trusts the proxy's forwarded headers, and the schema is built by numbered migration scripts with a hand-written runner that can sign in with a Google Cloud IAM token ("Migrations" below); there are health checks for the probes, security headers on every response and a day's caching of the static files ("Health checks, security headers and caching" below), JSON logs in Cloud Run, and a container image that Docker Compose runs as two instances behind a proxy ("Container image" below). That completes phase B, the cloud-ready code. Phase C built the foundation and a staging environment, which every merge to `main` now deploys by itself after its smoke tests (`doc/cloud-runbook.md`); phase D, production at `blog.crutches.cloud`, is next.

## Build and run

You need a JDK 17 or newer (the code is compiled with `--release 17`, and Tomcat 11 needs Java 17). The build and the tests are verified on JDK 17 and 25, by CI on every push. Maven is not needed: the wrapper downloads Maven 3.9.16 on first use. On Windows use `mvnw.cmd` instead of `./mvnw`.

```bash
./mvnw clean verify        # compile, run the unit tests, build target/blog.war
./mvnw clean verify -Pit   # also the integration tests against a throwaway MySQL in Docker
./mvnw test                # unit tests only
./mvnw dependency:tree     # show the resolved dependencies
```

### Database

The application needs MySQL 8.4 or later. The simplest way to get one is Docker Compose:

```bash
docker compose up -d db    # MySQL 8.4.13 on 127.0.0.1:3306: on first start the database, the migrations and the seed
docker compose down -v     # remove the container and its data, to build it again on the next `up`
```

On first start, when its data volume is empty, the container runs `src/main/sql/docker-init.sh`, which builds the development database in three steps: `create.sql` (the empty `blog` database and two accounts), the migration scripts of `src/main/resources/db/migrations` in order (recorded in `schema_version`, so a later run of the migration runner finds nothing to do), and `seed-dev.sql` (four posts, a few comments, 21 tags and six accounts). The Compose setup was verified on 2026-11-16 with Docker Engine 29.10.0 and Docker Compose v5.7.1, and with the migrations on 2026-12-14: the container is healthy within seconds, and after `docker compose down -v` the next `up` builds the database again.

Without Docker, do the same three steps with your own MySQL 8.4:

```bash
mysql -u root -p < src/main/sql/create.sql     # drops and recreates the empty blog database; the accounts
./mvnw -q compile exec:exec@migrate            # the migration runner, as blog-migrate
mysql -u root -p < src/main/sql/seed-dev.sql   # development data
```

The seeded accounts are listed at the top of `seed-dev.sql`; every password is the login followed by `-dev` (for example `admin` / `admin-dev`). `create.sql` creates the database account the application uses, `blog` / `blog-dev` (the migration `V002__grants.sql` lets it read and change rows in the `blog` schema, nothing else), and the migration runner's account `blog-migrate` / `blog-migrate-dev` (every right on `blog.*`, with the grant option). All of these are for local development only, and `create.sql` drops the database: never run it against a real one.

### Migrations

The schema is built and changed only by numbered, forward-only SQL scripts in `src/main/resources/db/migrations` (packaged into the WAR as `WEB-INF/classes/db/migrations`): `V001__schema.sql` (every table, index and foreign key, and the three roles) and `V002__grants.sql` (the rights of `blog`). The hand-written runner `by.bsuir.blog.migrate.Migrate` applies the ones a database lacks:

- It takes MySQL's named lock `blog-migrate` (`GET_LOCK`, waiting up to `BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS`, 60 by default), so two runs never overlap; the second one finds the work done.
- It creates the table `schema_version` if it is missing: per script its number, description, file name, SHA-256 (carriage returns left out), start time in UTC, duration and a success flag.
- It refuses to run when an applied script has changed (another checksum), when a script with a lower number than an applied one is missing, or when a script failed before. A newer database than the build (after a rollback) is only a warning.
- It applies each missing script statement by statement (its own splitter, which knows quotes, backticks and comments; no `allowMultiQueries`), recording the script as started first and as successful at the end, and logs every step to standard output. It exits with 0, or 1 when it refused or failed (2 for wrong arguments).

**Changing the schema** is a new script `V003__<what>.sql` (three digits, words joined by `_`), plus the entity or DTO and its definition in `BlogMetadata`; `BlogMetadataTest` checks the mapping against the scripts and `MigratedSchemaIT` against the migrated database. **Never edit a script that has run anywhere but on your machine** (`MigrationChecksumsTest` holds the released checksums and fails on a change). Changes are expand-then-contract: the previous version of the application must still work on the new schema (add a column as `NULL` or with a default, start using it in the next release, drop the old one a release later), because a rollback runs old code on the new schema; there are no down-migrations. Locally, after pulling a new script, run `./mvnw -q compile exec:exec@migrate`, or rebuild the database with `docker compose down -v`.

**A failed script** cannot be rolled back, because MySQL commits each DDL statement at once. The runner stops at the failing statement, leaves the script's row with `sv_success = 0` and refuses every later run with a message naming the script. To recover: find out which of its statements took effect (the log names the failing one), undo them (or finish the script) by hand, delete the row (`DELETE FROM schema_version WHERE sv_version = 3`), fix the script if it has never run elsewhere, and run again.

**Settings** come only from the `BLOG_MIGRATE_*` environment variables (nothing in the WAR), listed in "Environment variables" below. The account needs every right on the schema and the grant option; the URL must set `connectionTimeZone=UTC`, `forceConnectionTimeZoneToSession=true` and `characterEncoding=UTF-8`, like the application's.

With `BLOG_MIGRATE_AUTH=iam` (Google Cloud, `doc/cloud-plan.md` decision C9) the runner fetches an access token of its service account from the metadata server (`Metadata-Flavor: Google`) and signs in with it as the password. MySQL's IAM sign-in sends that token in clear text (the client plugin `mysql_clear_password`, which Connector/J enables by default and uses only over TLS), so the runner refuses a URL without `sslMode=REQUIRED`, `VERIFY_CA` or `VERIFY_IDENTITY` (`VERIFY_IDENTITY` in the cloud).

The runner needs only the WAR's classes and libraries, no Tomcat: from an unpacked WAR, `java -cp 'WEB-INF/classes:WEB-INF/lib/*' by.bsuir.blog.migrate.Migrate`; the container image holds the WAR unpacked, so the Cloud Run job runs that with the image ("Container image" below). `./mvnw -q compile exec:exec@migrate` runs it on the development database with the settings of `create.sql` (`-Dmigrate.url=…`, `-Dmigrate.username=…`, `-Dmigrate.password=…` for another).

**The first admin** of a new database: sign up on the site, then run the runner once with `--promote-admin=<login>`, which gives that member the role admin and does nothing else (`./mvnw -q compile exec:exec@migrate -Dmigrate.args=--promote-admin=alice` locally; in the cloud the migration job with that argument). Their next request sees the role. Later admins are promoted in the admin area.

The connection settings are in `src/main/resources/db.properties`, and they are local development defaults: `jdbc:mysql://localhost:3306/blog` as `blog` / `blog-dev`. Any key can be overridden by an environment variable of the server process named `BLOG_DB_` followed by the key in upper case with underscores between words, which takes precedence over the file:

```bash
BLOG_DB_URL='jdbc:mysql://db.example.org:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8&connectTimeout=5000&socketTimeout=10000' \
BLOG_DB_USERNAME=blog BLOG_DB_PASSWORD='…' BLOG_DB_MAX_CONNECTIONS=20 \
./mvnw verify cargo:run
```

Give real credentials that way (on a standalone Tomcat, for example in `bin/setenv.sh`), never in `db.properties`. The application starts even if the database is not reachable yet; until it is, pages that need it show an error page, and it connects by itself once the database is up.

The URL must keep `connectionTimeZone=UTC`, `forceConnectionTimeZoneToSession=true` and `characterEncoding=UTF-8` (dates are stored in UTC, text as utf8mb4). Without them the application does not start: the log says which parameters `BLOG_DB_URL` lacks (never its values), and Tomcat reports "One or more listeners failed to start" and leaves the application stopped (404 at every address). The migration runner applies the same rule to `BLOG_MIGRATE_URL`.

**Logs.** Locally the application writes `${catalina.base}/logs/blog.log` (Cargo: `target/cargo/configurations/tomcat11x/logs/`) and warnings to the console. When the environment variable `K_SERVICE` is set, as Cloud Run sets it, it writes one JSON object per line to standard output instead, which Cloud Logging reads as structured entries (severity, time, message with the stack trace in it, logger, thread); try it with `K_SERVICE=blog ./mvnw verify cargo:run`. The migration runner does the same in a Cloud Run job (`CLOUD_RUN_JOB`). Tomcat's own messages stay plain text.

### Run locally

```bash
./mvnw verify cargo:run    # Tomcat 11.0.29 at http://localhost:8080/blog/
```

Stop it with Ctrl-C. The first run downloads Tomcat from Maven Central into `target/cargo`. Another port: `-Dblog.port=8081`. Cargo deploys under `/blog`; the application builds its redirects from the request's context path (since phase 7 part 1), so another one works too (`-Dblog.context=/journal`).

The reading pages have readable addresses (since phase 8 part 2): the feed at `/blog/` (`?page=2` for the next page; since part 4 `?lang=ru` or `?lang=en` on every list and on the RSS feed shows the posts in one language), a post at `/blog/post/<slug>`, `/blog/category/<slug>`, `/blog/tag/<title>`, an author at `/blog/author/<login>` (with `/posts` and `/comments`), `/blog/archive/2022/01`, `/blog/tags`, `/blog/about`, `/blog/search?q=…`, the RSS feed at `/blog/feed.xml`, and `/blog/sitemap.xml` and `/blog/robots.txt` for search engines (crawlers read `robots.txt` only at the root of a host, so deploy at the root context or copy it there). The old `/blog/controller?action=…` addresses of these pages redirect permanently (301) to them; forms, the editor, the settings and the admin area stay at `/blog/controller?action=…`.

### Behind a proxy that terminates TLS

`META-INF/context.xml` configures Tomcat's `RemoteIpValve`, so that behind a proxy such as Cloud Run's front end or a load balancer the application sees the browser's scheme (`https`, port 443) and the client's address, and writes `https://` into its canonical links, RSS feed, sitemap, `robots.txt` and share links and marks the session cookie `Secure`. It believes `X-Forwarded-Proto` and `X-Forwarded-For` only from a direct peer in a private, loopback or link-local range (Tomcat's default; Cloud Run's proxy comes from 169.254.0.0/16), so do not expose Tomcat directly on a network where untrusted hosts have such addresses. A load balancer in front of that proxy appends its own address to `X-Forwarded-For`; list it in the environment variable `BLOG_TRUSTED_PROXIES` (CIDR, comma-separated, e.g. `34.1.2.3/32, 2600:1901::1/128`), or every client appears as the load balancer. Tomcat reads environment variables into `context.xml` only when started with `-Dorg.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource` (in `JAVA_OPTS`; `cargo:run` sets it); otherwise give `-DBLOG_TRUSTED_PROXIES=…` as a system property. Unset, nothing further is trusted.

### Health checks, security headers and caching

Two plain-text addresses are for probes and monitoring (cloud phase B part 5), outside the controller, the access check and the sessions; both send `Cache-Control: no-store`, and `robots.txt` disallows them:

- `/blog/health/live`: `200 live`, at once, without touching the database (Cloud Run's liveness probe: a database outage must not get instances restarted; pages show the 500 page meanwhile and recover by themselves);
- `/blog/health/ready`: `200 ready` if the connection pool lends a connection (it goes straight back), else `503 unavailable` (the startup probe, so a revision that cannot reach the database gets no traffic, and later the uptime check). A failure is logged once at WARN, the recovery at INFO. Measured: a few milliseconds when the database is up or refuses connections (container stopped); about 10 seconds when the server accepts connections but does not answer (`socketTimeout`), plus up to 2 seconds per idle connection the pool checks first (`validationTimeoutSeconds`). Probe settings for Cloud Run: `doc/cloud-plan.md`, section 3.

Every response (pages, redirects, error pages, static files, the feed, the health checks) carries the security headers of `filter.SecurityHeadersFilter` (part 6): `Content-Security-Policy: default-src 'self'; img-src 'self' https:; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Cross-Origin-Opener-Policy: same-origin`, `Permissions-Policy: camera=(), geolocation=(), microphone=()`, and `Strict-Transport-Security: max-age=31536000` on HTTPS requests only (including those a trusted proxy marks with `X-Forwarded-Proto: https`). Scripts, styles and fonts come only from the blog itself; a post's images may also be any `https:` address. Loading anything from another origin means changing the policy.

The static files under `/css/`, `/js/` and `/fonts/` are sent with `Cache-Control: public, max-age=86400` (part 7, `filter.StaticCacheFilter`), for browsers and Cloud CDN; a missing file (404) and every page, redirect, feed, sitemap, `robots.txt` and health answer are not. The files' names carry no version, so after a deploy a reader may see the old CSS or script for up to a day; a longer `max-age` would need versioned file names.

### Container image

`Dockerfile` builds the image Cloud Run will run: Tomcat 11.0.29 on a Java 17 JRE (Temurin), with the blog at the **root context** (`/`, not `/blog`). Both base images are pinned by digest. The WAR is built inside the image (the Maven wrapper on JDK 17; the tests are left to CI) and unpacked into `webapps/ROOT`, so the same image also runs the migration runner. Tomcat runs as an unprivileged user (uid 10001) that can write only its `logs`, `temp` and `work` directories, has no shutdown port and none of its default applications, logs one line per message to the console and no access log (Cloud Run logs requests), and its own error pages name no version.

```bash
docker build -t blog .
docker run --rm -p 127.0.0.1:8081:8080 \
  -e BLOG_DB_URL='jdbc:mysql://<host>:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8&connectTimeout=5000&socketTimeout=10000' \
  -e BLOG_DB_PASSWORD='…' blog                # http://127.0.0.1:8081/
docker run --rm -e BLOG_MIGRATE_URL='…' -e BLOG_MIGRATE_USERNAME=blog-migrate -e BLOG_MIGRATE_PASSWORD='…' blog \
  java -cp '/usr/local/tomcat/webapps/ROOT/WEB-INF/classes:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*' by.bsuir.blog.migrate.Migrate
```

The container listens on port 8080 (Cloud Run's default). Measured on 2026-12-14: 487 MB; ready (`/health/ready` 200) about 2.5 seconds after start; the first page then takes about 2 seconds while Tomcat compiles the JSPs; about 165 MiB of memory at idle. `JAVA_OPTS` is set for a 1 GiB instance (heap at most 70 %, the serial collector, exit on running out of memory).

**Two instances behind a proxy, locally.** The Compose profile `app` runs what the cloud will:

```bash
docker compose --profile app up -d --build --wait   # http://127.0.0.1:8081/
docker compose --profile app logs -f proxy          # which instance answered each request
docker compose --profile app down                   # add -v to drop the database too
```

It starts `db`, then `migrate` (the runner from the image, once; it finds the schema current), then `app1` and `app2` (the image, each with 1 CPU and 1 GiB, a read-only file system and JSON logs, connecting as `blog`), then `proxy`, nginx on `127.0.0.1:8081`, the only published port. nginx sends requests to the two instances in turn with no stickiness, so a member's consecutive requests land on different instances: logging in, a form and its CSRF token work only because sessions live in MySQL. nginx sets `X-Forwarded-For` and does not send `X-Forwarded-Proto` (it does not terminate TLS); to see what Tomcat does with Cloud Run's `https`, send it from one instance to the other, a private address it trusts:

```bash
docker compose --profile app exec app1 curl -si -H 'X-Forwarded-Proto: https' -H 'Host: blog.example.org' http://app2:8080/robots.txt
# Strict-Transport-Security: max-age=31536000 … Sitemap: https://blog.example.org/sitemap.xml
```

`docker compose up -d db` and the integration tests' `db-it` are not affected by the profile. The browser checks assume the context path `/blog` in a few places, so run them against Cargo.

### Environment variables

Everything that differs between a laptop, the Compose setup and the cloud is an environment variable; the WAR and the image are the same everywhere.

| Variable | Read by | Meaning |
|---|---|---|
| `BLOG_DB_URL`, `BLOG_DB_USERNAME`, `BLOG_DB_PASSWORD` | the application | the database; the URL must keep `connectionTimeZone=UTC`, `forceConnectionTimeZoneToSession=true` and `characterEncoding=UTF-8` |
| `BLOG_DB_MAX_CONNECTIONS` and any other `BLOG_DB_<KEY>` | the application | overrides the key of `db.properties` (pool size, timeouts); see the rule below |
| `BLOG_TRUSTED_PROXIES` | Tomcat (`META-INF/context.xml`) | proxies trusted beyond the direct peer, as CIDR blocks (the load balancer's addresses); empty by default |
| `BLOG_MIGRATE_URL` | the migration runner | JDBC URL with the database, with the same three parameters |
| `BLOG_MIGRATE_USERNAME` | the migration runner | an account with every right on the schema and the grant option |
| `BLOG_MIGRATE_AUTH` | the migration runner | `password` (default) or `iam` |
| `BLOG_MIGRATE_PASSWORD` | the migration runner | its password (not with `iam`) |
| `BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS` | the migration runner | how long to wait for another run, 0–3600, default 60 |
| `BLOG_MIGRATE_METADATA_URL` | the migration runner | with `iam`, the token's address (default Google's metadata server; for tests) |
| `K_SERVICE` | the application's Log4j | set by Cloud Run for a service: JSON lines on standard output instead of `blog.log` |
| `CLOUD_RUN_JOB` | the runner's Log4j | set by Cloud Run for a job: JSON lines instead of plain ones |
| `JAVA_OPTS` | Tomcat's `catalina.sh` | JVM options; the image's must keep `-Dorg.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource`, without which `BLOG_TRUSTED_PROXIES` is not read |

**Connections: pool size × instances.** Each instance of the application opens at most `maxConnections` connections (10 in `db.properties`; set it per environment with `BLOG_DB_MAX_CONNECTIONS`, on the Cloud Run service or in `compose.yaml`). That number times the most instances Cloud Run may start, plus one for the migration job and a few for an administrator, must stay below the database's `max_connections`: production, at most 2 instances, needs 2 × 10 + 1 + 2 = 23. Google does not publish a figure per tier; the limit follows from the instance's memory, and `SHOW VARIABLES LIKE "max_connections"` gives it (<https://docs.cloud.google.com/sql/docs/mysql/quotas>, "Maximum concurrent connections"). Check it before raising the instance limit or the pool size.

### Deploy to an existing Tomcat

The application targets Tomcat 11 (Servlet 6.1, `jakarta.*`) on Java 17 or newer; Tomcat 11.0.29 was verified on JDK 17 and 25. Tomcat 10.1 (Servlet 6.0) also runs it (10.1.62 on JDK 17 was verified, with one startup warning that the descriptor's version 6.1 is unknown), but nothing tests it there regularly, so prefer Tomcat 11. It does not run on Tomcat 9 or older.

```bash
./mvnw package cargo:redeploy@manager    # or cargo:deploy@manager, cargo:undeploy@manager
```

uploads the WAR through the Tomcat manager at `http://localhost:8080/manager/text` under `/blog` (another manager: add `-Dtomcat.manager.url=https://host/manager/text`). The manager user needs the `manager-script` role, and its credentials go in `~/.m2/settings.xml`, not in the POM:

```xml
<settings>
  <servers>
    <server>
      <id>tomcatserver</id>
      <configuration>
        <cargo.remote.username>your-manager-user</cargo.remote.username>
        <cargo.remote.password>your-manager-password</cargo.remote.password>
      </configuration>
    </server>
  </servers>
</settings>
```

## Continuous integration

`.github/workflows/ci.yml` runs on GitHub Actions for every push and pull request:

- **Build and unit tests (JDK 17)** and **(JDK 25)**: `./mvnw -B clean verify` on Temurin 17, the minimum, and 25, the newest LTS;
- **Integration tests**: `./mvnw -B clean verify -Pit` on Temurin 17, which starts the throwaway MySQL (`db-it`) through the runner's Docker;
- **Container image**: `docker build` of the `Dockerfile` (nothing is pushed), then the image started without a database: `/health/live` must answer 200, `/health/ready` 503, Tomcat must run as uid 10001, and the migration runner must start from the image and refuse its missing settings.

A run is green when all four jobs pass. When one fails, open it in the repository's **Actions** tab: the step "Build and run …" shows Maven's output, and the run's summary page lists an artifact (`unit-test-reports-jdk17`, `…-jdk25` or `integration-test-reports`) with the Surefire and Failsafe reports of every test class. A newer push to the same branch cancels a run still in progress. The actions are pinned to commit SHAs (the version is in a comment); to update one, take the SHA of a newer release tag and change both.

## Browser checks

`src/test/browser/` checks the pages in Chromium, Firefox and WebKit (Safari's engine) with Playwright and axe-core: screenshots of the main pages (since phase 7 part 3 also an archive month and the about page, since phase 8 part 1 an author page and the comment edit form, since part 3 a member's held comment, their writer request, the moderation queue and the writer requests of the admin area, and the "Copy link" button with JavaScript on and off, since part 4 the feed in Russian, the language filter, the like and save buttons (their names and pressed state, pressed twice each), the likes on the cards and the member's "Saved" list) in both languages at phone and desktop width, the sidebar on exactly the reading pages, no horizontal scrolling, no axe-core violation, ARIA snapshots (one `<h1>`, landmarks, named controls, announced form errors), a keyboard walk, no request leaving the machine, and (since cloud phase B part 6) no Content-Security-Policy violation on any page and the security, cache and health headers as each engine receives them. They are not part of the Maven build or CI; run them after changing a view or the CSS. They need Docker only (they run in Microsoft's Playwright image):

```bash
docker compose down -v && docker compose up -d --wait db   # fresh seed data
./mvnw verify cargo:run                                    # in another terminal
src/test/browser/run.sh                                    # or: src/test/browser/run.sh firefox webkit
BLOG_URL=http://localhost:8081/blog src/test/browser/run.sh   # against cargo:run -Dblog.port=8081
```

They add two long posts and a comment as `writer` on their first run, and sign up a member `reader` (`reader@example.com` / `reader-dev`) whose comment waits for approval, who asks to become a writer and who likes and saves the first post. Results are in `target/browser-checks/`: `summary.json` (every failure, the form and keyboard results) and, per engine, the screenshots and ARIA snapshots; look at the screenshots too. The script exits non-zero when a check fails. No screen reader runs there; `doc/screen-reader-checklist.md` is the manual walk.

## Licences

- **Source code:** the MIT licence, in [`LICENSE`](LICENSE).
- **Posts and comments:** what the writers publish on the blog, and what readers write in the comments, is under [Creative Commons Attribution 4.0 International (CC BY 4.0)](https://creativecommons.org/licenses/by/4.0/): anyone may reuse a post or a comment, also commercially, if they credit its author and link to the post. The footer of every page, the about page, the RSS feed, the editor and the comment forms say so.
- **Bundled third-party files** keep their own licences: the Roboto Slab font in `src/main/webapp/fonts/roboto-slab/` is under the Apache License 2.0 (its `LICENSE.txt` and `NOTICE.txt` are next to it), and the libraries in the WAR under theirs (`doc/dependencies.md`).
