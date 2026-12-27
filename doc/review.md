# Architecture review: Blog (`by.bsuir:blog`)

*Originally written against `main` (aec5da2) on 2026-11-16 by a Claude Code review agent, by reading the code and disassembling dependency jars, and reconciled with `develop` (28e5c76) the same day. Every finding below describes the develop code; each one says what changed relative to main. Later that day the phase 0 build work (commits 6ecc9c0 to 2f8a349 on `finish-blog`) built the WAR and ran the application on Tomcat 9.0.123 via Cargo, JDK 25.0.4.1, MySQL 8.4.13 and Connector/J 8.0.16. Findings it confirmed are marked **Observed (2026-11-16)**; everything else is still read from the code. Phases 1 and 2 of `doc/plan.md` were then carried out the same day (commits e28a6a4..52b1bc8 and 503a917..2b11202); each finding they changed has a line **After phase 1/2** with the commits and what was observed, and section 2 starts with a table of the statuses after phase 2. Phase 3 (commits 983dcac..30a1ede, finished on 2026-11-25) added a line **After phase 3** to each finding it changed and a second table; phase 4 part 1 (4d448c5..0b77620, the same day) did the same with **After phase 4 part 1** and a third table, and phase 4 part 2 (b747c29..faf79d1) with **After phase 4 part 2** and a fourth. Phase 5 part 1 (8424e22..71bc8e5) added **After phase 5 part 1** lines and a fifth table, and phase 5 part 2 (a760438..d220661) **After phase 5 part 2** lines and a sixth. `doc/arch.md` describes the architecture this review assesses; the corrections this review once listed for it (section 4) have been applied there.*

**Path conventions.**
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `webapp/` means `src/main/webapp/`.
- `create.sql`, `db.properties` and `log4j2.xml` are in `src/main/resources/`.
- `pom.xml` line numbers refer to the develop POM (`git show 28e5c76:pom.xml`), i.e. the state at the start of phase 0. Section H says what the phase 0 POM (commit 3f4978e) changed.
- "Verified in bytecode" means the exact dependency jar from `~/.m2` was disassembled with `javap`, using the JDK bundled in the VS Code Java extension.
- No project file other than the documents was created or changed by the review. For the reconciliation, the develop sources were compiled with `javac --release 8` (and 11, 17, 21, 25) into a scratch directory outside the project.

## 1. Overall assessment

The layering is sound for a project of this size:
- one front controller, with one action per use case;
- services, and repositories behind interfaces;
- a persistence library that really is independent of the domain (nothing in `mapper` imports from outside it).

**After phases 1 and 2 (2026-11-16):** the core loop works (a fresh install has posts, the seeded accounts and new sign-ups can log in), unexpected errors end on a friendly error page, and the pool and executor survive a database restart, server-side kills and exhaustion without leaking or hanging (C1–C3, C5). The application connects as a least-privilege account on a current driver. What remains is mostly C4 (transactions), D1 and F3 (updates and deletes), access control (A4, A5) and the write screens (B11, F6). The rest of this section describes develop as it was reviewed.

The problems sit below that diagram. On develop the core loop still does not work:
- The seed script aborts before inserting any posts.
- No account can log in. Registration stores a bcrypt salt instead of a hash, and the seeded admin's plaintext password makes login throw a 500. Logging in with an unknown email is now a 500 as well (B10).
- No account can be created through the UI: the sign-up form sends `login`, but the action now reads `userLogin`, so every submission fails with "Invalid data" (B8).
- Develop added three write paths: sign-up, a post editor that really saves posts, and a comment form. They are reachable only with a session login, which today can be obtained only through a hand-made sign-up request. Each of them has defects of its own (B11, F2, F6).

The three things that matter most:
1. **Identity is still a session string with no protection around it.** Develop closed the worst hole (A1: a failed sign-up no longer logs you in as the requested login). But the session still holds a login string, the session id is never rotated, every action accepts GET, there are no CSRF tokens, and roles are never checked: any logged-in account can now publish (A3–A5). `AuthenticationFilter` was added but is an empty class that is not declared anywhere (A10).
2. **The hand-written connection pool and query executor are the main operational risk.** Develop did not touch them.
   - A connection the server has dropped (restart, network blip, 8-hour idle timeout) leaks from the pool permanently.
   - After ten such leaks, every request blocks forever.
   - The executor also has no way to run two statements in one transaction.
3. **The mapper's write and NULL handling is unsafe.**
   - UPDATE writes every column from objects whose unset primitive fields are 0. As a result `UserService.update`, `changePassword` and `PostCommentService.update` always fail on foreign keys.
   - NULL reads currently rely on a Connector/J 8.0.16 quirk that turns NULL into 0.

None of this needs a framework rewrite. The repository interfaces are a clean seam and the fixes are local; section 3 gives the stages.

## 2. Findings

**Status on develop.** Each finding carries a line "On develop" with one of: *unchanged*, *fixed*, *partly fixed*, *changed in form* (still a problem, different lines or behaviour), *no longer applicable*, or *new*.

| Status | Findings |
|---|---|
| Fixed | A1, B3 |
| Partly fixed | A4, A5, B7, F3, F4, H4 |
| Changed in form | B1, B6, C4, D2, D4, E3, E4, E6, F2 |
| Unchanged (line references updated where code moved) | A2, A3, A6, A7, A8, A9, B2, B4, B5, C1, C2, C3, C5, D1, D3, D5, D6, D7, E1, E2, E5, F1, F5, G1, H1, H2, H3 |
| New on develop | A10, B8, B9, B10, B11, F6, H5, H6 |

**Observed at runtime (2026-11-16, phase 0):** A1 (fixed), A2, A3, A4, A5, A6, B1, B2, B3 (fixed), B4, B7 (raw timestamps; Russian UI fine on JDK 25), B8, B9, B10, C1 (in part), C3, C5, D2, F1, F2, F3 (the insert), F5 (deprecation warnings) and H5 (the log path). The others are still read from the code.

**Changed by phase 0** (build commits on `finish-blog`, after develop; no Java code changed):

| Finding | After phase 0 |
|---|---|
| H1 | Fixed: `javaee-api` and `javax.el` removed and the JSTL API pinned to 1.2.7; `WEB-INF/lib` holds no Servlet or EL API jar (observed) |
| H2 | Partly fixed: commons-lang3 3.21.0, JUnit 3 replaced by JUnit Jupiter 5.14.4; the driver stays at 8.0.16 (now `runtime` scope) until phase 2 |
| H4 | Partly fixed: 32 JUnit 5 tests (criteria SQL, `QueryUtils`, `PredicateImpl`, `ValidationUtil`), no database needed |
| H5 | Partly fixed: Log4j 2.26.1 with `log4j-web`; the Windows log path remains |
| A7 | Partly fixed: the Tomcat manager credentials left the POM; `db.properties` still uses `root`/`root` |

**Changed by phases 1 and 2** (2026-11-16; each finding's own line gives the commits and the evidence):

| Status after phase 2 | Findings |
|---|---|
| Fixed | A1 (develop), A2, A3, A6, A7, B2, B3 (develop), B4, B6, B8, B9, B10, C1, C2, C3, C5, D2, F1, H1 (phase 0), H2, H3, H6; new in phase 2 and fixed: C6, H7 |
| Partly fixed | A5, A9, B1, B7, D3, E1, F2, F4, F5, H4, H5 |
| Changed in form | B11, E2, E6, G1 |
| Unchanged | A4, A8, A10, B5, C4, D1, D4, D5, D6, D7, E3, E4, E5, F3, F6 |

**Changed by phase 3** (983dcac..30a1ede, 2026-11-25; each finding's own line gives the commits and the evidence, much of it from the integration tests on MySQL 8.4.13):

| Status after phase 3 | Findings |
|---|---|
| Fixed | A8, C4, D1, D7, E1, E2, E4, H4; F2 except the login as comment author; F3 except deleting a category in use |
| No longer applicable | E3 |
| Partly fixed | B1, D3, E5, F6 |
| Changed in form | D5 |
| Unchanged, with new subclasses | E6 |
| New in phase 3 | H8 (weakness, accepted) |

**Changed by phase 4, part 1** (4d448c5..0b77620, 2026-11-25; each finding's own line gives the commits and what was observed at runtime):

| Status after phase 4 part 1 | Findings |
|---|---|
| Fixed | A3 (in full), A4, A5, B11, F6 |
| Fixed by deletion | A10 |
| Unchanged, used more | B5 (the new actions also return `/blog…` views; the controller's own log-in redirect uses the context path) |

**Changed by phase 4, part 2** (b747c29..faf79d1, 2026-11-25; observed in a scripted run of every page in English and Russian against Tomcat 9.0.123 and MySQL 8.4.13, recorded in `doc/plan.md`, phase 4):

| Status after phase 4 part 2 | Findings |
|---|---|
| Fixed | B7 (except the session per visitor and the one `latest` URL per session), F4 (drafts; pagination stays open, phase 5) |
| Unchanged, used more | B5 (the log-in target is checked against the literal `/blog/controller`) |

**Changed by phase 5, part 1** (8424e22..71bc8e5, 2026-11-25; observed in a scripted run of 87 checks in English and Russian against Tomcat 9.0.123 and MySQL 8.4.13, recorded in `doc/plan.md`, phase 5; the queries are tested on MySQL):

| Status after phase 5 part 1 | Findings |
|---|---|
| Fixed | F4 (pagination, the part left open); G1 for every post list (three queries a page), except the "Comments" tab of a user page and the unused `PostService.getAll` |
| Changed in form | D4 (more raw SQL, now built from a `PostFilter`; joined and counted rows are mapped by read-only projection tables) |
| New in phase 5 part 1 and fixed | G2 |
| Unchanged, used more | B5 (the new actions keep the convention; `RssAction` returns `Action.RESPONSE_WRITTEN`, which the controller neither forwards nor redirects) |

**Changed by phase 5, part 2** (a760438..d220661, 2026-11-25; observed in a scripted run of 86 checks in English and 86 in Russian against Tomcat 9.0.123 and MySQL 8.4.13, recorded in `doc/plan.md`, phase 5; the queries are tested on MySQL):

| Status after phase 5 part 2 | Findings |
|---|---|
| Fixed | A4 (the part left open: a role change now takes effect on the user's next request); F3 (deleting a category in use is a message, not a 500); G1 for the "Comments" tab (two queries) |
| New in phase 5 part 2, left open | G3 (low), G4 (low) |
| Unchanged, used more | B5 (the admin actions keep the convention) |

**Changed by phase 5, part 3** (211df43..73269a3, 2026-11-25; the phone layout, accessibility and the self-hosted font, observed in a headless Chromium with axe-core against Tomcat 9.0.123 and MySQL 8.4.13, recorded in `doc/plan.md`, phase 5):

| Status after phase 5 part 3 | Findings |
|---|---|
| Fixed | B7 (the session per visitor: `LocaleFilter` and the RSS feed create none; a session is made by the language switch or by a page that renders, as JSPs do by default) |
| Unchanged | B7 (one `latest` URL per session rather than per tab); B5 |

**Changed by phase 6, part 1** (abeb653..ec5d507, 2026-11-29; Java 17, Jakarta EE 11 on Tomcat 11.0.29; observed in a scripted run of 112 HTTP checks in English and Russian against Tomcat 11.0.29 and MySQL 8.4.13, recorded in `doc/plan.md`, phase 6):

| Status after phase 6 part 1 | Findings |
|---|---|
| Fixed | H2 (the last old artifact, `tomcat7-maven-plugin` 2.2, is gone: Cargo deploys) |
| Changed in form | H5 and H7 (`log4j-web` is now `log4j-jakarta-web`, same classes; the listener order fix holds, observed at shutdown); B7 (the bundles are UTF-8 again, on purpose: Java 17 reads them so, and `MessageBundlesTest` fails on a file that is not valid UTF-8) |
| New in phase 6 part 1 and fixed | H9 |
| Unchanged | B5 (the `/blog` context path) |

**Changed by phase 6, part 2** (7a0de86..a452603, 2026-11-29; CI, JDK 17 and Tomcat 10.1 verified, the pages checked in Chromium, Firefox and WebKit, recorded in `doc/plan.md`, phase 6):

| Status after phase 6 part 2 | Findings |
|---|---|
| Fixed | H8, first half (CI runs the integration tests on every push and pull request; not yet observed on GitHub) |
| New in phase 6 part 2 and fixed | B12 |
| New in phase 6 part 2, open | B13 |
| Unchanged | H8, second half (the fakes); B5 |

**Changed by phase 7, part 1** (fd7c094..3fb7f02, 2026-11-30; code hygiene, recorded in `doc/plan.md`, phase 7):

| Status after phase 7 part 1 | Findings |
|---|---|
| Fixed | B5 (an `ActionResult` and redirects under the request's context path; run under `/blog` and `/journal`), D5 (the dead code and the static factories; two documented traps stay), D6 (one `TableBuilder`), H8 second half (the user and post fakes compare without case) |
| Unchanged | B13 (out of scope of part 1) |

**Changed by phase 7, part 2** (dcaea14..f4f4539, 2026-11-30; observed with curl and with the browser checks in Chromium, Firefox and WebKit against Tomcat 11.0.29 and MySQL 8.4.13, recorded in `doc/plan.md`, phase 7):

| Status after phase 7 part 2 | Findings |
|---|---|
| Fixed | G3 (comments refer to their author by id), G4 (an English and a Russian title per category in the database), B13 (repeated controls name their item) |
| Changed in form | B7 (an anonymous reader now gets no session at all: every JSP is `session="false"`; the language links name their page, so `latest` is only a fallback) |

**Changed by phase 7, part 3** (b8a88b8..c907ada, 2026-11-30; the reading extras, observed with curl and the browser checks, recorded in `doc/plan.md`, phase 7):

| Status after phase 7 part 3 | Findings |
|---|---|
| Changed in form | G1 (a list page now costs four statements, the fourth for its comment counts; the sidebar adds three per reading page; still constant whatever the page size), B7 (a trap left by part 2 closed: the session for a POST form's CSRF token is made before the page renders; the new archive and about pages set no cookie either) |

**Changed by cloud phase B** (7aa0dc3..5ff0663, 2026-12-14; `doc/cloud-plan.md`, phase B, records what was observed for each item):

| Status after cloud phase B | Findings |
|---|---|
| Fixed in full | B7 (the last part: `LocaleFilter` keeps no `latest` URL, so no tab can send another one elsewhere; ca488a8) |
| Completed in the container image | A6 (Tomcat's own error pages, for requests that never reach the application such as a malformed request's 400, show the status only, without Tomcat's version or a message: an `ErrorReportValve` with `showReport` and `showServerInfo` false, 0abbf30; a Tomcat set up by hand or by Cargo keeps Tomcat's default page there), H3 (the image holds no configuration: the database, the trusted proxies and the runner's settings are environment variables) |
| Unchanged | H5's leftover: the file pattern of `log4j2.xml` still prints `%X{id}` and `%X{username}`, which nothing sets (the JSON pattern of cloud phase B item 8 has none) |

### A. Authentication, identity, security

**A1. A failed sign-up still logs you in as the requested login, which allows account impersonation.** *Defect, high.*
- **On develop: fixed.** `SignInAction.java:61-79` sets the session only when `registrate` returns a user. `UserServiceImpl.save` checks first whether the email or login is already taken (`UserServiceImpl.java:166-167,180-191`) and returns `false`, so `registrate` returns an empty `Optional` (`:103`) and the action sets `signin_failure` with "user with that email|login exists" (`SignInAction.java:72-76`).
- **Observed (2026-11-16):** signing up with a taken login shows the message, does not log the user in, and leaves no orphan `user_info` row.
- **What remains, tracked elsewhere:**
  - the session still stores the login, not the user id, and the id is not rotated (A5);
  - the uniqueness check and the insert are not atomic: a concurrent registration of the same login fails at the database (`create.sql:24-25`), which now ends in HTTP 500 (B10) rather than in a login;
  - the two inserts (`UserServiceImpl.java:171-173`) are still not in one transaction (C4), but because taken logins are now rejected before any insert, an orphan `user_info` row needs a later database failure.
- *Original evidence on main:* `SignInAction` caught the service exception and then always ran `session.setAttribute("login", …)`; sending `?action=signin&login=admin&email=any@x&password=x` made you "admin".

**A2. No account can log in.** *Defect, high.*
- **After phases 1–2: fixed.** e28a6a4 seeds real `$2a$` hashes and a `user_info` row for every account; cf9aa7d hashes with `BCrypt.hashpw` and treats a malformed stored hash as a failed log-in. Observed 2026-11-16: all six seeded accounts log in, on Connector/J 8.0.16 (phase 1) and 26.10.0 (phase 2).
- **On develop: unchanged.**
- **Registered users:**
  - `service/util/impl/AuthenticationUtilImpl.java:31-33` returns `BCrypt.gensalt(...)` and ignores the password.
  - `checkpw` compares a 60-character hash with the stored 29-character salt. The lengths differ, so it is false for every password (verified in jbcrypt-0.4 bytecode). On develop the user sees "Wrong password or login" (`LoginAction.java:66-69`).
- **Seeded admin, first reason:**
  - `create.sql:102-103` stores the plaintext `'a23er54'`.
  - `BCrypt.hashpw` throws `IllegalArgumentException("Invalid salt version")` for anything not starting with `$2` (verified in bytecode).
  - That call (`UserServiceImpl.java:76`, via `AuthenticationUtilImpl.java:27`) is outside the try, and `LoginAction.java:58,62` catches only checked exceptions.
  - Result: HTTP 500 with a stack trace for `noadmin@yandex.com` and any password.
- **Seeded admin, second reason:** even with a correct bcrypt hash, `authenticate` ends in `convertToUser` (`UserServiceImpl.java:81`). That loads `user_info` by the admin's `u_ui_id`, which is NULL (`create.sql:22,102-103`) and is read as 0 (D2). `UserInfoServiceImpl.java:39` rejects 0, so `convertToUser` throws `UserServiceException` (`UserServiceImpl.java:128-130`) and the login ends in HTTP 500 (B10). The seed must also give the admin a `user_info` row.
- **Also affected:** the commented-out seed users at `create.sql:104-109` have plaintext passwords too.
- **Observed (2026-11-16):** after a sign-up, `u_passwordHash` holds a 29-character `$2a$10$…` salt; that user gets "Wrong password or login" with the right password; logging in as the admin is HTTP 500 with `IllegalArgumentException: Invalid salt version`. After a real bcrypt hash was written into the database by hand, the same user could log in, so A2 is the only blocker for a user that has a `user_info` row.
- **Fix:**
  - Use `BCrypt.hashpw(passwd, BCrypt.gensalt(12))`.
  - Seed real `$2a$` bcrypt hashes (jBCrypt 0.4 rejects `$2b$`/`$2y$`; `doc/dependencies.md` §8) and a `user_info` row for every seeded user.
  - Treat `IllegalArgumentException` from `checkpw` as a failed login.

**A3. A GET sign-up plus one unescaped expression gives reflected XSS.** *Defect, medium.*
- **After phase 4 part 1: fixed in full** (26bfc0b, fa91da7). Sign-up and log-in act only on POST and every POST needs the session's CSRF token, so a link can no longer sign a victim up or in. **Observed (2026-11-25, curl against Tomcat 9.0.123 and MySQL 8.4.13):** a GET sign-up with email, login and password parameters shows the form and creates no account.
- **After phase 1: fixed.** The navbar prints the login with `c:out` (fc0ee72), and every other view already escaped it. What made it reachable remains under A5: sign-up still accepts GET, and a login may contain markup (b3d0db3 rejects only control characters and surrounding whitespace).
- **On develop: unchanged in substance; the parameter and the limits changed.**
- **Evidence:**
  - `webapp/WEB-INF/fragment/navbar.jspf:30` prints `${login}` raw. Every other user-controlled output was checked; they all go through `c:out`.
  - `Controller.java:33` overrides `service()`, so every action accepts GET.
  - `SignInAction.java:58,78` reads the login from the `userLogin` parameter and stores it in the session when the registration succeeds.
- **Trigger:** send a victim to `/blog/controller?action=signin&email=<fresh>@x&password=x&userLogin=<script>…</script>`, with an email and login that are not yet taken. The request creates a throwaway account and logs the victim in as it, and every page then runs the script for the rest of that session.
- **Observed (2026-11-16):** a GET sign-up with `userLogin=<b>bold</b>` logged in, and the navbar rendered the markup.
- **Limits:**
  - The cookie is HttpOnly (`web.xml:8`).
  - Each use creates an account, so the email and login must be fresh each time.
  - The victim no longer needs to be logged out: the "already logged in" guard at `SignInAction.java:48` checks the session attribute `userLogin`, which nothing sets, so it never fires.
  - It is still attacker script on the site's origin, for example a fake login form.
- **Fix:**
  - Use `c:out` in the navbar.
  - Accept POST only for actions that change state.
  - Validate the characters allowed in a login.

**A4. There is no authorization; roles are stored but never checked.** *Weakness; a defect now that `sendPost` writes.*
- **After phase 4 part 1: fixed** (4d448c5, 26bfc0b, 28c2c5e). Every action is registered in `CompositionRoot` with an `AccessRule` (who: `ANYONE`, `MEMBER`, `WRITER` for writers and admins, `ADMIN`; which HTTP methods), and the controller checks it before `execute` through `security.AccessControl`: anonymous → log-in page, wrong role → 403, wrong method → 405. Only writers and admins reach the editor, `sendPost`, `editPost`, `updatePost` and `deletePost`; `sendComment` and `deleteComment` need a log-in. Ownership is checked in the actions on the stored row against the session user (`SessionUser.isAuthor`, `mayDelete`). The session keeps id, login and role (`SessionUser`); a role change takes effect at the next log-in. **Observed (2026-11-25, curl against Tomcat 9.0.123 and MySQL 8.4.13):** anonymous requests to the editor and to every POST action are sent to the log-in page and change nothing; the `user` Andrey2008 gets 403 for the editor, `sendPost`, `editPost`, `updatePost` and `deletePost`, and for a forged `deleteComment` of another member's comment; a writer gets 403 for editing or deleting another writer's post, by GET and by forged POST.
- **After phase 5 part 2: the role copy is kept current** (9ac6912). `security.AccountCheck` re-reads the logged-in user's login, role and a stamp of the password hash by primary key at the start of every request, before the access check: a promotion or demotion applies to the next request, and a password reset or a deleted account ends the session. The admin area (`ADMIN` actions) manages roles, with the safeguards that an admin cannot demote themselves and the last admin cannot be demoted. **Observed (2026-11-25):** Andrey2008, promoted while logged in, opened the editor on his next request and got 403 again on the next request after his demotion; his session ended on the request after a reset.
- **On develop: partly fixed** (authentication checks in two actions; still no authorization).
- `SendPostAction.java:57-61` now redirects to `/blog` when there is no session login, and `UserPostAction.java:66-69` shows unpublished posts only to their author.
- Nothing outside `UserServiceImpl` reads a role, so **any logged-in account can publish posts** (`SendPostAction.java:94`).
- `writePost` still shows the editor without a login (`WritePostAction.java:34-37`).
- `sendComment` does not check the login at all (`SendCommentAction.java:44`). An anonymous POST is stopped only because `pc_u_login` is non-nullable in the metadata (`metadata/impl/PostCommentEntityMetadata.java:30-31`), which ends in a `NullPointerException` and HTTP 500.
- **Observed (2026-11-16):** `writePost` opens without a login; an anonymous `sendPost` redirects without saving; an anonymous POST to `sendComment` is HTTP 500 with the NPE "Field is null pc_u_login".
- **Fix:** declare a required role per action and check it in the controller or a filter (see A10).

**A5. State-changing GETs, no CSRF tokens, no session-id rotation.** *Weakness.*
- **After phase 4 part 1: fixed** (26bfc0b, fa91da7). Log-in, sign-up, log-out, sending, updating and deleting posts, and sending and deleting comments act only on POST (log-out is a navbar button). Every POST must carry the session's CSRF token (`security.CsrfToken`: 32 bytes from `SecureRandom`, compared with `MessageDigest.isEqual`), which changes with the session id at log-in and sign-up; a missing or wrong token is 403. **Observed (2026-11-25, curl against Tomcat 9.0.123 and MySQL 8.4.13):** log-out by GET is 405 and by POST logs out; a POST without a token or with a wrong one is 403 for anonymous and logged-in users alike; the session id and the token both change at log-in.
- **After phase 1: partly fixed.** The session id is rotated on log-in (4868ab0) and on sign-up (f291ff4). State-changing GETs and the missing CSRF tokens remain (plan phase 4).
- **On develop: partly fixed** (a logout action exists).
- `Controller.java:33` handles every HTTP method.
- The forms carry no token (`login.jsp:23`, `signin.jsp:24`, `postWrite.jsp:18-20`, `postDetail.jsp:61-64`).
- Nothing calls `changeSessionId()`. **Observed (2026-11-16):** the session id is the same before and after logging in.
- **New on develop:** `LogoutAction.java:29-35` invalidates the session (observed), linked from the navbar (`navbar.jspf:33-36`). It is a GET link, so a third-party page can log a user out.
- Login CSRF works today; post and comment CSRF work now that those features exist.
- Cookie-only session tracking (`web.xml:10`) makes session fixation harder but not impossible.
- **Fix:**
  - Accept POST only for actions that change state, logout included.
  - Check a per-session token on POSTs.
  - Call `request.changeSessionId()` on login and sign-up.

**A6. Stack traces reach the client.** *Weakness.* **On develop: unchanged; more paths reach it** (B1, B10). `web.xml` has no `<error-page>`. Unchecked exceptions escape, so Tomcat's default error report shows the stack trace and the server version. **Observed (2026-11-16):** with no database running, `GET /blog/controller` is HTTP 500 "cannot init repository" (`Controller.java:27`) with the stack trace and the Tomcat version.
- **After phases 1–2: fixed.** Unknown actions and URLs get a 404 page (04bddb2), and every other failure is logged on the server and answered with a friendly 500 page (fb0266c). Observed in phase 2: with MySQL stopped, or down when the application starts, every page that needs it is that 500 page, with no stack trace.

**A7. Credentials and privileges in the repository.** *Weakness.*
- **After phase 2: fixed.** The application connects as `blog`@`'%'`, which `create.sql` creates with SELECT, INSERT, UPDATE and DELETE on `blog.*` only (561d1c0). `db.properties` holds only local development defaults, and every key can be overridden by a `BLOG_DB_*` environment variable of the server process (7d51f2f). `create.sql`, which holds the development password, is no longer packaged (30f3756). Observed 2026-11-16: the account is refused CREATE, ALTER, DROP, TRUNCATE, GRANT, FILE, SET GLOBAL and reads of the `mysql` and `performance_schema` schemas.
- **On develop: unchanged; the POM lines moved. After phase 0: partly fixed.**
- **Evidence:**
  - `db.properties:3-4` connects as MySQL `root`/`root`.
  - `pom.xml:89-90` (develop) commits the Tomcat manager credentials. They override any `settings.xml` entry for the `<server>` named at `pom.xml:87` (`doc/dependencies.md` P1). Phase 0 (3f4978e) removed them; the plugin now takes them from `~/.m2/settings.xml`.
- **Fix:**
  - Create an application user that can only read and change data.
  - Take credentials from a Tomcat JNDI resource, Maven `settings.xml`, or the environment.

**A8. The password hash travels into the view model.** *Weakness.*
- **After phase 3: fixed** (98db038). `User` has no hash field; the hash lives on `UserEntity.passwordHash` (renamed from `hashPassword` in db019ab) and is read and written only inside `UserServiceImpl` and `AuthenticationUtilImpl`. Neither `toString()` prints it, and `UserServiceImplTest.testUserViewModelCarriesNoPasswordHash` checks both. Failed log-ins no longer log the email either (1e036a7).
- **On develop: unchanged; lines moved.**
- `dto/User.java:12` has a `hashPassword` field. It is filled at `UserServiceImpl.java:124` and put in request scope (`UserProfileAction.java:59`, `UserHomeAction.java:59`, `UserPostAction.java:76`, `UserCommentAction.java:67`).
- `User.toString()` (`dto/User.java:80`) and `UserEntity.toString()` (`entities/UserEntity.java:69`) both include it.
- It is not rendered today.
- **Fix:** keep the hash on the entity only.

**A9. Minor.** **On develop: unchanged.**
- **After phase 1: partly fixed.** Email and login are checked against the schema's limits (b3d0db3). `getInstanceStrong()` is unchanged (`AuthenticationUtilImpl.java:23`).
- `AuthenticationUtilImpl.java:19` uses `SecureRandom.getInstanceStrong()`. On Linux this reads the blocking `/dev/random` and can stall sign-ups on kernels older than 5.6.
- Validation only checks for non-empty values (`ValidationUtil.java:23-34`).

**A10. `AuthenticationFilter` is an empty class that is not declared.** *New on develop. Gap; a defect if it is mapped as written.*
- **After phase 4 part 1: fixed by deletion** (26bfc0b). The class is gone: the controller already knows which action a request names, so it checks the action's rule itself (A4).
- `filter/AuthenticationFilter.java:18-21`: `doFilter` has an empty body, and `init`/`destroy` do nothing.
- `web.xml:42-50` declares only `localeFilter`, so the class is never instantiated and protects nothing.
- **Inferred:** if it were mapped as written, every request through it would get an empty response, because it never calls `chain.doFilter`.
- **Fix:** implement it as the central role check of A4 (with a per-action required role), or delete it.

*No SQL injection found.* Every value is bound with `setObject` (`QueryExecutorImpl.java:130-138`), including in the raw SQL added on develop. Column and table names are never taken from input: criteria queries check them with `Table.getColumn`, and the 11 raw SQL statements spell them as string literals in the code (`doc/naming.md` §5.4).

### B. Web tier

**B1. Many ordinary requests end in HTTP 500.** *Defect.*
- **After phase 3: partly fixed.** Fewer paths reach the 500 page: a taken slug, title, email or login is a validation error (61abac1), a comment on a missing post is a 404 (30a1ede), and an unknown login gives empty post lists instead of `NoSuchElementException` (840aa29).
- **After phases 1–2: partly fixed.** Unknown actions are 404 (04bddb2), the null `Optional`s are gone (845b994, 4868ab0), bcrypt errors are failed log-ins (cf9aa7d), and every remaining exception is logged and answered with the 500 page without a stack trace (fb0266c). Requests that still end in 500: an anonymous `sendComment` (A4) and a post without a slug or with a taken title or slug (F6).
- **On develop: changed in form.** One cause was fixed, one link was fixed, and new causes appeared.
- **Observed (2026-11-16):** "Feed" (`latestPost`) is HTTP 200; an unknown action and "Profile settings" (`changeSettings`) are HTTP 500 with the NPE "action is null"; an unknown post slug is HTTP 200 with the no-posts text.
- **Unknown action:** `ActionFactoryImpl.java:54` returns null, and `Controller.java:36` throws an NPE.
  - Fixed on develop: the navbar's `latestPost` link is now registered (`ActionFactoryImpl.java:34`, mapped to `DefaultAction`).
  - Still broken: "Profile settings" now links to `changeSettings` (`navbar.jspf:38-43`), which is not registered.
- **Unchecked exceptions bypass the checked-exception handling:**
  - Fixed on develop: an unknown `postSlug` no longer throws. `PostServiceImpl.getBySlug` returns an empty `Optional` (`:164-166`), and `PostDetailAction.java:56-57` forwards to `main.jsp`, which shows the generic error text (B6).
  - New on develop: seven actions dereference a null `Optional` after logging a checked exception (B10). This makes an unknown email at login, any unknown or broken user login on the profile pages, and the admin's profile return HTTP 500.
  - New on develop: `SendPostAction.java:100-102` and `SendCommentAction.java:60-62` turn every non-validation exception into a `RuntimeException`. A duplicate post title or slug, and a second comment by the same user (F2), therefore end in HTTP 500.
  - `CriteriaInsertImpl.java:82-83` still throws `NullPointerException` for a null non-nullable field. On develop the example is an anonymous POST to `sendComment` (A4), or a post submitted without a `slug` parameter. (The old example, a sign-up without `email`, now fails validation instead.)
  - BCrypt's `IllegalArgumentException` (see A2).
- **Fix:**
  - Map a null action to 404 or the default action.
  - In `Controller.service`, catch `RuntimeException` around `execute`, log it and forward to an error view.
  - Add `<error-page>` entries.

**B2. Form input is decoded as ISO-8859-1.** *Defect. Follows from the Servlet spec default; not run.*
- **After phase 1: fixed** (75a8826): `EncodingFilter` is the first filter. Observed in phase 2: a Cyrillic login submitted through the sign-up form is stored as UTF-8 (`D09FD191…`) and can log in.
- **On develop: unchanged, and it now affects post and comment text.**
- Nothing calls `request.setCharacterEncoding("UTF-8")`.
- `LocaleFilter.java:33` reads a parameter first, which locks in the default encoding for that request.
- It affects POST bodies only: Tomcat decodes GET query strings as UTF-8 by default. It is specific to Tomcat 9 and earlier; Tomcat 10+ sets UTF-8 request encoding in its default `conf/web.xml` (`doc/stack.md` §4.3).
- Browsers send UTF-8 form bodies without a charset, so on Tomcat 9 a Cyrillic login, post or comment is stored garbled. This app has a Russian locale and Russian seed content. **Observed (2026-11-16):** a Cyrillic login submitted through a form was stored as mojibake, while Cyrillic text already in the database rendered correctly.
- **Fix:** add a small encoding filter (or Tomcat's `SetCharacterEncodingFilter`) mapped before `LocaleFilter`, or a Servlet 4.0 `web.xml` with `<request-character-encoding>`.

**B3. Links on the user-comments page are broken.** *Defect.*
- **On develop: fixed.** `PostServiceImpl.getWithUserComment` now sets the slug as well as the title (`PostServiceImpl.java:108-110`), so the links at `userComment.jsp:17` work (observed 2026-11-16).
- The page still repeats a post once per comment and has no empty state (F2, `doc/features.md` U11).

**B4. Every page renders in quirks mode.** *Defect, low.* **On develop: unchanged.**
- **After phase 1: fixed** (0ac36f1): the stylesheet links (`style.jspf`) are included inside `<head>`, after the doctype, and the dead `css/style.css` link is gone.
- The `style.html` prelude (`web.xml:19`) outputs `<link>` tags before the `<!DOCTYPE html>`. The doctype comes from `base.tag:6`, `login.jsp:3` and `signin.jsp:3`.
- Under HTML parsing rules, content before the doctype switches the browser to quirks mode.
- **Observed (2026-11-16):** the HTML starts with the `<link>` tags before `<!DOCTYPE html>`, and the `css/style.css` that `base.tag:10-11` links is a 404.
- **Fix:** move the stylesheet links into the `<head>` in `base.tag`, and drop the `style.css` link.

**B5. The redirect convention hardcodes the `/blog` context path.** *Weakness.* **On develop: unchanged; used more.**
- `Controller.java:37-41` redirects whenever a view string starts with `/blog`.
- Actions return the literal `"/blog"` 7 times (`LoginAction.java:73`, `LogoutAction.java:34`, `SignInAction.java:49,79`, `SendPostAction.java:60,105`, `SendCommentAction.java:65`).
- Redirects break under any other context path. Going to `/blog` also costs an extra hop (`index.jsp` then `c:redirect`).
- **Fix:** return a small result object (forward or redirect) and build URLs with `request.getContextPath()`.
- **After phase 7 part 1: fixed** (4b8ab0c, b834969). `Action.execute` returns an `ActionResult`: `forward(view)`, `redirect(pathInsideApp)` (a path such as `/controller?action=settings`, never with the context path) or `written()`. The controller sends `request.getContextPath()` + the path. `AccessControl.safeTarget(request, target)` accepts only the request's own context path followed by `/controller` and a URL-safe query, and the session keeps the target as a path inside the application. Going home redirects to `/controller` directly, without the hop through `index.jsp`. `SiteUrl`, `Pagination`, `LocaleFilter` and the views (`<c:url>`) already used the context path; no code in `src/main` names the context path `/blog` any more (one Javadoc example does); `/blog` is only the default of the POM's `blog.context` property, which Cargo deploys under. **Observed (2026-11-30):** on Tomcat 11.0.29 under `/blog` and under `/journal` (`-Dblog.context=/journal`), the same 33 checks passed: home, a post, its log-in link coming back to the post, an editor GET sent to log in and back, publishing, commenting, log-out, sign-up, an external target ignored, the admin pages and a category created, settings, the language switch, deleting a post, 404 for an unknown post and action, and RSS links under the context path.

**B6. Pages cannot tell "error" from "empty".** *Weakness.*
- **After phase 1: fixed** (845b994): a missing post, user, category or tag answers 404, an empty list says "No posts here yet.", and errors reach the 500 page (fb0266c).
- **On develop: changed in form.**
- `DefaultAction.java:44-49` and `RelatedPostAction.java:47-58` still log the exception and leave `posts` null.
- `post.jspf:2-3` shows "Some error happened" for any empty list, such as a category with no posts. On develop an unknown post slug and an unknown user (for `userPost` and `userComment`) also land there (`PostDetailAction.java:56-57`, `UserPostAction.java:63-64`, `UserCommentAction.java:58-59`).
- The other actions now crash instead of rendering an empty model (B10). So the empty user card of main (`userDetail.jspf`, no null check) can no longer be reached.

**B7. Smaller web-tier issues.** *Taste or weakness.* **On develop: partly fixed.**
- **After phase 4 part 2: fixed, except two `LocaleFilter` weaknesses.** Dates go through `format:date` (`fmt:formatDate`, the session's language, always UTC; 90bcdbe, 43db0e5); "No tags>" is gone (6db683f); every remaining hardcoded string is a message key and `MessageBundlesTest` fails on new ones (6297156, 18dc866); `LocaleFilter` accepts only `en` and `ru` (6297156). Two `LocaleFilter` defects were found while checking this and fixed in 37f518c: the first `?language=` of a session redirected to its own URL forever (observed: the client looped), and a switch after a failed form sent a GET to the POST action (405 for `sendComment`); it now goes home when no page was seen and remembers only GET URLs. Log-out no longer drops the language (c2cbb85). Still open: every visitor gets a session, and one `latest` URL per session rather than per tab.
- **After phases 1–2: partly fixed.** `LocaleFilter` logs the URL through Log4j at debug level, without the query string, instead of printing it (aba1c02); the Russian bundle is ASCII with `\uXXXX` escapes, which fixes Java 8, and `blog.userLogin` is translated (6197baa); the log-in and sign-up messages are message keys (4868ab0, f291ff4); the "Today 15:34" comment is gone (52b1bc8). Still open: any `language` value is accepted, every visitor gets a session, one `latest` URL per session, timestamps via `toString()`, "No tags>" (`tag.jspf:3`) and the other hardcoded strings.
- **After phase 5 part 3: the session per visitor is fixed** (211df43). `LocaleFilter` no longer stores a default `lang` (an absent one is English, as `base.jspf` already read it), creates a session only when a reader chooses a language, and records `latest` after the page was handled, only in a session that exists by then; `RssAction` reads the language with `getSession(false)`. A feed reader gets no cookie (observed). Every JSP still opens a session when it renders (`session="true"` is the JSP default, and `${account}` and the CSRF token need it), so an anonymous reader of an HTML page still gets one; making such pages session-free is in plan phase 7. One `latest` URL per session is unchanged.
- **After phase 7 part 2: no session for anonymous readers, and the per-tab weakness mostly gone** (81f34e5). Every JSP is `session="false"`, so an anonymous GET of a reading page sends no `Set-Cookie` (observed with curl for the feed, a post, a category, a tag, the tag index, a search, the three user tabs, RSS and three kinds of 404, in both languages); only a POST form's CSRF field, a language choice or a log-in opens one. The language links carry their own page as a safe `target`, so switching language returns to the page the link was on, whatever another tab did; `latest` is only the fallback for a page shown by POST.
- **After cloud phase B part 3: the per-tab weakness is gone.** `LocaleFilter` no longer keeps `latest`: a language switch returns to the safe `target` its link names, else to the home page, so no tab can send another one elsewhere, and a page view writes nothing to the MySQL session store.
- **After phase 7 part 3: the session of a form page is made before the page** (b8a88b8). Since part 2 the CSRF field created the session while the page rendered; once a page had written more than the response buffer (about 8 KB) before its first POST form, the session cookie could no longer be sent. The controller now makes the session and token before forwarding to the page of an action that accepts POST (log-in, sign-up, the delete confirmation); every other POST form is shown only to logged-in users. The archive and about pages, new in part 3, send no `Set-Cookie` to an anonymous reader (observed with curl, both languages), and the log-in and sign-up pages still set one.
- **`LocaleFilter`** (unchanged):
  - accepts any `language` value (`:44`);
  - creates a session for every visitor (`:26`);
  - prints every URL to stdout (`:42`), the last `System.out` in the code;
  - keeps one `latest` URL per session rather than per tab, so switching language can jump to another tab's page or replay the last GET (`:35-55`).
- **Hardcoded UI text.** Develop moved the log-in and sign-up labels and some post-page strings into the bundles. The complete list of English text that still bypasses them:
  - JSPs: `post.jspf:3`; `tag.jspf:3,6`; `postDetail.jsp:5` and the comment box's default text "..." (`:66`); `userComment.jsp:7`; the placeholders "Email" (`login.jsp:25`, `signin.jsp:26`) and "Login" (`signin.jsp:28`); the page titles "Write Post" (`postWrite.jsp:1`) and "Blog" (`main.jsp:1`);
  - error messages set in Java and printed by the pages: `LoginAction.java:60,68`, `SignInAction.java:66,74`, `SendPostAction.java:83,98`, `SendCommentAction.java:58`;
  - the Russian bundle's `blog.userLogin=Login` (`Blog-messages_ru.properties:13`).
- **Also new:** 13 keys the new pages use are missing from both bundles (B9).
- Timestamps print via `toString()` (`post.jspf:20`, `postDetail.jsp:20,97`). **Observed (2026-11-16):** e.g. `2026-11-16 18:11:27.0`. Untagged posts show "No tags >" (`tag.jspf:3`).
- **Small action quirks:**
  - Fixed on develop: `signin_failure` is now set (`SignInAction.java:65,73`); `sendPost` no longer answers empty input with the log-in page.
  - The editor's hardcoded "Today 15:34" is still in the page (the phase 0 run saw it), but on develop it sits inside an HTML comment (`postWrite.jsp:13-15`): it is in the HTML source and a browser does not display it. Remove it.
  - The new quirks of the write screens are in B11.
- **Russian bundle encoding:** `Blog-messages_ru.properties` is UTF-8 with no escapes. That works on a Java 9+ runtime (observed on JDK 25, 2026-11-16) but shows garbled text on a Java 8 JVM, which is the declared target. **After phase 6 part 1:** Java 17 is the minimum, so both bundles are UTF-8 without escapes again, deliberately (058bcba); `MessageBundlesTest` checks that they are valid UTF-8, since `PropertyResourceBundle` would silently read an invalid file as ISO-8859-1.

**B8. The sign-up form cannot register anyone.** *New on develop. Defect, high (functional).*
- **After phase 1: fixed** (033e0f1).
- **Evidence:**
  - The form field is named `login` (`signin.jsp:28`).
  - `SignInAction.java:58` reads `request.getParameter(USER_LOGIN)`, and `USER_LOGIN` is `"userLogin"` (`action/Action.java:11`). On main the action read `"login"`.
  - So the login is always null, `ValidationUtil.isValidLogin` throws (`UserServiceImpl.java:88`), and the page shows "Invalid data" (`SignInAction.java:64-67`) for every submission.
- **Consequence:** together with A2, no account can be created or used through the UI. The only way to a session login is a hand-made request that sends `userLogin` (A3).
- **Observed (2026-11-16):** every form sign-up fails with "Invalid data"; posting `userLogin` directly registers and logs in.
- **Same mix-up:** the "already logged in" guard checks the session attribute `USER_LOGIN` (`SignInAction.java:48`), but the login is stored under `LOGIN_PARAM` (`:78`).
- **Fix:** read `LOGIN_PARAM` at `:48` and `:58`, or rename the form field; then test sign-up end to end.

**B9. Thirteen message keys used by the new pages are missing from both bundles.** *New on develop. Defect.*
- **After phase 1: fixed** (6197baa). `MessageBundlesTest` now checks that every key used in the views and the Java code is in both bundles.
- `blog.logout` (`navbar.jspf:35`); `blog.type`, `blog.draft`, `blog.publish`, `blog.category`, `blog.slug`, `blog.title`, `blog.text`, `blog.tag`, `blog.save` (`postWrite.jsp:23-63`); `blog.cantwritecomment`, `blog.send`, `blog.nocomment` and `blog.category` again (`postDetail.jsp:39,58,69,81`).
- None of them is in `Blog-messages_en.properties` or `Blog-messages_ru.properties` (20 keys each, all used). Checked by grep over every `key=` in `webapp/`.
- **Observed (2026-11-16):** all 13 render as `???blog.<key>???`. So the logout link, every label in the editor and the comment controls show that text, and the editor's text area starts with `???blog.text???...` (`postWrite.jsp:57`), which is submitted as the post body unless the author deletes it.
- **Fix:** add the keys to both bundles.

**B10. Seven actions dereference a null `Optional` after a logged exception, and the user lookups throw instead of returning empty.** *New on develop. Defect.*
- **After phase 1: fixed** (845b994, 4868ab0).
- **Pattern:** the action declares `Optional<…> x = null`, catches the service's checked exception, logs it and continues, then calls `x.isPresent()` or `x.get()` → `NullPointerException` → HTTP 500.
  - `LoginAction.java:55-66`, `SignInAction.java:61-72`, `PostDetailAction.java:47-56`, `UserProfileAction.java:47-56`, `UserHomeAction.java:47-56`, `UserPostAction.java:58-76`, `UserCommentAction.java:55-67`.
- **Why it is reached often:** the service methods that return `Optional` throw for the "not found" case instead of returning empty.
  - `UserServiceImpl.getByLogin` uses `orElseThrow(UserServiceException::new)` (`:112`), and so do `authenticate` (`:71`) and `getByEmail` (`:224`).
  - So the `if (!user.isPresent())` branches in the actions (e.g. `UserProfileAction.java:56-57`) are dead code.
- **Triggers:** logging in with an unknown email; opening the profile, posts or comments page of a login that does not exist or has no `user_info` row (the seeded admin, D2; the seed comment author `Andrey2008`, `create.sql:145`); and any database error.
- **Observed (2026-11-16):** an unknown email at log-in is HTTP 500 with the NPE "user is null" at `LoginAction.java:66`; the admin's profile is HTTP 500 ("UserServiceException: userinfo for: noadmin@yandex.com", then the NPE).
- **Fix:** return `Optional.empty()` for "not found" in the services, initialise nothing to null in the actions, and let the controller's catch-all (B1) handle real errors.

**B11. The new write screens give no usable feedback and land on the wrong page.** *New on develop. Weakness.*
- **After phase 4 part 1: fixed** (d674fb4, da2a687, 4d448c5). The editor shows a taken title (`blog.titletaken`) and any other invalid input (`blog.postinvalid`) above the form and keeps what was typed; `write_faqilure` is gone. A published post goes to its page after saving, a draft to the author's own list. The author link above the editor names the logged-in user. Sending a comment returns to the post; an empty comment shows the post again with `blog.commentinvalid` and the typed text; the text box has a placeholder. **Observed (2026-11-25, curl against Tomcat 9.0.123 and MySQL 8.4.13).**
- **After phase 1: changed in form.** Service failures reach the 500 page as `ActionException`s instead of `RuntimeException`s (fb0266c); the rest is unchanged, including the misspelt `write_faqilure` (`SendPostAction.java:79`).
- **Post editor:**
  - `SendPostAction` sets `write_failure` (`:97`) or the misspelt `write_faqilure` (`:82`) and `failure_message`, but `postWrite.jsp` displays neither, so a rejected post just shows the form again, emptied.
  - On success it redirects to the home page (`:105`), not to the new post.
  - The author link above the form prints `${login}` but carries `${post.userLogin}` (`postWrite.jsp:6-10`), which is empty, so it leads to the generic error page.
- **Comment form:**
  - A validation failure forwards to the post editor (`SendCommentAction.java:56-59`).
  - Success redirects to the home page (`:65`), not back to the post.
  - The text area starts with "..." (`postDetail.jsp:66`), and the form is rendered under the comments block even when the post is missing.
- **Fix:** show the failure flags next to the fields, redirect to the post after saving, and use `placeholder` rather than default content.

**B12. Placeholders and the admin table rendered worse outside Chromium.** *Found in phase 6 part 2. Defect, low (accessibility); fixed.*
- Placeholders had no colour of their own, so each engine used its default. **Observed (2026-11-29)** in the screenshots of the comment box: Chromium #757575 (4.6:1 on white), Firefox the text colour at 54 % opacity (3.5:1), WebKit darkgray #a9a9a9 (2.4:1). axe-core does not check placeholder contrast, so phase 5's Chromium run passed. **Fixed** (ef5849d): one `::placeholder` rule with `--muted` (6.4:1) and `opacity: 1`.
- The admin's users table was wider than the 60rem column at 1280 px: by 8 px in Chromium and Firefox and by 16 px in WebKit, whose native selects are wider, so its scroll box scrolled on a desktop and WebKit cut the last column's buttons. **Fixed** (f15dcda): 8 px of side padding in admin table cells instead of 10; measured equal to the column in all three engines.

**B13. Repeated controls do not say what they act on.** *Found in phase 6 part 2. Weakness, low (accessibility); fixed in phase 7 part 2 (91031e3).*
- The ARIA snapshots show every comment's button as "Delete", the post's links as "Edit" and "Delete", and in the admin's users table each row's "Change", "Reset password" and "Delete" without the user. Read in place (or with table navigation) the context is clear; in a screen reader's list of buttons or links they cannot be told apart. WCAG 2.4.6 and 2.4.9 (AAA for links out of context) concern this; axe-core reports nothing.
- **Fix:** a visually hidden suffix from a message key with the comment's author or the user's login (for example "Delete comment by writer"), or `aria-describedby` pointing at the row's login; decide after the manual screen-reader walk (`doc/screen-reader-checklist.md`, steps 7 and 10). Plan phase 7.
- **Fixed** (91031e3), before the manual walk: each such control has an `aria-label` from a `blog.a11y.*` message with its item, printed with `c:out` (escaped) and starting with the visible text, which is unchanged (so "label in name", WCAG 2.5.3, holds): "Delete comment by writer, January 3, 2022, 6:40 PM UTC", "Edit post: <title>", "Delete post: <title>", "Role of writer", "Change role of writer", "Reset password of writer", "Delete user writer", "Rename category Development", "Delete category Development", "English title of develop", "Title of tag Java", "Rename tag Java", "Delete tag Java" (and the Russian equivalents). `aria-label` rather than visually hidden text, so that the whole name is one translatable message. `ViewStructureTest` fails on a button, select, text field or fixed-text link in a `c:forEach` (and on the post's Edit and Delete links) without such a name, and on an `aria-label` that prints a value without `c:out`. **Observed (2026-11-30):** the names are in the ARIA snapshots of Chromium, Firefox and WebKit (the browser checks fail without them). The owner's screen-reader walk (`doc/screen-reader-checklist.md`, 2026-12-13) passed, these names included.

### C. Connection pool and query executor

*On develop the whole `mapper` package is unchanged, so C1–C3 and C5 hold exactly as written, with the same line numbers.*

**C1. Connections leak permanently on database errors, and the pool eventually blocks every request.** *Defect, high.* **On develop: unchanged.**
- **After phase 2: fixed** (fa53cb2, cd467cc, d30d998). The executor uses try-with-resources in auto-commit mode and always hands the connection back, with `discard()` after an `SQLException` that may concern the connection; the pool checks an idle connection with `isValid` before lending it and replaces a dead one; a borrower waits at most `borrowTimeoutMillis`. Observed 2026-11-16 with `maxConnections=2`: twelve MySQL stop/start cycles in a row, each with three requests while it was down (HTTP 500 in 2–8 ms) and three after (HTTP 200 with no redeploy), left the application with one connection and 47–50 Tomcat threads; `KILL` of the application's connection on the server was followed by HTTP 200 on the next request; with both connections held by queries blocked on a table lock, two more requests got the 500 page after the 3-second borrow timeout ("No connection came back within 3000 ms; all 2 connections are in use").
- **Where it leaks:**
  - `QueryExecutorImpl.java:45-47` (and `:97-99`) calls `setAutoCommit(false)` before the statement `ps` is assigned.
  - If that call throws, the `finally` block at `:62-69` (`:119-126`) calls `ps.close()` on null and throws.
  - `pool.free(con)` is therefore skipped, and the connection stays in `busyConnections` forever.
- **When it happens:** Connector/J 8.0.16 sends `SET autocommit=0` on every such call with default settings (verified in bytecode). So this is exactly where a connection the server dropped fails: after a MySQL restart, a network blip, or more than `wait_timeout` of idleness (8 hours by default).
- **What does not leak:** an error after `ps` is assigned, such as the constraint violations behind B1 and F2, is rolled back and the connection is returned.
- **Why the pool cannot catch it:** `isClosed()` (`ConnectionPoolImpl.java:50`) only reports client-side closes.
- **How it ends:**
  - Leaked connections count toward `maxConnections=10` (`db.properties:6`).
  - With `waitIfBusy=true` (`:7`) and a `wait()` with no timeout (`ConnectionPoolImpl.java:70-72`), once ten have leaked every request thread waits forever.
  - A deployment that sits idle overnight would get there within days.
- **Observed in part (2026-11-16):** after a MySQL restart, the first request logged an NPE "Cannot invoke PreparedStatement.close() because ps is null", which hid the real error, and the page showed the no-posts text with HTTP 200 (the wrapped exception is checked, so `DefaultAction` swallows it, B6). Later requests worked on a new connection, which fits the dead one staying in `busyConnections`. Pool exhaustion after ten such leaks was not tested.
- **Status:** the leak itself is reasoned from the code and the driver bytecode; the hidden-exception part is observed (`doc/arch.md` §7).

**C2. One failed background connect stops the pool from ever growing.** *Defect.* **On develop: unchanged.**
- **After phase 2: fixed** (fa53cb2). The borrower opens the connection itself in a reserved slot; a failed connect gives the slot back, wakes the waiters and becomes the cause of the borrower's exception (`ConnectionPoolImplTest`; observed: the logged cause chain ends in `Connection refused`).
- `ConnectionPoolImpl.java:84-93` swallows the exception and never resets `connectionPending`.
- After one failed attempt to grow the pool, it never grows again.
- With `waitIfBusy=false`, it would also report "Connection limit reached" while still below the maximum.

**C3. Every SELECT leaves a transaction open on an idle pooled connection.** *Defect, low.* **On develop: unchanged.**
- **After phase 2: fixed** (d30d998): each statement runs in auto-commit mode. Observed 2026-11-16: after requests, the idle pooled connection has no row in `information_schema.INNODB_TRX` and no metadata lock, and `create.sql` with `lock_wait_timeout=5` ran against the running application in 0.17 s.
- `QueryExecutorImpl.java:46,51,53` turns autocommit off and calls `commit()` before `executeQuery()`.
- Reads are not stale, because the next use of the connection commits first.
- But an idle pooled connection keeps metadata locks on the tables it read. So `mysql < create.sql` (which runs `DROP DATABASE`) against a running app blocks until those connections are reused.
- **Observed (2026-11-16):** after one request, the idle pooled connection held a running InnoDB transaction and a `SHARED_READ` metadata lock; running `create.sql` with `lock_wait_timeout=5` failed with ERROR 1205.

**C4. No transaction can span more than one statement, and the executor has no place to add one.** *Architectural weakness.*
- **After phase 3: fixed** (bb959b3, 9c2d094; used in ef513b4, 49d1b2f, f65a3e9, e02aec7, 343fcfa). `TransactionManager.inTransaction(work)` binds one connection to the thread, the executor runs the thread's statements on it, nested calls join, any throw rolls back, and the connection is freed or discarded and auto-commit restored in `finally`. Services reach it through `repository.Transactions` (`TransactionsImpl`), so they import no mapper type. Sign-up, user update and delete, `PostService.save`, `update` and `delete`, `TagService.addPostTag` (which no longer swallows errors) and `TagService.delete` each run in one transaction. **Observed (2026-11-25, integration tests on MySQL 8.4.13):** a sign-up, user update or delete, post save, update or delete, or tag linking whose repository call fails half-way leaves no row changed (`TransactionsImplIT`, `UserServiceImplIT`, `PostServiceImplIT`, `TagServiceImplIT`).
- **After phase 2: unchanged** (plan phase 3). Every statement now runs in auto-commit mode, and `ConnectionPool` documents that connections are lent, and must come back, in that mode: a transaction helper must restore it before `free`.
- **On develop: changed in form** (more multi-statement operations).
- Every executor call borrows and returns its own connection.
- So these are not atomic:
  - `UserServiceImpl.save` (`:171-173`), `update` (`:199-200`) and `delete` (`:211-212`);
  - `PostServiceImpl.save` (`:205-206`): the post row, then each tag row and link (`TagServiceImpl.addPostTag`, `:94-106`), now reachable from the editor;
  - `TagServiceImpl.addPostTag` itself, which also swallows every exception per tag (`:103-105`), so a post can be saved with some of its tags silently missing.
- Orphan `user_info` rows after failed sign-ups are now rarer (A1).

**C5. Lifecycle and robustness gaps.** *Weakness.* **On develop: unchanged.**
- **After phase 2: fixed.** `PersistenceListener` closes the pool, deregisters the JDBC drivers the application loaded and calls `AbandonedConnectionCleanupThread.checkedShutdown()` (ae07432); `closeAll` refuses later borrows (8c43147); idle connections are validated (cd467cc); waiting is bounded and keeps the interrupt flag, and no thread is started to grow the pool (fa53cb2); connections older than `maxLifetimeMillis` are retired (fc9e546). Observed on Tomcat 9.0.123: reload, undeploy and redeploy log no driver or thread warning, the manager's "find leaks" reports none, and no connection of the application survives an undeploy. The pre-phase-2 WAR, deployed alongside for comparison, still triggered both warnings and the leak report, and its connection stayed open.
- `closeAll()` is never called (`Controller.java:45-48`).
- There is no validation query, no idle eviction, no maximum lifetime and no borrow timeout.
- `InterruptedException` is swallowed (`:72`), and a raw thread is created every time the pool grows (`:79`).
- On undeploy, the MySQL driver loaded from `WEB-INF/lib` stays registered with its cleanup thread, so repeated redeploys leak class loaders. **Observed on redeploy (2026-11-16):** Tomcat warned that the JDBC driver was not unregistered and that the `mysql-cj-abandoned-connection-cleanup` thread was not stopped, and the old database connection stayed open.
- Develop added Log4j 2 without `log4j-web` (H5), so Log4j was not stopped with the application either; phase 0 added `log4j-web`.

**C6. A database that accepts connections but does not answer hangs requests.** *New in phase 2. Defect; fixed.*
- **Observed (2026-11-16)** with `docker compose pause db`: a request hung until the client gave up after 90 s. A thread dump showed the request thread in Connector/J's handshake read (`NativeProtocol.readServerCapabilities`), called from `ConnectionPoolImpl.open()`. `connectTimeout` covers only the TCP connect, which Docker's port proxy accepts while the server is frozen.
- The pool itself was not blocked, because the connect runs outside its lock, but up to `maxConnections` request threads could hang for as long as the server did not answer.
- **Fixed** (2b11202): `socketTimeout=10000` on the JDBC URL bounds every read, the handshake included. Observed: the same requests end on the 500 page after 10–14 s, and the application works again as soon as the container is unpaused.
- **Observed (2026-11-17), the bound is up to about twice `socketTimeout` over TLS.** When the server stops answering in the middle of a query (a table held by `LOCK TABLES … WRITE`), the request ended after 19–20 s, not 10 s. A thread dump showed why: after the read timeout, Connector/J closes the TLS socket (`SSLSocketImpl.close` → `duplexCloseOutput` → `bruteForceCloseInput`), and that close waits a second time. With `sslMode=DISABLED` on the URL the same test ended after 10.06 s. The wait is still bounded and the connection is discarded afterwards, so nothing hangs; TLS was kept, and the comment in `db.properties` now states the real bound.

### D. The mapper library

**D1. UPDATE writes every column, including the id, from objects whose unset fields are 0.** *Defect, latent: no UI path calls these yet.* **On develop: unchanged; lines moved.**
- **After phase 3: fixed** (983dcac, fb74465, ec4b0ba, ef513b4). UPDATE no longer writes the id, `EntityManager.update(table, obj, columns)` can write chosen columns, and every service update is load-modify-save: `PostCommentService.update` changes the text only (post, author and date stay), `UserService.update` and `changePassword` change their own fields on the stored row. Tested on the fakes and on MySQL (`PostCommentServiceImplIT`, `UserServiceImplIT`). The original failure was read from the code and not reproduced first.
- `CriteriaUpdateImpl.java:83-90` iterates over all columns.
- **Users:**
  - `UserServiceImpl.convertToUserEntity` (`:146-160`) never sets `userInfoId`.
  - The UPDATE therefore writes `u_ui_id=0`, which violates the foreign key (`create.sql:27`).
  - So `UserService.update` and `changePassword` always fail, after `userInfoService.update` has already committed (`:199-200`).
- **Comments:** `PostCommentServiceImpl.update` (`:125-137`) fails the same way. `convertPostCommentEntity` (`:81-87`) omits `postId`, giving `pc_p_id=0` (`create.sql:66`).
- **Fix:**
  - Leave the id out of the SET clause.
  - In services, either load, modify and save, or update only the columns actually supplied.

**D2. NULL handling depends on a driver quirk, and primitive fields cannot express "unset".** *Weakness, with one live defect.* **On develop: changed in form (the live defect now ends in HTTP 500).**
- **After phase 2: fixed** (5d2ee8b): `UserEntity.userInfoId` is a `Long`, `p_published` is not nullable in the metadata, and a user without a `user_info` row has no profile details instead of failing; `BlogMetadataTest` checks every column and its nullability against `create.sql`. The driver then moved to 26.10.0 (de8d0db). Observed: on 26.10.0, a user with a NULL `u_ui_id` has working profile, posts and comments pages, and the admin's profile renders.
- **Driver behaviour:** `QueryExecutorImpl.java:80` reads values with `getObject(col, Long.class)`. In Connector/J 8.0.16 that returns `Long.valueOf(getLong())`, which is 0 for SQL NULL (and `false` for a NULL Boolean). Verified in bytecode.
- **Live defect:**
  - The seeded admin's `u_ui_id` is NULL (`create.sql:22,102`) and is read as 0.
  - `UserInfoServiceImpl.java:39` rejects 0, so `convertToUser` throws (`UserServiceImpl.java:128-130`). On main the admin's profile pages were blank; on develop they are HTTP 500 (B10, observed 2026-11-16), and the admin cannot log in even with a correct hash (A2).
- **Latent defect:**
  - Entity fields are primitives (`entities/UserEntity.java:13`), while the metadata marks them nullable (`metadata/impl/UserEntityMetadata.java:30`).
  - A JDBC-conformant driver returns null here. Connector/J does so from **8.0.17** on (release note Bug #29446100, confirmed in bytecode; `doc/dependencies.md` §2). The setter would then throw an NPE for every user row with a NULL `u_ui_id`.
- **Dead check:** the "nullable" check on insert and update (`CriteriaInsertImpl.java:82`, `CriteriaUpdateImpl.java:86`) can never fire for primitive fields.
- **Fix:** use wrapper types (`Long`) for nullable columns, and do it before upgrading the driver.

**D3. Exceptions leak out of the checked hierarchy.** *Weakness.* **On develop: unchanged in the mapper; two actions add deliberate ones.**
- **After phase 3: partly fixed** (601ca5d). Invalid insert and update arguments (a null for a NOT NULL column, an unknown column, an id in the column set) raise `InvalidQueryException`, a `MapperException`, instead of `NullPointerException`. Still unchecked: `CriteriaBuilderException`, `NoSuchColumnException` and the `RuntimeException` of `BlogMetadata.entityTable`; `QueryException`, `TypedQueryException` and `EntityManagerException` are still unused.
- **After phases 1–2: partly fixed.** Actions wrap service exceptions in `ActionException` instead of `RuntimeException` (fb0266c). The mapper is unchanged, except that a value the executor cannot set is a `QueryExecutorException` naming the column (d30d998).
- **Unchecked exceptions thrown by the mapper:**
  - `NullPointerException` used for validation (`CriteriaInsertImpl.java:69,83`, `CriteriaUpdateImpl.java:75,87`);
  - `CriteriaBuilderException` and `NoSuchColumnException`;
  - a plain `RuntimeException` (`BlogMetadata.java:52`).
- All of them pass through every `catch (MapperException)` and become 500s (see B1). `SendPostAction.java:102` and `SendCommentAction.java:62` now also rethrow everything as `RuntimeException`.
- `MapperException` is not a parent class of the other mapper exceptions.
- `QueryException`, `TypedQueryException` and `EntityManagerException` are never used.

**D4. The criteria API is already too limited for the queries the app needs.** *Weakness.* **On develop: changed in form (more raw SQL).**
- **After phase 5 part 1: changed in form** (8424e22). The list queries need joins, `AND`/`OR`, `IN`, `LIKE`, `LIMIT`/`OFFSET` and `COUNT`, so they are raw SQL that `PostRepositoryImpl.where` builds from a `repository.PostFilter`, every value a parameter. The mapper's raw-SQL path needs a `Table` to read rows into, so joined and counted rows are mapped by read-only projection tables (`metadata.impl.ProjectionTable`: `PostRowMetadata`, `PostTagRowMetadata`, `CountRowMetadata`, registered in `BlogMetadata` with `PostRow`, `PostTagRow` and `CountRow`). The four list finders of `PostRepository` (one criteria, three raw SQL) (`getLatestPost`, `getByTag`, `getByCategorySlug`, `getPublishedByUserId`) were replaced by `getPage` and `count`; the criteria API itself is unchanged.
- A criteria query holds one WHERE clause, supports only equality (`CriteriaSelectImpl.java:58-61`, `CriteriaBuilder.java:13`), and can add one ORDER BY. Develop's feed query uses both (`PostRepositoryImpl.java:126-129`).
- There is no AND, OR, IN, LIKE, LIMIT, COUNT or join.
- 11 of the 19 database-backed custom repository methods use raw SQL (on main: 7 of 15). They include two-condition queries on a single table (`PostRepositoryImpl.java:66-67`, `PostCommentRepositoryImpl.java:71-73`) and a single-table equality lookup that the criteria API could express (`PostRepositoryImpl.getBySlug`, `:77-79`).

**D5. API traps.** *Taste, but they will mislead the next maintainer.* **On develop: unchanged.**
- **After phase 3: changed in form.** `CompositionRoot` builds its own `EntityManagerFactoryImpl` (ef513b4), so the cached `EntityManagerFactoryImpl.newInstance(pool)` is no longer called by the application; it and `QueryExecutorImpl.newInstance(pool)` (still used by a constructor of `EntityManagerImpl`) keep the argument-ignoring cache. `UserInfoService` is no longer used by any production class (ef513b4). The other traps are unchanged.
- **`createQuery(...)` executes immediately** (`EntityManagerImpl.java:104-126`), unlike the JPA method it imitates.
- **`select(CriteriaSelect)` ignores its argument** (`CriteriaSelectImpl.java:82-85`).
- **`newInstance(pool)` returns a cached singleton** and ignores the argument on later calls (`EntityManagerFactoryImpl.java:19-28`, `QueryExecutorImpl.java:29-38`).
- **Dead or buggy code:**
  - The top-level `mapper/impl/StatementPatternComparator.java` is never used; the bytecode shows the anonymous comparators extend `AbstractRoot$StatementPatternComparator`.
  - `EntryImpl.addAllObject` adds the whole collection as one element (`:38-40`).
  - `AbstractRoot.listValues` would throw an NPE on clause entries (`:27-33`).
  - Neither of those two methods is called.
- **After phase 7 part 1: fixed, except the two documented traps** (fd7c094, 6ee8dc2, 5530f63..d76ffa8). The cached `newInstance` factories of `EntityManagerFactoryImpl`, `QueryExecutorImpl` and `CriteriaBuilderImpl` are gone with the `EntityManagerImpl(ConnectionPool)` constructor; the mapper keeps no static mutable state. The top-level `StatementPatternComparator`, `EntryImpl.addObject`, `addAllObject` and its `List` constructor, `AbstractRoot.listValues`, and the never-thrown `EntityManagerException`, `QueryException`, `TypedQueryException` and `AuthenticationException` are removed, as are `UserInfoService` (with its implementation and exception) and the service and repository methods no production code called: `PostService.getAll` (the last N+1 path), `UserService.update(User)` and `getByEmail`, `PostCommentService.getPostUserComment`, `save(comment, slug)` and `update`, `CategoryService.save` and `update`, `TagService.getAll`, `getPostTag`, `addPostTag`, both `save` and `update`, `TagRepository.add(String)` and `removePostTag`, `PostCommentRepository.getByPostIdAndUserLogin`. `createQuery` still executes at once and `select(CriteriaSelect)` still ignores its argument; both are documented in `CLAUDE.md`.

**D6. The metadata classes are boilerplate and stringly typed.** *Taste or weakness.* **On develop: unchanged.**
- The seven `metadata/impl/*Metadata` classes (584 lines in total) differ only in their static maps.
- They use raw types, e.g. `Map<String, Field>` (`PostEntityMetadata.java:21`).
- Column names are strings checked only when a request runs, so a typo becomes a 500.
- **Fix:** one generic table-definition builder plus column constants would remove most of this.
- **After phase 7 part 1: fixed** (261853a). `metadata.TableBuilder` builds every table, the seven of the schema and the six projections, from explicit getter and setter references with typed `id`, `column` and `nullable` steps; `BlogMetadata` holds the thirteen definitions (`BlogMetadata` and `TableBuilder`, 420 lines with their Javadoc, in place of 16 files and about 830 lines), and `metadata/impl` is gone. Column order is the order of definition. The six columns that repositories name in criteria queries are constants in `BlogMetadata`. `BlogMetadataTest` is stricter: it also checks the ids and that every projection column exists in `create.sql` or is computed.

**D7. `UserRoleRepositoryImpl` bypasses the database.** *Weakness.* **On develop: unchanged.**
- **After phase 3: fixed** (420ee1e). `getByRole` is a criteria query on `ur_role` and `find` is the inherited lookup by id; `UserRoleRepositoryImplIT` shows that a role added to the table is found.
- `find` and `getByRole` read a hardcoded map (`:15-21`, `:40-53`) that duplicates `create.sql:89-91`.
- The inherited `getAll` reads the real table, so the two can disagree.
- It also makes the catch at `UserServiceImpl.java:138-140` unreachable.

*Thread safety is fine.* Criteria objects are created per call, and the builder, metadata and comparators are immutable after class initialisation.

**Keep or replace the mapper?** The repository interfaces are a good seam, so this can be decided one repository at a time without services noticing.
- **Replace the pool now** with HikariCP or a Tomcat JNDI DataSource. It is the riskiest code and the least instructive to own.
- **For the query layer** (`mapper` is 56 files and 1,916 lines, much of it exception boilerplate), the choice depends on the goal:
  - **If the goal is learning to build a persistence layer:** keep it. Fix C1, C3, C4, D1, D2 and D3, all of which sit inside `mapper/impl`. Stop extending the criteria API and write anything beyond a one-table equality lookup as raw SQL with `QueryUtils.cols`.
  - **If the goal is a working blog:** move repositories one at a time to plain JDBC with a small row-mapper helper, or to Jdbi or Commons DbUtils. Those are small libraries, not frameworks, and they support transactions.
- **A Spring Boot or JPA rewrite is not worth it here.**
  - The app is about 6,200 lines of Java, and its layering already matches what a framework would impose.
  - The missing pieces (wiring, transactions, pooling) can be added with a startup listener, a small thread-bound transaction helper and HikariCP, without throwing away the learning purpose.

*Owner decision (2026-11-16, `doc/plan.md` §2, decision 1): this is a learning project, so both the hand-written pool and the `mapper` are kept and improved in place. No pooling library is added; the pool fixes are in plan phase 2.*

### E. Layering, wiring, singletons

**E1. Object construction is scattered, and the web layer starts the persistence layer.** *Weakness.* **On develop: unchanged.**
- **After phase 3: fixed** (78cb56f, d645846, 76f6270). `CompositionRoot.buildActionFactory(pool)` builds repositories, services and actions in order with constructor injection, and `PersistenceListener` stores the action factory in the `ServletContext`; `initRepository` and the static entity-manager factory are gone.
- **After phase 2: first half done** (ae07432). `PersistenceListener` builds the pool, gives it to the repositories through `AbstractBaseRepository.initRepository(pool)` and closes everything at shutdown; `Controller.init` no longer starts persistence. Repositories, services and actions are still singletons (plan phase 3).
- `Controller.java:25` calls `AbstractBaseRepository.initRepository`, which builds the pool and the entity-manager factory from concrete classes (`:27-34`).
- Each repository's field initializer reads the static `factory` (`:36`). Building any repository before `Controller.init()` therefore throws an NPE.
- Nothing shuts any of this down.
- **Fix:** a `ServletContextListener` that:
  - builds pool, entity manager, repositories, services and actions in order;
  - stores the action factory in the `ServletContext`;
  - closes everything in `contextDestroyed`.

**E2. The interface/implementation split allows no substitution.** *Weakness, mainly for testing.* **On develop: unchanged.**
- **After phase 3: fixed** (d645846, 76f6270). Every action, service and repository receives its dependencies as interfaces through its constructor; services are tested against in-memory fakes (b97259d, 92ed98e) and, with the real repositories, against MySQL.
- **After phase 2: changed in form.** The pool takes a `ConnectionFactory` (503a917) and `QueryExecutorImpl` has a package-private constructor (d30d998), which the pool and executor tests use; services still cannot be tested without MySQL.
- Actions import service implementations directly (`PostServiceImpl` six times, `UserServiceImpl` six times, and `CategoryServiceImpl`, `TagServiceImpl` and `PostCommentServiceImpl` once each), and services import repository implementations.
- `UserServiceImpl.java:61` creates `new AuthenticationUtilImpl()`.
- So no service can be tested without a live MySQL. The constructor injection proposed in E1 solves this.

**E3. Double-checked locking without `volatile`.** *Weakness, not an active bug.* **On develop: changed in form.**
- **After phase 3: no longer applicable** (78cb56f..76f6270). The singletons of actions, services and repositories are gone; every object is built once by `CompositionRoot` before any request thread exists and published through the `ServletContext`. The mapper's cached `newInstance` factories (D5) remained until phase 7 part 1 removed them (fd7c094).
- The pattern appears in every singleton, e.g. `PostServiceImpl.java:40-49`.
- Actions and services hold only `final` fields, which makes them safe even if published without proper synchronization.
- Repositories (non-final `entityManager`, `AbstractBaseRepository.java:36`) and `EntityManagerImpl` (`:24-25`) are not protected that way.
- In practice every singleton is built inside `Controller.init()`, via the `ActionFactoryImpl` constructor (`:32-47`), before any request thread exists. On develop there are no longer any exceptions: `CategoryServiceImpl` is now reached through `SendPostAction`, and `JoinAction` is gone. The code is still safe only by accident of construction order.
- `ActionFactoryImpl.java:19-28` now uses the same double-checked pattern as the rest; `BlogMetadata.java:40-44` still does not lock at all. Two new actions lock on another class's monitor, copied from a neighbour (`LogoutAction.java:16` on `LoginAction.class`, `SendCommentAction.java:24` on `SendPostAction.class`); harmless, but misleading.
- **Fix:** E1 removes the need; otherwise use the holder-class idiom.

**E4. Service dependencies are inconsistent.** *Taste now; a weakness once transactions exist.* **On develop: changed in form.**
- **After phase 3: fixed** (ef513b4, f65a3e9, 343fcfa). The rule: services write through repositories, and work run in a transaction calls repositories only (one exception type); a service may read through another service (`PostServiceImpl` reads comments through `PostCommentService`). `UserServiceImpl` now uses `UserInfoRepository` instead of `UserInfoService`, and `PostServiceImpl` uses `TagRepository` instead of `TagService`. As transactions are bound to the thread, a service called inside another's transaction would join it anyway.
- `PostServiceImpl.java:58-65` uses two services (comments, tags) and two other entities' repositories (users, categories). `PostCommentServiceImpl.java:41-44` now also uses `PostRepository`.
- `SendPostAction.java:46-50` uses three services.
- With transactions, service-to-service calls must share one connection, so pick one rule.
- `CategoryServiceImpl` is now used (`SendPostAction.java:48,80`).

**E5. The entity/DTO split is inconsistent and lossy.** *Weakness.* **On develop: unchanged.**
- **After phase 3: partly fixed.** `User` no longer carries the hash (98db038, A8); `User.posts` is still unused, and `getWithUserComment` still builds partial `Post`s.
- There are three entity classes, while four DTOs double as persisted types (`BlogMetadata.java:31-37`).
- Hand-built partial DTOs cause view bugs (B3 on main; `getWithUserComment` still builds posts with only title, slug and comments, `PostServiceImpl.java:108-112`).
- `User` carries the password hash (A8) and an unused `posts` list (`dto/User.java:16`).
- `Post.tags` became a `List<String>` on develop (`dto/Post.java:25`), so the view no longer sees tag ids.

**E6. Per-entity checked exception subclasses add nothing.** *Taste.* **On develop: changed in form.** Actions now log them with Log4j (`LOGGER.error(e)`, 11 call sites) and then, in seven actions, crash on a null `Optional` (B10), while the unchecked exceptions crash the request directly.
- **After phase 3: unchanged.** Phase 3 added two subclasses that do carry meaning: `DuplicateKeyException` (a `RepositoryException`, 61abac1) and `UserHasContentException` (a `UserServiceException`, ef513b4).
- **After phase 1: changed in form** (fb0266c). Actions wrap service exceptions in `ActionException`, the controller logs each failure once with the request, and no `LOGGER.error(e)` remains.

### F. Data model and seed data

**F1. The seed script aborts, so a fresh install has no posts.** *Defect, high (functional).* **On develop: unchanged** (`create.sql` is identical).
- **After phase 1: fixed** (e28a6a4). Observed on MySQL 8.4.13 (2026-11-16, by hand and through Docker Compose): no errors or warnings; 6 users, 6 `user_info` rows, 3 roles, 3 categories, 4 posts, 3 comments, 22 tags and 8 `post_tag` rows.
- **First failure:**
  - The posts reference users 2 to 5 (`create.sql:119,124,129,135`), but only user 1 is inserted (`:102-103`).
  - The foreign key at `:52` rejects the first post insert at `:118`, and the `mysql` client stops there unless run with `--force`.
  - So no post, comment, tag or post_tag row loads.
- **Second failure:** fix that, and the next insert breaks too. Line `:125` contains an unescaped apostrophe (`'Let's`), which is a syntax error.
- **Result:** the running app shows only "Some error happened. No posts...".
- **Observed (2026-11-16, MySQL 8.4.13):** the script stops with ERROR 1452 at line 118. With `--force` it also reports ERROR 1064 for the statement starting at line 123 (the apostrophe is on line 125), and ends with 3 roles, 1 user (the admin, `u_ui_id` NULL), 3 categories, 22 tags and no posts, comments or `post_tag` rows. The home page of that install is HTTP 200 with the no-posts text.

**F2. Constraints contradict what the code assumes.** *Defect.* **On develop: changed in form (the comment constraint is now reachable; the duplicate-tag insert is fixed).**
- **After phase 3: fixed, except the login as comment author** (7e0d349, 61abac1). `getPostWithUserComment` lists each post once (an `IN` subquery), newest first; `c_slug` and `t_title` are `UNIQUE`, the second "C" tag is gone from the seed, and a taken slug or title is a `ValidationException` in the services. The comment author is still a login string; `UserService.update` now renames a user's comments in the same transaction when the login changes (ef513b4).
- **After phase 1: partly fixed.** `pc_u_login` is no longer UNIQUE, and a second comment by the same user is seeded (e28a6a4). Still open: `DISTINCT` in `getPostWithUserComment`, unique `c_slug` and `t_title`, the duplicate "C" tag, and the login string as the comment's author.
- **`pc_u_login UNIQUE` (`:63`)** allows one comment per user in the whole system.
  - On develop the comment form reaches it: a user's second comment anywhere fails at the database, and `SendCommentAction.java:60-62` turns that into HTTP 500. **Observed (2026-11-16):** the first comment saved; the second was HTTP 500 "Duplicate entry … for key 'post_comment.pc_u_login'".
  - When it is fixed, `getPostWithUserComment` (`PostRepositoryImpl.java:110-118`) will return a post once per comment, and `PostServiceImpl.java:107-112` then loads all of that user's comments for each duplicate. Add `DISTINCT`.
- **`c_slug` (`:38`) and `t_title` (`:73`) are used as URL identifiers but are not unique.**
  - The seed already contains two "C" tags (`:155-156`).
  - Fixed on develop: tags are looked up by title before being created (`TagServiceImpl.java:96-98`). With duplicate titles, `getSingleResult` returns the first row (`QueryExecutorImpl.java:163-165`), and the same holds for categories by slug.
- **Comment authors are a login string with no foreign key**, so renaming a user orphans their comments.

**F3. Deletes and inserts that cannot succeed.** *Defect, latent for the deletes.* **On develop: partly fixed (the insert).**
- **After phase 3: fixed for posts, tags and users** (343fcfa, 49d1b2f, ef513b4). Deleting a post removes its comments and tag links first, in one transaction; deleting a tag removes its links first. A user who has posts or comments is not deleted: `UserService.delete` throws `UserHasContentException` and deletes nothing (cascading would delete other users' comments on those posts; keeping the content would leave it without an author). A user without content loses the `user` row, then the `user_info` row, atomically. Still open: deleting a category that posts use is refused by the foreign key and ends as a `CategoryServiceException` (a 500 once a screen calls it, plan phase 5). **After phase 5 part 2: fixed** (10ae8be): `AbstractBaseRepository.removeById` translates MySQL error 1451 into `RowInUseException`, `CategoryService.delete` reports it as `CategoryInUseException`, and the admin page says that posts use the category; observed on MySQL and at runtime. `PostService.update` updates in place (e02aec7).
- **Deletes (unchanged):** `ON DELETE NO ACTION` on `post_comment` and `post_tag` (`:66-68`, `:83-85`) means:
  - `PostServiceImpl.delete` (`:212-220`) fails for any post with comments or tags;
  - `UserServiceImpl.delete` (`:206-216`) fails for any user with posts.
- **Inserts (fixed on develop):** `PostServiceImpl.save` now sets `createdAt`, and `publishedAt` when the post is published (`:196-202`). `p_createdAt` is NOT NULL (`create.sql:49`, `PostEntityMetadata.java:33`). **Observed (2026-11-16):** logged in, `sendPost` saved a published post, created its two tags and linked them.
- **Reachability:** the write calls from actions are now `registrate` (`SignInAction.java:63`), `PostService.save` (`SendPostAction.java:94`) and `PostCommentService.save` (`SendCommentAction.java:54`). No action deletes anything.

**F4. Unpublished posts are public, and there is no ordering or pagination.** *Defect.* **On develop: partly fixed.**
- **After phase 4 part 2: fixed for drafts** (4a545ec, faf79d1, 13434f5). `security.PostVisibility` says who may see a post: everyone if it is published, otherwise its author and admins. The post page, `sendComment`, `editPost`, `updatePost` and `deletePost` answer anyone else with 404, not 403, so a draft's existence is not revealed; the user's "Comments" tab lists a commented draft only for those viewers (`getPostWithUserComment` itself still returns drafts, and the action filters). `getBySlug` itself still does not filter: the rule is applied in the actions. **Observed (2026-11-25):** another writer, a `user` and an anonymous reader got 404 for a draft's page, for commenting on it and for editing it; its author and the admin opened it. Pagination is still open (phase 5).
- **After phase 5 part 1: fixed** (8424e22): every list is paginated, ten posts a page; and a scheduled post (published, dated later) is hidden like a draft until its date (546e94b).
- **After phase 1: partly fixed** (20fdb02): every list is newest first. Still open: `getBySlug` shows a draft to anyone who knows its slug (`PostRepositoryImpl.java:77-83`), and there is no pagination.
- **Fixed on develop:**
  - the feed reads only published posts, newest first (`PostRepositoryImpl.getLatestPost`, `:120-133`, used by `DefaultAction.java:45`);
  - category and tag lists read only published posts (`:90`, `:101-102`);
  - another user's post list reads only published posts (`getPublishedByUserId`, `:62-72`, chosen at `UserPostAction.java:66-69`).
- **Still open:**
  - `getBySlug` (`:74-83`) does not filter, so anyone who knows a draft's slug can read it; `getPostWithUserComment` (`:109-118`) does not filter either;
  - category and tag lists are ordered oldest first (`ORDER BY post.p_publishedAt`, ascending, `:90,102`), and the user's own list has no ORDER BY (`:55`);
  - there is no pagination anywhere.
- *(On main, the review said "no ordering"; in fact the category and tag lists were already ordered, oldest first.)*

**F5. Schema hygiene.** *Taste or weakness.* **On develop: unchanged.**
- **After phases 1–2: mostly fixed.** The schema is `utf8mb4` and loads without warnings (e28a6a4), and `p_published` is not nullable in the metadata either (5d2ee8b). Every primary key is still also declared `UNIQUE`.
- `utf8` (`:3-4`) is MySQL's 3-byte variant and cannot store emoji; use `utf8mb4`.
- Every primary key is also declared `UNIQUE` (`:9,14,21,36,42,61,72`), which creates a redundant second index.
- `p_published` is nullable in the metadata (`PostEntityMetadata.java:31`) but NOT NULL in the schema (`create.sql:47`).
- **Observed (2026-11-16):** MySQL 8.4.13 answers `create.sql` with deprecation warnings 3719 (`utf8` is an alias of `utf8mb3`), 3778 (the `utf8mb3` collation) and 1681 (integer display width, from `TINYINT(1)`).

**F6. Saving a post depends on a hand-typed, unique slug, and duplicates end in HTTP 500.** *New on develop. Defect.*
- **After phase 4 part 1: fixed** (430d9cd, 23eb6fa, d674fb4). The slug field is gone: `PostService.save` makes the slug from the title (`SlugUtil`: Cyrillic transliterated, lower-case ASCII and hyphens, at most 80 characters) and appends `-2`, `-3`, … while it is taken. A taken title is `TitleTakenException`, shown as its own message; a blank title or one over 75 characters is a validation error. **Observed (2026-11-25, curl against Tomcat 9.0.123 and MySQL 8.4.13):** "Пулы соединений: как это работает?" got the slug `puly-soedineniy-kak-eto-rabotaet`, the same title again came back with "A post with this title already exists." and the typed fields, and "Пулы соединений - как это работает" got `…-rabotaet-2`.
- **After phase 3: partly fixed** (61abac1, f65a3e9). A taken title or slug, an empty title or slug and a missing category are `ValidationException`s, so the editor shows its form again (with the generic "invalid data") instead of a 500. **Observed (2026-11-25):** a second post with a taken slug came back to the form with nothing stored. Still open: slug generation and a specific message (plan phase 4).
- The editor asks the author for a slug in an optional field (`postWrite.jsp:50-52`), and nothing generates one.
- `p_slug` is `NOT NULL UNIQUE` and `p_title` is `UNIQUE` (`create.sql:45-46`). No code checks either before inserting; `PostRepository.getByTitle` exists but is unused.
- **Consequences:**
  - The first post saved with an empty slug is stored with `p_slug = ''`. Its links (`postSlug=`) fail validation (`PostServiceImpl.java:160`) and show the generic error page.
  - Any later post with an empty slug, a taken slug or a taken title violates a unique key and ends in HTTP 500 (B1).
  - Over-long titles or slugs (75 and 100 characters, `create.sql:45-46`) are not checked either. **Inferred:** MySQL's default strict mode rejects them, giving another 500.
- **Fix:** generate the slug from the title (with Cyrillic transliteration), check both for uniqueness, and report conflicts on the form (`doc/features.md` U3).

### G. Performance

**G1. N+1 queries, extra round trips per query, and no pagination.** *Weakness; fine at seed-data scale.* **On develop: unchanged; lines moved.**
- **After phase 5 part 1: fixed for every post list** (8424e22). The feed, category, tag, user-post and search lists show ten posts a page and cost three statements whatever the page size: `PostRepository.count`, `getPage` (one join of `post`, `user` and `category`, `LIMIT ? OFFSET ?`, the body cut to 2000 characters with `LEFT`), and `TagRepository.getByPostIds` (one `IN (…)` query); a page past the last costs only the count. Before, a list of N posts cost 1 + 3N (13 for the seed's four posts, 79 for 26). `PostServiceImplIT.testEveryListPageCostsThreeStatementsWhateverItsSize` counts the statements prepared on the pool's connections on MySQL; the unit tests count the repository calls. Still N+1: the "Comments" tab (`PostServiceImpl.getWithUserComment`: author and comments per post) and the unused `PostService.getAll`. **After phase 5 part 2:** the "Comments" tab costs two statements (ad335f5; the posts with their authors from the list join, and all of the user's comments in one query), counted on MySQL by `PostServiceImplIT`; comments are listed oldest first explicitly (`ORDER BY pc_publishedAt, pc_id`, a760438). Left: the unused `PostService.getAll`, and one extra statement per request of a logged-in user for `AccountCheck` (a primary-key join). The `isValid` round trip per lent connection remains (one per statement).
- **After phase 7 part 3: four statements per list page, plus three for the sidebar.** Each card shows its number of comments, read for the whole page with `pc_p_id IN (…) GROUP BY pc_p_id` (`PostCommentRepository.countByPostIds`); related posts are one more `getPage`; the sidebar (categories, popular tags, months, with counts) is three grouped queries per reading page, deliberately not cached (`doc/arch.md` §4). Measured on Tomcat with MySQL's `Com_select`: the feed 7 SELECTs, a post page 9, whatever the number of posts or comments. `PostServiceImplIT` counts the list pages (4), the archive (4), related posts (1) and the sidebar (3).
- **After phase 2: changed.** The `SET autocommit=0` and `COMMIT` around every statement are gone (d30d998), but lending an idle connection now costs one `isValid` round trip (cd467cc). The N+1 queries remain.
- Every list page runs 1 + 3N queries: the post rows, then author, category and tags for each post (`PostServiceImpl.java:88-93,236-240`).
- Each of those queries also sends `SET autocommit=0` and `COMMIT` (`QueryExecutorImpl.java:46,51`).
- Full post bodies are loaded and then shortened in the JSP (`post.jspf:49`).
- Saving a post adds one or two queries per tag (`TagServiceImpl.java:96-100`).
- **Fix:**
  - one join for post, author and category;
  - one `IN (...)` query for tags;
  - LIMIT/OFFSET for pagination.

**G2. A post published a moment ago is missing from the lists.** *Defect, low.* **New in phase 5 part 1; fixed (546e94b).**
- The DATETIME columns hold whole seconds, and MySQL rounds a fractional value to the nearest second. A post saved at 12:00:00.7 was stored as 12:00:01, so a list asked for at 12:00:00.8 with `p_publishedAt <= ?` (scheduled publishing) left it out for up to half a second. Found by `PostServiceImplIT`, which saved posts and listed them at once.
- **Fix:** `PostServiceImpl.now()` cuts the clock's time to whole seconds, for the dates it stores and for the time it compares with.

**G3. A comment sent while its author's login changes can keep the old login.** *Defect, low.* **New in phase 5 part 2; fixed in phase 7 part 2 (dcaea14).**
- Comments name their author by login (`pc_u_login`). `UserService.changeAccount` renames the user's comments in the transaction that changes the login, and `AccountCheck` gives the session the new login at the start of the next request. A `sendComment` request that started before the change commits still carries the old login and inserts its comment after the rename (`PostCommentServiceImpl.save0`, `SendCommentAction`), so the comment keeps a login that no user has: it shows, but its author can no longer delete it, and the "Comments" tab misses it.
- Needs two requests of the same user within milliseconds; not observed.
- **Fix:** refer to the author by user id (`pc_u_id`, a schema change), which also removes the rename.
- **Fixed** (dcaea14): `post_comment.pc_u_id` (NOT NULL, indexed, a foreign key to `user.u_id`) replaces `pc_u_login`; comments are read with their author's login in one join (`PostCommentRow`), a login change updates only the `user` row (`updateUserLogin` is gone), deleting a comment compares user ids, and the Comments tab selects by user id in the same two queries. A comment stored after a login change committed still belongs to its author (`UserServiceImplIT`), and the foreign key now also refuses deleting a user who has comments. **Observed (2026-11-30)** on Tomcat: after Andrey2008 renamed himself Andrey in the settings, his new and old comments showed "Andrey", the Comments tab listed all three, and he deleted his own comment.

**G4. A renamed seeded category keeps its translated name.** *Weakness, low.* **New in phase 5 part 2; fixed in phase 7 part 2 (b0023c9).**
- The navbar, the cards and the editor name a category by the key `blog.category.<slug>` when the bundles have it, else by its stored title (`format:category`). The seed's three categories have keys, so renaming "Development" in the admin area changes nothing visible; new categories have no key and show their one-language title. The admin page says so next to the list.
- **Fix:** per-language titles in the database (a `c_title_ru` column, `features.md` U10), or drop the keys once the titles are edited in the admin area.
- **Fixed** (b0023c9; owner decision 7 in `plan.md` §2): `category` has `c_title_en` and `c_title_ru`, both NOT NULL and each unique, and the `blog.category.*` keys are gone. `format:category` (and `Category.titleIn`) shows the title of the page's language everywhere; the RSS feed uses the English one. The admin area creates a category with both titles and renames either in one row form. **Observed (2026-11-30):** a category created as Travel / Путешествия and renamed to Trips, then Поездки, showed under the right title in the editor's select in each language; a Russian title taken by another category was refused with a notice naming it.

### H. Build, configuration, operations

*The POM is described as it is on develop (`git show 28e5c76:pom.xml`), i.e. at the start of phase 0. Each finding ends with what the phase 0 POM (commit 3f4978e) changed.*

**H1. The whole Java EE 8 API is bundled into the WAR.** *Weakness.* **On develop: unchanged. After phase 0: fixed.**
- **`javaee-api:8.0.1`** is in compile scope (`pom.xml:28-32`):
  - it puts 2 MB and 2,405 entries (Servlet 4.0, JPA, JSF, JAX-RS, EL, JSTL APIs) into `WEB-INF/lib`, and its POM also pulls `javax.mail` 1.6.2 and `activation` 1.1 (another 0.7 MB);
  - it sits ahead of the provided `servlet-api:3.1.0` on the compile classpath, so code can compile against Servlet 4.0 while `web.xml` declares 3.1. Nothing uses a Servlet 4.0-only API today.
- **`org.glassfish:javax.el:3.0.0`** (`:50-54`) bundles a second Expression Language implementation, and a third copy of the `javax.el` API.
- **Runtime effect on Tomcat 9:** Tomcat loads `javax.servlet` and `javax.el` from the container and uses its own EL implementation; the bundled GlassFish one has no service registration and is dead code (checked in the jar and in Tomcat's class-loader source; not run; `doc/dependencies.md` §7).
- **Fix:** remove both, **and** stop the JSTL API from leaking two more API jars: `jakarta.servlet.jsp.jstl-api` 1.2.4 (pulled in by the JSTL implementation) declares `jakarta.servlet-api` 4.0.2 and `jakarta.el-api` 3.0.2 in compile scope. Pin the JSTL API to 1.2.7, or add exclusions (`doc/dependencies.md` §6).
- **Phase 0:** done exactly so. The develop WAR had 14 jars (13,089,261 bytes); the phase 0 WAR has 9 (10,619,484 bytes) and no Servlet or EL API jar (observed in the built WAR).

**H2. Old dependencies.** *Weakness.* **On develop: unchanged; Log4j added (H5). After phase 0: partly fixed.**
- **After phase 2: fixed** (de8d0db): `com.mysql:mysql-connector-j` 26.10.0 in `runtime` scope, without `protobuf-java`; it supports MySQL 8.4 and later and Java 8 or later. The Connector/J and protobuf CVEs listed above concern versions the project no longer uses.
- `mysql-connector-java 8.0.16` dates from 2019 and has moved to `com.mysql:mysql-connector-j`.
  - It is in range of five Connector/J CVEs: CVE-2020-2934, CVE-2021-2471 (≤ 8.0.26), CVE-2022-21363 (≤ 8.0.27), CVE-2023-21971 and CVE-2023-22102 (8.3 High). Its transitive `protobuf-java` 3.6.1 is in range of five more. None is practically reachable here (`doc/dependencies.md` §2).
  - Upgrade only after fixing D2: the NULL behaviour changes at exactly 8.0.17.
- `commons-lang3 3.3.2` and `junit 3.8.1` are old (2014, 2005).
- `tomcat7-maven-plugin 2.2` (unreleased since 2013) is fine for deploying to an external Tomcat 8+, but its embedded `tomcat7:run` only supports Servlet 3.0. **After phase 6 part 1: removed** (6e6f33c). It still deployed to a Tomcat 11.0.29 manager (observed); Cargo's `tomcat11x` remote deployer (`cargo:redeploy@manager`) does it now.
- **Phase 0:** commons-lang3 is 3.21.0 and JUnit is JUnit Jupiter 5.14.4. The driver stays at 8.0.16, now in `runtime` scope, until D2 is fixed in phase 2. **Observed (2026-11-16):** Connector/J 8.0.16 connects to MySQL 8.4.13 (`caching_sha2_password` over TLS), and `tomcat7:redeploy` works against a Tomcat 9.0.123 manager. The plugin is kept for deploy only; local runs use Cargo.

**H3. Configuration is baked into the WAR.** *Weakness.* **On develop: unchanged.**
- **After phases 1–2: fixed.** The URL sets the time zone and the character encoding (5cec53c, de8d0db); a missing file is a clear error (503a917); every setting can be overridden by a `BLOG_DB_*` environment variable, so credentials need no rebuild (7d51f2f). The log path is fixed (a8cdd0b).
- `db.properties` is read from the classpath (`ConnectionPoolFactory.java:40-42`), so changing credentials needs a rebuild.
- A missing file causes an NPE instead of a clear error (`:17-19`).
- The JDBC URL sets neither `serverTimezone` nor `characterEncoding` (`db.properties:2`). With Connector/J 8.0.16 that means:
  - the connection character set follows the server's `character_set_server`, which is `utf8mb4` by default on MySQL 8.x, so Cyrillic is safe there but not on a `latin1` server;
  - a server time zone the driver does not recognise prevents connecting at all (fixed in 8.0.23) (`doc/stack.md` §3.4).
- `log4j2.xml:4` hardcodes a Windows log directory (H5).

**H4. No tests, and logging only partly in place.** *Weakness.* **On develop: partly fixed (logging). After phase 0: partly fixed (tests).**
- **After phase 3: fixed.** 250 unit tests (services on in-memory fakes, the transaction wrapper, `SendCommentAction`) and 78 integration tests that run the repositories and services against MySQL 8.4.13 (`./mvnw clean verify -Pit`, 22c00cb). The assertions phase 0 left out are in: the SET clause (983dcac), checked exceptions for invalid arguments (601ca5d) and the corrected messages (9007e2f).
- **After phases 1–2: partly fixed.** 110 JUnit 5 tests (68 after phase 1; phase 2 added the pool, executor, metadata-against-schema and settings tests), still without a database and without service or repository tests. No `System.out`, `printStackTrace` or message-less `LOGGER.error(e)` remains (aba1c02, fb0266c).
- Develop has no `src/test`. Phase 0 added 32 JUnit 5 tests that need no database: the SQL text built by the four criteria classes, `QueryUtils`, `PredicateImpl` and `ValidationUtil`. They deliberately do not assert known-wrong behaviour (the id in UPDATE's SET clause, D1; the NPEs for missing values, D3; the lax validation, A9; the typos "null refrence" and "zero legth" in `ValidationUtil.java:9,20`). There are no service or repository tests yet.
- Develop added Log4j 2 (`pom.xml:66-75`, `log4j2.xml`): 13 classes declare a `LOGGER`, with 11 `error` and 1 `warn` call. `printStackTrace` is gone; one `System.out` remains (`LocaleFilter.java:42`).
- The hard-wired singletons (E2) are what block unit tests.

**H5. Log4j 2.16.0 is a known-vulnerable version, and its configuration is machine-specific.** *New on develop. Weakness.* **After phase 0: the version is fixed; the configuration is not.**
- **After phase 1: the configuration is fixed** (a8cdd0b): the file is `${catalina.base}/logs/blog.log`. The pattern still references `%X{id}` and `%X{username}`, which nothing sets (`log4j2.xml:13`).
- **Version** (`pom.xml:66-75`, both `log4j-api` and `log4j-core` at 2.16.0, compile scope).
  - The Log4j security page (logging.apache.org, read 2026-11-16) lists eight Log4j 2 advisories whose ranges include 2.16.0. Six concern the two declared modules: `log4j-core` CVE-2021-45105 (fixed in 2.17.0), CVE-2021-44832 (fixed in 2.17.1), CVE-2025-68161 (2.25.3), CVE-2026-34477 and CVE-2026-34480 (2.25.4); `log4j-api` CVE-2026-49844 (2.25.5). The other two are in modules the project does not use (`log4j-1.2-api`, `log4j-layout-template-json`). OSV gives the same set, but attributes the `log4j-1.2-api` one to `log4j-core` as well.
  - **Exposure: none found.** 45105 needs a pattern with context lookups (`${ctx:…}`) and attacker-controlled Thread Context data; `log4j2.xml` uses `%X{…}` converters and the code never writes the Thread Context. 44832 needs an attacker who can change the configuration. The others concern the Socket appender, TLS settings, `XmlLayout`, the Log4j 1 bridge and `MapMessage` JSON, none of which is used. 2.16.0 already disables the Log4Shell lookups. Scanners still flag it.
  - The latest 2.x release is 2.26.1 (2026-06-29); neither the Log4j page nor OSV lists anything against it, and its `log4j-api` jar is Java 8 bytecode (checked).
  - **Phase 0** upgraded to 2.26.1, made `log4j-core` `runtime` scope and added `log4j-web` (3f4978e). **Phase 6 part 1** replaced `log4j-web` with `log4j-jakarta-web` 2.26.1, its `jakarta.servlet` twin (7e5d423).
- **Configuration (still open):**
  - `log4j2.xml:4` sets the log directory to `d:\study\training_by\apache-tomcat-9.0.58\logs`. **Observed (2026-11-16):** on Linux this creates a directory with that literal name, backslashes included, in Tomcat's working directory, with `application.log` inside. (The path also shows that the author ran Tomcat 9.0.58.)
  - The pattern references `%X{id}` and `%X{username}` (`:12`), which nothing sets.
  - `LOGGER.error(e)` passes only the exception, with no message.
- **Fix:** point the file appender at a path that works on any machine (for example under `${sys:catalina.base}/logs`), or log to the console and let Tomcat collect it.

**H6. A service imports a class from the JSTL jar's shaded Xalan.** *New on develop. Weakness, low.*
- **After phase 1: fixed** (52b1bc8).
- `PostServiceImpl.java:12` imports `com.oracle.wls.shaded.org.apache.xpath.functions.Function`, an internal class shaded into the JSTL 1.2.6 implementation. It is unused, as are the imports at `:8-9`.
- Because of it, the Java code compiles only with the JSTL implementation on the classpath (verified: `javac` fails with "package com.oracle.wls.shaded.org.apache.xpath.functions does not exist" without that jar).
- **Consequence:** replacing or upgrading the JSTL implementation (for the Jakarta migration, `doc/stack.md` §5.2) can break the build for no reason.
- **Fix:** delete the three unused imports.

**H7. Log4j stopped before the application's own listener.** *New in phase 2. Weakness; fixed.*
- `log4j-web` registers `Log4jServletContextListener` from its `ServletContainerInitializer`, and Tomcat 9.0.123 adds it after the listeners declared in `web.xml`, so it is destroyed first. **Observed (2026-11-16):** the shutdown messages of `PersistenceListener` (pool closed, driver deregistered, cleanup thread stopped) were missing from the log, although the work was done.
- **Fixed** (ae07432): `web.xml` declares Log4j's listener first and sets `isLog4jAutoInitializationDisabled`, as the Log4j manual describes, and maps `Log4jServletFilter`; the messages now appear on every undeploy. **Phase 6 part 1:** the same declarations work with `log4j-jakarta-web` (same class names); observed on Tomcat 11.0.29 at shutdown.

**H8. The integration tests are opt-in, and the fakes only approximate MySQL.** *New in phase 3. Weakness, accepted.*
- `./mvnw clean verify` runs only the unit tests, so that it needs no Docker; the 78 `*IT` tests run only with `-Pit` (22c00cb), which needs the `docker` CLI and port 3307. A change can pass the default build and break them. **Fix:** run `-Pit` in CI (plan phase 6). **Phase 6 part 2: done** (7a0de86): the workflow's integration-test job runs `./mvnw -B clean verify -Pit` on every push and pull request; its commands passed in a container, and the first run on GitHub comes with the owner's push.
- The in-memory fakes store the objects they are given (a test that changes a returned object changes the "row"), check no foreign keys, and, for users and posts, compare logins, slugs and titles with case, while MySQL's `utf8mb4_unicode_ci` does not. The category and tag fakes do compare without case (61abac1). Behaviour that depends on these belongs in an integration test.
- **After phase 7 part 1: second half fixed** (154f8d7). `FakeUserRepository` finds logins and emails without case and refuses a taken one on add and update, `FakePostRepository` refuses a taken title or slug, and the comment and role fakes compare logins and roles without case too. `UserServiceImplTest.testGetByLoginOfUnknownUserGivesEmpty` no longer asserts that "Anna" is unknown; `testGetByLoginIgnoresCaseAsMySqlDoes` asserts the opposite, and `UserRepositoryImplIT` and `PostRepositoryImplIT` show the same on MySQL. The fakes still store the objects they are given and check no foreign keys.

**H9. Deeply nested Markdown overflowed the stack.** *Found in phase 6 part 1. Defect, low; fixed.*
- commonmark-java 0.21.0, kept for Java 8 (phase 5 part 1), parses and renders nested emphasis and image brackets recursively. **Observed (2026-11-29):** a post body of 20,000 nested `*` or `![` threw `StackOverflowError` in `Markdown.html`, so the post page answered 500. Only writers and admins write posts, which limits it to a nuisance.
- **Fixed** (948b629) by commonmark-java 0.32.0, which caps inline nesting at 100 levels (0.30.0); `MarkdownTest.testDeeplyNestedInputIsRenderedWithoutOverflowingTheStack` fails on 0.21.0 and passes now.

## 3. Roadmap

*Items marked "done on develop" need no work beyond what the findings above still list. `doc/plan.md` turns this roadmap into the working plan.*

**Stage 1: make the core loop work and close the identity hole.** About a day of local edits in roughly ten files. *Done in plan phase 1 (e28a6a4..52b1bc8).*
- Fix `create.sql`:
  - add the referenced users with `user_info` rows (including the admin's) and real bcrypt hashes;
  - escape the apostrophe;
  - drop `UNIQUE` on `pc_u_login` and add a plain index;
  - switch to `utf8mb4`.
- Fix `createNewPassword` to hash the password.
- `SignInAction`: set the session only on success and set `signin_failure` on failure — **done on develop**. Fix the form/action parameter mismatch instead (B8).
- Rotate the session id on login and sign-up. Add a logout action — **done on develop** (make it POST in stage 4).
- Use `c:out` for the login in the navbar.
- In the controller: catch-all error handling, a fallback for unknown actions, and `<error-page>` entries. Stop dereferencing null `Optional`s (B10).
- Add the 13 missing message keys (B9).
- Add a UTF-8 request-encoding filter.

*Why first:* nothing else can be exercised until users can register, log in and see posts. Any feature that trusts the session login inherits the weaknesses of A3–A5.

**Stage 2: make the persistence infrastructure safe.** One to two days, confined to `mapper/impl`, `pom.xml` and one new listener class. *Done in plan phase 2 (503a917..2b11202), with the pool fixed in place rather than replaced, and the D2 fix and the driver upgrade of stage 3 pulled forward.*
- Replace the pool with HikariCP or a JNDI DataSource. *Superseded by the owner's decision: fix the hand-written pool in place (`doc/plan.md` phase 2).*
- Rewrite `QueryExecutorImpl` with try-with-resources and autocommit on for single statements. This fixes C1, C3 and the hidden exceptions.
- Close the pool and deregister the driver when the app shuts down.
- Remove `javaee-api` and `javax.el` from the build (with the JSTL API pin of H1) — **done in phase 0**. Add a logging library — **done on develop** (Log4j 2), and upgraded in phase 0 (H5).

*Why second:* C1 is the most likely failure in any long-running deployment, and a correct executor is required before transactions.

**Stage 3: central construction, tests, transactions and mapper fixes.** Two to four days, mostly mechanical, across about 40 files.
- Construct everything in the listener and pass dependencies through constructors. This removes E1 to E3.
- Add JUnit 5 tests:
  - service tests against fake repositories;
  - repository tests against a real MySQL via Testcontainers. H2 in MySQL mode is faster but behaves differently. Testcontainers needs Docker.
- Add a small transaction helper that binds a connection to the current thread, and use it in `registrate`, `PostService.save` with its tags, and the deletes.
- Fix D1 and D2:
  - wrapper types for nullable columns — **done in phase 2** (5d2ee8b);
  - no id in the UPDATE's SET clause;
  - `PostService.update` calls `repository.update`;
  - `save` sets `createdAt` — **done on develop**.
- Then upgrade Connector/J — **done in phase 2** (de8d0db, 26.10.0).

*Why here:* write features need transactions and correct updates, and the tests protect this refactor.

**Stage 4: authorization and write features.** *Authorization, POST and CSRF, slugs and feedback, comments, editing and deleting were done in plan phase 4 part 1 (4d448c5..0b77620), with the check in the controller rather than in A10's filter; pagination and the rest follow.*
- Declare a required role per action and check it centrally (A10's filter is the natural place), reading roles from the database (replace D7's hardcoded map).
- Accept POST only for actions that change state, add CSRF tokens, and store the user id in the session.
- Implement `sendPost` — **saving is done on develop**; slug generation, uniqueness checks and feedback remain (F6, B11). Comments — **form done on develop**; profile settings remain.
- Filter out unpublished posts everywhere (partly done on develop, F4), order every list newest first, add pagination, and remove the N+1 queries.
- Add the unique constraints and cascades from F2 and F3.

**Stage 5: hygiene, any time after stage 2.**
- Replace the seven metadata classes with one generic builder, and delete dead code (including the three unused exceptions and the unused imports of H6).
- Move all UI strings into the message bundles, and fix the DOCTYPE order (**done in phase 1**, 0ac36f1).
- Replace the `/blog` redirect convention with a result type.
- Move configuration out of the WAR — **done in phase 2**: environment overrides (7d51f2f), `create.sql` no longer packaged (30f3756).

## 4. Corrections to `doc/arch.md` (applied)

This section listed twelve corrections to `doc/arch.md`. All were applied to `doc/arch.md` during the reconciliation with develop on 2026-11-16, in the form the develop code needs:
1. Seed data: `create.sql` aborts at the first post insert (§5).
2. Sign-up and the session: rewritten, since develop sets the session only on success (§3, §7).
3. `convertToUser`'s missing `throw` is unreachable; an unknown role id fails earlier, at `orElseThrow` (`UserServiceImpl.java:137`) (§7).
4. Executor: the permanent connection leak and the open transaction after every SELECT (§7).
5. Error handling covers checked exceptions only; unchecked ones and the null-`Optional` dereferences end in HTTP 500 (§6).
6. `UserRoleRepositoryImpl`'s hardcoded role map (§5).
7. Mapper: `createQuery` runs immediately; the nullable check applies to inserts and updates and throws `NullPointerException`; UPDATE includes the id; NULL numerics read as 0 (§5).
8. Conventions: no `volatile`; `newInstance()` singletons; `new AuthenticationUtilImpl()`; `Controller` reaches into the repository layer (§2).
9. Views: the prelude precedes the DOCTYPE; `login.jsp` and `signin.jsp` get `main.css` and include `base.jspf` twice (§3).
10. Actions table: rewritten for develop's fourteen action keys (§3).
11. Service layer: exactly 1 + 3N queries per list plus one comments query on the detail page. "`CategoryService` is never used" no longer applies (§4).
12. Spec levels: Servlet 4.0 first on the compile classpath; the code needs only Servlet 3.0, JSP 2.1 and EL 2.1 (§1).

## 5. Not reviewed or not verifiable

- **What was run.** The review itself ran nothing. The phase 0 work then ran the app (Tomcat 9.0.123 via Cargo, JDK 25.0.4.1, MySQL 8.4.13, Connector/J 8.0.16) and confirmed the findings listed at the top of section 2. Phases 1 and 2 ran it again after each change; phase 2 used MySQL 8.4.13 in Docker Compose (Docker Engine 29.10.0, Compose v5.7.1) and Connector/J 26.10.0, and observed the pool and lifecycle fixes as recorded under C1–C6.
  - Still reasoned only from the code: the D1 updates (no UI path calls them), the delete failures of F3, and every finding not listed as observed. C2 is covered by unit tests and by the observed recovery after MySQL restarts, not by a reproduction of the old defect.
  - Library behaviour was checked with `javap` against the jars in `~/.m2`: jBCrypt's `hashpw`/`checkpw`, Connector/J's `getObject` and `setAutoCommit`, the JSTL POM, and the contents of `javaee-api`.
- **Compilation.** The develop sources compile with the JDK 25 `javac` at `--release` 8, 11, 17, 21 and 25 into a scratch directory, with `javax.servlet-api` 3.1.0, jBCrypt 0.4, `log4j-api` 2.16.0 and the JSTL 1.2.6 jar on the classpath (H6). The phase 0 build (`./mvnw clean verify`) compiles them with `--release 8` and runs the 32 tests.
- **Environment-dependent behaviour not checked:**
  - how a Tomcat version other than 9.0.123 handles the WAR (since phase 6 part 1: other than 11.0.29; phase 6 part 2 ran Tomcat 10.1.62 too, which runs it with a warning about the 6.1 descriptor);
  - the time zone of the MySQL server: checked in phase 1 with a `+03:00` server and in phase 2 with a JVM in UTC+3, both with the time zone now set on the connection;
  - the Linux kernel version for `getInstanceStrong()`.
- **Dependency CVEs.** The Connector/J and protobuf figures come from the NVD/OSV check in `doc/dependencies.md`; the Log4j figures from OSV on 2026-11-16. No scanner was run.
- **CSS** was only checked for external references; the two CSS files have none. Every page does load Google Fonts through the `style.html` prelude (`style.html:1-3`). Visual rendering was not reviewed. **Phase 5 part 3:** the font is served by the application (no external reference is left, `ViewStructureTest` checks it), and the pages were rendered and looked at in Chromium at 360 and 1280 px (`doc/features.md` 3.6, 3.7); other browsers were not tried. **Phase 6 part 2:** also in Firefox and WebKit (Playwright's builds on Linux), which found B12; Safari itself and screen readers were not tried.
- **Git history.** Develop has 35 commits (main's two plus 33, dated 2022-01-20 to 2022-01-25). The reconciliation compared main with develop's final state; individual commits were not examined, so it could not be determined which intermediate states ever worked.
