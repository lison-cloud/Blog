# Naming conventions: Blog (`by.bsuir:blog`)

*Originally derived from the code on `main` (aec5da2) on 2026-11-16 and reconciled with `develop` (28e5c76) the same day. It was then updated on 2026-11-17 for phases 1 and 2 of `doc/plan.md` (commits e28a6a4..52b1bc8 and 503a917..2b11202, made on 2026-11-16). It now describes current practice in the code after phase 2, not a target style. Where develop changed a convention, the text says "on develop"; where phase 1 or 2 changed one, it names the commit. On 2026-11-25 it was updated for phase 3 (983dcac..30a1ede) where phase 3 changed a convention: the composition root replaced the singletons (§3.1, §3.6), transactions and `*IT` tests brought new names (§2.5, §7), and the renames of decision 3 were made (§5.4, §8). Counts in the other sections are still those after phase 2 unless they say otherwise.* Phase 4 part 1 (4d448c5..0b77620, 2026-11-25) added the `security` package, five actions, three pages and the session attributes `account`, `csrf` and `target`; phase 4 part 2 (b747c29..faf79d1) added the `view` package, the tag directory `tags/format`, the request parameter `target` and the dotted keys `blog.category.<slug>`, and removed `POST_SLUG`. The sections that changed say so, and line numbers elsewhere may have moved. **Phase 7 part 1** (fd7c094..b834969, 2026-11-30) replaced the 13 `*Metadata` classes of `metadata/impl` with one `metadata.TableBuilder` and table definitions in `BlogMetadata` (§1, §2.2, §2.3, §3.6, §5.4), added `action.ActionResult` (§1), and removed the mapper's `newInstance` factories (§3.1); the notes marked "phase 7" say where, and counts elsewhere are older.

This document records how things are named in the code today, so that new code can be named the same way. It covers Java, the web tier, resources, the database and the build. Where the code disagrees with itself, both patterns and their counts are given. The dominant pattern is the default for new code. Recommendations appear only where the code gives no clear answer, and they are labelled **Recommendation**. Section 8 lists every inconsistency in one place, and section 9 records the corrections this document asked for in `CLAUDE.md` and the other docs.

**Path conventions.* **Phase 5 part 1** (8424e22..71bc8e5, 2026-11-25) changed the names listed in section 3.3 and the new web names in sections 4 and 5, and **phase 5 part 2** (a760438..d220661) added the actions, parameters, attributes, pages and keys of the settings page and the admin area in section 4 and 5.1; their notes are marked so, and the counts elsewhere are those of phase 2 unless a note says otherwise.*
- Java files are cited by file name only. All 148 Java file names are unique; they live under `src/main/java/by/bsuir/blog/`.
- `pages/`, `fragment/`, `tags/` and `tld/` mean `src/main/webapp/WEB-INF/pages/`, `.../fragment/`, `.../tags/template/` and `.../tld/`. `web.xml` is `src/main/webapp/WEB-INF/web.xml`.
- `css/` and `index.jsp` are under `src/main/webapp/`.
- `messages_en` and `messages_ru` mean `src/main/resources/Blog-messages_en.properties` and `..._ru.properties`. `db.properties` is in `src/main/resources/`; `create.sql` is in `src/main/sql/` (moved there from `src/main/resources/` in 30f3756, so that it is not packaged into the WAR).
- **Since phase B part 4 of `doc/cloud-plan.md`** `create.sql` only drops and recreates the empty database and creates the development accounts; the DDL is in the migration scripts `src/main/resources/db/migrations/V001__schema.sql` and `V002__grants.sql`, and the seed data in `src/main/sql/seed-dev.sql`. Citations of `create.sql` lines here refer to the file before that change.

**How the counts were made.** Every count comes from grep (or a read) over all 148 Java files and all web, resource and build files of the code after phase 2; the CSS counts come from a small script that was checked against the main figures first. They were first made on develop and recounted for the update after phase 2. Nothing is a sample unless the text says so. `pom.xml` means the current POM.

## 1. Quick reference

| To name a new… | Do this | Example |
|---|---|---|
| Java package | `by.bsuir.blog.<layer>`, one lowercase singular word; subpackages `impl`, `exception`, `util` | `by.bsuir.blog.service.impl` |
| Service / repository interface | `<Noun>Service`, `<Noun>Repository` in the layer root; `<Noun>` is the domain name without `Entity` | `PostService`, `PostRepository` |
| Implementation of a one-impl interface | `<Interface>Impl` in the sibling `impl/` package | `PostServiceImpl`, `CriteriaBuilderImpl` |
| Action | `<ActionValue>Action` in `action/impl`, registered in `CompositionRoot.buildActionFactory` under the lower-cased stem (phase 3) | `PostDetailAction` → `"postdetail"` |
| Row class with foreign-key ids | `<Noun>Entity` in `entities` | `PostEntity` |
| View object, or simple table type | Plain noun in `dto` | `Post`, `Tag` |
| Table metadata (phase 7) | A private method named after the table (lowerCamel) in `BlogMetadata`, built with `TableBuilder.of("<table>", <Class>::new)`; column-name constants used outside the metadata are the column name in UPPER_SNAKE | `post()`, `userSummary()`; `BlogMetadata.P_TITLE` |
| Exception | `<ThrowingType>Exception` in the layer's `exception/` package, extending the layer base; a specific reason extends the general exception it refines (phase 1) | `PostServiceException extends ServiceException`; `EmailTakenException extends ValidationException` |
| Exception constructors | The five standard `Exception` constructors, nothing else | any file in `*/exception/` |
| Static helper class | `<Concern>Util` | `ValidationUtil` |
| Servlet filter or listener | `<Concern>Filter` / `<Concern>Listener` in `filter` / `listener`; declared in `web.xml` under the lowerCamel class name (filters) | `EncodingFilter` → `encodingFilter`, `PersistenceListener` |
| Test class | `<ClassUnderTest>Test` (unit) or `<ClassUnderTest>IT` (integration, on MySQL, phase 3) in the package of the class under test, package-private; methods `test<Behaviour>`; fakes `Fake<Interface>` | `ConnectionPoolImplTest`, `PostServiceImplIT`, `FakeConnectionFactory`, `FakePostRepository` |
| Wiring (phase 3) | No singletons: a public constructor taking the dependencies as interfaces; the object is created once in `CompositionRoot` | `new PostServiceImpl(postRepository, …, transactions)` |
| Dependency field | `private final <Interface> <interfaceInLowerCamel>;`, assigned from a constructor parameter of the same name | `private final PostRepository postRepository;` |
| Several writes in one transaction (phase 3) | `this.transactions.inTransaction(() -> …)` with a `Transactions` field named `transactions` | `UserServiceImpl.register` |
| Logger (develop) | `private static final Logger LOGGER = LogManager.getLogger(<Class>.class);` | `Controller.java:22` |
| Service CRUD | `save`, `update`, `delete(long <noun>Id)`, `get(long <noun>Id)`, `getAll()` | `CategoryService.java:11-21` |
| Service finder | `getBy<Key>` returning `Optional` for one result, `get<Filter><Result>` for a list (develop) | `getBySlug`, `getUserPost` |
| Repository CRUD | Inherited: `add`, `update`, `find`, `remove`, `removeById`, `getAll` | `BaseRepository.java:11-21` |
| Repository finder | `getBy<Column>`, returning `Optional` for one result or `List` for several (develop) | `getBySlug`, `getByPostId` |
| Entity/DTO converter | `private <Target> convertTo<Target>(<Source>)` | `convertToPostEntity` |
| Input check | `ValidationUtil.is<Condition>(value)`, returns `void`, throws `ValidationException` | `isValidLogin` |
| Bean property | `private` field + `getX`/`setX`; boolean field `x` with `isX()` | `published` / `isPublished()` |
| Constant | `private static final UPPER_SNAKE` | `HASHING_ROUNDS` |
| Request-parameter constant | A constant in the `Action` interface (develop), `UPPER_SNAKE`; no clear rule for the name (section 3.6) | `USER_LOGIN = "userLogin"` |
| Generic type parameter | `T` for the entity or value type, `U` for the owning bean | `Field<U, T>` |
| `action` value in a JSP | lowerCamel form of the action class stem | `postDetail` |
| Request parameter | lowerCamel; prefix with the owner noun when the bare word is ambiguous | `postSlug`, `userLogin` |
| Request attribute | lowerCamel noun of the DTO; plural for lists | `post`, `posts`, `user` |
| Error-flag request attribute | `<action>_failure`, with a message key in `failure_message` (phase 1) | `login_failure`, `"blog.loginfailed"` |
| Session attribute | One lowercase word | `account`, `csrf`, `target`, `lang` (phase 4 replaced `login` with `account`; cloud phase B dropped `latest`) |
| Access rule (phase 4) | Registered with the action in `CompositionRoot`: `register(actions, "<key>", get\|post\|getAndPost(ANYONE\|MEMBER\|WRITER\|ADMIN), action)` | `register(actions, "sendpost", post(WRITER), …)` |
| Id request parameter (phase 4) | `<owner>Id`, a constant `<OWNER>_ID` in `Action`, read with `Action.idParameter` | `postId` / `POST_ID`, `commentId` / `COMMENT_ID` |
| Page view | `/WEB-INF/pages/<actionValue>.jsp` | `pages/userProfile.jsp` |
| Fragment | `/WEB-INF/fragment/<component>.jspf`, lowerCamel | `fragment/userDetail.jspf` |
| Tag file | `/WEB-INF/tags/<directory>/<name>.tag`, used as `<directory:name>`: `template` for layouts, `format` for printing a value for the reader (phase 4); attributes lowerCamel | `base.tag`, `htmlTitle`; `format:date value=…` |
| EL function | Declared in `tld/blog.tld` under the Java method's name, prefix `blog` | `blog:paragraphs` → `TextFormat.paragraphs` |
| Stylesheet | `css/<page>.css`, one lowercase word | `css/main.css` |
| CSS class | kebab-case, `<block>-<part>[-<subpart>]`; link classes end in `-link`; selectors element-qualified; no ids | `post-content-title`, `a.nav-link` |
| Message key | `blog.<lowercaseword>`, added to both bundles; a key derived from data is `blog.<group>.<value>` (phase 4); an accessible name of a repeated control is `blog.a11y.<verb><object>` (phase 7 part 2) | `blog.comments`, `blog.role.writer`, `blog.a11y.deletecomment` |
| `db.properties` key | lowerCamel, equal to the constructor parameter it feeds; a duration ends in its unit; overridable by `BLOG_DB_<UPPER_SNAKE>` (phase 2) | `maxConnections`, `borrowTimeoutMillis` → `BLOG_DB_BORROW_TIMEOUT_MILLIS` |
| Table | Singular snake_case; link table `<a>_<b>` | `post_comment`, `post_tag` |
| Column | `<tablePrefix>_<camelCaseName>`; prefix = initials of the table name | `p_publishedAt` |
| Primary key | `<prefix>_id` | `pc_id` |
| Foreign key | `<prefix>_<targetPrefix>_<targetColumn>` | `p_u_id` → `user.u_id` |
| Timestamp column | `<prefix>_<pastParticiple>At`, `DATETIME` | `p_createdAt` |
| Boolean column | `<prefix>_<adjective>`, `BOOLEAN` (the same `TINYINT(1)`), no `is` | `p_published` |
| Java property for a column | Drop the prefix; a foreign key becomes `<target>Id`; the metadata column name is the full column name | `p_c_id` → `categoryId` |
| Result of an action (phase 7) | `ActionResult.forward("/WEB-INF/pages/<page>.jsp")`, `ActionResult.redirect("/controller?action=<value>…")` (a path inside the application, never the context path), `ActionResult.home()`, `ActionResult.written()`; a reused result is a `static final ActionResult` named `VIEW` (a page) or `PAGE` (a redirect target) | `SettingsAction.PAGE` |

## 2. Java types and packages

### 2.1 Packages

- **Rule.** The root package is `by.bsuir.blog`, which is the Maven `groupId` plus `artifactId` (`pom.xml:3-4`). Below it there is one package per layer or concern, named with one lowercase word: `action`, `controller`, `dto`, `entities`, `filter`, `listener` (phase 2, ae07432), `mapper`, `metadata`, `repository`, `security` (phase 4: `SessionUser`, `Access`, `AccessRule`, `AccessControl`, `CsrfToken`; no `impl` split, as they are plain classes without interfaces), `service`.
- **Subpackages.** Only three names are used:

  | Subpackage | Holds | Present in |
  |---|---|---|
  | `impl` | Implementations | `action`, `mapper`, `metadata`, `repository`, `service`, `service/util` |
  | `exception` | That layer's exception classes | `action` (phase 1, fb0266c), `mapper`, `repository`, `service` |
  | `util` | Static helpers and small factories | `mapper`, `service` |

- **Phase 4 part 2:** a twelfth package, `view` (`TextFormat`, helpers for the views), and `security.PostVisibility`.
- **Phase 8 part 2:** `routing` (`Route`, `Routes`: the readable URL scheme), a plain package without `impl`, like `security` and `view`; the router servlet `Router` and its request wrapper `RoutedRequest` sit in `controller` next to `Controller`.
- **Consistency.** Every package declaration matches its directory (checked for all 148 files). There are no annotation types; since phase 4 there are two enums, `security.Access` and `AccessControl.Verdict` (constants in UPPER_SNAKE).
- **Deviation.** 9 of the 10 layer packages have singular names. `entities` is plural, while its sibling is `dto`.

### 2.2 Interfaces and implementations

- **Rule.** An interface that has one implementation lives in the package root. Its implementation is named `<Interface>Impl` and lives in the sibling `impl/` package.
  - Examples: `PostService` / `service/impl/PostServiceImpl`, `TagRepository` / `repository/impl/TagRepositoryImpl`, `CriteriaBuilder` / `mapper/impl/CriteriaBuilderImpl`, and phase 2's `ConnectionFactory` / `mapper/impl/ConnectionFactoryImpl` (503a917).
  - Count: 29 top-level `*Impl` classes (`action/impl` 1, `mapper/impl` 14, `repository/impl` 7, `service/impl` 6, `service/util/impl` 1). Two more are nested: `QueryImpl` and `TypedQueryImpl` (`QueryExecutorImpl.java:189,201`). The pool's nested holder class is named after what it holds, `PooledConnection` (`ConnectionPoolImpl.java:332`).
- **Interfaces with many implementations** get role-based names, and their implementations do not use `Impl`:

  | Interface | Implementations named | Count |
  |---|---|---|
  | `Action` | `<Name>Action` | 13 |
  | `mapper.Table` | phase 7: one private class, `TableBuilder.BuiltTable` (before: `<PersistedClass>Metadata`, 7 + 6 projections) | 1 |
  | `mapper.Field` | `DefaultField` | 1 |
  | `mapper.Metadata` | `BlogMetadata` (application name prefix) | 1 |
  | `BaseRepository` | `AbstractBaseRepository`, plus the 7 repository interfaces that extend it | 1 + 7 |

- **No prefixes.** No interface uses an `I` prefix. Super-interfaces use `Base`: `BaseRepository`, `BaseQuery`.
- **Abstract classes** take the `Abstract` prefix: `AbstractBaseRepository`, `AbstractCommonQuery`, `AbstractQueryImpl`, `AbstractRoot`.
- **Deviations.**
  - `mapper/AbstractQuery.java:3` is an *interface* with the `Abstract` prefix.
  - `StatementPatternComparator.java:7` is an abstract class without the prefix. A second, nested class of the same name exists at `AbstractRoot.java:45`, and the four criteria classes use the nested one.
  - Two implementation classes sit outside `impl/`: `BlogMetadata` (`metadata/BlogMetadata.java:23`, implements `mapper.Metadata`) and `AbstractBaseRepository` (`repository/AbstractBaseRepository.java:19`).
  - The `Table` implementations in `metadata/impl` implemented an interface from a different package (`mapper`), so "interface in the package root" did not hold for them; since phase 7 the one implementation is nested in `metadata.TableBuilder`, which also sits outside `impl/`, and `metadata/impl` is gone.

### 2.3 Classes per layer

| Layer | Pattern | Examples | Count | Deviations |
|---|---|---|---|---|
| Controller | `Controller` (the one servlet) | `Controller.java:19` | 1 | — |
| Filter | `<Concern>Filter` | `EncodingFilter.java:19` (phase 1, 75a8826), `LocaleFilter.java:18`; develop's empty `AuthenticationFilter` was deleted in phase 4 (26bfc0b) | 2 | — |
| Listener | `<Concern>Listener` | `PersistenceListener.java:34` (phase 2, ae07432) | 1 | — |
| Actions | `<Stem>Action`; the stem is either noun-first (`PostDetail`, `UserProfile`, `RelatedPost`) or verb-first (`WritePost`, `SendPost`, `SendComment`, `Login`, `Logout`, `SignUp`) | `PostDetailAction`, `WritePostAction` | 13 + `ActionFactory`/`ActionFactoryImpl` | `DefaultAction` is the fallback for an empty value and also answers the alias `latestpost` (section 4.1). Main's unregistered `JoinAction` is gone; develop has `LogoutAction` in its place. Develop's `SignInAction` was renamed `SignUpAction` in 7cd9bab. |
| Services | `<Noun>Service` / `<Noun>ServiceImpl` | `UserService`, `UserServiceImpl` | 6 | — |
| Repositories | `<Noun>Repository` / `<Noun>RepositoryImpl` | `TagRepository`, `TagRepositoryImpl` | 7, plus `BaseRepository`, `AbstractBaseRepository` | — |
| Metadata | Phase 7: `BlogMetadata` and `TableBuilder`; each table is a private method of `BlogMetadata` named after the table (`user()`, `postComment()`) or the projection (`postRow()`, `tagCount()`). Until phase 7, `<PersistedClass>Metadata` classes (`PostEntityMetadata`, `CategoryMetadata`) | `TableBuilder` | 2 | — |
| Entities | `<Noun>Entity` in `entities` | `PostEntity`, `UserEntity`, `PostCommentEntity` | 3 | — |
| DTOs | Plain domain noun in `dto` | `Post`, `User`, `PostComment`, `Category`, `Tag`, `UserInfo`, `UserRole` | 7 | — |
| Utilities | `<Concern>Util` | `ValidationUtil`, `AuthenticationUtil` (+ `AuthenticationUtilImpl`) | 2 | `QueryUtils.java:5` is plural. `ConnectionPoolFactory.java:31` sits in `mapper/util` but is named as a factory. |
| Mapper | Types are named after the JPA / JDBC concept they imitate (section 2.4) | `EntityManager`, `CriteriaSelect`, `TypedQuery`, `ConnectionFactory` | 24 in `mapper`, 17 in `mapper/impl` | — |

**Domain nouns.** The seven nouns are `Post`, `User`, `PostComment`, `Category`, `Tag`, `UserInfo` and `UserRole`. Service, repository and exception names use the bare noun (`PostRepository`, not `PostEntityRepository`), even when the persisted type is the entity (`PostRepository extends BaseRepository<PostEntity>`, `PostRepository.java:9-10`). Only the old metadata classes included `Entity`; since phase 7 no type name does outside `entities`.

**Coverage per noun.**

| Noun | Entity | DTO | Metadata | Repository | Service |
|---|---|---|---|---|---|
| Post | yes | yes | yes | yes | yes |
| User | yes | yes | yes | yes | yes |
| PostComment | yes | yes | yes | yes | yes |
| Category | — | yes | yes | yes | yes |
| Tag | — | yes | yes | yes | yes |
| UserInfo | — | yes | yes | yes | yes |
| UserRole | — | yes | yes | yes | — |

### 2.4 Mapper type names

The `mapper` package reuses JPA names (`EntityManager`, `EntityManagerFactory`, `CriteriaBuilder`, `Query`, `TypedQuery`, `Root`, `Predicate`, `createQuery`, `getSingleResult`, `getResultList`). It also reuses JDK names (`Field`, `Constructor`, `Statement`, `Entry`).

- **Criteria types** are `Criteria<SqlVerb>`: `CriteriaSelect`, `CriteriaInsert`, `CriteriaUpdate`, `CriteriaDelete`.
- **Per-statement helpers** are nested `private static class <Verb>Root`: `SelectRoot`, `InsertRoot`, `UpdateRoot`, `DeleteRoot` (`CriteriaSelectImpl.java:31`, `CriteriaInsertImpl.java:31`, `CriteriaUpdateImpl.java:33`, `CriteriaDeleteImpl.java:30`).
- **SQL keyword constants** are in the nested class `SQLStatement` (`AbstractCommonQuery.java:40`). This is the only acronym in a type name, and it is written in capitals.
- **Name clash.** `mapper.Statement` clashes with `java.sql.Statement`, so `QueryExecutorImpl.java:92` has to write `java.sql.Statement.RETURN_GENERATED_KEYS` in full.

### 2.5 Exceptions

- **Rule.** An exception is named `<ThrowingType>Exception` after the interface or class that throws it, and lives in that layer's `exception/` package.
  - Examples: `PostServiceException`, `UserRepositoryException`, `CriteriaSelectException`, `QueryExecutorException`, `ConnectionPoolFactoryException`.
  - Each layer has a base named after the layer: `ActionException` (phase 1, fb0266c), `ServiceException`, `RepositoryException`, `MapperException`.
- **Template.** All 34 exception classes (action 1, service 11, repository 7, mapper 15) declare exactly the five standard constructors: `()`, `(String message)`, `(Throwable cause)`, `(String message, Throwable cause)`, `(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace)`. None declares a `serialVersionUID`, and none lives outside an `exception/` package. The three added in phase 1 also carry a short Javadoc saying when they are thrown.
- **Hierarchy.**

  | Package | Superclass | Classes |
  |---|---|---|
  | `service/exception` | `ServiceException` | `CategoryServiceException`, `PostCommentServiceException`, `PostServiceException`, `TagServiceException`, `UserInfoServiceException`, `UserServiceException` (6 of 6 services) |
  | `service/exception` | `Exception` | `ServiceException`, `ValidationException`, `AuthenticationException` |
  | `service/exception` | `ValidationException` | `EmailTakenException`, `LoginTakenException` (phase 1, f291ff4) |
  | `service/exception` | `UserServiceException` | `UserHasContentException` (phase 3, ef513b4) |
  | `action/exception` | `Exception` | `ActionException` (phase 1, fb0266c) |
  | `repository/exception` | `RepositoryException` | `CategoryRepositoryException` (develop), `PostCommentRepositoryException`, `PostRepositoryException`, `TagRepositoryException`, `UserRepositoryException`, `UserRoleRepositoryException`; `DuplicateKeyException` (phase 3, 61abac1) |
  | `mapper/exception` | `MapperException` | `InvalidQueryException` (phase 3, 601ca5d) |
  | `repository/exception` | `Exception` | `RepositoryException` |
  | `mapper/exception` | `CriteriaException` | `CriteriaDeleteException`, `CriteriaInsertException`, `CriteriaSelectException`, `CriteriaUpdateException` |
  | `mapper/exception` | `QueryException` | `TypedQueryException` |
  | `mapper/exception` | `RuntimeException` | `CriteriaBuilderException`, `NoSuchColumnException` |
  | `mapper/exception` | `Exception` | `MapperException`, `CriteriaException`, `QueryException`, `ConnectionPoolException`, `ConnectionPoolFactoryException`, `EntityManagerException`, `PredicateException`, `QueryExecutorException` |

- **Per-repository exceptions** exist for exactly the 6 repositories that declare their own methods. On develop `CategoryRepository` gained `getBySlug` and `CategoryRepositoryException`. `UserInfoRepository` adds no methods and has no exception class; inherited methods throw `RepositoryException` (`BaseRepository.java:11-21`).
- **Deviations from "named after the thrower".**
  - `ValidationException` and `AuthenticationException` are named after a concern, not a type, and `EmailTakenException`, `LoginTakenException` (f291ff4), `DuplicateKeyException`, `UserHasContentException` and `InvalidQueryException` (phase 3) after the condition they report. This is now the pattern for an exception that refines a layer's exception with a reason a caller handles differently.
  - `NoSuchColumnException` follows the JDK `NoSuch…` style.
  - `MapperException` is named as the mapper base, but only `InvalidQueryException` (phase 3) extends it; otherwise it is used to wrap the others.
  - `AuthenticationException`, `EntityManagerException` and `TypedQueryException` are declared but never referenced.

## 3. Java members

### 3.1 Wiring and factory methods

- **Rule (phase 3).** Actions, services and repositories are plain classes with a public constructor that takes their dependencies as interfaces. `CompositionRoot.buildActionFactory(pool)` (78cb56f, d645846, 76f6270) is the one place that calls those constructors, each once, bottom-up: entity-manager factory, `Transactions`, `BlogMetadata`, repositories, services, actions, `ActionFactoryImpl`. A class that needs another object takes it as a constructor parameter; it never looks one up.
- **History.** Until phase 3 every action, service and repository and `ActionFactoryImpl` (27 classes) was a singleton with a `private static <Interface> instance`, a `public static <Interface> getInstance()` and a private constructor. All 27 accessors are gone.
- **What is left of static factories.**
  - The mapper's `newInstance` methods, which returned a cached instance and ignored later arguments (`CriteriaBuilderImpl.newInstance()`, `QueryExecutorImpl.newInstance(pool)`, `EntityManagerFactoryImpl.newInstance(pool)`), were removed in phase 7; objects are made with `new`. `BlogMetadata` is created with `new`. `Constructor.newInstance()` (`Constructor.java:5`) does create a new object.
  - `AuthenticationUtilImpl` is created with `new` in `CompositionRoot`.
  - `EncodingFilter` and `PersistenceListener` are created by the container, `ConnectionPoolImpl` and `ConnectionFactoryImpl` by `ConnectionPoolFactory`.
- **Composition-root names.** The class is `CompositionRoot` in the root package, with one public static method `build<Result>` (`buildActionFactory`); local variables are the lowerCamel interface name (`postService`, `tagRepository`, `transactions`, `entityManagerFactory`).
- **Other static factories.**
  - Criteria objects come from `criteria(Table)` (`CriteriaSelectImpl.java:24`, `CriteriaDeleteImpl.java:23`, `CriteriaUpdateImpl.java:26`). The fourth is `getCriteria(Table)` (`CriteriaInsertImpl.java:20`).
  - `PredicateImpl.getPredicate(...)` (`PredicateImpl.java:17`).
  - Initialisation methods are named `init…`: `ConnectionPoolFactory.init(fileName)` (`ConnectionPoolFactory.java:49`). `AbstractBaseRepository.initRepository(pool)` was removed in phase 3 (76f6270); repositories receive the `EntityManager` and `Metadata` through their constructors.
  - Transactions (phase 3): the mapper's `TransactionManager.inTransaction(Work<T, E>)` and the repository package's `Transactions.inTransaction(Transactions.Work<T, E>)`; the callback type is `Work` with the method `execute()`, and the callback is called "the work" in Javadoc. `TransactionManager.isActive()` says whether a transaction is bound to the thread.
  - `Action.notFound(response)` (`Action.java:31`, 845b994) is a static helper on the `Action` interface that sets status 404 and returns the not-found view; actions call it 14 times.
- **Instance factories** on mapper interfaces use JPA-style `create…` names: `createSelect`, `createInsert`, `createUpdate`, `createDelete` (`CriteriaBuilder.java:5-11`) and seven `createQuery` overloads (`EntityManager.java:12-26`).

### 3.2 CRUD verbs per layer

Each layer is consistent within itself, but the verbs differ between layers:

| Operation | Service (6 interfaces) | Repository (`BaseRepository`) | `EntityManager` |
|---|---|---|---|
| Insert | `save` (6 of 6), e.g. `PostService.java:28` | `add`, returns the generated `long` id (`BaseRepository.java:13`) | `add` (`EntityManager.java:28`) |
| Update | `update` (6 of 6) | `update` (`:17`) | `update` (`:30`) |
| Delete | `delete` (6 of 6) | `remove(T)` / `removeById(Object)` (`:19-21`) | `remove` (`:34`) |
| Read one by id | `get`, returning `Optional` on develop (`CategoryService.java:13`, `UserInfoService.java:11`) | `find(Object id)`, returns `Optional` (`:15`) | `find` (`:32`) |
| Read all | `getAll` (`PostService.java:12`, `CategoryService.java:11`, `TagService.java:11`) | `getAll` (`:11`) | — |

- **Return types.** Service `save` returns `void` in 5 services, including `UserService.save` (`UserService.java:25`), which returned `boolean` on develop and `void` since f291ff4. `UserInfoService.save` returns the new `long` id (`UserInfoService.java:13`).
- **Overloads (develop).** `TagService.save(String title)` returns `Optional<Tag>` next to `save(Tag)` (`TagService.java:17,19`). `PostCommentService` has `save(PostComment, long postId)` and `save(PostComment, String postSlug)` (`PostCommentService.java:16,18`). `TagRepository.add(String title)` overloads the inherited `add(T)` (`TagRepository.java:14`) and is unused.
- **Delete parameters.** Service `delete` takes `long <noun>Id` in 4 services (`postId`, `categoryId`, `tagId`, `commentId`), `long id` in `UserInfoService.java:17`, and a `User` object named `id` in `UserService.java:43`.
- **Id types.** Services take ids as `long`; repositories take them as `Object` (9 declarations, e.g. `BaseRepository.java:15,21`, `PostRepository.java:22,24`).
- **Link-table operations.** These are named `<verb>PostTag` on develop: `addPostTag` / `removePostTag` in the repository (`TagRepository.java:18,20`) and `addPostTag` in the service (`TagService.java:15`). `addPostTag` is the only service method that uses `add` instead of `save`.
- **Domain operations** use plain verbs: `authenticate` (`UserService.java:13`), `register` (`:37`; `registrate` until b4472f7), `changePassword` (`:39`). `register` returns the new `User` and reports a taken email or login by throwing `EmailTakenException` or `LoginTakenException` (f291ff4); on develop `registrate` returned an `Optional` that was empty in those cases.
- **Pool operations (phase 2)** keep the JDBC-pool vocabulary: `getConnection`, `free`, `discard` and `closeAll` (`ConnectionPool.java:14-25`), and `ConnectionFactory.connect()` (`ConnectionFactory.java:13`).

### 3.3 Finder names

*Develop renamed almost every finder. On main, service finders were verbless (`postBySlug`, `tagPost`) and three repository finders used `find…`; on develop every finder in both layers starts with `get`.*

**Repositories.** 17 custom finders:

| Pattern | Methods | Count |
|---|---|---|
| `getBy<Column>`, single result as `Optional<T>` | `getByTitle`, `getBySlug` (`PostRepository.java:12,14`), `getByTitle` (`TagRepository.java:16`), `getBySlug` (`CategoryRepository.java:11`), `getByEmail`, `getByLogin` (`UserRepository.java:11,13`), `getByRole` (`UserRoleRepository.java:11`) | 7 |
| `getBy<Column>[And<Column>]`, returns `List<T>` | `getByTag`, `getByUserId`, `getByCategorySlug` (`PostRepository.java:20,22,26`), `getByPostId` (`TagRepository.java:12`), `getByUserLogin`, `getByPostId`, `getByPostIdAndUserLogin` (`PostCommentRepository.java:11-15`; since phase 7 part 2 `getByUserId` and `getByPostId`, which return `PostCommentRow`, and the single `getRow`) | 7 |
| `get<Qualifier>By<Column>`, returns `List<T>` | `getPublishedByUserId` (`PostRepository.java:24`) | 1 |
| `get<Qualifier><Entity>`, returns `List<T>` | `getLatestPost` (`PostRepository.java:16`) | 1 |
| `get<Entity>With<Relation>`, returns `List<T>` | `getPostWithUserComment` (`PostRepository.java:18`) | 1 |

- **Phase 5 part 1:** `PostRepository` lost `getLatestPost`, `getByTag`, `getByCategorySlug` and `getPublishedByUserId`. The post lists use `getPage(PostFilter, offset, limit)` (a `List<PostRow>`) and `count(PostFilter)` (a `long`): one finder and one count for every list, with the conditions in a value object named after what it filters (`repository.PostFilter`, built by `published(now)` or `any()` and refined by `with<Condition>` methods: `withOwner`, `withAuthor`, `withCategory`, `withTag`, `withText`). `TagRepository` gained `getByPostIds(Collection<Long>)`, a `getBy<Column>s` for several keys at once (a list of `PostTagRow`). Rows that span tables are `<Entity>Row` classes in `entities/` (`PostRow`, `PostTagRow`, `CountRow`) mapped by `<Row>Metadata` projections (`ProjectionTable`; since phase 7 tables built by `TableBuilder` without an id, defined in `BlogMetadata` as `postRow()`, `postTagRow()`, `countRow()`).
- **Phase 8 part 1:** `PostRepository.countByAuthor` and `PostService.getAuthorCounts` count per author (their row is the DTO `AuthorCounts`, `posts` and `comments`, named like `TagCount`); `PostCommentService.update(commentId, text)` is the CRUD verb of section 3.2. The view helpers are named after what they give: `view.PageMeta` (EL `blog:metaDescription`, `blog:canonicalUrl`, `blog:absoluteUrl`, `blog:postPath`, `blog:isoTime`, `blog:ogLocale`), `view.ShareLinks` (`blog:shareLinks`, items `ShareLinks.Link` with `nameKey` and `url`), `view.Avatar` (`blog:avatarInitials`, `blog:avatarColour`, British spelling as in the CSS comments); `service.util.ReadingTime` (`words`, `minutes`, `WORDS_PER_MINUTE`). New columns keep the prefixes: `p_wordCount`, `ui_bio`, `pc_updatedAt` (as `p_updatedAt`); properties `wordCount`, `bio`, `updatedAt`, and `Post.readingMinutes`. Request attribute `authorCounts` (`UserProfileAction.AUTHOR_COUNTS`); message keys `blog.readingtime.*`, `blog.share.*`, `blog.licence.*`, `blog.a11y.share`, `blog.a11y.editcomment`. CSS classes `avatar`, `avatar-0`…`avatar-7`, `user-stats`, `share-list`, `share-link`, `permalink`, `comment-edited`, `comment-manage-link`, `sidebar-year`, `footer-licence`, `licence-note`.
- **Phase 7 part 3:** new `PostFilter` conditions are `relatedTo(postId)` and `publishedBetween(from, before)`, named after what they ask rather than `with<Condition>`, and `pinnedFirst()` changes only the order. `PostCommentRepository.countByPostIds` and `PostRepository.getMonthCounts` / `CategoryRepository.getWithPostCounts` (after `TagRepository.getWithPostCounts`) are counting finders: `count…` for a count per key, `get…Counts` / `getWithPostCounts` for rows with a count. Their rows are `CommentCountRow` (in `entities/`, like `CountRow`) and the DTOs `CategoryCount` (a `Category` with `posts`) and `MonthCount` (`year`, `month`, `posts`), named after `TagCount`. `PostService.getFeed` (pinned first) sits beside `getLatestPost` (date order, for RSS), `getMonthPost` beside `getTagPost` and `getCategoryPost`, and `getRelated`, `getSidebar` and `setPinned` say what they return or do. The view helpers are `view.SidebarContent` (like `NavigationMenu`: it puts the sidebar into the request), `view.Plural`, `view.MonthName` and `view.AboutText`, each with the EL function named after what it gives (`blog:plural`, `blog:monthName`).
- **Dominant.** `get` (17 of 17). `find…` survives only as the inherited `BaseRepository.find(Object id)`.
- **Single results.** All 8 single-result repository methods, including the inherited `find`, return `Optional`.
- **Result size is not in the name.** `getBy<Column>` returns an `Optional` in 7 methods and a `List` in 7. No custom finder uses `All` any more, and no name uses a plural noun.

**Services.** 14 custom finders:

| Pattern | Methods | Count |
|---|---|---|
| `getBy<Key>`, single result as `Optional<T>` | `getBySlug` (`PostService.java:26`), `getByEmail`, `getByLogin` (`UserService.java:15,17`), `getByTitle` (`TagService.java:21`), `getBySlug` (`CategoryService.java:15`) | 5 |
| `get<Filter><Result>`, returns a list though the name is singular | `getLatestPost`, `getTagPost`, `getCategoryPost`, `getUserPost`, `getPublishedUserPost` (`PostService.java:14,16,18,22,24`), `getPostComment`, `getPostUserComment` (`PostCommentService.java:11,13`), `getPostTag` (`TagService.java:13`) | 8 |
| `getWith<Relation>`, returns a list | `getWithUserComment` (`PostService.java:20`) | 1 |

- **Dominant.** `get` (14 of 14).
- **The two forms split by result size.** All 5 `getBy<Key>` finders return an `Optional`, and all 9 others return lists.
- **Plurals.** Service and repository finder names never use a plural noun for list results.
- **Phase 5 part 1:** the five `PostService` list finders keep their names but take a page number (`int page`, from 1) and return `Optional<Page<Post>>` (empty: no such page). Search is a domain operation with a plain verb, `search(text, viewerId, page)`. `PostServiceImpl` gained `now()` (its clock in whole seconds), `isScheduled(...)` (a boolean query) and a private `page(filter, number)`; the list conversion is an overload `convertToPost(PostRow, tags, now)`.

### 3.4 Converters and validators

- **Converters** are private, in the service that owns the noun, and named `convertTo<TargetType>(<SourceType> source)`:
  - `convertToPost`, `convertToPostEntity` (`PostServiceImpl.java:218,243`);
  - `convertToUser`, `convertToUserEntity` (`UserServiceImpl.java:124,154`);
  - `convertToPostComment` (`PostCommentServiceImpl.java:72`).
  - Deviation: `convertPostCommentEntity` (`PostCommentServiceImpl.java:81`) has no `To`. That makes 5 of 6 that follow the pattern.
- **Validators** are `public static void is<Condition>(…) throws ValidationException` in `ValidationUtil`. There are 51 `ValidationUtil.isX(...)` call sites, 4 of them inside `ValidationUtil` itself. The `is` prefix marks a check that throws, not a boolean query, and the polarity is mixed:

  | Name states the condition that **passes** | Name states the condition that **fails** |
  |---|---|
  | `isPresented` (`ValidationUtil.java:16`, 18 call sites) | `isZeroOrLess` (`:21`, 12 call sites) |
  | `isValidEmail` (`:32`, 3 call sites) | `isZeroLength` (`:26`, 10 call sites) |
  | `isValidPassword` (`:40`, 3 call sites) | |
  | `isValidLogin` (`:48`, 5 call sites) | |

  `isPresented` means "is not null".
- **Boolean `is…` methods.** Elsewhere `is…` is an ordinary boolean query: in the bean getters `isPublished` and in `Field.isNull()` (`Field.java:11`) since develop, and in six helpers that phases 1 and 2 added: `isBlank` (`ValidationUtil.java:58`, private, b3d0db3), and in the pool and executor `isExpired`, `isValid` (`ConnectionPoolImpl.java:148,152`), `isBrokenAfter`, `isConnectionBroken` and `isStatementError` (`QueryExecutorImpl.java:128,140,152`). So the prefix means "throws if not" in the public `ValidationUtil` checks and "returns whether" everywhere else (section 8, M17).
- **Validation constants (phase 1).** The limits are `MAX_<FIELD>_LENGTH` and the pattern is named after what it matches: `MAX_EMAIL_LENGTH`, `MAX_LOGIN_LENGTH`, `EMAIL` (`ValidationUtil.java:10-14`, b3d0db3).

### 3.5 Getters, setters and booleans

- **Rule.** Every property of a DTO or entity is a `private` field with a `public` JavaBean getter and setter. The setter parameter has the same name as the field.
  - Count: 55 fields, 55 getters (53 `getX` and 2 `isX`), 55 setters across the 10 classes in `dto` and `entities`.
- **Boolean properties.** The field has no prefix and the getter is `isX`: `published` / `isPublished()` (`PostEntity.java:17,61`, `Post.java:16,65`). Both boolean properties follow this.
- **Deviations.**
  - `PostComment.setUserLogin(String login)` (`PostComment.java:46`) is the one setter whose parameter differs from the field.
  - Generated `toString()` labels differ from field names in three places: `isPublished=` (`PostEntity.java:112`; develop fixed the one in `Post.java`), `stamp=` for `publishedAt` (`PostComment.java:52`) and `joinDate=` for `registeredAt` (`UserInfo.java:48`).
  - On develop `Post.tags` is a `List<String>` of tag titles (`Post.java:25`), while the property name stays `tags`.
  - Outside the beans, boolean names sometimes take `is`: field `isNull` and constructor parameter `isDefault` (`DefaultField.java:13,18`). Others do not: `waitIfBusy`, `closed` and the local `valid` (`ConnectionPoolImpl.java:46,57,133`), the local `broken` (`QueryExecutorImpl.java:74,91`) and `asc` (`CriteriaSelect.java:12`). (Develop's local `isClosed` and field `connectionPending` went with the pool rewrite in fa53cb2 and 8c43147.)
- **Mapper accessors** are bare nouns without `get`. There are 18 no-argument accessors of this kind, for example `name()`, `id()`, `columns()`, `constructor()` (`Table.java:6-16`), `statement()` (`BaseQuery.java:4`), `criteriaBuilder()` (`EntityManager.java:10`), `entityManager()` (`EntityManagerFactory.java:4`), `fClass()` (`Field.java:9`) and `generatedKey()` (`Query.java:5`).
  - Exceptions: the methods that copy JDBC/JPA names keep `get` (`getConnection`, `ConnectionPool.java:14`; `getSingleResult`, `getResultList`, `TypedQuery.java:8,10`).
  - `Table` has both `get(String field)` (returns the `Field`) and `getColumn(String column)` (validates and returns the name) (`Table.java:8,10`).
- **Other method-name details.**
  - Private overload helpers carry a `0` suffix: `createQuery0`, `createTypedQuery0` (`EntityManagerImpl.java:74,89`).
  - Root helpers are named after the SQL clause they add: `select`, `from`, `where`, `orderBy`, `descOrderBy`, `deleteFrom`, `insert`, `values`, `set`, `update` (e.g. `CriteriaSelectImpl.java:47-71`).
  - `Action.execute(request, response)` and `ActionFactory.getAction(request)` (`Action.java:25`, `ActionFactory.java:10`). Since 04bddb2 `getAction` returns `Optional<Action>`, empty for an unknown name.
  - Phase 2's pool and executor name private helpers with verb phrases: `takeIdleOrReserveSlot`, `releaseSlot`, `closeQuietly` (`ConnectionPoolImpl.java:166,224,342`), `borrow`, `handBack` (`QueryExecutorImpl.java:112,120`).

### 3.6 Fields and constants

**Dependency fields.**
- **Rule.** `private final <Interface> <interfaceInLowerCamel>;`, assigned in the constructor from a parameter of the same name (phase 3; until then from `<Impl>.getInstance()`). A `Transactions` field is named `transactions`.
  - Examples: `postService` (`DefaultAction.java:31`), `userRoleRepository` (`UserServiceImpl.java:55`), `postCommentService` (`PostServiceImpl.java:50`).
  - Count: all 31 dependency fields in actions and services follow this (845b994 gave `RelatedPostAction` `categoryService` and `tagService`), and so do `criteriaBuilder` and `queryExecutor` in `EntityManagerImpl.java:24-25` and `connectionFactory` in `ConnectionPoolImpl.java:44`.
- **Deviations.**
  - `factory` for `ActionFactory` (`Controller.java:24`).
  - `pool` for `ConnectionPool` (`EntityManagerFactoryImpl.java:13`, `QueryExecutorImpl.java:53`, and the non-final field of `PersistenceListener.java:44`).
  - Mapper value classes use abbreviations: `exp`, `obj` (`EntryImpl.java:12-13`), `st`, `vals` (`StatementImpl.java:10-11`), `clazz` (`DefaultField.java:12`).

**Constants.**
- **Modifier order.** 60 lines declare `static final` (9 of them `LOGGER` fields, and one the nested class `ConnectionPoolImpl.PooledConnection`) and 8 declare `final static`. The 8 are `ActionFactoryImpl.java:16-17` and the `table` constant in 6 of the 7 metadata classes (e.g. `CategoryMetadata.java:16`); `PostCommentEntityMetadata.java:17` uses `static final`. Dominant: `static final`. Everything added in phases 1 and 2 uses `static final`.
- **Case.** Constants outside the metadata package are UPPER_SNAKE:
  - `RANDOM`, `HASHING_ROUNDS` (`AuthenticationUtilImpl.java:18-19`);
  - the 10 SQL keyword constants (`AbstractCommonQuery.java:42-51`), each named after the keyword it holds (`DELETE_FROM = "DELETE FROM "`);
  - `ACTION`, `DEFAULT_ACTION` (`ActionFactoryImpl.java:16-17`);
  - the 9 `LOGGER` fields (e.g. `Controller.java:22`). Develop had 13, in 12 actions and `UserServiceImpl`; fb0266c removed them from the 11 actions that now throw `ActionException` (only `WritePostAction` keeps one), and phases 1 and 2 added them to `Controller`, `LocaleFilter`, `AuthenticationUtilImpl`, `PersistenceListener`, `ConnectionPoolFactory`, `ConnectionPoolImpl` and `QueryExecutorImpl`;
  - the 14 request-parameter constants in the `Action` interface (`Action.java:10-23`);
  - phase 1: `MAX_EMAIL_LENGTH`, `MAX_LOGIN_LENGTH`, `EMAIL` (`ValidationUtil.java:10-14`) and `ENCODING` (`EncodingFilter.java:22`);
  - phase 2: `DB_PROPERTIES`, `MYSQL_CLEANUP_THREAD` (`PersistenceListener.java:39,42`), `STATEMENT_ERROR_CLASSES` (`QueryExecutorImpl.java:49`), and `ENVIRONMENT_PREFIX`, `KEYS` and six `DEFAULT_<SETTING>` defaults such as `DEFAULT_BORROW_TIMEOUT_MILLIS` (`ConnectionPoolFactory.java:35-47`). `ENVIRONMENT_PREFIX` and `KEYS` are package-private so that `ConnectionPoolFactoryTest` can use them; every other constant outside interfaces is `private`.
- **Metadata constants were lowerCamel.** Until phase 7, 29 `static final` fields in `metadata` used lowerCamel (`table`, `idField`, `fields`, `col` in each `*Metadata` class). Since phase 7 the package has only UPPER_SNAKE column constants named after the column (`BlogMetadata.U_LOGIN = "u_login"`).
- **Every UPPER_SNAKE constant is final on develop.** Main had 10 `static` but non-final parameter fields spread over the actions. Develop moved all request-parameter names into the `Action` interface (`Action.java:10-23`), where fields are implicitly `public static final`.
  - **Recommendation:** declare other new constants `private static final`, as the rest of the code does.
- **Request-parameter constants.** All 14 (17 since phase 5 part 1) are in `Action` and visible to every action. Their names follow no single rule:

  | Name | Value | Name matches value? |
  |---|---|---|
  | `USER_LOGIN` | `userLogin` | yes |
  | `EMAIL_PARAM`, `LOGIN_PARAM` | `email`, `login` | yes, plus a `_PARAM` suffix |
  | `PASSWD_PARAM`, `SLUG_PARAM` | `password`, `postSlug` | no |
  | `CATEGORY_SLUG`, `TAG_TITLE` | `category`, `tag` | no: named after what the value means |
  | `POST_TITLE`, `POST_BODY`, `POST_CATEGORY`, `POST_TYPE`, `POST_TAG`, `COMMENT_CONTENT` | `title`, `content`, `category`, `type`, `tag`, `comment-content` | no: `<FORM>_<FIELD>`, naming the form the field belongs to |
  | `TARGET_PARAM` (phase 4) | `target` | yes, plus a `_PARAM` suffix |
  | `PAGE_PARAM`, `SEARCH_TEXT`, `POST_PUBLISHED_AT` (phase 5) | `page`, `q`, `publishedAt` | the first with a suffix, the others named after the meaning and after `<FORM>_<FIELD>`; the field matches the `Post` property |

  - The `_PARAM` suffix appears in 4 constants; 10 have no suffix. Dominant: no suffix.
  - Two pairs share a value: `CATEGORY_SLUG` and `POST_CATEGORY` are both `"category"`, and `TAG_TITLE` and `POST_TAG` are both `"tag"` (`Action.java:14-15,19,21`).
  - `POST_SLUG = "slug"` and `SLUG_PARAM = "postSlug"` read as if swapped. Resolved in 0713d85: `POST_SLUG`, unused since the editor lost its slug field, is gone.
  - `USER_LOGIN` and `LOGIN_PARAM` are easy to confuse: on develop `SignInAction` used `USER_LOGIN` where the session key and the form field are `login`, which broke sign-up (`doc/review.md` B8). Fixed in 033e0f1: `SignUpAction.java:44,54` use `LOGIN_PARAM`.
  - **Recommendation:** name a parameter constant after its value (`USER_LOGIN = "userLogin"`, the one entry that does), so that two constants can never hold the same value.
- **Literals.** Request attribute names and view paths are always string literals, never constants (section 4). Session attribute names are literals in `LocaleFilter`. In the actions, the `login` session attribute is always read and written through `LOGIN_PARAM` (e.g. `LoginAction.java:74`, `LogoutAction.java:31`, `UserHomeAction.java:41`). The one exception on develop, `SignInAction`'s check of `USER_LOGIN`, was fixed in 033e0f1.

### 3.7 Parameters and local variables

- **Servlet API names.** In actions and the controller the parameters are `request` and `response`: all 15 signatures (`Action.execute`, its 13 implementations, and `Controller.service`). `LocaleFilter` uses `req` and `resp` for the untyped `ServletRequest`/`ServletResponse` and keeps `request`/`response` for the cast values (`LocaleFilter.java:23-26`). Phase 1's `EncodingFilter` names the untyped parameters `request` and `response`, as it never casts them (`EncodingFilter.java:25`). Develop's `AuthenticationFilter` keeps the IDE's generated names `arg0`, `arg1`, `arg2` (`AuthenticationFilter.java:19`). `PersistenceListener` uses the conventional `sce` for the `ServletContextEvent` (`PersistenceListener.java:47,59`).
- **Actions and services use full words** named after the type or the request parameter: `post`, `posts`, `user`, `entity`, `comment`, `comments`, `userInfo`, `postSlug`, `userLogin`.
  - A local that holds an entity is `entity` in all three services that convert (e.g. `PostServiceImpl.java:163`, `UserServiceImpl.java:71`, where it is an `Optional<UserEntity>` since 4868ab0).
  - A loop variable over `PostEntity` is `p` (7 of 7, e.g. `PostServiceImpl.java:67`).
  - On develop, actions name an `Optional` local after its content (`user`, `post`, e.g. `UserProfileAction.java:43`).
- **Plain-text passwords are `passwd`.** All 13 parameter and local declarations use `passwd` or `newPasswd` (e.g. `UserService.java:13,37`, `AuthenticationUtil.java:6`, `LoginAction.java:54`). `Password` is spelled out only in method names (`isValidPassword`, `createNewPassword`, `changePassword`), in the hash field `hashPassword`, and in the DB credential `password` (`ConnectionFactoryImpl.java:19`, `ConnectionPoolFactory.java:55`).
- **Repository and mapper code uses short names.**
  - `cb` for `CriteriaBuilder` (9 of 9) and `cs` for `CriteriaSelect` (10 of 10). Also `cu`, `cd`, `ci` (`EntityManagerImpl.java:39,46,64`).
  - `st` for `Statement`, `ps` for `PreparedStatement`, `con` for `Connection` (`QueryExecutorImpl.java:72-75`). The pool itself, rewritten in phase 2, uses full words: `connection`, `pooled`, `deadline` (`ConnectionPoolImpl.java`).
  - `b` for a `StringBuilder` (`AbstractCommonQuery.java:17`, `CriteriaUpdateImpl.java:81`), `e` for an `Entry`, and `c` for a column in lambdas (3 of 3).
  - Develop's `in`, `ma`, `w` for parsed pool settings are gone: since fa53cb2 `ConnectionPoolFactory` names each local after its setting (`initialConnections`, `maxConnections`, `ConnectionPoolFactory.java:57-64`), except `wait` for the parsed `waitIfBusy` (`:60`).
- **Catch variables** are `e` (123 of 123). The two `ignored` variables of develop's `QueryExecutorImpl` went with its rewrite in d30d998.
- **Generic-typed parameters** are named after the type parameter: `T t` (`BaseRepository.java:13,17,19`, `ValidationUtil.java:16`) and `U u` (`Field.java:5-7`, `Getter.java:6`, `Setter.java:6`).
- **`Class` parameters** are `clazz` in 3 places (`Metadata.java:5`, `BlogMetadata.java:49`, `DefaultField.java:17`; since phase 7 two, `DefaultField` being gone, and `TableBuilder` names its `Class` parameter `type`) and `entityClass` in 1 (`AbstractBaseRepository.java:38`).
- **Deviations.**
  - The local `actParametr` (`ActionFactoryImpl.java:59`) is a misspelling.
  - Single-result locals in repositories are `obj` (`UserRepositoryImpl.java:39,55`); the other repositories return the result directly. (Main also had `entity` in `PostRepositoryImpl`.)
  - Develop's service and action code prefixes some `Optional` locals with a type letter: `eOptional` (`PostServiceImpl.java:160`), `cOptional` (`SendPostAction.java:77`), `oTag` (`TagServiceImpl.java:96`).
  - `tag` holds a collection in two places: a `String[]` (`SendPostAction.java:84`) and a `List<String>` (`PostServiceImpl.java:234`); `TagService.addPostTag`'s parameter `tag` is a `List<String>` too (`TagServiceImpl.java:89`).
  - The bound-values list is `val` (`PostCommentRepositoryImpl.java:67`) or `vals` (`TagRepositoryImpl.java:72,82`, `CriteriaInsertImpl.java:77`, `CriteriaUpdateImpl.java:79`).
  - `categoryTitle` holds a category **slug** along the whole call chain: `RelatedPostAction.java:49`, `PostService.java:18`, then `getByCategorySlug(categoryTitle)` at `PostServiceImpl.java:293`.
  - `locale` holds the value of the `language` parameter (`LocaleFilter.java:36`).
  - Interface and implementation parameter names differ in five places:
    - `UserService.java:43` `id` vs `UserServiceImpl.java:212` `user`;
    - `PostCommentService.java:16,18,20` `postComment` vs `PostCommentServiceImpl.java:90,100,126` `comment`;
    - `TagService.java:15` `list` vs `TagServiceImpl.java:89` `tag` (develop);
    - `EntityManager.java:12-18` `q` vs `EntityManagerImpl.java:70,85,100` `cs`/`cu`/`cd`;
    - `CriteriaSelect.java:10` `expression` vs `CriteriaSelectImpl.java:88` `expr`.

### 3.8 Generics

- **Rule.** Type parameters are single capital letters. `T` is the entity, result or value type (`BaseRepository<T extends Serializable>`, `CriteriaSelect<T>`, `TypedQuery<T>`, `Constructor<T>`). `U` is the bean that owns a property (`Field<U,T>`, `Getter<U, T>`, `Setter<U, T>`, `DefaultField<U, T>`).
- **Consistency.** No other letters appear in any of the 11 generic types or 17 generic methods. Generic methods use `<T>` (e.g. `EntityManager.java:18,24,26,32`).

## 4. Web tier

### 4.1 `action` values and action classes

- **Registration rule.** `ActionFactoryImpl` lower-cases the `action` parameter (with `Locale.ROOT` since 04bddb2) and looks it up in a map (`ActionFactoryImpl.java:58-63`). The key is the class name without `Action`, lower-cased: `"postdetail"` → `PostDetailAction`, `"userhome"` → `UserHomeAction` (`ActionFactoryImpl.java:34-50`). All 12 named actions follow this; `DefaultAction` is registered under `""` and, on develop, under the alias `"latestpost"` (`:37`). A value with no entry answers 404 (04bddb2).
- **Value rule.** JSPs write the value in lowerCamel form of the class stem: `postDetail`, `userProfile`, `relatedPost`, `writePost`.

| JSP value | Key | Class | Rule (phase 4) | View |
|---|---|---|---|---|
| *(none)* (`index.jsp` → `controller`) | `""` | `DefaultAction` | anyone, GET | `main.jsp` |
| `latestPost` | `latestpost` | `DefaultAction` | anyone, GET | `main.jsp` |
| `postDetail` | `postdetail` | `PostDetailAction` | anyone, GET | `postDetail.jsp` |
| `relatedPost` | `relatedpost` | `RelatedPostAction` | anyone, GET | `main.jsp` |
| `userProfile` | `userprofile` | `UserProfileAction` | anyone, GET | `userProfile.jsp` |
| `userPost` | `userpost` | `UserPostAction` | anyone, GET | `userPost.jsp` |
| `userComment` | `usercomment` | `UserCommentAction` | anyone, GET | `userComment.jsp` |
| `login` | `login` | `LoginAction` | anyone, GET and POST | `login.jsp`, then a redirect |
| `signUp` | `signup` | `SignUpAction` | anyone, GET and POST | `signUp.jsp`, then a redirect |
| `logout` | `logout` | `LogoutAction` | member, POST | redirect `/blog` |
| `userHome` | `userhome` | `UserHomeAction` | member, GET | `userHome.jsp` |
| `sendComment` | `sendcomment` | `SendCommentAction` | member, POST | redirect to the post (or `postDetail.jsp` with an error) |
| `deleteComment` | `deletecomment` | `DeleteCommentAction` | member, POST | redirect to the post |
| `writePost` | `writepost` | `WritePostAction` | writer, GET | `postWrite.jsp` |
| `sendPost` | `sendpost` | `SendPostAction` | writer, POST | redirect to the post or the author's list (or `postWrite.jsp`) |
| `editPost` | `editpost` | `EditPostAction` | writer, GET | `postWrite.jsp` |
| `updatePost` | `updatepost` | `UpdatePostAction` | writer, POST | as `sendPost` |
| `deletePost` | `deletepost` | `DeletePostAction` | writer, GET and POST | `postDelete.jsp`, then a redirect |
| `tags` | `tags` | `TagIndexAction` | anyone, GET | `tagIndex.jsp` (phase 5 part 2) |
| `settings` | `settings` | `SettingsAction` | member, GET | `settings.jsp` (phase 5 part 2) |
| `updateProfile`, `updateAccount`, `changePassword` | lower-cased | `UpdateProfileAction`, `UpdateAccountAction`, `ChangePasswordAction` | member, POST | redirect to `settings` (or `settings.jsp` with an error) |
| `adminUsers`, `adminCategories`, `adminTags` | lower-cased | `AdminUsersAction`, `AdminCategoriesAction`, `AdminTagsAction` | admin, GET | `adminUsers.jsp`, `adminCategories.jsp`, `adminTags.jsp` |
| `changeRole`, `deleteUser` | lower-cased | `ChangeRoleAction`, `DeleteUserAction` | admin, POST | redirect to `adminUsers` |
| `resetPassword` | `resetpassword` | `ResetPasswordAction` | admin, POST | `adminPassword.jsp` (no redirect: the password is shown once) |
| `createCategory`, `renameCategory`, `deleteCategory` | lower-cased | `CreateCategoryAction`, `RenameCategoryAction`, `DeleteCategoryAction` | admin, POST | redirect to `adminCategories` |
| `renameTag`, `deleteTag`, `mergeTag` | lower-cased | `RenameTagAction`, `DeleteTagAction`, `MergeTagAction` | admin, POST | redirect to `adminTags` |
| `archive` | `archive` | `ArchiveAction` | anyone, GET | `main.jsp` (phase 7 part 3) |
| `about` | `about` | `AboutAction` | anyone, GET | `about.jsp` (phase 7 part 3) |
| `pinPost`, `unpinPost` | lower-cased | `PinPostAction` (one class, two instances with a flag) | admin, POST | redirect to the post (phase 7 part 3) |
| `editComment`, `updateComment` | lower-cased | `EditCommentAction`, `UpdateCommentAction` | member, GET / POST | `commentEdit.jsp` / redirect to the comment (phase 8 part 1) |
| `adminComments` | lower-cased | `AdminCommentsAction` | admin, GET | `adminComments.jsp`, the moderation queue (phase 8 part 3) |
| `approveComment`, `deleteWaitingComment` | lower-cased | `ApproveCommentAction`, `DeleteWaitingCommentAction` | admin, POST | redirect to `adminComments` (phase 8 part 3) |
| `writerRequest`, `sendWriterRequest` | lower-cased | `WriterRequestAction`, `SendWriterRequestAction` | member, GET / POST | `writerRequest.jsp` / redirect to it (phase 8 part 3) |
| `adminWriterRequests` | lower-cased | `AdminWriterRequestsAction` | admin, GET | `adminWriterRequests.jsp` (phase 8 part 3) |
| `approveWriterRequest`, `declineWriterRequest` | lower-cased | `DecideWriterRequestAction` (one class, two instances with a flag) | admin, POST | redirect to `adminWriterRequests` (phase 8 part 3) |
| `likePost`, `unlikePost` | lower-cased | `LikePostAction` (one class, two instances with a flag) | member, POST | redirect to the post's `#reactions` (phase 8 part 4) |
| `savePost`, `unsavePost` | lower-cased | `SavePostAction` (one class, two instances with a flag) | member, POST | redirect to the post's `#reactions` (phase 8 part 4) |
| `saved` | `saved` | `SavedPostsAction` | member, GET | `saved.jsp` (phase 8 part 4) |
| `changeSettings` | — | — | — | — (never registered; phase 5 part 2 named the page `settings`) |

Every action that looks something up also returns `notFound.jsp` (through `Action.notFound`, section 4.4) when it does not exist, and the actions that change a post or comment return `forbidden.jsp` (`Action.forbidden`, phase 4) when it is not the user's.

- **Consistency.** Every registered value used in JSPs except `latestPost` is the lowerCamel class stem. Phase 4's new actions follow verb + noun (`EditPost`, `UpdatePost`, `DeletePost`, `DeleteComment`), like `SendPost`; the helper shared by the editor's actions is `PostEditor`, a package-private class without the `Action` suffix because it is not an action.
- **Deviations.**
  - Resolved in 7cd9bab: develop wrote `signin` as one word for `SignInAction`; the action is now `SignUpAction` and the JSPs write `signUp`.
  - `latestPost` is an alias key for `DefaultAction`, not the stem of a class.
  - Phase 5 part 2: the admin pages are `admin` + plural noun (`adminUsers`), their changes verb + noun like phase 4's (`changeRole`, `renameTag`); the tag index is the bare plural `tags` and the settings page `settings`, nouns because they only show something.
  - Phase 7 part 3: `archive` and `about` are bare nouns like `tags` (pages that only show something); `pinPost` and `unpinPost` are verb + noun, served by one class, `PinPostAction`, built twice with `pinned` true or false, rather than two near-identical classes.
  - Phase 8 part 1: `editComment` (the form, GET) and `updateComment` (the POST) follow `editPost` and `updatePost`; the page is `commentEdit.jsp`, noun first like `postDelete.jsp` and `postWrite.jsp`.
  - Phase 8 part 3: the admin pages follow `admin` + plural noun (`adminComments`, `adminWriterRequests`), their changes verb + noun (`approveComment`, `approveWriterRequest`, `declineWriterRequest`); `deleteWaitingComment` names what it deletes, so that it cannot be mistaken for `deleteComment` (any comment, by its author or an admin). The member's page is the bare noun `writerRequest` and its POST `sendWriterRequest`, like `sendComment`. `DecideWriterRequestAction` serves both decisions, as `PinPostAction` serves pin and unpin.
  - Phase 8 part 4: likes and bookmarks are verb + noun pairs like `pinPost` / `unpinPost` (`likePost` / `unlikePost`, `savePost` / `unsavePost`), each pair one class built twice with a flag; what they share is the package-private `ReactedPost`. The list is the bare participle `saved`, as the navbar says ("Saved"), served by `SavedPostsAction` and `saved.jsp`. "Bookmark" names the table (`bookmark`), the repository methods (`addBookmark`) and the feature in the documents; the UI and the actions say "save", the word readers know. Likes and bookmarks together are "reactions" (`ReactionRepository`, `ReactionService`, `dto.Reactions`, the anchor `#reactions`).
  - `changeSettings` has no class. On develop it was a live navbar link; since 60910d8 it is inside a JSP comment until profile settings exist. On main the link was `changeProfileSettings`; main's unregistered `JoinAction` is gone.

- **Readable addresses (phase 8 part 2).** The reading pages also have readable paths, lowercase nouns: `/post/{slug}`, `/category/{slug}`, `/tag/{title}`, `/author/{login}` with the tabs `/posts` and `/comments`, `/archive/{yyyy}/{mm}`, `/tags`, `/about`, `/search`, and the documents `/feed.xml`, `/sitemap.xml`, `/robots.txt` (named as crawlers and feed readers expect). The path nouns are singular for one item (`post`, `tag`, `author`) and plural for an index (`tags`); `author` (not `user`) names a member's public page. List pages take `page` and the search `q` in the query, as before. The scheme is in `routing.Routes`; its builders are named after the page (`post`, `category`, `tag`, `author`, `authorPosts`, `authorComments`, `archive`, `home`, `tagIndex`, `about`, `search`, `feed`, `sitemap`), and the EL functions after them with `Path` added (`blog:postPath`, `blog:tagIndexPath`, …), because they give a path inside the application, not a URL. The two new actions are `sitemap` (`SitemapAction`) and `robots` (`RobotsAction`), named after their documents.

### 4.2 Request parameters

*The "Read in" column names the constant in `Action` (`Action.java:10-23`) and where it is read.*

| Parameter | Meaning | Set in | Read in |
|---|---|---|---|
| `action` | Action selector | 29 `c:param` / form actions (one in the hidden "Profile settings" link) | `ActionFactoryImpl.java:16,59` |
| `language` | Locale switch (`en`, `ru`) | `language.jspf:6,10` | `LocaleFilter.java:36` |
| `email`, `password` | Log-in / sign-up form fields | `login.jsp:26,30`, `signUp.jsp:27,33` | `EMAIL_PARAM`, `PASSWD_PARAM`: `LoginAction.java:48,54`, `SignUpAction.java:48,55` |
| `login` | Sign-up form field | `signUp.jsp:29` | `LOGIN_PARAM`: `SignUpAction.java:54` (since 033e0f1; develop read `userLogin`, `doc/review.md` B8) |
| `postSlug` | Post slug | `post.jspf:28,53`, `userComment.jsp:20`, `postDetail.jsp:56` | `SLUG_PARAM`: `PostDetailAction.java:41`, `SendCommentAction.java:43` |
| `userLogin` | Login of the user being viewed | 8 `c:param` | `USER_LOGIN`: `UserProfileAction.java:41`, `UserPostAction.java:52`, `UserCommentAction.java:48` |
| `category` | Category **slug** | 5 `c:param`; the editor's select (`postWrite.jsp:35`) | `CATEGORY_SLUG`: `RelatedPostAction.java:49`; `POST_CATEGORY`: `SendPostAction.java:62` |
| `tag` | Tag **title**; in the editor, space-separated titles | `tag.jspf:11`; `postWrite.jsp:57` | `TAG_TITLE`: `RelatedPostAction.java:50`; `POST_TAG`: `SendPostAction.java:64` |
| `type`, `title`, `content` | Post form fields (develop; the `slug` field was removed in phase 4, d674fb4, and `POST_SLUG` with it in 0713d85) | `postWrite.jsp` | `POST_TYPE`, `POST_TITLE`, `POST_BODY`: `PostEditor.read` |
| `postId`, `commentId` | Ids of the post being updated or deleted and of the comment being deleted (phase 4) | hidden fields in `postWrite.jsp`, `postDelete.jsp`, `postDetail.jsp` | `POST_ID`, `COMMENT_ID` with `Action.idParameter`: `UpdatePostAction`, `DeletePostAction`, `DeleteCommentAction` |
| `csrf` | The session's CSRF token, in every POST form (phase 4) | `fragment/csrfField.jspf` | `CsrfToken.PARAMETER`: `CsrfToken.matches` |
| `target` | The page to return to after logging in (phase 4), on the post's log-in link | `postDetail.jsp` | `TARGET_PARAM`: `LoginAction`, checked by `AccessControl.safeTarget` |
| `page` | Number of a page of a post list, from 1; page 1 has none (phase 5) | `blog:pageUrl` in `pagination.jspf` | `PAGE_PARAM` with `Action.pageParameter` (1 if missing, 0 if not a positive number): the list actions |
| `q` | The searched text (phase 5); a one-letter name, as search boxes conventionally use | the navbar's search form | `SEARCH_TEXT`: `SearchAction` |
| `publishedAt` | The editor's publication date and time in UTC (phase 5), named after the property | `postWrite.jsp` | `POST_PUBLISHED_AT`: `PostEditor.read` |
| `passwordRepeat` | The second copy of a new password (phase 5 part 2) | `signUp.jsp`, `settings.jsp` | `PASSWD_REPEAT_PARAM`: `SignUpAction`, `ChangePasswordAction` |
| `newPassword` | The new password on the settings page (phase 5 part 2); there `password` is the current one | `settings.jsp` | `ChangePasswordAction.NEW_PASSWD_PARAM` |
| `name`, `surname`, `bio` | Profile fields (phase 5 part 2; `bio` phase 8 part 1) | `settings.jsp` | `NAME_PARAM`, `SURNAME_PARAM`, `BIO_PARAM`: `UpdateProfileAction` |
| `userId`, `role` | The user and the role of an admin action (phase 5 part 2) | `adminUsers.jsp` | `USER_ID`, `ROLE_PARAM` |
| `id`, `title`, `into` | The category or tag of an admin action, its new title, and the tag a merge keeps (phase 5 part 2); `id` is bare because the page says what it is | `adminCategories.jsp`, `adminTags.jsp` | `ITEM_ID`, `TITLE_PARAM`, `MergeTagAction.INTO_PARAM` |
| `year`, `month` | The archive's month (phase 7 part 3), a number each, `month` from 1 | the sidebar's archive links | `YEAR_PARAM`, `MONTH_PARAM` with `Action.idParameter`: `ArchiveAction` |
| `note`, `reason` | A writer request's note and an admin's reason for declining it (phase 8 part 3); the request is `id`, as in the other admin rows | `writerRequest.jsp`, `adminWriterRequests.jsp` | `SendWriterRequestAction.NOTE_PARAM`, `DecideWriterRequestAction.REASON_PARAM` |
| `lang` | The language filter of the reading lists, the saved list and the RSS feed, `en` or `ru` (phase 8 part 4); short like `q`, and the same code as `<html lang>`. Not the session attribute `lang` (the interface language) nor LocaleFilter's `language`, which switches it | `blog:languageFilterUrl` in `languageFilter.jspf`; kept by `blog:pageUrl` | `LANGUAGE_FILTER` with `Action.languageParameter` (null unless `en` or `ru`) |
| `postLanguage` | The language a post is written in, the editor's select (phase 8 part 4); owner-prefixed, since `language` is LocaleFilter's | `postWrite.jsp` | `POST_LANGUAGE`: `PostEditor.read` |
| `comment-content` | Comment text (develop) | `postDetail.jsp:59` | `COMMENT_CONTENT`: `SendCommentAction.java:44` |

- **Rule.** Parameter names are lowerCamel. A bare field name is used when the owner is obvious (`email`, `login`, `password`). Otherwise the owner noun is prefixed (`postSlug`, `userLogin`).
- **Deviations.**
  - `category` carries a slug and `tag` carries a title; the matching DTO properties are `slug` and `title`.
  - Develop's editor drops the owner prefix that main used (`postTitle`, `postBody` became `title`, `content`), and its slug field is `slug` while the post page uses `postSlug`. (The old mismatch between `postBody` and `content` is gone.)
  - `comment-content` is the only kebab-case parameter.
  - Resolved in 033e0f1: on develop the sign-up form sent `login` but the action read `userLogin` (W13).

### 4.3 Request and session attributes

- **Request attributes** are always string literals in actions.

  | Attribute | Holds | Set at |
  |---|---|---|
  | `post` | One `Post` | `PostDetailAction.java:55` |
  | `posts` | `List<Post>` | `DefaultAction.java:45`, `RelatedPostAction.java:70`, `UserPostAction.java:73`, `UserCommentAction.java:64`; since phase 5 the list actions set it with `postPage` through `PostList.show` |
  | `postPage` | The `dto.Page<Post>` of a list (phase 5), for `pagination.jspf`; not `page`, which reads like the JSP implicit object | `PostList.show` |
  | `searchText` | The trimmed search text (phase 5) | `SearchAction` |
  | `user` | One `User` | `UserProfileAction.java:55`, `UserHomeAction.java:58`, `UserPostAction.java:72`, `UserCommentAction.java:63` |
  | `login_failure` | Error flag | `LoginAction.java:67` |
  | `signup_failure` | Error flag (`signin_failure` on develop; renamed in 7cd9bab) | `SignUpAction.java:77` |
  | `write_failure` | Error flag of the editor, read by `postWrite.jsp` since phase 4 | `PostEditor.show` |
  | `comment_failure` | Error flag of the comment form (phase 4), with the typed text in `commentText` | `SendCommentAction` |
  | `categories`, `postTags` | The editor's category list and the tags as one line (phase 4) | `PostEditor.show` |
  | `profile_failure`, `account_failure`, `password_failure` | Error flags of the three settings forms (phase 5 part 2), named after the form | `SettingsAction.failure` |
  | `users`, `listPage` | The admin's page of `UserSummary`s and its `dto.Page` (phase 5 part 2); `listPage` is what `pagination.jspf` reads for lists other than posts | `AdminUsersAction` |
  | `tags` | `TagCount`s of the tag index or the admin's tag page (phase 5 part 2) | `TagIndexAction`, `AdminTagsAction` |
  | `notice` | The one-time `view.Notice` of the last change (phase 5 part 2) | `Notice.take` |
  | `navCategories` | The navbar's categories (phase 5 part 2), on every request | `NavigationMenu.CATEGORIES` |
  | `resetLogin`, `temporaryPassword`, `backPage` | The page of a password reset (phase 5 part 2) | `ResetPasswordAction` |
  | `listCategory`, `listTag` | The category (a `Category`) or the tag's stored title of a category or tag list, for its heading and title (phase 5 part 3); `list` + the DTO name, as `listPage` | `RelatedPostAction.LIST_CATEGORY`, `LIST_TAG` |
  | `relatedPosts` | The posts related to the shown one (phase 7 part 3) | `PostDetailAction.RELATED_POSTS` |
  | `pinnedFirst` | Set (true) on the feed, whose cards then mark pinned posts (phase 7 part 3) | `PostList.PINNED_FIRST`, by `DefaultAction` |
  | `archiveYear`, `archiveMonth` | The month an archive page lists, as numbers (phase 7 part 3); `archive` + the field, as `listCategory` | `ArchiveAction.ARCHIVE_YEAR`, `ARCHIVE_MONTH` |
  | `sidebar` | The `dto.Sidebar` of a reading page (phase 7 part 3), named like the fragment that shows it | `SidebarContent.ATTRIBUTE` |
  | `aboutText` | The about page's Markdown text in the reader's language (phase 7 part 3) | `AboutAction.ABOUT_TEXT` |
  | `comments`, `requests` | The admin's page of waiting comments (`PostComment`s with their post's title and slug) and of waiting writer requests, with `listPage` (phase 8 part 3) | `AdminCommentsAction`, `AdminWriterRequestsAction` |
  | `writerRequest`, `mayAsk`, `writerrequest_failure`, `noteText` | The member's newest request, whether the form is shown, the refused form's flag and its typed note (phase 8 part 3) | `WriterRequestAction.show`, `SendWriterRequestAction` |
  | `languageFilter` | The language a post list is limited to, `en` or `ru`, absent for all (phase 8 part 4), for the filter's current link | `PostList.LANGUAGE_FILTER`, by `PostList.show` |
  | `reactions` | The post's `dto.Reactions`: its likes and whether the viewer likes and saved it (phase 8 part 4) | `PostDetailAction.REACTIONS` |
  | `failure_message` | A message key since phase 1 in the log-in and sign-up actions (4868ab0, f291ff4); English text in the two write actions (develop) | `LoginAction.java:68`, `SignUpAction.java:78`, `SendPostAction.java:80,95`, `SendCommentAction.java:55` |

  - Rule: a model attribute is named with the lowerCamel DTO name, singular for one object and plural for a list. JSP loop variables use the singular of the collection: `post` over `posts`, `comment` over `post.comments`, `tag` over `post.tags` (`post.jspf:6`, `postDetail.jsp:77`, `tag.jspf:7`).
  - Error flags are snake_case `<action>_failure`, and their message travels in the snake_case `failure_message`. `write_failure` is named after the editor page, not after either action that sets it. Since phase 1 `login_failure` and `signup_failure` are each set in one place (`LoginAction.java:67`; `SignUpAction.java:77`, inside the private helper `failure(request, messageKey)`).
- **Session attributes** are single lowercase words. `LocaleFilter` sets them with literals; the phase 4 ones are constants: `SessionUser.ATTRIBUTE`, `CsrfToken.ATTRIBUTE`, `AccessControl.TARGET_ATTRIBUTE`.
  - `account` (phase 4, replacing `login`) holds a `SessionUser` (id, login, role; since phase 5 part 2 also the password stamp), set by `SessionUser.logIn` after `changeSessionId()` and kept current by `AccountCheck`.
  - `notice` (phase 5 part 2) holds a `view.Notice` between a redirect and the next page (`Notice.ATTRIBUTE`).
  - `csrf` (phase 4) holds the CSRF token; `target` (phase 4) the page to return to after logging in.
  - `lang` holds the locale and is set by `LocaleFilter` only when the reader chooses a language (since phase 5 part 3; absent means English); constant `LocaleFilter.LANGUAGE`, and `SessionUser.LANGUAGE_ATTRIBUTE` for the same name.
  - `latest` held the last URL shown by GET, set by `LocaleFilter` after the page (constant `LocaleFilter.LATEST`); dropped in cloud phase B part 3, and listed in `SessionAttributes.RETIRED` so that sessions stored before are read without a warning.
  - Resolved in 033e0f1: develop's `SignInAction` checked a session attribute named `userLogin`, which nothing sets. (Main's `LoginAction` checked `email` instead; develop removed that check.)

### 4.4 Views, fragments and tag files

- **Pages.** Pages are `/WEB-INF/pages/<name>.jsp` with lowerCamel names (14 files since phase 4, which added `forbidden.jsp`, `methodNotAllowed.jsp` and `postDelete.jsp`; the last follows the reversed `postWrite` pattern; 15 since phase 5 part 1 added `search.jsp`, named after its action). `RssAction` has no page: it writes the XML itself and returns `Action.RESPONSE_WRITTEN`. An action that has its own page uses the action value as the page name: `postDetail`, `userProfile`, `userPost`, `userComment`, `userHome`, `login`, `signUp` (7 of 8; `signin.jsp` became `signUp.jsp` in 7cd9bab).
  - Deviation: `WritePostAction` returns `postWrite.jsp` (`WritePostAction.java:36`), with the words reversed.
  - The shared post-list page is `main.jsp`. It is returned 2 times (`DefaultAction.java:46`, `RelatedPostAction.java:71`); on develop it was returned 13 times, mostly as the page for errors and missing objects.
  - **Error pages (phase 1)** are named after the situation, not an action (phase 4 added `forbidden.jsp` for 403, returned by `Action.forbidden`, and `methodNotAllowed.jsp` for 405): `notFound.jsp` (04bddb2), returned by `Action.notFound` (`Action.java:33`) and mapped to 404 in `web.xml:98-101`, and `error.jsp` (fb0266c), mapped to 500 (`web.xml:104-107`). `notFound` is lowerCamel; `error` is one word.
- **View strings.** Actions return either a full path `"/WEB-INF/pages/<name>.jsp"` (forward) or a redirect that starts with `/blog`: the literal `"/blog"` 8 times (e.g. `LoginAction.java:75`) and `"/blog/controller?action=login"` once (`UserHomeAction.java:43`, 845b994).
- **Fragments.** Fragments are `/WEB-INF/fragment/<component>.jspf`, named in lowerCamel after the UI part they render: `base`, `csrfField` (phase 4), `feedLink`, `header`, `language`, `navbar`, `pagination` (both phase 5), `post`, `style`, `tag`, `userDetail` (11 files). `style.jspf` replaced the static prelude `style.html` in 0ac36f1, so every fragment now has the `.jspf` extension. They are always included by absolute path (17 `include file=` directives, e.g. `base.tag:13`; develop removed the two commented-out language includes from the log-in and sign-up pages, and 0ac36f1 added the three `style.jspf` includes).
  - Deviation: `post.jspf` and `tag.jspf` render lists (`items="${posts}"`, `items="${post.tags}"`) but have singular names.
- **Tag files.** Since phase 4 part 2 there are two tag directories, each used with its name as the prefix: `template` for the layout and `format` for tags that print one value for the reader (`date.tag`, `category.tag`, attributes named after what they take: `value`, `category`). Layout tag files live in `/WEB-INF/tags/template/` and are used with the prefix `template` (the directory name), so `base.tag` becomes `<template:base>` (`main.jsp:1`). Attributes are lowerCamel: `htmlTitle` (`base.tag:2`).
- **Phase 5 part 3** added the fragments `head` (the start of every `<head>`: charset, viewport, title, stylesheets, feed link; it reads the page variable `pageTitle`) and `skipLink`, named like the others after what they render. Page variables set for a fragment are lowerCamel nouns: `pageTitle`, `fullTitle`, `navAction` (the lower-cased `action`, to mark the current navbar link), `userTab`, `adminAction`, `listTitle`, `windowTitle`; boolean ones for a form's fields end in `Error` (`emailError`, `titleError`, `dateError`).
- **Element ids (phase 5 part 3).** The message of a refused form has the id `<form>-error` (`login-error`, `signup-error`, `comment-error`, `editor-error`, `profile-error`, `account-error`, `password-error`), which the fields name in `aria-describedby`; hints are `<field>-hint`; section headings `<section>-heading`. Form controls keep their ids for `<label for>`; the new ones are `title`, `content`, `tags` (editor), `comment-content`, `newCategory` and `nav-search-text`. `main` is the target of the skip link on every page.
- **The name `base`** is used for the prelude fragment `base.jspf` and the layout tag `base.tag` (the CSS class `base-content-width` is gone since phase 5 part 3; the column is `container`).
- **Missing file.** Resolved in 0ac36f1: develop's `base.tag` linked `css/style.css`, which does not exist.

### 4.5 Taglib prefixes and EL

- **Prefixes.** All six are declared once (`format` since phase 4), in `base.jspf:1-6`, which `web.xml` includes as the prelude of every JSP (`web.xml:19`):
  - `c`, `fn`, `fmt` for the standard JSTL prefixes; since phase 6 part 1 (0582336) their URIs are the Jakarta Tags 3.0 names `jakarta.tags.core`, `jakarta.tags.functions` and `jakarta.tags.fmt`;
  - `blog` for the custom TLD (`tld/blog.tld`: `short-name` `blog`, URI `http://www.blog.com/jsp/tld/blog`);
  - `template` and `format` for the tag directories.
- **Phase 8 part 2:** the `…Path` functions of the readable addresses (`blog:postPath` → `Routes.post`, `blog:homePath` → `Routes.home`, …) add `Path` to the method's name; `blog:postPath` moved from `PageMeta.postPath` to `Routes.post`.
- **TLD functions** keep the name of the Java method they expose: `abbreviate` → `StringUtils.abbreviate` (`blog.tld:16-20`) and, since phase 4, `paragraphs` → `TextFormat.paragraphs`; the exception is `csrfToken` → `CsrfToken.of` (phase 4 part 1). Since phase 7 part 2 `language`, `account` and `currentPage` expose the same-named methods of `view.ViewSession`.
- **Page variable (phase 4):** `base.jspf` sets `pageLang` (`en` or `ru`), used by `fmt:setLocale` and `<html lang>`.
- **EL property paths** are the DTO getter names: `post.userLogin`, `post.publishedAt`, `post.category.slug`, `user.userInfo.surname`. Because of this, renaming a DTO getter also changes the JSPs.

### 4.6 CSS

- **Files.** Stylesheets are named after the page family they serve, in one lowercase word: `css/main.css` (every page, through `style.jspf` since 0ac36f1) and `css/login.css` (`login.jsp` and `signUp.jsp`).
- **Classes.**
  - All 65 distinct class names used in markup are lowercase kebab-case; none contains a capital or an underscore.
  - Names are hierarchical, `<block>-<part>[-<subpart>]`: `post-content`, `post-content-title`, `user-card-info`, `meta-info-time`, `form-container-bottom`; develop's forms add `post-write-area`, `comment-write-body`, `write-comment`.
  - Anchor classes end in `-link`: 25 of 26 rendered anchors with a class, e.g. `nav-link`, `post-title-link`, `user-login-link` (the hidden "Profile settings" link is not counted).
  - Deviation: `post-readmore` (`post.jspf:54`) is an anchor class without the suffix.
- **Selectors.** Selectors qualify the class with the element: 57 of 58 class selectors, e.g. `div.post-content-body a.post-readmore` (`main.css:195`). The one bare selector is `.dropdown-content` in a descendant position (`main.css:69`). Develop added the project's first attribute selector, `form.post-write input[type="text"]` (`main.css:256`).
- **Ids.** No CSS rule uses an id selector. HTML ids appear only on form controls, for `<label for>`: `email`, `login`, `passwd` (`login.jsp:26,30`, `signUp.jsp:27,29,33`) and, on develop, `type`, `category` (`postWrite.jsp:22,35`). The pages added in phase 1 use no ids and no new classes; `notFound.jsp` and `error.jsp` reuse the post-card classes (`post`, `post-content`, `post-title`).
- **Deviations.**
  - The input with name `password` has id `passwd` (`login.jsp:30`, `signUp.jsp:33`).
  - `<label for="login">` labels the e-mail field (`signUp.jsp:26`).
  - Two inputs have `id=""` (`postWrite.jsp:48,51`).
  - The link class `user-tabs-link` sits inside the block `user-card-tabs` (`userDetail.jspf:10-14`).
  - `header-title` is used on both a `div` and an `a` (`header.jspf:2-3`).
  - 20 classes used in markup have no CSS rule, for example `post-content`, `post-title`, `comment-text`, `content-wrapper`, `post-slug` and `comment-write-body`. One class defined in CSS is no longer used: `form-language` (`login.css:44`), since develop removed the commented-out language menu from the log-in page.

- **Phase 5 part 3: rewritten.** `main.css` was rewritten mobile first and `login.css` reduced to the card; the names above describe the earlier files. The new rules:
  - classes are lowercase kebab-case as before, but selectors are bare classes (`.post-title`, not `h2.post-title`), so that a page can change the element (an `h1` or `h2` title) without losing the style; state is selected by attribute (`[aria-current]`, `[open]`), not by a class;
  - layout blocks are named after the landmark they style: `site-header`, `site-nav`, `site-main`, `site-footer`, with `container` for the content column and `header-bar`, `nav-bar`, `footer-bar` inside;
  - components keep their block names (`post-*`, `user-card-*`, `meta-info`, `admin-*`), and generic ones are single words or `block-variant`: `card`, `page-title`, `section-title`, `empty-state`, `button` with `button-primary`, `button-secondary`, `button-danger`, `button-small`, `button-wide`; form parts are `stacked-form`, `form-field`, `form-row`, `form-actions`, `form-hint`, `required-mark`, `inline-fields`; `visually-hidden` and `skip-link` are the usual names for what they do;
  - colours, fonts and the gutter are custom properties on `:root`, named after their role (`--text`, `--muted`, `--link`, `--surface`, `--page`, `--focus`, `--control`, `--ui-font`, `--gutter`), never after the colour;
  - no inline styles (`ViewStructureTest`).
- **Fonts (phase 5 part 3).** Font files are in `webapp/fonts/<family>/` with lowercase kebab-case names that end in the weight: `fonts/roboto-slab/roboto-slab-400.woff2`, `roboto-slab-600.woff2`, with the family's `LICENSE.txt` and a `NOTICE.txt`.

### 4.7 `web.xml`

- The servlet and filter names are the lowerCamel class names: `controller` for `Controller` (`web.xml:49-50`), `encodingFilter` for `EncodingFilter` (`web.xml:63-64`, 75a8826), `log4jServletFilter` for Log4j's `Log4jServletFilter` (`web.xml:74-75`, ae07432) and `localeFilter` for `LocaleFilter` (`web.xml:89-90`). Develop's `AuthenticationFilter` is not declared.
- The two listeners, Log4j's `Log4jServletContextListener` and `PersistenceListener` (`web.xml:38-46`, ae07432), have no names; `web.xml` does not name listeners.
- The servlet's URL pattern is `/controller`, which is also the class name. The filters map to `/*`, except `localeFilter`, which maps to `/controller` and (phase 8 part 2) to the servlet `router`.
- **Phase 8 part 2:** the servlet `router` (`Router`) maps the readable paths: `""` (the context root), `/post/*`, `/category/*`, `/tag/*`, `/author/*`, `/archive/*`, `/tags`, `/about`, `/search`, `/feed.xml`, `/sitemap.xml`, `/robots.txt`, the same list as `Routes.URL_PATTERNS`.
- The one `context-param` added in phase 2, `isLog4jAutoInitializationDisabled` (`web.xml:33-36`), is Log4j's own name.
- **Phase 6 part 1:** the Log4j listener and filter now come from `log4j-jakarta-web`, with the same class names, so the names above are unchanged; the commented JSTL parameter is `jakarta.servlet.jsp.jstl.fmt.localizationContext`.

## 5. Resources and data

### 5.1 Message bundles

- **Files.** The basename is `Blog-messages`, used by `fmt:setBundle` (`base.jspf:9`). There are two locale files, `Blog-messages_en.properties` and `Blog-messages_ru.properties`, and no default file without a locale suffix.
- **Keys.**
  - Every key is `blog.<word>`; the prefix is the application name. 42 of the 43 keys are lowercase after the prefix. Multi-word keys are run together without separators (`blog.notregistered`, `blog.accountcreate`, added on develop; phase 1's `blog.cantwritecomment`, `blog.notfoundtext`, `blog.servererror`, `blog.loginfailed`, `blog.signupinvalid` and others).
  - Both files have the same 43 keys in the same order, and every key is used in a JSP or as a `failure_message` value in an action. `MessageBundlesTest` (6197baa) checks the first half and that every `blog.*` key the code uses exists.
  - Phase 1 added 23 keys: the 13 that develop's pages used without defining (6197baa), and `blog.notfound`, `blog.notfoundtext`, `blog.tohome` (04bddb2), `blog.servererror`, `blog.servererrortext` (fb0266c), `blog.noposts` (845b994), `blog.loginfailed` (4868ab0), `blog.emailtaken`, `blog.logintaken`, `blog.signupinvalid` (f291ff4). Message keys for errors name the situation (`notfound`, `emailtaken`), not the page or action.
  - **Phase 7 part 3:** 185 keys each (165 after part 2). A message with a number has one key per plural form, `<base>.one`, `.few` and `.many` (`blog.commentcount.*`, `blog.postcount.*`, which replaced the single `blog.postcount`), chosen by `blog:plural`; the CLDR form names are the suffixes, and every form is in both bundles although English uses two. The sidebar's keys form a group, `blog.sidebar` and `blog.sidebar.<word>` (`categories`, `tags`, `alltags`, `archive`); the rest follow the run-together rule (`blog.relatedposts`, `blog.archiveheading`, `blog.pinned`, `blog.pin`, `blog.unpin`, `blog.postpinned`, `blog.postunpinned`, `blog.about`, `blog.a11y.pinpost`, `blog.a11y.unpinpost`).
  - **Phase 5 part 3:** 151 keys each. New: `blog.pagetitle` (the window title pattern "{0} — {1}"), `blog.skiptocontent`, `blog.menu`, `blog.mainnav`, `blog.adminnav`, `blog.usernav`, `blog.pagination` (the names of the navs), `blog.latestposts`, `blog.tagheading`, `blog.usertab`, `blog.required`, `blog.yourcomment`, `blog.admin.actions`, all following the run-together rule.
  - **Phase 5 part 2:** 138 keys each. The admin area's keys form a group with a second dot, `blog.admin.<word>` (`blog.admin.users`, `blog.admin.rolechanged`, `blog.admin.categoryinuse`, …), and the role names are looked up from data as `blog.role.<role>` like the categories; the settings page's keys follow the run-together rule (`blog.currentpasswd`, `blog.passwordmismatch`, `blog.profilesaved`), except `blog.name.first` and `blog.name.last`, grouped because `blog.name` is the blog's name. `blog.profsettings` now labels the `settings` action.
  - **Phase 5 part 1:** 76 keys each. The new keys follow the run-together rule: `blog.newer`, `blog.older`, `blog.pageof`, `blog.publishat`, `blog.publishathint`, `blog.scheduled`, `blog.baddate`, `blog.search`, `blog.searchplaceholder`, `blog.searchhint`, `blog.searchresults`, `blog.markdownhint`, `blog.rss`, `blog.rssdescription`. `blog.rssdescription` and `blog.name` are also read in Java (`RssAction`, through `ResourceBundle`).
  - **Phase 4 part 2:** the bundles have 62 keys each. The category keys became `blog.category.<slug>` (`blog.category.develop`, `.admin`, `.design`), the first keys with a second dot: they are looked up from data (`format:category`), and the group keeps a category slug from colliding with another key. `MessageBundlesTest` checks dotted keys too. **Phase 7 part 2:** the category keys are gone (category titles are in the database, `c_title_en` and `c_title_ru`); the `blog.a11y.*` group holds the accessible names of repeated controls.
  - Nav and category keys reuse the action value or category slug: `blog.login`, `blog.signup` (`blog.signin` until 7cd9bab), `blog.logout` (develop), and `blog.develop`/`blog.admin`/`blog.design`, which match the `c_slug` values (`create.sql:156-158`).
  - Both files start with a comment that names the rule they must follow (`messages_en:1`, `messages_ru:1-3`, 6197baa); the Russian file was ASCII with `\uXXXX` escapes until phase 6 part 1, and since then both are UTF-8 and write every character as itself (058bcba).
- **Deviations.**
  - `blog.userLogin` is camelCase (`messages_en:14`).
  - Three keys are abbreviated: `blog.wpost` (write post, `:9`), `blog.profsettings` (`:10`) and `blog.passwd` (`:15`).
  - Some labels do not reuse the action value: `blog.feed` is the label for `latestPost` and `blog.profsettings` for `changeSettings` (`navbar.jspf:5-6,42-43`).
  - **Missing keys (develop).** Resolved in 6197baa: 13 keys used by JSPs were in neither file: `blog.logout`, `blog.type`, `blog.draft`, `blog.publish`, `blog.category`, `blog.slug`, `blog.title`, `blog.text`, `blog.tag`, `blog.save`, `blog.cantwritecomment`, `blog.send`, `blog.nocomment` (`doc/review.md` B9). They followed the naming rule; they had simply never been added.

### 5.2 `db.properties`

- Keys are lowerCamel or single words: `driver`, `url`, `username`, `password`, `initialConnections`, `maxConnections`, `waitIfBusy`, and phase 2's `borrowTimeoutMillis`, `validationTimeoutSeconds`, `maxLifetimeMillis` (`db.properties:8-37`; fa53cb2, cd467cc, fc9e546). A duration names its unit as a suffix (`Millis`, `Seconds`).
- They are listed in `ConnectionPoolFactory.KEYS` (`ConnectionPoolFactory.java:38-39`) and read by name (`:52-64`). The six pool settings match the `ConnectionPoolImpl` constructor parameter names exactly (`ConnectionPoolImpl.java:71-77`), and `url`, `username`, `password` those of `ConnectionFactoryImpl` (`ConnectionFactoryImpl.java:21`). `driver` is only loaded with `Class.forName`.
- **Environment variables (phase 2, 7d51f2f).** Every key can be overridden by an environment variable named `BLOG_DB_` plus the key in upper snake case: `BLOG_DB_URL`, `BLOG_DB_USERNAME`, `BLOG_DB_PASSWORD`, `BLOG_DB_MAX_CONNECTIONS`, `BLOG_DB_BORROW_TIMEOUT_MILLIS` and so on. The name is derived, not listed: `ConnectionPoolFactory.environmentVariable` puts `_` before each capital (`ConnectionPoolFactory.java:115-125`), so a new key gets its variable automatically.
- The keys' values are local development defaults; the account is `blog` with password `blog-dev` (`db.properties:22-23`, 561d1c0).

### 5.3 Database schema

**Database.** The database is `blog` (`create.sql:24-29`), which is also the artifact id, final name and context path (section 6). Since 561d1c0 the application's MySQL account is called `blog` too (`'blog'@'%'`, `create.sql:38-39`).

**Tables.** All 11 tables are lowercase, singular and snake_case: `user_role`, `user_info`, `user`, `category`, `post`, `post_comment`, `tag`, `post_tag` (`create.sql:41-120`), since phase 8 part 3 `writer_request` (prefix `wr_`), and since phase 8 part 4 `post_like` (prefix `pl_`; `like` alone is an SQL keyword) and `bookmark` (prefix `b_`). The two new ones are keyed by member and post like a link table, with a creation date, and have no Java class either (only the projections `LikeCountRow` and `Reactions`).
- The link table is named `<a>_<b>` after the two tables it joins: `post_tag` (`create.sql:110`).
- Its primary key is composite, `PRIMARY KEY (pt_p_id, pt_t_id)` (`:113`).
- It has no Java class and no metadata.

**Column prefix.** Every column starts with a table prefix made of the initials of the table name's words (8 of 8 tables):

| Table | Prefix | Table | Prefix |
|---|---|---|---|
| `user` | `u_` | `post` | `p_` |
| `user_role` | `ur_` | `post_comment` | `pc_` |
| `user_info` | `ui_` | `post_tag` | `pt_` |
| `category` | `c_` | `tag` | `t_` |
| `writer_request` | `wr_` | `post_like` | `pl_` |
| `bookmark` | `b_` | | |

**Column names.**

| Kind | Pattern | Examples | Count |
|---|---|---|---|
| Primary key | `<p>_id`, `BIGINT UNSIGNED … AUTO_INCREMENT PRIMARY KEY` | `u_id`, `pc_id` (`create.sql:54,94`) | 7 of 7 single-key tables |
| Foreign key | `<p>_<targetPrefix>_<targetColumn>` | `u_ui_id`, `u_ur_id`, `p_u_id`, `p_c_id`, `pc_p_id`, `pt_t_id`, `pt_p_id` (`create.sql:55-56,76-77,95,111-112`), `wr_u_id`, `pl_p_id`, `pl_u_id`, `b_p_id`, `b_u_id` | every declared foreign key |
| Reference by a non-id column | Same pattern, no `FOREIGN KEY` | `pc_u_login` → `user.u_login` until phase 7 part 2, now `pc_u_id` with a `FOREIGN KEY` | 0 |
| Multi-word name | Prefix + `_` + camelCase | `ui_registeredAt`, `u_passwordHash`, `p_createdAt` | 6 of 6 |
| Timestamp | `<p>_<pastParticiple>At`, `DATETIME` | `p_createdAt`, `p_updatedAt`, `p_publishedAt`, `pc_publishedAt`, `pc_updatedAt`, `ui_registeredAt`, `wr_createdAt`, `wr_decidedAt`, `pl_createdAt`, `b_createdAt` | 10 of 10 |
| Boolean | `<p>_<adjective>`, `BOOLEAN` (`TINYINT(1)` until e28a6a4, the same type), no `is_` | `p_published` (`create.sql:80`), `p_pinned` (phase 7 part 3), `pc_approved` (phase 8 part 3) | 3 of 3 |
| Slug | `<p>_slug`, `VARCHAR(100)` | `p_slug`, `c_slug` (`create.sql:79,71`) | 2 |
| Language code | `<p>_lang`, `CHAR(2)`, the code of `<html lang>` (phase 8 part 4) | `p_lang` | 1 |
| Title | `<p>_title`; one per language `<p>_title_<lang>` (phase 7 part 2) | `p_title`, `c_title_en`, `c_title_ru`, `t_title` | 4 |

- Underscores separate the prefix and the reference parts; camelCase joins the words inside one part.
- SQL keywords and types are upper case.

**Constraints and indexes.** No constraint or index has a name. Primary and unique keys are declared inline, foreign keys use an anonymous `FOREIGN KEY (...) REFERENCES ...`, the one plain index is an anonymous inline `INDEX (pc_u_login)` (`create.sql:99`, which replaced that column's `UNIQUE` in e28a6a4), and there are no `CREATE INDEX` statements. There is no naming convention to follow.

**Seed data.**
- Seed blocks start with a `-- <table> table` comment (`create.sql:122,127,141,155,160,195`); since e28a6a4 two of them continue after a colon (`-- user_info table: one row per user, ui_id = u_id`, `-- user table: role 1 admin, …`). Two blocks differ: `-- comment table` for `post_comment` (`:187`) and `-- post_tag` (`:222`).
- Category slugs are lowercase words (`develop`, `admin`, `design`). Post slugs are numeric strings (`'228603'`, `create.sql:165`).
- Seeded logins (e28a6a4) are lowercase words (`admin`, `writer`, `alexey`, `fushiguro`, `designer`) plus the mixed-case `Andrey2008` that the seed comments already used; each development password is `<login>-dev` (`create.sql:9-17`).

### 5.4 Column ↔ Java property ↔ metadata key

- **Rule.**
  - The Java property is the column name without its prefix.
  - A foreign-key column `<p>_<t>_id` becomes `<targetNoun>Id`. The login reference became `userLogin` until phase 7 part 2; `pc_u_id` is now `userId` like the others. A per-language column `<p>_title_<lang>` becomes `title<Lang>` (`titleEn`, `titleRu`).
  - The metadata column name is always the full column name. Since phase 7 the id column is the one given to `TableBuilder.id(...)` and the table name the first argument of `TableBuilder.of(...)` (until then the constants `idField` and `table` of each `*Metadata` class).

| Column | Property (class) | Defined in `BlogMetadata` (phase 7) |
|---|---|---|
| `ur_id`, `ur_role` | `id`, `role` (`UserRole`) | `userRole()` |
| `ui_id`, `ui_name`, `ui_surname`, `ui_registeredAt` | `id`, `name`, `surname`, `registeredAt` (`UserInfo`) | `userInfo()` |
| `u_id`, `u_email`, `u_login` | `id`, `email`, `login` (`UserEntity`) | `user()` |
| `u_passwordHash` | `passwordHash` (`UserEntity`; `hashPassword` until db019ab) | `user()` |
| `u_ur_id`, `u_ui_id` | `userRoleId`, `userInfoId` (`UserEntity`) | `user()` |
| `c_id`, `c_title_en`, `c_title_ru`, `c_slug` | `id`, `titleEn`, `titleRu`, `slug` (`Category`; `titleIn(lang)` picks one) | `category()` |
| `p_id`, `p_title`, `p_slug`, `p_content`, `p_published` | `id`, `title`, `slug`, `content`, `published` (`PostEntity`) | `post()` |
| `p_u_id`, `p_c_id` | `userId`, `categoryId` (`PostEntity`) | `post()` |
| `p_createdAt`, `p_publishedAt` | `createdAt`, `publishedAt` (`PostEntity`) | `post()` |
| `p_updatedAt` | `updatedAt` (`PostEntity`; `updateAt` until 58cfcf4) | `post()` |
| `pc_id`, `pc_text`, `pc_publishedAt` | `id`, `text`, `publishedAt` (`PostCommentEntity`) | `postComment()` |
| `pc_u_id`, `pc_p_id` | `userId`, `postId` (`PostCommentEntity`; `PostCommentRow` adds `userLogin` from `u_login`) | `postComment()` |
| `t_id`, `t_title` | `id`, `title` (`Tag`) | `tag()` |

- **Consistency.** All 32 mapped columns follow the rule since phase 3 (owner decision 3): `p_updatedAt` was mapped to `updateAt` (also in the DTO `Post`) until 58cfcf4, and `u_passwordHash` to `hashPassword` until db019ab. The JSPs never referenced either property.

**From entity to DTO.**
- Shared properties keep their names: `id`, `title`, `slug`, `content`, `published`, `createdAt`, `updatedAt`, `email`, `login`, `text`, `publishedAt`, `userLogin`.
- Foreign-key ids are replaced:
  - `PostEntity.userId` → `Post.userLogin`;
  - `categoryId` → `Post.category` (a `Category`);
  - `UserEntity.userInfoId` → `User.userInfo` (a `UserInfo`);
  - `UserEntity.userRoleId` → `User.userRole`. Here `userRole` is a `String` with the role name (`User.java:14`), not the `UserRole` class.
- Collections are plural nouns: `tags`, `comments`, `posts` (`Post.java:25,27`, `User.java:16`). A `List<PostComment>` is named `comments`, not `postComments`. On develop `Post.tags` holds tag titles, not `Tag` objects.

**How code refers to columns.**
- All 9 column references in criteria queries go through `table.getColumn("<column>")` (e.g. `PostRepositoryImpl.java:44`).
- The 11 raw SQL statements spell table and column names inline (`PostRepositoryImpl.java:55-57,68-69,80,90-92,102-104,114-115`, `PostCommentRepositoryImpl.java:71-72`, `TagRepositoryImpl.java:41-42,52,74,84`).

## 6. Build and project-wide names

*Line numbers refer to the current POM (after phase 2); on develop (28e5c76) the final name, server id and context path were at `pom.xml:79,87,88`.*

- **Maven coordinates.** `groupId` is `by.bsuir`, `artifactId` is `blog`, `version` is `1.0-SNAPSHOT` and `packaging` is `war` (`pom.xml:3-6`). The `<name>` is the archetype default, `Blog Maven Webapp` (`pom.xml:7`).
- **Version properties (phase 0).** Shared versions are properties named `<library>.version`: `log4j.version`, `junit.version`, `tomcat.version` (`pom.xml:16-19`).
- **`blog` everywhere.** The final name is `blog` (`pom.xml:111`), and the context path is `/blog` for Cargo (`pom.xml:188`; the Tomcat plugin, which also named it, was removed in phase 6 part 1). The same word is:
  - the database name (`create.sql:24-29`, `db.properties:20`);
  - the application's database account (`create.sql:38-39`, `db.properties:22`; 561d1c0);
  - the redirect literal `"/blog"` in actions (8 times, plus `"/blog/controller?action=login"` once; section 4.4);
  - the TLD short name and taglib prefix;
  - the message-key prefix `blog.`;
  - the bundle basename `Blog-messages`;
  - the metadata registry name `BlogMetadata`;
  - the Log4j appender `BlogFileAppender` (`log4j2.xml:11`, develop) and, since a8cdd0b, its file `blog.log` in Tomcat's `logs` directory (falling back to `<java.io.tmpdir>/blog/logs`, `log4j2.xml:5,11`);
  - the prefix `BLOG_DB_` of the database environment variables (section 5.2).
- **Deploy server id.** The Tomcat server id is `tomcatserver` (`pom.xml:204`). Since phase 6 part 1 Cargo reads it (`cargo.server.settings`), in the Cargo execution `manager` (named after the Tomcat application it talks to; `cargo:redeploy@manager`), whose address is the property `tomcat.manager.url`; the Tomcat plugin and its `<path>` are gone (6e6f33c).
- **Compose (phase 0).** The MySQL service is `db` and its volume `blog-db-data` (`compose.yaml:16,24`).
- **`src/main/sql` (phase 2, 30f3756).** `create.sql` lives in a directory named after the file type, beside `java`, `resources` and `webapp`, so that Maven does not package it.

## 7. Language, vocabulary, comments and tests

- **Language.** All identifiers, file names and comments are in English. Cyrillic appears only in `Blog-messages_ru.properties` and in seed post content in `create.sql`.
- **Comments.** On develop the production Java code had 2 comments: the IDE stub `// TODO Auto-generated method stub` (`WritePostAction.java:35`) and the Javadoc stub `/** PostEntity */` (`PostEntity.java:6-8`). Both are still there. Phases 1 and 2 added explanatory comments to the code they wrote or changed: the production Java code now has 47 Javadoc comments and 26 line comments, in 27 files. They follow one style: a Javadoc of one or a few full sentences on a class, interface method or helper saying what it is for or why (`PersistenceListener.java:20-33`, `ConnectionPool.java:16-22`), and a line comment that explains a non-obvious decision rather than restating the code (`LoginAction.java:66`, `ConnectionPoolFactory.java:67-68`). The phase 0 POM, `compose.yaml`, `db.properties`, `create.sql`, `web.xml` and the tests use short explanatory comments of the same kind.
- **Domain vocabulary.** These words have a fixed meaning in names:

  | Word | Means | Seen in |
  |---|---|---|
  | `login` (noun) | The user's handle | `u_login`, `User.login`, session `login`, `userLogin` |
  | `login` (verb) / `authenticate` | Logging in | `LoginAction`, `blog.login`; `UserService.authenticate` |
  | `signup` / `register` | Registration | `SignUpAction`, `signUp.jsp`, `blog.signup` (Russian value "Регистрация"); `UserService.register` (`UserService.java:37`). On develop `signin` / `registrate`; renamed in 7cd9bab and b4472f7 |
  | `slug` | URL key of a post or category | `p_slug`, `c_slug`, `postSlug` |
  | `title` | Display name of a post, category or tag | `p_title`, `c_title`, `t_title` |
  | `content` / `text` | Body of a post / body of a comment | `p_content`, `pc_text` |
  | `info` / `role` | User profile row / user role | `user_info`, `user_role` |
  | `taken` | Already used by another account | `EmailTakenException`, `LoginTakenException`, `blog.emailtaken`, `blog.logintaken` (f291ff4) |
  | `free` / `discard` | Hand a connection back to the pool for reuse / for closing | `ConnectionPool.free`, `ConnectionPool.discard` (cd467cc) |
  | `transaction` / `work` | Several statements that commit or roll back together / the callback run in one | `TransactionManager`, `Transactions.inTransaction(Work)`, `TransactionsImpl` (phase 3) |
  | `duplicate` | A value a unique key already holds in another row; the user-facing word stays `taken` | `DuplicateKeyException` (61abac1) |
  | `content` (of a user) | The posts and comments a user wrote | `UserHasContentException` (ef513b4) |

  Develop's `registrate`, non-standard English for "register", was renamed in b4472f7; `register` is called at `SignUpAction.java:59`.
- **Tests.** Develop has none (`src/test` does not exist there; JUnit 3.8.1 was declared but unused). Phase 0 (commit 96696c2) added 32 JUnit 5 tests in 7 classes, and they set the convention that phases 1 to 3 kept. After phase 3 there are 240 unit-test methods (250 test runs, as one `@ParameterizedTest` runs several times) in 27 `*Test` classes and 78 integration-test methods in 11 `*IT` classes:
  - test classes live in `src/test/java` in the package of the class under test and are named `<ClassUnderTest>Test` for unit tests, which Surefire runs in every build (e.g. `mapper/impl/CriteriaSelectImplTest.java`, `service/impl/PostServiceImplTest.java`), and `<ClassUnderTest>IT` for integration tests on MySQL, which Failsafe runs only with `-Pit` (phase 3, e.g. `repository/impl/PostRepositoryImplIT.java`, `service/impl/UserServiceImplIT.java`). A test of the repository wrapper of transactions has both: `TransactionsImplTest` (on a stub) and `TransactionsImplIT` (on MySQL);
  - one exception: `MessageBundlesTest` (6197baa) tests the two `.properties` bundles, not a class, and sits in the root package `by.bsuir.blog`; `CompositionRootTest` is there because `CompositionRoot` is;
  - classes and methods are package-private, annotated `@Test`; methods that implement an interface inside a test (`QueryExecutorImplTest`'s `RecordingPool`, `FakeConnectionFactory.connect`) are `public` as Java requires;
  - method names are `test<Behaviour>` in camelCase, phrased as a sentence about the behaviour (`testClausesComeOutInSqlOrderWhateverTheCallOrder`, `testSignUpThatFailsAfterTheInfoRowLeavesNoRowBehind`), all of them;
  - test fixtures are named after what they model, not after the test: `Book` and `BookMetadata` in `src/test/java/by/bsuir/blog/mapper`;
  - test doubles shared by several tests are top-level `final` classes named `Fake<Interface>`. Those used only inside one package are package-private: `FakeConnection` and `FakeConnectionFactory` in `mapper/impl` (fa53cb2). The in-memory repositories in `src/test/java/by/bsuir/blog/repository/` are **public** (b97259d), because the service tests in `service/impl` and an action test in `action/impl` use them: `FakeBaseRepository` (abstract) and `FakeUserRepository`, `FakePostRepository`, …, one per repository interface, plus `FakeTransactions` (phase 3). Doubles used by one test class are private nested classes named after their role: `RecordingPool` (`QueryExecutorImplTest.java:43`), `Borrower` (`ConnectionPoolImplTest.java:47`), `StubTransactionManager` (`TransactionsImplTest`);
  - test helpers shared by the integration tests are public classes in the same `repository` test package, named after what they provide: `IntegrationDatabase` (the reloaded database and a pool on it, phase 3) and `Failing` (a repository whose given method fails, used as `Failing.on(TagRepository.class, tags, "addPostTag", 2)`);
  - test resources are named `<main resource>-test`: `log4j2-test.xml` (a8cdd0b, which Log4j picks up before `log4j2.xml`) and `pool-factory-test.properties`. The integration tests' database is the Compose service `db-it` and the Maven profile `it`, whose port property is `it.db.port`;
  - since phase 6 part 1 the tests run on JUnit 6 (8cb2634); the Jupiter API, and so every name above, is unchanged. `MessageBundlesTest.testBundlesAreAscii` and `testRussianTextSurvivesJava8Decoding` became `testBundlesAreUtf8WithoutEscapes` and `testRussianTextIsReadAsUtf8` (058bcba);
  - **Recommendation:** keep the `test` prefix for consistency with these tests. JUnit 5 finds tests by `@Test`, so the prefix is now a convention only (JUnit 3 needed it), and dropping it would be equally valid if done everywhere at once.
- **Commits.** Develop has 35 commits. All are short lowercase phrases without a prefix or issue number, and 34 are imperative ("add AuthenticationFilter", "map latestpost to DefaultAction"); one is a fragment ("not used"). The commits on `finish-blog` since then use a Conventional-Commits type prefix (`docs:`, `build:`, `test:`); since phase 1 most also name a scope (`fix(auth):`, `feat(pool):`, `docs(review):`; 40 of the 49 commits on `finish-blog` after develop when this was counted).

## 8. Consolidated inconsistencies

Each row is a place where the code disagrees with itself, first recorded on develop and updated for the code after phase 2. The "Dominant" column gives the majority pattern, which is the default for new code. Rows that develop resolved are kept, marked **Resolved on develop**, and rows that phase 1 or 2 resolved are marked **Resolved in** with the commit, so that the ids stay stable; new rows continue each table's numbering.

### 8.1 Types and packages

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| T1 | Plural package name | `entities` | Singular (9 of 10 layer packages) |
| T2 | Interface named `Abstract…` | `AbstractQuery.java:3` | `Abstract` marks abstract classes (4) |
| T3 | Abstract class without `Abstract`; same name also nested | `StatementPatternComparator.java:7`, `AbstractRoot.java:45` | `Abstract` prefix |
| T4 | Implementation outside `impl/` | `BlogMetadata.java:23`, `AbstractBaseRepository.java:19` | Implementations in `impl/` |
| T5 | Plural utility name; a factory in `util` | `QueryUtils.java:5`; `ConnectionPoolFactory.java:31` | `<Concern>Util` (2) |
| T6 | `MapperException` is not the superclass of mapper exceptions; mapper exceptions have four different superclasses, two unchecked | `mapper/exception/*` | — |
| T7 | Exceptions declared but never used | `AuthenticationException`, `EntityManagerException`, `TypedQueryException` | — |
| T8 | Mapper types share names with JDK types, forcing a fully qualified name | `Statement` vs `java.sql.Statement` (`QueryExecutorImpl.java:92`); also `Field`, `Constructor`, `Predicate`, `Entry` | — |

### 8.2 Methods

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| M1 | Singleton accessor `newInstance` instead of `getInstance` | **Changed in phase 3**: the 27 `getInstance` singletons are gone (constructor injection, §3.1); the mapper's three cached `newInstance` factories remain | — |
| M2 | Static factory `getCriteria` vs `criteria` | `CriteriaInsertImpl.java:20` | `criteria` (3) |
| M3 | Repository finder verb `find…` | **Resolved on develop**: the three `find…` methods became `getBy…` (`PostCommentRepository.java:11-15`) | `get…` (17 of 17) |
| M4 | List finders with and without `All` | **Resolved on develop** (no custom finder uses `All`). What remains: `getBy<Column>` returns an `Optional` in 7 methods and a `List` in 7, so the name does not tell the result size (section 3.3) | — |
| M5 | Service finder with a verb | **Resolved on develop**, the other way round: every service finder now starts with `get` (14 of 14). What remains: 8 list finders have singular names (`getLatestPost`, `getTagPost`, `getCategoryPost`, `getUserPost`, `getPublishedUserPost`, `PostService.java:14-24`; `getPostComment`, `getPostUserComment`, `PostCommentService.java:11,13`; `getPostTag`, `TagService.java:13`) | — |
| M6 | Service insert named `add` | `TagService.addPostTag` (`TagService.java:15`) | `save` (6) |
| M7 | Service `save` returns a value | `UserInfoService.java:13` (`long`), the overload `TagService.java:19` (`Optional<Tag>`, develop). `UserService.save` returned `boolean` on develop; `void` since f291ff4 | `void` (5) |
| M8 | `delete` parameter: `id` instead of `<noun>Id`; a `User` object named `id` | `UserInfoService.java:17`; `UserService.java:43` | `long <noun>Id` (4) |
| M9 | Converter without `To` | `convertPostCommentEntity` (`PostCommentServiceImpl.java:81`) | `convertTo<Type>` (5) |
| M10 | Validator polarity: name states the failing condition | `isZeroOrLess`, `isZeroLength` (`ValidationUtil.java:21,26`) | Name states the passing condition (4 of 6) |
| M11 | Non-idiomatic API words | `isPresented` (`ValidationUtil.java:16`). `registrate` was renamed `register` in b4472f7 | — |
| M12 | Mapper accessors with `get` | `getConnection`, `getSingleResult`, `getResultList`, `getColumn` | Bare noun (18) |
| M13 | Interface and implementation parameter names differ | `UserService.java:43` / `UserServiceImpl.java:212`; `PostCommentService.java:16,18,20` / `PostCommentServiceImpl.java:90,100,126`; `TagService.java:15` / `TagServiceImpl.java:89`; `EntityManager.java:12-18` / `EntityManagerImpl.java:70,85,100`; `CriteriaSelect.java:10` / `CriteriaSelectImpl.java:88` | Same name |
| M14 | Field `generatedKeys` behind method `generatedKey()` | `QueryExecutorImpl.java:192`, `Query.java:5` | — |
| M15 | Setter parameter differs from the field | `PostComment.setUserLogin(String login)` (`PostComment.java:46`) | Same name (54 of 55) |
| M16 | `toString` labels differ from field names | `PostEntity.java:112`, `PostComment.java:52`, `UserInfo.java:48` (develop fixed `Post.java`) | — |
| M17 | The `is` prefix means "throws unless" in `ValidationUtil`'s public checks but "returns whether" in boolean methods; phases 1 and 2 added six of the latter | `ValidationUtil.isValidLogin` (`ValidationUtil.java:48`) vs `isBlank` (`:58`), `ConnectionPoolImpl.isExpired`, `isValid` (`ConnectionPoolImpl.java:148,152`), `QueryExecutorImpl.isConnectionBroken` (`QueryExecutorImpl.java:140`); also the getters `isPublished` and `Field.isNull()` | — (6 throwing checks, 10 boolean methods) |

### 8.3 Fields, constants and locals

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| F1 | `final static` modifier order | `ActionFactoryImpl.java:16-17`; `table` in `CategoryMetadata.java:16`, `PostEntityMetadata.java:17`, `TagMetadata.java:16`, `UserEntityMetadata.java:16`, `UserInfoMetadata.java:17`, `UserRoleMetadata.java:16` | `static final` (60 vs 8) |
| F2 | UPPER_SNAKE constants that are not `final` | **Resolved on develop**: the parameter names moved into the `Action` interface, where they are implicitly `static final` (`Action.java:10-23`) | `final` (all) |
| F3 | lowerCamel `static final` constants | `table`, `idField`, `fields`, `col` in all 7 `*Metadata`; `BlogMetadata.java:28` | UPPER_SNAKE outside `metadata` |
| F4 | `_PARAM` suffix on parameter constants | `EMAIL_PARAM`, `PASSWD_PARAM`, `LOGIN_PARAM`, `SLUG_PARAM` (`Action.java:10-12,23`) | No suffix (10 vs 4) |
| F5 | Constant name disagrees with its value | `CATEGORY_SLUG = "category"`, `TAG_TITLE = "tag"`, `PASSWD_PARAM = "password"`, `SLUG_PARAM = "postSlug"`, and the seven `POST_*`/`COMMENT_CONTENT` form constants (`Action.java:11,14-23`) | No majority on develop (section 3.6); **Recommendation:** name = UPPER_SNAKE of the value |
| F6 | Java property disagrees with its column | **Resolved in phase 3** (58cfcf4, db019ab): was `updateAt` ↔ `p_updatedAt` (`PostEntity.java:20`, `Post.java:19`, `PostEntityMetadata.java:34`); `hashPassword` ↔ `u_passwordHash` (`UserEntity.java:11`, `User.java:12`, `UserEntityMetadata.java:28`) | Column minus prefix (30 of 32) |
| F7 | `User.userRole` is a `String`, while `UserRole` is a class | `User.java:14` | — |
| F8 | Singleton field not named `instance` | **No longer applicable** since phase 3: the singleton fields are gone (`BlogMetadata`'s `appMetadata` too) | — |
| F9 | Dependency field not named after its type | `Controller.java:24` (`factory`), `EntityManagerFactoryImpl.java:13`, `QueryExecutorImpl.java:53` and `PersistenceListener.java:44` (`pool`) | lowerCamel type name (34) |
| F10 | Boolean field or parameter with `is` | `DefaultField.java:13,18` (`isNull`, `isDefault`); the parameter `isDefault` is stored in `isNull` | No `is` on fields (`published`, `waitIfBusy`, `closed`) |
| F11 | `Class` parameter names | `entityClass` (`AbstractBaseRepository.java:38`) | `clazz` (3) |
| F12 | Misspelled local | `actParametr` (`ActionFactoryImpl.java:59`) | — |
| F13 | Same role, different local names | `val` vs `vals` (`PostCommentRepositoryImpl.java:67` / `TagRepositoryImpl.java:72,82`); `Optional` locals named after the content (`user`, `post` in actions) or with a type-letter prefix (`eOptional`, `cOptional`, `oTag`: `PostServiceImpl.java:160`, `SendPostAction.java:77`, `TagServiceImpl.java:96`). (Main's `entity` vs `obj` pair is gone; `obj` remains at `UserRepositoryImpl.java:39,55`.) | Named after the content |
| F14 | Local named for the wrong thing | `categoryTitle` holds a slug (`RelatedPostAction.java:49`, `PostService.java:18`, `PostServiceImpl.java:288-293`); `locale` holds `language` (`LocaleFilter.java:36`); `tag` holds a collection (`SendPostAction.java:84`, `PostServiceImpl.java:234`, `TagServiceImpl.java:89`); `wait` holds `waitIfBusy` (`ConnectionPoolFactory.java:60`, phase 2) | — |
| F15 | `passwd` vs `password` | `passwd` in all 13 plain-text declarations; `password` in method names, form field name, `passwordHash` (`hashPassword` until db019ab) | `passwd` for values, `Password` in method names |
| F16 | Two constants with the same value (develop) | `CATEGORY_SLUG`/`POST_CATEGORY` = `"category"`, `TAG_TITLE`/`POST_TAG` = `"tag"` (`Action.java:14-15,19,21`) | One constant per parameter |
| F17 | IDE-generated parameter names (develop) | **Gone in phase 4**: `arg0`, `arg1`, `arg2` were in `AuthenticationFilter.java:19`, which was deleted (26bfc0b) | `request`/`response` (or `req`/`resp` before the cast) |
| F18 | The untyped filter parameters have two names (phase 1) | `request`/`response` in `EncodingFilter.java:25`, which never casts them; `req`/`resp` in `LocaleFilter.java:23`, which keeps `request`/`response` for the cast values | — (1 and 1) |

### 8.4 Web

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| W1 | `action` value not lowerCamel of the class stem | The alias `latestPost` for `DefaultAction` (`navbar.jspf:5`). Develop's `signin` for `SignInAction` was resolved in 7cd9bab (`signUp` for `SignUpAction`) | lowerCamel (12 of 13) |
| W2 | Linked action values without a class | **Resolved in 60910d8**: the `changeSettings` link (`navbar.jspf:42`) is inside a JSP comment until the action exists, and since 04bddb2 any unknown value answers 404. (Main's `latestPost` is now registered, and its classless `JoinAction` is gone.) | — |
| W3 | View name differs from the action value | `WritePostAction` → `postWrite.jsp` (`WritePostAction.java:36`) | View = action value (7 of 8) |
| W4 | snake_case attribute names | `login_failure`, `signup_failure`, `write_failure`, `comment_failure` (phase 4), `failure_message`; the misspelt `write_faqilure` was removed in phase 4 (d674fb4) (section 4.3) | lowerCamel for all other attributes and parameters |
| W5 | Session attribute name mismatch | **Resolved in 033e0f1**: develop's `SignInAction` checked `userLogin` while the key set is `login`; `SignUpAction.java:44` checks `LOGIN_PARAM`. (Main's mismatch at `LoginAction`, which checked `email`, is gone.) | `login` |
| W6 | Request parameter named for the entity, not the value it carries | `category` (a slug), `tag` (a title) (`Action.java:14-15`) | `postSlug` style |
| W7 | Input id differs from name; wrong `label for`; empty ids | `login.jsp:30`, `signUp.jsp:33`; `signUp.jsp:26`; `postWrite.jsp:48,51` | id = field purpose |
| W8 | Anchor class without `-link` | `post-readmore` (`post.jspf:54`) | `-link` (25 of 26) |
| W9 | Link class block differs from its container | `user-tabs-link` in `user-card-tabs` (`userDetail.jspf:10-14`) | — |
| W10 | Classes used without a CSS rule (20); a CSS class no longer used (`form-language`, `login.css:44`) | e.g. `post-content`, `post-title`, `comment-text`, `post-slug` | — |
| W11 | Link to a stylesheet that does not exist | **Resolved in 0ac36f1**: develop's `base.tag` linked `css/style.css` | `main.css`, `login.css` |
| W12 | Fragment named in the singular but renders a list | `post.jspf`, `tag.jspf` | — |
| W13 | Form field and action parameter disagree (develop) | **Resolved in 033e0f1**: the sign-up form sends `login` (`signUp.jsp:29`) and `SignUpAction.java:54` reads `login`; on develop the action read `userLogin` | Same name on both sides |
| W14 | Parameter naming styles mixed (develop) | `comment-content` is kebab-case (`postDetail.jsp:59`); the editor's `title`, `content`, `slug`, `tag`, `type` drop the owner prefix while the post page uses `postSlug` | lowerCamel, owner prefix where ambiguous |
| W15 | `failure_message` holds a message key in some actions and English text in others (phase 1) | Message keys in `LoginAction.java:68` and `SignUpAction.java:78` (4868ab0, f291ff4), which the pages print with `fmt:message`; English text in `SendPostAction.java:80,95` and `SendCommentAction.java:55`, which no page prints | — (2 and 2) |

### 8.5 Resources and data

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| R1 | camelCase message key | `blog.userLogin` (`messages_en:14`, `messages_ru:16`) | lowercase (42 of 43) |
| R2 | Abbreviated message keys | `blog.wpost`, `blog.profsettings`, `blog.passwd` (`messages_en:9,10,15`) | Whole words |
| R3 | Unused message keys | **Resolved on develop**: the log-in and sign-up labels now use `blog.email` and `blog.userLogin` | — |
| R4 | Reference column that is not an id and has no foreign key | **Resolved in phase 7 part 2** (dcaea14): `pc_u_login` became `pc_u_id` with a `FOREIGN KEY` | `<p>_<t>_id` with `FOREIGN KEY` (8) |
| R5 | Seed-comment wording | `-- comment table` (`create.sql:187`), `-- post_tag` (`:222`) | `-- <table> table` |
| R6 | Column names spelled inline instead of via `getColumn` | 11 raw SQL statements (section 5.4) | Neither: 11 raw vs 9 `getColumn` references on develop |
| R7 | Message keys used but defined in neither bundle (develop) | **Resolved in 6197baa**: the 13 keys exist in both bundles, and `MessageBundlesTest` checks that every key used is defined (section 5.1) | Every key in both bundles |

## 9. Corrections to the other docs (applied)

This section listed seven places where `CLAUDE.md`, `doc/arch.md` and `doc/review.md` disagreed with the code on names. All were applied during the reconciliation with develop on 2026-11-16:
- **Exception hierarchy** (`CLAUDE.md`, `doc/arch.md` §2): both now say that `MapperException` → `RepositoryException` → `ServiceException` is a wrapping chain, not inheritance, that two mapper exceptions are unchecked, and that 6 of the 7 repositories (all but `UserInfoRepository`, since develop added `CategoryRepositoryException`) have their own exception.
- **`DefaultField` arguments** (`CLAUDE.md`, `doc/arch.md` §5): both now note that the "nullable" argument is named `isDefault` and stored as `isNull`.
- **Column references** (`CLAUDE.md`, `doc/review.md` A-section note on SQL injection): `getColumn` is described as applying to criteria queries only; raw SQL spells names inline.
- **Package layout** (`CLAUDE.md`): the exceptions `BlogMetadata`, `AbstractBaseRepository` and the `metadata/impl` tables are named.
- **Foreign-key ids in entities** (`CLAUDE.md`): `PostCommentEntity`'s `userLogin` was named as the exception until phase 7 part 2; now it has `userId` like the others.
- **Connection pool fields** (`doc/arch.md` §5): now `availableConnections` and `busyConnections`.
- **Dependency wiring** (`CLAUDE.md`): `new AuthenticationUtilImpl()` and the `newInstance()` singletons are named as exceptions.
