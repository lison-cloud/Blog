# Blog — architecture

This document describes the architecture of the Blog web application as it exists in the code today, including the parts that are unfinished. For build and deploy commands see `CLAUDE.md`.

## 1. Overview

Blog is a classic server-rendered Java web application packaged as a WAR (`by.bsuir:blog`, Java 8, Servlet 3.1, JSP 2.3 + JSTL) and backed by MySQL. It uses no framework: the front controller, the object wiring (singletons), and the persistence layer (`by.bsuir.blog.mapper`, a small JPA-Criteria-like library) are all hand-written.

| Concern | Choice |
|---|---|
| Build / packaging | Maven, `war`, deployed with `tomcat7-maven-plugin` under context path `/blog` |
| Web tier | One servlet (`Controller`), one filter (`LocaleFilter`), JSP views |
| Persistence | Custom `mapper` package over plain JDBC, own connection pool |
| Database | MySQL (`mysql-connector-java` 8.0.16), schema in `src/main/resources/create.sql` |
| Passwords | jBCrypt |
| i18n | `Blog-messages_{en,ru}.properties` via JSTL `fmt` |
| Tests | None |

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
| `filter` | `LocaleFilter`, language selection and no-cache headers |
| `action` | One `Action` per use case; `ActionFactoryImpl` maps the `action` parameter to an instance |
| `service` | Business logic, validation, entity ↔ DTO conversion |
| `repository` | Data access per table, built on the mapper |
| `mapper` | Generic persistence library: connection pool, criteria queries, executor. Knows nothing about the blog domain |
| `metadata` | Blog-specific table descriptions (`Table` implementations) that the mapper uses instead of reflection or annotations |
| `entities` | Row-shaped classes with foreign-key ids (`PostEntity`, `UserEntity`, `PostCommentEntity`) |
| `dto` | View-facing objects (`Post`, `User`, `PostComment`) and simple persisted types (`Category`, `Tag`, `UserInfo`, `UserRole`) |

Dependencies point strictly downwards: actions call services, services call repositories (and occasionally other services), repositories call the mapper.

### Conventions shared by all layers

- **Singletons instead of DI.** Every action, service and repository has a private constructor and a static `getInstance()` (double-checked locking). Dependencies are resolved in the constructor by calling `getInstance()` on the implementation class.
- **Interface + `impl/`.** The interface lives in the package root, the implementation in `impl/`.
- **Checked exception per layer.** `MapperException` → `RepositoryException` (with per-repository subclasses) → `*ServiceException`. Each layer catches the exception of the layer below and wraps it. `ValidationException` is thrown by services for bad input.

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
    A->>S: postBySlug(slug)
    S-->>A: Post DTO
    A->>A: request.setAttribute("post", post)
    A-->>C: "/WEB-INF/pages/postDetail.jsp"
    C->>V: forward
    V-->>B: HTML
```

- `index.jsp` only redirects to `controller`, so every page is served from the single URL `/blog/controller`; pages differ only by query string.
- `Controller.init()` calls `AbstractBaseRepository.initRepository("db.properties")`, which creates the connection pool and the `EntityManagerFactory`. The servlet is `load-on-startup`, and nothing in the persistence layer works before this has run.
- `Action.execute()` returns a view string. If it starts with `/blog`, the controller sends a redirect to it; otherwise it forwards to it. The `/blog` context path is therefore hardcoded in the redirect convention.

### Actions

| `action` value | Class | Parameters | Result |
|---|---|---|---|
| *(missing or empty)* | `DefaultAction` | — | All posts → `main.jsp` |
| `login` | `LoginAction` | `email`, `password` | Sets session `login`, redirects to `/blog`; on failure `login.jsp` with `login_failure` |
| `signin` | `SignInAction` | `email`, `login`, `password` | Registers a user with role `user`, sets session `login`, redirects to `/blog` |
| `postdetail` | `PostDetailAction` | `postSlug` | Post with comments → `postDetail.jsp` |
| `relatedpost` | `RelatedPostAction` | `category` (slug) or `tag` (title) | Filtered posts → `main.jsp` |
| `userprofile` | `UserProfileAction` | `userLogin` | `userProfile.jsp` |
| `userpost` | `UserPostAction` | `userLogin` | User's posts → `userPost.jsp` |
| `usercomment` | `UserCommentAction` | `userLogin` | Posts the user commented on → `userComment.jsp` |
| `userhome` | `UserHomeAction` | session `login` | Current user → `userHome.jsp` |
| `writepost` | `WritePostAction` | — | `postWrite.jsp` |
| `sendpost` | `SendPostAction` | `postTitle`, `postBody` | Stub: prints the values, returns `main.jsp` |

The `action` value is lower-cased before lookup, so JSPs use camel case (`postDetail`) freely.

### Session state

| Attribute | Set by | Meaning |
|---|---|---|
| `login` | `LoginAction`, `SignInAction` | Login of the authenticated user; its presence is the only authentication check |
| `lang` | `LocaleFilter` | Current locale (`en` by default), read by `fmt:setLocale` |
| `latest` | `LocaleFilter` | Last non-language-switch URL, used as the redirect target after a language switch |

There is no authentication or authorisation filter, and user roles (`admin`, `writer`, `user`) are stored but never checked.

### Views

- `web.xml` prepends `fragment/style.html` (fonts and `css/main.css`) and `fragment/base.jspf` (taglib declarations, `fmt:setLocale`, `fmt:setBundle`) to every JSP via `include-prelude`.
- Pages are wrapped by the tag file `WEB-INF/tags/template/base.tag` (`<template:base htmlTitle="...">`), which renders header, navbar and footer around the page body. `login.jsp` and `signin.jsp` are standalone pages with `css/login.css`.
- Reusable fragments: `post.jspf` (post list), `tag.jspf`, `userDetail.jspf`, `navbar.jspf`, `header.jspf`, `language.jspf`.
- `WEB-INF/tld/blog.tld` exposes `blog:abbreviate` (commons-lang3 `StringUtils.abbreviate`) for post previews.
- All links are built as `<c:url value=''>` plus an `action` parameter, i.e. relative to the current `/blog/controller` URL.

## 4. Service layer

Services assemble DTOs from several repositories and convert between entities and DTOs by hand (`convertToPost`, `convertToUser`, …).

| Service | Uses |
|---|---|
| `PostService` | `PostRepository`, `UserRepository`, `CategoryRepository`, `PostCommentService`, `TagService` |
| `UserService` | `UserRepository`, `UserRoleRepository`, `UserInfoService`, `AuthenticationUtil` |
| `PostCommentService` | `PostCommentRepository` |
| `TagService` | `TagRepository` |
| `CategoryService` | `CategoryRepository` |
| `UserInfoService` | `UserInfoRepository` |

- `ValidationUtil` holds static checks (`isPresented`, `isZeroLength`, `isZeroOrLess`, …) that throw `ValidationException`. Email, login and password validation currently only check for non-empty strings.
- `AuthenticationUtilImpl` wraps jBCrypt (`checkpw`, 10 rounds).
- Building one `Post` DTO costs several queries (category, tags, author, and comments for the detail view), so post lists are N+1 by design.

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

- **`ConnectionPoolImpl`** — configured from `db.properties` (`driver`, `url`, `username`, `password`, `initialConnections`, `maxConnections`, `waitIfBusy`). Keeps `available` and `busy` vectors, opens extra connections on a background thread up to the maximum, and blocks callers when the pool is exhausted and `waitIfBusy` is true.
- **`EntityManagerFactoryImpl` / `EntityManagerImpl`** — one shared `EntityManager` for the whole application. It offers `add`, `update`, `find`, `remove` by `Table`, and `createQuery(...)` overloads for criteria objects or raw SQL with `?` parameters.
- **Criteria objects** — each one holds a `Root` with a `SortedMap` of SQL clause → `Entry` (expression text plus bound values). A comparator fixes clause order (`SELECT`, `FROM`, `WHERE`, `ORDER BY`), and `AbstractCommonQuery.parse` concatenates them into a `Statement`. The only predicate is `CriteriaBuilder.equal(column, value)`, and a query can hold one `WHERE` entry, so criteria queries are limited to a single equality condition on a single table.
- **`QueryExecutorImpl`** — borrows a connection, binds values with `setObject`, runs the statement, and for selects builds objects by calling `table.constructor()` and then `Field.set` for each column using `ResultSet.getObject(column, field.fClass())`. For updates it returns the generated key.

### Metadata instead of reflection

The mapper never inspects classes. Each persisted class has a hand-written `Table` in `metadata/impl/` that supplies the table name, the id column, a constructor reference, and a map of column name → `DefaultField(getter, setter, javaType, nullable)`. `BlogMetadata` registers them by class:

| Class | `Table` | DB table |
|---|---|---|
| `UserEntity` | `UserEntityMetadata` | `user` |
| `PostEntity` | `PostEntityMetadata` | `post` |
| `PostCommentEntity` | `PostCommentEntityMetadata` | `post_comment` |
| `UserRole` | `UserRoleMetadata` | `user_role` |
| `UserInfo` | `UserInfoMetadata` | `user_info` |
| `Tag` | `TagMetadata` | `tag` |
| `Category` | `CategoryMetadata` | `category` |

The `nullable` flag is used on insert: a null value in a non-nullable field throws before any SQL is sent. The id column is always omitted from inserts (auto-increment).

### Repositories

`AbstractBaseRepository<T>` resolves its `Table` from `BlogMetadata` and implements `getAll`, `add`, `find`, `update`, `remove`, `removeById` through the `EntityManager`. Concrete repositories add finders:

- single-table lookups use criteria (`cs.select(cs.where(cb.equal(table.getColumn("p_slug"), slug)))`);
- joins use raw SQL with `QueryUtils.cols(table)` as the select list (`PostRepositoryImpl.getByTag`, `getAllByCategorySlug`, `getPostWithUserComment`, `TagRepositoryImpl.getAllByPostId`);
- the `post_tag` link table has no entity; `TagRepositoryImpl` inserts and deletes its rows with raw SQL.

`table.getColumn(name)` validates the column name against the metadata and throws `NoSuchColumnException` for unknown names.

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
        varchar pc_u_login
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

Columns are prefixed with an abbreviation of their table (`p_`, `u_`, `pc_`, `pt_`, …), and foreign keys embed the target's prefix (`p_u_id` → `user.u_id`). `post_comment` references its author by login (`pc_u_login`), not by a foreign key. `create.sql` drops and recreates the `blog` database and seeds roles, one user, three categories, posts, comments and tags.

## 6. Cross-cutting concerns

- **Internationalisation.** `LocaleFilter` puts `lang` in the session; a request with a `language` parameter switches it and redirects back to the `latest` URL. JSPs read strings with `fmt:message` from the `Blog-messages` bundle (English and Russian).
- **Caching.** The filter sets `Cache-Control: private, no-store, no-cache, must-revalidate` on every controller response.
- **Transactions.** Each statement runs on its own connection with its own commit. There is no transaction spanning several statements, so multi-step operations such as `UserService.save` (insert `user_info`, then `user`) are not atomic.
- **Error handling.** Actions catch service exceptions, print the stack trace and carry on with a null model attribute; the JSPs render a "Some error happened" placeholder. There is no error page and no logging framework (`System.out` / `printStackTrace` only).
- **Configuration.** DB settings are in `db.properties` on the classpath; Tomcat deploy credentials are in `pom.xml`.

## 7. Known gaps and defects

These were found while reading the code; none has been fixed.

**Unfinished features**

- `SendPostAction` does not save the post, so posts cannot be created through the UI.
- `JoinAction` returns null and is not registered in `ActionFactoryImpl`.
- The navbar links to `latestPost` and `changeProfileSettings`, which are not registered. Any unknown `action` value makes `ActionFactoryImpl` return null and `Controller` throw a `NullPointerException`.
- There is no logout, no comment form, and no role-based access control; `writePost` is reachable without logging in.
- `base.tag` links `css/style.css`, which does not exist (only `main.css` and `login.css` do).

**Defects**

- `AuthenticationUtilImpl.createNewPassword` returns `BCrypt.gensalt(...)` — a salt, not a hash of the password. Users registered through `signin` therefore cannot log in.
- `LoginAction` checks the session attribute `email` to detect an existing login, but the attribute it sets is `login`, so the check never fires.
- `SignInAction` sets the session `login` even when registration threw an exception.
- `PostServiceImpl.update` calls `postRepository.add`, inserting a new row instead of updating.
- `PostRepositoryImpl.getAllOrderByPublishedDate(asc)` ignores its argument and always sorts ascending.
- `post_comment.pc_u_login` is declared `UNIQUE`, which allows each user only one comment in the whole system.
- `UserServiceImpl.convertToUser` creates a `UserServiceException` for a failed role lookup without throwing it, then dereferences the null role.
- `TagRepositoryImpl` throws `TagRepositoryException` without the cause, losing the original error.
- `QueryExecutorImpl.execute` commits before running the select, and both executor methods call `ps.close()` / `con.rollback()` in paths where `ps` or `con` may be null, which masks the original exception.
- `ConnectionPool.closeAll()` is never called; `Controller.destroy()` leaves connections open on undeploy.
