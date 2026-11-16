# Naming conventions: Blog (`by.bsuir:blog`)

*Derived from the code on 2026-11-16; describes current practice, not a target style.*

This document records how things are named in the code today, so that new code can be named the same way. It covers Java, the web tier, resources, the database and the build. Where the code disagrees with itself, both patterns and their counts are given. The dominant pattern is the default for new code. Recommendations appear only where the code gives no clear answer, and they are labelled **Recommendation**. Section 8 lists every inconsistency in one place, and section 9 lists where `CLAUDE.md` and the other docs disagree with the code on names.

**Path conventions.**
- Java files are cited by file name only. All 138 Java file names are unique; they live under `src/main/java/by/bsuir/blog/`.
- `pages/`, `fragment/`, `tags/` and `tld/` mean `src/main/webapp/WEB-INF/pages/`, `.../fragment/`, `.../tags/template/` and `.../tld/`. `web.xml` is `src/main/webapp/WEB-INF/web.xml`.
- `css/` and `index.jsp` are under `src/main/webapp/`.
- `messages_en` and `messages_ru` mean `src/main/resources/Blog-messages_en.properties` and `..._ru.properties`. `create.sql` and `db.properties` are in `src/main/resources/`.

**How the counts were made.** Every count comes from grep (or a read) over all 138 Java files and all web, resource and build files. Nothing is a sample unless the text says so.

## 1. Quick reference

| To name a new… | Do this | Example |
|---|---|---|
| Java package | `by.bsuir.blog.<layer>`, one lowercase singular word; subpackages `impl`, `exception`, `util` | `by.bsuir.blog.service.impl` |
| Service / repository interface | `<Noun>Service`, `<Noun>Repository` in the layer root; `<Noun>` is the domain name without `Entity` | `PostService`, `PostRepository` |
| Implementation of a one-impl interface | `<Interface>Impl` in the sibling `impl/` package | `PostServiceImpl`, `CriteriaBuilderImpl` |
| Action | `<ActionValue>Action` in `action/impl`, registered in `ActionFactoryImpl` under the lower-cased stem | `PostDetailAction` → `"postdetail"` |
| Row class with foreign-key ids | `<Noun>Entity` in `entities` | `PostEntity` |
| View object, or simple table type | Plain noun in `dto` | `Post`, `Tag` |
| Table metadata | `<PersistedClass>Metadata` in `metadata/impl`, registered in `BlogMetadata` | `PostEntityMetadata`, `TagMetadata` |
| Exception | `<ThrowingType>Exception` in the layer's `exception/` package, extending the layer base | `PostServiceException extends ServiceException` |
| Exception constructors | The five standard `Exception` constructors, nothing else | any file in `*/exception/` |
| Static helper class | `<Concern>Util` | `ValidationUtil` |
| Singleton | `private static <Interface> instance;` + `public static <Interface> getInstance()` + private constructor | `PostServiceImpl.java:32-43` |
| Dependency field | `private final <Interface> <interfaceInLowerCamel>;` | `private final PostRepository postRepository;` |
| Service CRUD | `save`, `update`, `delete(long <noun>Id)`, `get(long <noun>Id)`, `getAll()` | `CategoryService.java:10-18` |
| Service finder | Verbless noun phrase: `<result>By<Key>` for one result, `<filter><Result>` for a list | `postBySlug`, `userPost` |
| Repository CRUD | Inherited: `add`, `update`, `find`, `remove`, `removeById`, `getAll` | `BaseRepository.java:11-21` |
| Repository finder | `getBy<Column>` (single result, `Optional`) or `getAllBy<Column>` (list) | `getBySlug`, `getAllByPostId` |
| Entity/DTO converter | `private <Target> convertTo<Target>(<Source>)` | `convertToPostEntity` |
| Input check | `ValidationUtil.is<Condition>(value)`, returns `void`, throws `ValidationException` | `isValidLogin` |
| Bean property | `private` field + `getX`/`setX`; boolean field `x` with `isX()` | `published` / `isPublished()` |
| Constant | `private static final UPPER_SNAKE` | `HASHING_ROUNDS` |
| Request-parameter constant | `UPPER_SNAKE` form of the parameter name | `POST_SLUG = "postSlug"` |
| Generic type parameter | `T` for the entity or value type, `U` for the owning bean | `Field<U, T>` |
| `action` value in a JSP | lowerCamel form of the action class stem | `postDetail` |
| Request parameter | lowerCamel; prefix with the owner noun when the bare word is ambiguous | `postSlug`, `userLogin` |
| Request attribute | lowerCamel noun of the DTO; plural for lists | `post`, `posts`, `user` |
| Error-flag request attribute | `<action>_failure` | `login_failure` |
| Session attribute | One lowercase word | `login`, `lang`, `latest` |
| Page view | `/WEB-INF/pages/<actionValue>.jsp` | `pages/userProfile.jsp` |
| Fragment | `/WEB-INF/fragment/<component>.jspf`, lowerCamel | `fragment/userDetail.jspf` |
| Tag file | `/WEB-INF/tags/template/<name>.tag`, used as `<template:name>`; attributes lowerCamel | `base.tag`, `htmlTitle` |
| Stylesheet | `css/<page>.css`, one lowercase word | `css/main.css` |
| CSS class | kebab-case, `<block>-<part>[-<subpart>]`; link classes end in `-link`; selectors element-qualified; no ids | `post-content-title`, `a.nav-link` |
| Message key | `blog.<lowercaseword>`, added to both bundles | `blog.comments` |
| `db.properties` key | lowerCamel, equal to the `ConnectionPoolImpl` constructor parameter it feeds | `maxConnections` |
| Table | Singular snake_case; link table `<a>_<b>` | `post_comment`, `post_tag` |
| Column | `<tablePrefix>_<camelCaseName>`; prefix = initials of the table name | `p_publishedAt` |
| Primary key | `<prefix>_id` | `pc_id` |
| Foreign key | `<prefix>_<targetPrefix>_<targetColumn>` | `p_u_id` → `user.u_id` |
| Timestamp column | `<prefix>_<pastParticiple>At`, `DATETIME` | `p_createdAt` |
| Boolean column | `<prefix>_<adjective>`, `TINYINT(1)`, no `is` | `p_published` |
| Java property for a column | Drop the prefix; a foreign key becomes `<target>Id`; the metadata map key is the full column name | `p_c_id` → `categoryId` |

## 2. Java types and packages

### 2.1 Packages

- **Rule.** The root package is `by.bsuir.blog`, which is the Maven `groupId` plus `artifactId` (`pom.xml:3-4`). Below it there is one package per layer or concern, named with one lowercase word: `action`, `controller`, `dto`, `entities`, `filter`, `mapper`, `metadata`, `repository`, `service`.
- **Subpackages.** Only three names are used:

  | Subpackage | Holds | Present in |
  |---|---|---|
  | `impl` | Implementations | `action`, `mapper`, `metadata`, `repository`, `service`, `service/util` |
  | `exception` | That layer's exception classes | `mapper`, `repository`, `service` |
  | `util` | Static helpers and small factories | `mapper`, `service` |

- **Consistency.** Every package declaration matches its directory (checked for all 138 files). There are no enums and no annotation types.
- **Deviation.** 8 of the 9 layer packages have singular names. `entities` is plural, while its sibling is `dto`.

### 2.2 Interfaces and implementations

- **Rule.** An interface that has one implementation lives in the package root. Its implementation is named `<Interface>Impl` and lives in the sibling `impl/` package.
  - Examples: `PostService` / `service/impl/PostServiceImpl`, `TagRepository` / `repository/impl/TagRepositoryImpl`, `CriteriaBuilder` / `mapper/impl/CriteriaBuilderImpl`.
  - Count: 28 top-level `*Impl` classes (`action/impl` 1, `mapper/impl` 13, `repository/impl` 7, `service/impl` 6, `service/util/impl` 1). Two more are nested: `QueryImpl` and `TypedQueryImpl` (`QueryExecutorImpl.java:140,152`).
- **Interfaces with many implementations** get role-based names, and their implementations do not use `Impl`:

  | Interface | Implementations named | Count |
  |---|---|---|
  | `Action` | `<Name>Action` | 12 |
  | `mapper.Table` | `<PersistedClass>Metadata` | 7 |
  | `mapper.Field` | `DefaultField` | 1 |
  | `mapper.Metadata` | `BlogMetadata` (application name prefix) | 1 |
  | `BaseRepository` | `AbstractBaseRepository`, plus the 7 repository interfaces that extend it | 1 + 7 |

- **No prefixes.** No interface uses an `I` prefix. Super-interfaces use `Base`: `BaseRepository`, `BaseQuery`.
- **Abstract classes** take the `Abstract` prefix: `AbstractBaseRepository`, `AbstractCommonQuery`, `AbstractQueryImpl`, `AbstractRoot`.
- **Deviations.**
  - `mapper/AbstractQuery.java:3` is an *interface* with the `Abstract` prefix.
  - `StatementPatternComparator.java:7` is an abstract class without the prefix. A second, nested class of the same name exists at `AbstractRoot.java:45`, and the four criteria classes use the nested one.
  - Two implementation classes sit outside `impl/`: `BlogMetadata` (`metadata/BlogMetadata.java:23`, implements `mapper.Metadata`) and `AbstractBaseRepository` (`repository/AbstractBaseRepository.java:20`).
  - The `Table` implementations in `metadata/impl` implement an interface from a different package (`mapper`), so "interface in the package root" does not hold for them.

### 2.3 Classes per layer

| Layer | Pattern | Examples | Count | Deviations |
|---|---|---|---|---|
| Controller | `Controller` (the one servlet) | `Controller.java:16` | 1 | — |
| Filter | `<Concern>Filter` | `LocaleFilter.java:17` | 1 | — |
| Actions | `<Stem>Action`; the stem is either noun-first (`PostDetail`, `UserProfile`, `RelatedPost`) or verb-first (`WritePost`, `SendPost`, `Login`, `SignIn`, `Join`) | `PostDetailAction`, `WritePostAction` | 12 + `ActionFactory`/`ActionFactoryImpl` | `DefaultAction` is the fallback for an empty value. `JoinAction` is not registered (section 4.1). |
| Services | `<Noun>Service` / `<Noun>ServiceImpl` | `UserService`, `UserServiceImpl` | 6 | — |
| Repositories | `<Noun>Repository` / `<Noun>RepositoryImpl` | `TagRepository`, `TagRepositoryImpl` | 7, plus `BaseRepository`, `AbstractBaseRepository` | — |
| Metadata | `<PersistedClass>Metadata`; the persisted class's simple name is kept whole, so entity-backed ones end in `EntityMetadata` | `PostEntityMetadata`, `CategoryMetadata` | 7 | — |
| Entities | `<Noun>Entity` in `entities` | `PostEntity`, `UserEntity`, `PostCommentEntity` | 3 | — |
| DTOs | Plain domain noun in `dto` | `Post`, `User`, `PostComment`, `Category`, `Tag`, `UserInfo`, `UserRole` | 7 | — |
| Utilities | `<Concern>Util` | `ValidationUtil`, `AuthenticationUtil` (+ `AuthenticationUtilImpl`) | 2 | `QueryUtils.java:5` is plural. `ConnectionPoolFactory.java:12` sits in `mapper/util` but is named as a factory. |
| Mapper | Types are named after the JPA / JDBC concept they imitate (section 2.4) | `EntityManager`, `CriteriaSelect`, `TypedQuery` | 23 in `mapper`, 16 in `mapper/impl` | — |

**Domain nouns.** The seven nouns are `Post`, `User`, `PostComment`, `Category`, `Tag`, `UserInfo` and `UserRole`. Service, repository and exception names use the bare noun (`PostRepository`, not `PostEntityRepository`), even when the persisted type is the entity (`PostRepository extends BaseRepository<PostEntity>`, `PostRepository.java:9-10`). Only metadata classes include `Entity`.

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
- **Name clash.** `mapper.Statement` clashes with `java.sql.Statement`, so `QueryExecutorImpl.java:99` has to write `java.sql.Statement.RETURN_GENERATED_KEYS` in full.

### 2.5 Exceptions

- **Rule.** An exception is named `<ThrowingType>Exception` after the interface or class that throws it, and lives in that layer's `exception/` package.
  - Examples: `PostServiceException`, `UserRepositoryException`, `CriteriaSelectException`, `QueryExecutorException`, `ConnectionPoolFactoryException`.
  - Each layer has a base named after the layer: `ServiceException`, `RepositoryException`, `MapperException`.
- **Template.** All 30 exception classes (service 9, repository 6, mapper 15) declare exactly the five standard constructors: `()`, `(String message)`, `(Throwable cause)`, `(String message, Throwable cause)`, `(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace)`. None declares a `serialVersionUID`, and none lives outside an `exception/` package.
- **Hierarchy.**

  | Package | Superclass | Classes |
  |---|---|---|
  | `service/exception` | `ServiceException` | `CategoryServiceException`, `PostCommentServiceException`, `PostServiceException`, `TagServiceException`, `UserInfoServiceException`, `UserServiceException` (6 of 6 services) |
  | `service/exception` | `Exception` | `ServiceException`, `ValidationException`, `AuthenticationException` |
  | `repository/exception` | `RepositoryException` | `PostCommentRepositoryException`, `PostRepositoryException`, `TagRepositoryException`, `UserRepositoryException`, `UserRoleRepositoryException` |
  | `repository/exception` | `Exception` | `RepositoryException` |
  | `mapper/exception` | `CriteriaException` | `CriteriaDeleteException`, `CriteriaInsertException`, `CriteriaSelectException`, `CriteriaUpdateException` |
  | `mapper/exception` | `QueryException` | `TypedQueryException` |
  | `mapper/exception` | `RuntimeException` | `CriteriaBuilderException`, `NoSuchColumnException` |
  | `mapper/exception` | `Exception` | `MapperException`, `CriteriaException`, `QueryException`, `ConnectionPoolException`, `ConnectionPoolFactoryException`, `EntityManagerException`, `PredicateException`, `QueryExecutorException` |

- **Per-repository exceptions** exist for exactly the 5 repositories that declare their own methods. `CategoryRepository` and `UserInfoRepository` add no methods and have no exception class; inherited methods throw `RepositoryException` (`BaseRepository.java:11-21`).
- **Deviations from "named after the thrower".**
  - `ValidationException` and `AuthenticationException` are named after a concern, not a type.
  - `NoSuchColumnException` follows the JDK `NoSuch…` style.
  - `MapperException` is named as the mapper base, but no mapper exception extends it; it is only used to wrap others (`EntityManagerImpl.java:79,94`).
  - `AuthenticationException`, `EntityManagerException` and `TypedQueryException` are declared but never referenced.

## 3. Java members

### 3.1 Singletons and factory methods

- **Rule.** A singleton has three parts:
  - a field `private static <Interface> instance;`
  - an accessor `public static <Interface> getInstance()`, whose return type is the interface;
  - a private constructor.
- **Count.** 26 `getInstance()` methods: 12 actions, `ActionFactoryImpl`, 7 repositories and 6 services. Examples: `DefaultAction.java:18-29`, `TagRepositoryImpl.java:17-32`, `UserServiceImpl.java:30-41`.
- **Deviations.**
  - The mapper and metadata singletons use `newInstance` instead: `CriteriaBuilderImpl.java:24`, `EntityManagerFactoryImpl.java:19`, `QueryExecutorImpl.java:29`, `BlogMetadata.java:40`. All four return a cached instance. Meanwhile `Constructor.newInstance()` (`Constructor.java:5`) does create a new object.
  - The singleton field is called `instance` in 29 places. `BlogMetadata.java:26` calls it `appMetadata`. `EntityManagerFactoryImpl.java:11` holds a second lazy singleton named `entityManager`.
  - `AuthenticationUtilImpl` has no accessor; `UserServiceImpl.java:56` creates it with `new`.
- **Other static factories.**
  - Criteria objects come from `criteria(Table)` (`CriteriaSelectImpl.java:24`, `CriteriaDeleteImpl.java:23`, `CriteriaUpdateImpl.java:26`). The fourth is `getCriteria(Table)` (`CriteriaInsertImpl.java:20`).
  - `PredicateImpl.getPredicate(...)` (`PredicateImpl.java:17`).
  - Initialisation methods are named `init…`: `ConnectionPoolFactory.init(fileName)` (`ConnectionPoolFactory.java:13`), `AbstractBaseRepository.initRepository(fileName)` (`AbstractBaseRepository.java:27`).
- **Instance factories** on mapper interfaces use JPA-style `create…` names: `createSelect`, `createInsert`, `createUpdate`, `createDelete` (`CriteriaBuilder.java:5-11`) and seven `createQuery` overloads (`EntityManager.java:12-26`).

### 3.2 CRUD verbs per layer

Each layer is consistent within itself, but the verbs differ between layers:

| Operation | Service (6 interfaces) | Repository (`BaseRepository`) | `EntityManager` |
|---|---|---|---|
| Insert | `save` (6 of 6), e.g. `PostService.java:23` | `add`, returns the generated `long` id (`BaseRepository.java:13`) | `add` (`EntityManager.java:28`) |
| Update | `update` (6 of 6) | `update` (`:17`) | `update` (`:30`) |
| Delete | `delete` (6 of 6) | `remove(T)` / `removeById(Object)` (`:19-21`) | `remove` (`:34`) |
| Read one by id | `get` (`CategoryService.java:12`, `UserInfoService.java:8`) | `find(Object id)`, returns `Optional` (`:15`) | `find` (`:32`) |
| Read all | `getAll` (`PostService.java:11`, `CategoryService.java:10`, `TagService.java:10`) | `getAll` (`:11`) | — |

- **Return types.** Service `save` returns `void` in 5 services. `UserInfoService.save` returns the new `long` id (`UserInfoService.java:10`).
- **Delete parameters.** Service `delete` takes `long <noun>Id` in 4 services (`postId`, `categoryId`, `tagId`, `commentId`), `long id` in `UserInfoService.java:14`, and a `User` object named `id` in `UserService.java:23`.
- **Id types.** Services take ids as `long`; repositories take them as `Object` (8 declarations, e.g. `BaseRepository.java:15,21`, `PostRepository.java:22`).
- **Link-table operations.** These use `add…To…` / `remove…From…` in the repository (`TagRepository.java:13,15`) and `addTag` in the service (`TagService.java:14`). `addTag` is the only service method that uses `add` instead of `save`.
- **Domain operations** use plain verbs: `authenticate` (`UserService.java:9`), `registrate` (`:17`), `changePassword` (`:19`).

### 3.3 Finder names

**Repositories.** 14 custom finders:

| Pattern | Methods | Count |
|---|---|---|
| `getBy<Column>`, single result as `Optional<T>` | `getByTitle`, `getBySlug` (`PostRepository.java:12,14`), `getByEmail`, `getByLogin` (`UserRepository.java:11,13`), `getByRole` (`UserRoleRepository.java:11`) | 5 |
| `getAllBy<Column>` / `getAllOrderBy<Column>`, returns `List<T>` | `getAllByCategorySlug` (`PostRepository.java:24`), `getAllOrderByPublishedDate` (`:16`), `getAllByPostId` (`TagRepository.java:11`) | 3 |
| `getBy<Column>`, returns `List<T>` | `getByTag`, `getByUserId` (`PostRepository.java:20,22`) | 2 |
| `get<Entity>With<Relation>`, returns `List<T>` | `getPostWithUserComment` (`PostRepository.java:18`) | 1 |
| `findBy<Column>[And<Column>]`, returns `List<T>` | `findByUserLogin`, `findByPostId`, `findByPostIdAndUserLogin` (`PostCommentRepository.java:11-15`) | 3 |

- **Dominant.** `get` (11) over `find` (3). All three `find` methods are in `PostCommentRepository`.
- **Single results.** All 6 single-result repository methods, including the inherited `find`, return `Optional`.
- **"All" as a plural marker** is used inconsistently: 3 list finders have it, 6 do not.

**Services.** 10 custom finders:

| Pattern | Methods | Count |
|---|---|---|
| `<result>By<Key>`, single result | `postBySlug` (`PostService.java:21`), `userByEmail`, `userByLogin` (`UserService.java:11,13`) | 3 |
| `<filter><Result>`, returns a list though the name is singular | `tagPost`, `categoryPost`, `userPost` (`PostService.java:13,15,19`), `postComment` (`PostCommentService.java:11`) | 4 |
| `<result>With<Relation>`, returns a list | `postWithUserComment` (`PostService.java:17`) | 1 |
| `get<…>` | `getPostTag` (`TagService.java:12`) | 1 |
| `findBy<…>` | `findByPostAndUser` (`PostCommentService.java:13`) | 1 |

- **Dominant.** Verbless noun phrases (8 of 10).
- **The two verbless forms split by result size.** All 3 single-result finders use `<result>By<Key>`, and all 4 `<filter><Result>` finders return lists.
- **Plurals.** Service and repository finder names never use a plural noun for list results. Only `getAll…` signals a list.

### 3.4 Converters and validators

- **Converters** are private, in the service that owns the noun, and named `convertTo<TargetType>(<SourceType> source)`:
  - `convertToPost`, `convertToPostEntity` (`PostServiceImpl.java:171,195`);
  - `convertToUser`, `convertToUserEntity` (`UserServiceImpl.java:107,134`);
  - `convertToPostComment` (`PostCommentServiceImpl.java:70`).
  - Deviation: `convertPostCommentEntity` (`PostCommentServiceImpl.java:79`) has no `To`. That makes 5 of 6 that follow the pattern.
- **Validators** are `public static void is<Condition>(…) throws ValidationException` in `ValidationUtil`. There are 44 `ValidationUtil.isX(...)` call sites, 4 of them inside `ValidationUtil` itself. The `is` prefix marks a check that throws, not a boolean query, and the polarity is mixed:

  | Name states the condition that **passes** | Name states the condition that **fails** |
  |---|---|
  | `isPresented` (`ValidationUtil.java:7`, 17 call sites) | `isZeroOrLess` (`:12`, 12 call sites) |
  | `isValidEmail` (`:23`, 2 call sites) | `isZeroLength` (`:17`, 7 call sites) |
  | `isValidPassword` (`:28`, 3 call sites) | |
  | `isValidLogin` (`:32`, 3 call sites) | |

  `isPresented` means "is not null".

### 3.5 Getters, setters and booleans

- **Rule.** Every property of a DTO or entity is a `private` field with a `public` JavaBean getter and setter. The setter parameter has the same name as the field.
  - Count: 55 fields, 55 getters (53 `getX` and 2 `isX`), 55 setters across the 10 classes in `dto` and `entities`.
- **Boolean properties.** The field has no prefix and the getter is `isX`: `published` / `isPublished()` (`PostEntity.java:17,61`, `Post.java:16,65`). Both boolean properties follow this.
- **Deviations.**
  - `PostComment.setUserLogin(String login)` (`PostComment.java:46`) is the one setter whose parameter differs from the field.
  - Generated `toString()` labels differ from field names in four places: `isPublished=` (`Post.java:132`, `PostEntity.java:112`), `stamp=` for `publishedAt` (`PostComment.java:52`) and `joinDate=` for `registeredAt` (`UserInfo.java:48`).
  - Outside the beans, boolean names sometimes take `is`: field `isNull` and constructor parameter `isDefault` (`DefaultField.java:13,18`), and local `isClosed` (`ConnectionPoolImpl.java:47`). Others do not: `connectionPending`, `waitIfBusy` (`ConnectionPoolImpl.java:15,17`), and `asc` (`CriteriaSelect.java:12`).
- **Mapper accessors** are bare nouns without `get`. There are 18 no-argument accessors of this kind, for example `name()`, `id()`, `columns()`, `constructor()` (`Table.java:6-16`), `statement()` (`BaseQuery.java:4`), `criteriaBuilder()` (`EntityManager.java:10`), `entityManager()` (`EntityManagerFactory.java:4`), `fClass()` (`Field.java:9`) and `generatedKey()` (`Query.java:5`).
  - Exceptions: the methods that copy JDBC/JPA names keep `get` (`getConnection`, `ConnectionPool.java:9`; `getSingleResult`, `getResultList`, `TypedQuery.java:8,10`).
  - `Table` has both `get(String field)` (returns the `Field`) and `getColumn(String column)` (validates and returns the name) (`Table.java:8,10`).
- **Other method-name details.**
  - Private overload helpers carry a `0` suffix: `createQuery0`, `createTypedQuery0` (`EntityManagerImpl.java:74,89`).
  - Root helpers are named after the SQL clause they add: `select`, `from`, `where`, `orderBy`, `descOrderBy`, `deleteFrom`, `insert`, `values`, `set`, `update` (e.g. `CriteriaSelectImpl.java:47-71`).
  - `Action.execute(request, response)` and `ActionFactory.getAction(request)` (`Action.java:7`, `ActionFactory.java:6`).

### 3.6 Fields and constants

**Dependency fields.**
- **Rule.** `private final <Interface> <interfaceInLowerCamel>;`, assigned in the constructor from `<Impl>.getInstance()`.
  - Examples: `postService` (`DefaultAction.java:31`), `userRoleRepository` (`UserServiceImpl.java:48`), `postCommentService` (`PostServiceImpl.java:48`).
  - Count: all 25 dependency fields in actions and services follow this, and so do `criteriaBuilder` and `queryExecutor` in `EntityManagerImpl.java:24-25`.
- **Deviations.**
  - `factory` for `ActionFactory` (`Controller.java:19`).
  - `pool` for `ConnectionPool` (`EntityManagerFactoryImpl.java:13`, `QueryExecutorImpl.java:23`).
  - Mapper value classes use abbreviations: `exp`, `obj` (`EntryImpl.java:12-13`), `st`, `vals` (`StatementImpl.java:10-11`), `clazz` (`DefaultField.java:12`).

**Constants.**
- **Modifier order.** `static final` is used 40 times and `final static` 8 times. The 8 are `ActionFactoryImpl.java:14-15` and the `table` constant in 6 of the 7 metadata classes (e.g. `CategoryMetadata.java:16`); `PostCommentEntityMetadata.java:17` uses `static final`. Dominant: `static final`.
- **Case.** Constants outside the metadata package are UPPER_SNAKE:
  - `HASHING_ROUNDS`, `RANDOM` (`AuthenticationUtilImpl.java:14-15`);
  - the 10 SQL keyword constants (`AbstractCommonQuery.java:42-51`), each named after the keyword it holds (`DELETE_FROM = "DELETE FROM "`);
  - `ACTION`, `DEFAULT_ACTION` (`ActionFactoryImpl.java:14-15`);
  - the request-parameter constants in actions.
- **Metadata constants are lowerCamel.** In `metadata`, 29 `static final` fields use lowerCamel: `table`, `idField`, `fields`, `col` in each of the 7 `*Metadata` classes (e.g. `TagMetadata.java:16-22`), plus `metadata` (`BlogMetadata.java:28`). This is consistent inside that package.
- **Non-final "constants".** 10 UPPER_SNAKE fields in actions are `static` but not `final`:
  - `POST_SLUG` (`PostDetailAction.java:16`);
  - `CATEGORY_SLUG`, `TAG_TITLE` (`RelatedPostAction.java:16-17`);
  - `EMAIL_PARAM`, `LOGIN_PARAM`, `PASSWD_PARAM` (`SignInAction.java:17-19`);
  - `USER_LOGIN` (`UserCommentAction.java:21`, `UserHomeAction.java:16`, `UserPostAction.java:22`, `UserProfileAction.java:15`).

  None of them is ever reassigned. Across the project, 18 UPPER_SNAKE constants are `final` and 10 are not; inside `action/impl` alone, the 10 non-final ones outnumber the 6 final ones (`LoginAction.java:17-18`, `SendPostAction.java:13-14`, `ActionFactoryImpl.java:14-15`).
  - **Recommendation:** declare new constants `private static final`. That is the project-wide majority, and the non-final fields behave as constants anyway.
- **Request-parameter constants.** The constant is normally the UPPER_SNAKE form of the parameter value: `POST_SLUG = "postSlug"`, `POST_TITLE = "postTitle"`, `USER_LOGIN = "userLogin"`.
  - The `_PARAM` suffix appears in 5 constants (`LoginAction.java:17-18`, `SignInAction.java:17-19`); 10 have no suffix. Dominant: no suffix.
  - Names that disagree with their value:
    - `CATEGORY_SLUG = "category"` and `TAG_TITLE = "tag"` (`RelatedPostAction.java:16-17`);
    - `PASSWD_PARAM = "password"` (`LoginAction.java:18`, `SignInAction.java:19`);
    - `USER_LOGIN = "login"` (`UserHomeAction.java:16`, which reads a session attribute; the other three actions use `"userLogin"`).
- **Literals.** Request attribute names and view paths are always string literals, never constants (section 4). Session attribute names are literals in `LocaleFilter` and at `LoginAction.java:62`. Elsewhere they reuse a request-parameter constant: `LoginAction.java:44`, `SignInAction.java:45,70`, `UserHomeAction.java:40`.

### 3.7 Parameters and local variables

- **Servlet API names.** In actions and the controller the parameters are `request` and `response`: all 14 signatures (`Action.execute`, its 12 implementations, and `Controller.service`). `LocaleFilter` uses `req` and `resp` for the untyped `ServletRequest`/`ServletResponse` and keeps `request`/`response` for the cast values (`LocaleFilter.java:20-23`).
- **Actions and services use full words** named after the type or the request parameter: `post`, `posts`, `user`, `entity`, `comment`, `comments`, `userInfo`, `postSlug`, `userLogin`.
  - A local that holds an entity is `entity` in all three services that convert (e.g. `PostServiceImpl.java:121`, `UserServiceImpl.java:64`).
  - A loop variable over `PostEntity` is `p` (5 of 5, e.g. `PostServiceImpl.java:65`).
- **Plain-text passwords are `passwd`.** All 14 parameter and local declarations use `passwd` or `newPasswd` (e.g. `UserService.java:9,17`, `AuthenticationUtil.java:6`, `LoginAction.java:49`). `Password` is spelled out only in method names (`isValidPassword`, `createNewPassword`, `changePassword`), in the hash field `hashPassword`, and in the mapper's DB credential `password` (`ConnectionPoolImpl.java:13`).
- **Repository and mapper code uses short names.**
  - `cb` for `CriteriaBuilder` (9 of 9) and `cs` for `CriteriaSelect` (10 of 10). Also `cu`, `cd`, `ci` (`EntityManagerImpl.java:39,46,64`).
  - `st` for `Statement`, `ps` for `PreparedStatement`, `con` for `Connection` (`QueryExecutorImpl.java:40-42`).
  - `b` for a `StringBuilder` (`AbstractCommonQuery.java:17`, `CriteriaUpdateImpl.java:81`), `e` for an `Entry`, and `c` for a column in lambdas (3 of 3).
  - `in`, `ma`, `w` for parsed pool settings (`ConnectionPoolFactory.java:29-31`).
- **Catch variables** are `e` (91 of 93). The two others are `ignored` (`QueryExecutorImpl.java:59,116`).
- **Generic-typed parameters** are named after the type parameter: `T t` (`BaseRepository.java:13,17,19`, `ValidationUtil.java:7`) and `U u` (`Field.java:5-7`, `Getter.java:6`, `Setter.java:6`).
- **`Class` parameters** are `clazz` in 3 places (`Metadata.java:5`, `BlogMetadata.java:49`, `DefaultField.java:17`) and `entityClass` in 1 (`AbstractBaseRepository.java:40`).
- **Deviations.**
  - The local `actParametr` (`ActionFactoryImpl.java:46`) is a misspelling.
  - Single-result locals in repositories are `entity` (`PostRepositoryImpl.java:42,71`) or `obj` (`UserRepositoryImpl.java:39,55`).
  - The bound-values list is `val` (`PostCommentRepositoryImpl.java:67`) or `vals` (`TagRepositoryImpl.java:48,58`, `CriteriaInsertImpl.java:77`, `CriteriaUpdateImpl.java:79`).
  - `categoryTitle` holds a category **slug** along the whole call chain: `RelatedPostAction.java:41`, `PostService.java:15`, then `getAllByCategorySlug(categoryTitle)` at `PostServiceImpl.java:244`.
  - `locale` holds the value of the `language` parameter (`LocaleFilter.java:33`).
  - Interface and implementation parameter names differ in four places:
    - `UserService.java:23` `id` vs `UserServiceImpl.java:181` `user`;
    - `PostCommentService.java:16,18` `postComment` vs `PostCommentServiceImpl.java:88,104` `comment`;
    - `EntityManager.java:12-18` `q` vs `EntityManagerImpl.java:70,85,100` `cs`/`cu`/`cd`;
    - `CriteriaSelect.java:10` `expression` vs `CriteriaSelectImpl.java:88` `expr`.

### 3.8 Generics

- **Rule.** Type parameters are single capital letters. `T` is the entity, result or value type (`BaseRepository<T extends Serializable>`, `CriteriaSelect<T>`, `TypedQuery<T>`, `Constructor<T>`). `U` is the bean that owns a property (`Field<U,T>`, `Getter<U, T>`, `Setter<U, T>`, `DefaultField<U, T>`).
- **Consistency.** No other letters appear in any of the 11 generic types or 17 generic methods. Generic methods use `<T>` (e.g. `EntityManager.java:18,24,26,32`).

## 4. Web tier

### 4.1 `action` values and action classes

- **Registration rule.** `ActionFactoryImpl` lower-cases the `action` parameter and looks it up in a map (`ActionFactoryImpl.java:46-49`). The key is the class name without `Action`, lower-cased: `"postdetail"` → `PostDetailAction`, `"userhome"` → `UserHomeAction` (`ActionFactoryImpl.java:31-41`). All 10 named actions follow this; `DefaultAction` is registered under `""`.
- **Value rule.** JSPs write the value in lowerCamel form of the class stem: `postDetail`, `userProfile`, `relatedPost`, `writePost`.

| JSP value | Uses | Key | Class | View |
|---|---|---|---|---|
| *(none)* | `index.jsp` → `controller` | `""` | `DefaultAction` | `main.jsp` |
| `login` | 2 | `login` | `LoginAction` | `login.jsp` |
| `signin` | 3 | `signin` | `SignInAction` | `signin.jsp` |
| `postDetail` | 3 | `postdetail` | `PostDetailAction` | `postDetail.jsp` |
| `relatedPost` | 6 | `relatedpost` | `RelatedPostAction` | `main.jsp` |
| `userProfile` | 6 | `userprofile` | `UserProfileAction` | `userProfile.jsp` |
| `userPost` | 1 | `userpost` | `UserPostAction` | `userPost.jsp` |
| `userComment` | 1 | `usercomment` | `UserCommentAction` | `userComment.jsp` |
| `userHome` | 1 | `userhome` | `UserHomeAction` | `userHome.jsp` |
| `writePost` | 1 | `writepost` | `WritePostAction` | `postWrite.jsp` |
| `sendPost` | 1 | `sendpost` | `SendPostAction` | `main.jsp` |
| `latestPost` | 1 (`navbar.jspf:5`) | — | — | — |
| `changeProfileSettings` | 1 (`navbar.jspf:34`) | — | — | — |
| — | 0 | — | `JoinAction` | — |

- **Consistency.** 9 of the 10 registered values used in JSPs are the lowerCamel class stem.
- **Deviations.**
  - `signin` is written as one word, although the class is `SignInAction`; the lowerCamel form would be `signIn`.
  - `latestPost` and `changeProfileSettings` are linked but have no class.
  - `JoinAction` has a class but no key.

### 4.2 Request parameters

| Parameter | Meaning | Set in | Read in |
|---|---|---|---|
| `action` | Action selector | 27 `c:param` / form actions | `ActionFactoryImpl.java:14,46` |
| `language` | Locale switch (`en`, `ru`) | `language.jspf:6,10` | `LocaleFilter.java:33` |
| `email`, `login`, `password` | Log-in / sign-up form fields | `login.jsp:28,32`, `signin.jsp:29,31,35` | `LoginAction.java:17-18`, `SignInAction.java:17-19` |
| `postSlug` | Post slug | `post.jspf:28,53`, `userComment.jsp:17` | `PostDetailAction.java:16` |
| `userLogin` | Login of the user being viewed | 8 `c:param` | `UserProfileAction.java:15`, `UserPostAction.java:22`, `UserCommentAction.java:21` |
| `category` | Category **slug** | 5 `c:param` | `RelatedPostAction.java:16` |
| `tag` | Tag **title** | `tag.jspf:11` | `RelatedPostAction.java:17` |
| `postTitle`, `postBody` | Post form fields | `postWrite.jsp:27,39` | `SendPostAction.java:13-14` |

- **Rule.** Parameter names are lowerCamel. A bare field name is used when the owner is obvious (`email`, `login`, `password`). Otherwise the owner noun is prefixed (`postSlug`, `userLogin`, `postTitle`).
- **Deviations.**
  - `category` carries a slug and `tag` carries a title; the matching DTO properties are `slug` and `title`.
  - The form calls the post text `postBody`, while the DTO and the database call it `content` (`Post.java:13`, `p_content`). `SendPostAction` does not store it yet.

### 4.3 Request and session attributes

- **Request attributes** are always string literals in actions.

  | Attribute | Holds | Set at |
  |---|---|---|
  | `post` | One `Post` | `PostDetailAction.java:54` |
  | `posts` | `List<Post>` | `DefaultAction.java:46`, `RelatedPostAction.java:56`, `UserPostAction.java:66`, `UserCommentAction.java:63` |
  | `user` | One `User` | `UserProfileAction.java:53`, `UserHomeAction.java:54`, `UserPostAction.java:65`, `UserCommentAction.java:62` |
  | `login_failure` | Error flag | `LoginAction.java:58` |

  - Rule: a model attribute is named with the lowerCamel DTO name, singular for one object and plural for a list. JSP loop variables use the singular of the collection: `post` over `posts`, `comment` over `post.comments`, `tag` over `post.tags` (`post.jspf:6`, `postDetail.jsp:64`, `tag.jspf:7`).
  - Error flags are snake_case `<action>_failure`. `signin.jsp:36` reads `signin_failure`, but nothing sets it.
- **Session attributes** are single lowercase words. Some are set with literals and some through request-parameter constants (section 3.6).
  - `login` holds the user's login and is set at `LoginAction.java:62` and `SignInAction.java:70`.
  - `lang` holds the locale and is set at `LocaleFilter.java:30,44`.
  - `latest` holds the last URL and is set at `LocaleFilter.java:41`.
  - Deviation: `LoginAction.java:44` checks a session attribute named `email`, which nothing sets.

### 4.4 Views, fragments and tag files

- **Pages.** Pages are `/WEB-INF/pages/<name>.jsp` with lowerCamel names (9 files). An action that has its own page uses the action value as the page name: `postDetail`, `userProfile`, `userPost`, `userComment`, `userHome`, `login`, `signin` (7 of 8).
  - Deviation: `WritePostAction` returns `postWrite.jsp` (`WritePostAction.java:31`), with the words reversed.
  - The shared post-list page is `main.jsp`. It is returned 9 times (e.g. `DefaultAction.java:47`).
- **View strings.** Actions return either a full path `"/WEB-INF/pages/<name>.jsp"` (forward) or the literal `"/blog"` (redirect, 4 times, e.g. `LoginAction.java:63`).
- **Fragments.** Fragments are `/WEB-INF/fragment/<component>.jspf`, named in lowerCamel after the UI part they render: `base`, `header`, `language`, `navbar`, `post`, `tag`, `userDetail` (7 files), plus the static `style.html`. They are always included by absolute path (16 `include file=` directives, e.g. `base.tag:14`).
  - Deviation: `post.jspf` and `tag.jspf` render lists (`items="${posts}"`, `items="${post.tags}"`) but have singular names.
- **Tag files.** Tag files live in `/WEB-INF/tags/template/` and are used with the prefix `template` (the directory name), so `base.tag` becomes `<template:base>` (`main.jsp:1`). Attributes are lowerCamel: `htmlTitle` (`base.tag:2`).
- **The name `base`** is used for the prelude fragment `base.jspf`, the layout tag `base.tag` and the CSS class `base-content-width`.
- **Missing file.** `base.tag:11` links `css/style.css`, which does not exist.

### 4.5 Taglib prefixes and EL

- **Prefixes.** All five are declared once, in `base.jspf:1-5`:
  - `c`, `fn`, `fmt` for the standard JSTL prefixes;
  - `blog` for the custom TLD (`tld/blog.tld`: `short-name` `blog`, URI `http://www.blog.com/jsp/tld/blog`);
  - `template` for the tag directory.
- **TLD functions** keep the name of the Java method they expose: `abbreviate` → `StringUtils.abbreviate` (`blog.tld:16-20`).
- **EL property paths** are the DTO getter names: `post.userLogin`, `post.publishedAt`, `post.category.slug`, `user.userInfo.surname`. Because of this, renaming a DTO getter also changes the JSPs.

### 4.6 CSS

- **Files.** Stylesheets are named after the page family they serve, in one lowercase word: `css/main.css` (all `template:base` pages) and `css/login.css` (`login.jsp` and `signin.jsp`).
- **Classes.**
  - All 60 distinct class names used in markup are lowercase kebab-case; none contains a capital or an underscore.
  - Names are hierarchical, `<block>-<part>[-<subpart>]`: `post-content`, `post-content-title`, `user-card-info`, `meta-info-time`, `form-container-bottom`.
  - Anchor classes end in `-link`: 25 of 26 anchors with a class, e.g. `nav-link`, `post-title-link`, `user-login-link`.
  - Deviation: `post-readmore` (`post.jspf:54`) is an anchor class without the suffix.
- **Selectors.** Selectors qualify the class with the element: 51 of 52 class selectors, e.g. `div.post-content-body a.post-readmore` (`main.css:195`). The one bare selector is `.dropdown-content` in a descendant position (`main.css:69`).
- **Ids.** No CSS rule uses an id selector. HTML ids appear only on form inputs, for `<label for>`: `email`, `login`, `passwd` (`login.jsp:28,32`, `signin.jsp:29,31,35`).
- **Deviations.**
  - The input with name `password` has id `passwd` (`login.jsp:32`, `signin.jsp:35`).
  - `<label for="login">` labels the e-mail field (`signin.jsp:28`).
  - Two inputs have `id=""` (`postWrite.jsp:27,39`).
  - The link class `user-tabs-link` sits inside the block `user-card-tabs` (`userDetail.jspf:10-14`).
  - `header-title` is used on both a `div` and an `a` (`header.jspf:2-3`).
  - 17 classes used in markup have no CSS rule, for example `post-content`, `post-title`, `comment-text`, `content-wrapper` and `post-write-area`. Every class defined in CSS is used in markup.

### 4.7 `web.xml`

- The servlet and filter names are the lowerCamel class names: `controller` for `Controller` (`web.xml:32-33`) and `localeFilter` for `LocaleFilter` (`web.xml:43-44`).
- The single URL pattern is `/controller`, which is also the class name.

## 5. Resources and data

### 5.1 Message bundles

- **Files.** The basename is `Blog-messages`, used by `fmt:setBundle` (`base.jspf:8`). There are two locale files, `Blog-messages_en.properties` and `Blog-messages_ru.properties`, and no default file without a locale suffix.
- **Keys.**
  - Every key is `blog.<word>`; the prefix is the application name. 17 of the 18 keys are lowercase after the prefix.
  - Both files have the same 18 keys in the same order.
  - Nav and category keys reuse the action value or category slug: `blog.login`, `blog.signin`, and `blog.develop`/`blog.admin`/`blog.design`, which match the `c_slug` values (`create.sql:112-114`).
- **Deviations.**
  - `blog.userLogin` is camelCase (`messages_en:13`).
  - Three keys are abbreviated: `blog.wpost` (write post, `:8`), `blog.profsettings` (`:9`) and `blog.passwd` (`:14`).
  - Keys for unregistered actions do not reuse the action value: `blog.feed` is the label for `latestPost` and `blog.profsettings` for `changeProfileSettings` (`navbar.jspf:5-6,34-35`).
  - `blog.email` and `blog.userLogin` are not used by any JSP.

### 5.2 `db.properties`

- Keys are lowerCamel or single words: `driver`, `url`, `username`, `password`, `initialConnections`, `maxConnections`, `waitIfBusy` (`db.properties:1-7`).
- They are read by name in `ConnectionPoolFactory.java:21-27` and match the `ConnectionPoolImpl` constructor parameter names exactly (`ConnectionPoolImpl.java:19-23`).

### 5.3 Database schema

**Database.** The database is `blog` (`create.sql:1-6`), which is also the artifact id, final name and context path (section 6).

**Tables.** All 8 tables are lowercase, singular and snake_case: `user_role`, `user_info`, `user`, `category`, `post`, `post_comment`, `tag`, `post_tag` (`create.sql:8-86`).
- The link table is named `<a>_<b>` after the two tables it joins: `post_tag` (`create.sql:76`).
- Its primary key is composite, `PRIMARY KEY (pt_p_id, pt_t_id)` (`:79`).
- It has no Java class and no metadata.

**Column prefix.** Every column starts with a table prefix made of the initials of the table name's words (8 of 8 tables):

| Table | Prefix | Table | Prefix |
|---|---|---|---|
| `user` | `u_` | `post` | `p_` |
| `user_role` | `ur_` | `post_comment` | `pc_` |
| `user_info` | `ui_` | `post_tag` | `pt_` |
| `category` | `c_` | `tag` | `t_` |

**Column names.**

| Kind | Pattern | Examples | Count |
|---|---|---|---|
| Primary key | `<p>_id`, `BIGINT UNSIGNED … AUTO_INCREMENT PRIMARY KEY` | `u_id`, `pc_id` (`create.sql:21,61`) | 7 of 7 single-key tables |
| Foreign key | `<p>_<targetPrefix>_<targetColumn>` | `u_ui_id`, `u_ur_id`, `p_u_id`, `p_c_id`, `pc_p_id`, `pt_t_id`, `pt_p_id` (`create.sql:22-23,43-44,62,77-78`) | 7 of 7 declared foreign keys |
| Reference by a non-id column | Same pattern, no `FOREIGN KEY` | `pc_u_login` → `user.u_login` (`create.sql:63`) | 1 |
| Multi-word name | Prefix + `_` + camelCase | `ui_registeredAt`, `u_passwordHash`, `p_createdAt` | 6 of 6 |
| Timestamp | `<p>_<pastParticiple>At`, `DATETIME` | `p_createdAt`, `p_updatedAt`, `p_publishedAt`, `pc_publishedAt`, `ui_registeredAt` | 5 of 5 |
| Boolean | `<p>_<adjective>`, `TINYINT(1)`, no `is_` | `p_published` (`create.sql:47`) | 1 of 1 |
| Slug | `<p>_slug`, `VARCHAR(100)` | `p_slug`, `c_slug` (`create.sql:46,38`) | 2 |
| Title | `<p>_title` | `p_title`, `c_title`, `t_title` | 3 |

- Underscores separate the prefix and the reference parts; camelCase joins the words inside one part.
- SQL keywords and types are upper case.

**Constraints and indexes.** No constraint or index has a name. Primary and unique keys are declared inline, foreign keys use an anonymous `FOREIGN KEY (...) REFERENCES ...`, and there are no `CREATE INDEX` statements. There is no naming convention to follow.

**Seed data.**
- Seed blocks start with a `-- <table> table` comment (`create.sql:88,93,101,111,116,147`). Two blocks differ: `-- comment table` for `post_comment` (`:143`) and `-- post_tag` (`:174`).
- Category slugs are lowercase words (`develop`, `admin`, `design`). Post slugs are numeric strings (`'228603'`, `create.sql:121`).

### 5.4 Column ↔ Java property ↔ metadata key

- **Rule.**
  - The Java property is the column name without its prefix.
  - A foreign-key column `<p>_<t>_id` becomes `<targetNoun>Id`. The login reference becomes `userLogin`.
  - The metadata map key is always the full column name, and the id column's name is held in the metadata constant `idField`.
  - The table name is held in the constant `table` and returned by `name()` (e.g. `PostEntityMetadata.java:17-19,45-46`).

| Column | Property (class) | Metadata key at |
|---|---|---|
| `ur_id`, `ur_role` | `id`, `role` (`UserRole`) | `UserRoleMetadata.java:18,26` |
| `ui_id`, `ui_name`, `ui_surname`, `ui_registeredAt` | `id`, `name`, `surname`, `registeredAt` (`UserInfo`) | `UserInfoMetadata.java:19,27-29` |
| `u_id`, `u_email`, `u_login` | `id`, `email`, `login` (`UserEntity`) | `UserEntityMetadata.java:18,26-27` |
| `u_passwordHash` | **`hashPassword`** (`UserEntity`) | `UserEntityMetadata.java:28` |
| `u_ur_id`, `u_ui_id` | `userRoleId`, `userInfoId` (`UserEntity`) | `UserEntityMetadata.java:29-30` |
| `c_id`, `c_title`, `c_slug` | `id`, `title`, `slug` (`Category`) | `CategoryMetadata.java:18,26-27` |
| `p_id`, `p_title`, `p_slug`, `p_content`, `p_published` | `id`, `title`, `slug`, `content`, `published` (`PostEntity`) | `PostEntityMetadata.java:19,29-32` |
| `p_u_id`, `p_c_id` | `userId`, `categoryId` (`PostEntity`) | `PostEntityMetadata.java:27-28` |
| `p_createdAt`, `p_publishedAt` | `createdAt`, `publishedAt` (`PostEntity`) | `PostEntityMetadata.java:33,35` |
| `p_updatedAt` | **`updateAt`** (`PostEntity`) | `PostEntityMetadata.java:34` |
| `pc_id`, `pc_text`, `pc_publishedAt` | `id`, `text`, `publishedAt` (`PostCommentEntity`) | `PostCommentEntityMetadata.java:19,27-28` |
| `pc_u_login`, `pc_p_id` | `userLogin`, `postId` (`PostCommentEntity`) | `PostCommentEntityMetadata.java:30,32` |
| `t_id`, `t_title` | `id`, `title` (`Tag`) | `TagMetadata.java:18,26` |

- **Consistency.** 30 of the 32 mapped columns follow the rule.
- **Deviations.**
  - `p_updatedAt` → `updateAt`, with accessors `getUpdateAt`/`setUpdateAt` (`PostEntity.java:20,85-91`; also in the DTO, `Post.java:19,89-95`). The sibling properties are `createdAt` and `publishedAt`.
  - `u_passwordHash` → `hashPassword`, with the word order reversed (`UserEntity.java:11`, `User.java:12`).

**From entity to DTO.**
- Shared properties keep their names: `id`, `title`, `slug`, `content`, `published`, `createdAt`, `email`, `login`, `hashPassword`, `text`, `publishedAt`, `userLogin`.
- Foreign-key ids are replaced:
  - `PostEntity.userId` → `Post.userLogin`;
  - `categoryId` → `Post.category` (a `Category`);
  - `UserEntity.userInfoId` → `User.userInfo` (a `UserInfo`);
  - `UserEntity.userRoleId` → `User.userRole`. Here `userRole` is a `String` with the role name (`User.java:14`), not the `UserRole` class.
- Collections are plural nouns: `tags`, `comments`, `posts` (`Post.java:25,27`, `User.java:16`). A `List<PostComment>` is named `comments`, not `postComments`.

**How code refers to columns.**
- All 8 column references in criteria queries go through `table.getColumn("<column>")` (e.g. `PostRepositoryImpl.java:45`).
- The 7 raw SQL statements spell table and column names inline (`PostRepositoryImpl.java:85-86,96-97,107-108`, `PostCommentRepositoryImpl.java:71-72`, `TagRepositoryImpl.java:38-39,50,60`).

## 6. Build and project-wide names

- **Maven coordinates.** `groupId` is `by.bsuir`, `artifactId` is `blog`, `version` is `1.0-SNAPSHOT` and `packaging` is `war` (`pom.xml:3-6`). The `<name>` is the archetype default, `Blog Maven Webapp` (`pom.xml:7`).
- **`blog` everywhere.** The final name is `blog` (`pom.xml:69`), and the Tomcat context path is `/blog` (`pom.xml:78`). The same word is:
  - the database name (`create.sql:1-6`, `db.properties:2`);
  - the redirect literal `"/blog"` in actions (4 times);
  - the TLD short name and taglib prefix;
  - the message-key prefix `blog.`;
  - the bundle basename `Blog-messages`;
  - the metadata registry name `BlogMetadata`.
- **Deploy server id.** The Tomcat server id is `tomcatserver` (`pom.xml:77`).

## 7. Language, vocabulary, comments and tests

- **Language.** All identifiers, file names and comments are in English. Cyrillic appears only in `Blog-messages_ru.properties` and in seed post content in `create.sql`.
- **Comments.** There are 11 comment lines in Java. Ten are IDE stubs (`// TODO Auto-generated catch block` ×8, `// TODO Auto-generated method stub` ×2), and one is the Javadoc stub `/** PostEntity */` (`PostEntity.java:6-8`). There is no project comment style to follow.
- **Domain vocabulary.** These words have a fixed meaning in names:

  | Word | Means | Seen in |
  |---|---|---|
  | `login` (noun) | The user's handle | `u_login`, `User.login`, session `login`, `userLogin` |
  | `login` (verb) / `authenticate` | Logging in | `LoginAction`, `blog.login`; `UserService.authenticate` |
  | `signin` / `registrate` | Registration (sign-up) | `SignInAction`, `signin.jsp`, `blog.signin` (Russian value "Регистрация"); `UserService.registrate` (`UserService.java:17`) |
  | `slug` | URL key of a post or category | `p_slug`, `c_slug`, `postSlug` |
  | `title` | Display name of a post, category or tag | `p_title`, `c_title`, `t_title` |
  | `content` / `text` | Body of a post / body of a comment | `p_content`, `pc_text` |
  | `info` / `role` | User profile row / user role | `user_info`, `user_role` |

  `registrate` is non-standard English for "register". It is part of the `UserService` API and is called at `SignInAction.java:64`.
- **Tests.** There are none, so there is no test naming to follow. `src/test` does not exist, although JUnit 3.8.1 is declared (`pom.xml:17-22`).
  - **Recommendation:** put tests in `src/test/java` under the same package as the class under test, name them `<ClassUnderTest>Test`, and start test methods with `test`. JUnit 3 needs that prefix to find the methods.
- **Commits.** The history has two commits ("add README", "remove Main.java"), both lowercase imperative. That is too few to call a convention.

## 8. Consolidated inconsistencies

Each row is a place where the code disagrees with itself. The "Dominant" column gives the majority pattern, which is the default for new code.

### 8.1 Types and packages

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| T1 | Plural package name | `entities` | Singular (8 of 9 layer packages) |
| T2 | Interface named `Abstract…` | `AbstractQuery.java:3` | `Abstract` marks abstract classes (4) |
| T3 | Abstract class without `Abstract`; same name also nested | `StatementPatternComparator.java:7`, `AbstractRoot.java:45` | `Abstract` prefix |
| T4 | Implementation outside `impl/` | `BlogMetadata.java:23`, `AbstractBaseRepository.java:20` | Implementations in `impl/` |
| T5 | Plural utility name; a factory in `util` | `QueryUtils.java:5`; `ConnectionPoolFactory.java:12` | `<Concern>Util` (2) |
| T6 | `MapperException` is not the superclass of mapper exceptions; mapper exceptions have four different superclasses, two unchecked | `mapper/exception/*` | — |
| T7 | Exceptions declared but never used | `AuthenticationException`, `EntityManagerException`, `TypedQueryException` | — |
| T8 | Mapper types share names with JDK types, forcing a fully qualified name | `Statement` vs `java.sql.Statement` (`QueryExecutorImpl.java:99`); also `Field`, `Constructor`, `Predicate`, `Entry` | — |

### 8.2 Methods

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| M1 | Singleton accessor `newInstance` instead of `getInstance` | `CriteriaBuilderImpl.java:24`, `EntityManagerFactoryImpl.java:19`, `QueryExecutorImpl.java:29`, `BlogMetadata.java:40` | `getInstance` (26) |
| M2 | Static factory `getCriteria` vs `criteria` | `CriteriaInsertImpl.java:20` | `criteria` (3) |
| M3 | Repository finder verb `find…` | `PostCommentRepository.java:11-15` | `get…` (11 vs 3) |
| M4 | List finders with and without `All` | with: `PostRepository.java:16,24`, `TagRepository.java:11`; without: `PostRepository.java:18,20,22`, `PostCommentRepository.java:11-15` | No clear majority (3 vs 6) |
| M5 | Service finder with a verb | `getPostTag` (`TagService.java:12`), `findByPostAndUser` (`PostCommentService.java:13`) | Verbless noun phrase (8 of 10) |
| M6 | Service insert named `add` | `TagService.addTag` (`TagService.java:14`) | `save` (6) |
| M7 | Service `save` returns the id | `UserInfoService.java:10` | `void` (5) |
| M8 | `delete` parameter: `id` instead of `<noun>Id`; a `User` object named `id` | `UserInfoService.java:14`; `UserService.java:23` | `long <noun>Id` (4) |
| M9 | Converter without `To` | `convertPostCommentEntity` (`PostCommentServiceImpl.java:79`) | `convertTo<Type>` (5) |
| M10 | Validator polarity: name states the failing condition | `isZeroOrLess`, `isZeroLength` (`ValidationUtil.java:12,17`) | Name states the passing condition (4 of 6) |
| M11 | Non-idiomatic API words | `isPresented` (`ValidationUtil.java:7`), `registrate` (`UserService.java:17`) | — |
| M12 | Mapper accessors with `get` | `getConnection`, `getSingleResult`, `getResultList`, `getColumn` | Bare noun (18) |
| M13 | Interface and implementation parameter names differ | `UserService.java:23` / `UserServiceImpl.java:181`; `PostCommentService.java:16,18` / `PostCommentServiceImpl.java:88,104`; `EntityManager.java:12-18` / `EntityManagerImpl.java:70,85,100`; `CriteriaSelect.java:10` / `CriteriaSelectImpl.java:88` | Same name |
| M14 | Field `generatedKeys` behind method `generatedKey()` | `QueryExecutorImpl.java:143`, `Query.java:5` | — |
| M15 | Setter parameter differs from the field | `PostComment.setUserLogin(String login)` (`PostComment.java:46`) | Same name (54 of 55) |
| M16 | `toString` labels differ from field names | `Post.java:132`, `PostEntity.java:112`, `PostComment.java:52`, `UserInfo.java:48` | — |

### 8.3 Fields, constants and locals

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| F1 | `final static` modifier order | `ActionFactoryImpl.java:14-15`; `table` in `CategoryMetadata.java:16`, `PostEntityMetadata.java:17`, `TagMetadata.java:16`, `UserEntityMetadata.java:16`, `UserInfoMetadata.java:17`, `UserRoleMetadata.java:16` | `static final` (40 vs 8) |
| F2 | UPPER_SNAKE constants that are not `final` | `PostDetailAction.java:16`, `RelatedPostAction.java:16-17`, `SignInAction.java:17-19`, `UserCommentAction.java:21`, `UserHomeAction.java:16`, `UserPostAction.java:22`, `UserProfileAction.java:15` | `final` project-wide (18 vs 10); non-final inside `action/impl` (10 vs 6) |
| F3 | lowerCamel `static final` constants | `table`, `idField`, `fields`, `col` in all 7 `*Metadata`; `BlogMetadata.java:28` | UPPER_SNAKE outside `metadata` |
| F4 | `_PARAM` suffix on parameter constants | `LoginAction.java:17-18`, `SignInAction.java:17-19` | No suffix (10 vs 5) |
| F5 | Constant name disagrees with its value | `CATEGORY_SLUG = "category"`, `TAG_TITLE = "tag"` (`RelatedPostAction.java:16-17`); `PASSWD_PARAM = "password"` (`LoginAction.java:18`, `SignInAction.java:19`); `USER_LOGIN = "login"` (`UserHomeAction.java:16`) | Name = UPPER_SNAKE of the value |
| F6 | Java property disagrees with its column | `updateAt` ↔ `p_updatedAt` (`PostEntity.java:20`, `Post.java:19`, `PostEntityMetadata.java:34`); `hashPassword` ↔ `u_passwordHash` (`UserEntity.java:11`, `User.java:12`, `UserEntityMetadata.java:28`) | Column minus prefix (30 of 32) |
| F7 | `User.userRole` is a `String`, while `UserRole` is a class | `User.java:14` | — |
| F8 | Singleton field not named `instance` | `BlogMetadata.java:26` (`appMetadata`) | `instance` (29) |
| F9 | Dependency field not named after its type | `Controller.java:19` (`factory`), `EntityManagerFactoryImpl.java:13` and `QueryExecutorImpl.java:23` (`pool`) | lowerCamel type name (27) |
| F10 | Boolean field or parameter with `is` | `DefaultField.java:13,18` (`isNull`, `isDefault`); the parameter `isDefault` is stored in `isNull` | No `is` on fields (`published`, `connectionPending`, `waitIfBusy`) |
| F11 | `Class` parameter names | `entityClass` (`AbstractBaseRepository.java:40`) | `clazz` (3) |
| F12 | Misspelled local | `actParametr` (`ActionFactoryImpl.java:46`) | — |
| F13 | Same role, different local names | `entity` vs `obj` (`PostRepositoryImpl.java:42,71` / `UserRepositoryImpl.java:39,55`); `val` vs `vals` (`PostCommentRepositoryImpl.java:67` / `TagRepositoryImpl.java:48,58`) | — |
| F14 | Local named for the wrong thing | `categoryTitle` holds a slug (`RelatedPostAction.java:41`, `PostService.java:15`, `PostServiceImpl.java:239-244`); `locale` holds `language` (`LocaleFilter.java:33`) | — |
| F15 | `passwd` vs `password` | `passwd` in all 14 plain-text declarations; `password` in method names, form field name, `hashPassword` | `passwd` for values, `Password` in method names |

### 8.4 Web

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| W1 | `action` value not lowerCamel of the class stem | `signin` for `SignInAction` (`navbar.jspf:54`, `login.jsp:42`, `signin.jsp:27`) | lowerCamel (9 of 10) |
| W2 | Linked action values without a class; a class without a key | `latestPost` (`navbar.jspf:5`), `changeProfileSettings` (`navbar.jspf:34`); `JoinAction` | — |
| W3 | View name differs from the action value | `WritePostAction` → `postWrite.jsp` (`WritePostAction.java:31`) | View = action value (7 of 8) |
| W4 | snake_case attribute names | `login_failure` (`LoginAction.java:58`), `signin_failure` (`signin.jsp:36`, never set) | lowerCamel for all other attributes and parameters |
| W5 | Session attribute name mismatch | `LoginAction.java:44` checks `email`; the key set is `login` (`:62`) | `login` |
| W6 | Request parameter named for the entity, not the value it carries | `category` (a slug), `tag` (a title) (`RelatedPostAction.java:16-17`) | `postSlug` style |
| W7 | Input id differs from name; wrong `label for`; empty ids | `login.jsp:32`, `signin.jsp:35`; `signin.jsp:28`; `postWrite.jsp:27,39` | id = field purpose |
| W8 | Anchor class without `-link` | `post-readmore` (`post.jspf:54`) | `-link` (25 of 26) |
| W9 | Link class block differs from its container | `user-tabs-link` in `user-card-tabs` (`userDetail.jspf:10-14`) | — |
| W10 | Classes used without a CSS rule (17) | e.g. `post-content`, `post-title`, `comment-text` | — |
| W11 | Link to a stylesheet that does not exist | `css/style.css` (`base.tag:11`) | `main.css`, `login.css` |
| W12 | Fragment named in the singular but renders a list | `post.jspf`, `tag.jspf` | — |

### 8.5 Resources and data

| # | Inconsistency | Where | Dominant |
|---|---|---|---|
| R1 | camelCase message key | `blog.userLogin` (`messages_en:13`, `messages_ru:13`) | lowercase (17 of 18) |
| R2 | Abbreviated message keys | `blog.wpost`, `blog.profsettings`, `blog.passwd` (`messages_en:8,9,14`) | Whole words |
| R3 | Unused message keys | `blog.email`, `blog.userLogin` | — |
| R4 | Reference column that is not an id and has no foreign key | `pc_u_login` (`create.sql:63`) | `<p>_<t>_id` with `FOREIGN KEY` (7) |
| R5 | Seed-comment wording | `-- comment table` (`create.sql:143`), `-- post_tag` (`:174`) | `-- <table> table` |
| R6 | Column names spelled inline instead of via `getColumn` | 7 raw SQL statements (section 5.4) | `getColumn` in criteria queries (8) |

## 9. Where other docs disagree with the code on names

- **Exception hierarchy.**
  - `CLAUDE.md` describes "its own checked exception hierarchy … (`MapperException` → `RepositoryException` → `ServiceException`)". In the code, `MapperException` is not a superclass of any mapper exception, and `CriteriaBuilderException` and `NoSuchColumnException` are unchecked.
  - `doc/arch.md` §2 says "`RepositoryException` (with per-repository subclasses)". Only 5 of the 7 repositories have one; `Category` and `UserInfo` do not.
- **`DefaultField` arguments.** `CLAUDE.md` and `doc/arch.md` §5 call the fourth argument `nullable`. The code names the parameter `isDefault` and the field and method `isNull` (`DefaultField.java:13,18`, `Field.java:11`).
- **Column references.** `CLAUDE.md` says to "always reference [column names] via `table.getColumn("...")`". The 7 raw SQL statements, including `PostRepositoryImpl.getByTag`, which `CLAUDE.md` cites, spell table and column names inline. `doc/review.md:119` ("column names come from code constants checked by `Table.getColumn`") also holds only for the 8 criteria references.
- **Package layout.** `CLAUDE.md` says "interfaces sit in the package root, implementations in `impl/`". `BlogMetadata` and `AbstractBaseRepository` are implementations in package roots, and the `Table` implementations in `metadata/impl` implement an interface from `mapper`.
- **Foreign-key ids in entities.** `CLAUDE.md` says the `entities/` classes "mirror DB rows with foreign-key ids". `PostCommentEntity` refers to its author by `userLogin` (`pc_u_login`), not an id.
- **Connection pool fields.** `doc/arch.md` §5 says the pool "keeps `available` and `busy` vectors". The fields are `availableConnections` and `busyConnections` (`ConnectionPoolImpl.java:16`).
- **Dependency wiring.** `CLAUDE.md` says "dependencies are obtained by calling `getInstance()` on the impl class". `UserServiceImpl.java:56` uses `new AuthenticationUtilImpl()`, which has no accessor. `doc/review.md:462` already notes this, along with the `newInstance()` singletons.
