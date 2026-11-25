# Plan for finishing the Blog application

*Drafted on 2026-11-16 from the six documents in `doc/`, originally written against `main` (aec5da2) and reconciled with `develop` (28e5c76) the same day. Phase 0 was then carried out (commits 6ecc9c0 to 2f8a349 on `finish-blog`), and phases 1 and 2 the same day (e28a6a4..52b1bc8 and 503a917..2b11202); phase 3 followed (983dcac..30a1ede, finished on 2026-11-25), and phase 4 the same day: items 1–4 in 4d448c5..0b77620 (part 1) and items 5–7 with the leftovers of part 1 in b747c29..faf79d1 (part 2). This version records their results. It is a draft for the owner to adjust: section 2 lists the decisions that change it. Ids refer to the source documents: A–H are findings in `review.md`, U/N/S are features in `features.md`, §n and P1–P2 are entries in `dependencies.md`.*

## 1. Where things stand

- **The design is worth keeping.** The layering is sound and the repository interfaces are a clean seam (`review.md` §1). No rewrite is planned.
- **Develop already provides part of the work this plan once scheduled:** a log-out (U1), a post editor that saves drafts and published posts with a category and tags (U3, U8), a comment form (U5), a newest-first feed of published posts with a working "Feed" link (U6, F4), a sign-up that reports a taken login or email and no longer logs anyone in on failure (A1), and logging through Log4j 2 (H4).
- **Phase 0 is done.** The project builds with one command (`./mvnw clean verify`: Maven wrapper, pinned plugins, `--release` 8, 32 JUnit 5 tests), runs locally with `./mvnw verify cargo:run` on Tomcat 9.0.123, and its WAR is down from 14 jars to 9 with no API jars (`dependencies.md` §4).
- **Phase 1 is done: the core loop works.** A fresh install has posts and six accounts that can log in; members register (in Cyrillic too), log in and out with the session id rotated; unknown pages get a 404 page and unexpected errors a friendly 500 page; no message key is missing; every list is newest first.
- **Phase 2 is done: persistence is safe.** The hand-written pool and executor were fixed in place and survive database restarts, server-side kills, exhaustion and a frozen server without leaking connections or hanging requests; the application starts and stops cleanly, connects as a least-privilege account on Connector/J 26.10.0, and takes its database settings from the environment. 110 JUnit 5 tests run without a database.
- **Phase 3 is done: the write path is correct and tested.** Objects are wired through constructors in one composition root; sign-up, saving, updating and deleting posts, linking tags and changing or deleting users each run in one transaction; updating a post or a comment changes it in place; deletes remove dependent rows first; roles come from the database; category slugs and tag titles are unique, and a taken one is a validation error. 250 unit tests run without a database, and 78 integration tests run the repositories and services against MySQL with `./mvnw clean verify -Pit`.
- **Phase 4 is done: a minimum complete blog.** Part 1: every action declares who may run it and with which HTTP methods, and the controller checks that before the action runs; every state change is a POST with a CSRF token; writers write, edit and delete their posts with a generated slug and feedback on the form; members comment and delete their comments; admins delete any post or comment. Part 2: post bodies and comments keep their paragraphs, dates are formatted for the reader's language in UTC, drafts are visible only to their author and admins, the "Comments" tab of a user page is complete, the UI is fully translated (with `<html lang>` and the language menu on every page, and a test that fails on hardcoded text in the views), and logging in to comment returns to the post. 375 unit tests and 82 integration tests pass.
- **It has been run after every phase.** Phase 0 ran the app on Tomcat 9.0.123 (Cargo), JDK 25.0.4.1, MySQL 8.4.13 and Connector/J 8.0.16 and confirmed almost every predicted failure; phases 1 to 4 observed their fixes (`review.md` §2; phase 4's runs are recorded under its "Done when"). The update and delete methods (D1, F3), which no screen calls yet, were fixed under integration tests on MySQL; their original failures were read from the code and not reproduced first.
- **This machine** has Docker Engine 29.10.0 and Docker Compose v5.7.1 (installed during phase 2), but no installed Maven or MySQL; its only JDK is the Temurin 25.0.4.1 bundled in the VS Code Java extension, which is not on `PATH`. The Maven wrapper and Cargo download Maven and Tomcat, and `compose.yaml` provides MySQL 8.4.13 (verified in phase 2).
- **Two dates constrain the stack.** Tomcat 9.0 support ends 2027-03-31, and MySQL 8.0 has been out of support since 2026-04-21 (`stack.md` §3.5).

"Finished" in this plan means: a visitor can read, search and page through posts on a phone or desktop in English or Russian; a member can register, log in and out, comment and manage a profile; a writer can draft, publish, edit and delete posts; an admin can moderate; and the app runs on a supported stack with tests and a one-command local setup. That is phases 0–6. Phase 7 is optional.

## 2. Decisions that shape the plan

Each has a default that the plan below assumes.

| # | Decision | Default assumed | If you choose otherwise |
|---|---|---|---|
| 1 | Keep the hand-written `mapper` and connection pool, or replace them? | **Decided by the owner (2026-11-16): keep both and improve them.** This is a learning project, so the hand-written pool and query layer stay; their defects are fixed in place and no pooling library is added. | — |
| 2 | Who may write posts? | **Writers and admins only; new accounts are `user` and can comment.** This is what the schema's roles imply. | If every member may post, U9's role check shrinks and moderation (S10) becomes more important. |
| 3 | Rename misleading names while touching them? | **Yes, as part of the phase that touches them:** `signin` → `signup`, `registrate` → `register` (both done in phase 1, 7cd9bab and b4472f7), `updateAt` → `updatedAt`, `hashPassword` → `passwordHash` (`naming.md` §8). Otherwise follow existing conventions. | Leaving them keeps diffs smaller but the UI label "Sign in" for registration must change regardless (U2). |
| 4 | Password reset by email (N7)? | **Not in scope; an admin "reset password" action instead.** Email needs SMTP infrastructure. | Adds a large item to phase 6. |
| 5 | When to migrate to Jakarta EE? | **Phase 6, before 2027-03-31.** | Tomcat 9.1.x (announced until 2030-12-31) allows deferring it indefinitely. |
| 6 | Self-host the web font? | **Yes, in phase 5.** Every page currently calls Google Fonts (`stack.md` §2.5). | No change to the plan if left as is. |

**Logging.** Develop already logs through Log4j 2, so the plan keeps Log4j 2 (upgraded in phase 0 to 2.26.1, a release with no listed advisories) and does not introduce SLF4J.

## 3. Phases

Sizes are the reviewers' rough estimates for one developer, not commitments. They were made from main and adjusted for what develop and phase 0 provide. Each phase ends in a state that can be run and checked.

### Phase 0 — Make it buildable and runnable (done on 2026-11-16)

**Goal:** one documented command builds the WAR and one starts the app locally, so every later fix can be verified.

1. **Done.** The documentation was committed as a baseline (aef2b35) and reconciled with develop, including every correction the later reviews listed. `README.md` was re-saved as UTF-8 with a build-and-run section (2f8a349).
2. **Done (6ecc9c0, 3f4978e).** Maven wrapper (Maven 3.9.16) and the POM of `dependencies.md` §6: `javaee-api` (§3) and `javax.el` (§7) removed, the JSTL API pinned to 1.2.7 (§6), lifecycle plugins pinned and `maven.compiler.release` 8 (P2), Tomcat credentials out of the POM (P1, A7). Log4j 2.16.0, which has known CVEs, upgraded to 2.26.1 with `log4j-web` (§10, H5). commons-lang3 3.21.0. The driver deliberately stays at 8.0.16 until phase 2.
3. **Done (3f4978e, b4c1fea; Compose verified in phase 2).** Cargo runs Tomcat 9.0.123 locally (`./mvnw verify cargo:run`), and the commands in `CLAUDE.md` are updated. `compose.yaml` (MySQL 8.4.13) was first run in phase 2, on 2026-11-16 with Docker Engine 29.10.0 and Docker Compose v5.7.1: the container becomes healthy, `create.sql` runs on first start without errors, and `docker compose down -v` then `up` runs it again (`README.md`). Without Docker, `README.md` says to load `create.sql` into a local MySQL 8.4.
4. **Done (96696c2).** JUnit 5 with 32 tests for the criteria SQL, `QueryUtils`, `PredicateImpl` and `ValidationUtil` (§1).
5. **Done.** The develop WAR held exactly the 14 jars derived in `dependencies.md` §4; the phase 0 WAR holds 9 (10,619,484 bytes).
6. **Done.** Deployed and recorded: F1, A2, B1, B8, B9, B10, C3 and C5 were observed as predicted, C1 in part; the details are in `review.md`.

**Risk settled:** Connector/J 8.0.16 connects to MySQL 8.4.13 (`caching_sha2_password` over TLS), so MySQL 8.4 is the server from now on; the 8.0 fallback is not needed.

**Done when:** `./mvnw verify` passes and the home page renders from a locally started Tomcat. **Met:** on a fresh database the home page is HTTP 200 with "Some error happened. No posts...".

### Phase 1 — Make the core loop work and close the identity hole (done on 2026-11-16)

**Goal:** a fresh install shows posts, and accounts can register, log in and log out safely. This is stage 1 of `review.md` §3 plus the first two features, and the defects develop introduced on the same path.

*Done in commits e28a6a4..52b1bc8 (`git log e28a6a4^..52b1bc8`; 0aa9a5f in that range is a documentation commit). Every item below was done; the commit is given after each.*

1. **Seed data (F1, F2, F5) — done (e28a6a4):** add the missing users with `user_info` rows (including the admin's) and real `$2a$` bcrypt hashes, escape the apostrophe, drop `UNIQUE` on `pc_u_login` (this also unblocks a user's second comment), switch to `utf8mb4` (this also removes MySQL 8.4's deprecation warnings).
2. **Passwords (A2) — done (cf9aa7d):** hash with `BCrypt.hashpw`; treat a malformed stored hash as a failed login.
3. **Sign-up (B8, U2) — done (033e0f1, 7cd9bab, b4472f7, f291ff4, b3d0db3):** make the form and `SignInAction` use the same parameter (`SignInAction.java:48,58` read `USER_LOGIN` where `LOGIN_PARAM` is meant), report "login taken" and "email taken" separately, rename the action and label to sign-up. (A1 is already fixed on develop.)
4. **Session (A5, U1) — done (4868ab0, f291ff4):** rotate the session id on log-in and sign-up. (The log-out action and link exist on develop.)
5. **Output escaping (A3) — done (fc0ee72):** `c:out` for the login in the navbar.
6. **Error handling (B1, B10, A6, N1) — done (04bddb2, fb0266c, 845b994, 4868ab0, 60910d8):** unknown action → 404 page; catch-all in the controller; `<error-page>` entries; "not found" distinguished from "empty". Make `getByLogin`, `getByEmail` and `authenticate` return an empty `Optional` for "not found", and stop the seven actions from dereferencing a null `Optional`: this removes the HTTP 500 for an unknown email at log-in and for unknown users' pages. Hide "Profile settings" (`changeSettings`) until phase 5. ("Feed" works on develop.)
7. **Missing message keys (B9) — done (6197baa, which also escaped the Russian bundle and added `MessageBundlesTest`):** add the 13 keys to both bundles.
8. **Encoding and time zone (B2, `stack.md` §4.3–4.4) — done (75a8826, 5cec53c):** UTF-8 request encoding (a Cyrillic login was observed stored as mojibake), UTC set explicitly on the JDBC URL.
9. **Log file location (H5) — done (a8cdd0b):** replace the Windows path in `log4j2.xml:4` with one that works on any machine, or log to the console only.
10. **Small clean-ups found on develop — done (52b1bc8):** delete the unused imports at `PostServiceImpl.java:8-9,12`, including the JSTL jar's shaded Xalan class (H6), and the commented-out "Today 15:34" in `postWrite.jsp:13-15`.
11. **List order (U6, F4) — done (20fdb02):** newest first on the category, tag and user lists too (the feed already is).

**Done when:** on a fresh database a new user can register through the form in Cyrillic, log out, log back in, and browse posts newest first; registering an existing login fails visibly and does not log anyone in; an unknown email at log-in shows a message, not a 500; no page shows `???blog.…???`; a bad URL shows a 404 page with no stack trace; the log file lands in a normal directory. **Met** in phase 1's checks; phase 2 repeated the Cyrillic sign-up and log-in, the log-in of every seeded account, the 404 page and the log location on the new driver.

Phase 1 also did two items listed for phase 4: the DOCTYPE now comes before the stylesheet links, and the dead `css/style.css` link is gone (0ac36f1).

### Phase 2 — Make persistence safe (done on 2026-11-16)

**Goal:** the app survives a database restart and runs on a supported driver and server. This is stage 2 of the review, with the driver upgrade pulled forward because the driver and MySQL versions must move together.

*Done in commits 503a917..2b11202. Every item below was done; the commit is given after each, and `review.md` C1–C6 records what was observed.*

1. **Done (503a917, fa53cb2, cd467cc, 8c43147, fc9e546, 6d80cba).** Improve the existing `ConnectionPoolImpl` in place (decision 1); do not add a pooling library:
   - validate a connection when it is borrowed (`Connection.isValid` with a short timeout) and discard dead ones, so connections the server dropped are replaced instead of handed out (C1, C5);
   - add a way to return a broken connection so that it is closed and no longer counted, instead of going back to the available list (C1);
   - reset `connectionPending` and wake waiters when a background connect fails, and surface the error (C2);
   - give `getConnection` a borrow timeout instead of an unbounded `wait()`, and restore the interrupt flag on `InterruptedException` (C1, C5);
   - replace the recursion in `getConnection` with a loop, and `Vector` with a plain collection under the existing lock;
   - make `closeAll` safe to call on shutdown and reject borrows afterwards (C5);
   - optional: a maximum connection lifetime below MySQL's `wait_timeout`.

   As built: the pool is guarded by its own monitor and opens a new connection in the borrowing thread, in a slot reserved under the lock, so no network call (connect, `isValid`, close) is made while holding it, and there is no background thread. The settings `borrowTimeoutMillis` (5000), `validationTimeoutSeconds` (2) and `maxLifetimeMillis` (30 minutes) joined `db.properties`, and `ConnectionPool` gained `discard(Connection)`. The pool takes a `ConnectionFactory`, the seam its tests use.
2. **Done (d30d998).** Rewrite `QueryExecutorImpl` with try-with-resources so the connection is always returned, and returned as broken after an `SQLException`; no commit-before-select (C1, C3). Both the masking NPE after a MySQL restart and the open transaction with its metadata lock were observed in phase 0. As built: every statement runs in auto-commit mode; after an `SQLException` the connection is discarded unless the SQLState class says the error concerns the statement (21, 22, 23, 40, 42, 44).
3. **Done (ae07432).** Add a `ServletContextListener` that starts the pool and calls `closeAll` on shutdown, and deregisters the JDBC driver (C5, whose leak warnings were observed on redeploy; first half of E1). As built: `PersistenceListener` also calls Connector/J's `AbandonedConnectionCleanupThread.checkedShutdown()`, and `web.xml` declares Log4j's listener first so that the shutdown can be logged (`review.md` H7). With the database down at startup, the application deploys, shows the 500 page and works once the database is up.
4. **Done (fa53cb2 to 6d80cba, d30d998).** Unit-test the pool without a database, using fake `Connection` objects: exhaustion and timeout, dead-connection replacement, failed growth, concurrent borrow and return, shutdown. Add them to the existing JUnit 5 suite. As built: 24 pool tests with `Proxy`-based fake connections, including a 16-thread invariant check, and 11 executor tests.
5. **Done (5d2ee8b, de8d0db).** Fix NULL handling: wrapper types for nullable columns in entities and metadata (D2). Then move to `com.mysql:mysql-connector-j` (§2, H2); the server is already MySQL 8.4 LTS. As built: 26.10.0 (Maven Central, 2026-10-20; Java 8 bytecode, supports MySQL 8.4 and later), without `protobuf-java`, with `connectionTimeZone`/`forceConnectionTimeZoneToSession` replacing `serverTimezone` and the `sessionVariables` workaround. `BlogMetadataTest` checks every metadata entry against `create.sql`.
6. **Done (aba1c02).** Logging: keep Log4j 2 (already in place since develop, 2.26.1 with `log4j-web` since phase 0). Replace the last `System.out` (`LocaleFilter.java:42`) and give the `LOGGER.error(e)` calls a message (H4, H5). No SLF4J. (Phase 1 had already removed the `LOGGER.error(e)` calls.)
7. **Done (7d51f2f, 561d1c0, 30f3756).** Move DB credentials out of the WAR and stop connecting as `root` (A7, H3). Stop packaging `create.sql` (`dependencies.md` P2), and update `compose.yaml` and `CLAUDE.md` to the new path. As built: every `db.properties` key can be overridden by an environment variable `BLOG_DB_<KEY>`; the application connects as `blog`, which `create.sql` creates with SELECT, INSERT, UPDATE and DELETE on `blog.*` only; `create.sql` lives in `src/main/sql`.
8. **Added during the phase (2b11202):** `socketTimeout=10000` on the JDBC URL, after a paused database container hung requests in the connection handshake (`review.md` C6).

**Done when:** the pool tests pass; restarting MySQL while the app runs causes failed requests only until it is back, with no hung threads and no connections lost from the pool; the admin's profile page renders; the WAR contains no credentials. **Met**, with one qualification: the WAR's `db.properties` still holds the local development defaults (`blog` / `blog-dev`, the account `create.sql` creates for local use), so a fresh checkout runs with no extra steps; real credentials are given through the environment and never enter the WAR. Observed: twelve MySQL stop/start cycles with `maxConnections=2` (500 in milliseconds while down, 200 afterwards, one connection left, no stuck threads), recovery after `KILL`, the bounded wait on an exhausted pool, a clean undeploy with no leak warnings, and the admin's profile on Connector/J 26.10.0.

### Phase 3 — Structure, tests and a correct write path (done on 2026-11-25)

**Goal:** every service method that phase 4 needs works and is covered by a test. This is stage 3 of the review.

*Done in commits 983dcac..30a1ede on `finish-blog` (`git log 983dcac^..30a1ede`), followed by documentation commits. Every item below was done; the commits are given after each.*

1. **Wiring (E1–E3) — done (78cb56f, d645846, 76f6270).** `by.bsuir.blog.CompositionRoot.buildActionFactory(pool)` builds the entity manager, repositories, services and actions with constructor injection, and `PersistenceListener` stores the action factory in the `ServletContext`; every `getInstance()` singleton outside the mapper is gone. Since ef513b4 the root builds its own `EntityManagerFactoryImpl` instead of the cached static one.
2. **Tests (H4) — done.**
   - *Service tests* against public in-memory fakes in `src/test/java/by/bsuir/blog/repository/` (b97259d, 92ed98e), extended with every fix below. The fakes enforce the unique keys of categories and tags and compare their slugs and titles without case, as MySQL does (61abac1).
   - *Repository and service tests against a real MySQL* (22c00cb, f01f7db and the fixes after them): `./mvnw clean verify -Pit` starts the Compose service `db-it` (MySQL 8.4.13 on port 3307, data in tmpfs), runs the `*IT` classes with Failsafe and removes the server again; a plain `./mvnw clean verify` runs no `*IT` class and needs no Docker. Compose was chosen over Testcontainers because `compose.yaml` already defines this server and the profile adds no dependency (two pinned plugins: `maven-failsafe-plugin` 3.6.1 and `exec-maven-plugin` 3.6.4), and because Testcontainers' Docker API negotiation broke against Docker Engine 29 in releases before 1.21.4 / 2.0.2 (commit 22c00cb). Each test reloads `create.sql` as root (`IntegrationDatabase.fresh()`), so every test starts from the seed.
   - *Assertions left out in phase 0* are in: the exact SET clause without the id (983dcac), checked exceptions for invalid arguments (601ca5d), the validation messages, whose typos were fixed (9007e2f). The lax validation was tightened in phase 1 (b3d0db3).
   - Result: 250 unit tests and 78 integration tests (11 classes), all passing on 2026-11-25.
3. **Transactions (C4) — done (bb959b3, 9c2d094, ef513b4, 49d1b2f, f65a3e9, e02aec7, 343fcfa).** The mapper's `TransactionManager.inTransaction(work)` binds one connection to the thread; the executor uses it, nested calls join, any throw rolls back, and the connection is freed or discarded and the binding cleared in `finally`. Services use it through `repository.Transactions` (implementation `TransactionsImpl`, which turns `MapperException` into `RepositoryException`), so they import no mapper type. Atomic now: sign-up (`user_info` then `user`), user update (with the renaming of the user's comments) and delete, `PostService.save` with its new tags and links, `PostService.update` (row and tag links), `PostService.delete`, `TagService.addPostTag` and `TagService.delete`. The integration tests make a repository call fail half-way and show that no row is left behind.
4. **Mapper write path (D1, D3) — done (983dcac, fb74465, 601ca5d).** No id in UPDATE's SET clause; `EntityManager.update(table, obj, columns)` writes chosen columns only; invalid arguments raise `InvalidQueryException`, a `MapperException`. The services update by load-modify-save.
5. **Service defects (F3, D7, F2) — done.**
   - `PostService.update` changes the post in place (title, slug, content, category, published, tags; `updatedAt` set; publishing a draft dates it) instead of inserting a copy (e02aec7).
   - Deleting a post removes its comments and tag links first, in one transaction (343fcfa); deleting a tag removes its links first (49d1b2f). **Deleting a user who has posts or comments is refused** with `UserHasContentException` (ef513b4): cascading would delete other users' comments on those posts, and keeping the content would leave it without an author; removing content is an explicit step (phase 4's moderation). A user without content is deleted with their `user_info` row.
   - `PostCommentService.update` changes the text only and no longer writes `pc_p_id = 0` (ec4b0ba, D1).
   - Roles are read from `user_role` (420ee1e, D7).
   - The posts a user commented on are listed once each, newest first (7e0d349).
   - `TagService.addPostTag` reports failures instead of swallowing them, skips blank titles, links a tag once and rejects titles over 100 characters (49d1b2f).
   - `c_slug` and `t_title` are `UNIQUE`; the second seeded "C" tag is gone. A taken category slug, tag title, post title or slug is a `ValidationException` (through the new `DuplicateKeyException`), not a 500 (61abac1).
   - `getUserPost` / `getPublishedUserPost` of an unknown login return an empty list (840aa29); a comment on a missing post slug is answered with the 404 page (30a1ede).
   - `UserService.update` and `changePassword` work and are tested on the fakes and on MySQL (ef513b4); update validates the email and login, reports one taken by another account, and writes only the user's own `user_info` row.
   - Already done on develop: `save` sets `createdAt`, tags are looked up before being created, the comments tab has working links.
6. **Keep the password hash out of the view model (A8) — done (98db038).** Failed log-ins no longer log the email (1e036a7).
7. **Renames (decision 3) — done:** `updateAt` → `updatedAt` (58cfcf4) and `hashPassword` → `passwordHash` (db019ab).

**Done when:** tests cover create, update and delete for users, posts, comments and tags against a real database, and all pass. **Met:** `./mvnw clean verify -Pit` passes (250 unit and 78 integration tests). The application was then run on Tomcat 9.0.123 against the Compose database: home, a post, a category, a tag (also in lower case), a profile, log-in as `writer`, sign-up with a Cyrillic login, a taken login refused with its message, a comment, saving a post with an existing and a new tag, a post with a taken slug shown back on the form with nothing stored, a comment to a missing post slug (404), log-out; the log showed no error.

**Left for later phases:** an editor for existing posts and a 404 for editing a missing one (phase 4 item 4; `PostService.update` reports an unknown id as a `PostServiceException`); moderation that deletes a user's content before the user (phase 4 item 4, phase 5 item 4); deleting a category that posts use, which the database refuses with a 500 (phase 5 item 4, "manage categories"); `UserInfoService` and `EntityManagerFactoryImpl.newInstance`, unused since this phase, and the user and post fakes, which still compare logins, slugs and titles with case (phase 7 hygiene, D5).

### Phase 4 — Minimum complete blog (done on 2026-11-25)

**Goal:** readers can comment; writers can publish and correct; admins can remove content. This is tier 1 of `features.md` §6, preceded by the access-control work it depends on. Develop already has the editor and the comment form, so this phase finishes them rather than building them.

*Items 1–4 were done in 4d448c5..0b77620 on `finish-blog` (part 1), items 5–7 and the leftovers of part 1 in b747c29..faf79d1 (part 2); each part was followed by documentation commits.*

1. **Access control first (A4, A5, A10, U9 part) — done (4d448c5, 26bfc0b, fa91da7, 28c2c5e).** Every action is registered in `CompositionRoot` with an `AccessRule` (`ANYONE`, `MEMBER`, `WRITER` = writer or admin, `ADMIN`; GET, POST, or GET and POST for a form), which a `RegisteredAction` requires, and `Controller` checks it through `security.AccessControl` before `execute`: wrong method 405, POST without the CSRF token 403, anonymous → log-in page (and back to the page for a GET), wrong role 403 (`forbidden.jsp`, localised). `AuthenticationFilter` was deleted. The session keeps a `SessionUser` (id, login, role) under `account`; a role change takes effect at the next log-in. Log-in, sign-up, log-out (now a navbar button), sending, updating and deleting posts and sending and deleting comments accept POST only; `deletePost` shows a confirmation page by GET. A per-session `SecureRandom` token, rotated with the session id at log-in and sign-up, is in every POST form and compared in constant time. "Write Post" is shown only to writers and admins.
2. **Writing posts (U3, F6, B11) — done (430d9cd, 23eb6fa, d674fb4).** The slug is made from the title by the hand-written `SlugUtil` (Cyrillic transliteration, lower-case ASCII and hyphens, at most 80 characters) and numbered `-2`, `-3`, … when taken; the slug field is gone. A taken title is `TitleTakenException`, shown as its own message; other failures get one message naming the limits; the form keeps what was typed; `write_faqilure` is gone; a published post goes to its page, a draft to the author's list; the categories come from the database.
3. **Comments (U5, B11) — done (da2a687, aa863d1).** Back to the post after sending (post/redirect/get); an empty comment is shown on the post page with the text kept; a placeholder; anonymous readers get a "log in to comment" link; a member deletes their own comment and an admin any. Editing comments has no screen yet (optional in U5).
4. **Edit and delete own posts; admin deletes any post or comment (U4, U9 part) — done (7008e81, b8e89fb).** "Edit" for the author (the editor, prefilled; the slug is kept) through `PostService.update`; "Delete" for the author and admins, with a confirmation page, through `PostService.delete`. Ownership is checked in the actions on the stored row against the session user: another member's post or comment is 403 also for a crafted request, an unknown one 404. Admins may delete but not edit other members' posts. Deleting a user is still refused while they have posts or comments (`UserHasContentException`), so an admin removes the content first.
5. **Readable content (N2) — done (b747c29, 90bcdbe, 43db0e5).** Post bodies, card excerpts and comments go through the EL function `blog:paragraphs` (`view.TextFormat`): the text is escaped, blank lines separate `<p>` elements and a single line break is a `<br>`. Every date goes through the tag `format:date`: `fmt:formatDate` in the session's language (`dateStyle` long, `timeStyle` short), always in UTC, the zone the DATETIME columns hold, followed by the zone's name ("November 25, 2026, 2:03 PM UTC", "25 ноября 2026 г., 14:03 UTC"). A draft shows its creation date and a "Draft" marker.
6. **User comments tab (U11) and localisation clean-up (U12) — done (13434f5, 6297156, 18dc866, 37f518c, c2cbb85).** The tab shows each post the user commented on once, with its author and the user's comments, each linked to the comment on the post page, and its own empty-state message; drafts appear only for viewers who may open them. The remaining hardcoded strings ("Blog", "Tags:", "No tags", the Email and Login placeholders) are message keys; the Russian bundle has no English value left (the email label and messages are translated); category names come from `blog.category.<slug>` keys with the stored title as fallback (`format:category`); every page sets `<html lang>`; the log-in and sign-up pages have the language menu, and `LocaleFilter` accepts only `en` and `ru`. `MessageBundlesTest` now also fails on letters a view prints outside tags and EL or in a visible attribute. The messages set in Java were already keys (part 1). Found and fixed on the way: the first `?language=` of a session redirected to itself forever, switching language after a failed form replayed the POST as a GET (405), and logging out forgot the language.
7. **Small UI defects — done (6db683f, 6297156).** The stray `>` in "No tags>"; the footer link (`href=""`, now the home page); the log-in and sign-up pages are no longer dead ends (a home link on both, a log-in link on sign-up); the sign-up email label pointed at the login field and the field was `type="text"`; "Comments:3" lacked a space. The editor's empty author link was fixed in part 1. (The DOCTYPE order (B4) and the dead `css/style.css` link were fixed in phase 1, 0ac36f1.)
8. **Leftovers of part 1 — done (4a545ec, faf79d1, f4c1613, 0713d85).** A draft is visible only to its author and admins (`security.PostVisibility`, review F4): the post page, commenting, editing, updating and deleting answer anyone else with 404, not 403, so its existence is not revealed. The "Log in to write a comment" link carries the post's address in `target`; `LoginAction` remembers it in the session attribute the controller already uses for protected pages, and log-in (and sign-up) return there; a target must match `/blog/controller` plus a query of URL-safe characters (`AccessControl.safeTarget`), so it cannot redirect elsewhere. The unused `Action.POST_SLUG` is gone.

**Done when:** the "finished" scenario in section 1 works for reading, commenting and writing, in both languages, with no path that lets a `user` publish or one member change another's content. **Part 1 met the second half:** run on Tomcat 9.0.123 against the Compose database on 2026-11-25 with curl, anonymous requests to the editor and every POST action were sent to the log-in page or refused; the `user` account commented and deleted its own comment but got 403 for the editor, sending a post, editing or deleting a post and a forged deletion of another member's comment; a writer wrote a post with a Cyrillic title (slug `puly-soedineniy-kak-eto-rabotaet`), got the "title taken" message for the same title and `…-2` for a similar one, saved a draft that only they could list, edited and deleted their own post and got 403 for another writer's; the admin deleted another member's comment and post; POSTs without or with a wrong token were 403, log-out by GET 405 and by POST worked, and the session id and token changed at log-in. The log showed no error. **Part 2 met the whole scenario in both languages:** run on Tomcat 9.0.123 against a fresh Compose database on 2026-11-25 with a scripted HTTP client (111 checks per language, all passed): anonymous reading of the feed, a post with line breaks and a localised UTC date, a category, a tag, a profile and the comments tab (links work, empty state shown); sign-up, log-out (GET 405, POST works), log-in from a post's comment link returning to that post; a new `user` commenting with markup and line breaks (escaped, paragraphs kept) and deleting the comment, and getting 403 for the editor, sending a post, updating a post and a forged deletion of another comment; a POST without the token 403; a writer saving a draft with paragraphs and a Cyrillic title (slug `chernovik-o-pulakh-…`), listed with its marker only for them, 404 for another writer, the user and anonymous readers, readable by the admin, 404 for a comment on it and for another writer's edit; publishing and editing it, readable by anyone and in the feed, 403 for another writer's deletion and the user's update; deleting it after the confirmation page; the admin deleting a member's comment and a member's post (Delete shown, Edit not; editing another's post 403). Every page fetched (61 per language) had the right `<html lang>`, no `???key???`, no raw timestamp, no unescaped markup and no UI string of the other language; the only text in the other script was user content (posts, tags, logins). The log showed only the expected warnings for the deliberate failed log-in and missing token.

### Phase 5 — Rounding out (about 1.5–2 weeks)

**Goal:** the features a blog is expected to have once it has content. This is tier 2 of `features.md` §6.

1. Scheduled publishing (S8). Drafts, their marker, publishing later through the editor and hiding drafts from direct links were done in phase 4 (U8, F4).
2. Profile settings: name, surname, change password (U7).
3. Pagination and removal of the N+1 queries (N3, G1); search with `LIKE` (N4).
4. Categories in the navbar from the database, a tag index, and the rest of the admin area: promote users, manage categories and tags, reset a user's password (U10, U9, decision 4).
5. Phone layout and accessibility basics (N5, N6): also the language menu, which opens only on hover, and the two `<h1>` per page (header and footer); self-hosted font (decision 6).
6. RSS feed (S2) and Markdown rendering with raw HTML disabled (S1).

### Phase 6 — Supported platform (about 2–3 days)

**Goal:** off the `javax` line before Tomcat 9.0 support ends.

1. Migrate to Jakarta EE: the `javax` imports (recount them; phase 2 added `PersistenceListener`), the POM variant in `dependencies.md` §6 (including `log4j-web` → `log4j-jakarta-web`, and the Log4j listener and filter that `web.xml` now declares), `web.xml` and TLD schema versions (`stack.md` §5.2). The unused import of the JSTL jar's shaded class is already gone (H6, phase 1).
2. Run on Tomcat 11 with Java 17 or newer, locally through Cargo as well; raise the compiler release to match.
3. Add CI that builds and runs the tests on every push, the integration tests (`-Pit`, which needs Docker) included.

**Done when:** the full test suite passes on Tomcat 11 and CI is green.

### Phase 7 — Optional

Tier 3 of `features.md` §6, in its order of value for effort: related posts (S3), counts on cards (S5), sidebar (S4), about page (S18), share and meta tags (S12), pinned posts (S11), archive (S6), richer author pages (S7), post language (S9), moderation queue (S10), sitemap and readable URLs (S13), writer requests (S15), likes (S14), image upload (S16), notifications (S17).

Hygiene from review stage 5 fits here or alongside any earlier phase: one generic metadata builder in place of seven classes (D6), dead-code removal (D5, plus the unused `TagRepository.add(String)`, `PostService.getAll`, three never-used exception classes, and since phase 3 `UserInfoService` and `EntityManagerFactoryImpl.newInstance`), user and post fakes that compare without case as MySQL does, a result type in place of the `/blog` redirect convention (B5).

## 4. Why this order

- **Run it before fixing it (phase 0, done).** The reviews predicted behaviour they had never observed. Phase 0 turned those predictions into observations and confirmed nearly all of them, and every later fix can now be checked by building and running the app.
- **Identity before features (phase 1, done).** Develop's editor and comment form act on whatever the session `login` says. A1 is closed, but a session can still be forced on a victim (A3) and is never rotated (A5), and today no one can obtain one through the UI at all.
- **Pool and driver before transactions (phase 2, done, before 3).** The transaction helper needs a correct executor, and the driver cannot be upgraded until NULL handling is fixed.
- **Tests before the write path is used (phase 3 before 4).** Develop's write path already saves posts and comments, but updating and deleting fail on first call (D1, F3) and saving is not atomic (C4); fixing them under tests is cheaper than discovering each through the UI.
- **Access control before the write screens are opened to users (start of phase 4).** The screens exist on develop, and any logged-in account can publish (A4).
- **Jakarta last among the required phases.** It is mechanical and safer with tests in place, and the 2027-03-31 date leaves room for phases 1–5 first.

## 5. Working rules

- New code follows `doc/naming.md`; where the code is split, follow the dominant pattern it reports.
- Every schema change goes into `create.sql`, the entity or DTO, its `*Metadata` class, and the seed data together.
- Every new UI string goes into both message bundles.
- `./mvnw clean verify` passes before every commit. New tests are JUnit 5, named as in `doc/naming.md` §7.
- Logging goes through Log4j 2 (`LOGGER`), never `System.out` or `printStackTrace`.
- Database credentials never go into the repository or the WAR: `db.properties` holds local development defaults only, and real values come from `BLOG_DB_*` environment variables. The application never connects as `root`.
- Each phase updates `doc/arch.md` and `CLAUDE.md` where it changes what they describe.

## 6. Risks and open points

- **Not every finding has been observed.** Phases 0–2 confirmed most of them and observed the fixes. The update and delete failures (D1, F3) were fixed under tests without being reproduced first; the integration tests now show the fixed behaviour on MySQL.
- **The integration tests need Docker.** `./mvnw clean verify -Pit` runs the `docker` CLI (Compose v2 or later) and needs ports 3307 free; a plain `./mvnw clean verify` does not run them, so a change can pass the default build and fail them. Phase 6's CI should run the `it` profile.
- **Fakes are approximations.** The in-memory repositories store the objects they are given and check no foreign keys, and the user and post fakes compare logins, slugs and titles with case while MySQL does not; behaviour that depends on either belongs in an integration test.
- **Driver and server move together.** Connector/J 26.10.0 supports MySQL 8.4 and later only, so going back to MySQL 8.0 (out of support anyway) would mean going back to an old driver.
- **Hand-written pool (decision 1).** It is covered by 24 unit tests and was exercised against restarts, kills, exhaustion and a frozen server, but not under production load. Every lent idle connection costs one `isValid` round trip (G1).
- **`socketTimeout=10000` bounds every query.** No query of the application comes near it today; a deployment that needs longer can raise it through `BLOG_DB_URL`.
- **`tomcat7-maven-plugin` deploy against Tomcat 9+:** settled; `tomcat7:redeploy` works against a Tomcat 9.0.123 manager. Local runs use Cargo.
- **Docker:** installed during phase 2 (Engine 29.10.0, Compose v5.7.1); `compose.yaml` is verified, and its `db-it` service runs the integration tests (phase 3).
- **Estimates** come from two reviewers reading main, adjusted for develop and phase 0: develop's log-out, post saving, comment form, feed order, logging and sign-up checks shrink phases 1, 4 and 5 by a few days, and the defects develop introduced add about a day to phase 1. Treat the total (roughly 3.5–4.5 weeks of one developer's time for the remaining phases 5–6, phase 4 having taken about a day with the agent's help) as an order of magnitude.
- **Existing data:** the plan assumes no production database exists, so schema changes are made by editing `create.sql`. If real data exists, each schema change needs a migration script instead.
