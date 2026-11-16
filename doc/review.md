# Architecture review: Blog (`by.bsuir:blog`)

*Reviewed on 2026-11-16 by a Claude Code review agent, by reading the code and disassembling dependency jars. Nothing was built or run. `doc/arch.md` describes the architecture this review assesses; section 4 lists corrections to it.*

**Path conventions.**
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `webapp/` means `src/main/webapp/`.
- `create.sql` and `db.properties` are in `src/main/resources/`.
- "Verified in bytecode" means the exact dependency jar from `~/.m2` was disassembled with `javap`, using the JDK bundled in the VS Code Java extension.
- Nothing was built or run, and no file was created or changed during the review.

## 1. Overall assessment

The layering is sound for a project of this size:
- one front controller, with one action per use case;
- services, and repositories behind interfaces;
- a persistence library that really is independent of the domain (nothing in `mapper` imports from outside it).

The problems sit below that diagram. As shipped, the core loop does not work:
- The seed script aborts before inserting any posts.
- No account can log in. Registration stores a bcrypt salt instead of a hash, and the seeded admin's plaintext password makes login throw a 500.
- Posts cannot be created, because `sendPost` is a stub.
- Registration is the only write path reachable from the UI. Several of the unreachable ones fail the first time they are called.

The three things that matter most:
1. **Identity is a session string that a failed sign-up still sets.** Anyone can become any existing user by "registering" with that user's login. Every planned write feature would inherit this, so it must be fixed first.
2. **The hand-written connection pool and query executor are the main operational risk.**
   - A connection the server has dropped (restart, network blip, 8-hour idle timeout) leaks from the pool permanently.
   - After ten such leaks, every request blocks forever.
   - The executor also has no way to run two statements in one transaction.
3. **The mapper's write and NULL handling is unsafe.**
   - UPDATE writes every column from objects whose unset primitive fields are 0. As a result `UserService.update`, `changePassword` and `PostCommentService.update` always fail on foreign keys.
   - NULL reads currently rely on a Connector/J 8.0.16 quirk that turns NULL into 0.

None of this needs a framework rewrite. The repository interfaces are a clean seam and the fixes are local; section 3 gives the stages.

## 2. Findings

### A. Authentication, identity, security

**A1. A failed sign-up still logs you in as the requested login, which allows account impersonation.** *Defect, high.*
- **Evidence:**
  - `action/impl/SignInAction.java:63-70` catches the service exception, then always runs `session.setAttribute("login", user.getLogin())`.
  - Registering an existing login fails at the database (`create.sql:25`, `u_login ... UNIQUE`), via `UserServiceImpl.java:159`, as a `UserServiceException` that is caught.
  - The session `login` is the only identity check (`UserHomeAction.java:40`, `navbar.jspf:26`).
- **Trigger:** while logged out, send `?action=signin&login=admin&email=any@x&password=x`. You are now "admin".
- **Consequence:**
  - Today little trusts `login` yet, so the damage is limited.
  - Every planned write feature (posts, comments, profile settings) would act as the victim.
  - Each attempt also leaves an orphan `user_info` row, because the two inserts at `UserServiceImpl.java:157-159` are not in one transaction.
- **Fix:**
  - Set the session only on success.
  - On failure, set `signin_failure`. `signin.jsp:36` already reads it, but nothing sets it today.
  - Store the user id rather than the login, and rotate the session id.

**A2. No account can log in.** *Defect, high.*
- **Registered users:**
  - `service/util/impl/AuthenticationUtilImpl.java:31-33` returns `BCrypt.gensalt(...)` and ignores the password.
  - `checkpw` compares a 60-character hash with the stored 29-character salt. The lengths differ, so it is false for every password (verified in jbcrypt-0.4 bytecode).
- **Seeded admin:**
  - `create.sql:102-103` stores the plaintext `'a23er54'`.
  - `BCrypt.hashpw` throws `IllegalArgumentException("Invalid salt version")` for anything not starting with `$2` (verified in bytecode).
  - That call (`UserServiceImpl.java:71`) is outside the try, and `LoginAction.java:70` catches only checked exceptions.
  - Result: HTTP 500 with a stack trace for `noadmin@yandex.com` and any password.
- **Also affected:** the commented-out seed users at `create.sql:104-109` have plaintext passwords too.
- **Fix:**
  - Use `BCrypt.hashpw(passwd, BCrypt.gensalt(12))`.
  - Seed real bcrypt hashes.
  - Treat `IllegalArgumentException` from `checkpw` as a failed login.

**A3. A GET sign-up plus one unescaped expression gives reflected XSS.** *Defect, medium.*
- **Evidence:**
  - `webapp/WEB-INF/fragment/navbar.jspf:30` prints `${login}` raw. Every other user-controlled output was checked; they all go through `c:out`.
  - `Controller.java:33` overrides `service()`, so every action accepts GET.
  - `SignInAction.java:49-70` stores the `login` parameter in the session.
- **Trigger:** send a logged-out victim to `/blog/controller?action=signin&email=a@b&password=x&login=<script>…</script>`. Every page then runs the script for the rest of that session.
- **Limits:** the cookie is HttpOnly (`web.xml:8`) and the victim must be logged out. It is still attacker script on the site's origin, for example a fake login form.
- **Fix:**
  - Use `c:out` in the navbar.
  - Accept POST only for actions that change state.
  - Validate the characters allowed in a login.

**A4. There is no authorization; roles are stored but never checked.** *Weakness now; a defect once `sendPost` writes.*
- Nothing outside `UserServiceImpl` reads a role.
- `writePost` and `sendPost` are reachable without logging in (`ActionFactoryImpl.java:38-39`).
- **Fix:** declare a required role per action and check it in the controller or a filter.

**A5. State-changing GETs, no CSRF tokens, no session-id rotation, no logout.** *Weakness.*
- `Controller.java:33` handles every HTTP method.
- The forms carry no token (`login.jsp:26`, `signin.jsp:27`, `postWrite.jsp:24`).
- Nothing calls `changeSessionId()` or `invalidate()`.
- Login CSRF works today; post and comment CSRF will work once those features exist.
- Cookie-only session tracking (`web.xml:10`) makes session fixation harder but not impossible.
- **Fix:**
  - Accept POST only for actions that change state.
  - Check a per-session token on POSTs.
  - Call `request.changeSessionId()` on login and sign-up, and add a logout action.

**A6. Stack traces reach the client.** *Weakness.* `web.xml` has no `<error-page>`. Unchecked exceptions escape (see B1), so Tomcat's default error report shows the stack trace and the server version.

**A7. Credentials and privileges in the repository.** *Weakness.*
- **Evidence:**
  - `db.properties:3-4` connects as MySQL `root`/`root`.
  - `pom.xml:79-80` commits the Tomcat manager credentials.
- **Fix:**
  - Create an application user that can only read and change data.
  - Take credentials from a Tomcat JNDI resource, Maven `settings.xml`, or the environment.

**A8. The password hash travels into the view model.** *Weakness.*
- `dto/User.java:12` has a `hashPassword` field. It is filled at `UserServiceImpl.java:112` and put in request scope (`UserProfileAction.java:53`, `UserHomeAction.java:54`, and others).
- `User.toString()` (`dto/User.java:80`) and `UserEntity.toString()` (`entities/UserEntity.java:69`) both include it.
- It is not rendered today.
- **Fix:** keep the hash on the entity only.

**A9. Minor.**
- `AuthenticationUtilImpl.java:19` uses `SecureRandom.getInstanceStrong()`. On Linux this reads the blocking `/dev/random` and can stall sign-ups on kernels older than 5.6.
- Validation only checks for non-empty values (`ValidationUtil.java:23-34`).

*No SQL injection found.* Every value is bound with `setObject` (`QueryExecutorImpl.java:130-138`), and column names come from code constants checked by `Table.getColumn`.

### B. Web tier

**B1. Many ordinary requests end in HTTP 500.** *Defect.*
- **Unknown action:** `ActionFactoryImpl.java:49` returns null, and `Controller.java:36` throws an NPE. The navbar itself links to two such actions: `latestPost` (`navbar.jspf:5`) and `changeProfileSettings` (`:34`).
- **Unchecked exceptions bypass the checked-exception handling:**
  - `Optional.get()` at `PostServiceImpl.java:121` throws for any unknown `postSlug`. With the current seed that is every slug. Neither `:127` nor `PostDetailAction.java:49` catches it.
  - `CriteriaInsertImpl.java:82-83` throws `NullPointerException` for a null non-nullable field. A sign-up without an `email` parameter gets a 500, after the `user_info` row was already inserted.
  - BCrypt's `IllegalArgumentException` (see A2).
- **Fix:**
  - Map a null action to 404 or the default action.
  - In `Controller.service`, catch `RuntimeException` around `execute`, log it and forward to an error view.
  - Add `<error-page>` entries.

**B2. Form input is decoded as ISO-8859-1.** *Defect. Follows from the Servlet spec default; not run.*
- Nothing calls `request.setCharacterEncoding("UTF-8")`.
- `LocaleFilter.java:33` reads a parameter first, which locks in the default encoding for that request.
- Browsers send UTF-8 form bodies without a charset, so a Cyrillic login (and, later, post text) is stored garbled. This app has a Russian locale and Russian seed content.
- **Fix:** add a small encoding filter (or Tomcat's `SetCharacterEncodingFilter`) mapped before `LocaleFilter`.

**B3. Links on the user-comments page are broken.** *Defect.*
- `PostServiceImpl.java:84-87` builds `Post` objects with only the title and comments.
- `userComment.jsp:17` therefore links with an empty `postSlug`.
- `PostDetailAction.java:42-43` sends that to `main.jsp` with no posts.

**B4. Every page renders in quirks mode.** *Defect, low.*
- The `style.html` prelude (`web.xml:19`) outputs `<link>` tags before the `<!DOCTYPE html>`. The doctype comes from `base.tag:6`, `login.jsp:3` and `signin.jsp:3`.
- Under HTML parsing rules, content before the doctype switches the browser to quirks mode.
- **Fix:** move the stylesheet links into the `<head>` in `base.tag`.

**B5. The redirect convention hardcodes the `/blog` context path.** *Weakness.*
- `Controller.java:37-41` redirects whenever a view string starts with `/blog`.
- Actions return the literal `"/blog"` (`LoginAction.java:45,63`, `SignInAction.java:46,72`).
- Redirects break under any other context path. Going to `/blog` also costs an extra hop (`index.jsp` then `c:redirect`).
- **Fix:** return a small result object (forward or redirect) and build URLs with `request.getContextPath()`.

**B6. Pages cannot tell "error" from "empty".** *Weakness.*
- Actions swallow exceptions and leave the model attribute null (`DefaultAction.java:42-46` and the others).
- `post.jspf:2-3` shows "Some error happened" for any empty list, such as a category with no posts.
- `userDetail.jspf` has no null check, so a failed profile lookup renders an empty card.

**B7. Smaller web-tier issues.** *Taste or weakness.*
- **`LocaleFilter`:**
  - accepts any `language` value (`:44`);
  - creates a session for every visitor (`:26`);
  - prints every URL to stdout (`:42`);
  - keeps one `latest` URL per session rather than per tab, so switching language can jump to another tab's page or replay the last GET (`:35-55`).
- **Hardcoded UI text:** many strings bypass the message bundles (`post.jspf:3`, `postDetail.jsp:5,39,61`, `login.jsp:35,41-43`, `tag.jspf:3,6`), and `postWrite.jsp:20` hardcodes "Today 15:34". Timestamps print via `toString()` (`post.jspf:20`).
- **Small action quirks:** nothing sets `signin_failure`, and `SendPostAction.java:41-42` answers empty input with the login page.
- **Russian bundle encoding:** `Blog-messages_ru.properties` is UTF-8 with no escapes. That works on a Java 9+ runtime but shows garbled text on a Java 8 JVM, which is the declared target.

### C. Connection pool and query executor

**C1. Connections leak permanently on database errors, and the pool eventually blocks every request.** *Defect, high.*
- **Where it leaks:**
  - `QueryExecutorImpl.java:45-47` (and `:97-99`) calls `setAutoCommit(false)` before the statement `ps` is assigned.
  - If that call throws, the `finally` block at `:62-69` (`:119-126`) calls `ps.close()` on null and throws.
  - `pool.free(con)` is therefore skipped, and the connection stays in `busyConnections` forever.
- **When it happens:** Connector/J 8.0.16 sends `SET autocommit=0` on every such call with default settings (verified in bytecode). So this is exactly where a connection the server dropped fails: after a MySQL restart, a network blip, or more than `wait_timeout` of idleness (8 hours by default).
- **Why the pool cannot catch it:** `isClosed()` (`ConnectionPoolImpl.java:50`) only reports client-side closes.
- **How it ends:**
  - Leaked connections count toward `maxConnections=10` (`db.properties:6`).
  - With `waitIfBusy=true` (`:7`) and a `wait()` with no timeout (`ConnectionPoolImpl.java:70-72`), once ten have leaked every request thread waits forever.
  - A deployment that sits idle overnight would get there within days.
- **Status:** reasoned from the code and the driver bytecode; not observed running. The same `finally` also hides the original exception (already in `doc/arch.md`).

**C2. One failed background connect stops the pool from ever growing.** *Defect.*
- `ConnectionPoolImpl.java:84-93` swallows the exception and never resets `connectionPending`.
- After one failed attempt to grow the pool, it never grows again.
- With `waitIfBusy=false`, it would also report "Connection limit reached" while still below the maximum.

**C3. Every SELECT leaves a transaction open on an idle pooled connection.** *Defect, low.*
- `QueryExecutorImpl.java:46,51,53` turns autocommit off and calls `commit()` before `executeQuery()`.
- Reads are not stale, because the next use of the connection commits first.
- But an idle pooled connection keeps metadata locks on the tables it read. So `mysql < create.sql` (which runs `DROP DATABASE`) against a running app should block until those connections are reused.
- This follows from MySQL's documented locking; not observed.

**C4. No transaction can span more than one statement, and the executor has no place to add one.** *Architectural weakness.*
- Every executor call borrows and returns its own connection.
- So these are not atomic:
  - `UserServiceImpl.save` (`:155-160`), `update` (`:172-175`) and `delete` (`:184-186`);
  - `TagServiceImpl.addTag` (`:94-96`).
- Visible today as orphan `user_info` rows after failed sign-ups.

**C5. Lifecycle and robustness gaps.** *Weakness.*
- `closeAll()` is never called (`Controller.java:45-48`).
- There is no validation query, no idle eviction, no maximum lifetime and no borrow timeout.
- `InterruptedException` is swallowed (`:72`), and a raw thread is created every time the pool grows (`:79`).
- On undeploy, the MySQL driver loaded from `WEB-INF/lib` stays registered with its cleanup thread. Repeated `tomcat7:redeploy` should therefore leak class loaders, with Tomcat warnings (expected Tomcat behaviour; not observed).

### D. The mapper library

**D1. UPDATE writes every column, including the id, from objects whose unset fields are 0.** *Defect, latent: no UI path calls these yet.*
- `CriteriaUpdateImpl.java:83-90` iterates over all columns.
- **Users:**
  - `UserServiceImpl.convertToUserEntity` (`:134-149`) never sets `userInfoId`.
  - The UPDATE therefore writes `u_ui_id=0`, which violates the foreign key (`create.sql:27`).
  - So `UserService.update` and `changePassword` always fail, after `userInfoService.update` has already committed.
- **Comments:** `PostCommentServiceImpl.update` fails the same way. `convertPostCommentEntity` (`:79-85`) omits `postId`, giving `pc_p_id=0` (`create.sql:66`).
- **Fix:**
  - Leave the id out of the SET clause.
  - In services, either load, modify and save, or update only the columns actually supplied.

**D2. NULL handling depends on a driver quirk, and primitive fields cannot express "unset".** *Weakness, with one live defect.*
- **Driver behaviour:** `QueryExecutorImpl.java:80` reads values with `getObject(col, Long.class)`. In Connector/J 8.0.16 that returns `Long.valueOf(getLong())`, which is 0 for SQL NULL (and `false` for a NULL Boolean). Verified in bytecode.
- **Live defect:**
  - The seeded admin's `u_ui_id` is NULL (`create.sql:22,102`) and is read as 0.
  - `UserInfoServiceImpl.java:38` rejects 0, so the admin's profile pages are blank.
- **Latent defect:**
  - Entity fields are primitives (`entities/UserEntity.java:13`), while the metadata marks them nullable (`metadata/impl/UserEntityMetadata.java:30`).
  - A JDBC-conformant driver returns null here; later Connector/J releases are believed to, but which ones was not checked. The setter would then throw an NPE for every user row with a NULL `u_ui_id`.
- **Dead check:** the "nullable" check on insert and update (`CriteriaInsertImpl.java:82`, `CriteriaUpdateImpl.java:86`) can never fire for primitive fields.
- **Fix:** use wrapper types (`Long`) for nullable columns, and do it before upgrading the driver.

**D3. Exceptions leak out of the checked hierarchy.** *Weakness.*
- **Unchecked exceptions thrown by the mapper:**
  - `NullPointerException` used for validation (`CriteriaInsertImpl.java:69,83`, `CriteriaUpdateImpl.java:75,87`);
  - `CriteriaBuilderException` and `NoSuchColumnException`;
  - a plain `RuntimeException` (`BlogMetadata.java:52`).
- All of them pass through every `catch (MapperException)` and become 500s (see B1).
- `MapperException` is not a parent class of the other mapper exceptions.
- `QueryException`, `TypedQueryException` and `EntityManagerException` are never used.

**D4. The criteria API is already too limited for the queries the app needs.** *Weakness.*
- A criteria query holds one WHERE clause and supports only equality (`CriteriaSelectImpl.java:58-61`, `CriteriaBuilder.java:13`).
- There is no AND, OR, IN, LIKE, LIMIT, COUNT or join.
- 7 of the 15 database-backed custom repository methods already use raw SQL, including a two-condition query on a single table (`PostCommentRepositoryImpl.java:71-73`).

**D5. API traps.** *Taste, but they will mislead the next maintainer.*
- **`createQuery(...)` executes immediately** (`EntityManagerImpl.java:104-126`), unlike the JPA method it imitates.
- **`select(CriteriaSelect)` ignores its argument** (`CriteriaSelectImpl.java:82-85`).
- **`newInstance(pool)` returns a cached singleton** and ignores the argument on later calls (`EntityManagerFactoryImpl.java:19-28`, `QueryExecutorImpl.java:29-38`).
- **Dead or buggy code:**
  - The top-level `mapper/impl/StatementPatternComparator.java` is never used; the bytecode shows the anonymous comparators extend `AbstractRoot$StatementPatternComparator`.
  - `EntryImpl.addAllObject` adds the whole collection as one element (`:38-40`).
  - `AbstractRoot.listValues` would throw an NPE on clause entries (`:27-33`).
  - Neither of those two methods is called.

**D6. The metadata classes are boilerplate and stringly typed.** *Taste or weakness.*
- The seven `metadata/impl/*Metadata` classes (584 lines in total) differ only in their static maps.
- They use raw types, e.g. `Map<String, Field>` (`PostEntityMetadata.java:21`).
- Column names are strings checked only when a request runs, so a typo becomes a 500.
- **Fix:** one generic table-definition builder plus column constants would remove most of this.

**D7. `UserRoleRepositoryImpl` bypasses the database.** *Weakness.*
- `find` and `getByRole` read a hardcoded map (`:15-21`, `:40-53`) that duplicates `create.sql:89-91`.
- The inherited `getAll` reads the real table, so the two can disagree.
- It also makes the catch at `UserServiceImpl.java:126-128` unreachable.

*Thread safety is fine.* Criteria objects are created per call, and the builder, metadata and comparators are immutable after class initialisation.

**Keep or replace the mapper?** The repository interfaces are a good seam, so this can be decided one repository at a time without services noticing.
- **Replace the pool now** with HikariCP or a Tomcat JNDI DataSource. It is the riskiest code and the least instructive to own.
- **For the query layer** (`mapper` is 56 files and 1,916 lines, much of it exception boilerplate), the choice depends on the goal:
  - **If the goal is learning to build a persistence layer:** keep it. Fix C1, C3, C4, D1, D2 and D3, all of which sit inside `mapper/impl`. Stop extending the criteria API and write anything beyond a one-table equality lookup as raw SQL with `QueryUtils.cols`.
  - **If the goal is a working blog:** move repositories one at a time to plain JDBC with a small row-mapper helper, or to Jdbi or Commons DbUtils. Those are small libraries, not frameworks, and they support transactions.
- **A Spring Boot or JPA rewrite is not worth it here.**
  - The app is about 6,200 lines of Java, and its layering already matches what a framework would impose.
  - The missing pieces (wiring, transactions, pooling) can be added with a startup listener, a small thread-bound transaction helper and HikariCP, without throwing away the learning purpose.

### E. Layering, wiring, singletons

**E1. Object construction is scattered, and the web layer starts the persistence layer.** *Weakness.*
- `Controller.java:25` calls `AbstractBaseRepository.initRepository`, which builds the pool and the entity-manager factory from concrete classes (`:27-34`).
- Each repository's field initializer reads the static `factory` (`:36`). Building any repository before `Controller.init()` therefore throws an NPE.
- Nothing shuts any of this down.
- **Fix:** a `ServletContextListener` that:
  - builds pool, entity manager, repositories, services and actions in order;
  - stores the action factory in the `ServletContext`;
  - closes everything in `contextDestroyed`.

**E2. The interface/implementation split allows no substitution.** *Weakness, mainly for testing.*
- Actions import service implementations directly (`PostServiceImpl` six times, `UserServiceImpl` six times), and services import repository implementations.
- `UserServiceImpl.java:56` creates `new AuthenticationUtilImpl()`.
- So no service can be tested without a live MySQL. The constructor injection proposed in E1 solves this.

**E3. Double-checked locking without `volatile`.** *Weakness, not an active bug.*
- The pattern appears in every singleton, e.g. `PostServiceImpl.java:32-43`.
- Actions and services hold only `final` fields, which makes them safe even if published without proper synchronization.
- Repositories (non-final `entityManager`, `AbstractBaseRepository.java:36`) and `EntityManagerImpl` (`:24-25`) are not protected that way.
- In practice every singleton is built inside `Controller.init()`, via the `ActionFactoryImpl` constructor (`:30-42`), before any request thread exists. The two exceptions, `CategoryServiceImpl` and `JoinAction`, are never used. So the code is safe today only by accident of construction order.
- The pattern is also inconsistent: `ActionFactoryImpl.java:19-26` locks fully, and `BlogMetadata.java:40-44` does not lock at all.
- **Fix:** E1 removes the need; otherwise use the holder-class idiom.

**E4. Service dependencies are inconsistent.** *Taste now; a weakness once transactions exist.*
- `PostServiceImpl.java:52-59` uses two services (comments, tags) and two other entities' repositories (users, categories).
- With transactions, service-to-service calls must share one connection, so pick one rule.
- `CategoryServiceImpl` is never used.

**E5. The entity/DTO split is inconsistent and lossy.** *Weakness.*
- There are three entity classes, while four DTOs double as persisted types (`BlogMetadata.java:31-37`).
- Hand-built partial DTOs cause view bugs (see B3).
- `User` carries the password hash (A8) and an unused `posts` list (`dto/User.java:16`).

**E6. Per-entity checked exception subclasses add nothing.** *Taste.* Actions only print them, while the unchecked exceptions crash the request.

### F. Data model and seed data

**F1. The seed script aborts, so a fresh install has no posts.** *Defect, high (functional).*
- **First failure:**
  - The posts reference users 2 to 5 (`create.sql:119,124,129,135`), but only user 1 is inserted (`:102-103`).
  - The foreign key at `:52` rejects the first post insert at `:118`, and the `mysql` client stops there unless run with `--force`.
  - So no post, comment, tag or post_tag row loads.
- **Second failure:** fix that, and the next insert breaks too. Line `:125` contains an unescaped apostrophe (`'Let's`), which is a syntax error.
- **Result:** with post creation also unimplemented, the running app shows only "Some error happened. No posts...".
- **Status:** the script was not executed; this is standard `mysql` batch behaviour.

**F2. Constraints contradict what the code assumes.** *Defect.*
- **`pc_u_login UNIQUE` (`:63`)**, already noted in `doc/arch.md`, allows one comment per user in the whole system.
  - When that is fixed, `getPostWithUserComment` (`PostRepositoryImpl.java:107-109`) will return a post once per comment.
  - `PostServiceImpl.java:83-88` then loads all of that user's comments for each duplicate. Add `DISTINCT`.
- **`c_slug` (`:38`) and `t_title` (`:73`) are used as URL identifiers but are not unique.**
  - The seed already contains two "C" tags (`:155-156`).
  - `TagServiceImpl.addTag` (`:87-100`) inserts a new tag row on every call.
- **Comment authors are a login string with no foreign key**, so renaming a user orphans their comments.

**F3. Deletes and inserts that cannot succeed.** *Defect, latent.*
- **Deletes:** `ON DELETE NO ACTION` on `post_comment` and `post_tag` (`:66-68`, `:83-85`) means:
  - `PostServiceImpl.delete` (`:161-169`) fails for any post with comments or tags;
  - `UserServiceImpl.delete` fails for any user with posts.
- **Inserts:** `PostServiceImpl.save` (`:146-159`) never sets `createdAt`, which is NOT NULL (`:49`, `PostEntityMetadata.java:33`). It throws an NPE at `CriteriaInsertImpl.java:83`.
- **Reachability:** the only write call from any action is `registrate` (`SignInAction.java:64`).

**F4. Unpublished posts are public, and there is no ordering or pagination.** *Defect, latent: every seed post has `published=1`.*
- `getAll`, `postBySlug`, `tagPost`, `categoryPost` and `userPost` never filter on `p_published` (`PostServiceImpl.java:61-75`, down to `AbstractBaseRepository.java:45-54`).
- The feed has no ORDER BY.

**F5. Schema hygiene.** *Taste or weakness.*
- `utf8` (`:3-4`) is MySQL's 3-byte variant and cannot store emoji; use `utf8mb4`.
- Every primary key is also declared `UNIQUE` (`:9,14,21,36,42,61,72`), which creates a redundant second index.
- `p_published` is nullable in the metadata (`PostEntityMetadata.java:31`) but NOT NULL in the schema (`create.sql:47`).

### G. Performance

**G1. N+1 queries, extra round trips per query, and no pagination.** *Weakness; fine at seed-data scale.*
- Every list page runs 1 + 3N queries: the post rows, then category, tags and author for each post (`PostServiceImpl.java:65-69,185-188`).
- Each of those queries also sends `SET autocommit=0` and `COMMIT` (`QueryExecutorImpl.java:46,51`).
- Full post bodies are loaded and then shortened in the JSP (`post.jspf:49`).
- **Fix:**
  - one join for post, author and category;
  - one `IN (...)` query for tags;
  - LIMIT/OFFSET for pagination.

### H. Build, configuration, operations

**H1. The whole Java EE 8 API is bundled into the WAR.** *Weakness.*
- **`javaee-api:8.0.1`** is in compile scope (`pom.xml:28-32`):
  - it puts 2 MB and 2,405 entries (Servlet 4.0, JPA, JSF, JAX-RS, EL, JSTL APIs) into `WEB-INF/lib`;
  - it sits ahead of the provided `servlet-api:3.1.0` on the compile classpath, so code can compile against Servlet 4.0 while `web.xml` declares 3.1.
- **`org.glassfish:javax.el:3.0.0`** (`:50-54`) bundles a second Expression Language implementation.
- **Runtime effect:** depends on the Tomcat version; which EL implementation Tomcat ends up using was not verified.
- **Fix:** remove both. The JSTL implementation already pulls in the JSTL API 1.2.4 (its POM was checked).

**H2. Old dependencies.** *Weakness.*
- `mysql-connector-java 8.0.16` dates from 2019 and has moved to `com.mysql:mysql-connector-j`.
  - Later releases fix published security advisories. From memory, CVE-2021-2471 and CVE-2022-21363 affect 8.0.26 and 8.0.27 and older; confirm with a scanner.
  - Upgrade only after fixing D2.
- `commons-lang3 3.3.2` and `junit 3.8.1` are old.
- `tomcat7-maven-plugin 2.2` is fine for deploying to an external Tomcat 8+, but its embedded `tomcat7:run` only supports Servlet 3.0.

**H3. Configuration is baked into the WAR.** *Weakness.*
- `db.properties` is read from the classpath (`ConnectionPoolFactory.java:40-42`), so changing credentials needs a rebuild.
- A missing file causes an NPE instead of a clear error (`:17-19`).
- The JDBC URL sets neither `serverTimezone` nor `characterEncoding` (`db.properties:2`). Whether that breaks depends on the MySQL server's settings, which were not checked.

**H4. No tests and no logging.** *Weakness.*
- There is no `src/test`.
- Output goes to `System.out` and `printStackTrace`; for example `LoginAction.java:52` prints `"0"`.
- The hard-wired singletons (E2) are what block unit tests.

## 3. Roadmap

**Stage 1: make the core loop work and close the identity hole.** About a day of local edits in roughly ten files.
- Fix `create.sql`:
  - add the referenced users with `user_info` rows and real bcrypt hashes;
  - escape the apostrophe;
  - drop `UNIQUE` on `pc_u_login` and add a plain index;
  - switch to `utf8mb4`.
- Fix `createNewPassword` to hash the password.
- `SignInAction`: set the session only on success and set `signin_failure` on failure.
- Rotate the session id on login and sign-up, and add a logout action.
- Use `c:out` for the login in the navbar.
- In the controller: catch-all error handling, a fallback for unknown actions, and `<error-page>` entries.
- Add a UTF-8 request-encoding filter.

*Why first:* nothing else can be exercised until users can register, log in and see posts. The A1 impersonation hole must be closed before any feature trusts the session login.

**Stage 2: make the persistence infrastructure safe.** One to two days, confined to `mapper/impl`, `pom.xml` and one new listener class.
- Replace the pool with HikariCP or a JNDI DataSource.
- Rewrite `QueryExecutorImpl` with try-with-resources and autocommit on for single statements. This fixes C1, C3 and the hidden exceptions.
- Close the pool and deregister the driver when the app shuts down.
- Remove `javaee-api` and `javax.el` from the build; add a logging library.

*Why second:* C1 is the most likely failure in any long-running deployment, and a correct executor is required before transactions.

**Stage 3: central construction, tests, transactions and mapper fixes.** Two to four days, mostly mechanical, across about 40 files.
- Construct everything in the listener and pass dependencies through constructors. This removes E1 to E3.
- Add JUnit 5 tests:
  - service tests against fake repositories;
  - repository tests against a real MySQL via Testcontainers. H2 in MySQL mode is faster but behaves differently.
- Add a small transaction helper that binds a connection to the current thread, and use it in `registrate`, `addTag` and the deletes.
- Fix D1 and D2:
  - wrapper types for nullable columns;
  - no id in the UPDATE's SET clause;
  - `PostService.update` calls `repository.update`;
  - `save` sets `createdAt`.
- Then upgrade Connector/J.

*Why here:* write features need transactions and correct updates, and the tests protect this refactor.

**Stage 4: authorization and write features.**
- Declare a required role per action and check it centrally, reading roles from the database (replace D7's hardcoded map).
- Accept POST only for actions that change state, add CSRF tokens, and store the user id in the session.
- Implement `sendPost` (slug, category, tags looked up or created), comments and profile settings.
- Filter out unpublished posts, add ORDER BY and pagination, and remove the N+1 queries.
- Add the unique constraints and cascades from F2 and F3.

**Stage 5: hygiene, any time after stage 2.**
- Replace the seven metadata classes with one generic builder, and delete dead code.
- Move all UI strings into the message bundles, and fix the DOCTYPE order.
- Replace the `/blog` redirect convention with a result type.
- Move configuration out of the WAR.

## 4. Corrections to `doc/arch.md`

1. **§5 Data model, last paragraph:** says `create.sql` seeds posts, comments and tags. It does not; the script aborts at the first post insert (F1). The `mysql < create.sql` line in `CLAUDE.md` has the same problem.
2. **§7, "SignInAction sets the session login even when registration threw":** understated. It lets anyone take over any existing login (A1).
3. **§7, "convertToUser … dereferences the null role":**
   - The missing `throw` at `UserServiceImpl.java:127` is real but cannot be reached.
   - `UserRoleRepositoryImpl.find` is an in-memory override that never throws `RepositoryException`.
   - An unknown role id fails earlier, with `NoSuchElementException` from `.get()` at `:125`.
4. **§7, QueryExecutor item:** misses the main consequence, the permanent connection leak and pool hang (C1). It also misses that every SELECT leaves a transaction open (C3).
5. **§6 Error handling:** only true for checked exceptions.
   - `NoSuchElementException`, the mapper's NPEs and BCrypt's `IllegalArgumentException` escape as 500s (B1).
   - The profile pages render an empty card, not a placeholder message.
6. **§5 Repositories:** does not mention `UserRoleRepositoryImpl`'s hardcoded role map (D7).
7. **§5 Mapper:**
   - `createQuery(...)` runs the query immediately; it does not build a deferred query.
   - The nullable check also applies to updates, and it throws `NullPointerException` rather than a mapper exception.
   - UPDATE includes the id column.
   - With the pinned driver version, NULL numeric columns are read as 0 (D2).
8. **§2 Conventions:**
   - **"Double-checked locking":** it lacks `volatile`; `ActionFactoryImpl` uses a fully synchronized getter; the mapper singletons are `newInstance()` methods that ignore later arguments; and `UserServiceImpl` creates `AuthenticationUtilImpl` with `new`.
   - **"Dependencies point strictly downwards":** `Controller` reaches into the repository layer to start persistence.
9. **§3 Views:** misses that the prelude is output before the DOCTYPE (B4), and that `login.jsp` and `signin.jsp` also get `main.css` and include `base.jspf` twice (`login.jsp:1`).
10. **§3 Actions table:**
    - `relatedpost` with both parameters returns no posts, and with neither it calls `tagPost(null)`.
    - `usercomment` returns posts without slug or category, so its links are dead (B3).
    - `sendpost` with empty input returns `login.jsp`.
11. **§4 Service layer:**
    - The N+1 cost is exactly 1 + 3N queries for lists, plus one comments query on the detail page.
    - `CategoryService` is never used.
12. **§1 table:** `web.xml` declares Servlet 3.1, but the compile classpath puts Servlet 4.0 first (H1).

The remaining §7 items in `doc/arch.md` were verified against the code and are accurate as written.

## 5. Not reviewed or not verifiable

- **Nothing was run.** Maven, Tomcat and MySQL were not run.
  - C1, C3, C5, B2 and F1 are reasoned from the code, the specifications and driver bytecode.
  - Library behaviour was checked with `javap` against the jars in `~/.m2`: jBCrypt's `hashpw`/`checkpw`, Connector/J's `getObject` and `setAutoCommit`, the JSTL POM, and the contents of `javaee-api`.
- **Compilation is inferred, not tested.** The IDE-compiled `target/classes` contains no "Unresolved compilation" stubs, which suggests the sources compile.
- **Environment-dependent behaviour was not checked:**
  - how the Tomcat version handles the bundled `javaee-api` and EL jars;
  - the MySQL server's time zone and character set;
  - the Linux kernel version for `getInstanceStrong()`.
- **Dependency CVEs were not scanned.** The CVE IDs above are from memory.
- **CSS** was only checked for external references (there are none); visual rendering was not reviewed.
- **Git history** has only two commits, so it could not be determined which parts ever worked.
