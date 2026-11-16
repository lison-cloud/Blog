# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Blog web application: a Java 8 servlet/JSP WAR (`by.bsuir:blog`) built with Maven, backed by MySQL. No Spring, no Hibernate — the front controller, DI-less singletons, and the ORM-like `mapper` package are all hand-written.

## Commands

```bash
mvn package                 # builds target/blog.war
mvn tomcat7:deploy          # deploy to a running Tomcat at localhost:8080 (manager user admin/admin, context /blog)
mvn tomcat7:redeploy        # redeploy after changes
mysql -u root -p < src/main/resources/create.sql   # create the `blog` schema and seed data
```

- There are no tests (`src/test` does not exist; JUnit 3.8.1 is declared but unused) and no linter configured.
- DB connection settings live in `src/main/resources/db.properties` (MySQL at `localhost/blog`, `root`/`root`), loaded from the classpath on servlet init.
- The app must be deployed under the `/blog` context path — see the redirect convention below.

## Architecture

Request flow: `index.jsp` → redirect to `/controller` → `LocaleFilter` → `Controller` servlet → `Action` → `Service` → `Repository` → `mapper` (`EntityManager`) → JDBC.

### Front controller and actions

- `Controller` is the only servlet (mapped to `/controller` in `web.xml`). It picks an `Action` by the `action` request parameter (lower-cased; missing → `DefaultAction`) via the map in `ActionFactoryImpl`. **New actions must be registered in that map**; an unknown `action` value yields a null action and an NPE.
- `Action.execute` returns a view string. If it starts with `/blog` the controller sends a redirect; otherwise it forwards (views are JSPs under `/WEB-INF/pages/`). This hardcodes the `/blog` context path.
- Authentication state is the `login` session attribute (set by `LoginAction`); actions check it themselves — there is no auth filter.
- `LocaleFilter` stores `lang` in the session (default `en`), switches it on a `language` request parameter, and redirects back to the last visited URL (`latest` session attribute).

### Layering conventions

- Every action, service, and repository is a lazily-initialised singleton with a private constructor and a static `getInstance()`; dependencies are obtained by calling `getInstance()` on the impl class in the constructor.
- Interfaces sit in the package root, implementations in `impl/`, and each layer has its own checked exception hierarchy in `exception/` (`MapperException` → `RepositoryException` → `ServiceException`). Each layer wraps the exception of the layer below.
- `entities/` (`PostEntity`, `UserEntity`, `PostCommentEntity`) mirror DB rows with foreign-key ids. `dto/` holds view-facing objects (`Post`, `User`, `PostComment`) assembled by services; simple tables (`Category`, `Tag`, `UserInfo`, `UserRole`) use the DTO class directly as the persisted type. Services do the entity ↔ DTO conversion by hand.
- Input validation goes through `service/util/ValidationUtil` (throws `ValidationException`); passwords use jBCrypt via `AuthenticationUtil`.

### Custom mapper (`by.bsuir.blog.mapper`)

A small JPA-Criteria-like layer, independent of the blog domain:

- `ConnectionPoolFactory.init("db.properties")` builds the `ConnectionPoolImpl`; `Controller.init()` triggers this through `AbstractBaseRepository.initRepository(...)`, so repositories cannot be used before the servlet has initialised.
- `EntityManager` offers `add`/`update`/`find`/`remove` by `Table`, plus `createQuery(...)` for either criteria objects (`CriteriaSelect/Insert/Update/Delete` from `CriteriaBuilder`) or raw SQL with `?` parameters and a `Table` for result mapping.
- Mapping is explicit, not reflective: each persisted class has a `Table` implementation in `metadata/impl/` (table name, id column, and a map of column name → `DefaultField(getter, setter, type, nullable)`), registered in `BlogMetadata`. **Adding a column or entity means updating `create.sql`, the entity/DTO class, its `*Metadata` class, and (for a new entity) `BlogMetadata`.**
- Column names follow a table-prefix convention (`p_title`, `u_login`, `pc_text`, `pt_p_id`); always reference them via `table.getColumn("...")`, which throws `NoSuchColumnException` on typos.
- Repositories extend `AbstractBaseRepository<T>` for CRUD and use criteria for single-table queries; joins are written as raw SQL using `QueryUtils.cols(table)` for the select list (see `PostRepositoryImpl.getByTag`).

### Views

- `web.xml` auto-includes `/WEB-INF/fragment/style.html` and `base.jspf` (JSTL taglibs, `blog:` functions from `WEB-INF/tld/blog.tld`, `template:` tag files, locale + bundle setup) into every JSP via `include-prelude`.
- UI strings are in `Blog-messages_en.properties` / `Blog-messages_ru.properties`; add new keys to both.
