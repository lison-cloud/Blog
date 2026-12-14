# Blog Web Application

A Java servlet/JSP blog (WAR, Jakarta EE 11) for Tomcat 11, backed by MySQL. Phases 0–6 of `doc/plan.md` are done, and so is the optional phase 7 as the owner chose it (clean-up, the open findings and the reading extras: comment counts, related posts, a sidebar, a monthly archive, pinned posts and an about page). Phase 8, the remaining features the owner asked for, is done: part 1 added meta and Open Graph tags, share links, reading time, author pages with a bio, an avatar and counts, editing one's own comments and an archive grouped by year; part 2 gave the reading pages readable addresses and added a sitemap and `robots.txt`; part 3 put comments under CC BY 4.0, added a "Copy link" button, held new members' comments for an admin's approval and let members ask to become writers; part 4 gave every post a language (marked on its title and text, and a filter "All · English · Русский" on every list and the RSS feed) and let members like posts and save them to a private "Saved" list. Image upload, email notifications and password reset by email are not built (the owner's decision); the plan describes the state and what is left. `doc/cloud-plan.md` proposes how to run the blog on Google Cloud at `blog.crutches.cloud` (Cloud Run, Cloud SQL over Private Service Connect, a load balancer with Cloud Armor and Cloud CDN, OpenTofu, Binary Authorization and a deploy workflow); its first part is done: sessions live in MySQL (a hand-written store, cookie `BLOG_SESSION`), so several Tomcat instances share them.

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
docker compose up -d db    # MySQL 8.4.13 on 127.0.0.1:3306, loads create.sql on first start
docker compose down -v     # remove the container and its data, to load create.sql again
```

This was verified on 2026-11-16 with Docker Engine 29.10.0 and Docker Compose v5.7.1: the image is pulled, the container becomes healthy in about ten seconds, `create.sql` runs on first start without errors, and after `docker compose down -v` the next `up` runs it again. Without Docker, load the schema into your own MySQL 8.4 with `mysql -u root -p < src/main/sql/create.sql`.

`create.sql` drops and recreates the `blog` database and loads development seed data: four posts, a few comments and six accounts. The schema changes in place (no migrations): since phase 8 part 1 `post` has `p_wordCount`, `user_info` has `ui_bio` and `post_comment` has `pc_updatedAt`, since part 3 `post_comment` has `pc_approved` and there is a `writer_request` table, and since part 4 `post` has `p_lang` and there are `post_like` and `bookmark` tables, so a database made by an older `create.sql` must be made again (`docker compose down -v`). The accounts are listed at the top of the script; every password is the login followed by `-dev` (for example `admin` / `admin-dev`). The script also creates the database account the application uses, `blog` / `blog-dev`, which may only read and change rows in the `blog` schema. All of these are for local development only.

The connection settings are in `src/main/resources/db.properties`, and they are local development defaults: `jdbc:mysql://localhost:3306/blog` as `blog` / `blog-dev`. Any key can be overridden by an environment variable of the server process named `BLOG_DB_` followed by the key in upper case with underscores between words, which takes precedence over the file:

```bash
BLOG_DB_URL='jdbc:mysql://db.example.org:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8&connectTimeout=5000&socketTimeout=10000' \
BLOG_DB_USERNAME=blog BLOG_DB_PASSWORD='…' BLOG_DB_MAX_CONNECTIONS=20 \
./mvnw verify cargo:run
```

Give real credentials that way (on a standalone Tomcat, for example in `bin/setenv.sh`), never in `db.properties`. The application starts even if the database is not reachable yet; until it is, pages that need it show an error page, and it connects by itself once the database is up.

### Run locally

```bash
./mvnw verify cargo:run    # Tomcat 11.0.29 at http://localhost:8080/blog/
```

Stop it with Ctrl-C. The first run downloads Tomcat from Maven Central into `target/cargo`. Another port: `-Dblog.port=8081`. Cargo deploys under `/blog`; the application builds its redirects from the request's context path (since phase 7 part 1), so another one works too (`-Dblog.context=/journal`).

The reading pages have readable addresses (since phase 8 part 2): the feed at `/blog/` (`?page=2` for the next page; since part 4 `?lang=ru` or `?lang=en` on every list and on the RSS feed shows the posts in one language), a post at `/blog/post/<slug>`, `/blog/category/<slug>`, `/blog/tag/<title>`, an author at `/blog/author/<login>` (with `/posts` and `/comments`), `/blog/archive/2022/01`, `/blog/tags`, `/blog/about`, `/blog/search?q=…`, the RSS feed at `/blog/feed.xml`, and `/blog/sitemap.xml` and `/blog/robots.txt` for search engines (crawlers read `robots.txt` only at the root of a host, so deploy at the root context or copy it there). The old `/blog/controller?action=…` addresses of these pages redirect permanently (301) to them; forms, the editor, the settings and the admin area stay at `/blog/controller?action=…`.

### Behind a proxy that terminates TLS

`META-INF/context.xml` configures Tomcat's `RemoteIpValve`, so that behind a proxy such as Cloud Run's front end or a load balancer the application sees the browser's scheme (`https`, port 443) and the client's address, and writes `https://` into its canonical links, RSS feed, sitemap, `robots.txt` and share links and marks the session cookie `Secure`. It believes `X-Forwarded-Proto` and `X-Forwarded-For` only from a direct peer in a private, loopback or link-local range (Tomcat's default; Cloud Run's proxy comes from 169.254.0.0/16), so do not expose Tomcat directly on a network where untrusted hosts have such addresses. A load balancer in front of that proxy appends its own address to `X-Forwarded-For`; list it in the environment variable `BLOG_TRUSTED_PROXIES` (CIDR, comma-separated, e.g. `34.1.2.3/32, 2600:1901::1/128`), or every client appears as the load balancer. Tomcat reads environment variables into `context.xml` only when started with `-Dorg.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource` (in `JAVA_OPTS`; `cargo:run` sets it); otherwise give `-DBLOG_TRUSTED_PROXIES=…` as a system property. Unset, nothing further is trusted.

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
- **Integration tests**: `./mvnw -B clean verify -Pit` on Temurin 17, which starts the throwaway MySQL (`db-it`) through the runner's Docker.

A run is green when all three jobs pass. When one fails, open it in the repository's **Actions** tab: the step "Build and run …" shows Maven's output, and the run's summary page lists an artifact (`unit-test-reports-jdk17`, `…-jdk25` or `integration-test-reports`) with the Surefire and Failsafe reports of every test class. A newer push to the same branch cancels a run still in progress. The actions are pinned to commit SHAs (the version is in a comment); to update one, take the SHA of a newer release tag and change both.

## Browser checks

`src/test/browser/` checks the pages in Chromium, Firefox and WebKit (Safari's engine) with Playwright and axe-core: screenshots of the main pages (since phase 7 part 3 also an archive month and the about page, since phase 8 part 1 an author page and the comment edit form, since part 3 a member's held comment, their writer request, the moderation queue and the writer requests of the admin area, and the "Copy link" button with JavaScript on and off, since part 4 the feed in Russian, the language filter, the like and save buttons (their names and pressed state, pressed twice each), the likes on the cards and the member's "Saved" list) in both languages at phone and desktop width, the sidebar on exactly the reading pages, no horizontal scrolling, no axe-core violation, ARIA snapshots (one `<h1>`, landmarks, named controls, announced form errors), a keyboard walk and no request leaving the machine. They are not part of the Maven build or CI; run them after changing a view or the CSS. They need Docker only (they run in Microsoft's Playwright image):

```bash
docker compose down -v && docker compose up -d --wait db   # fresh seed data
./mvnw verify cargo:run                                    # in another terminal
src/test/browser/run.sh                                    # or: src/test/browser/run.sh firefox webkit
```

They add two long posts and a comment as `writer` on their first run, and sign up a member `reader` (`reader@example.com` / `reader-dev`) whose comment waits for approval, who asks to become a writer and who likes and saves the first post. Results are in `target/browser-checks/`: `summary.json` (every failure, the form and keyboard results) and, per engine, the screenshots and ARIA snapshots; look at the screenshots too. The script exits non-zero when a check fails. No screen reader runs there; `doc/screen-reader-checklist.md` is the manual walk.

## Licences

- **Source code:** the MIT licence, in [`LICENSE`](LICENSE).
- **Posts and comments:** what the writers publish on the blog, and what readers write in the comments, is under [Creative Commons Attribution 4.0 International (CC BY 4.0)](https://creativecommons.org/licenses/by/4.0/): anyone may reuse a post or a comment, also commercially, if they credit its author and link to the post. The footer of every page, the about page, the RSS feed, the editor and the comment forms say so.
- **Bundled third-party files** keep their own licences: the Roboto Slab font in `src/main/webapp/fonts/roboto-slab/` is under the Apache License 2.0 (its `LICENSE.txt` and `NOTICE.txt` are next to it), and the libraries in the WAR under theirs (`doc/dependencies.md`).
