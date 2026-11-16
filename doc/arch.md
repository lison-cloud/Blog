# Blog — architecture

*Originally written against `main` (aec5da2) on 2026-11-16 and reconciled with `develop` (28e5c76) the same day. It describes the develop code, including the parts that are unfinished, and includes the corrections listed by the later reviews (`doc/review.md` §4, `doc/features.md` §7, `doc/naming.md` §9, `doc/stack.md` §6). The phase 0 build commits on `finish-blog` (6ecc9c0 to 2f8a349) changed only the build, tests and local setup, not the application; where they matter they are noted. For build and deploy commands see `CLAUDE.md`.*

Path conventions: Java files are relative to `src/main/java/by/bsuir/blog/`; `pages/` and `fragment/` mean `src/main/webapp/WEB-INF/pages/` and `.../fragment/`.

## 1. Overview

Blog is a classic server-rendered Java web application packaged as a WAR (`by.bsuir:blog`, Java 8) and backed by MySQL. It uses no framework: the front controller, the object wiring (singletons), and the persistence layer (`by.bsuir.blog.mapper`, a small JPA-Criteria-like library) are all hand-written.

| Concern | Choice |
|---|---|
| Build / packaging | Maven, `war`, context path `/blog`. Phase 0 added the Maven wrapper (Maven 3.9.16), local runs with Cargo on Tomcat 9.0.123, and kept `tomcat7-maven-plugin` for deploying to a running Tomcat |
| Web tier | One servlet (`Controller`), one active filter (`LocaleFilter`), JSP views with JSTL. `web.xml` declares Servlet 3.1, but the code needs only Servlet 3.0 (for two descriptor features; the Java code calls Servlet 2.x methods), JSP 2.1 and EL 2.1. On develop, `javaee-api` put Servlet 4.0 first on the compile classpath; since phase 0 the code compiles against the provided Servlet 3.1.0 API (`doc/review.md` H1, `doc/stack.md` §2.2) |
| Persistence | Custom `mapper` package over plain JDBC, own connection pool |
| Database | MySQL (`mysql-connector-java` 8.0.16), schema in `src/main/resources/create.sql`. Observed working against MySQL 8.4.13 on 2026-11-16 |
| Passwords | jBCrypt |
| Logging | Log4j 2 (`log4j-api`, `log4j-core`), configured by `src/main/resources/log4j2.xml`; added on develop at 2.16.0, upgraded to 2.26.1 with `log4j-web` in phase 0 |
| i18n | `Blog-messages_{en,ru}.properties` via JSTL `fmt` |
| Tests | None on develop. Phase 0 added 32 JUnit 5 tests for the criteria SQL and `ValidationUtil` (`src/test/java`); nothing tests services or repositories yet |

## 2. Layers

```mermaid
flowchart TD
    Browser -->|"GET/POST /blog/controller?action=..."| LocaleFilter
    LocaleFilter --> Controller
    Controller -->|"getAction(request)"| ActionFactoryImpl
    Controller -->|"execute()"| Action["Action (action/impl)"]
    Action --> Service["Service (service/impl)"]
    Service --> Repository["Repository (repository/impl)"]
    Repository --> EM["EntityManager (mapper)"]
    EM --> QE[QueryExecutor]
    QE --> Pool[ConnectionPool]
    Pool --> MySQL[(MySQL: blog)]
    Repository -. "Table lookup" .-> Metadata["BlogMetadata + *Metadata"]
    Controller -->|"forward"| JSP["JSP view (WEB-INF/pages)"]
    Controller -->|"redirect if view starts with /blog"| Browser
```

| Package | Role |
|---|---|
| `controller` | `Controller`, the single front-controller servlet |
| `filter` | `LocaleFilter`, language selection and no-cache headers. `AuthenticationFilter` (added on develop) is an empty class that `web.xml` does not declare (`doc/review.md` A10) |
| `action` | One `Action` per use case; `ActionFactoryImpl` maps the `action` parameter to an instance. The `Action` interface also holds the request-parameter name constants (develop) |
| `service` | Business logic, validation, entity ↔ DTO conversion |
| `repository` | Data access per table, built on the mapper |
| `mapper` | Generic persistence library: connection pool, criteria queries, executor. Knows nothing about the blog domain |
| `metadata` | Blog-specific table descriptions (`Table` implementations) that the mapper uses instead of reflection or annotations |
| `entities` | Row-shaped classes with foreign-key ids (`PostEntity`, `UserEntity`, `PostCommentEntity`). `PostCommentEntity` refers to its author by login (`userLogin`), not by an id |
| `dto` | View-facing objects (`Post`, `User`, `PostComment`) and simple persisted types (`Category`, `Tag`, `UserInfo`, `UserRole`) |

Dependencies point downwards: actions call services, services call repositories (and occasionally other services), repositories call the mapper. One exception: `Controller.init()` reaches into the repository layer (`AbstractBaseRepository.initRepository`) to start persistence.

### Conventions shared by all layers

- **Singletons instead of DI.** Every action, service and repository has a private constructor and a static `getInstance()` using double-checked locking, without `volatile` (`doc/review.md` E3). Dependencies are resolved in the constructor by calling `getInstance()` on the implementation class. Exceptions:
  - the mapper and metadata singletons are `newInstance(...)` methods that return a cached instance and ignore the argument on later calls (`EntityManagerFactoryImpl`, `QueryExecutorImpl`, `CriteriaBuilderImpl`, `BlogMetadata`);
  - `UserServiceImpl` creates `AuthenticationUtilImpl` with `new` (`UserServiceImpl.java:61`).
- **Interface + `impl/`.** The interface lives in the package root, the implementation in `impl/`. Exceptions: `BlogMetadata` and `AbstractBaseRepository` are implementations in package roots, and the `Table` implementations in `metadata/impl` implement an interface from `mapper`.
- **Checked exception per layer.** Each layer catches the exception of the layer below and wraps it: mapper exceptions → `RepositoryException` (with per-repository subclasses for 6 of the 7 repositories; `UserInfoRepository` has none) → `*ServiceException`. `ValidationException` is thrown by services for bad input. `MapperException` is only a wrapper, not the superclass of the mapper's exceptions, and `CriteriaBuilderException` and `NoSuchColumnException` are unchecked (`doc/naming.md` §2.5).
- **`Optional` for single results** (develop). Repositories and services return `Optional<T>` for one-row lookups. Several services throw for "not found" instead of returning empty (`doc/review.md` B10).
- **Logging** (develop). Classes that log declare `private static final Logger LOGGER = LogManager.getLogger(<Class>.class)`; 13 classes do, all actions except `LogoutAction`, plus `UserServiceImpl`.

## 3. Web tier

### Request lifecycle

```mermaid
sequenceDiagram
    participant B as Browser
    participant F as LocaleFilter
    participant C as Controller
    participant A as Action
    participant S as Service
    participant V as JSP

    B->>F: /blog/controller?action=postDetail&postSlug=...
    F->>F: ensure session "lang", remember URL in "latest"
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
- `Controller.init()` calls `AbstractBaseRepository.initRepository("db.properties")`, which creates the connection pool and the `EntityManagerFactory`. The servlet is `load-on-startup`, and nothing in the persistence layer works before this has run.
- `Action.execute()` returns a view string. If it starts with `/blog`, the controller sends a redirect to it; otherwise it forwards to it. The `/blog` context path is therefore hardcoded in the redirect convention.
- An `action` value that is not in the map makes `ActionFactoryImpl` return null and `Controller` throw a `NullPointerException` (HTTP 500).

### Actions

Fourteen keys are registered (`ActionFactoryImpl.java:32-47`); `latestpost` is an alias of the default action.

| `action` value | Class | Parameters | Result |
|---|---|---|---|
| *(missing or empty)*, `latestpost` | `DefaultAction` | — | Published posts, newest first → `main.jsp` |
| `login` | `LoginAction` | `email`, `password` | Sets session `login`, redirects to `/blog`; on failure `login.jsp` with `login_failure` and `failure_message`. An unknown email ends in HTTP 500 (`doc/review.md` B10) |
| `logout` | `LogoutAction` | session `login` | Invalidates the session if logged in, redirects to `/blog` |
| `signin` | `SignInAction` | `email`, `userLogin`, `password` | Registers a user with role `user`; sets session `login` only on success, redirects to `/blog`; on failure `signin.jsp` with `signin_failure` and `failure_message`. The form sends `login`, not `userLogin`, so every form submission fails (`doc/review.md` B8) |
| `postdetail` | `PostDetailAction` | `postSlug` | Post with comments → `postDetail.jsp`; an empty or unknown slug → `main.jsp` with no posts |
| `relatedpost` | `RelatedPostAction` | `category` (slug) or `tag` (title) | Published posts of that category or tag, oldest first → `main.jsp`. With both parameters, no posts; with neither, `getTagPost(null)` fails validation and the page shows no posts |
| `userprofile` | `UserProfileAction` | `userLogin` | `userProfile.jsp`; an unknown user, or one without a `user_info` row, ends in HTTP 500 |
| `userpost` | `UserPostAction` | `userLogin` | The user's posts (all of them for their author, published only for everyone else) → `userPost.jsp` |
| `usercomment` | `UserCommentAction` | `userLogin` | Posts the user commented on (title, slug and that user's comments only; no category) → `userComment.jsp` |
| `userhome` | `UserHomeAction` | session `login` | Current user → `userHome.jsp` |
| `writepost` | `WritePostAction` | — | `postWrite.jsp`, also without a login |
| `sendpost` | `SendPostAction` | `type`, `category`, `slug`, `title`, `content`, `tag`, session `login` | Saves the post (draft or published) and its tags, redirects to `/blog`. Without a login, redirects to `/blog`; on validation failure, `postWrite.jsp` with `write_failure` (not displayed); any other error becomes HTTP 500 |
| `sendcomment` | `SendCommentAction` | `postSlug`, `comment-content`, session `login` | Saves the comment, redirects to `/blog`. On validation failure, forwards to `postWrite.jsp`; any other error, including a user's second comment (`pc_u_login UNIQUE`), becomes HTTP 500 |

The `action` value is lower-cased before lookup, so JSPs use camel case (`postDetail`) freely. The navbar also links to `changeSettings`, which is not registered.

### Session state

| Attribute | Set by | Meaning |
|---|---|---|
| `login` | `LoginAction`, `SignInAction` (on success only); cleared by `LogoutAction` (`invalidate`) | Login of the authenticated user; its presence is the only authentication check |
| `lang` | `LocaleFilter` | Current locale (`en` by default), read by `fmt:setLocale` |
| `latest` | `LocaleFilter` | Last non-language-switch URL, used as the redirect target after a language switch |

The session id is never rotated. There is no working authentication or authorisation filter: `AuthenticationFilter` is empty and undeclared, so actions check the session login themselves. `SendPostAction` and `UserPostAction` do; `WritePostAction` and `SendCommentAction` do not. User roles (`admin`, `writer`, `user`) are stored but never checked.

### Views

- `web.xml` prepends `fragment/style.html` (fonts and `css/main.css`) and `fragment/base.jspf` (taglib declarations, `fmt:setLocale`, `fmt:setBundle`) to every JSP via `include-prelude`. The prelude's `<link>` tags are therefore output before each page's `<!DOCTYPE html>`, which puts every page in quirks mode (`doc/review.md` B4).
- Pages are wrapped by the tag file `WEB-INF/tags/template/base.tag` (`<template:base htmlTitle="...">`), which renders header, navbar and footer around the page body. `login.jsp` and `signin.jsp` are standalone pages with `css/login.css`. They also receive `main.css` through the prelude, and they include `base.jspf` a second time (`login.jsp:1`, `signin.jsp:1`).
- Reusable fragments: `post.jspf` (post list), `tag.jspf`, `userDetail.jspf`, `navbar.jspf`, `header.jspf`, `language.jspf`.
- `WEB-INF/tld/blog.tld` exposes `blog:abbreviate` (commons-lang3 `StringUtils.abbreviate`) for post previews.
- Links are built as `<c:url value=''>` plus an `action` parameter, i.e. relative to the current `/blog/controller` URL. Exceptions: the header logo uses `<c:url value='/'/>` (`header.jspf:3`); the footer link uses `<c:url value=''/>` with no parameter (`base.tag:25`), which reloads the current page; the language links carry `language` rather than `action` (`language.jspf:6,10`).
- Develop's new pages use 13 message keys that neither bundle defines (`doc/review.md` B9).

## 4. Service layer

Services assemble DTOs from several repositories and convert between entities and DTOs by hand (`convertToPost`, `convertToUser`, …).

| Service | Uses |
|---|---|
| `PostService` | `PostRepository`, `UserRepository`, `CategoryRepository`, `PostCommentService`, `TagService` |
| `UserService` | `UserRepository`, `UserRoleRepository`, `UserInfoService`, `AuthenticationUtil` |
| `PostCommentService` | `PostCommentRepository`, `PostRepository` (to find a post by slug) |
| `TagService` | `TagRepository` |
| `CategoryService` | `CategoryRepository`; used by `SendPostAction` since develop |
| `UserInfoService` | `UserInfoRepository` |

- `ValidationUtil` holds static checks (`isPresented`, `isZeroLength`, `isZeroOrLess`, …) that throw `ValidationException`. Email, login and password validation currently only check for non-empty strings.
- `AuthenticationUtilImpl` wraps jBCrypt: `checkpw` to authenticate, and `gensalt` with 10 rounds in `createNewPassword`, which returns the salt instead of a hash (`doc/review.md` A2).
- `UserService.save` checks that the email and login are free before inserting (develop), so `registrate` returns an empty `Optional` for a taken one.
- `PostService.save` sets `createdAt` (and `publishedAt` when published), inserts the post, then adds its tags through `TagService.addPostTag`, which looks each tag up by title and creates it if missing.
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

- **`ConnectionPoolImpl`** — configured from `db.properties` (`driver`, `url`, `username`, `password`, `initialConnections`, `maxConnections`, `waitIfBusy`). Keeps the `availableConnections` and `busyConnections` vectors, opens extra connections on a background thread up to the maximum, and blocks callers when the pool is exhausted and `waitIfBusy` is true.
- **`EntityManagerFactoryImpl` / `EntityManagerImpl`** — one shared `EntityManager` for the whole application. It offers `add`, `update`, `find`, `remove` by `Table`, and `createQuery(...)` overloads for criteria objects or raw SQL with `?` parameters. `createQuery` runs the statement immediately and returns its result; it does not build a deferred query.
- **Criteria objects** — each one holds a `Root` with a `SortedMap` of SQL clause → `Entry` (expression text plus bound values). A comparator fixes clause order (`SELECT`, `FROM`, `WHERE`, `ORDER BY`), and `AbstractCommonQuery.parse` concatenates them into a `Statement`. The only predicate is `CriteriaBuilder.equal(column, value)`, and a query can hold one `WHERE` entry plus one `ORDER BY`, so criteria queries are limited to a single equality condition on a single table, optionally sorted (develop's feed query uses both, `PostRepositoryImpl.java:126-129`).
- **`QueryExecutorImpl`** — borrows a connection, binds values with `setObject`, runs the statement, and for selects builds objects by calling `table.constructor()` and then `Field.set` for each column using `ResultSet.getObject(column, field.fClass())`. With the pinned Connector/J 8.0.16, a NULL numeric column is read as 0 and a NULL boolean as `false` (`doc/review.md` D2). For updates it returns the generated key. `getSingleResult` returns the first row or null.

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

The `nullable` flag is checked on insert and on update: a null value in a non-nullable field throws a `NullPointerException` (not a mapper exception) before any SQL is sent. It cannot fire for primitive fields. The id column is omitted from inserts (auto-increment), but UPDATE writes every column, the id included (`doc/review.md` D1).

### Repositories

`AbstractBaseRepository<T>` resolves its `Table` from `BlogMetadata` and implements `getAll`, `add`, `find`, `update`, `remove`, `removeById` through the `EntityManager`. Concrete repositories add finders:

- single-table equality lookups mostly use criteria, e.g. `cs.select(cs.where(cb.equal(table.getColumn("p_title"), title)))`;
- joins use raw SQL with `QueryUtils.cols(table)` as the select list (`PostRepositoryImpl.getByTag`, `getByCategorySlug`, `getPostWithUserComment`, `TagRepositoryImpl.getByPostId`), and so do several single-table queries that need two conditions or were written that way (`PostRepositoryImpl.getByUserId`, `getPublishedByUserId`, `getBySlug`, `PostCommentRepositoryImpl.getByPostIdAndUserLogin`);
- the `post_tag` link table has no entity; `TagRepositoryImpl` inserts and deletes its rows with raw SQL (`addPostTag`, `removePostTag`).

`table.getColumn(name)` validates the column name against the metadata and throws `NoSuchColumnException` for unknown names. It is used by the 9 criteria column references; the 11 raw SQL statements spell table and column names inline.

`UserRoleRepositoryImpl` overrides `find` and `getByRole` with a hardcoded in-memory map of the three roles instead of reading the table; the inherited `getAll` still reads the database (`doc/review.md` D7).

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
        varchar c_slug
    }
    post {
        bigint p_id PK
        bigint p_u_id FK
        bigint p_c_id FK
        varchar p_title UK
        varchar p_slug UK
        tinyint p_published
        text p_content
        datetime p_createdAt
        datetime p_updatedAt
        datetime p_publishedAt
    }
    post_comment {
        bigint pc_id PK
        bigint pc_p_id FK
        varchar pc_u_login UK
        text pc_text
        datetime pc_publishedAt
    }
    tag {
        bigint t_id PK
        varchar t_title
    }
    post_tag {
        bigint pt_p_id PK
        bigint pt_t_id PK
    }
```

Columns are prefixed with an abbreviation of their table (`p_`, `u_`, `pc_`, `pt_`, …), and foreign keys embed the target's prefix (`p_u_id` → `user.u_id`). `post_comment` references its author by login (`pc_u_login`), not by a foreign key, and that column is `UNIQUE`. `create.sql` drops and recreates the `blog` database and seeds roles, one user (the admin, without a `user_info` row and with a plaintext password) and three categories. It then aborts at the first post insert, because the posts reference users that do not exist, so the posts, comments and tags it contains are never loaded (`doc/review.md` F1).

## 6. Cross-cutting concerns

- **Internationalisation.** `LocaleFilter` puts `lang` in the session; a request with a `language` parameter switches it and redirects back to the `latest` URL. JSPs read strings with `fmt:message` from the `Blog-messages` bundle (English and Russian).
- **Caching.** The filter sets `Cache-Control: private, no-store, no-cache, must-revalidate` on every controller response.
- **Transactions.** Each statement runs on its own connection with its own commit. There is no transaction spanning several statements, so multi-step operations such as `UserService.save` (insert `user_info`, then `user`) and `PostService.save` (insert the post, then its tags) are not atomic.
- **Error handling.** Only checked exceptions are handled. Actions catch the service exceptions and log them with Log4j. `DefaultAction` and `RelatedPostAction` then carry on with a null model attribute, and the JSPs render "Some error happened". Seven other actions then dereference a null `Optional`, which ends in HTTP 500 (`doc/review.md` B10). Unchecked exceptions also escape as HTTP 500 with Tomcat's stack-trace page: the mapper's `NullPointerException`s, BCrypt's `IllegalArgumentException`, the `RuntimeException`s that `SendPostAction` and `SendCommentAction` throw on purpose, and the NPE for an unknown action. There is no error page.
- **Logging.** Log4j 2 (2.26.1 with `log4j-web` since phase 0). `log4j2.xml` logs `by.bsuir.blog` at `info` to a rolling file under a hardcoded Windows directory (`log4j2.xml:4`), which on Linux becomes a directory with that literal name in Tomcat's working directory (observed), and everything at `warn` to the console. `LocaleFilter` still prints every URL with `System.out` (`doc/review.md` H5, B7).
- **Configuration.** DB settings are in `db.properties` on the classpath. On develop the Tomcat deploy credentials were in `pom.xml`; since phase 0 they come from `~/.m2/settings.xml`.

## 7. Known gaps and defects

These were first found on main. Each item now says how it stands on develop; `doc/review.md` has the full findings.

**Unfinished features**

- Posts: `SendPostAction` now saves posts (**fixed on develop**). Saving needs a hand-typed unique slug, and failures give no feedback (`doc/review.md` F6, B11).
- `JoinAction` returned null and was not registered — **no longer applicable**: it is gone, and `LogoutAction` took its place.
- Unregistered navbar links: `latestPost` is now registered (**fixed on develop**). "Profile settings" now links to `changeSettings`, which is still not registered, so it ends in a `NullPointerException` in `Controller`.
- A logout and a comment form now exist (**fixed on develop**). There is still no role-based access control: any logged-in user can publish, and `writePost` is reachable without logging in.
- `base.tag` links `css/style.css`, which does not exist (only `main.css` and `login.css` do) — unchanged.
- New on develop: the sign-up form sends `login` while `SignInAction` reads `userLogin`, so registration through the UI always fails (`doc/review.md` B8).
- New on develop: 13 message keys used by the new pages are missing from both bundles (`doc/review.md` B9).
- New on develop: `AuthenticationFilter` is an empty, undeclared class (`doc/review.md` A10).

**Defects**

- `AuthenticationUtilImpl.createNewPassword` returns `BCrypt.gensalt(...)` — a salt, not a hash of the password. Users registered through `signin` therefore cannot log in — unchanged.
- `LoginAction` checked the session attribute `email` to detect an existing login — **fixed on develop** (the check was removed). Develop's `SignInAction` now has the same kind of mistake: it checks `userLogin` (`SignInAction.java:48`), while the login is stored under `login`.
- `SignInAction` set the session `login` even when registration threw an exception, which let anyone take over an existing login — **fixed on develop** (`doc/review.md` A1).
- `PostServiceImpl.update` calls `postRepository.add`, inserting a new row instead of updating (`PostServiceImpl.java:186`) — unchanged.
- `PostRepositoryImpl.getAllOrderByPublishedDate(asc)` ignored its argument — **no longer applicable**: it was replaced by `getLatestPost`, which sorts newest first.
- `post_comment.pc_u_login` is declared `UNIQUE`, which allows each user only one comment in the whole system — unchanged, and now reachable: the second comment ends in HTTP 500.
- `UserServiceImpl.convertToUser` creates a `UserServiceException` for a failed role lookup without throwing it (`UserServiceImpl.java:139`) and then dereferences the role. That path cannot be reached: `UserRoleRepositoryImpl.find` is an in-memory override that never throws `RepositoryException`, and an unknown role id already fails at `orElseThrow` (`:137`) — unchanged.
- `TagRepositoryImpl` threw `TagRepositoryException` without the cause — **fixed on develop**.
- `QueryExecutorImpl.execute` commits before running the select, so every SELECT leaves a transaction open on its pooled connection. Both executor methods call `ps.close()` / `con.rollback()` in paths where `ps` or `con` may be null. That masks the original exception and, worse, skips `pool.free(con)`, so a connection whose `setAutoCommit` fails (for example one the server dropped) leaks from the pool for good; after ten leaks every request blocks (`doc/review.md` C1, C3) — unchanged. Observed on 2026-11-16: the open transaction and its metadata lock, and the masking NPE after a MySQL restart; the exhaustion was not tested.
- `ConnectionPool.closeAll()` is never called; `Controller.destroy()` leaves connections open on undeploy, and the driver is never deregistered — unchanged, and observed on redeploy (Tomcat's leak warnings).
- New on develop: seven actions dereference a null `Optional` after logging an exception (`doc/review.md` B10).
