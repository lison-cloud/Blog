# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Blog web application: a Java 8 servlet/JSP WAR (`by.bsuir:blog`) built with Maven, backed by MySQL. No Spring, no Hibernate — the front controller, DI-less singletons, the ORM-like `mapper` package and its connection pool are all hand-written. `doc/plan.md` is the plan for finishing the app, and `doc/review.md` lists the known defects by id (A1, B8, …).

## Commands

```bash
./mvnw clean verify                          # compile with --release 8, run the JUnit 5 tests, build target/blog.war
./mvnw test                                  # tests only
./mvnw test -Dtest=CriteriaSelectImplTest    # one test class; -Dtest=Class#method for one method
./mvnw dependency:tree
docker compose up -d db                      # MySQL 8.4.13 on 127.0.0.1:3306; loads create.sql when its volume is first created
docker compose down -v                       # drop the database volume so create.sql runs again on the next `up`
./mvnw verify cargo:run                      # Tomcat 9.0.123 serving http://localhost:8080/blog/
./mvnw tomcat7:redeploy                      # deploy to a running Tomcat; needs <server><id>tomcatserver</id> (role manager-script) in ~/.m2/settings.xml
mysql -u root -p < src/main/sql/create.sql   # create the `blog` schema and the application account by hand, without Docker
```

- `JAVA_HOME` must point at a JDK 9 or newer (the build uses `maven.compiler.release` 8); building was verified with JDK 25. On this machine the only JDK is the one bundled in the VS Code Java extension, which is not on `PATH`. The wrapper downloads Maven 3.9.16.
- The Compose setup was verified on 2026-11-16 with Docker Engine 29.10.0 and Docker Compose v5.7.1: the container becomes healthy, `create.sql` runs on first start without errors, and `down -v` followed by `up` runs it again.
- `create.sql` (in `src/main/sql`, so it is not packaged into the WAR) drops and recreates the `blog` database, creates the application account `blog` / `blog-dev`, and seeds six accounts whose passwords are `<login>-dev` (listed at the top of the script). Running it against a running app is safe: the app's idle connections hold no locks.
- Tests are JUnit 5 in `src/test/java`, in the package of the class under test, named `<Class>Test` with `test…` methods; they need no database. The pool and executor tests use `java.lang.reflect.Proxy` fakes (`FakeConnection`, `FakeConnectionFactory`); there is no mocking library. There is no linter.
- DB connection settings are in `src/main/resources/db.properties`: local development defaults only (`jdbc:mysql://localhost:3306/blog` as `blog` / `blog-dev`, plus the pool settings). Every key can be overridden by an environment variable of the server process named `BLOG_DB_` plus the key in upper snake case (`BLOG_DB_URL`, `BLOG_DB_PASSWORD`, `BLOG_DB_MAX_CONNECTIONS`, …); real credentials go there, never into the file. Cargo passes the shell's environment on to Tomcat.
- MySQL need not be running when the app starts: until it is reachable every page that needs it is the friendly 500 page, and the app connects by itself once it is up.
- The app must be deployed under the `/blog` context path — see the redirect convention below.

## Architecture

Request flow: `index.jsp` → redirect to `/controller` → `EncodingFilter` → `Log4jServletFilter` → `LocaleFilter` → `Controller` servlet → `Action` → `Service` → `Repository` → `mapper` (`EntityManager`) → JDBC. `PersistenceListener` (a `ServletContextListener`) starts the connection pool before the controller is created and shuts it down when the app stops.

### Front controller and actions

- `Controller` is the only servlet (mapped to `/controller` in `web.xml`). It picks an `Action` by the `action` request parameter (lower-cased; missing → `DefaultAction`) via the map in `ActionFactoryImpl`; `ActionFactory.getAction` returns an `Optional`, and an unknown `action` value is answered with 404. **New actions must be registered in that map.**
- Request-parameter names are constants in the `Action` interface. `LOGIN_PARAM` (`"login"`) is the log-in/sign-up form field and the session key; `USER_LOGIN` (`"userLogin"`) names the user being viewed. Mixing them up once broke sign-up (`doc/review.md` B8).
- `Action.execute` returns a view string and throws `ActionException`, which wraps the service exceptions. If the view starts with `/blog` the controller sends a redirect; otherwise it forwards (views are JSPs under `/WEB-INF/pages/`). This hardcodes the `/blog` context path. `Action.notFound(response)` answers 404 for a missing post, user, category or tag.
- The controller catches `ActionException` and the `ServletException`, `IOException` or `RuntimeException` an action or view may throw, logs it (without the query string, which can hold a password) and sends 500. `web.xml` maps 404 to `notFound.jsp` and 500 to `error.jsp`, so no stack trace reaches the client.
- Authentication state is the `login` session attribute, set by `LoginAction` and `SignUpAction` on success (both rotate the session id first) and cleared by `LogoutAction`. Actions check it themselves. `filter/AuthenticationFilter` exists but is an empty class that `web.xml` does not declare, and roles are never checked.
- `LocaleFilter` stores `lang` in the session (default `en`), switches it on a `language` request parameter, and redirects back to the last visited URL (`latest` session attribute). `EncodingFilter` must stay the first filter: once a filter has read a parameter, the request encoding can no longer be set.

### Layering conventions

- Every action, service, and repository is a lazily-initialised singleton with a private constructor and a static `getInstance()`; dependencies are obtained by calling `getInstance()` on the impl class in the constructor. Exceptions: `UserServiceImpl` creates `AuthenticationUtilImpl` with `new`; the mapper and metadata singletons are `newInstance(...)` methods that ignore their argument after the first call; and the pool is built by `PersistenceListener` and handed to `AbstractBaseRepository.initRepository(pool)`.
- Interfaces sit in the package root, implementations in `impl/`. Exceptions: `BlogMetadata` and `AbstractBaseRepository` are implementations in package roots, and the `metadata/impl` classes implement `mapper.Table`.
- Each layer has its own exception classes in `exception/` and wraps the exception of the layer below: mapper exceptions → `RepositoryException` → `*ServiceException` → `ActionException`. This is a wrapping chain, not inheritance: `MapperException` is not the superclass of the mapper's exceptions, and `CriteriaBuilderException` and `NoSuchColumnException` are unchecked.
- Single-row lookups return `Optional` in repositories and services. Return `Optional.empty()` for "not found" rather than throwing, and never initialise an `Optional` local to null (`doc/review.md` B10).
- Logging is Log4j 2: `private static final Logger LOGGER = LogManager.getLogger(<Class>.class)`, configured by `src/main/resources/log4j2.xml` (file `${catalina.base}/logs/blog.log`). Never `System.out` or `printStackTrace`. `web.xml` declares Log4j's own listener first, so Log4j stops after the other listeners.
- `entities/` (`PostEntity`, `UserEntity`, `PostCommentEntity`) mirror DB rows with foreign-key ids, except that `PostCommentEntity` refers to its author by `userLogin`. `dto/` holds view-facing objects (`Post`, `User`, `PostComment`) assembled by services; simple tables (`Category`, `Tag`, `UserInfo`, `UserRole`) use the DTO class directly as the persisted type. Services do the entity ↔ DTO conversion by hand. A nullable column needs a field that can hold null (a wrapper type, e.g. `UserEntity.userInfoId` is a `Long`): the driver returns null for SQL NULL.
- Input validation goes through `service/util/ValidationUtil` (throws `ValidationException`); passwords use jBCrypt via `AuthenticationUtil`.

### Custom mapper (`by.bsuir.blog.mapper`)

A small JPA-Criteria-like layer with its own connection pool, independent of the blog domain. It is kept and fixed in place (owner decision, `doc/plan.md` §2); do not replace it or the pool with a library.

- `PersistenceListener.contextInitialized` calls `ConnectionPoolFactory.init("db.properties")` (which applies the `BLOG_DB_*` overrides and loads the driver class) and `AbstractBaseRepository.initRepository(pool)`. Repositories read the static entity-manager factory in a field initializer, so they cannot be created before that. `contextDestroyed` closes the pool, deregisters the JDBC drivers loaded by the web application and stops Connector/J's cleanup thread.
- `ConnectionPoolImpl` is guarded by its own monitor; the invariants are in its Javadoc. It lends at most `maxConnections`, opens new ones in the borrowing thread outside the lock, checks an idle connection with `isValid(validationTimeoutSeconds)` before lending it, waits at most `borrowTimeoutMillis` for a free one, retires connections older than `maxLifetimeMillis`, and refuses borrows after `closeAll()`. Callers hand a connection back with `free` or, when it may be broken, `discard`. It opens connections through a `ConnectionFactory`, the seam the tests use.
- `QueryExecutorImpl` runs each statement in auto-commit mode on its own pooled connection, with try-with-resources, so no transaction stays open; there are no multi-statement transactions yet (`doc/plan.md` phase 3). After an `SQLException` it discards the connection unless the SQLState class is 21, 22, 23, 40, 42 or 44 (errors about the statement).
- `EntityManager` offers `add`/`update`/`find`/`remove` by `Table`, plus `createQuery(...)` for either criteria objects (`CriteriaSelect/Insert/Update/Delete` from `CriteriaBuilder`) or raw SQL with `?` parameters and a `Table` for result mapping. `createQuery` executes immediately.
- Mapping is explicit, not reflective: each persisted class has a `Table` implementation in `metadata/impl/` (table name, id column, and a map of column name → `DefaultField(getter, setter, type, nullable)`; the code names that last argument `isDefault` and stores it as `isNull`), registered in `BlogMetadata`. **Adding a column or entity means updating `create.sql`, the entity/DTO class, its `*Metadata` class, and (for a new entity) `BlogMetadata`.** `BlogMetadataTest` fails if the metadata's columns or nullability disagree with `create.sql`.
- Column names follow a table-prefix convention (`p_title`, `u_login`, `pc_text`, `pt_p_id`). Criteria queries reference them via `table.getColumn("...")`, which throws `NoSuchColumnException` on typos; raw SQL spells them inline.
- Repositories extend `AbstractBaseRepository<T>` for CRUD and use criteria for single-table equality lookups (one WHERE, optionally one ORDER BY); joins and multi-condition queries are written as raw SQL using `QueryUtils.cols(table)` for the select list (see `PostRepositoryImpl.getByTag`).

### Database

- MySQL 8.4 with MySQL Connector/J 26.10.0 (`com.mysql:mysql-connector-j`, runtime scope, `protobuf-java` excluded because only the unused X DevAPI needs it). The JDBC URL sets `connectionTimeZone=UTC` and `forceConnectionTimeZoneToSession=true` (DATETIME values are UTC), `characterEncoding=UTF-8` (utf8mb4), `connectTimeout` and `socketTimeout`.
- The application connects as `blog`@`'%'`, which has only SELECT, INSERT, UPDATE and DELETE on `blog.*`; never as root.

### Views

- `web.xml` auto-includes `base.jspf` (JSTL taglibs, `blog:` functions from `WEB-INF/tld/blog.tld`, `template:` tag files, locale + bundle setup) into every JSP via `include-prelude`. The stylesheet links (`fragment/style.jspf`) are included inside `<head>` by `tags/template/base.tag` and by `login.jsp` and `signUp.jsp`, which do not use the layout tag.
- UI strings are in `Blog-messages_en.properties` / `Blog-messages_ru.properties`; add new keys to both (a missing key renders as `???key???`). Both files must stay ASCII, with `\uXXXX` escapes for Cyrillic, because Java 8 reads them as ISO-8859-1. `MessageBundlesTest` checks both, and that every `blog.*` key used in the views and the Java code exists.
