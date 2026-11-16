# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Blog web application: a Java 8 servlet/JSP WAR (`by.bsuir:blog`) built with Maven, backed by MySQL. No Spring, no Hibernate — the front controller, DI-less singletons, and the ORM-like `mapper` package are all hand-written. `doc/plan.md` is the plan for finishing the app, and `doc/review.md` lists the known defects by id (A1, B8, …).

## Commands

```bash
./mvnw clean verify                          # compile with --release 8, run the JUnit 5 tests, build target/blog.war
./mvnw test                                  # tests only
./mvnw test -Dtest=CriteriaSelectImplTest    # one test class; -Dtest=Class#method for one method
./mvnw dependency:tree
./mvnw verify cargo:run                      # Tomcat 9.0.123 serving http://localhost:8080/blog/
./mvnw tomcat7:redeploy                      # deploy to a running Tomcat; needs <server><id>tomcatserver</id> (role manager-script) in ~/.m2/settings.xml
docker compose up -d db                      # MySQL 8.4.13 on 127.0.0.1:3306, loads create.sql on first start (UNTESTED: no Docker on this machine)
docker compose down -v                       # drop the database volume so create.sql runs again
mysql -u root -p < src/main/resources/create.sql   # create the `blog` schema by hand
```

- `JAVA_HOME` must point at a JDK 9 or newer (the build uses `maven.compiler.release` 8); building was verified with JDK 25. On this machine the only JDK is the one bundled in the VS Code Java extension, which is not on `PATH`. The wrapper downloads Maven 3.9.16.
- `create.sql` drops and recreates the `blog` database and seeds it; check `doc/review.md` F1 and A2 for whether the seed loads completely and the seeded accounts can log in.
- Tests are JUnit 5 in `src/test/java`, in the package of the class under test, named `<Class>Test` with `test…` methods; they need no database. There is no linter.
- DB connection settings live in `src/main/resources/db.properties` (MySQL at `localhost/blog`, `root`/`root`), loaded from the classpath on servlet init. MySQL must be running before the app starts, or every request is a 500 "cannot init repository".
- The app must be deployed under the `/blog` context path — see the redirect convention below.

## Architecture

Request flow: `index.jsp` → redirect to `/controller` → `LocaleFilter` → `Controller` servlet → `Action` → `Service` → `Repository` → `mapper` (`EntityManager`) → JDBC.

### Front controller and actions

- `Controller` is the only servlet (mapped to `/controller` in `web.xml`). It picks an `Action` by the `action` request parameter (lower-cased; missing → `DefaultAction`) via the map in `ActionFactoryImpl`. **New actions must be registered in that map**; an unregistered `action` value reaches no action (`doc/review.md` B1).
- Request-parameter names are constants in the `Action` interface. `LOGIN_PARAM` (`"login"`) is the log-in/sign-up form field and the session key; `USER_LOGIN` (`"userLogin"`) names the user being viewed. Mixing them up broke sign-up on develop (`doc/review.md` B8).
- `Action.execute` returns a view string. If it starts with `/blog` the controller sends a redirect; otherwise it forwards (views are JSPs under `/WEB-INF/pages/`). This hardcodes the `/blog` context path.
- Authentication state is the `login` session attribute, set by `LoginAction` and by the sign-up action (`SignInAction` on develop) on success, and cleared by `LogoutAction`. Actions check it themselves. `filter/AuthenticationFilter` exists but is an empty class that `web.xml` does not declare, and roles are never checked.
- `LocaleFilter` stores `lang` in the session (default `en`), switches it on a `language` request parameter, and redirects back to the last visited URL (`latest` session attribute).

### Layering conventions

- Every action, service, and repository is a lazily-initialised singleton with a private constructor and a static `getInstance()`; dependencies are obtained by calling `getInstance()` on the impl class in the constructor. Exceptions: `UserServiceImpl` creates `AuthenticationUtilImpl` with `new`, and the mapper and metadata singletons are `newInstance(...)` methods that ignore their argument after the first call.
- Interfaces sit in the package root, implementations in `impl/`. Exceptions: `BlogMetadata` and `AbstractBaseRepository` are implementations in package roots, and the `metadata/impl` classes implement `mapper.Table`.
- Each layer has its own exception classes in `exception/` and wraps the exception of the layer below: mapper exceptions → `RepositoryException` → `*ServiceException`. This is a wrapping chain, not inheritance: `MapperException` is not the superclass of the mapper's exceptions, and `CriteriaBuilderException` and `NoSuchColumnException` are unchecked.
- Single-row lookups return `Optional` in repositories and services. Return `Optional.empty()` for "not found" rather than throwing, and never initialise an `Optional` local to null (`doc/review.md` B10).
- Logging is Log4j 2: `private static final Logger LOGGER = LogManager.getLogger(<Class>.class)`, configured by `src/main/resources/log4j2.xml`.
- `entities/` (`PostEntity`, `UserEntity`, `PostCommentEntity`) mirror DB rows with foreign-key ids, except that `PostCommentEntity` refers to its author by `userLogin`. `dto/` holds view-facing objects (`Post`, `User`, `PostComment`) assembled by services; simple tables (`Category`, `Tag`, `UserInfo`, `UserRole`) use the DTO class directly as the persisted type. Services do the entity ↔ DTO conversion by hand.
- Input validation goes through `service/util/ValidationUtil` (throws `ValidationException`); passwords use jBCrypt via `AuthenticationUtil`.

### Custom mapper (`by.bsuir.blog.mapper`)

A small JPA-Criteria-like layer, independent of the blog domain:

- `ConnectionPoolFactory.init("db.properties")` builds the `ConnectionPoolImpl`; `Controller.init()` triggers this through `AbstractBaseRepository.initRepository(...)`, so repositories cannot be used before the servlet has initialised. The pool and the mapper are kept and fixed in place (owner decision, `doc/plan.md` §2); do not replace them with a library.
- `EntityManager` offers `add`/`update`/`find`/`remove` by `Table`, plus `createQuery(...)` for either criteria objects (`CriteriaSelect/Insert/Update/Delete` from `CriteriaBuilder`) or raw SQL with `?` parameters and a `Table` for result mapping. `createQuery` executes immediately.
- Mapping is explicit, not reflective: each persisted class has a `Table` implementation in `metadata/impl/` (table name, id column, and a map of column name → `DefaultField(getter, setter, type, nullable)`; the code names that last argument `isDefault` and stores it as `isNull`), registered in `BlogMetadata`. **Adding a column or entity means updating `create.sql`, the entity/DTO class, its `*Metadata` class, and (for a new entity) `BlogMetadata`.**
- Column names follow a table-prefix convention (`p_title`, `u_login`, `pc_text`, `pt_p_id`). Criteria queries reference them via `table.getColumn("...")`, which throws `NoSuchColumnException` on typos; raw SQL spells them inline.
- Repositories extend `AbstractBaseRepository<T>` for CRUD and use criteria for single-table equality lookups (one WHERE, optionally one ORDER BY); joins and multi-condition queries are written as raw SQL using `QueryUtils.cols(table)` for the select list (see `PostRepositoryImpl.getByTag`).

### Views

- `web.xml` auto-includes `/WEB-INF/fragment/style.html` and `base.jspf` (JSTL taglibs, `blog:` functions from `WEB-INF/tld/blog.tld`, `template:` tag files, locale + bundle setup) into every JSP via `include-prelude`.
- UI strings are in `Blog-messages_en.properties` / `Blog-messages_ru.properties`; add new keys to both (a missing key renders as `???key???`, `doc/review.md` B9).
