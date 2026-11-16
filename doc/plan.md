# Plan for finishing the Blog application

*Drafted on 2026-11-16 from the six documents in `doc/`. It is a draft for the owner to adjust: section 2 lists the decisions that change it. Ids refer to the source documents: A–H are findings in `review.md`, U/N/S are features in `features.md`, §n and P1–P2 are entries in `dependencies.md`.*

## 1. Where things stand

- **The design is worth keeping.** The layering is sound and the repository interfaces are a clean seam (`review.md` §1). No rewrite is planned.
- **The app does not work end to end.** A fresh install has no posts (F1), nobody can log in (A2, plus the admin's missing `user_info` row), and posts cannot be written (U3). It works only as a read-only site once data exists.
- **Nothing has been run.** Every finding comes from reading code and bytecode. The sources compile, but no WAR was built and no page was ever loaded during the reviews. Phase 0 exists to change that before anything is fixed.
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

## 3. Phases

Sizes are the reviewers' rough estimates for one developer, not commitments. Each phase ends in a state that can be run and checked.

### Phase 0 — Make it buildable and runnable (about 1–2 days)

**Goal:** one documented command builds the WAR and one starts the app locally, so every later fix can be verified.

1. Commit the current documentation as a baseline. Apply the corrections the later reviews found in `CLAUDE.md`, `arch.md`, `review.md` and `features.md` (listed in `review.md` §4, `features.md` §7, `naming.md` §9, `stack.md` §6, `dependencies.md` §5). Re-save `README.md` as UTF-8.
2. Add the Maven wrapper and apply the proposed POM (`dependencies.md` §6): remove `javaee-api` (§3) and `javax.el` (§7), pin the JSTL API (§6), pin the lifecycle plugins and use `maven.compiler.release` 8 (P2), take the Tomcat credentials out of the POM (P1, A7).
3. Add a local runtime: Docker Compose for MySQL, and the Cargo plugin running Tomcat 9.0.x (`stack.md` §5.4). Update the commands in `CLAUDE.md`.
4. Add JUnit 5 and one trivial test so the test phase runs (§1).
5. Run `mvn dependency:tree` and build the WAR; compare with the derived tree and WAR contents in `dependencies.md` §4.
6. Deploy and record what actually happens against the reviews' predictions (seed script failure F1, login 500 A2, the two crashing navbar links B1).

**Risk to settle here:** the current driver (Connector/J 8.0.16) officially supports only MySQL 8.0 and older, and the current driver supports only 8.4 and later. Start with the MySQL 8.4 image; if the old driver cannot connect, use the 8.0 image until the driver is upgraded in phase 2.

**Done when:** `./mvnw verify` passes and the home page renders from a locally started container.

### Phase 1 — Make the core loop work and close the identity hole (about 1–2 days)

**Goal:** a fresh install shows posts, and accounts can register, log in and log out safely. This is stage 1 of `review.md` §3 plus the first two features.

1. **Seed data (F1, F2, F5):** add the missing users with `user_info` rows (including the admin's) and real bcrypt hashes, escape the apostrophe, drop `UNIQUE` on `pc_u_login`, switch to `utf8mb4`.
2. **Passwords (A2):** hash with `BCrypt.hashpw`; treat a malformed stored hash as a failed login.
3. **Sign-up (A1, U2):** set the session only on success, report "login taken" / "email taken", rename the action and label to sign-up.
4. **Session (A5, U1):** rotate the session id on login and sign-up, add a log-out action and link, fix `LoginAction`'s check of the wrong session attribute.
5. **Output escaping (A3):** `c:out` for the login in the navbar.
6. **Error handling (B1, A6, N1):** unknown action → 404 page; catch-all in the controller; `<error-page>` entries; "not found" distinguished from "empty". Point "Feed" at the default action and hide "Profile settings" until phase 5.
7. **Encoding and time zone (B2, `stack.md` §4.3–4.4):** UTF-8 request encoding, UTC set explicitly on the JDBC URL.
8. **Feed order (U6, F4):** newest first on every list.

**Done when:** on a fresh database a new user can register in Cyrillic, log out, log back in, and browse posts newest first; registering an existing login fails visibly and does not log anyone in; a bad URL shows a 404 page with no stack trace.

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
2. Rewrite `QueryExecutorImpl` with try-with-resources so the connection is always returned, and returned as broken after an `SQLException`; no commit-before-select (C1, C3).
3. Add a `ServletContextListener` that starts the pool and calls `closeAll` on shutdown, and deregisters the JDBC driver (C5; first half of E1).
4. Unit-test the pool without a database, using fake `Connection` objects: exhaustion and timeout, dead-connection replacement, failed growth, concurrent borrow and return, shutdown.
5. Fix NULL handling: wrapper types for nullable columns in entities and metadata (D2). Then move to `com.mysql:mysql-connector-j` and MySQL 8.4 LTS (§2, H2).
6. Add SLF4J with a simple backend and replace `System.out` / `printStackTrace` (H4).
7. Move DB credentials out of the WAR and stop connecting as `root` (A7, H3). Stop packaging `create.sql` (`dependencies.md` P2).

**Done when:** the pool tests pass; restarting MySQL while the app runs causes failed requests only until it is back, with no hung threads and no connections lost from the pool; the admin's profile page renders; the WAR contains no credentials.

### Phase 3 — Structure, tests and a correct write path (about 3–5 days)

**Goal:** every service method that phase 4 needs works and is covered by a test. This is stage 3 of the review.

1. **Wiring (E1–E3):** build repositories, services and actions in the listener and pass them through constructors; remove the `getInstance()` singletons.
2. **Tests (H4):** service tests against fake repositories; repository tests against a real MySQL (Testcontainers).
3. **Transactions (C4):** a small helper that binds one connection to the current thread; use it for sign-up, tag assignment and deletes.
4. **Mapper write path (D1, D3):** no id in UPDATE's SET clause; update only supplied columns or load-modify-save; mapper validation errors become `MapperException`s.
5. **Service defects (F3, D7, B3, F2):** `PostService.save` sets `createdAt`; `update` updates; deletes remove dependent comments and tag links first; roles read from the database; `usercomment` returns complete posts; tags are looked up before being created; unique constraints on `c_slug` and `t_title`.
6. **Keep the password hash out of the view model (A8).**

**Done when:** tests cover create, update and delete for users, posts, comments and tags against a real database, and all pass.

### Phase 4 — Minimum complete blog (about 1–2 weeks)

**Goal:** readers can comment; writers can publish and correct; admins can remove content. This is tier 1 of `features.md` §6, preceded by the access-control work it depends on.

1. **Access control first (A4, A5, U9 part):** a required role per action checked centrally; POST-only for state changes; a CSRF token on every form; user id in the session.
2. **Writing posts (U3):** category select, tags field, slug from title with Cyrillic transliteration, duplicate-title check, redirect to the new post.
3. **Comments (U5):** form under the post for logged-in users; delete your own.
4. **Edit and delete own posts; admin deletes any post or comment (U4, U9 part).**
5. **Readable content (N2):** paragraphs preserved, dates formatted for the reader's locale.
6. **User comments tab (U11) and localisation clean-up (U12):** all hardcoded strings into both bundles, `<html lang>`, language menu on the log-in and sign-up pages.
7. **Small UI defects:** DOCTYPE before the stylesheet links (B4), the missing `css/style.css` reference, the stray `>` in "No tags>", the hardcoded "Today 15:34", the footer link.

**Done when:** the "finished" scenario in section 1 works for reading, commenting and writing, in both languages, with no path that lets a `user` publish or one member change another's content.

### Phase 5 — Rounding out (about 2 weeks)

**Goal:** the features a blog is expected to have once it has content. This is tier 2 of `features.md` §6.

1. Drafts and a publish step, with unpublished posts hidden (U8, F4); scheduled publishing follows from the same filter (S8).
2. Profile settings: name, surname, change password (U7).
3. Pagination and removal of the N+1 queries (N3, G1); search with `LIKE` (N4).
4. Categories in the navbar from the database, a tag index, and the rest of the admin area: promote users, manage categories and tags, reset a user's password (U10, U9, decision 4).
5. Phone layout and accessibility basics (N5, N6); self-hosted font (decision 6).
6. RSS feed (S2) and Markdown rendering with raw HTML disabled (S1).

### Phase 6 — Supported platform (about 2–3 days)

**Goal:** off the `javax` line before Tomcat 9.0 support ends.

1. Migrate to Jakarta EE: 43 import lines in 17 files, the POM variant in `dependencies.md` §6, `web.xml` and TLD schema versions (`stack.md` §5.2).
2. Run on Tomcat 11 with Java 17 or newer; raise the compiler release to match.
3. Add CI that builds and runs the tests on every push.

**Done when:** the full test suite passes on Tomcat 11 and CI is green.

### Phase 7 — Optional

Tier 3 of `features.md` §6, in its order of value for effort: related posts (S3), counts on cards (S5), sidebar (S4), about page (S18), share and meta tags (S12), pinned posts (S11), archive (S6), richer author pages (S7), post language (S9), moderation queue (S10), sitemap and readable URLs (S13), writer requests (S15), likes (S14), image upload (S16), notifications (S17).

Hygiene from review stage 5 fits here or alongside any earlier phase: one generic metadata builder in place of seven classes (D6), dead-code removal (D5), a result type in place of the `/blog` redirect convention (B5).

## 4. Why this order

- **Run it before fixing it (phase 0).** The reviews predict behaviour they never observed. A working build and local runtime turns each prediction into something checkable and gives every later fix a way to be verified.
- **Identity before features (phase 1).** Any write feature built on the current session handling would act on behalf of whoever claimed a login (A1).
- **Pool and driver before transactions (phase 2 before 3).** The transaction helper needs a correct executor, and the driver cannot be upgraded until NULL handling is fixed.
- **Tests before the write path is used (phase 3 before 4).** Most backend write methods exist but fail on first call (D1, F3); fixing them under tests is cheaper than discovering each through the UI.
- **Access control before the first write screen (start of phase 4).** `writePost` is reachable without logging in today (A4).
- **Jakarta last among the required phases.** It is mechanical and safer with tests in place, and the 2027-03-31 date leaves room for phases 0–5 first.

## 5. Working rules

- New code follows `doc/naming.md`; where the code is split, follow the dominant pattern it reports.
- Every schema change goes into `create.sql`, the entity or DTO, its `*Metadata` class, and the seed data together.
- Every new UI string goes into both message bundles.
- Each phase updates `doc/arch.md` and `CLAUDE.md` where it changes what they describe.

## 6. Risks and open points

- **All findings are unverified at runtime.** Phase 0 may show that some predicted failures do not occur or that others exist. Revisit this plan after phase 0.
- **Old driver against MySQL 8.4** is untested (phase 0 risk note).
- **`tomcat7-maven-plugin` deploy against Tomcat 9+** was not tested; the plan moves local runs to Cargo and keeps the plugin only if deploy still works.
- **Estimates** come from two reviewers reading the code; treat the totals (roughly 5–7 weeks of one developer's time for phases 0–6) as an order of magnitude.
- **Existing data:** the plan assumes no production database exists, so schema changes are made by editing `create.sql`. If real data exists, each schema change needs a migration script instead.
