# Blog — architecture

*Originally written against `main` (aec5da2) on 2026-11-16 and reconciled with `develop` (28e5c76) the same day. It describes the develop code, including the parts that are unfinished, and includes the corrections listed by the later reviews (`doc/review.md` §4, `doc/features.md` §7, `doc/naming.md` §9, `doc/stack.md` §6). The phase 0 build commits on `finish-blog` (6ecc9c0 to 2f8a349) changed only the build, tests and local setup. Phases 1 and 2 (e28a6a4..52b1bc8 and 503a917..2b11202, 2026-11-16) changed the application; phase 3 (983dcac..30a1ede, finished on 2026-11-25) rewired the objects and made the write path correct and transactional. This version describes the code after phase 3, and section 7 says how each known gap stands. For build and deploy commands see `CLAUDE.md`.*

Path conventions: Java files are relative to `src/main/java/by/bsuir/blog/`; `pages/` and `fragment/` mean `src/main/webapp/WEB-INF/pages/` and `.../fragment/`.

## 1. Overview

Blog is a classic server-rendered Java web application packaged as a WAR (`by.bsuir:blog`, Java 8) and backed by MySQL. It uses no framework: the front controller, the object wiring (a composition root with constructor injection, since phase 3), and the persistence layer (`by.bsuir.blog.mapper`, a small JPA-Criteria-like library) are all hand-written.

| Concern | Choice |
|---|---|
| Build / packaging | Maven, `war`, context path `/blog`. Phase 0 added the Maven wrapper (Maven 3.9.16), local runs with Cargo on Tomcat 9.0.123, and kept `tomcat7-maven-plugin` for deploying to a running Tomcat |
| Web tier | One servlet (`Controller`), three filters (`EncodingFilter`, Log4j's `Log4jServletFilter`, `LocaleFilter`), two listeners (Log4j's and `PersistenceListener`), JSP views with JSTL. `web.xml` declares Servlet 3.1, which the code now needs: phase 1's log-in and sign-up call `HttpServletRequest.changeSessionId()` (Servlet 3.1); on develop Servlet 3.0 sufficed (for two descriptor features). JSP 2.1 and EL 2.1. On develop, `javaee-api` put Servlet 4.0 first on the compile classpath; since phase 0 the code compiles against the provided Servlet 3.1.0 API (`doc/review.md` H1, `doc/stack.md` §2.2) |
| Persistence | Custom `mapper` package over plain JDBC, own connection pool (kept and fixed in place in phase 2), thread-bound transactions (phase 3) |
| Database | MySQL 8.4 with Connector/J 26.10.0 (`com.mysql:mysql-connector-j`, since phase 2); schema and seed data in `src/main/sql/create.sql`, which is not packaged. The application connects as `blog`, which may only read and change rows. Observed working against MySQL 8.4.13 on 2026-11-16, also through Docker Compose |
| Passwords | jBCrypt |
| Logging | Log4j 2 (`log4j-api`, `log4j-core`), configured by `src/main/resources/log4j2.xml`, writing `${catalina.base}/logs/blog.log`; added on develop at 2.16.0, upgraded to 2.26.1 with `log4j-web` in phase 0 |
| i18n | `Blog-messages_{en,ru}.properties` via JSTL `fmt` |
| Tests | None on develop. After phase 3, 250 JUnit 5 unit tests (`*Test`, Surefire) that need no database: the criteria SQL, `ValidationUtil`, authentication, the composition root and action factory, an action, the encoding filter, the message bundles, the pool, executor and transaction manager (with `Proxy`-based fake JDBC objects), the metadata against `create.sql`, the settings, and every service on in-memory fake repositories. And 78 integration tests (`*IT`, Failsafe, `./mvnw clean verify -Pit`) that run the real repositories and services on MySQL 8.4.13 in the Compose service `db-it` |

## 2. Layers

```mermaid
flowchart TD
    Browser -->|"GET/POST /blog/controller?action=..."| EncodingFilter
    EncodingFilter --> LocaleFilter
    LocaleFilter --> Controller
    Controller -->|"getAction(request)"| ActionFactoryImpl
    Controller -->|"execute()"| Action["Action (action/impl)"]
    Action --> Service["Service (service/impl)"]
    Service --> Repository["Repository (repository/impl)"]
    Repository --> EM["EntityManager (mapper)"]
    EM --> QE[QueryExecutor]
    QE --> Pool[ConnectionPool]
    Pool --> MySQL[(MySQL: blog)]
    Listener[PersistenceListener] -. "builds at startup, closes at shutdown" .-> Pool
    Listener -. "buildActionFactory(pool)" .-> Root[CompositionRoot]
    Service -. "inTransaction(work)" .-> Tx["Transactions (repository) → TransactionManager (mapper)"]
    Tx -. "binds one connection to the thread" .-> QE
    Repository -. "Table lookup" .-> Metadata["BlogMetadata + *Metadata"]
    Controller -->|"forward"| JSP["JSP view (WEB-INF/pages)"]
    Controller -->|"redirect if view starts with /blog"| Browser
```

| Package | Role |
|---|---|
| `controller` | `Controller`, the single front-controller servlet |
| `filter` | `EncodingFilter` (phase 1), UTF-8 request decoding, first in the chain; `LocaleFilter`, language selection and no-cache headers. `AuthenticationFilter` (added on develop) is an empty class that `web.xml` does not declare (`doc/review.md` A10) |
| *(root)* | `CompositionRoot` (phase 3), which builds every repository, service and action and wires them through their constructors |
| `listener` | `PersistenceListener` (phase 2), which starts the connection pool, has `CompositionRoot` build the application and stores its `ActionFactory` in the `ServletContext` before the controller is created, and shuts persistence down when the application stops |
| `action` | One `Action` per use case; `ActionFactoryImpl` maps the `action` parameter to an instance, from the map `CompositionRoot` builds. The `Action` interface also holds the request-parameter name constants (develop) |
| `service` | Business logic, validation, entity ↔ DTO conversion |
| `repository` | Data access per table, built on the mapper; `Transactions` (phase 3), the services' way to run several repository calls in one transaction |
| `mapper` | Generic persistence library: connection pool (with its `ConnectionFactory`), criteria queries, executor, transaction manager. Knows nothing about the blog domain |
| `metadata` | Blog-specific table descriptions (`Table` implementations) that the mapper uses instead of reflection or annotations |
| `entities` | Row-shaped classes with foreign-key ids (`PostEntity`, `UserEntity`, `PostCommentEntity`). `PostCommentEntity` refers to its author by login (`userLogin`), not by an id |
| `dto` | View-facing objects (`Post`, `User`, `PostComment`) and simple persisted types (`Category`, `Tag`, `UserInfo`, `UserRole`) |

Dependencies point downwards: actions call services, services call repositories (and, for reading, occasionally other services), repositories call the mapper. Services do not import mapper types. `CompositionRoot.buildActionFactory(pool)` is the one place that wires layers together (phase 3, 78cb56f..76f6270): `PersistenceListener` builds the pool with `ConnectionPoolFactory` and calls it; it creates one `EntityManagerFactoryImpl`, the `Transactions` on its transaction manager, `BlogMetadata`, the seven repositories, the services and the actions, in that order, and returns the `ActionFactory` that the controller takes from the `ServletContext`. Building touches no database.

### Conventions shared by all layers

- **Constructor injection, no singletons** (phase 3). Every action, service and repository has a public constructor that takes its dependencies as interfaces and keeps them in `private final` fields; `CompositionRoot` creates each object once. The `getInstance()` singletons of develop are gone (`doc/review.md` E1–E3). What remains of the old pattern is in the mapper: `CriteriaBuilderImpl.newInstance()`, `QueryExecutorImpl.newInstance(pool)` and `EntityManagerFactoryImpl.newInstance(pool)` return a cached instance and ignore later arguments; the application no longer calls the last one.
- **Interface + `impl/`.** The interface lives in the package root, the implementation in `impl/`. Exceptions: `BlogMetadata` and `AbstractBaseRepository` are implementations in package roots, and the `Table` implementations in `metadata/impl` implement an interface from `mapper`.
- **Checked exception per layer.** Each layer catches the exception of the layer below and wraps it: mapper exceptions → `RepositoryException` (with per-repository subclasses for 6 of the 7 repositories; `UserInfoRepository` has none) → `*ServiceException` → `ActionException` (phase 1). `ValidationException` is thrown by services for bad input; `EmailTakenException` and `LoginTakenException` extend it. A repository insert or update that breaks a unique key throws `DuplicateKeyException` (phase 3), which services turn into a `ValidationException`; `UserService.delete` throws `UserHasContentException` for a user with posts or comments. `MapperException` is the superclass only of `InvalidQueryException` (phase 3); the other mapper exceptions are wrapped in it, and `CriteriaBuilderException` and `NoSuchColumnException` are unchecked (`doc/naming.md` §2.5).
- **`Optional` for single results** (develop). Repositories and services return `Optional<T>` for one-row lookups, and an empty one for "not found" (phase 1, `doc/review.md` B10); list finders return an empty list, also for an unknown login (phase 3).
- **Transactions for multi-row writes** (phase 3). A service that writes more than one row runs the writes as `transactions.inTransaction(() -> …)`; the work calls repositories only.
- **Updates are load-modify-save** (phase 3). A service loads the stored entity, changes the fields the operation may change and saves it; it never builds an entity for an UPDATE from a DTO.
- **Logging** (develop). Classes that log declare `private static final Logger LOGGER = LogManager.getLogger(<Class>.class)`; 9 classes do after phase 2: `Controller`, `LocaleFilter`, `PersistenceListener`, `WritePostAction`, `UserServiceImpl`, `AuthenticationUtilImpl`, `ConnectionPoolFactory`, `ConnectionPoolImpl` and `QueryExecutorImpl`. Since phase 1 actions no longer log and carry on; they wrap the exception in `ActionException`, and the controller logs it once.

## 3. Web tier

### Request lifecycle

```mermaid
sequenceDiagram
    participant B as Browser
    participant F as EncodingFilter, LocaleFilter
    participant C as Controller
    participant A as Action
    participant S as Service
    participant V as JSP

    B->>F: /blog/controller?action=postDetail&postSlug=...
    F->>F: UTF-8 request encoding; ensure session "lang", remember URL in "latest"
    F->>C: chain.doFilter
    C->>C: factory.getAction(request)
    C->>A: execute(request, response)
    A->>S: getBySlug(slug)
    S-->>A: Optional<Post>
    A->>A: request.setAttribute("post", post)
    A-->>C: "/WEB-INF/pages/postDetail.jsp"
    C->>V: forward
    V-->>B: HTML
```

- `index.jsp` only redirects to `controller`, so every page is served from the single URL `/blog/controller`; pages differ only by query string.
- At startup `PersistenceListener` builds the connection pool from `db.properties` (with `BLOG_DB_*` environment overrides), calls `CompositionRoot.buildActionFactory(pool)` and stores the `ActionFactory` in the `ServletContext` (`ActionFactory.CONTEXT_ATTRIBUTE`); the `load-on-startup` controller takes it from there. The database need not be reachable: the pool connects when the first request needs it.
- `Action.execute()` returns a view string and throws `ActionException`. If the view starts with `/blog`, the controller sends a redirect to it; otherwise it forwards to it. The `/blog` context path is therefore hardcoded in the redirect convention.
- `ActionFactory.getAction` returns an `Optional`; an `action` value that is not in the map is answered with 404 (phase 1). Actions answer 404 for a missing post, user, category or tag through `Action.notFound(response)`.
- The controller catches `ActionException` and the `ServletException`, `IOException` or `RuntimeException` of an action or view, logs it with the method, URI and action name, and sends 500. `web.xml` maps 404 to `notFound.jsp` and 500 to `error.jsp`.

### Actions

Fourteen keys are registered, in the map `CompositionRoot.buildActionFactory` builds; `latestpost` is an alias of the default action.

| `action` value | Class | Parameters | Result |
|---|---|---|---|
| *(missing or empty)*, `latestpost` | `DefaultAction` | — | Published posts, newest first → `main.jsp` |
| `login` | `LoginAction` | `email`, `password` | Rotates the session id, sets session `login`, redirects to `/blog`; an unknown email, a wrong password or an empty field show `login.jsp` with `login_failure` and the message key in `failure_message`. A logged-in user is sent to the home page |
| `logout` | `LogoutAction` | session `login` | Invalidates the session if logged in, redirects to `/blog` |
| `signup` | `SignUpAction` (`SignInAction` on develop, renamed in phase 1) | `email`, `login`, `password` | Registers a user with role `user`; on success rotates the session id, sets session `login` and redirects to `/blog`; on failure `signUp.jsp` with `signup_failure` and a message key in `failure_message` (email taken, login taken, or invalid input) |
| `postdetail` | `PostDetailAction` | `postSlug` | Post with comments → `postDetail.jsp`; an empty or unknown slug → 404 |
| `relatedpost` | `RelatedPostAction` | `category` (slug) or `tag` (title) | Published posts of that category or tag, newest first → `main.jsp`. An unknown category or tag, both parameters or neither → 404 |
| `userprofile` | `UserProfileAction` | `userLogin` | `userProfile.jsp`; an unknown user → 404. A user without a `user_info` row has no name or registration date (phase 2) |
| `userpost` | `UserPostAction` | `userLogin` | The user's posts (all of them for their author, published only for everyone else) → `userPost.jsp` |
| `usercomment` | `UserCommentAction` | `userLogin` | Posts the user commented on (title, slug and that user's comments only; no category) → `userComment.jsp` |
| `userhome` | `UserHomeAction` | session `login` | Current user → `userHome.jsp`; without a login, a redirect to the log-in page |
| `writepost` | `WritePostAction` | — | `postWrite.jsp`, also without a login |
| `sendpost` | `SendPostAction` | `type`, `category`, `slug`, `title`, `content`, `tag`, session `login` | Saves the post (draft or published) and its tags, redirects to `/blog`. Without a login, redirects to `/blog`; on validation failure (an empty title or slug, a missing category, a tag over 100 characters, and since phase 3 a taken title or slug), `postWrite.jsp` with `write_failure` (not displayed) and nothing stored; any other error ends on the 500 page. The post, its new tags and its links are written in one transaction (phase 3) |
| `sendcomment` | `SendCommentAction` | `postSlug`, `comment-content`, session `login` | Saves the comment, redirects to `/blog`. A slug no post has → 404 (phase 3). On validation failure, forwards to `postWrite.jsp`; any other error ends on the 500 page, including an anonymous request (the mapper refuses the null `pc_u_login`). A user may comment more than once since phase 1 |

The `action` value is lower-cased (with `Locale.ROOT`) before lookup, so JSPs use camel case (`postDetail`) freely. The navbar's "Profile settings" link (`changeSettings`, not registered) is commented out until the feature exists (phase 1).

### Session state

| Attribute | Set by | Meaning |
|---|---|---|
| `login` | `LoginAction`, `SignUpAction` (on success only, after rotating the session id); cleared by `LogoutAction` (`invalidate`) | Login of the authenticated user; its presence is the only authentication check |
| `lang` | `LocaleFilter` | Current locale (`en` by default), read by `fmt:setLocale` |
| `latest` | `LocaleFilter` | Last non-language-switch URL, used as the redirect target after a language switch |

The session id is rotated on log-in and sign-up (phase 1). There is no working authentication or authorisation filter: `AuthenticationFilter` is empty and undeclared, so actions check the session login themselves. `SendPostAction` and `UserPostAction` do; `WritePostAction` and `SendCommentAction` do not. User roles (`admin`, `writer`, `user`) are stored but never checked.

### Views

- `web.xml` prepends `fragment/base.jspf` (taglib declarations, `fmt:setLocale` with English as the fallback, `fmt:setBundle`) to every JSP via `include-prelude`. The stylesheet links (`fragment/style.jspf`: fonts and `css/main.css`) are included inside `<head>`, after the doctype (phase 1; before, a `style.html` prelude put them before it, `doc/review.md` B4).
- Pages are wrapped by the tag file `WEB-INF/tags/template/base.tag` (`<template:base htmlTitle="...">`), which renders header, navbar and footer around the page body. `login.jsp` and `signUp.jsp` are standalone pages with `css/login.css`; they include `style.jspf` in their own `<head>`, and they include `base.jspf` a second time (`login.jsp:1`, `signUp.jsp:1`). `notFound.jsp` and `error.jsp` are the 404 and 500 pages.
- Reusable fragments: `post.jspf` (post list), `tag.jspf`, `userDetail.jspf`, `navbar.jspf`, `header.jspf`, `language.jspf`.
- `WEB-INF/tld/blog.tld` exposes `blog:abbreviate` (commons-lang3 `StringUtils.abbreviate`) for post previews.
- Links are built as `<c:url value=''>` plus an `action` parameter, i.e. relative to the current `/blog/controller` URL. Exceptions: the header logo uses `<c:url value='/'/>` (`header.jspf:3`); the footer link uses `<c:url value=''/>` with no parameter (`base.tag:25`), which reloads the current page; the language links carry `language` rather than `action` (`language.jspf:6,10`).
- Every message key used is in both bundles since phase 1, and the Russian bundle is ASCII with `\uXXXX` escapes; `MessageBundlesTest` checks both (`doc/review.md` B9).

## 4. Service layer

Services assemble DTOs from several repositories and convert between entities and DTOs by hand (`convertToPost`, `convertToUser`, …).

| Service | Uses (constructor parameters, phase 3) |
|---|---|
| `PostService` | `PostRepository`, `UserRepository`, `CategoryRepository`, `TagRepository`, `PostCommentRepository`, `PostCommentService` (to read comments), `Transactions` |
| `UserService` | `UserRepository`, `UserRoleRepository`, `UserInfoRepository`, `PostRepository` and `PostCommentRepository` (to refuse deleting a user with content, and to rename a user's comments), `AuthenticationUtil`, `Transactions` |
| `PostCommentService` | `PostRepository` (to find a post by slug), `PostCommentRepository` |
| `TagService` | `TagRepository`, `Transactions` |
| `CategoryService` | `CategoryRepository`; used by `SendPostAction` since develop |
| `UserInfoService` | `UserInfoRepository`; no production class uses it since phase 3 |

- `ValidationUtil` holds static checks (`isPresented`, `isZeroLength`, `isZeroOrLess`, …) that throw `ValidationException`. Since phase 1 email and login are checked against the schema's limits (length, form, no surrounding whitespace or control characters); a password only has to be non-empty.
- `AuthenticationUtilImpl` wraps jBCrypt: `hashpw` in `createNewPassword` (phase 1; on develop it returned the salt, `doc/review.md` A2) and `checkpw` to authenticate, treating a malformed stored hash as a failed log-in.
- `UserService.register` checks that the email and login are free and throws `EmailTakenException` or `LoginTakenException`, then inserts the `user_info` row and the `user` row in one transaction, and returns the new `User`. `update` changes email, login, role and the name and surname of the user's own `user_info` row (load-modify-save; the hash and registration date stay) and renames the user's comments if the login changed, in one transaction; `changePassword` replaces the hash only. `delete` refuses a user who has posts or comments (`UserHasContentException`) and otherwise removes the `user` row, then the `user_info` row, atomically (phase 3).
- `PostService.save` sets `createdAt` (and `publishedAt` when published), inserts the post, then looks each tag up by title, creates the missing ones and links them (`TagServiceImpl.linkTags`), all in one transaction. `update` loads the post and changes title, slug, content, category, published flag and tags, sets `updatedAt`, dates a newly published draft and clears the date of a post taken back to draft. `delete` removes the comments and tag links, then the post. A taken title or slug is a `ValidationException` (phase 3).
- `PostCommentService.update` changes the text of the stored comment only; `save(comment, slug)` returns false when no post has the slug (phase 3).
- `TagService.addPostTag` skips blank titles, links a tag once, rejects titles over 100 characters and reports every failure (phase 3; on develop it swallowed them); `delete` removes the tag's links first. Category slugs and tag titles are unique, and a taken one is a `ValidationException`.
- Building one `Post` DTO costs three queries (category, tags, author), so a list of N posts costs exactly 1 + 3N queries, and the detail page one more for the comments.

## 5. Persistence

### The `mapper` library

```mermaid
flowchart LR
    Repo[Repository] -->|"criteriaBuilder()"| CB[CriteriaBuilder]
    CB --> Crit["CriteriaSelect / Insert / Update / Delete"]
    Crit -->|"statement()"| St["Statement (SQL + values)"]
    Repo -->|"createQuery(criteria or raw SQL + params)"| EM[EntityManager]
    EM --> QE[QueryExecutor]
    QE -->|"PreparedStatement"| CP[ConnectionPool]
    QE -->|"rows → objects via Table/Field"| TQ["TypedQuery (getSingleResult / getResultList)"]
```

- **`ConnectionPoolImpl`** — rewritten in place in phase 2 and guarded by its own monitor; its Javadoc states the invariants. `ConnectionPoolFactory` configures it from `db.properties` (`driver`, `url`, `username`, `password`, `initialConnections`, `maxConnections`, `waitIfBusy`, `borrowTimeoutMillis`, `validationTimeoutSeconds`, `maxLifetimeMillis`), each key overridable by a `BLOG_DB_*` environment variable, and loads the driver class once. The pool keeps an idle deque and a map of lent connections, and counts connections being opened, so that idle + lent + opening never exceeds `maxConnections`. A borrower takes the most recently returned idle connection, checks it with `Connection.isValid` (outside the lock) and replaces it if it no longer works; if none is idle and the maximum is not reached, it reserves a slot and opens a connection itself, outside the lock, through a `ConnectionFactory` (`DriverManager` in `ConnectionFactoryImpl`, a fake in the tests); otherwise it waits at most `borrowTimeoutMillis`. A failed connect gives its slot back, wakes the waiters and reaches the borrower as the cause of its `ConnectionPoolException`. Callers hand a connection back with `free`, or with `discard` when it may be broken, which closes it. Connections older than `maxLifetimeMillis` are retired. `closeAll` closes everything and refuses later borrows. A database that is down at startup does not stop the pool from being built.
- **`EntityManagerFactoryImpl` / `EntityManagerImpl`** — one shared `EntityManager` for the whole application, and the `TransactionManager` its statements join. It offers `add`, `update`, `find`, `remove` by `Table`, and `createQuery(...)` overloads for criteria objects or raw SQL with `?` parameters. `createQuery` runs the statement immediately and returns its result; it does not build a deferred query. `update(table, obj)` writes every column but the id, and `update(table, obj, columns)` only the named ones (phase 3, 983dcac, fb74465).
- **`TransactionManagerImpl`** (phase 3, bb959b3) — `inTransaction(work)` borrows a connection, turns auto-commit off, binds it to the current thread, runs the work, commits if it returns and rolls back if it throws (the exception propagates unchanged). A nested call joins the outer transaction; a failure inside it, or a statement error that may concern the connection or means the server rolled back (SQLState class 40), marks the transaction rollback-only. Auto-commit is restored and the connection freed (or discarded if its state is unknown), and the thread binding removed, in `finally`. The repository package wraps it as `Transactions` (`TransactionsImpl`), which turns its `MapperException`s into `RepositoryException`s.
- **Criteria objects** — each one holds a `Root` with a `SortedMap` of SQL clause → `Entry` (expression text plus bound values). A comparator fixes clause order (`SELECT`, `FROM`, `WHERE`, `ORDER BY`), and `AbstractCommonQuery.parse` concatenates them into a `Statement`. The only predicate is `CriteriaBuilder.equal(column, value)`, and a query can hold one `WHERE` entry plus one `ORDER BY`, so criteria queries are limited to a single equality condition on a single table, optionally sorted (develop's feed query uses both, `PostRepositoryImpl.java:126-129`).
- **`QueryExecutorImpl`** — borrows a connection (or, inside a transaction, uses the one bound to the thread and neither commits nor hands it back), binds values with `setObject`, runs the statement in auto-commit mode with try-with-resources, and for selects builds objects by calling `table.constructor()` and then `Field.set` for each column using `ResultSet.getObject(column, field.fClass())`. Connector/J 26.10.0 returns null for SQL NULL, so a nullable column needs a field that can hold it (phase 2; Connector/J 8.0.16 returned 0, `doc/review.md` D2). For updates it returns the generated key. `getSingleResult` returns the first row or null. The connection always goes back to the pool: with `discard` after an `SQLException` whose SQLState class is not one of the statement-error classes 21, 22, 23, 40, 42 and 44, otherwise with `free`. A value that cannot be set is a `QueryExecutorException` naming the column.

### Metadata instead of reflection

The mapper never inspects classes. Each persisted class has a hand-written `Table` in `metadata/impl/` that supplies the table name, the id column, a constructor reference, and a map of column name → `DefaultField(getter, setter, javaType, nullable)`. In the code the fourth parameter is named `isDefault` and stored in a field and method named `isNull` (`DefaultField.java:13,18`, `Field.java:11`); it means "nullable". `BlogMetadata` registers the tables by class:

| Class | `Table` | DB table |
|---|---|---|
| `UserEntity` | `UserEntityMetadata` | `user` |
| `PostEntity` | `PostEntityMetadata` | `post` |
| `PostCommentEntity` | `PostCommentEntityMetadata` | `post_comment` |
| `UserRole` | `UserRoleMetadata` | `user_role` |
| `UserInfo` | `UserInfoMetadata` | `user_info` |
| `Tag` | `TagMetadata` | `tag` |
| `Category` | `CategoryMetadata` | `category` |

The `nullable` flag is checked on insert and on update: a null value in a non-nullable field throws an `InvalidQueryException`, a `MapperException`, before any SQL is sent (phase 3, 601ca5d; before, a `NullPointerException`). It cannot fire for primitive fields. Since phase 2 the only nullable foreign key, `u_ui_id`, is a `Long`, and `BlogMetadataTest` checks every table's columns and nullability against `create.sql`. The id column is omitted from inserts (auto-increment) and, since phase 3, from UPDATE's SET clause (983dcac, `doc/review.md` D1).

### Repositories

`AbstractBaseRepository<T>` takes the `EntityManager` and the `Metadata` in its constructor, resolves its `Table` and implements `getAll`, `add`, `find`, `update`, `remove`, `removeById` through the `EntityManager`; `add` and `update` throw `DuplicateKeyException` when MySQL reports error 1062 (phase 3). Concrete repositories add finders:

- single-table equality lookups mostly use criteria, e.g. `cs.select(cs.where(cb.equal(table.getColumn("p_title"), title)))`;
- joins use raw SQL with `QueryUtils.cols(table)` as the select list (`PostRepositoryImpl.getByTag`, `getByCategorySlug`, `getPostWithUserComment`, `TagRepositoryImpl.getByPostId`), and so do several single-table queries that need two conditions or were written that way (`PostRepositoryImpl.getByUserId`, `getPublishedByUserId`, `getBySlug`, `PostCommentRepositoryImpl.getByPostIdAndUserLogin`);
- the `post_tag` link table has no entity; `TagRepositoryImpl` inserts and deletes its rows with raw SQL (`addPostTag`, `removePostTag`, and since phase 3 `removePostTagByPostId` and `removePostTagByTagId`). `PostCommentRepositoryImpl` gained `removeByPostId` and `updateUserLogin` (phase 3);
- `getPostWithUserComment` selects the posts whose id is `IN` the user's comments, so each comes once, newest first (phase 3, 7e0d349).

`table.getColumn(name)` validates the column name against the metadata and throws `NoSuchColumnException` for unknown names. It is used by the 9 criteria column references; the 11 raw SQL statements spell table and column names inline.

`UserRoleRepositoryImpl` reads the `user_role` table: `getByRole` is a criteria query on `ur_role`, `find` the inherited lookup (phase 3, 420ee1e; on develop a hardcoded map, `doc/review.md` D7).

### Data model

```mermaid
erDiagram
    user_role ||--o{ user : "u_ur_id"
    user_info |o--o| user : "u_ui_id"
    user ||--o{ post : "p_u_id"
    category ||--o{ post : "p_c_id"
    post ||--o{ post_comment : "pc_p_id"
    post ||--o{ post_tag : "pt_p_id"
    tag ||--o{ post_tag : "pt_t_id"

    user {
        bigint u_id PK
        bigint u_ui_id FK
        bigint u_ur_id FK
        varchar u_email UK
        varchar u_login UK
        varchar u_passwordHash
    }
    user_info {
        bigint ui_id PK
        varchar ui_name
        varchar ui_surname
        datetime ui_registeredAt
    }
    user_role {
        bigint ur_id PK
        varchar ur_role
    }
    category {
        bigint c_id PK
        varchar c_title
        varchar c_slug UK
    }
    post {
        bigint p_id PK
        bigint p_u_id FK
        bigint p_c_id FK
        varchar p_title UK
        varchar p_slug UK
        boolean p_published
        text p_content
        datetime p_createdAt
        datetime p_updatedAt
        datetime p_publishedAt
    }
    post_comment {
        bigint pc_id PK
        bigint pc_p_id FK
        varchar pc_u_login
        text pc_text
        datetime pc_publishedAt
    }
    tag {
        bigint t_id PK
        varchar t_title UK
    }
    post_tag {
        bigint pt_p_id PK
        bigint pt_t_id PK
    }
```

Columns are prefixed with an abbreviation of their table (`p_`, `u_`, `pc_`, `pt_`, …), and foreign keys embed the target's prefix (`p_u_id` → `user.u_id`). `post_comment` references its author by login (`pc_u_login`), not by a foreign key; the column is indexed, and no longer `UNIQUE` since phase 1. `create.sql` (in `src/main/sql`, not packaged into the WAR since phase 2) drops and recreates the `blog` database in `utf8mb4`, creates the application's account `blog` (SELECT, INSERT, UPDATE and DELETE on `blog.*`), and seeds 3 roles, 6 users each with a `user_info` row and a bcrypt password, 3 categories, 4 posts, 3 comments, 21 tags and 8 post–tag links (phase 1; on develop it aborted at the first post, `doc/review.md` F1; phase 3 removed the second "C" tag). Since phase 3 `c_slug` and `t_title` are `UNIQUE`; the collation `utf8mb4_unicode_ci` compares without case, so lookups by login, slug or title ignore case. The foreign keys are `ON DELETE NO ACTION` (except `user` → `user_info`, `ON DELETE CASCADE` from `user_info`), so the services delete dependent rows first.

## 6. Cross-cutting concerns

- **Internationalisation.** `LocaleFilter` puts `lang` in the session; a request with a `language` parameter switches it and redirects back to the `latest` URL. JSPs read strings with `fmt:message` from the `Blog-messages` bundle (English and Russian).
- **Caching.** The filter sets `Cache-Control: private, no-store, no-cache, must-revalidate` on every controller response.
- **Transactions.** Outside a transaction each statement runs in auto-commit mode on a pooled connection, so it is its own transaction and nothing stays open between requests. Since phase 3 the services run every multi-row write through `Transactions.inTransaction`: sign-up, user update and delete, saving, updating and deleting a post, linking tags and deleting a tag each commit or roll back as one (`doc/review.md` C4). The transaction's connection is bound to the request thread only while the work runs.
- **Error handling** (phase 1). Actions wrap service exceptions in `ActionException`; the controller catches it and any runtime exception, logs it once and sends 500, which `web.xml` maps to the friendly `error.jsp`; unknown actions and missing posts, users, categories and tags are 404 (`notFound.jsp`). No stack trace reaches the client. With the database down, every page that needs it is that 500 page, and the application recovers by itself (phase 2).
- **Logging.** Log4j 2 (2.26.1 with `log4j-web` since phase 0). `log4j2.xml` logs `by.bsuir.blog` at `info` to the rolling file `${catalina.base}/logs/blog.log` (phase 1) and everything at `warn` to the console. `web.xml` declares Log4j's listener first and maps its filter, so Log4j stops after `PersistenceListener` has logged the shutdown (phase 2, `doc/review.md` H7). No class prints to standard output.
- **Configuration.** DB settings are in `db.properties` on the classpath and are local development defaults; every key can be overridden by an environment variable `BLOG_DB_<KEY>` of the server process (phase 2). On develop the Tomcat deploy credentials were in `pom.xml`; since phase 0 they come from `~/.m2/settings.xml`.
- **Lifecycle** (phase 2). `PersistenceListener` starts the pool and, when the application stops, closes it, deregisters the JDBC drivers the application loaded and stops Connector/J's abandoned-connection cleanup thread, so undeploying leaves no connection, driver or thread behind.

## 7. Known gaps and defects

These were first found on main. Each item says how it stands on develop and, where they changed it, after phases 1 to 3; `doc/review.md` has the full findings.

**Unfinished features**

- Posts: `SendPostAction` now saves posts (**fixed on develop**). Saving needs a hand-typed unique slug, and failures give no feedback (`doc/review.md` F6, B11).
- `JoinAction` returned null and was not registered — **no longer applicable**: it is gone, and `LogoutAction` took its place.
- Unregistered navbar links: `latestPost` is now registered (**fixed on develop**). "Profile settings" linked to `changeSettings`, which is still not registered; **phase 1** hides the link (60910d8), and an unknown action is a 404 (04bddb2).
- A logout and a comment form now exist (**fixed on develop**). There is still no role-based access control: any logged-in user can publish, and `writePost` is reachable without logging in.
- `base.tag` linked `css/style.css`, which does not exist (only `main.css` and `login.css` do) — **fixed in phase 1** (0ac36f1).
- New on develop: the sign-up form sends `login` while `SignInAction` read `userLogin`, so registration through the UI always failed (`doc/review.md` B8) — **fixed in phase 1** (033e0f1).
- New on develop: 13 message keys used by the new pages were missing from both bundles (`doc/review.md` B9) — **fixed in phase 1** (6197baa).
- New on develop: `AuthenticationFilter` is an empty, undeclared class (`doc/review.md` A10).

**Defects**

- `AuthenticationUtilImpl.createNewPassword` returned `BCrypt.gensalt(...)` — a salt, not a hash of the password, so registered users could not log in — **fixed in phase 1** (cf9aa7d).
- `LoginAction` checked the session attribute `email` to detect an existing login — **fixed on develop** (the check was removed). Develop's `SignInAction` had the same kind of mistake (it checked `userLogin`) — **fixed in phase 1** (033e0f1).
- `SignInAction` set the session `login` even when registration threw an exception, which let anyone take over an existing login — **fixed on develop** (`doc/review.md` A1).
- `PostServiceImpl.update` called `postRepository.add`, inserting a new row instead of updating — **fixed in phase 3** (e02aec7). Deletes of posts with comments or tags, comment updates (`pc_p_id = 0`) and user updates failed the same way — **fixed in phase 3** (343fcfa, ec4b0ba, ef513b4; `doc/review.md` D1, F3).
- `PostRepositoryImpl.getAllOrderByPublishedDate(asc)` ignored its argument — **no longer applicable**: it was replaced by `getLatestPost`, which sorts newest first.
- `post_comment.pc_u_login` was declared `UNIQUE`, which allowed each user only one comment in the whole system — **fixed in phase 1** (e28a6a4).
- `UserServiceImpl.convertToUser` created a `UserServiceException` for a failed role lookup without throwing it — **fixed in phase 1** (845b994). Since phase 3 `UserRoleRepositoryImpl.find` reads the table (420ee1e), so the path is reachable.
- `TagRepositoryImpl` threw `TagRepositoryException` without the cause — **fixed on develop**.
- `QueryExecutorImpl.execute` committed before running the select, so every SELECT left a transaction open on its pooled connection, and both executor methods could skip `pool.free(con)` behind a masking NPE, so a connection the server dropped leaked from the pool for good (`doc/review.md` C1, C3) — **fixed in phase 2** (d30d998, with the pool fixes fa53cb2 and cd467cc). Observed: no open transaction or metadata lock after requests, and no leak over twelve MySQL restarts with two connections.
- `ConnectionPool.closeAll()` was never called, so undeploying left connections open and the driver registered — **fixed in phase 2** (ae07432, 8c43147). Observed: no leak warning on reload, undeploy or redeploy.
- New on develop: seven actions dereferenced a null `Optional` after logging an exception (`doc/review.md` B10) — **fixed in phase 1** (845b994, 4868ab0).
- New in phase 2: a database that accepts connections but does not answer could hang request threads in the connection handshake — **fixed** (2b11202, `socketTimeout`; `doc/review.md` C6).
