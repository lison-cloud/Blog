# Blog — architecture

*Originally written against `main` (aec5da2) on 2026-11-16 and reconciled with `develop` (28e5c76) the same day. It describes the develop code, including the parts that are unfinished, and includes the corrections listed by the later reviews (`doc/review.md` §4, `doc/features.md` §7, `doc/naming.md` §9, `doc/stack.md` §6). The phase 0 build commits on `finish-blog` (6ecc9c0 to 2f8a349) changed only the build, tests and local setup. Phases 1 and 2 (e28a6a4..52b1bc8 and 503a917..2b11202, 2026-11-16) changed the application; phase 3 (983dcac..30a1ede, finished on 2026-11-25) rewired the objects and made the write path correct and transactional. This version describes the code after phase 4 (part 1 4d448c5..0b77620, part 2 b747c29..faf79d1, 2026-11-25) and the first two parts of phase 5 (8424e22..71bc8e5, the same day: pagination, scheduled publishing, search, RSS, Markdown; a760438..d220661: profile settings, the per-request account check, categories from the database, the tag index and the admin area), the third part of phase 5 (211df43..5ec1577: phone layout, accessibility, the local font) and phase 6 (abeb653..89288ec, finished on 2026-11-29: Jakarta EE 11, Java 17, Tomcat 11, CI, browser checks), and the first part of phase 7 (fd7c094..b834969, 2026-11-30: dead code removed, one `TableBuilder` for the metadata, `ActionResult` in place of the `/blog` redirect convention, fakes that compare like MySQL), and section 7 says how each known gap stands. Phase 8 part 2 (2026-12-07) added the readable addresses of the reading pages, the router, the sitemap and `robots.txt` (§3, "Routing and readable addresses"). For build and deploy commands see `CLAUDE.md`.*

Path conventions: Java files are relative to `src/main/java/by/bsuir/blog/`; `pages/` and `fragment/` mean `src/main/webapp/WEB-INF/pages/` and `.../fragment/`.

## 1. Overview

Blog is a classic server-rendered Java web application packaged as a WAR (`by.bsuir:blog`, Java 17, Jakarta EE 11, for Tomcat 11; Java 8 and `javax` until phase 6) and backed by MySQL. It uses no framework: the front controller, the object wiring (a composition root with constructor injection, since phase 3), and the persistence layer (`by.bsuir.blog.mapper`, a small JPA-Criteria-like library) are all hand-written.

| Concern | Choice |
|---|---|
| Build / packaging | Maven, `war`, context path `/blog` by default (any works since phase 7; Cargo's `blog.context` property), compiled with `--release 17` (phase 6). The Maven wrapper (Maven 3.9.16) since phase 0; local runs with Cargo on Tomcat 11.0.29 (Tomcat 9.0.123 until phase 6); deploying to a running Tomcat through Cargo's remote deployer (`cargo:redeploy@manager`), which replaced `tomcat7-maven-plugin` in phase 6. CI (phase 6): GitHub Actions (`.github/workflows/ci.yml`) builds and runs the unit tests on JDK 17 and 25 and the integration tests on JDK 17, on every push and pull request |
| Web tier | Two servlets (`Controller`, and since phase 8 part 2 `Router`, which forwards the readable addresses to it), four filters (`EncodingFilter`, Log4j's `Log4jServletFilter`, since phase B part 1 of `doc/cloud-plan.md` `SessionFilter`, and `LocaleFilter`), two listeners (Log4j's and `PersistenceListener`), JSP views with Jakarta Tags 3.0 (JSTL, taglib URIs `jakarta.tags.*`). Since phase 6 the code is on the `jakarta.*` namespace: `web.xml` declares Servlet 6.1 and the code compiles against the provided Jakarta Servlet 6.1.0 and Pages 4.0.0 APIs (Tomcat 11: Servlet 6.1, Pages 4.0, EL 6.0). The WAR was also observed to run on Tomcat 10.1, which logs an unknown-version warning for the 6.1 descriptor, but Tomcat 11 is the target (`doc/stack.md`). Until phase 6 it was `javax.servlet` with Servlet 3.1, which phase 1's `changeSessionId()` needed (`doc/review.md` H1) |
| Persistence | Custom `mapper` package over plain JDBC, own connection pool (kept and fixed in place in phase 2), thread-bound transactions (phase 3) |
| Database | MySQL 8.4 with Connector/J 26.10.0 (`com.mysql:mysql-connector-j`, since phase 2); since phase B part 4 of `doc/cloud-plan.md` the schema is built by numbered migration scripts (`src/main/resources/db/migrations`, packaged) and a hand-written runner (`by.bsuir.blog.migrate`); the development database and seed data are in `src/main/sql` (`create.sql`, `seed-dev.sql`), which is not packaged. The application connects as `blog`, which may only read and change rows. Observed working against MySQL 8.4.13 on 2026-11-16, also through Docker Compose |
| Passwords | jBCrypt |
| Logging | Log4j 2 (`log4j-api`, `log4j-core`, and `log4j-jakarta-web`, which starts and stops it with the application), configured by `src/main/resources/log4j2.xml`, writing `${catalina.base}/logs/blog.log`; added on develop at 2.16.0, upgraded to 2.26.1 with `log4j-web` in phase 0, `log4j-jakarta-web` since phase 6 |
| i18n | `Blog-messages_{en,ru}.properties` via Jakarta Tags `fmt`; UTF-8 files since phase 6 |
| Tests | None on develop. After phase 7 part 2, 573 JUnit 6 unit tests (`*Test`, Surefire) that need no database: the mapper, pool, executor and transaction manager (with `Proxy`-based fake JDBC objects), every service on in-memory fake repositories, the controller, access control, CSRF and the actions on fake servlet objects, the composition root's access table, the views' source (message keys, CSRF fields, page skeleton and labels), the Markdown renderer's safety, and the metadata against `create.sql`. And 111 integration tests (`*IT`, Failsafe, `./mvnw clean verify -Pit`) that run the real repositories and services on MySQL 8.4.13 in the Compose service `db-it`. CI runs both. The browser checks in `src/test/browser/` (Playwright with axe-core in Chromium, Firefox and WebKit, phase 6) are run by hand, not in CI |

## 2. Layers

```mermaid
flowchart TD
    Browser -->|"GET /blog/post/slug, /blog/tag/..., /blog/ (readable)"| EncodingFilter
    Browser -->|"GET/POST /blog/controller?action=... (forms, settings, admin)"| EncodingFilter
    EncodingFilter --> LocaleFilter
    LocaleFilter -->|"readable address"| Router
    Router -->|"forward with action and parameters (RoutedRequest)"| Controller
    LocaleFilter --> Controller
    Controller -->|"301 for an old reading address"| Browser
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
    Repository -. "Table lookup" .-> Metadata["BlogMetadata (TableBuilder)"]
    Controller -->|"forward"| JSP["JSP view (WEB-INF/pages)"]
    Controller -->|"ActionResult.redirect: context path + path"| Browser
```

| Package | Role |
|---|---|
| `controller` | `Controller`, the front-controller servlet; `Router` (phase 8 part 2), the servlet of the readable addresses, which forwards each to the controller with its action and parameters (`RoutedRequest`) |
| `routing` | (phase 8 part 2) `Routes`, the URL scheme of the reading pages in both directions (path → `Route`, action and parameters → path) and the builders every link to a reading page comes from (`blog:postPath` and the other EL functions); `Route`, an action with the parameters its path carries |
| `filter` | `EncodingFilter` (phase 1), UTF-8 request decoding, first in the chain; `SessionFilter` (cloud phase B part 1), the sessions from MySQL (below); `LocaleFilter`, language selection and no-cache headers. The empty `AuthenticationFilter` of develop was deleted in phase 4 (26bfc0b): access is checked by the controller |
| *(root)* | `CompositionRoot` (phase 3), which builds every repository, service and action and wires them through their constructors |
| `listener` | `PersistenceListener` (phase 2), which starts the connection pool, has `CompositionRoot` build the application and stores its `ActionFactory` in the `ServletContext` before the controller is created, and shuts persistence down when the application stops |
| `action` | One `Action` per use case; `ActionFactoryImpl` maps the `action` parameter to a `RegisteredAction` (the action plus its access rule, phase 4), from the map `CompositionRoot` builds. The `Action` interface also holds the request-parameter name constants (develop) and `notFound`/`forbidden` |
| `session` | (cloud phase B part 1, C8) The session store's web side: `SessionState` (one request's session: lazy read, writes, cookie), `StoredSession` (the `HttpSession`), `SessionRequest` and `SessionResponse` (the wrappers), `SessionAttributes` (the typed encoding of the attributes) |
| `security` | (phase 4) `SessionUser`, the logged-in user kept in the session; `Access` and `AccessRule`, who may run an action and with which HTTP methods; `AccessControl`, the check the controller makes before every action, and the safe log-in target (`safeTarget`, `rememberTarget`, `takeTarget`); `CsrfToken`, the per-session token every POST must carry; `PostVisibility`, who may see a post (a draft, and a scheduled post until its date: its author and admins) |
| `view` | (phase 4) `TextFormat`, the plain-text-to-HTML conversion behind the EL function `blog:paragraphs`; (phase 5) `Markdown` (post bodies to safe HTML, `blog:markdown`, and to plain-text excerpts, `blog:excerpt`), `Pagination` (the newer/older addresses, `blog:pageUrl`), `RssFeed` (the RSS 2.0 document) and `SiteUrl` (absolute addresses from the request); (phase 5 part 2) `Notice` (one-time messages after a redirect) and `NavigationMenu` (the navbar's categories) |
| `service` | Business logic, validation, entity ↔ DTO conversion |
| `repository` | Data access per table, built on the mapper; `Transactions` (phase 3), the services' way to run several repository calls in one transaction |
| `mapper` | Generic persistence library: connection pool (with its `ConnectionFactory`), criteria queries, executor, transaction manager. Knows nothing about the blog domain |
| `metadata` | Blog-specific table descriptions (`Table` implementations) that the mapper uses instead of reflection or annotations |
| `entities` | Row-shaped classes with foreign-key ids (`PostEntity`, `UserEntity`, `PostCommentEntity`). Since phase 7 part 2 `PostCommentEntity` refers to its author by id (`userId`, `pc_u_id`; review G3); `PostCommentRow` adds the author's login, read with a join |
| `dto` | View-facing objects (`Post`, `User`, `PostComment`) and simple persisted types (`Category`, `Tag`, `UserInfo`, `UserRole`) |

Dependencies point downwards: actions call services, services call repositories (and, for reading, occasionally other services), repositories call the mapper. Services do not import mapper types. `CompositionRoot.buildActionFactory(pool)` is the one place that wires layers together (phase 3, 78cb56f..76f6270): `PersistenceListener` builds the pool with `ConnectionPoolFactory` and calls it; it creates one `EntityManagerFactoryImpl`, the `Transactions` on its transaction manager, `BlogMetadata`, the seven repositories, the services and the actions, in that order, and returns the `ActionFactory` that the controller takes from the `ServletContext`. Building touches no database.

### Conventions shared by all layers

- **Constructor injection, no singletons** (phase 3). Every action, service and repository has a public constructor that takes its dependencies as interfaces and keeps them in `private final` fields; `CompositionRoot` creates each object once. The `getInstance()` singletons of develop are gone (`doc/review.md` E1–E3). The last of the old pattern, the mapper's cached `newInstance` factories, was removed in phase 7 (fd7c094): `EntityManagerFactoryImpl(pool)` builds its parts with their constructors, and the mapper keeps no static state.
- **Interface + `impl/`.** The interface lives in the package root, the implementation in `impl/`. Exceptions: `BlogMetadata`, `TableBuilder` and `AbstractBaseRepository` are implementations in package roots; the tables `TableBuilder` builds implement an interface from `mapper`.
- **Checked exception per layer.** Each layer catches the exception of the layer below and wraps it: mapper exceptions → `RepositoryException` (with per-repository subclasses for 6 of the 7 repositories; `UserInfoRepository` has none) → `*ServiceException` → `ActionException` (phase 1). `ValidationException` is thrown by services for bad input; `EmailTakenException` and `LoginTakenException` extend it. A repository insert or update that breaks a unique key throws `DuplicateKeyException` (phase 3), which services turn into a `ValidationException`; `UserService.delete` throws `UserHasContentException` for a user with posts or comments. `MapperException` is the superclass only of `InvalidQueryException` (phase 3); the other mapper exceptions are wrapped in it, and `CriteriaBuilderException` and `NoSuchColumnException` are unchecked (`doc/naming.md` §2.5).
- **`Optional` for single results** (develop). Repositories and services return `Optional<T>` for one-row lookups, and an empty one for "not found" (phase 1, `doc/review.md` B10); list finders return an empty list, also for an unknown login (phase 3).
- **Transactions for multi-row writes** (phase 3). A service that writes more than one row runs the writes as `transactions.inTransaction(() -> …)`; the work calls repositories only.
- **Updates are load-modify-save** (phase 3). A service loads the stored entity, changes the fields the operation may change and saves it; it never builds an entity for an UPDATE from a DTO.
- **Logging** (develop). Classes that log declare `private static final Logger LOGGER = LogManager.getLogger(<Class>.class)`; 9 classes do after phase 4: `Controller`, `LocaleFilter`, `PersistenceListener`, `UserServiceImpl`, `AuthenticationUtilImpl`, `ConnectionPoolFactory`, `ConnectionPoolImpl`, `QueryExecutorImpl` and `TransactionManagerImpl` (phase 3). `WritePostAction` no longer logs. Since phase 1 actions no longer log and carry on; they wrap the exception in `ActionException`, and the controller logs it once.

## 3. Web tier

### Request lifecycle

```mermaid
sequenceDiagram
    participant B as Browser
    participant F as EncodingFilter, SessionFilter, LocaleFilter
    participant C as Controller
    participant A as Action
    participant S as Service
    participant V as JSP

    B->>F: /blog/controller?action=postDetail&postSlug=...
    F->>F: UTF-8 request encoding
    F->>F: Wrap request and response: the session from MySQL, read on first use if the cookie is sent
    F->>F: Switch "lang" on a language parameter (only then a new session)
    F->>C: chain.doFilter
    C->>C: NavigationMenu.addTo(request): navbar categories (cached)
    C->>S: AccountCheck: getAccount(session user id), when logged in
    S-->>C: login, role, password stamp: update or end the session
    C->>C: factory.getAction(request)
    C->>C: AccessControl.check(rule, request): method, CSRF token (POST), log-in, role
    C->>A: execute(request, response)
    A->>S: getBySlug(slug)
    S-->>A: Optional<Post>
    A->>A: request.setAttribute("post", post)
    A-->>C: "/WEB-INF/pages/postDetail.jsp"
    C->>V: forward
    V-->>B: HTML
    F->>F: Write the session if it changed (earlier if a redirect or the body goes out first)
```

- Since phase 8 part 2 the reading pages have readable addresses (`/blog/post/<slug>`, `/blog/tag/<title>`, the home page `/blog/`, …; "Routing and readable addresses" below): the `Router` servlet resolves them and forwards to the controller, which then works exactly as for `/blog/controller?action=...`. Forms, the editor, the settings and the admin area keep their `/blog/controller?action=...` addresses. `index.jsp` only redirects to the context root. Until phase 8 part 2 every page was served from `/blog/controller`, pages differing only by query string.
- At startup `PersistenceListener` builds the connection pool from `db.properties` (with `BLOG_DB_*` environment overrides), calls `CompositionRoot.build(pool)` and stores the resulting `Application` (action factory, `AccountCheck`, `NavigationMenu`; phase 5; the `SessionService` since cloud phase B part 1) in the `ServletContext` (`Application.CONTEXT_ATTRIBUTE`); `SessionFilter` and the `load-on-startup` controller take it from there. The database need not be reachable: the pool connects when the first request needs it.
- `Action.execute()` returns an `ActionResult` (phase 7, 4b8ab0c) and throws `ActionException`. `ActionResult.forward(view)` makes the controller forward to a JSP; `ActionResult.redirect(path)` names a path inside the application (`/controller?action=settings`, or a readable path from `Routes` such as `/post/<slug>`; `ActionResult.home()` is `/`, `/controller` until phase 8 part 2), and the controller redirects to `request.getContextPath()` followed by it, so the application works under any context path (observed under `/blog` and `/journal`). An action that writes the whole response itself (only `RssAction`, phase 5) returns `ActionResult.written()`, and the controller then does neither. Until phase 7 the view was a string, redirected when it started with `/blog` (`doc/review.md` B5).
- `ActionFactory.getAction` returns an `Optional`; an `action` value that is not in the map is answered with 404 (phase 1). Actions answer 404 for a missing post, user, category, tag or comment through `Action.notFound(response)`, and 403 for someone else's post or comment through `Action.forbidden(response)`.
- **Access control (phase 4).** Each action is registered with an `AccessRule`: an `Access` (`ANYONE`, `MEMBER`, `WRITER` = writer or admin, `ADMIN`) and its HTTP methods (`get`, `post`, or `getAndPost` for a form shown by GET and acted on by POST). Before `execute` the controller asks `AccessControl.check`: a method the rule does not accept → 405 with an `Allow` header (HEAD counts as GET); a POST whose `csrf` field does not equal the session's token → 403; no logged-in user where one is needed → redirect to the log-in page, a GET being remembered in the session attribute `target`, to which `LoginAction` returns; a role that is not enough → 403. A log-in link can also name its target in the parameter `target` (the post's "Log in to write a comment" link does); `LoginAction` remembers it through the same attribute. Only a target that is the request's context path followed by `/controller` with a query of URL-safe characters, or (since phase 8 part 2) by a readable address of a page (`Routes.isReadableAddress`: path and query characters only, no empty, `.` or `..` segment, also encoded, no encoded slash or backslash, and a path that resolves to a page), is remembered, as the path inside the application, or followed (`AccessControl.safeTarget`), so it cannot redirect to another site. Ownership is not part of the rule: `editPost`, `updatePost`, `deletePost` and `deleteComment` load the stored row and compare its author with the session user. Visibility is not part of it either: `postDetail`, `sendComment`, `editPost`, `updatePost` and `deletePost` answer 404 for a draft that `PostVisibility` hides from the session user (phase 4 part 2), before any ownership check, so a draft's existence is not revealed.
- **CSRF (phase 4).** `CsrfToken` keeps 32 random bytes (`SecureRandom`, base64url) in the session attribute `csrf`, made when a page first renders a form and replaced at log-in and sign-up; every POST form includes `fragment/csrfField.jspf`, a hidden field filled by the EL function `blog:csrfToken` (since phase 7 part 2 `CsrfToken.of(request)`, which creates the session if there is none, so a page opens one only for a POST form). The comparison is `MessageDigest.isEqual`.
- **Account check (phase 5 part 2).** Before the access check, `security.AccountCheck` reads the session user's account by primary key (`UserService.getAccount`: id, login, role name and a stamp of the password hash, one join of `user` and `user_role`). A changed role or login replaces the session's `SessionUser`, so a promotion or demotion applies to this very request; a changed password (reset by an admin or changed in another session) or a deleted account ends the session as log-out does, and the request goes on as anonymous. It costs one statement per request of a logged-in user and keeps nothing in memory, so it is correct with several Tomcat instances without more work. Before, the role was copied at log-in and applied until the next one.
- **Navbar categories (phase 5 part 2).** `view.NavigationMenu` sets the request attribute `navCategories` from `CategoryService.getAll`, which caches the list until the next change made through the service; the 403, 404 and 500 pages of a request the controller handled have it too.
- The controller catches `ActionException` and the `ServletException`, `IOException` or `RuntimeException` of an action or view, logs it with the method, URI and action name, and sends 500. `web.xml` maps 403 to `forbidden.jsp`, 404 to `notFound.jsp`, 405 to `methodNotAllowed.jsp` and 500 to `error.jsp`.

### Routing and readable addresses (phase 8 part 2, S13)

The reading pages have readable addresses under the context path; `routing.Routes` holds the scheme, both directions, in one place:

| Readable address | `action` | Parameters from the path | Query |
|---|---|---|---|
| `/` | `latestPost` | — | `lang`, `page` |
| `/post/{slug}` | `postDetail` | `postSlug` | — |
| `/category/{slug}` | `relatedPost` | `category` | `lang`, `page` |
| `/tag/{title}` | `relatedPost` | `tag` (the rest of the path, so a title may hold `/`) | `lang`, `page` |
| `/author/{login}` | `userProfile` | `userLogin` | — |
| `/author/{login}/posts` | `userPost` | `userLogin` | `lang`, `page` |
| `/author/{login}/comments` | `userComment` | `userLogin` | — |
| `/archive/{yyyy}/{mm}` | `archive` | `year`, `month` (`01`–`12`) | `lang`, `page` |
| `/tags` | `tags` | — | — |
| `/about` | `about` | — | — |
| `/search` | `search` | — | `q`, `lang`, `page` |
| `/feed.xml` | `rss` | — | `lang` |
| `/sitemap.xml` | `sitemap` | — | — |
| `/robots.txt` | `robots` | — | — |

- **Language filter (phase 8 part 4, S9).** `lang` is `en` or `ru` (any other value is dropped, which lists every language); `Routes.readable` keeps it after `q` and before `page`, so pagination and the 301 of an old address keep it, and `Routes.feed(language)` builds `/feed.xml?lang=ru`. It is a query parameter, not a session's, so a filtered page is as sessionless as any reading page and can be shared.
- **Encoding.** A value is one path segment, UTF-8 percent-encoded: every character but `A-Z a-z 0-9 - . _ ~` is `%XX`, a space `%20` (`/post/%D0%BF%D1%83%D0%BB`, `/tag/C%2B%2B`, `/tag/Big%20Data`). A tag's slashes stay separators (`/tag/CI/CD`), because Tomcat refuses an encoded slash. A value that cannot be a segment (empty, `.`, `..`, with a backslash or a control character, or a slug or login with a slash) keeps its controller address (`/controller?action=postDetail&postSlug=a%2Fb`); there is no readable form to redirect to then.
- **Router.** `controller.Router` is mapped in `web.xml` to `""` (the context root), `/post/*`, `/category/*`, `/tag/*`, `/author/*`, `/archive/*`, `/tags`, `/about`, `/search`, `/feed.xml`, `/sitemap.xml` and `/robots.txt` (`Routes.URL_PATTERNS`; `RouterTest` checks that both agree). It joins the servlet path and path info (already decoded by Tomcat), asks `Routes.resolve` for the `Route` and forwards to `/controller` with a `RoutedRequest`, a wrapper whose parameters are the route's action and path parameters followed by the request's own query parameters; a route parameter hides a query parameter of the same name, so `?action=…` cannot change the page. An unknown path (`/post/a/b`, `/archive/2022/1`, `/tags/`) is 404 with the navbar's categories. The filter order is unchanged: `EncodingFilter`, `Log4jServletFilter`, then `LocaleFilter`, which is mapped to `/controller` and to the router servlet, so it runs once on the readable request (before the forward); the forward passes no filter. (Until cloud phase B it also recorded the readable address as `latest`.)
- **Same behaviour.** The controller sees a forwarded request with the same parameters as the old address: account check, access rule (every route is `get(ANYONE)`; `CompositionRootTest` checks it), CSRF (a POST to a readable address is 405), the action and its view are unchanged, and no session is opened. The address the browser used stays the request's (`FORWARD_REQUEST_URI`), so the canonical link and the language links name the readable address.
- **Old addresses.** A GET that reaches the controller directly (dispatcher type `REQUEST`) with a reading page's parameters is answered with **301** and `Location: <context path>` + `Routes.readable(...)`, keeping only the parameters the page reads (`page`, `q`): `/blog/controller?action=postDetail&postSlug=x` → `/blog/post/x`, `/blog/controller` → `/blog/`, `?action=rss` → `/blog/feed.xml`. POSTs, forms, the settings, the editor, the admin area and values without a readable form are not redirected.
- **Links and redirects** all come from `Routes` (the builders `post`, `category`, `tag`, `author`, `authorPosts`, `authorComments`, `archive`, `home`, `tagIndex`, `about`, `search`, `feed`, `sitemap`): the views through the `blog:…Path` EL functions, the canonical and Open Graph address and share links of a post (`blog:absoluteUrl(…, blog:postPath(slug))`), the RSS feed's links (`RssFeed`), the pagination of reading lists (`Pagination.url`, which asks `Routes.readable` with the page number replaced), and the actions' redirects (to the post after a comment, an edit of one, a pin, a save; to the author's posts after a draft is saved or a post deleted). Relative links in post bodies and the about texts resolve against the readable address (`author/admin` from `/about`).
- **Adding a readable page:** add its path to `Routes.resolve`, its parameters to `Routes.readable`, a builder and, for views, a `blog:…Path` function in `blog.tld`; map the path in `web.xml` and `Routes.URL_PATTERNS`; register its action `get(ANYONE)`; add it to `RoutesTest`, `RouterTest` and `CompositionRootTest.READABLE_PATHS`; give it to `SitemapXml` if search engines should list it.
- **Sitemap and robots.txt.** `/sitemap.xml` (`SitemapAction`, `view.SitemapXml`) lists absolute readable addresses (`SiteUrl.base`): home (with the newest `lastmod`), tag index, about, the categories, tags and months that have visible posts, and every visible post with `lastmod` = the later of its publication and update, W3C Datetime in UTC (`2022-01-01T11:43:00Z`). `PostService.getSitemap` reads it in four statements (`PostRepository.getSitemapPosts`, at most `SITEMAP_POSTS` = 45,000, and the sidebar's category, tag and month counts); at most 50,000 addresses are written. Drafts and scheduled posts never appear. `/robots.txt` (`RobotsAction`) allows `<context path>/`, disallows `<context path>/controller` and `<context path>/search` and names the sitemap absolutely. Crawlers read `robots.txt` only at the host's root, so under a context path it must be copied or proxied there. Neither opens a session.

### Actions

Fifty-three keys are registered (since phase 8 part 2 `sitemap` and `robots`, since part 3 the eight of the moderation queue and the writer requests; the count of forty-eight given after part 2 was three too many), in the map `CompositionRoot.buildActionFactory` builds, each with its rule; `latestpost` is an alias of the default action. "Rule" gives who may run it and its methods.

| `action` value | Class | Rule | Parameters | Result |
|---|---|---|---|---|
| *(missing or empty)*, `latestpost` | `DefaultAction` | anyone, GET | `page` | A page of the published posts (scheduled ones left out until their date), the pinned ones first, then newest first, each card with its number of comments, and the sidebar → `main.jsp`; a page that does not exist → 404 |
| `postdetail` | `PostDetailAction` | anyone, GET | `postSlug` | Post with comments, up to five related posts (same category or a shared tag, visible ones only), the notice of a pin and the sidebar → `postDetail.jsp`; an empty or unknown slug, or a draft or scheduled post for anyone but its author and admins → 404 |
| `archive` | `ArchiveAction` | anyone, GET | `year`, `month`, `page` | A page of the posts published in that month (UTC) that the public sees, newest first, with the sidebar → `main.jsp`; a missing, malformed or out-of-range year (1000–9999) or month, a month without visible posts, or a page that does not exist → 404 (phase 7 part 3) |
| `about` | `AboutAction` | anyone, GET | — | The about text in the reader's language (`view.AboutText`, Markdown from `src/main/resources/about/`) with the sidebar → `about.jsp` (phase 7 part 3) |
| `pinpost`, `unpinpost` | `PinPostAction` (two instances) | admin, POST | `postId` | Sets or clears `p_pinned` (that column only) and redirects to the post with a notice; an unknown id → 404 (phase 7 part 3) |
| `editcomment` | `EditCommentAction` | member, GET | `commentId` | The form to edit one's own comment → `commentEdit.jsp`; no comment, or one on a post the user may not see → 404 (checked first), someone else's, an admin's request included → 403 (phase 8 part 1) |
| `updatecomment` | `UpdateCommentAction` | member, POST | `commentId`, `comment-content` | The same checks, then `PostCommentService.update` (text and `pc_updatedAt`) and a redirect to `postDetail` with `#comment-<id>`; a blank text → the form again with `comment_failure` (phase 8 part 1) |
| `relatedpost` | `RelatedPostAction` | anyone, GET | `category` (slug) or `tag` (title), `page` | A page of the published posts of that category or tag, newest first → `main.jsp`. An unknown category or tag, both parameters or neither, or a page that does not exist → 404 |
| `search` | `SearchAction` | anyone, GET | `q`, `page` | A page of the posts whose title or body contains `q` (ignoring case, `%` `_` `\` literal), among the published ones and the reader's own drafts and scheduled posts → `search.jsp`; no `q` → the page with a hint; a page that does not exist → 404 |
| `rss` | `RssAction` | anyone, GET | `lang` | The RSS 2.0 feed of the first page of the feed, written by the action as `application/rss+xml; charset=UTF-8`; since phase 8 part 4 `?lang=en` or `?lang=ru` gives only the posts in that language, in a channel in that language with its own `atom:link` |
| `sitemap` | `SitemapAction` | anyone, GET | — | `/sitemap.xml` (phase 8 part 2): the absolute readable addresses of the home page, tag index, about page, the categories, tags and months with visible posts and every visible post with its `lastmod`, as `application/xml`, from `PostService.getSitemap` (four queries) |
| `robots` | `RobotsAction` | anyone, GET | — | `/robots.txt` (phase 8 part 2): allows the context path, disallows `/controller` and `/search`, names the sitemap by its absolute address, as `text/plain` |
| `userprofile` | `UserProfileAction` | anyone, GET | `userLogin` | `userProfile.jsp`; an unknown user → 404 |
| `userpost` | `UserPostAction` | anyone, GET | `userLogin`, `page` | A page of the user's posts (all of them for their author, scheduled and drafts included; published and due for everyone else) → `userPost.jsp` |
| `usercomment` | `UserCommentAction` | anyone, GET | `userLogin` | Posts the user commented on, each once with the user's comments (drafts only for viewers who may see them) → `userComment.jsp` |
| `login` | `LoginAction` | anyone, GET and POST | `email`, `password`; GET `target` | GET shows `login.jsp` and remembers a safe `target`. POST logs in (`SessionUser.logIn`: new session id, new CSRF token, session `account`) and redirects to the remembered `target` or home (`/controller`); a failure shows `login.jsp` with `login_failure`. A logged-in user is sent home |
| `signup` | `SignUpAction` | anyone, GET and POST | `email`, `login`, `password` | GET shows `signUp.jsp`. POST registers a user with role `user` and logs them in like `login` (and goes to a remembered target); failures show `signUp.jsp` with `signup_failure` (email taken, login taken, invalid input) |
| `logout` | `LogoutAction` | member, POST | — | Invalidates the session, keeps the language in the new one, redirects home (`/controller`) |
| `userhome` | `UserHomeAction` | member, GET | session `account` | Current user → `userHome.jsp` |
| `sendcomment` | `SendCommentAction` | member, POST | `postSlug`, `comment-content` | Saves the comment by the session user and redirects to the post; a blank comment shows `postDetail.jsp` with `comment_failure` and the text in `commentText`; a slug no post has, or a draft the user may not see → 404. Phase 8 part 3: a member's comment waits for approval unless they have an approved one (writers and admins never wait), and a notice says so |
| `likepost`, `unlikepost` | `LikePostAction` (two instances) | member, POST | `postId` | Phase 8 part 4 (S14): the member likes the post or takes the like back (one per member and post; a second like changes nothing), then a redirect to `/post/<slug>#reactions`. A post the member may not see, and for a like a draft or scheduled post, also its author's, → 404 |
| `savepost`, `unsavepost` | `SavePostAction` (two instances) | member, POST | `postId` | Phase 8 part 4 (S14): the member saves the post for later or unsaves it, with the same checks and redirect as `likepost` (`ReactedPost`) |
| `saved` | `SavedPostsAction` | member, GET | `lang`, `page` | Phase 8 part 4 (S14): the session member's own saved posts, newest saved first, those they may still see, paginated and filterable → `saved.jsp`, sent with `Cache-Control: private, no-store`; a page past the last → 404 |
| `deletecomment` | `DeleteCommentAction` | member, POST | `commentId`, `postSlug` | Deletes the comment if the session user wrote it or is an admin (else 403; unknown, or someone else's waiting comment → 404), redirects to the post |
| `writerrequest` | `WriterRequestAction` | member, GET | — | Phase 8 part 3 (S15): the newest request's state and, for a member with the role user and no waiting request, the form → `writerRequest.jsp` |
| `sendwriterrequest` | `SendWriterRequestAction` | member, POST | `note` | `WriterRequestService.ask`; a blank or too long note shows the form again with `writerrequest_failure`; a waiting request → notice; a writer or admin → 403 |
| `writepost` | `WritePostAction` | writer, GET | — | Empty editor (`postWrite.jsp`) with the categories from the database |
| `sendpost` | `SendPostAction` | writer, POST | `title`, `content` (Markdown), `category` (slug), `type` (`publish` or draft), `tag`, `publishedAt` (UTC, `yyyy-MM-ddTHH:mm`, optional; an unreadable one shows the editor with `blog.baddate`) | Saves the post by the session user (slug made from the title) and redirects to it, or for a draft to the author's `userPost` list; a taken title (`blog.titletaken`) or invalid input (`blog.postinvalid`) shows the editor again with `write_failure` and what was typed |
| `editpost` | `EditPostAction` | writer, GET | `postSlug` | The editor filled with the post, for its author only (else 403; unknown, or someone else's draft → 404) |
| `updatepost` | `UpdatePostAction` | writer, POST | `postId` and the editor's fields | `PostService.update` for the author only, keeping the slug; failures and success as for `sendpost` |
| `tags` | `TagIndexAction` | anyone, GET | — | Every tag with visible posts and their number, by title, with the sidebar → `tagIndex.jsp` (phase 5) |
| `settings` | `SettingsAction` | member, GET | — | The settings page (`settings.jsp`) with the stored name, email and login, and the notice of the last change (phase 5) |
| `updateprofile` | `UpdateProfileAction` | member, POST | `name`, `surname` | Saves them (at most 50 characters each) and redirects to `settings` with a notice; invalid → `settings.jsp` with `profile_failure` |
| `updateaccount` | `UpdateAccountAction` | member, POST | `email`, `login`, `password` (current) | Changes email and login (comments follow the login); wrong password, taken email or login, invalid values → `settings.jsp` with `account_failure` and its message |
| `changepassword` | `ChangePasswordAction` | member, POST | `password` (current), `newPassword`, `passwordRepeat` | Sets the new password, logs this session in again (new id and token), redirects with a notice; other sessions end at their next request; different repeats, a wrong current password or an empty new one → `password_failure` |
| `adminusers` | `AdminUsersAction` | admin, GET | `page` | A page of the users with login, email, role, registration date and post and comment counts → `adminUsers.jsp`, with the notice of the last admin action |
| `changerole` | `ChangeRoleAction` | admin, POST | `userId`, `role`, `page` | `UserService.changeRole`; refuses one's own demotion and the last admin's with a notice; back to the list page |
| `resetpassword` | `ResetPasswordAction` | admin, POST | `userId`, `page` | Sets a 16-character `SecureRandom` password and shows it once (`adminPassword.jsp`, `Cache-Control: no-store`); not for oneself |
| `deleteuser` | `DeleteUserAction` | admin, POST | `userId`, `page` | Deletes a user without posts or comments; one with content, or oneself, is refused with a notice |
| `admincategories` | `AdminCategoriesAction` | admin, GET | — | Every category with forms to create, rename and delete → `adminCategories.jsp` |
| `createcategory`, `renamecategory`, `deletecategory` | `CreateCategoryAction`, `RenameCategoryAction`, `DeleteCategoryAction` | admin, POST | `title`; `id` and `title`; `id` | Create (slug from the title, numbered while taken), rename (slug kept), delete (refused while posts use it); back to the page with a notice |
| `admintags` | `AdminTagsAction` | admin, GET | — | Every tag with the number of its posts (drafts included), forms to rename, delete and merge → `adminTags.jsp` |
| `renametag`, `deletetag`, `mergetag` | `RenameTagAction`, `DeleteTagAction`, `MergeTagAction` | admin, POST | `id` and `title`; `id`; `id` and `into` | Rename (a taken title refused), delete with its links, merge `id` into `into`; back to the page with a notice |
| `admincomments` | `AdminCommentsAction` | admin, GET | `page` | Phase 8 part 3 (S10): the comments waiting for approval, oldest first, with their post → `adminComments.jsp`; a page past the last → the first page |
| `approvecomment`, `deletewaitingcomment` | `ApproveCommentAction`, `DeleteWaitingCommentAction` | admin, POST | `commentId`, `page` | Approve or delete a waiting comment, back to the queue's page with a notice (one decided meanwhile is said in it) |
| `adminwriterrequests` | `AdminWriterRequestsAction` | admin, GET | `page` | Phase 8 part 3 (S15): the waiting requests to become a writer, oldest first, with the member's login, note, date and post and comment counts → `adminWriterRequests.jsp` |
| `approvewriterrequest`, `declinewriterrequest` | `DecideWriterRequestAction` | admin, POST | `id`, `page`; `reason` (decline, optional) | Approve (the member's role becomes writer on their next request) or decline with a reason; back to the list with a notice |
| `deletepost` | `DeletePostAction` | writer, GET and POST | GET `postSlug`, POST `postId` | GET shows the confirmation page `postDelete.jsp`; POST deletes the post with its comments and tag links. Author or admin only (else 403; unknown, or someone else's draft for a non-admin → 404). Then the author's list, or home for an admin |

The `action` value is lower-cased (with `Locale.ROOT`) before lookup, so JSPs use camel case (`postDetail`) freely. The navbar links "Profile settings" (`settings`) for members, the tag index for everyone and "Admin" (`adminUsers`) for admins (phase 5 part 2). Unknown ids in admin actions are 404.

### Session state

**Where sessions live (cloud phase B part 1, C8, 2026-12-14).** In MySQL, not in Tomcat's memory, so every instance of the application (several Tomcats, Cloud Run later) sees every session and a member stays logged in across deploys and scaling. `SessionFilter` wraps each request to the controller or the router, and each error page, so that `getSession`, `changeSessionId` and `getRequestedSessionId` use the store; the code above it is unchanged.

- **Cookie and table.** The cookie `BLOG_SESSION` carries 32 random bytes (`SecureRandom`, base64url): `Path` the context path, `HttpOnly`, `SameSite=Lax`, `Secure` on a secure request, no `Max-Age`. `http_session` keeps only the token's SHA-256 (`hs_id`), the attributes (`hs_data`), a version and the creation, last-access and expiry times in UTC; a session expires 30 minutes after its last access (`CompositionRoot.SESSION_IDLE_TIMEOUT`). Tomcat makes no session: no `JSESSIONID` is ever sent (checked with curl on two Tomcat 11.0.29 instances), and `web.xml` keeps only `tracking-mode COOKIE` and `http-only` for a session Tomcat might make by mistake.
- **Attributes** are encoded by hand (`SessionAttributes`: `name=field,field&...`, percent-encoded), typed by name: `account` is a `SessionUser` (id, login, role, stamp), `notice` a `Notice` (kind, key, arguments), `csrf`, `lang` and `target` strings. Nothing is deserialized with Java serialization, so a row can only ever become these types; `SessionUser` and `Notice` are no longer `Serializable`. Setting an attribute that has no codec throws `IllegalArgumentException`; a stored name without one (written by a newer version during a deployment) is skipped with a warning; a retired name (`SessionAttributes.RETIRED`: `latest`, which cloud phase B dropped) quietly, and the next write leaves it out.
- **Statements.** Without the cookie: none, and no cookie is sent. With it: one SELECT by primary key at the first `getSession`; then one UPDATE if an attribute changed (it also moves the expiry, and checks the version: a request that lost a race with another request of the same session reads the newer row, replays its changes and writes again), or one UPDATE at most once a minute to move the expiry of an unchanged session. A new session is one INSERT and one `DELETE ... ORDER BY hs_expiresAt LIMIT 100` of expired rows, which is how expired rows go without a background thread. Log-in is one UPDATE that moves the row to the new token and writes the new attributes; log-out one DELETE (and an INSERT when the language is carried over).
- **Before the browser sees the response.** The response wrapper has the session written before `sendRedirect`, `sendError`, `flushBuffer` and the first byte of body that follows a change; the filter writes what is left at the end (a change made after the body was complete). A session cannot be created after the response is committed, as with Tomcat.
- **Failures.** A store that cannot be read or written fails the request like any database failure (500 and the error page, without a session); a failure at the very end is logged.

| Attribute | Set by | Meaning |
|---|---|---|
| `account` | `SessionUser.logIn`, from `LoginAction`, `SignUpAction` and `ChangePasswordAction`; replaced by `AccountCheck` when the role or login changed; cleared by `SessionUser.logOut` (`LogoutAction`, and `AccountCheck` after a password change or deletion) | The logged-in user: a `SessionUser` with id, login, role and password stamp, kept in step with the database on every request (phase 5 part 2; before, a copy made at log-in) (phase 4) |
| `csrf` | `CsrfToken.of` when a page first renders a form, and since phase 7 part 3 by the controller before it forwards to the page of an action that accepts POST (so the session's cookie is set before the page writes anything); replaced at log-in and sign-up | The token every POST must carry (phase 4) |
| `target` | `Controller`, when it sends an anonymous GET to the log-in page; `LoginAction`, from the `target` parameter of a log-in link | The page to return to after logging in or signing up; only safe targets are stored and followed, and `LoginAction` or `SignUpAction` removes it (phase 4) |
| `notice` | `view.Notice.flash` in an action that redirects; removed by `Notice.take` on the next page | A one-time message (bundle key and escaped arguments) about the last change (phase 5 part 2); never a password |
| `lang` | `LocaleFilter` (only `en` or `ru`), only when the reader chooses a language: the one case in which the filter creates a session (phase 5 part 3); carried over by `SessionUser.logOut` | Current locale (English when absent), read by `fmt:setLocale` and `<html lang>` through `pageLang`, and by `RssAction` without creating a session |
| `latest` | Nothing since cloud phase B part 3; until then `LocaleFilter`, after every page shown by GET in a session that existed by then (phase 5 part 3) | Retired. It was the last GET URL, the fallback of a language switch whose link named no page. Every language link names its page, and with sessions in MySQL it cost an UPDATE on almost every page view of a session holder, so it was dropped; a switch without a safe `target` goes home. Stored sessions that still hold it are read without it (`SessionAttributes.RETIRED`) |

**Which requests get a session (phase 5 part 3; phase 7 part 2).** A feed reader, a redirect and a static file get none. A language switch creates one. Until phase 7 part 2 every JSP created one when it rendered (`session="true"`, the JSP default). Since then every JSP is compiled with `session="false"` (`fragment/sessionless.jspf`, a second `include-prelude` in `web.xml`), and `base.jspf` sets the page variables `pageLang` and `account` from `blog:language` and `blog:account` (`view.ViewSession`, `getSession(false)`), so an anonymous reader of the feed, a post, a list, a user page, RSS or an error page gets no session and no `Set-Cookie`. What creates one: a POST form's CSRF field (`blog:csrfToken(pageContext.request)`: log-in, sign-up, and the pages of a logged-in user, who has one already), a language choice, log-in and sign-up, a notice, a remembered log-in target. The language links name the page they are on (`blog:currentPage`, followed by `LocaleFilter` only if `AccessControl.safeTarget` accepts it), and since cloud phase B part 3 that is the only page a switch returns to (else the home page). `AnonymousReadingTest` runs the reading actions without a session and `ViewStructureTest` refuses `sessionScope` and `pageContext.session` in the views.

The session id is rotated on log-in and sign-up (phase 1), together with the CSRF token (phase 4); since cloud phase B part 1 the rotation gives the session a new random token and the old one opens nothing, and log-out deletes the row. Roles are checked by the controller through each action's rule (phase 4): `user` may comment and delete their own comments, `writer` may also write, edit and delete their own posts, `admin` may also delete any post or comment.

### Views

- `web.xml` prepends `fragment/base.jspf` (taglib declarations, `pageLang` from the session's `lang` with English as the fallback, `fmt:setLocale`, `fmt:setBundle`) to every JSP via `include-prelude`. The stylesheet links (`fragment/style.jspf`: `css/main.css`) are included inside `<head>`, after the doctype (phase 1; before, a `style.html` prelude put them before it, `doc/review.md` B4).
- **Page skeleton (phase 5 part 3).** Every `<head>` starts with `fragment/head.jspf` (charset, viewport, the window title "<pageTitle> — Blog" from `blog.pagetitle`, escaped; `style.jspf`; `feedLink.jspf`), and every `<body>` with `fragment/skipLink.jspf` (a "Skip to content" link to `#main`). `base.tag` then renders `header.jspf` (`<header>`: the blog's name as a link home, and `language.jspf`), `navbar.jspf` (`<nav aria-label>`), `<main id="main" tabindex="-1">` around the page and a `<footer>` (the name and the RSS link). The page itself prints exactly one `<h1>` (the layout has none): the post's title, the user's name (`userDetail.jspf`), the list's name (`main.jsp`, from `listCategory`/`listTag`), the form's or error's title. `login.jsp` and `signUp.jsp` build the same head and skip link and put their card in `<main id="main">`.
- **Phone layout (phase 5 part 3).** `css/main.css` is mobile first with one breakpoint, `min-width: 48em`. Below it the navbar's items are hidden while the empty `<details class="nav-toggle">` ("Menu") before them is closed (`.nav-bar:has(> .nav-toggle:not([open])) > .nav-items`), so the menu works without JavaScript and a browser without `:has()` shows them (since phase 7 part 2 the optional `js/menu.js` closes it and the language menu on a click outside or Escape, and closes one when the other opens); above it the toggle is hidden and the items are a row, and the navbar is sticky. The language menu is a `<details>` too. Long words break (`overflow-wrap: anywhere` on cards and titles); a code block (`<pre tabindex="0">`, from `view.Markdown`) and each admin table (`<div class="table-scroll" role="region" tabindex="0">`) scroll inside themselves. No view has inline styles.
- **Accessibility rules (phase 5 part 3).** Colours are custom properties whose contrast ratios are listed at the top of `main.css` (text at least 4.5:1, control borders and focus ring 3:1); links in text are underlined; every control shows a 3-px `:focus-visible` outline (yellow on the dark header and footer); every form control has a `<label for>` (or, in admin table rows, an `aria-label`), a required one `required` and "(required)" in its label; a refused form's message is `<p id="<form>-error" role="alert">` above the form, and its fields carry `aria-describedby` and `aria-invalid`; the current page's link has `aria-current="page"`. Markdown headings in a post start at `<h2>` (`view.Markdown`). Placeholders use `--muted` (6.4:1) in every engine, because Firefox's and WebKit's own placeholder colours fall below 4.5:1 (phase 6). `ViewStructureTest` checks the skeleton, the single `<h1>` on every branch, labels, required marks, inline styles and remote resources in the source; the browser checks in `src/test/browser/` (phase 6, run by hand) check the rendered pages in Chromium, Firefox and WebKit with axe-core, for sideways scrolling at 360 px, the keyboard path and requests leaving localhost.
- **Reading extras (phase 7 part 3).** `post.jspf` shows each card's number of comments ("3 comments", "3 комментария": `blog:plural`, `view.Plural`, which picks `<base>.one`, `.few` or `.many` by the CLDR rules) and, in the feed (`pinnedFirst`), a "Pinned" marker; `postDetail.jsp` lists the related posts in a `<section>` under the post and gives admins a Pin or Unpin button (`aria-label` "Pin post to the top of the feed: <title>"). The reading pages (feed, category, tag, archive, post, tag index, about) carry `sidebar` (`view.SidebarContent`, a `dto.Sidebar`), and `base.tag` then puts `<main>` and `fragment/sidebar.jspf` (`<aside aria-label="Browse the blog">`: categories, ten most used tags, months, each count shown as a number and said in words to screen readers; the current list marked `aria-current`) in `<div class="container page-columns">`, one column below 48em and a grid of `minmax(0, 1fr) 15rem` above. `main.jsp` names an archive month with `blog:monthName` (`view.MonthName`, the standalone month name). The footer links the about page (`about.jsp`, the text printed with `blog:markdown`).
- **Phase 8 part 1.** Every `<head>` includes `fragment/meta.jspf` after the title: the description (`blog.description`, or the post's excerpt on one line from `view.PageMeta.description`), `<link rel="canonical">` (the address asked for by GET, `PageMeta.canonical`, or the post's one address) and the Open Graph tags (`og:type` article for a post, with `article:published_time`, `modified_time` and `section`), values through `c:out`; a page passes them as `<template:base>`'s optional `meta…` attributes. A published post lists share links (`view.ShareLinks`: Telegram, X, VK, `mailto:`; plain links with encoded values, nothing loaded from them) and its address as a link. Cards and the post show the reading time (`Post.readingMinutes`). User pages show an avatar (`view.Avatar`, `<span class="avatar avatar-N" aria-hidden="true">` with one or two initials), and the Profile tab (`fragment/userAbout.jspf`) the counts and the bio. A comment's author gets an Edit link (`aria-label` from `blog.a11y.editcomment`) to `commentEdit.jsp`, and an edited comment shows "edited" and the date. The sidebar's archive is a `<details class="sidebar-year">` per year (`dto.ArchiveYear` from `Sidebar.getYears`). The footer names the posts' licence (CC BY 4.0, a link from `blog.licence.url`), as do the about texts, the RSS `<copyright>` and the editor's `#licence-note`.
- **Accessible names of repeated controls (phase 7 part 2, review B13).** A control repeated per item (a comment's Delete, the admin rows' buttons, role selects and title fields) and the post's Edit and Delete links carry an `aria-label` from a `blog.a11y.*` message with the item as a parameter, printed with `c:out` and starting with the visible text ("Delete comment by writer, January 3, 2022, 6:40 PM UTC", "Rename category Development"). `ViewStructureTest` fails on such a control without one.
- **JavaScript (phase 7 part 2, phase 8 part 3).** Two optional scripts, each a deferred local file: `js/menu.js`, loaded from `head.jspf`, closes the language menu and "Menu" on a pointerdown outside them or Escape (focus back on the `<summary>`) and closes one when the other opens; `js/copy-link.js`, loaded from `postDetail.jsp`, shows the share section's "Copy link" button (hidden in the markup) where `navigator.clipboard.writeText` exists and says "Link copied." or why not in a `role="status"` region. Without them the `<details>` work as before and the post's address stays to select. `ViewStructureTest` refuses inline scripts, `on…=` attributes and any script or file under `/js/` that is not in its list.
- **Post language, likes and bookmarks (phase 8 part 4, S9, S14).** A post's title and text on its page, its cards and the related list carry `blog:langAttribute(post.language, pageLang)` (` lang="ru"` where the post's language is not the page's, `view.PostLanguage`), and the post page's `og:locale` follows the post (`metaLocale` of `base.tag`). `fragment/languageFilter.jspf` ("Language of the posts: All · English · Русский", a navigation landmark named by its visible label, the current link `aria-current="page"`) stands above the cards of `main.jsp`, `search.jsp`, `userPost.jsp` and `saved.jsp`; its links come from `blog:languageFilterUrl` (the same list, its other parameters kept, from page 1), and `PostList.show` sets `languageFilter`. Cards show "3 likes" / "3 отметки «Нравится»" (`blog:plural('blog.likecount', …)`); the post page's `#reactions` shows the count and, for members, the toggle buttons Like and Save for later (`aria-pressed`, named after the post, filled with a check mark when pressed); "Saved" in the navbar leads to `saved.jsp`.
- **Moderation and writer requests (phase 8 part 3).** A comment waiting for approval carries "Waiting for approval" on the post and the Comments tab, shown only to its author and admins (`security.CommentVisibility`); `adminComments.jsp` and `adminWriterRequests.jsp` join the admin area's navigation; `writerRequest.jsp` is linked from the settings and one's own Profile tab for members with the role user.
- **Font (phase 5 part 3).** Roboto Slab (400, 600; WOFF2, Latin and Cyrillic) is served from `fonts/roboto-slab/` and declared by `@font-face` in `main.css`; no page loads anything from another server.
- Pages are wrapped by the tag file `WEB-INF/tags/template/base.tag` (`<template:base htmlTitle="...">`), which renders header, navbar and footer around the page body. `login.jsp` and `signUp.jsp` are standalone pages with `css/login.css`; they include `style.jspf` in their own `<head>`, and they include `base.jspf` a second time (`login.jsp:1`, `signUp.jsp:1`). `forbidden.jsp`, `notFound.jsp`, `methodNotAllowed.jsp` and `error.jsp` are the 403, 404, 405 and 500 pages. `postWrite.jsp` is the editor for new and existing posts (an existing post is sent to `updatePost` with its `postId`); `postDelete.jsp` asks before a post is deleted.
- Every page has `<html lang="${pageLang}">` (phase 4). Tag files in `WEB-INF/tags/format/` (prefix `format`, phase 4) format values for the reader: `format:date` prints a date with `fmt:formatDate` in the page's language, always in UTC (the zone the DATETIME columns hold, whatever the server's zone), followed by the zone's name, inside `<time datetime>`; every date in the views uses it. `format:category` prints a category's title in the page's language (`Category.titleIn(pageLang)`: `c_title_ru` on a Russian page, else `c_title_en`; phase 7 part 2, review G4; before, a `blog.category.<slug>` key or the one stored title).
- Reusable fragments: `head.jspf` and `skipLink.jspf` (phase 5 part 3, above), `post.jspf` (post list, one `<article>` per post with an `<h2>` title; a draft shows its creation date and a "Draft" marker, a scheduled post its publication date and a "Scheduled" marker), `tag.jspf`, `userDetail.jspf`, `navbar.jspf` (log-out is a POST button; "Write Post" only for writers and admins; the search box, a GET form, since phase 5; the "Menu" disclosure and `aria-current` since phase 5 part 3), `header.jspf`, `language.jspf`, `csrfField.jspf` (the hidden CSRF field of every POST form), `pagination.jspf` and `feedLink.jspf` (phase 5). `search.jsp` (phase 5) shows the results with the searched text through `c:out`, or a hint when there is none.
- `WEB-INF/tld/blog.tld` exposes `blog:paragraphs` (`view.TextFormat.paragraphs`, phase 4: escaped text, a `<p>` per block between blank lines, `<br>` for a single line break; printed directly, not through `c:out`) for comments and card excerpts; `blog:markdown` (`view.Markdown.html`, phase 5) for post bodies; `blog:excerpt` (`view.Markdown.excerpt`, phase 5: the plain text of the Markdown cut to a length, unescaped, so it goes through `blog:paragraphs`) for card excerpts; `blog:pageUrl` (`view.Pagination.url`, phase 5) for the newer/older links; `blog:csrfToken` (`CsrfToken.of(HttpServletRequest)`); and, since phase 7 part 2, `blog:language`, `blog:account` and `blog:currentPage` (`view.ViewSession`). `blog:abbreviate` was removed in phase 5.
- **Markdown (phase 5, 7b76ba7).** Post bodies are CommonMark, parsed and rendered by commonmark-java 0.32.0 without extensions in `view.Markdown` (0.21.0 until phase 6; since 0.30.0 the parser caps inline nesting, which ended a stack overflow on deeply nested input, `doc/review.md` H9): raw HTML (blocks and inline) is escaped, every link and image address goes through a sanitizer that keeps only http, https and mailto (images: http and https) and addresses without a scheme, and empties the rest (`javascript:`, `data:`, `vbscript:`, …) after dropping the whitespace and control characters browsers ignore; links get `rel="nofollow"`; a single line break is `<br>`. The renderer escapes all text and attributes. Comments stay plain text (`blog:paragraphs`).
- **Lists (phase 5).** `fragment/pagination.jspf`, included under the post list by `main.jsp`, `userPost.jsp` and `search.jsp`, prints "Newer posts" / "Page n of m" / "Older posts" from the request attribute `postPage` (`dto.Page`); the actions set it with `posts` through `PostList.show`.
- **Feed links (phase 5).** `fragment/feedLink.jspf` (`<link rel="alternate" type="application/rss+xml">`) is included in every `<head>` (by `base.tag`, `login.jsp` and `signUp.jsp`), and the footer links the feed. The feed's absolute addresses come from the request (`view.SiteUrl`: scheme, host, port unless default, context path).
- **Links (phase 8 part 2).** Every link to a reading page comes from the routes helper: `<c:url value='${blog:postPath(post.slug)}' />`, `blog:categoryPath`, `blog:tagPath`, `blog:authorPath`, `blog:authorPostsPath`, `blog:authorCommentsPath`, `blog:archivePath(year, month)`, `blog:homePath()`, `blog:tagIndexPath()`, `blog:aboutPath()`, `blog:searchPath()` (the navbar's GET form) and `blog:feedPath()` (`routing.Routes`); `c:url` puts the context path in front. Every other link names `/controller` with its `action` (`<c:url value='/controller'>`), including the language links and the log-in link, whose `target` is the post's readable address. `ViewStructureTest` fails on a `c:url` that is neither `/controller`, a file under `/css/`, `/js/` or `/fonts/`, nor a `blog:…Path` function, and on an `action=` of a reading page. Until phase 8 part 2 links were `<c:url value=''>` plus an `action` parameter, relative to `<context path>/controller`.
- Every message key used is in both bundles since phase 1. Since phase 6 both bundles are UTF-8 (Java 9 and later read resource bundles as UTF-8); until then the Russian one was ASCII with `\uXXXX` escapes, which Java 8 needed. `MessageBundlesTest` checks both (`doc/review.md` B9), that the files are valid UTF-8 without a byte order mark or `\u` escapes (an invalid file would silently be read as ISO-8859-1), and since phase 4 also fails on text a view prints without the bundles.

## 4. Service layer

Services assemble DTOs from several repositories and convert between entities and DTOs by hand (`convertToPost`, `convertToUser`, …).

| Service | Uses (constructor parameters, phase 3) |
|---|---|
| `PostService` | `PostRepository`, `UserRepository`, `CategoryRepository`, `TagRepository`, `PostCommentRepository`, `ReactionRepository` (phase 8 part 4: the like counts of a list page, and deleting a post's likes and bookmarks), `PostCommentService` (to read comments), `Transactions`, a `java.time.Clock` (phase 5; `Clock.systemUTC()`). Phase 8 part 4: every list finder takes a `language` (null for all; `default` overloads without it), and `getSavedPost(userId, language, page)` lists a member's bookmarks |
| `ReactionService` | Phase 8 part 4 (S14): `ReactionRepository`, a `Clock` (the date of a like or bookmark): `getReactions(postId, viewerId)` (one statement), `like`, `unlike`, `save`, `unsave`; the visibility of the post is the actions' check |
| `UserService` | `UserRepository`, `UserRoleRepository`, `UserInfoRepository`, `PostRepository` and `PostCommentRepository` (to refuse deleting a user with content, and to rename a user's comments), `AuthenticationUtil`, `Transactions`. Phase 5 part 2: `getAccount` (for `AccountCheck`), `getPage` (the admin's list, two queries), `updateProfile`, `changeAccount` and `changePassword(id, current, new)` (the settings page; the current password is checked, `WrongPasswordException`), `changeRole` (the admins' rows are locked with `SELECT COUNT(*) ... FOR UPDATE` in the transaction, so concurrent demotions cannot remove the last admin; `RoleChangeRefusedException`) |
| `PostCommentService` | `PostCommentRepository` (phase 7: no longer `PostRepository`, as saving by slug was removed). Phase 8 part 3: `save(comment, postId, trusted)` decides whether the comment waits (`hasApproved`), and `getWaiting`, `approve`, `deleteWaiting` serve the moderation queue |
| `WriterRequestService` | Phase 8 part 3 (S15): `WriterRequestRepository`, `UserRepository` (the member's row locked with `findForUpdate`, the role changed on approval), `UserRoleRepository`, `Transactions`, a `Clock` |
| `TagService` | `TagRepository`, `Transactions`. Phase 5 part 2: `getAllWithCounts`, `rename`, `merge` (one transaction: copy the links, remove the old ones, delete the tag) |
| `CategoryService` | `CategoryRepository`; used by `SendPostAction` since develop. Phase 5 part 2: `getAll` is cached in memory (a version number, raised by every change, decides whether the cached list is current; per instance), `create` (slug by `SlugUtil`, numbered while taken; title unique without case), `rename` (slug kept), `delete` reports a category in use as `CategoryInUseException` |

- `ValidationUtil` holds static checks (`isPresented`, `isZeroLength`, `isZeroOrLess`, …) that throw `ValidationException`. Since phase 1 email and login are checked against the schema's limits (length, form, no surrounding whitespace or control characters); a password only has to be non-empty.
- `PostService.save` makes the slug from the title with `SlugUtil` (phase 4): Cyrillic transliterated by a hand-written table (Russian, plus the Belarusian and Ukrainian letters), accents dropped, lower-case ASCII letters and digits joined by single hyphens, at most 80 characters cut at a word boundary, `post` if nothing is left; while another post has the slug, `-2`, `-3`, … is appended. `update` keeps the slug it is given. Both refuse a title another post has with `TitleTakenException` (a `ValidationException`), and a blank title or one over 75 characters. `PostService.getById` and `PostCommentService.getById` let the actions check ownership on the stored row; a comment's text must not be blank.
- `AuthenticationUtilImpl` wraps jBCrypt: `hashpw` in `createNewPassword` (phase 1; on develop it returned the salt, `doc/review.md` A2) and `checkpw` to authenticate, treating a malformed stored hash as a failed log-in.
- `UserService.register` checks that the email and login are free and throws `EmailTakenException` or `LoginTakenException`, then inserts the `user_info` row and the `user` row in one transaction, and returns the new `User`. `updateProfile` and `changeAccount` change the user's own `user_info` row and the email and login (load-modify-save; `changeAccount` renames the user's comments if the login changed, in one transaction); `changePassword` replaces the hash only. (`update(User)`, which did all at once, and `getByEmail` were unused and removed in phase 7.) `delete` refuses a user who has posts or comments (`UserHasContentException`) and otherwise removes the `user` row, then the `user_info` row, atomically (phase 3).
- `PostService.save` sets `createdAt` (and `publishedAt` when published), inserts the post, then looks each tag up by title, creates the missing ones and links them (`TagServiceImpl.linkTags`), all in one transaction. `update` loads the post and changes title, slug, content, category, published flag and tags, sets `updatedAt`, dates a newly published draft and clears the date of a post taken back to draft. `delete` removes the comments and tag links, then the post. A taken title or slug is a `ValidationException` (phase 3).
- `PostCommentService.save(comment, postId)` stores a comment on a post the action has found and checked; `update`, `save(comment, slug)` and `getPostUserComment` were unused and removed in phase 7.
- `TagServiceImpl.validTitles` and `linkTags`, which `PostServiceImpl` calls inside its transaction, skip blank titles, link a tag once, reject titles over 100 characters and report every failure (phase 3; on develop they were swallowed; the unused `TagService.addPostTag` that wrapped them was removed in phase 7); `delete` removes the tag's links first. Category slugs and tag titles are unique, and a taken one is a `ValidationException`.
- **Reading extras (phase 7 part 3).** Each list page also reads its posts' numbers of comments (`PostCommentRepository.countByPostIds`, one `GROUP BY` over an `IN` list), so it costs four queries (below). `getFeed` is the home feed, `PostFilter.pinnedFirst()` (`ORDER BY p_pinned DESC, …`; every post counted and paged once); `getLatestPost` (RSS) keeps the date order. `getRelated(postId)` is one `getPage` with `PostFilter.relatedTo` (`p_id <> ? AND (p_c_id = (subquery) OR p_id IN (posts sharing a tag))`, public posts only, at most five). `getMonthPost(year, month, page)` adds `PostFilter.publishedBetween(first second, next month)` in UTC (open above after December 9999). `setPinned` loads the post and writes `p_pinned` alone (`EntityManager.update(table, obj, columns)`). `getSidebar` makes three grouped queries with one `now`: categories joined to their visible posts, the tag index's counts sorted by use and cut to ten, and `YEAR`/`MONTH` of `p_publishedAt`; it is read for every reading page, not cached, because it changes with the clock (scheduled posts) and with writes of three services and other instances. Phase 8 part 1: `PostService.getAuthorCounts(authorId, viewerId, viewerIsAdmin)` is one statement (`PostRepository.countByAuthor`, two `COUNT` subqueries whose visibility comes from two `PostFilter`s: the author's posts as their Posts tab lists them, their comments on posts the viewer may open); `save` and `update` store `p_wordCount` (`service.util.ReadingTime.words`, the body's text without Markdown), and every `Post` carries `readingMinutes` from it, so list pages keep their four statements (five since phase 8 part 4, below); `PostCommentService.update(commentId, text)` loads, changes the text and `pc_updatedAt`, saves, and returns false for an unknown comment; `UserService.updateProfile` takes the bio too. Measured on Tomcat with `Com_select` after phase 8 part 1: feed 7, post 9, category 8, archive month 7, tag index 4, about 3, search 4 (all unchanged), a user's Profile tab 3 → 4, Posts tab 7, Comments tab 5. Phase 8 part 4: the language filter is one more `?` in the WHERE of the count and the page (`PostFilter.withLanguage`), so it costs nothing; the cards' likes are one more `IN` query (`ReactionRepository.countLikesByPostIds`), so every list page costs five statements, and the post page one more (`getReactions`: the likes and the viewer's like and bookmark). Measured with `Com_select` after phase 8 part 4: feed 8, post 10 (11 logged in), category 9, archive month 8, search 5, Posts tab 8, RSS 5, tag index 4 (unchanged); filtered lists the same as unfiltered; a member's saved list 6 (with `AccountCheck`). Cloud phase B part 1 (sessions in MySQL): anonymous pages are unchanged (no session statement without the cookie); a request with the session cookie adds one SELECT of `http_session`, so a logged-in page costs two more than an anonymous one (the session and `AccountCheck`), plus one UPDATE when the session changed (`latest` after a GET of another page, a notice taken) or its expiry is due; `SessionFilterIT` counts them. Measured with `Com_*` on Tomcat 11.0.29 on 2026-12-14: anonymous feed 8, post 10, tag index 4 SELECTs (unchanged, nothing written); the log-in page for a new visitor 1 INSERT, 1 DELETE (expired sessions) and 1 UPDATE (`latest`); the log-in POST 5 SELECTs and 1 UPDATE (new token and attributes); a member's feed 10, post 12, tag index 6 SELECTs, plus 1 UPDATE when the page differs from the last one (`latest`) and none when it is the same. SELECT statements per anonymous page (after phase 7 part 3 measured with MySQL's `Com_select` on Tomcat; before it, counted from the code): feed 3 → 7, category or tag list 4 → 8, post page 5 → 9, archive month 7, tag index 1 → 4, about 3, search 3 → 4; a logged-in user adds one (`AccountCheck`).
- **Lists (phase 5).** `getLatestPost`, `getTagPost`, `getCategoryPost`, `getUserPost`, `getPublishedUserPost` and `search` take a page number and return `Optional<Page<Post>>` (`dto.Page`, `Page.SIZE` = 10 items; empty for a page that does not exist, page 1 always exists). Each builds a `repository.PostFilter` and costs three queries whatever the page size (four since phase 7 part 3, with the comment counts): `PostRepository.count`, `PostRepository.getPage` (posts with the author's login and the category in one join) and `TagRepository.getByPostIds` (the tags of those posts in one `IN` query); a page past the last costs the count only. Building a single `Post` DTO (`getBySlug`, `getById`) still costs three queries (category, tags, author) and one more for the comments; the "Comments" tab (`getWithUserComment`) costs two since phase 5 part 2 (the posts with their authors through the list join, `getPostWithUserComment` returning `PostRow`s, and all of the user's comments in one query, grouped by post). `getTagIndex` (phase 5 part 2) counts each tag's visible posts in one query with the same clock.
- **Time (phase 5).** `PostServiceImpl` is the only place that reads the clock for posts: `now()` is the injected `Clock`'s time cut to whole seconds (the DATETIME columns hold seconds and MySQL would round a fraction up). It dates new and updated posts, and it is the time the list filters compare `p_publishedAt` with (`PostFilter.published(now)`) and the time against which each `Post` it returns is marked `scheduled`; `PostVisibility` reads that flag. The database's clock is never used. A published post with a later `p_publishedAt` is scheduled: the editor's `publishedAt` field (UTC) sets it, an empty field means now (or keeps a published post's date), and a draft has none.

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

The mapper never inspects classes. Since phase 7 (261853a) every table is written out in `BlogMetadata` with `metadata.TableBuilder`: the table name and a constructor reference, then one line per column with its name, getter and setter references and Java type, as `id` (the primary key), `column` (NOT NULL) or `nullable`:

```java
TableBuilder.of("tag", Tag::new)
        .id("t_id", Tag::getId, Tag::setId, Long.class)
        .column("t_title", Tag::getTitle, Tag::setTitle, String.class)
        .build();
```

`build()` gives an immutable `mapper.Table` whose columns keep the order of definition. `BlogMetadata` registers the tables by class:

| Class | DB table |
|---|---|
| `UserEntity` | `user` |
| `PostEntity` | `post` |
| `PostCommentEntity` | `post_comment` |
| `UserRole` | `user_role` |
| `UserInfo` | `user_info` |
| `Tag` | `tag` |
| `Category` | `category` |
| `PostRow` (phase 5) | none: the columns of `post` (`columnsOf(post)`; a `PostRow` is a `PostEntity`) plus `u_login`, `c_title_en`, `c_title_ru`, `c_slug`, read by the list join |
| `PostCommentRow` (phase 7 part 2) | none: the columns of `post_comment` (`columnsOf`) plus the author's `u_login`, read with a join of `user` |
| `PostTagRow` (phase 5) | none: `pt_p_id` and `t_title` of the tags of a list page |
| `CountRow` (phase 5) | none: `COUNT(*) AS total` |
| `AccountRow` (phase 5) | none: `u_id`, `u_login`, `u_passwordHash`, `ur_role` of one user |
| `TagCount`, `UserSummary` (phase 5) | none: tags with post counts, users of the admin's list with counts |

The last seven are read-only projections (built without `id`), which the raw-SQL path of `EntityManager.createQuery(sql, values, table)` needs to read rows that span tables or are computed. `BlogMetadataTest` checks the seven persisted classes against `create.sql` (columns, nullability, a NOT NULL id) and that every projection column exists in `create.sql` or is computed. Until phase 7 each table was a hand-written class in `metadata/impl/` with a raw `Map<String, Field>` (`doc/review.md` D6). `BlogMetadata` also has constants (`U_LOGIN`, `P_TITLE`, …) for the eight columns repositories name in criteria queries (`C_TITLE_EN` and `C_TITLE_RU` since phase 7 part 2).

The `nullable` flag is checked on insert and on update: a null value in a non-nullable field throws an `InvalidQueryException`, a `MapperException`, before any SQL is sent (phase 3, 601ca5d; before, a `NullPointerException`). It cannot fire for primitive fields. Since phase 2 the only nullable foreign key, `u_ui_id`, is a `Long`, and `BlogMetadataTest` checks every table's columns and nullability against `create.sql`. The id column is omitted from inserts (auto-increment) and, since phase 3, from UPDATE's SET clause (983dcac, `doc/review.md` D1).

### Repositories

`AbstractBaseRepository<T>` takes the `EntityManager` and the `Metadata` in its constructor, resolves its `Table` and implements `getAll`, `add`, `find`, `update`, `remove`, `removeById` through the `EntityManager`; `add` and `update` throw `DuplicateKeyException` when MySQL reports error 1062 (phase 3). Concrete repositories add finders:

- single-table equality lookups mostly use criteria, e.g. `cs.select(cs.where(cb.equal(table.getColumn(BlogMetadata.P_TITLE), title)))`;
- joins use raw SQL with `QueryUtils.cols(table)` as the select list (`PostRepositoryImpl.getByTag`, `getByCategorySlug`, `getPostWithUserComment`, `TagRepositoryImpl.getByPostId`), and so do several single-table queries that need two conditions or were written that way (`PostRepositoryImpl.getByUserId`, `getPublishedByUserId`, `getBySlug`);
- phase 8 part 4: `post_like` and `bookmark` have no entity either (composite keys, no id); `ReactionRepositoryImpl` writes them with raw SQL (`INSERT … ON DUPLICATE KEY UPDATE`, so a second like or bookmark changes nothing and a missing post or member is still refused by the foreign keys), counts a list page's likes in one `GROUP BY` over an `IN` list (`LikeCountRow`) and reads a post's likes and the viewer's like and bookmark in one statement of three `COUNT` subqueries (`Reactions`). `PostFilter.savedBy(userId)` makes `PostRepositoryImpl.from` join `bookmark ON b_p_id = p_id AND b_u_id = ?` and order by `b_createdAt DESC, p_id DESC`; `PostFilter.withLanguage` adds `p_lang = ?`.
- the `post_tag` link table has no entity; `TagRepositoryImpl` inserts and deletes its rows with raw SQL (`addPostTag`, and since phase 3 `removePostTagByPostId` and `removePostTagByTagId`). `PostCommentRepositoryImpl` gained `removeByPostId` and `updateUserLogin` (phase 3; `updateUserLogin` and `getByUserLogin` went in phase 7 part 2 for `getByUserId` and `getRow`, which join the author's login);
- `getPostWithUserComment` selects the posts whose id is `IN` the user's comments, so each comes once, newest first (phase 3, 7e0d349); since phase 5 part 2 with the list join's author and category.
- the comment finders order explicitly, oldest first (`ORDER BY pc_publishedAt, pc_id`, phase 5 part 2).
- phase 5 part 2 added `UserRepository.getAccount` (`AccountRow`), `count`, `getPage` (`UserSummary`, post and comment counts as subqueries) and `countByRoleForUpdate` (`SELECT COUNT(*) ... FOR UPDATE`), `CategoryRepository.getByTitle`, `TagRepository.getWithPostCounts` (`TagCount`, LEFT JOINs and `GROUP BY`) and `copyPostTags` (`INSERT ... SELECT`). `AbstractBaseRepository.removeById` translates a foreign-key refusal (MySQL 1451) into `RowInUseException`.
- **Post lists (phase 5).** `PostRepository.getPage(filter, offset, limit)` and `count(filter)` replace the list finders (`getLatestPost`, `getByTag`, `getByCategorySlug`, `getPublishedByUserId`). `PostRepositoryImpl.where` turns a `PostFilter` into a WHERE clause over `post JOIN user JOIN category`, every value a `?` parameter: `p_published = 1 AND p_publishedAt <= ?` (or that, `OR p_u_id = ?` for the viewer's own posts), `u_login = ?`, `c_slug = ?`, `p_id IN (SELECT pt_p_id FROM post_tag JOIN tag … WHERE t_title = ?)`, and `(p_title LIKE ? OR p_content LIKE ?)` with the pattern from `QueryUtils.containing` (`%`, `_` and `\` escaped with a backslash, MySQL's default escape character; the collation makes it ignore case). Pages are `ORDER BY COALESCE(p_publishedAt, p_createdAt) DESC, p_id DESC LIMIT ? OFFSET ?`, the id keeping equal dates in a stable order, and read `LEFT(p_content, 2000)`. `TagRepository.getByPostIds` reads the tags of a page with `pt_p_id IN (?, …)`. Phase 7 part 3 added `p_id <> ? AND (p_c_id = (SELECT …) OR p_id IN (SELECT … post_tag … JOIN post_tag …))` for related posts, `p_publishedAt >= ?` and `p_publishedAt < ?` for an archive month, `ORDER BY p_pinned DESC` first for the feed, `PostCommentRepository.countByPostIds` (`GROUP BY pc_p_id` over `pc_p_id IN (?, …)`), and the sidebar's `CategoryRepository.getWithPostCounts` and `PostRepository.getMonthCounts` (read into the projections `CategoryCount` and `MonthCount`; `CommentCountRow` for the comment counts).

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
    user ||--o{ post_comment : "pc_u_id"
    post ||--o{ post_tag : "pt_p_id"
    tag ||--o{ post_tag : "pt_t_id"
    user ||--o{ writer_request : "wr_u_id"
    post ||--o{ post_like : "pl_p_id"
    user ||--o{ post_like : "pl_u_id"
    post ||--o{ bookmark : "b_p_id"
    user ||--o{ bookmark : "b_u_id"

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
        varchar c_title_en UK
        varchar c_title_ru UK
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
        boolean p_pinned
        int p_wordCount
        char p_lang
    }
    post_like {
        bigint pl_p_id PK
        bigint pl_u_id PK
        datetime pl_createdAt
    }
    bookmark {
        bigint b_u_id PK
        bigint b_p_id PK
        datetime b_createdAt
    }
    post_comment {
        bigint pc_id PK
        bigint pc_p_id FK
        bigint pc_u_id FK
        text pc_text
        datetime pc_publishedAt
        datetime pc_updatedAt
        boolean pc_approved
    }
    writer_request {
        bigint wr_id PK
        bigint wr_u_id FK
        varchar wr_note
        varchar wr_status
        varchar wr_reason
        datetime wr_createdAt
        datetime wr_decidedAt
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

Columns are prefixed with an abbreviation of their table (`p_`, `u_`, `pc_`, `pt_`, …), and foreign keys embed the target's prefix (`p_u_id` → `user.u_id`). `post_comment` references its author by id (`pc_u_id`, indexed, a foreign key to `user.u_id`) since phase 7 part 2; before, by login (`pc_u_login`, no foreign key; review G3). Since phase 7 part 2 `category` has an English and a Russian title (`c_title_en`, `c_title_ru`, each `UNIQUE`; review G4). `create.sql` (in `src/main/sql`, not packaged into the WAR since phase 2) drops and recreates the `blog` database in `utf8mb4`, creates the application's account `blog` (SELECT, INSERT, UPDATE and DELETE on `blog.*`), and seeds 3 roles, 6 users each with a `user_info` row and a bcrypt password, 3 categories, 4 posts, 3 comments, 21 tags and 8 post–tag links (phase 1; on develop it aborted at the first post, `doc/review.md` F1; phase 3 removed the second "C" tag). Since phase 3 `c_slug` and `t_title` are `UNIQUE`; the collation `utf8mb4_unicode_ci` compares without case, so lookups by login, slug or title ignore case. The foreign keys are `ON DELETE NO ACTION` (except `user` → `user_info`, `ON DELETE CASCADE` from `user_info`), so the services delete dependent rows first.

### Schema migrations (phase B part 4)

The schema has one source: numbered, forward-only SQL scripts in `src/main/resources/db/migrations`, `V001__schema.sql` (the tables above, their indexes and foreign keys, and the roles) and `V002__grants.sql` (the application account's four rights). A change is a new script; an applied script is never edited (`MigrationChecksumsTest` keeps their checksums). The runner, `by.bsuir.blog.migrate.Migrate`, is a command beside the application, not part of it: it uses plain JDBC through `DriverManager` (one connection, auto-commit), not the pool or the mapper, reads its settings from `BLOG_MIGRATE_*` environment variables only, logs to standard output, and needs nothing from Tomcat, so a Cloud Run job runs it from the unpacked WAR before a new revision gets traffic.

```mermaid
flowchart TD
  start(["Migrate: settings from the environment"]) --> auth{"BLOG_MIGRATE_AUTH"}
  auth -->|password| connect["DriverManager.getConnection"]
  auth -->|iam| token["token from the metadata server (Metadata-Flavor: Google), TLS required"] --> connect
  connect --> lock{"GET_LOCK('blog-migrate', timeout)"}
  lock -->|not free in time| fail(["exit 1"])
  lock -->|held| table["CREATE TABLE IF NOT EXISTS schema_version"]
  table --> plan{"MigrationPlan: scripts of the build vs. rows"}
  plan -->|"a row with sv_success 0, a changed checksum, a gap below an applied script"| fail
  plan -->|pending scripts in order| apply["per script: row (sv_success 0), statements one by one, row marked successful"]
  apply -->|a statement fails: the row stays| fail
  apply --> done(["RELEASE_LOCK, exit 0"])
```

- **Why a lock and a row before the script.** Two job executions (a retry, a deploy of staging and a manual run) must not interleave DDL; `GET_LOCK` belongs to the connection, so the server frees it when the runner dies. MySQL commits each DDL statement at once, so a failed script cannot be rolled back: the row written before it, still unsuccessful, tells the next run that a person must look first.
- **Splitting.** `SqlStatements` splits at the semicolons outside strings, quoted names and comments, so the driver needs no `allowMultiQueries`; statements go with JDBC escape processing off.
- **Where each database comes from.** Development: `docker-init.sh` in the Compose `db` (create.sql, the scripts through the `mysql` client, rows in `schema_version` with the same checksums, the seed), so the runner afterwards has nothing to do; by hand, the same three steps with the runner. Integration tests: `IntegrationDatabase.fresh()` runs create.sql, the runner and the seed before every test. Cloud: OpenTofu creates the database and the accounts, a one-time bootstrap grants the IAM account its rights, and the job applies the scripts; the first admin is promoted by the same job with `--promote-admin=<login>`.

## 6. Cross-cutting concerns

- **Internationalisation.** A request with a `language` parameter (`en` or `ru`) makes `LocaleFilter` store `lang` in the session (creating one only then, since phase 5 part 3) and redirect back to the page the link names in `target` (the home page if it names none or an unsafe one; until cloud phase B part 3, else to the session's `latest` URL); without `lang` the pages are English. JSPs read strings with `fmt:message` from the `Blog-messages` bundle (English and Russian); since phase 4 no view prints text of its own, dates are formatted for the language (in UTC) and category names are translated where the bundles have them.
- **Caching.** The filter sets `Cache-Control: private, no-store, no-cache, must-revalidate` on every controller response.
- **Transactions.** Outside a transaction each statement runs in auto-commit mode on a pooled connection, so it is its own transaction and nothing stays open between requests. Since phase 3 the services run every multi-row write through `Transactions.inTransaction`: sign-up, user update and delete, saving, updating and deleting a post, linking tags and deleting a tag each commit or roll back as one (`doc/review.md` C4). The transaction's connection is bound to the request thread only while the work runs.
- **Error handling** (phase 1). Actions wrap service exceptions in `ActionException`; the controller catches it and any runtime exception, logs it once and sends 500, which `web.xml` maps to the friendly `error.jsp`; unknown actions and missing posts, users, categories and tags are 404 (`notFound.jsp`). No stack trace reaches the client. With the database down, every page that needs it is that 500 page, and the application recovers by itself (phase 2).
- **Logging.** Log4j 2 (2.26.1 since phase 0; its web module is `log4j-jakarta-web` since phase 6, `log4j-web` before, with the same listener and filter class names). `log4j2.xml` logs `by.bsuir.blog` at `info` to the rolling file `${catalina.base}/logs/blog.log` (phase 1) and everything at `warn` to the console. `web.xml` declares Log4j's listener first and maps its filter, so Log4j stops after `PersistenceListener` has logged the shutdown (phase 2, `doc/review.md` H7). No class prints to standard output.
- **Behind a proxy (cloud phase B part 2).** `META-INF/context.xml` adds Tomcat's `RemoteIpValve` and an `Rfc6265CookieProcessor` with `sameSiteCookies="lax"`. When the direct peer is in Tomcat 11.0.29's default `internalProxies` (10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16, 169.254.0.0/16, 100.64.0.0/10, 127.0.0.0/8, ::1/128, fe80::/10, fc00::/7; Cloud Run's proxy reaches the container from 169.254.0.0/16), the valve sets the scheme from `X-Forwarded-Proto` (`https`: `isSecure()` true, server port 443) and the remote address from `X-Forwarded-For`, which it reads from the right, skipping internal and trusted proxies, up to the first other address. Trusted proxies are `BLOG_TRUSTED_PROXIES` (CIDR list; `trustedProxies="${BLOG_TRUSTED_PROXIES:-}"`, filled from the environment when Tomcat runs with `org.apache.tomcat.util.digester.PROPERTY_SOURCE=…EnvironmentPropertySource`, as Cargo's `cargo.jvmargs` sets, or from a system property; empty means none). Google's external Application Load Balancer sends `X-Forwarded-For: <client>, <load balancer address>`, so its forwarding-rule addresses must be listed there, or every client is the load balancer (observed with a simulated chain). The Host header is left alone. Nothing in the application reads forwarding headers: `SiteUrl`, `SessionState` (`Secure` from `isSecure()`) and every redirect (a path inside the application with the context path, which Tomcat sends as a relative `Location`) follow the request. The application logs no client address; Tomcat's own access log shows the client only if its `AccessLogValve` has `requestAttributesEnabled="true"` (the valve sits in the context, after the host's access log; on Cloud Run the platform's request log has the client anyway).
- **Configuration.** DB settings are in `db.properties` on the classpath and are local development defaults; every key can be overridden by an environment variable `BLOG_DB_<KEY>` of the server process (phase 2). On develop the Tomcat deploy credentials were in `pom.xml`; since phase 0 they come from `~/.m2/settings.xml` (server id `tomcatserver`; since phase 6 as `cargo.remote.username` and `cargo.remote.password` inside its `<configuration>`, for Cargo's remote deployer).
- **Lifecycle** (phase 2). `PersistenceListener` starts the pool and, when the application stops, closes it, deregisters the JDBC drivers the application loaded and stops Connector/J's abandoned-connection cleanup thread, so undeploying leaves no connection, driver or thread behind.

## 7. Known gaps and defects

These were first found on main. Each item says how it stands on develop and, where they changed it, after phases 1 to 3; `doc/review.md` has the full findings.

**Unfinished features**

- Posts: `SendPostAction` now saves posts (**fixed on develop**). Saving needed a hand-typed unique slug, and failures gave no feedback (`doc/review.md` F6, B11) — **fixed in phase 4** (430d9cd, 23eb6fa, d674fb4).
- `JoinAction` returned null and was not registered — **no longer applicable**: it is gone, and `LogoutAction` took its place.
- Unregistered navbar links: `latestPost` is now registered (**fixed on develop**). "Profile settings" linked to `changeSettings`, which is still not registered; **phase 1** hides the link (60910d8), and an unknown action is a 404 (04bddb2).
- A logout and a comment form now exist (**fixed on develop**). There was no role-based access control: any logged-in user could publish, and `writePost` was reachable without logging in — **fixed in phase 4** (26bfc0b).
- `base.tag` linked `css/style.css`, which does not exist (only `main.css` and `login.css` do) — **fixed in phase 1** (0ac36f1).
- New on develop: the sign-up form sends `login` while `SignInAction` read `userLogin`, so registration through the UI always failed (`doc/review.md` B8) — **fixed in phase 1** (033e0f1).
- New on develop: 13 message keys used by the new pages were missing from both bundles (`doc/review.md` B9) — **fixed in phase 1** (6197baa).
- New on develop: `AuthenticationFilter` is an empty, undeclared class (`doc/review.md` A10) — **deleted in phase 4** (26bfc0b).

- Drafts were readable by anyone who knew their slug, and dates were printed raw (`doc/review.md` F4, B7) — **fixed in phase 4** (4a545ec, faf79d1, 90bcdbe). Pagination was missing — **added in phase 5** (8424e22), with search (4022361), RSS (c08eea2), Markdown (7b76ba7) and scheduled publishing (546e94b).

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
- `LocaleFilter` redirected the first `?language=` of a session to its own URL forever, and replayed a POST as a GET after a language switch (`doc/review.md` B7) — **fixed in phase 4** (37f518c). Since phase 5 it does not remember the RSS feed as the page to return to.
- Left from phase 7 part 2: the CSRF field created the session while a page rendered, which would have failed (no cookie) once a page had written more than the response buffer before its first POST form — **fixed in phase 7 part 3** (b8a88b8): the controller makes the session and token before it forwards to the page of an action that accepts POST.
- New in phase 5: a post published a moment ago could be missing from the lists for up to half a second, because MySQL rounds fractional seconds up (`doc/review.md` G2) — **fixed** (546e94b).
- Every list page cost 1 + 3N queries (`doc/review.md` G1) — **fixed in phase 5** for the post lists (8424e22); the "Comments" tab costs two since phase 5 part 2 (ad335f5); the unused `PostService.getAll`, which still cost N+1, was removed in phase 7 (1ab272d).
- A role change took effect only at the user's next log-in, and nothing ended the sessions of a user whose password was changed — **fixed in phase 5 part 2** (9ac6912, `AccountCheck`).
- Deleting a category that posts use ended on the 500 page — **fixed in phase 5 part 2** (10ae8be, `CategoryInUseException`).
- New in phase 5 part 2, left open: a comment sent while its author's login changes can keep the old login (`doc/review.md` G3), and a renamed seeded category keeps its translated name (G4). **Both fixed in phase 7 part 2** (dcaea14, b0023c9).
