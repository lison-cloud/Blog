# Plan for finishing the Blog application

*Drafted on 2026-11-16 from the six documents in `doc/`, originally written against `main` (aec5da2) and reconciled with `develop` (28e5c76) the same day. Phase 0 was then carried out (commits 6ecc9c0 to 2f8a349 on `finish-blog`), and this version records its results. It is a draft for the owner to adjust: section 2 lists the decisions that change it. Ids refer to the source documents: A–H are findings in `review.md`, U/N/S are features in `features.md`, §n and P1–P2 are entries in `dependencies.md`.*

## 1. Where things stand

- **The design is worth keeping.** The layering is sound and the repository interfaces are a clean seam (`review.md` §1). No rewrite is planned.
- **Develop already provides part of the work this plan once scheduled:** a log-out (U1), a post editor that saves drafts and published posts with a category and tags (U3, U8), a comment form (U5), a newest-first feed of published posts with a working "Feed" link (U6, F4), a sign-up that reports a taken login or email and no longer logs anyone in on failure (A1), and logging through Log4j 2 (H4).
- **Phase 0 is done.** The project builds with one command (`./mvnw clean verify`: Maven wrapper, pinned plugins, `--release` 8, 32 JUnit 5 tests), runs locally with `./mvnw verify cargo:run` on Tomcat 9.0.123, and its WAR is down from 14 jars to 9 with no API jars (`dependencies.md` §4).
- **The app still does not work end to end.** A fresh install has no posts (F1). Nobody can register through the form, because the form and the action disagree on a parameter name (B8), and nobody can log in (A2). Thirteen message keys are missing (B9), and several ordinary requests end in HTTP 500 (B1, B10). With a session obtained by a hand-made request, posts save and each user can comment once (F2).
- **It has now been run.** Phase 0 ran the app on Tomcat 9.0.123 (Cargo), JDK 25.0.4.1, MySQL 8.4.13 and Connector/J 8.0.16, and confirmed almost every predicted failure (`review.md` §2 lists them). Not yet observed: pool exhaustion after ten leaked connections (C1), C2, and the failures of the update and delete methods (D1, F3), which no screen calls.
- **This machine** has no Docker and no installed Maven or MySQL; its only JDK is the Temurin 25.0.4.1 bundled in the VS Code Java extension, which is not on `PATH`. The Maven wrapper and Cargo download Maven and Tomcat. The Compose file for MySQL has never been run, and Testcontainers (phase 3) needs Docker.
- **Two dates constrain the stack.** Tomcat 9.0 support ends 2027-03-31, and MySQL 8.0 has been out of support since 2026-04-21 (`stack.md` §3.5).

"Finished" in this plan means: a visitor can read, search and page through posts on a phone or desktop in English or Russian; a member can register, log in and out, comment and manage a profile; a writer can draft, publish, edit and delete posts; an admin can moderate; and the app runs on a supported stack with tests and a one-command local setup. That is phases 0–6. Phase 7 is optional.

## 2. Decisions that shape the plan

Each has a default that the plan below assumes.

| # | Decision | Default assumed | If you choose otherwise |
|---|---|---|---|
| 1 | Keep the hand-written `mapper` and connection pool, or replace them? | **Decided by the owner (2026-11-16): keep both and improve them.** This is a learning project, so the hand-written pool and query layer stay; their defects are fixed in place and no pooling library is added. | — |
| 2 | Who may write posts? | **Writers and admins only; new accounts are `user` and can comment.** This is what the schema's roles imply. | If every member may post, U9's role check shrinks and moderation (S10) becomes more important. |
| 3 | Rename misleading names while touching them? | **Yes, as part of the phase that touches them:** `signin` → `signup`, `registrate` → `register`, `updateAt` → `updatedAt`, `hashPassword` → `passwordHash` (`naming.md` §8). Otherwise follow existing conventions. | Leaving them keeps diffs smaller but the UI label "Sign in" for registration must change regardless (U2). |
| 4 | Password reset by email (N7)? | **Not in scope; an admin "reset password" action instead.** Email needs SMTP infrastructure. | Adds a large item to phase 6. |
| 5 | When to migrate to Jakarta EE? | **Phase 6, before 2027-03-31.** | Tomcat 9.1.x (announced until 2030-12-31) allows deferring it indefinitely. |
| 6 | Self-host the web font? | **Yes, in phase 5.** Every page currently calls Google Fonts (`stack.md` §2.5). | No change to the plan if left as is. |

**Logging.** Develop already logs through Log4j 2, so the plan keeps Log4j 2 (upgraded in phase 0 to 2.26.1, a release with no listed advisories) and does not introduce SLF4J.

## 3. Phases

Sizes are the reviewers' rough estimates for one developer, not commitments. They were made from main and adjusted for what develop and phase 0 provide. Each phase ends in a state that can be run and checked.

### Phase 0 — Make it buildable and runnable (done on 2026-11-16, two items open)

**Goal:** one documented command builds the WAR and one starts the app locally, so every later fix can be verified.

1. **Done.** The documentation was committed as a baseline (aef2b35) and reconciled with develop, including every correction the later reviews listed. `README.md` was re-saved as UTF-8 with a build-and-run section (2f8a349).
2. **Done (6ecc9c0, 3f4978e).** Maven wrapper (Maven 3.9.16) and the POM of `dependencies.md` §6: `javaee-api` (§3) and `javax.el` (§7) removed, the JSTL API pinned to 1.2.7 (§6), lifecycle plugins pinned and `maven.compiler.release` 8 (P2), Tomcat credentials out of the POM (P1, A7). Log4j 2.16.0, which has known CVEs, upgraded to 2.26.1 with `log4j-web` (§10, H5). commons-lang3 3.21.0. The driver deliberately stays at 8.0.16 until phase 2.
3. **Done in part (3f4978e, b4c1fea).** Cargo runs Tomcat 9.0.123 locally (`./mvnw verify cargo:run`), and the commands in `CLAUDE.md` are updated. **Open:** `compose.yaml` (MySQL 8.4.13) is untested, because this machine has no Docker. Either run it once on a machine with Docker, or document how to provide MySQL 8.4 here without Docker; how the MySQL used for the phase 0 run was provided is not recorded in the project.
4. **Done (96696c2).** JUnit 5 with 32 tests for the criteria SQL, `QueryUtils`, `PredicateImpl` and `ValidationUtil` (§1).
5. **Done.** The develop WAR held exactly the 14 jars derived in `dependencies.md` §4; the phase 0 WAR holds 9 (10,619,484 bytes).
6. **Done.** Deployed and recorded: F1, A2, B1, B8, B9, B10, C3 and C5 were observed as predicted, C1 in part; the details are in `review.md`.

**Risk settled:** Connector/J 8.0.16 connects to MySQL 8.4.13 (`caching_sha2_password` over TLS), so MySQL 8.4 is the server from now on; the 8.0 fallback is not needed.

**Done when:** `./mvnw verify` passes and the home page renders from a locally started Tomcat. **Met:** on a fresh database the home page is HTTP 200 with "Some error happened. No posts...".

### Phase 1 — Make the core loop work and close the identity hole (about 2 days)

**Goal:** a fresh install shows posts, and accounts can register, log in and log out safely. This is stage 1 of `review.md` §3 plus the first two features, and the defects develop introduced on the same path.

*Phase 1 work started on `finish-blog` while this version was written (commits e28a6a4 onward); the list below does not yet record which items those commits complete.*

1. **Seed data (F1, F2, F5):** add the missing users with `user_info` rows (including the admin's) and real `$2a$` bcrypt hashes, escape the apostrophe, drop `UNIQUE` on `pc_u_login` (this also unblocks a user's second comment), switch to `utf8mb4` (this also removes MySQL 8.4's deprecation warnings).
2. **Passwords (A2):** hash with `BCrypt.hashpw`; treat a malformed stored hash as a failed login.
3. **Sign-up (B8, U2):** make the form and `SignInAction` use the same parameter (`SignInAction.java:48,58` read `USER_LOGIN` where `LOGIN_PARAM` is meant), report "login taken" and "email taken" separately, rename the action and label to sign-up. (A1 is already fixed on develop.)
4. **Session (A5, U1):** rotate the session id on log-in and sign-up. (The log-out action and link exist on develop.)
5. **Output escaping (A3):** `c:out` for the login in the navbar.
6. **Error handling (B1, B10, A6, N1):** unknown action → 404 page; catch-all in the controller; `<error-page>` entries; "not found" distinguished from "empty". Make `getByLogin`, `getByEmail` and `authenticate` return an empty `Optional` for "not found", and stop the seven actions from dereferencing a null `Optional`: this removes the HTTP 500 for an unknown email at log-in and for unknown users' pages. Hide "Profile settings" (`changeSettings`) until phase 5. ("Feed" works on develop.)
7. **Missing message keys (B9):** add the 13 keys to both bundles.
8. **Encoding and time zone (B2, `stack.md` §4.3–4.4):** UTF-8 request encoding (a Cyrillic login was observed stored as mojibake), UTC set explicitly on the JDBC URL.
9. **Log file location (H5):** replace the Windows path in `log4j2.xml:4` with one that works on any machine, or log to the console only.
10. **Small clean-ups found on develop:** delete the unused imports at `PostServiceImpl.java:8-9,12`, including the JSTL jar's shaded Xalan class (H6), and the commented-out "Today 15:34" in `postWrite.jsp:13-15`.
11. **List order (U6, F4):** newest first on the category, tag and user lists too (the feed already is).

**Done when:** on a fresh database a new user can register through the form in Cyrillic, log out, log back in, and browse posts newest first; registering an existing login fails visibly and does not log anyone in; an unknown email at log-in shows a message, not a 500; no page shows `???blog.…???`; a bad URL shows a 404 page with no stack trace; the log file lands in a normal directory.

### Phase 2 — Make persistence safe (about 3–4 days)

**Goal:** the app survives a database restart and runs on a supported driver and server. This is stage 2 of the review, with the driver upgrade pulled forward because the driver and MySQL versions must move together.

1. Improve the existing `ConnectionPoolImpl` in place (decision 1); do not add a pooling library:
   - validate a connection when it is borrowed (`Connection.isValid` with a short timeout) and discard dead ones, so connections the server dropped are replaced instead of handed out (C1, C5);
   - add a way to return a broken connection so that it is closed and no longer counted, instead of going back to the available list (C1);
   - reset `connectionPending` and wake waiters when a background connect fails, and surface the error (C2);
   - give `getConnection` a borrow timeout instead of an unbounded `wait()`, and restore the interrupt flag on `InterruptedException` (C1, C5);
   - replace the recursion in `getConnection` with a loop, and `Vector` with a plain collection under the existing lock;
   - make `closeAll` safe to call on shutdown and reject borrows afterwards (C5);
   - optional: a maximum connection lifetime below MySQL's `wait_timeout`.
2. Rewrite `QueryExecutorImpl` with try-with-resources so the connection is always returned, and returned as broken after an `SQLException`; no commit-before-select (C1, C3). Both the masking NPE after a MySQL restart and the open transaction with its metadata lock were observed in phase 0.
3. Add a `ServletContextListener` that starts the pool and calls `closeAll` on shutdown, and deregisters the JDBC driver (C5, whose leak warnings were observed on redeploy; first half of E1).
4. Unit-test the pool without a database, using fake `Connection` objects: exhaustion and timeout, dead-connection replacement, failed growth, concurrent borrow and return, shutdown. Add them to the existing JUnit 5 suite.
5. Fix NULL handling: wrapper types for nullable columns in entities and metadata (D2). Then move to `com.mysql:mysql-connector-j` (§2, H2); the server is already MySQL 8.4 LTS.
6. Logging: keep Log4j 2 (already in place since develop, 2.26.1 with `log4j-web` since phase 0). Replace the last `System.out` (`LocaleFilter.java:42`) and give the `LOGGER.error(e)` calls a message (H4, H5). No SLF4J.
7. Move DB credentials out of the WAR and stop connecting as `root` (A7, H3). Stop packaging `create.sql` (`dependencies.md` P2), and update `compose.yaml` and `CLAUDE.md` to the new path.

**Done when:** the pool tests pass; restarting MySQL while the app runs causes failed requests only until it is back, with no hung threads and no connections lost from the pool; the admin's profile page renders; the WAR contains no credentials.

### Phase 3 — Structure, tests and a correct write path (about 3–5 days)

**Goal:** every service method that phase 4 needs works and is covered by a test. This is stage 3 of the review.

1. **Wiring (E1–E3):** build repositories, services and actions in the listener and pass them through constructors; remove the `getInstance()` singletons.
2. **Tests (H4):** service tests against fake repositories; repository tests against a real MySQL. Testcontainers needs Docker, which this machine does not have: install Docker, or run the repository tests against the local MySQL behind a Maven profile so that `./mvnw verify` still runs without a database. As each defect is fixed, add the assertions the phase 0 tests leave out on purpose (the id in UPDATE's SET clause, the NPEs for missing values, the lax validation, the typos in `ValidationUtil` messages).
3. **Transactions (C4):** a small helper that binds one connection to the current thread; use it for sign-up, `PostService.save` with its tags, and deletes.
4. **Mapper write path (D1, D3):** no id in UPDATE's SET clause; update only supplied columns or load-modify-save; mapper validation errors become `MapperException`s.
5. **Service defects (F3, D7, F2):** `PostService.update` updates; deletes remove dependent comments and tag links first; roles read from the database; the user's commented posts listed once each (`DISTINCT`); `TagService.addPostTag` stops swallowing errors; unique constraints on `c_slug` and `t_title`. (On develop `save` already sets `createdAt`, tags are already looked up before being created, and the comments tab already has working links.)
6. **Keep the password hash out of the view model (A8).**

**Done when:** tests cover create, update and delete for users, posts, comments and tags against a real database, and all pass.

### Phase 4 — Minimum complete blog (about 1–1.5 weeks)

**Goal:** readers can comment; writers can publish and correct; admins can remove content. This is tier 1 of `features.md` §6, preceded by the access-control work it depends on. Develop already has the editor and the comment form, so this phase finishes them rather than building them.

1. **Access control first (A4, A5, A10, U9 part):** a required role per action checked centrally (implement the empty `AuthenticationFilter` as that check, or delete it); POST-only for state changes, log-out included; a CSRF token on every form; user id in the session; `sendComment` refuses anonymous requests.
2. **Writing posts (U3, F6, B11):** slug generated from the title with Cyrillic transliteration; title and slug uniqueness checked with a message instead of a 500; failures shown on the form (and the misspelt `write_faqilure` fixed); redirect to the new post; categories in the select from the database.
3. **Comments (U5, B11):** with `pc_u_login` no longer unique (phase 1), redirect back to the post after sending; show errors on the post page rather than the editor; a placeholder instead of "..."; delete your own comment.
4. **Edit and delete own posts; admin deletes any post or comment (U4, U9 part).**
5. **Readable content (N2):** paragraphs preserved, dates formatted for the reader's locale.
6. **User comments tab (U11) and localisation clean-up (U12):** an empty state; the error messages set in Java, the placeholders and the remaining hardcoded strings into both bundles; `blog.userLogin` translated; `<html lang>`; language menu on the log-in and sign-up pages.
7. **Small UI defects:** DOCTYPE before the stylesheet links (B4); the `css/style.css` link, which is a 404; the stray `>` in "No tags>"; the footer link; the editor's empty author link.

**Done when:** the "finished" scenario in section 1 works for reading, commenting and writing, in both languages, with no path that lets a `user` publish or one member change another's content.

### Phase 5 — Rounding out (about 1.5–2 weeks)

**Goal:** the features a blog is expected to have once it has content. This is tier 2 of `features.md` §6.

1. Drafts and a publish step (U8, F4): develop already saves drafts and hides them from the public lists; add a draft marker on My page, publishing a draft later (needs U4's working `update`), and hiding drafts from direct links. Scheduled publishing follows from the same filter (S8).
2. Profile settings: name, surname, change password (U7).
3. Pagination and removal of the N+1 queries (N3, G1); search with `LIKE` (N4).
4. Categories in the navbar from the database, a tag index, and the rest of the admin area: promote users, manage categories and tags, reset a user's password (U10, U9, decision 4).
5. Phone layout and accessibility basics (N5, N6); self-hosted font (decision 6).
6. RSS feed (S2) and Markdown rendering with raw HTML disabled (S1).

### Phase 6 — Supported platform (about 2–3 days)

**Goal:** off the `javax` line before Tomcat 9.0 support ends.

1. Migrate to Jakarta EE: 58 import lines in 19 files, the POM variant in `dependencies.md` §6 (including `log4j-web` → `log4j-jakarta-web`), `web.xml` and TLD schema versions (`stack.md` §5.2). Make sure the unused import of the JSTL jar's shaded class is gone first (H6).
2. Run on Tomcat 11 with Java 17 or newer, locally through Cargo as well; raise the compiler release to match.
3. Add CI that builds and runs the tests on every push.

**Done when:** the full test suite passes on Tomcat 11 and CI is green.

### Phase 7 — Optional

Tier 3 of `features.md` §6, in its order of value for effort: related posts (S3), counts on cards (S5), sidebar (S4), about page (S18), share and meta tags (S12), pinned posts (S11), archive (S6), richer author pages (S7), post language (S9), moderation queue (S10), sitemap and readable URLs (S13), writer requests (S15), likes (S14), image upload (S16), notifications (S17).

Hygiene from review stage 5 fits here or alongside any earlier phase: one generic metadata builder in place of seven classes (D6), dead-code removal (D5, plus the unused `TagRepository.add(String)`, `PostService.getAll` and three never-used exception classes), a result type in place of the `/blog` redirect convention (B5).

## 4. Why this order

- **Run it before fixing it (phase 0, done).** The reviews predicted behaviour they had never observed. Phase 0 turned those predictions into observations and confirmed nearly all of them, and every later fix can now be checked by building and running the app.
- **Identity before features (phase 1).** Develop's editor and comment form act on whatever the session `login` says. A1 is closed, but a session can still be forced on a victim (A3) and is never rotated (A5), and today no one can obtain one through the UI at all.
- **Pool and driver before transactions (phase 2 before 3).** The transaction helper needs a correct executor, and the driver cannot be upgraded until NULL handling is fixed.
- **Tests before the write path is used (phase 3 before 4).** Develop's write path already saves posts and comments, but updating and deleting fail on first call (D1, F3) and saving is not atomic (C4); fixing them under tests is cheaper than discovering each through the UI.
- **Access control before the write screens are opened to users (start of phase 4).** The screens exist on develop, and any logged-in account can publish (A4).
- **Jakarta last among the required phases.** It is mechanical and safer with tests in place, and the 2027-03-31 date leaves room for phases 1–5 first.

## 5. Working rules

- New code follows `doc/naming.md`; where the code is split, follow the dominant pattern it reports.
- Every schema change goes into `create.sql`, the entity or DTO, its `*Metadata` class, and the seed data together.
- Every new UI string goes into both message bundles.
- `./mvnw clean verify` passes before every commit. New tests are JUnit 5, named as in `doc/naming.md` §7.
- Logging goes through Log4j 2 (`LOGGER`), never `System.out` or `printStackTrace`.
- Each phase updates `doc/arch.md` and `CLAUDE.md` where it changes what they describe.

## 6. Risks and open points

- **Not every finding has been observed.** Phase 0 confirmed most of them. Pool exhaustion (C1), C2 and the update and delete failures (D1, F3) are still predictions; the phase 2 and 3 tests are where they will be seen.
- **Old driver against MySQL 8.4:** settled in phase 0; Connector/J 8.0.16 works with MySQL 8.4.13.
- **`tomcat7-maven-plugin` deploy against Tomcat 9+:** settled; `tomcat7:redeploy` works against a Tomcat 9.0.123 manager. Local runs use Cargo.
- **No Docker here.** `compose.yaml` is untested, Testcontainers cannot run on this machine, and providing MySQL without Docker is not yet documented (phase 0 item 3, phase 3 item 2).
- **Estimates** come from two reviewers reading main, adjusted for develop and phase 0: develop's log-out, post saving, comment form, feed order, logging and sign-up checks shrink phases 1, 4 and 5 by a few days, and the defects develop introduced add about a day to phase 1. Treat the total (roughly 5–6 weeks of one developer's time for the remaining phases 1–6) as an order of magnitude.
- **Existing data:** the plan assumes no production database exists, so schema changes are made by editing `create.sql`. If real data exists, each schema change needs a migration script instead.
