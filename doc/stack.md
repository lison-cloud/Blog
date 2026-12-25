*Originally written against `main` (aec5da2) on 2026-11-16 by a Claude Code agent, by reading the project and checking external sources, and reconciled with `develop` (28e5c76) the same day. This document describes the develop code. The build is described as it was on develop, i.e. at the start of phase 0, with what the phase 0 build commits on `finish-blog` (6ecc9c0 to 2f8a349) changed marked as such. This review itself only compiled the Java sources into a scratch directory outside the project (see "Method"); the phase 0 work then built the WAR and ran the app on Tomcat 9.0.123 via Cargo, JDK 25.0.4.1, MySQL 8.4.13 and Connector/J 8.0.16, and what it saw is marked **[O]**. Updated the same day for phases 1 and 2 (commits e28a6a4..52b1bc8 and 503a917..2b11202, 2026-11-16), which changed the code: statements those phases made false now give the current state and the commit that changed it, and develop's state where it explains a finding. Their runs used Tomcat 9.0.123 via Cargo, JDK 25.0.4.1, MySQL 8.4.13 from `compose.yaml` and, after phase 2, Connector/J 26.10.0; what they saw is marked **[O]** too. Counts and line references in the sections touched by the update were re-checked against the code after phase 2; where a count is still develop's, the text says so. **Updated on 2026-11-29 for phase 6 part 1** (abeb653..ec5d507), which moved the platform: Java 17, Jakarta EE 11 on Tomcat 11.0.29, Jakarta Tags 3.0, commonmark-java 0.32.0, JUnit 6 and UTF-8 message bundles. Section 2.0 and section 3.0 give the stack and the requirements since then; the rest of sections 2–4 still describe the `javax` stack of phases 0–5 where they say "since phase N" without mentioning phase 6. Its runs used Tomcat 11.0.29 via Cargo, JDK 25.0.4.1, MySQL 8.4.13 and Connector/J 26.10.0 [O]. **Phase 6 part 2** (7a0de86..a452603, 2026-11-29) added CI and checked the minimum versions: JDK 17 (Temurin 17.0.21.1 in a container) for the build, the tests and Tomcat 11.0.29, and Tomcat 10.1.62 on JDK 17 [O]; sections 2.0, 2.7, 3.0 and 7 say what changed.*

# Technology stack: Blog (`by.bsuir:blog`)

This document covers the platform the application stands on:
- which technologies and specification levels the code really uses;
- what it needs to build and run;
- how well the pieces fit together;
- where the stack can go.

It complements three other documents:
- `doc/arch.md` covers the architecture.
- `doc/review.md` covers technical defects, referenced here by id, for example "review H1".
- `doc/features.md` covers functionality.

The individual Maven dependencies (versions, scopes, CVEs, upgrade targets) are audited separately in `doc/dependencies.md`. This document mentions them only where they affect the platform as a whole.

**Evidence tags.**
- **[P]**: verified in this project, in its files or in the bytecode compiled from its sources.
- **[E1]**, **[E2]**, …: verified externally. The numbered source is in section 8; all were checked on 2026-11-16.
- **[I]**: inferred, i.e. reasoned from code, specifications or documentation, not observed.
- **[O]**: observed when the phase 0, 1 or 2 work built and ran the app on 2026-11-16.
- **[R]**: recommendation.

**Path conventions.** As in `doc/review.md`:
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `webapp/` means `src/main/webapp/`.
- `db.properties` and the message bundles are in `src/main/resources/`. `create.sql` was there too until phase 2 moved it to `src/main/sql/` (30f3756).
- **Since phase B part 4 of `doc/cloud-plan.md`** the DDL is in the migration scripts `src/main/resources/db/migrations/V001__schema.sql` and `V002__grants.sql` (applied by the hand-written runner `by.bsuir.blog.migrate.Migrate`), the seed data in `src/main/sql/seed-dev.sql`, and `create.sql` only drops and recreates the empty database and creates the development accounts. Citations of `create.sql` lines below refer to the file before that change.

**Method.**
- **Tools.** `mvn` and `java` are not on PATH. The JDK bundled with the VS Code Java extension (Eclipse Temurin 25.0.4.1, under `~/.vscode/extensions/redhat.java-1.58.0-linux-x64/jre/`) provided `javac`, `javap`, `jdeps`, `jdeprscan` and `jar`.
- **Compilation.** All 141 develop source files were compiled with `javac --release N`, for N = 8, 11, 17, 21 and 25.
  - The classpath held `javax.servlet-api-3.1.0.jar`, `jbcrypt-0.4.jar`, `log4j-api-2.16.0.jar` and `jakarta.servlet.jsp.jstl-1.2.6.jar` from `~/.m2`. The JSTL jar is needed only because of one unused import (`doc/review.md` H6); without it `javac` fails.
  - The output went to the session scratchpad, not to the project.
  - The resulting bytecode was disassembled to list every external API member the code calls.
- **Dependency set.** It was taken from the IDE, not from a Maven run:
  - The VS Code Java extension's embedded Maven (m2e) resolved the project on 2026-11-16 at 11:54. The `m2e-lastUpdated.properties` markers in `~/.m2` show this.
  - Its classpath cache lists the resolved jars in Maven order. The file is `~/.config/Code/User/workspaceStorage/<id>/redhat.java/jdt_ws/.metadata/.plugins/org.eclipse.jdt.core/variablesAndContainers.dat`.
  - `target/classes` holds IDE-compiled classes with class-file major version 52 (Java 8).
- **Counts** come from `grep` over the sources unless stated otherwise.
- **External facts** come from the primary sources in section 8.
- **After phase 2.** Counts in section 2 were redone by `grep` over the phase 2 sources (148 main source files), and `jdeps` and `jdeprscan` were re-run on a copy of the classes the phase 2 build compiled (167 classes). Nothing was recompiled for this update, and the counts taken from bytecode (call sites, `-Xlint` warnings) are still develop's.

## 1. Summary

**The stack:**
- **Language:** Java 8, both declared and actually required.
  - The code uses lambdas, method references, streams, `Optional` and `java.time.Instant`, and nothing newer.
  - It compiles unchanged up to Java 25.
- **Web:** Servlet, JSP and JSTL 1.2 on the `javax.*` namespace.
  - On develop, one servlet and one filter are declared in a Servlet 3.1 `web.xml`. After phase 2 it declares one servlet, three filters, two listeners and two error pages.
  - On develop the Java code calls only Servlet 2.x-era methods. Since phase 1 it also calls `HttpServletRequest.changeSessionId()`, a Servlet 3.1 method (4868ab0, f291ff4). The descriptor uses Servlet 3.0 features.
  - The JSPs use JSP 2.1-level features and EL without any 3.0 syntax.
- **Persistence:** plain JDBC behind a hand-written pool, with the MySQL driver loaded by class name: Connector/J 8.0.16 on develop, 26.10.0 since phase 2 (de8d0db).
  - The schema is MySQL-dialect DDL; its character set was `utf8` (utf8mb3) on develop and is `utf8mb4` since phase 1 (e28a6a4).
- **Libraries:** jBCrypt (2 methods used on develop, 3 since phase 1 added `hashpw`), commons-lang3 (1 method, called only from a TLD function; since phase 5 from `view.Markdown`) and, since develop, Log4j 2 for logging. Phase 5 part 1 added commonmark-java 0.21.0 for Markdown in posts (`doc/dependencies.md` §11).
- **Front end:** server-rendered HTML5 and two CSS files; no JavaScript until phase 7 part 2, which added one optional local script, `js/menu.js` (about 2 KB, no library), that only closes the two menus. Google Fonts was loaded from Google at runtime until phase 5; since phase 5 part 3 the font is served by the application and no page makes a third-party request (§2.5).
- **Build and deploy on develop:** Maven with `war` packaging.
  - Only `tomcat7-maven-plugin` 2.2 is declared; it deploys through Tomcat's manager text interface.
  - All core plugins are left at Maven's defaults.
- **Tooling on develop:** a logging library (Log4j 2.16.0) and nothing else: no tests, linter, CI, container files or Maven wrapper.
- **Phase 0 added** a Maven wrapper (Maven 3.9.16), pinned plugins and `maven.compiler.release` 8, 32 JUnit 5 tests, Cargo for a local Tomcat 9.0.123, and a Compose file for MySQL 8.4.13 that has not been run (section 2.6).
- **Phase 6 part 1 (2026-11-29)** moved the platform: `maven.compiler.release` 17, the `jakarta.*` namespace (Servlet 6.1, Pages 4.0, EL 6.0, Jakarta Tags 3.0), Tomcat 11.0.29 through Cargo, `log4j-jakarta-web`, commonmark-java 0.32.0, JUnit 6.1.3, UTF-8 message bundles, and Cargo's remote deployer instead of `tomcat7-maven-plugin` (sections 2.0 and 5.2). **Phase 6 part 2** added CI on GitHub Actions and browser checks in three engines, and verified JDK 17 and Tomcat 10.1 (sections 2.7 and 3.0).
- **Phases 1 and 2** fixed the platform-level defects found below: UTF-8 request decoding, an escaped Russian bundle, a `utf8mb4` schema, explicit UTC and UTF-8 on the JDBC connection, error pages, Connector/J 26.10.0, a driver that is deregistered on undeploy, and database settings that the environment can override. The Compose file was run for the first time and works [O], and there are 110 tests.

**Main findings:**
1. **The `javax`/`jakarta` line falls between Tomcat 9 and Tomcat 10.**
   - The WAR runs as written on Tomcat 9.0.x (Servlet 4.0), and would on its planned 9.1.x successor.
   - Tomcat 10.0 and later need a namespace migration [P][E1][E4].
   - Tomcat 9.0.x support ends on **31 March 2027**. A 9.1.x branch will get releases until **31 December 2030** [E3].
   - **Settled in phase 6 part 1:** the code is on `jakarta.*` and runs on Tomcat 11; it no longer runs on Tomcat 9, so the 2027 date no longer applies to it.
2. **The versions the project was built around are out of support, except Java 8 itself.**
   - The containers that implement exactly Servlet 3.1 (Tomcat 8.0 and 8.5) are end-of-life.
   - So is the Tomcat 7 that `tomcat7:run` embeds.
   - So are MySQL 5.6, 5.7 and 8.0, the only servers Connector/J 8.0.16 lists. MySQL 8.0 went out of support on 21 April 2026 [E1][E14][E19].
   - The current Connector/J (26.10) supports only MySQL 8.4 and later [E22]. Database server and driver therefore have to move together. **Phase 2 moved both:** Connector/J 26.10.0 (de8d0db) with MySQL 8.4.13 [O].
3. **The platform pieces do not fit together cleanly.**
   - On develop, three copies of the Servlet API and three of the EL API reach the compile classpath, and 14 jars (13,089,261 bytes) land in `WEB-INF/lib` for an application of about 0.3 MB. Most of it is API that the container provides and ignores [P][E6]. **Phase 0 fixed this:** 9 jars, 10,619,484 bytes, no Servlet or EL API jar [O]. After phase 2: 8 jars, 9,523,810 bytes, without `protobuf-java` [O].
   - A Java 8 runtime garbles the Russian UI (review B7) [E13]. On JDK 25 it renders correctly [O]. **Fixed in phase 1** (6197baa): the Russian bundle is ASCII with `\uXXXX` escapes, which every Java version reads the same way.
   - On Tomcat 9, POST bodies are decoded as ISO-8859-1. Unlike Tomcat 10+, Tomcat 9's default `conf/web.xml` does not set UTF-8 [E7]. Observed: a Cyrillic login from a form is stored garbled [O]. **Fixed in phase 1** by `EncodingFilter` (75a8826).
   - Nothing pins time zones. **Fixed in phases 1 and 2:** the JDBC connection uses UTC (5cec53c, de8d0db) [O]. Plugin versions were not pinned on develop; phase 0 pinned them.
4. **Recommended path** (details in section 5):
   - **Now:** Tomcat 9.0.x on JDK 21 or 25 and MySQL 8.4 LTS.
     - A cleaned POM with pinned plugins — **done in phase 0**.
     - A Servlet 4.0 `web.xml` with UTF-8 request encoding — the UTF-8 decoding is **done in phase 1** with a filter (75a8826); the Servlet 4.0 descriptor is still to do.
     - Docker Compose for MySQL, and Cargo for a local Tomcat — **done in phase 0**; the Compose file was first run in phase 2 and works [O].
     - MySQL 8.4 LTS with a supported driver — **done in phase 2** (de8d0db).
   - **Then,** once the app works and before Tomcat 9.0 support ends: a mechanical migration to Jakarta EE on Tomcat 11 (Java 17+). **Done in phase 6 part 1** (section 5.2).

## 2. Stack inventory as actually used

### 2.0 Since phase 6 part 1

*Phase 6 part 1 (abeb653..ec5d507, 2026-11-29). The subsections after this one describe the `javax` stack before it, with their own history.*

| Item | Now | Basis |
|---|---|---|
| Language | `maven.compiler.release` 17 (abeb653); class files major version 61. The code compiled unchanged at 17, with no compiler or deprecation warning; it uses no Java 9+ language feature yet | [P] |
| Namespace | `jakarta.servlet` only: 140 import lines in 77 files (113 in 53 main files, 27 in 24 test files), and the two function signatures of `blog.tld` (7e5d423). No `javax.servlet` is left; `javax.xml` in `RssFeedTest` is the JDK's | [P] |
| Servlet API | `jakarta.servlet-api` 6.1.0, `provided`; `web.xml` on the Servlet 6.1 schema (`https://jakarta.ee/xml/ns/jakartaee`, `web-app_6_1.xsd`) | [P] |
| Pages (JSP) and EL | `jakarta.servlet.jsp-api` 4.0.0, `provided`, for the IDE only (no Java class uses it); EL comes from Tomcat (6.0), no API declared. `blog.tld` on the Pages 4.0 TLD schema (`web-jsptaglibrary_4_0.xsd`) | [P] |
| Jakarta Tags (JSTL) | `org.glassfish.web:jakarta.servlet.jsp.jstl` 3.0.1 and `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api` 3.0.2 (with the Servlet and EL APIs its POM declares in compile scope excluded), packaged. URIs `jakarta.tags.core`, `jakarta.tags.fmt`, `jakarta.tags.functions` (`base.jspf:1-3`, 0582336); the jar also registers the `java.sun.com` URIs, on copies of its JSTL 1.1/1.2 descriptors | [P] |
| Logging | `log4j-jakarta-web` 2.26.1 instead of `log4j-web`; same listener and filter classes, same `isLog4jAutoInitializationDisabled` parameter, so `web.xml` keeps them | [P]; [O] |
| Markdown | commonmark-java 0.32.0 (948b629), class-file version 55 | [P] |
| Tests | JUnit 6.1.3 (8cb2634): 573 unit tests, 111 integration tests (after phase 7 part 2) | [O] |
| Message bundles | UTF-8 with no escapes (058bcba); read as UTF-8 by `PropertyResourceBundle` since Java 9 [E13] | [P]; [O] |
| Container | Tomcat 11.0.29 (2026-11-09) through Cargo 1.10.30, `tomcat11x`, with the JVM options of Tomcat's `catalina.sh` (ec5d507) | [O] |
| Deploy | Cargo's `tomcat11x` remote deployer, execution `manager`: `./mvnw package cargo:redeploy@manager` (6e6f33c); `tomcat7-maven-plugin` removed | [O] |

**Effective levels:** Servlet 6.1 is declared; the code calls nothing newer than Servlet 3.1 (`changeSessionId`). **Phase 6 part 2:** the sources compile and the unit tests pass against `jakarta.servlet-api` 6.0.0 and `jakarta.servlet.jsp-api` 3.1.1 (a scratch copy of the POM) [O], and Tomcat 10.1.62 (Servlet 6.0) on JDK 17 runs the WAR: it logs `Unknown version string [6.1]. Default version will be used.` for `web.xml` and otherwise behaves as Tomcat 11 (smoke check and browser checks passed, clean shutdown) [O].

### 2.1 Language and JDK

| Item | Declared | Actually used | Basis |
|---|---|---|---|
| Source/target | Develop: `maven.compiler.source` and `target` 1.8 (`pom.xml:12-13`), no `maven.compiler.release`. Phase 0: `maven.compiler.release` 8 | Java 8 language and API, nothing newer | [P] |
| Class files | — | Major version 52 (Java 8) in `target/classes` | [P] |
| Source encoding | `project.build.sourceEncoding` UTF-8 (`pom.xml:11`) | — | [P] |

**Java 8 features in use** (counted by grep, confirmed in bytecode on develop; recounted by grep after phase 2) [P]:
- **Lambdas:** 5, in 4 files:
  - `service/impl/PostServiceImpl.java:234`;
  - `mapper/impl/CriteriaInsertImpl.java:79-80`;
  - `mapper/impl/CriteriaUpdateImpl.java:83-84`;
  - `mapper/util/QueryUtils.java:9-10`.
- **Method references:** 84 after phase 2 (86 on develop). 71 are in the 7 `metadata/impl/*Metadata` classes: getter/setter pairs and constructors, for example `PostEntityMetadata.java:25-34`. Develop added 15 in services; after phase 2, 12 remain there: exception constructors passed to `orElseThrow` (e.g. `PostServiceImpl.java:71`) and `this::convertToPostComment` (`PostCommentServiceImpl.java:51,66`). Phase 1 added `Character::isISOControl` (`service/util/ValidationUtil.java:54`, b3d0db3). On develop the lambdas and method references compiled to 91 `invokedynamic` call sites; that bytecode count was not redone.
- **Streams:** `.stream()` 6 times, using `filter`, `forEach`, `map` and `collect(Collectors.toList())`, and since phase 1 one `String.codePoints().anyMatch(...)` (`ValidationUtil.java:54`). `Iterable.forEach` is no longer called.
- **`Optional`:** 107 lines in 32 files after phase 2 (develop: 100 lines in 30 files), in the repository, service and action layers, and in `ActionFactory.getAction`, which returns one since phase 1 (04bddb2) (on main: 29 lines in 8 files, repositories only). On develop the bytecode called `Optional.get()` 15 times, `isPresent` 13, `orElseThrow` 13, `ofNullable` 10, `of` 5 and `empty` 4.
- **`java.time.Instant`:** 3 uses, only to build a `java.sql.Timestamp`:
  - `UserServiceImpl.java:102`;
  - `PostCommentServiceImpl.java:117`;
  - `PostServiceImpl.java:192`.

  Everywhere else dates are `java.sql.Timestamp` (47 mentions in 11 files).
- **`@FunctionalInterface`:** 3 (`mapper/Constructor.java:3`, `mapper/Getter.java:3`, `mapper/Setter.java:3`).
- **`SecureRandom.getInstanceStrong()`**, a Java 8 API (`service/util/impl/AuthenticationUtilImpl.java:23`).
- **A static interface method,** since phase 1: `Action.notFound(HttpServletResponse)` (`action/Action.java:31`, 845b994).

**Java 7 features in use** [P] (after phase 2):
- try-with-resources: 5 (`mapper/util/ConnectionPoolFactory.java:90`, `mapper/impl/QueryExecutorImpl.java:75,77,92,97`); develop had 3;
- multi-catch: 18, in 9 files (develop: 14, in 6 files);
- the diamond operator: 65, in 22 files (develop: 21 files).

**Not used** [P]:
- default interface methods, `var`, any `switch`, records, text blocks;
- `List.of` / `Map.of`;
- `java.util.logging` (logging goes through Log4j 2, section 2.4);
- reflection beyond `Class.forName`, on develop (`mapper/impl/ConnectionPoolImpl.java:97`). Since phase 2 the driver is loaded in `mapper/util/ConnectionPoolFactory.java:69` (503a917), and `listener/PersistenceListener.java:97-98` calls the driver's `AbandonedConnectionCleanupThread.checkedShutdown()` through `Class.forName`, `getMethod` and `invoke` (ae07432);
- annotations other than `@Override` and `@FunctionalInterface` in the application code, on develop. Since phase 2 there is one `@SuppressWarnings("unchecked")` (`mapper/impl/QueryExecutorImpl.java:162`). The tests use JUnit's `@Test` and `@ParameterizedTest`.

**JDK modules** [P] (re-run on the develop classes, and again on the classes of the phase 2 build):
- `jdeps` reports dependencies on `java.base` and `java.sql` only, and no JDK-internal APIs.
- `jdeprscan --release 25` finds no use of deprecated APIs.

**True minimum JDK: 8** [P].
- Lambdas, method references, streams and `Optional` rule out Java 7.
- This rests on the feature list, not on a compile: JDK 25's `javac` no longer accepts `--release 7`.

**Highest verified compile level: 25** [P].
- The develop sources compile without errors at `--release` 8, 11, 17, 21 and 25. The phase 0, 1 and 2 builds compile the sources of their time with `--release 8` on JDK 25 [O]; the other levels were not re-tried after phases 1 and 2.
- With `-Xlint:all` (and `--release 25`), `javac` reports, on the develop sources, 19 redundant casts, 13 raw types, 46 missing `serialVersionUID`s and 15 unchecked operations; `--release 8` adds 3 "obsolete" option warnings. *(The main version of this document said the only warnings were 13 redundant casts; the same command on main gives 13, 13, 45 and 15.)*

### 2.2 Web tier

| Item | Declared | Actually used | Basis |
|---|---|---|---|
| Servlet API | Schema 3.1 in `webapp/WEB-INF/web.xml:2-3`. `javax.servlet-api` 3.1.0 is `provided` (`pom.xml:33-38`), but on develop `javaee-api` 8.0.1 (Servlet 4.0) is in compile scope and first on the classpath (`pom.xml:28-32`, review H1). Phase 0 removed `javaee-api` | Java code: on develop, Servlet 2.x-era methods only (listed below). Since phase 1 also `HttpServletRequest.changeSessionId()`, a Servlet 3.1 method, on log-in and sign-up (`action/impl/LoginAction.java:73`, `SignUpAction.java:71`; 4868ab0, f291ff4). Descriptor: Servlet 3.0 features, on develop `<cookie-config><http-only>` and `<tracking-mode>` (`web.xml:7-10`), and since phase 2 `<dispatcher>ASYNC</dispatcher>` in the `Log4jServletFilter` mapping (`web.xml:85`). Nothing from 4.0 | [P] |
| Namespace | `javax.*` | On develop, 58 `import javax.servlet…` lines in 19 files: 16 files in `action/`, plus `controller/Controller.java`, `filter/LocaleFilter.java` and `filter/AuthenticationFilter.java`. After phase 2, 66 lines in 21 files: `filter/EncodingFilter.java` (75a8826) and `listener/PersistenceListener.java` (ae07432) are new | [P] |
| Registration | `web.xml` only | On develop: one servlet, `Controller` on `/controller`, load-on-startup; one filter, `LocaleFilter` on `/controller`; develop's `AuthenticationFilter` is not declared; no `@WebServlet`-style annotations, no listeners, no `<error-page>`, no `<welcome-file-list>`. After phase 2: the same servlet (`web.xml:48-57`); two listeners, `Log4jServletContextListener` and `PersistenceListener`, in that order (`web.xml:38-46`, ae07432); three filters, in this order: `EncodingFilter` on `/*` (`web.xml:62-70`, 75a8826), `Log4jServletFilter` on `/*` for all dispatcher types (`:73-86`, ae07432) and `LocaleFilter` on `/controller` (`:88-96`); error pages for 404 and 500 (`:98-107`; 04bddb2, fb0266c). `AuthenticationFilter` is still empty and undeclared, and there are still no annotations and no `<welcome-file-list>`. Phase 2 disables `log4j-web`'s Servlet 3.0 container initializer (`isLog4jAutoInitializationDisabled`, `web.xml:33-36`) and declares its listener and filter instead | [P] |
| JSP | `javax.servlet.jsp-api` 2.3.1 `provided` (`pom.xml:39-44`); no JSP version in any descriptor | JSP 2.0 features: `include-prelude`, tag files via `tagdir`, `<jsp:doBody/>`, EL functions. JSP 2.1 features: `trim-directive-whitespaces` and `default-content-type` (`web.xml:20-21`), and `trimDirectiveWhitespaces` (`webapp/WEB-INF/tags/template/base.tag:1`). No scriptlets, expressions or declarations, although `scripting-invalid` is `false` (`web.xml:18`) | [P]; feature-to-version mapping [I] |
| EL | `org.glassfish:javax.el` 3.0.0 bundled on develop (`pom.xml:50-54`); removed in phase 0 | 66 `${…}` expressions after phase 2 (62 on develop) and no `#{…}`. Only property access, `==`, `!=`, `null`, 3 functions and, since phase 1, `empty` and one `?:` (`base.jspf:8`). No EL 3.0 syntax (lambdas, `->`, `;`, `+=`, collection literals, streams). EL 2.1 is enough | [P] |
| JSTL | `org.glassfish.web:jakarta.servlet.jsp.jstl` 1.2.6, compile scope. Its packages are `javax`, despite the artifact name | URIs `http://java.sun.com/jsp/jstl/core`, `…/fmt` and `…/functions` (`webapp/WEB-INF/fragment/base.jspf:1-3`). No `sql:` or `x:` tags. Tag and function counts below the table | [P] |
| Custom TLD | `webapp/WEB-INF/tld/blog.tld`: JSP 2.1 TLD schema, URI `http://www.blog.com/jsp/tld/blog` (`:1-7`) | One EL function, `blog:abbreviate`, mapped to `org.apache.commons.lang3.StringUtils.abbreviate(String,int)` (`:16-20`). It is used once (`webapp/WEB-INF/fragment/post.jspf:49`) | [P] |
| Tag files | `webapp/WEB-INF/tags/template/base.tag` | The page layout. On develop 7 of the 9 pages use it. After phase 1, 9 of the 11 pages do, including the new `notFound.jsp` and `error.jsp`; `login.jsp` and `signUp.jsp` (develop's `signin.jsp`, renamed in 7cd9bab) build their own HTML | [P] |
| Includes | On develop, `include-prelude` adds `style.html` and `base.jspf` to every `*.jsp` and `*.jspf`. Since phase 1 it adds only `base.jspf` (`web.xml:14-22`, prelude at `:19`; 0ac36f1) | `base.jspf` declares the taglibs and sets the locale and bundle (`:8-9`), falling back to English when the session has no language (04bddb2). `index.jsp:1` relies on the prelude for the `c:` prefix. The stylesheet links, now `fragment/style.jspf`, are included inside `<head>` by `base.tag:10`, `login.jsp:11` and `signUp.jsp:12` | [P] |
| Filters | `LocaleFilter`, and since phase 1 `EncodingFilter`, `implements Filter` | Both override `init` and `destroy` explicitly (`filter/LocaleFilter.java:66,69`, `filter/EncodingFilter.java:36,40`), so they do not depend on Servlet 4.0's default methods | [P] |
| Session | `web.xml:5-11`: 30-minute timeout, HttpOnly cookie, cookie-only tracking | No `<secure>` flag and no SameSite attribute (Tomcat's default is unset [E10]). No `META-INF/context.xml` | [P] |

**JSTL usage** [P] (after phase 2; develop's counts in brackets where they differ):
- **Tags:** `c:param` 49, `c:url` 36 [34], `fmt:message` 59 [48], `c:out` 26 [25], `c:choose`/`c:when`/`c:otherwise` 6 each [7], `c:forEach` 5, `c:if` 3 [2], `c:redirect` 1, `fmt:setLocale` 1, `fmt:setBundle` 1.
- **Functions:** `fn:length` 5, `fn:trim` 1.

**Servlet API members called**, from the compiled develop bytecode [P]:
- `getParameter` (21 call sites), `setAttribute` on the request (23), `getSession()` (8);
- `HttpSession.getAttribute` (8), `setAttribute` (5) and `invalidate` (1, develop's logout);
- `getRequestURL` (2), `getQueryString` (2);
- `getRequestDispatcher` with `RequestDispatcher.forward` (1);
- `HttpServletResponse.sendRedirect` (2), `setHeader` (1);
- `FilterChain.doFilter` (1);
- `HttpServlet.init()` / `destroy()` and `new ServletException(String, Throwable)`.

All of these predate Servlet 3.0 [I].

**Added by phases 1 and 2**, from the sources [P]:
- `HttpServletRequest.changeSessionId()` (2; 4868ab0, f291ff4). **Servlet 3.1** [I].
- `HttpServletResponse.sendError` (2) and `setStatus` (1) for the 404 and 500 pages (04bddb2, fb0266c, 845b994), and `isCommitted` (1).
- `getMethod` and `getRequestURI`, for the controller's error log (fb0266c).
- `ServletRequest.getCharacterEncoding` / `setCharacterEncoding` and `ServletResponse.setCharacterEncoding`, in `EncodingFilter` (75a8826).
- `ServletContextListener`, in `PersistenceListener` (ae07432).
- The controller no longer constructs a `ServletException`.

Apart from `changeSessionId`, these predate Servlet 3.0 [I].

**Effective levels:** on develop, Servlet 3.0 (because of the descriptor). Since phase 1, **Servlet 3.1**, because of `changeSessionId()`. JSP 2.1, EL 2.1 and JSTL 1.2 [I]. The descriptor declares 3.1, so a container must support Servlet 3.1, which means Tomcat 8.0 or later [E1].

### 2.3 Persistence

| Item | Declared | Actually used | Basis |
|---|---|---|---|
| Access | — | Plain JDBC through `java.sql` only, with a hand-written pool (`mapper/impl/ConnectionPoolImpl.java`). No `DataSource`, no JNDI. Phase 2 improved the pool in place (503a917..d30d998): connections come from a `ConnectionFactory`, are validated on borrow and discarded when broken, the wait for one is bounded, they are retired after a maximum lifetime, and `closeAll` is final. `listener/PersistenceListener.java` starts the pool and closes it at shutdown (ae07432) | [P] |
| JDBC calls | — | Calls listed below the table | [P]; JDBC version [I] |
| Java ↔ SQL types | — | `Long` (12 columns), `String` (14), `Timestamp` (5) and `Boolean` (1), from the metadata classes. Since phase 2 the entity field for the nullable `u_ui_id` is a `Long` too, not a `long` (5d2ee8b) | [P] |
| Driver | On develop `mysql:mysql-connector-java` 8.0.16, compile scope (`pom.xml:23-27`), `runtime` since phase 0; observed to connect to MySQL 8.4.13 with `caching_sha2_password` over TLS [O]. It brings in `protobuf-java` 3.6.1, which serves only the driver's X DevAPI. **Since phase 2** `com.mysql:mysql-connector-j` 26.10.0, `runtime`, with `protobuf-java` excluded (`pom.xml:56-70`, de8d0db); observed to work with MySQL 8.4.13 [O] | `com.mysql.cj.jdbc.Driver` is loaded by name from `db.properties:8` via `Class.forName`: on develop before every connect (`ConnectionPoolImpl.java:97`), since phase 2 once (`mapper/util/ConnectionPoolFactory.java:69`, 503a917). JDBC 4 auto-loading does not make this unnecessary: under Tomcat, `DriverManager` scans for drivers once, at Tomcat's startup, so a driver in `WEB-INF/lib` is not found and has to be registered explicitly [E29] | [P]; [E29] |
| URL | On develop `jdbc:mysql://localhost/blog` (`db.properties:2`): default port, no properties, so the driver's defaults applied. **Since phase 2** (`db.properties:20`): `jdbc:mysql://localhost:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8&connectTimeout=5000&socketTimeout=10000` | Phase 1 added `serverTimezone=UTC`, `sessionVariables=time_zone='%2B00:00'` and `characterEncoding=UTF-8` (5cec53c). Phase 2 uses the 26.x names: `connectionTimeZone` (of which `serverTimezone` is now an alias) and `forceConnectionTimeZoneToSession` instead of `sessionVariables` (de8d0db). `connectTimeout` bounds the TCP connect; `socketTimeout` bounds every read, including the handshake, which hung requests while the database container was paused (2b11202). Still no `sslMode`/`useSSL`, so the driver's TLS default applies. Sections 4.3 and 4.4 give the observed effect | [P]; [O] |
| Configuration source | `db.properties`, read from the classpath (`mapper/util/ConnectionPoolFactory.java:84-113,148-150`) | Baked into the WAR (review H3). **Since phase 2** every key can be overridden by an environment variable `BLOG_DB_` plus the key in upper snake case, such as `BLOG_DB_URL` or `BLOG_DB_PASSWORD` (`ConnectionPoolFactory.java:99-107,116-125`, 7d51f2f). A variable that is set wins, even if empty; only the names of overridden keys are logged. The file now holds local development defaults only: the account `blog` / `blog-dev` (`db.properties:22-23`), which `create.sql` creates with SELECT, INSERT, UPDATE and DELETE on `blog.*` (561d1c0), instead of `root`/`root`, and the pool settings (`db.properties:32-37`) | [P] |
| Schema dialect | `create.sql` (`src/main/sql/` since 30f3756); since phase B part 4 `db/migrations/V001__schema.sql` | MySQL-specific; details below the table | [P] |
| Seed-data syntax | `create.sql:122-229`; since phase B part 4 `src/main/sql/seed-dev.sql` | Relies on MySQL's default `sql_mode`; details below the table | [P]; mode behaviour [I] |
| SQL in code | 11 raw SQL statements in 3 repositories: `repository/impl/TagRepositoryImpl.java:41-42,52,74,84`, `PostCommentRepositoryImpl.java:71-72`, `PostRepositoryImpl.java:55-57,68-69,80,90-92,102-104,114-115`. The criteria layer emits `SELECT/INSERT/UPDATE/DELETE … WHERE col=?` and `ORDER BY` (`mapper/impl/AbstractCommonQuery.java:42-50`) | Portable joins, equality filters, `ORDER BY` and, since phase 1, `COALESCE` (20fdb02); details below the table | [P]; keyword status [I] |

**JDBC calls** after phase 2 [P]:
- `DriverManager.getConnection(url, user, password)` (`mapper/impl/ConnectionFactoryImpl.java:29`).
- `prepareStatement`, with `RETURN_GENERATED_KEYS` for writes (`mapper/impl/QueryExecutorImpl.java:75,92`).
- `setObject` for every parameter (`:185`).
- `executeQuery` and `executeUpdate` (`:77,94`).
- `ResultSet.getObject(String, Class)` for every column (`:169`). This is a JDBC 4.1 (Java 7) method [I].
- `getGeneratedKeys` and `getLong` (`:97,99`).
- `Connection.isValid(int)` before an idle connection is lent (`mapper/impl/ConnectionPoolImpl.java:154`, cd467cc). This is a JDBC 4.0 (Java 6) method [I].
- `close`: on connections in `ConnectionPoolImpl.java:344`, and on statements and result sets through try-with-resources.
- Develop also called `setAutoCommit`, `commit`, `rollback` and `isClosed`. Since d30d998 each statement runs in auto-commit mode, the mode the pool lends connections in, so none of them is called any more.
- At shutdown, `DriverManager.getDrivers` and `deregisterDriver` (`listener/PersistenceListener.java:75,82`, ae07432).

**Schema dialect** (`create.sql`, after phase 2) [P]:
- `SET NAMES utf8mb4` (`:22`), `DROP DATABASE IF EXISTS` and `USE` (`:24,29`).
- `DEFAULT CHARACTER SET 'utf8mb4' DEFAULT COLLATE 'utf8mb4_unicode_ci'` (`:26-27`); develop had `utf8` / `utf8_unicode_ci` (e28a6a4).
- `CREATE USER IF NOT EXISTS 'blog'@'%'` and `GRANT SELECT, INSERT, UPDATE, DELETE ON blog.*` (`:38-39`, 561d1c0).
- `BIGINT UNSIGNED … AUTO_INCREMENT` keys, and `ENGINE = InnoDB` on all 8 tables.
- `BOOLEAN` (a synonym of `TINYINT(1)`) for `p_published` (`:80`); develop wrote `TINYINT(1)`, which MySQL 8.4 warns about (e28a6a4). And `TEXT`.
- `DATETIME` without fractional seconds (`:50,82-84,98`).
- Foreign keys with `ON DELETE/UPDATE CASCADE` or `NO ACTION`. All of them reference primary keys.

**Seed-data syntax** depends on MySQL's default `sql_mode`:
- double-quoted string literals (`:156-158`), which break under `ANSI_QUOTES`;
- backslash-escaped quotes (`:174-175`), which break under `NO_BACKSLASH_ESCAPES`;
- unpadded date literals such as `'2021-1-6 14:00:00'` (`:165,170`).

**SQL in code** [P]:
- No `LIMIT`, CTEs, window functions, JSON, upserts, backtick quoting or MySQL-specific functions. Since phase 1 one statement uses the standard `COALESCE` (`PostRepositoryImpl.java:57`).
- Eight statements end in `;` inside the string (e.g. `PostRepositoryImpl.java:57`, `PostCommentRepositoryImpl.java:72`, `TagRepositoryImpl.java:42,52`). MySQL accepts this.
- The table name `user` is unquoted. It is a non-reserved keyword in MySQL but reserved in PostgreSQL [I].

**Effective database level:** on develop nothing in `create.sql` or the code needed a feature newer than MySQL 5.5-era InnoDB [I]. Since phase 2, `CREATE USER IF NOT EXISTS` needs MySQL 5.7 or later [I]. The real floor and ceiling come from the driver: 8.0.16 officially supports MySQL 5.6, 5.7 and 8.0 [E19]; 26.10, used since phase 2, supports MySQL 8.4 and higher [E22] (section 3.4).

### 2.4 Security and utility libraries

| Library | Declared | What the code uses | Basis |
|---|---|---|---|
| jBCrypt | `org.mindrot:jbcrypt` 0.4 (`pom.xml:55-59`) | On develop, 2 of its 5 public static methods: `BCrypt.gensalt(int, SecureRandom)` (`AuthenticationUtilImpl.java:32`) and `BCrypt.checkpw` (`:27`); `hashpw` was never called directly, which is the A2 defect. **Since phase 1**, 3: `BCrypt.hashpw(passwd, BCrypt.gensalt(10, RANDOM))` (`AuthenticationUtilImpl.java:47`) and `BCrypt.checkpw` (`:36`), where a hash jBCrypt cannot parse counts as a failed log-in (cf9aa7d). Cost factor 10 (`:19`); randomness from `SecureRandom.getInstanceStrong()` (`:18,23`; review A9) | [P] (bytecode on develop; sources after phase 1) |
| Apache Commons Lang | `commons-lang3` 3.3.2 on develop (`pom.xml:60-65`); 3.21.0 since phase 0 | No Java import at all. One method, `StringUtils.abbreviate(String,int)`, is exposed as the EL function `blog:abbreviate` (`blog.tld:16-20`) and called once (`post.jspf:49`). The 3.3.2 jar has 217 class files. **Phase 5 part 1:** the EL function is gone; `view.Markdown.excerpt` calls the same method from Java | [P] |
| commonmark-java | `org.commonmark:commonmark` 0.21.0 (phase 5 part 1) | `Parser`, `HtmlRenderer` with raw HTML escaped and a project `UrlSanitizer`, and the node visitor, in `view.Markdown`. 0.21.0 is the last release built for Java 8 (class-file version 51; 0.22.0 and later need Java 11). **Phase 6 part 1:** 0.32.0 (948b629) | [P] |
| Log4j 2 | `log4j-api` and `log4j-core` 2.16.0, compile scope, on develop (`pom.xml:66-75`). Phase 0: 2.26.1, `log4j-core` in `runtime` scope, plus `log4j-web` | On develop, from the bytecode: `LogManager.getLogger` (13 call sites), `Logger.error` (11) and `Logger.warn` (1). After phase 2, from the sources: `getLogger` in 9 classes, with `error` 4, `warn` 6, `info` 7, `debug` 4 and `fatal` 1 calls; most actions stopped logging when they started to throw `ActionException` (fb0266c). Configured by `src/main/resources/log4j2.xml`, which since phase 1 writes `blog.log` under `${sys:catalina.base}/logs` (review H5, a8cdd0b). Since phase 2 `web.xml` starts and stops Log4j with its own listener and filter (ae07432); since phase 6 part 1 they come from `log4j-jakarta-web` | [P] |
| JDK crypto | — | `java.security.SecureRandom` only | [P] |

No other security mechanism is part of the stack [P]:
- no container-managed security (develop's `AuthenticationFilter` is empty and undeclared, review A10; still so after phase 2);
- no CSRF filter. On develop there was no encoding filter either; phase 1 added `EncodingFilter` (75a8826, section 4.3);
- no HTTPS configuration (the deploy URL is `http://localhost:8080`, `pom.xml:86` on develop).

Phase 1 added two measures in the application code: the session id is changed on log-in and sign-up (`changeSessionId()`, 4868ab0 and f291ff4), and the logged-in user's login is escaped in the navbar (fc0ee72). Phase 2 made the application connect to MySQL as an account limited to row access in the `blog` schema (561d1c0, section 2.3).

### 2.5 Front end

- **HTML** [P]:
  - The HTML5 doctype comes from `base.tag:6`, `login.jsp:3` and `signUp.jsp:3`. On develop it came after the prelude's output (review B4); since phase 1 it is the first thing in every page, because the stylesheet links moved inside `<head>` (0ac36f1).
  - Forms use a `type="email"` input (`login.jsp:26`) and `placeholder` attributes.
  - There is no `<meta charset>`; the charset comes from the HTTP header (section 4.3).
  - There is no `<meta name="viewport">`.
- **CSS** [P]: two hand-written files, `webapp/css/main.css` (291 lines on develop) and `login.css` (95 lines), plus inline `style` attributes.
  - Features used: flexbox (`main.css:27,137`, `login.css:20`, `postWrite.jsp:3`), `position: sticky` (`main.css:90`), `box-sizing`, and a hover-only dropdown (`main.css:69`).
  - Not used: `url()`, `@import`, `@font-face`, custom properties, media queries.
  - On develop `base.tag:10-11` linked a non-existent `css/style.css` (already in `doc/arch.md` §7); the request was a 404 [O]. Phase 1 removed the link and links `main.css` through `c:url`, so it also loads on the error pages (0ac36f1).
- **External resources at runtime** [P]:
  - On develop every JSP response started with `webapp/WEB-INF/fragment/style.html:1-3`. Since phase 1 the same links are in `webapp/WEB-INF/fragment/style.jspf:2-4`, included inside `<head>` (0ac36f1).
  - It preconnects to `fonts.googleapis.com` and `fonts.gstatic.com` and loads the Roboto Slab family from Google Fonts.
  - This is the only third-party request. Without network access, the CSS falls back to `serif`.
- **JavaScript:** none. There are no `<script>` elements and no inline event handlers [P].
- **Phase 5 part 3 (211df43..73269a3)** [P, O]:
  - **HTML.** Every page starts its `<head>` with `fragment/head.jspf`: `<meta charset="UTF-8">`, `<meta name="viewport" content="width=device-width, initial-scale=1">`, the localised title, the stylesheets and the feed link. The skeleton is skip link, `header`, `nav`, `main id="main"`, `footer` (log-in and sign-up: skip link and `main`); disclosures are `<details>`/`<summary>`; state is exposed with `aria-current`, `aria-invalid`, `aria-describedby` and `role="alert"`.
  - **CSS.** `main.css` (about 1,000 lines) is mobile first with one breakpoint (`min-width: 48em`), custom properties for every colour (with their computed contrast ratios in its header comment), flexbox, `:focus-visible`, `:has()` (the navbar's "Menu" collapse; without it the items show), `overflow-wrap: anywhere`, `position: sticky` on wide screens and two `@font-face` rules; `login.css` adds the log-in card. No inline styles are left. Checked in Chromium only (Playwright 1.65.1) at 360 and 1280 px.
  - **Font.** Roboto Slab 2.002 (Apache License 2.0), weights 400 and 600, WOFF2 subset to Latin and Cyrillic, served from `fonts/roboto-slab/` with `font-display: swap` (`dependencies.md` §12). The Google Fonts links and preconnects are gone; the browser's network log showed no request leaving the server.
  - **JavaScript:** still none. **Phase 7 part 2:** one deferred local file, `js/menu.js`, a progressive enhancement that closes the menus; no inline script and no event-handler attributes (`ViewStructureTest`).

### 2.6 Build and deploy

*Line numbers are the develop POM's (`git show 28e5c76:pom.xml`). The "Phase 0" column gives the state after commit 3f4978e, and the changes of phases 1 and 2 where it says so.*

| Item | State on develop | Phase 0, and later | Basis |
|---|---|---|---|
| Build tool | Maven, POM model 4.0.0, packaging `war`, `finalName` `blog` (`pom.xml:2,5,79`) | The Maven wrapper (script-only, Maven 3.9.16 with a pinned checksum, `.mvn/wrapper/maven-wrapper.properties`); `./mvnw` needs only a JDK 9+ in `JAVA_HOME` | [P]; [O] |
| Declared plugins | Only `org.apache.tomcat.maven:tomcat7-maven-plugin:2.2` (`pom.xml:81-92`). It targets the manager URL `http://localhost:8080/manager/text` and context `/blog`, with credentials in the POM (review A7) | `tomcat7-maven-plugin` kept for deploy only, credentials from `~/.m2/settings.xml`; `cargo-maven3-plugin` 1.10.30 added for local runs. Phase 3 (22c00cb) added, only in the profile `it`, `maven-failsafe-plugin` 3.6.1 (runs the `*IT` tests) and `exec-maven-plugin` 3.6.4 (2026-09-11; starts and removes the Compose MySQL `db-it` around them); both are pinned in `pluginManagement` | [P] |
| Default plugins | Compiler, resources, surefire, war, install, deploy, clean and site are unpinned. They come from the default bindings of whatever Maven version runs [E24]. The IDE's embedded Maven resolved: compiler 3.15.0, resources 3.4.0, surefire 3.5.4, war 3.5.1, install and deploy 3.1.4, clean 3.2.0, site 3.12.1 | Pinned: clean 3.5.0, resources 3.5.0, compiler 3.16.0, surefire 3.6.1, war 3.5.1, install 3.2.0, deploy 3.2.0, dependency 3.11.0 | [P]; [E24] |
| Compiler configuration | Only the `source`/`target` properties. No `release`, no `-parameters`, no lint flags | `maven.compiler.release` 8 | [P] |
| WAR configuration | No `maven-war-plugin` section. `web.xml` exists, so the plugin's missing-`web.xml` check does not matter | Unchanged | [P]; [I] |
| Deploy mechanism | `mvn tomcat7:deploy` / `redeploy` uploads the WAR to a running Tomcat through the manager text interface. The Tomcat side needs a manager user with the `manager-script` role | `./mvnw tomcat7:redeploy` observed to work against a Tomcat 9.0.123 manager | [P]; [O] |
| Local run | `tomcat7:run` would embed Tomcat 7, which supports Servlet 3.0 and EL 2.2 [E1], below the descriptor's 3.1. The plugin's last release was 2.2, on 2013-11-11 [E2] | `./mvnw verify cargo:run` downloads Tomcat 9.0.123 and serves the WAR at `http://localhost:8080/blog/` | [P][E1][E2]; [O] |
| Expected container | Not stated in the build. The 3.1 descriptor and the plugin's manager URL point to a standalone Tomcat 8 or later. Develop's `log4j2.xml:4` names `apache-tomcat-9.0.58`, so the author ran Tomcat 9.0.58 | Tomcat 9.0.123 (`pom.xml` property `tomcat.version`) | [P]; [I] |
| Database setup | Manual: `mysql -u root -p < create.sql`. The script aborts (review F1, observed) | `compose.yaml` starts MySQL 8.4.13 on `127.0.0.1:3306` and loads `create.sql`; not run in phase 0, because the machine had no Docker then. **Phase 1** fixed F1: the script loads on MySQL 8.4.13 with no errors and no warnings (e28a6a4) [O]. **Phase 2** moved it to `src/main/sql/create.sql`, which `compose.yaml` mounts (30f3756); by hand it is `mysql -u root -p < src/main/sql/create.sql`. Compose was then run for the first time, with Docker Engine 29.10.0 and Docker Compose v5.7.1: `mysql:8.4.13` was pulled, the container was healthy after about 10 seconds, `create.sql` ran on first start without errors, and `docker compose down -v` followed by `up` ran it again [O]. **Phase B part 4** (`doc/cloud-plan.md`): Compose runs `src/main/sql/docker-init.sh` instead (create.sql, the migrations, the seed); by hand it is `create.sql`, the runner (`./mvnw -q compile exec:exec@migrate`) and `seed-dev.sql` (README, "Database") [O] | [P]; [O] |

### 2.7 Tooling present or absent

| Tool | State | Basis |
|---|---|---|
| Tests | Develop: none; there is no `src/test`, and JUnit 3.8.1 is declared (`pom.xml:17-22`) but unused. Phase 0: JUnit Jupiter 5.14.4 and 32 tests in `src/test/java` that need no database; `./mvnw clean verify` runs them. After phase 1: 68 tests; after phase 2: 110, still without a database. They cover the mapper (criteria SQL, the executor, the metadata against `create.sql`), the pool with fake connections, including a concurrent test, the configuration's environment overrides, validation, password hashing, the action factory, `EncodingFilter` and the message bundles (`MessageBundlesTest`) | [P]; [O] |
| Logging | Develop: Log4j 2.16.0 (`pom.xml:66-75`), 13 loggers, configured by `log4j2.xml` with a hardcoded Windows path (review H5). `printStackTrace` is gone; `System.out.println` remains once (`filter/LocaleFilter.java:42`). Phase 0: Log4j 2.26.1 with `log4j-web`. Phase 1: the log file is `${sys:catalina.base}/logs/blog.log` (a8cdd0b), and `src/test/resources/log4j2-test.xml` keeps the tests on the console. Phase 2: the last `System.out` became a Log4j debug message (aba1c02), and 9 classes declare a logger | [P] |
| Lint / format | None: no Checkstyle, SpotBugs, PMD, `.editorconfig` or formatter configuration | [P] |
| CI | Develop to phase 6 part 1: none. **Phase 6 part 2** (7a0de86): GitHub Actions, `.github/workflows/ci.yml`, on every push and pull request: `./mvnw -B clean verify` on Temurin 17 and 25 and `./mvnw -B clean verify -Pit` on Temurin 17 with the runner's Docker; actions pinned to commit SHAs (checkout v7.0.1, setup-java v6.3.0, upload-artifact v7.0.2), `contents: read`, Maven cache, reports uploaded on failure. Linted with actionlint 1.7.12; its commands were run in `eclipse-temurin` containers [O]; on GitHub every job passed on `finish-blog` (2026-11-30) and on `phase-7` (2026-12-13) [O] | [P]; [O] |
| Browser checks | **Phase 6 part 2** (a452603): `src/test/browser/`, Playwright 1.65.1 and axe-core 4.14.0 in Microsoft's Playwright image, run by hand with `run.sh` against a running app, outside Maven and CI (`doc/plan.md` phase 6, item 4) | [P]; [O] |
| Containers | Develop: none. Phase 0: `compose.yaml` for MySQL only, untested then; it works since its first run in phase 2 (section 2.6) [O]. Cloud phase B part 2: `META-INF/context.xml` (`RemoteIpValve`). **Cloud phase B item 11** (0abbf30, 6555d4f, 5ff0663): a `Dockerfile` (build on `eclipse-temurin:17.0.21.1_2-jdk`, run on `tomcat:11.0.29-jre17-temurin`, both pinned by digest; the WAR unpacked as the root context; uid 10001; console-only JULI; 487 MB), the Compose profile `app` (the runner once, two instances, nginx 1.30.9 on `127.0.0.1:8081`) and a CI job that builds and starts the image without pushing it (CLAUDE.md, "The container image") | [P]; [O] |
| Maven wrapper | Develop: none. Phase 0: `mvnw`, `mvnw.cmd` and `.mvn/wrapper/maven-wrapper.properties` (Maven 3.9.16) | [P] |
| IDE files | Ignored, not committed. `.gitignore` lists `.classpath`, `.project`, `.vscode/`, `.settings/` and `target/` (Eclipse and VS Code); phase 0 added the wrapper jar | [P] |
| Docs | On develop `README.md` is one line, stored as UTF-16LE with a BOM and CRLF line endings. Phase 0 re-encoded it as UTF-8 and added a build-and-run section | [P] |
| History | Develop: 35 commits, 2022-01-20 to 2022-01-25. `finish-blog` adds the documentation commit and the five phase 0 commits, then a reconciliation commit (0aa9a5f) and the commits of phase 1 (21, e28a6a4..52b1bc8) and phase 2 (15, 503a917..2b11202), all on 2026-11-16 | [P] |

## 3. Runtime requirements and compatibility

### 3.0 Since phase 6 part 1

- **To build:** a JDK 17 or newer in `JAVA_HOME` (`maven.compiler.release` 17, JUnit 6). Verified with JDK 25.0.4.1 [O] and, in phase 6 part 2, with Temurin 17.0.21.1 and 25.0.5.1 in containers: 561 unit tests, and on 17 also the 107 integration tests [O]. CI builds on 17 and 25.
- **To run:** Tomcat 11 (Jakarta EE 11) with Java 17 or newer is the target. Observed: Tomcat 11.0.29 on JDK 25.0.4.1 (phase 6 part 1) and on Temurin 17.0.21.1 (phase 6 part 2, Cargo in a container) [O]. Tomcat 10.1.62 (Servlet 6.0) on Temurin 17.0.21.1 also runs it, with a warning about the 6.1 descriptor [O]; it is not tested regularly, and a Servlet 6.1 API in the code would break it unnoticed. Tomcat 9 and older cannot run it (`javax`).
- **Database:** unchanged, MySQL 8.4 or later with Connector/J 26.10.0.
- **Locally:** `docker compose up -d db` and `./mvnw verify cargo:run` (Tomcat 11.0.29).
- **In a container (cloud phase B item 11):** the image runs Tomcat 11.0.29 on Temurin JRE 17.0.21.1 (Ubuntu 26.04) with the application at the root context; it is what Cloud Run will run, and `docker compose --profile app up -d --build --wait` runs two instances of it behind nginx [O].

The subsections below describe the requirements before phase 6.

### 3.1 What a machine needs today

**To build (develop):**
- **A JDK 8 or newer** [P].
  - With JDK 9+ and only `source`/`target` set, `javac` compiles against the newer JDK's class library. Accidental use of post-8 APIs would then go unnoticed.
  - `maven.compiler.release` closes that gap [I][R].
- **Maven 3.9.x or 3.10.x.** Both need JDK 8 or newer to run [E24].
  - The current releases are 3.10.1 (recommended) and 3.9.16 (still maintained).
  - 4.0.0-rc-7 is a preview. It needs JDK 17 and is marked "NOT safe for production use".
- **Network access to Maven Central.** No repository is configured; the POM relies on the default [P].
- **Not a very old Maven.** Its default `maven-war-plugin` could be older than 3.1.0 [E25].
  - Such versions fail on JDK 9+ with an XStream reflection error (MWAR-405, fixed in 3.1.0).
  - Which Maven releases bind which default plugin versions was not checked.

**To build after phase 0:** a JDK 9 or newer in `JAVA_HOME` (because of `maven.compiler.release` 8) and network access to Maven Central. The wrapper downloads Maven 3.9.16, and all lifecycle plugins are pinned. Building was verified with JDK 25.0.4.1 [O]. On this machine the only JDK is the one bundled in the VS Code Java extension, which is not on `PATH`, so `JAVA_HOME` must point at it.

**To run:**
- **A container:** one implementing Servlet 3.1 to 4.0 on the `javax` namespace. In practice that is Tomcat 9.0.x (section 3.2).
- **A JDK:** 8 or newer for the code. On develop, 9 or newer was needed for correct Russian labels (review B7, [E13]); since phase 1 the Russian bundle is ASCII with `\uXXXX` escapes (6197baa), so any of them will do. `MessageBundlesTest` checks that the bundle decodes correctly as ISO-8859-1, the encoding Java 8 reads bundles in; the app was not run on a Java 8 runtime.
- **A database server:** on develop, MySQL 5.6, 5.7 or 8.0, per the driver's documentation [E19]; 8.4 LTS was not documented for that driver, but MySQL 8.4.13 worked with it [O]. **Since phase 2** (Connector/J 26.10.0), MySQL 8.4 or later [E22]; 8.4.13 is observed to work [O] (section 3.4).
  - This machine has no installed MySQL. The phase 0 run used MySQL 8.4.13 without recording how that server was provided. Since phase 2 the machine has Docker Engine 29.10.0 and Docker Compose v5.7.1, and `docker compose up -d db` provides MySQL 8.4.13 (section 2.6) [O].
- **The `blog` database:** created by `create.sql`, either by Compose on first start or by hand with the `mysql` client. Review F1 is fixed (e28a6a4). Since phase B part 4 its tables come from the migration scripts and the runner (or, in the Compose container, the `mysql` client), and its data from `seed-dev.sql`.
  - On develop the credentials were `root`/`root` (`db.properties:3-4`), and changing them meant rebuilding the WAR. Since phase 2 the app connects as `blog` / `blog-dev`, an account `create.sql` creates with row access to `blog.*` only (`db.properties:22-23`, 561d1c0), and any setting can be given through `BLOG_DB_*` environment variables without rebuilding (7d51f2f; section 2.3).
- **The context path:** the app must be deployed under `/blog` (review B5).

### 3.2 Servlet containers

**The decisive facts:**
- The code compiles against, and calls, `javax.servlet.*`.
- Tomcat 10.0 moved every Servlet, JSP, EL and WebSocket API to `jakarta.*`. The migration guide says applications must be recompiled against the new APIs [E4].
- Tomcat 9 is the last line that implements the Java EE (`javax`) specifications [E1][E4].

| Tomcat | Servlet / JSP / EL | Minimum Java [E1] | Status on 2026-11-16 [E1][E2][E3] | Runs this WAR as written? |
|---|---|---|---|---|
| 7.0.x | 3.0 / 2.2 / 2.2 | 6 (7 for WebSocket) | EOL 2021-03-31 | On develop: probably, with warnings. That code needed only Servlet 3.0 features, but the descriptor says 3.1 [I, not tested]. **Since phase 1, no:** log-in and sign-up call the Servlet 3.1 method `changeSessionId()`, which Tomcat 7 does not have [I, not tested]. Only relevant through `tomcat7:run` |
| 8.0.x | 3.1 / 2.3 / 3.0 | 7 | EOL 2018-06-30 | Yes; the lowest version that matches the descriptor [I] |
| 8.5.x | 3.1 / 2.3 / 3.0 | 7 | EOL 2024-03-31 | Yes [I] |
| **9.0.x** | 4.0 / 2.3 / 3.0 | 8 | **Supported.** Latest 9.0.124 (2026-11-13). **Support ends 2027-03-31** | **Yes.** The only supported line that does [I]; observed on 9.0.123 [O] |
| 9.1.x (planned) | as 9.0 | as 9.0 | Releases start shortly before 2027-03-31 and continue until **2030-12-31**. It differs from 9.0 only by dropping the APR/native connectors | Yes [I]; the app configures no connectors |
| 10.0.x | 5.0 / 3.0 / 4.0 | 8 | EOL 2022-10-31 | **No.** The first `jakarta` version |
| 10.1.x | 6.0 / 3.1 / 5.0 | 11 | Supported. Latest 10.1.61 (2026-10-12); 10.1.62 by 2026-11-29. No end date set | No; only after migration (section 5.2). **Since phase 6 part 1:** probably, on Java 17+ [I, not tried] |
| 11.0.x | 6.1 / 4.0 / 6.0 | 17 | Supported and the current focus of development. Latest 11.0.29 (2026-11-13). No end date set | No; only after migration. **Since phase 6 part 1: yes,** observed on 11.0.29 [O]; the target |

**Where exactly the line falls.** Before phase 6, Tomcat 9.0.x and 9.1.x ran this WAR and 10.0.0 and later did not; since phase 6 part 1 it is the other way round (Tomcat 11 observed, 10.1 inferred).
- **The failure on Tomcat 10+ would not even be a clean `ClassNotFoundException`** [I]:
  - The WAR bundles `javax.servlet` classes, from `javaee-api` and from `jakarta.servlet-api` 4.0.2 (section 4.1).
  - Tomcat 10+ no longer reserves that package for the container.
  - So `Controller` would load against the bundled `javax.servlet.http.HttpServlet`.
  - It would then fail, because that class is not a `jakarta.servlet.Servlet`.
- **Tomcat 10.1 and 11 can convert a `javax` WAR** [E2][E4]:
  - at deploy time, if the WAR is put in the `webapps-javaee` folder (the Host's `legacyAppBase`);
  - ahead of time, with the Tomcat Migration Tool for Jakarta EE (1.0.13, released 2026-10-05).

  Neither was tried here.

**Other containers:**
- Jetty 12 and 12.1 (Java 17+) still offer an `ee8` environment with `javax` Servlet 4.0 and JSP 2.3. Jetty 9.4, 10 and 11 are EOL [E26].
- A full Java EE 8 application server would also run the WAR, but is out of proportion for this app [R].

### 3.3 JDKs

| JDK | Compiles the sources [P] | Runs on Tomcat 9 | On Tomcat 10.1 / 11 after migration | Temurin builds until at least [E12] | Notes |
|---|---|---|---|---|---|
| 7 | No (lambdas, streams, `Optional`) | — | — | — | — |
| 8 (declared) | Yes (`--release 8`) | Yes | Neither (10.1 needs 11, 11 needs 17) | Dec 2030 | On develop the Russian bundle is garbled (B7, [E13]); since phase 1 it is escaped ASCII and decodes correctly as ISO-8859-1 (6197baa, checked by `MessageBundlesTest`, not run on Java 8) |
| 11 | Yes | Yes | 10.1 only | Oct 2027 | — |
| 17 | Yes | Yes | Both | Oct 2027 | The Tomcat 11 floor |
| 21 | Yes | Yes | Both | Dec 2029 | — |
| 25 | Yes; it is also the JDK used for this check | Yes; observed with 25.0.4.1 on Tomcat 9.0.123 [O]. Official `tomcat:9.0` images ship JDK 8, 11, 17, 21 and 25 variants [E28] | Both | Sep 2031 | Current LTS |

**How "Runs" was judged.** It is inferred, except for JDK 25 on Tomcat 9, which phases 0 to 2 observed. The inference rests on:
- the minimum Java versions [E1];
- the absence of JDK-internal or removed APIs in the code and its runtime libraries [P]:
  - `jdeps --jdk-internals` reports nothing for the app, Connector/J 8.0.16, jBCrypt or commons-lang3, and nothing for the app classes of the phase 2 build or for Connector/J 26.10.0;
  - these libraries and the JSTL implementation are compiled for Java 8 or older (class-file versions 52, 49, 50 and 49). Connector/J 26.10.0 is version 52 too.

**One thing to watch:** Connector/J 8.0.16 references `SecurityManager` APIs. JDK 25 still contains them but marks them for removal (`jdeprscan --for-removal`) [P]. 26.10.0 still does: `com.mysql.cj.jdbc.ConnectionImpl` uses `SecurityManager` and `System.getSecurityManager()`, and its Kerberos, LDAP SASL and SCRAM authentication classes use `AccessController` [P].

### 3.4 Databases

| Server | Status on 2026-11-16 | `create.sql` and the app's SQL | With Connector/J 8.0.16 (develop to phase 1) | With Connector/J 26.10.0 (since phase 2) |
|---|---|---|---|---|
| MySQL 5.6 | Out of support (date not checked) | Develop's script: works [I]. Since phase 2, `CREATE USER IF NOT EXISTS` needs 5.7 or later [I] | Supported [E19] | Not supported [E22] |
| MySQL 5.7 | Oracle Sustaining Support since 2023-10-25 [E14] | Works [I]; see the charset note below | Supported [E19] | Not supported [E22] |
| MySQL 8.0 | End-of-life: Oracle Sustaining Support since 2026-04-21 [E14] | Works [I]. Develop's `utf8` is a deprecated alias of `utf8mb3` [E17]; since phase 1 the schema is `utf8mb4` | Supported [E19] | Not supported [E22] |
| **MySQL 8.4 LTS** | Supported. LTS series get 5 years of premier and 3 years of extended support [E15] | Works; nothing in the schema hits the 8.4 removals (details below the table). On 8.4.13 develop's statements that F1 does not stop run, with deprecation warnings 3719, 3778 and 1681 [O]. **Since phase 1 the whole script loads with no errors and no warnings** (e28a6a4) [O] | Not listed, because the driver predates 8.4. **Works with 8.4.13** (`caching_sha2_password` over TLS) [O] | **Supported** [E22]. **Works with 8.4.13** (de8d0db) [O] |
| MySQL 9.7 LTS | Supported; the current LTS [E14][E15] | Probably works [I]. Develop's `utf8mb3` is still documented there, but its removal is announced for "a future major release" [E17]; the schema no longer uses it | Not listed; unverified | Covered by "8.4 and higher" [E22]; not tested |
| MySQL 26.x Innovation | Supported only until the next Innovation release [E15] | Not checked | Not listed | Covered by "8.4 and higher" [E22]; not tested |
| MariaDB | Not checked | The SQL is generic MySQL dialect and should work [I] | MySQL's driver documents MySQL servers only; not checked | Same; not checked |

**Why `create.sql` works on MySQL 8.4** [P][E16][E17]:
- No `FLOAT`/`DOUBLE` column uses `AUTO_INCREMENT`.
- All foreign keys reference primary keys, so `restrict_fk_on_non_standard_key` does not apply.
- None of the removed statements or new reserved words (`MANUAL`, `PARALLEL`, `QUALIFY`, `TABLESAMPLE`) appear.
- `utf8mb3`, which develop's script used, stays supported for the life of 8.4. Since phase 1 the script uses `utf8mb4` and `BOOLEAN` instead of `TINYINT(1)`, which removed the deprecation warnings (e28a6a4) [O].

**The driver and the server must move together.**
- Every server that Connector/J 8.0.16 supports is now out of support.
- The current Connector/J, 26.10 (released 2026-10-21), documents support for MySQL 8.4 and higher only [E22][E23].
- So upgrading the server to 8.4 LTS is what makes a supported driver possible. The driver upgrade itself depends on review D2; `doc/dependencies.md` covers versions.
- **Phase 2 did this:** review D2 was fixed (5d2ee8b), the driver is Connector/J 26.10.0 (de8d0db), and the server is MySQL 8.4.13 from `compose.yaml` [O].

**With 8.0.16, the connection character set depended on the server.**
- Up to 8.0.25, when `characterEncoding` is not set, Connector/J takes the connection character set from the server's `character_set_server` [E21].
- MySQL 8.x defaults to `utf8mb4` [E18], so Cyrillic round-trips.
- MySQL 5.7's default is `latin1` [I, not checked here]. Cyrillic input would then be lost.
- **Since phase 1** the URL sets `characterEncoding=UTF-8` (5cec53c), so the connection uses `utf8mb4` whatever the server's default. That was checked with 8.0.16 against MySQL 8.4.13 started with `latin1` [O], and with 26.10.0 (section 4.3) [O].

**The server time zone could stop the connection.**
- Before Connector/J 8.0.23, if the driver could not recognise the server's time zone, it could not connect at all unless `serverTimezone` was set [E20]. The release notes' example is `CEST`.
- On develop `db.properties:2` set nothing (review H3). Since phase 1 the URL names the zone (`serverTimezone=UTC`, 5cec53c; `connectionTimeZone=UTC` since de8d0db), and 26.10.0 is past 8.0.23, so this no longer applies (section 4.4).

### 3.5 End-of-life summary

| Component | In this project | Status on 2026-11-16 | Source |
|---|---|---|---|
| Java SE | 8 (target) until phase 5; **17 since phase 6 part 1**. The builds and runs used JDK 25 | Temurin 8 builds until at least Dec 2030, 17 until at least Oct 2027, 25 until at least Sep 2031 | [E12] |
| Servlet 3.1 containers | Tomcat 8.0 / 8.5 | EOL 2018-06-30 / 2024-03-31 | [E1] |
| Tomcat 7 (used by `tomcat7:run`) | 7.0.x | EOL 2021-03-31 | [E1] |
| `tomcat7-maven-plugin` | 2.2 until phase 5; removed in phase 6 part 1 (Cargo deploys) | Last release 2013-11-11; nothing newer announced | [E2] |
| Tomcat 9 (the realistic target until phase 5) | 9.0.123 through Cargo until phase 5 | 9.0.x supported until 2027-03-31; 9.1.x until 2030-12-31. No longer relevant: the code is on `jakarta` | [E3] |
| Tomcat 11 (the target since phase 6) | 11.0.29 through Cargo | Supported, current focus of development, no end date set. The next release, 11.0.30, fixes CVE-2026-133325 (cluster TLS-PSK with TLS 1.3), which does not concern an application without clustering | [E1]; tomcat.apache.org security page, read 2026-11-29 |
| MySQL servers supported by the driver | Develop to phase 1: 5.6 / 5.7 / 8.0. Since phase 2: 8.4 and later; the project uses 8.4.13 | 5.6, 5.7 and 8.0 are out of support, 8.0 since 2026-04-21. 8.4 LTS is supported (premier and extended support for 5 and 3 years) | [E14][E15][E19][E22] |
| MySQL Connector/J | 8.0.16 (released 2019-04-25) until phase 2; **26.10.0** since (de8d0db) | 8.0.16 is superseded by the 9.x and 26.x lines. 26.10 is the current release (2026-10-21) and needs MySQL 8.4 or later | [E19][E22][E23] |
| `utf8mb3` character set | `utf8` in develop's `create.sql:3-4`; since phase 1 `utf8mb4` (`create.sql:26-27`, e28a6a4) | `utf8mb3` is deprecated: supported for the lives of 8.0 and 8.4, removal expected. No longer used here | [E17] |
| JSTL 1.2 (`javax`) | 1.2.6 until phase 5; Jakarta Tags 3.0.1 (API 3.0.2) since phase 6 part 1 | Java EE 8 generation. Jakarta Tags 3.0 is the level of Jakarta EE 10 and 11 | [E11] |
| Maven | Not pinned on develop; 3.9.16 through the wrapper since phase 0 | 3.10.1 and 3.9.16 current; both run on JDK 8+ | [E24] |
| Log4j 2 | 2.16.0 on develop; 2.26.1 since phase 0 | 2.16.0 is in range of known CVEs (review H5); 2.26.1 is the latest 2.x release | logging.apache.org |

## 4. Coherence of the stack

### 4.1 Declared spec levels versus what is supplied

*This section describes develop. Phase 0 removed `javaee-api` and `javax.el` and pinned the JSTL API to 1.2.7, which removes every duplicate below: its WAR holds 9 jars and no Servlet or EL API jar [O] (`doc/dependencies.md` §4). Phase 2 replaced Connector/J 8.0.16 and `protobuf-java` 3.6.1 with Connector/J 26.10.0 alone (de8d0db): 8 jars, 9,523,810 bytes [O]. Of the unused code listed under "Consequences", only the XSLT engine shaded into the JSTL jar is left.*

The m2e-resolved classpath on main, in Maven order [P]; develop appends `log4j-api` 2.16.0 and `log4j-core` 2.16.0:
1. junit 3.8.1
2. mysql-connector-java 8.0.16
3. protobuf-java 3.6.1
4. javaee-api 8.0.1
5. javax.mail 1.6.2
6. activation 1.1
7. javax.servlet-api 3.1.0
8. javax.servlet.jsp-api 2.3.1
9. jakarta.servlet.jsp.jstl 1.2.6
10. jakarta.servlet.jsp.jstl-api 1.2.4
11. jakarta.servlet-api 4.0.2
12. jakarta.el-api 3.0.2
13. javax.el 3.0.0
14. jbcrypt 0.4
15. commons-lang3 3.3.2

Who provides each web API:

| API | Declared level | Copies on the compile classpath | Jars packaged into `WEB-INF/lib` | Used at runtime on Tomcat 9 |
|---|---|---|---|---|
| Servlet | 3.1 (`web.xml`) | 3: `javaee-api` (4.0, first in order); `javax.servlet-api` 3.1.0 (`provided`); `jakarta.servlet-api` 4.0.2 (transitive from the JSTL API; `javax` packages) | 2: `javaee-api`, `jakarta.servlet-api` 4.0.2 | Tomcat's own. Tomcat always loads `javax.servlet.*` from the container [E5][E6] |
| JSP | None declared | 2: `javaee-api`; `javax.servlet.jsp-api` 2.3.1 (`provided`) | 1: `javaee-api` | Tomcat's own [E5][E6] |
| EL | None declared | 3: `javaee-api`; `jakarta.el-api` 3.0.2; `javax.el` 3.0.0 (API plus the Glassfish implementation `com.sun.el`) | 3 | Tomcat's API [E6]. Tomcat's implementation too: `javax.el-3.0.0.jar` has no `META-INF/services` entry that would advertise `com.sun.el` [P] → [I] |
| JSTL | 1.2 (by URI) | 2 API copies: `javaee-api` (22 `javax.servlet.jsp.jstl` classes) and `jakarta.servlet.jsp.jstl-api` 1.2.4. The implementation is `jakarta.servlet.jsp.jstl` 1.2.6 | 3 jars | From the WAR. Tomcat deliberately does not filter `javax.servlet.jsp.jstl` [E6]. With two copies of the API classes, which one loads first is not defined [I] |

**Consequences:**
- **About 13 MB of libraries for a 0.3 MB app** [P]. On develop the 14 runtime jars total 13,089,261 bytes: main's 12 (10,997,804 bytes) plus `log4j-api` and `log4j-core` 2.16.0. The develop WAR built during phase 0 contained exactly these 14 [O]. The app itself is about 0.25–0.30 MB of compiled classes (246,325 bytes from `javac --release 8` without debug information) and 39,122 bytes of web resources. Most of the jars are one of two things:
  - **API that the container supplies and ignores.** Tomcat filters the Servlet, JSP, EL, WebSocket and annotation packages [E6].
  - **Code that nothing uses:**
    - the rest of `javaee-api` (JSF, JPA, JAX-RS, JMS, mail…), with its `javax.mail` and `activation` dependencies;
    - the XSLT engine shaded into the JSTL jar for the `x:` tags;
    - `protobuf-java`, needed only for the driver's X DevAPI.
- **The compile level is not the declared level.** `javaee-api` comes first on the classpath, so the code compiles against Servlet 4.0 while declaring 3.1 (review H1).
  - Removing `javaee-api` and `javax.el`, as H1 proposes, is not enough on its own [P]:
    - `jakarta.servlet.jsp.jstl-api` 1.2.4 declares `jakarta.servlet-api` 4.0.2 and `jakarta.el-api` 3.0.2 without a scope;
    - so both stay on the compile classpath and in the WAR.
  - They need `<exclusions>` on the JSTL dependency [R].
- **The duplicates are harmless today only because of how Tomcat loads classes** [E6]. On Tomcat 10+ the same jars become actively harmful (section 3.2) [I].

### 4.2 Container versus WAR

| Concern | Container (Tomcat) | WAR | Comment |
|---|---|---|---|
| Servlet, JSP and EL APIs | Provided | Bundled anyway | Section 4.1 |
| EL implementation | Jasper's `org.apache.el` | Glassfish `com.sun.el`, unused | [I] |
| JSTL | Not provided by Tomcat | Bundled; needed | Correct for Tomcat |
| JDBC driver | Not used | In `WEB-INF/lib`, loaded by the web-app class loader | On develop it leaked on redeploy (review C5). **Fixed in phase 2** (ae07432): at shutdown `PersistenceListener` closes the pool, deregisters the drivers this class loader registered and stops Connector/J's cleanup thread. On Tomcat 9.0.123, undeploy and redeploy no longer warn about either, and the manager's `findleaks` reports nothing; the pre-phase-2 WAR, deployed alongside, still triggered both warnings [O] |
| Connection pool | Tomcat's JDBC pool is available via JNDI, unused | Hand-written pool | Review C1–C5. Kept and improved in place in phase 2 by owner decision (503a917..d30d998; section 2.3) |
| Database configuration | `context.xml` / JNDI unused | `db.properties` inside the WAR | Review H3. Since phase 2 the file holds local development defaults only, and every key can be overridden by a `BLOG_DB_*` environment variable of the Tomcat process (7d51f2f), so changing the database no longer needs a new WAR |
| Request/response encoding | Not set in Tomcat 9's `conf/web.xml` [E7] | Not set on develop. Since phase 1, `EncodingFilter` sets UTF-8 on both (75a8826) | Section 4.3 |
| Error pages | Tomcat's default report | None on develop. Since phase 1, `web.xml:98-107` maps 404 to `notFound.jsp` and 500 to `error.jsp`, localised pages without a stack trace (04bddb2, fb0266c) | Review A6 |
| Welcome file | Tomcat's default `<welcome-file-list>` in `conf/web.xml` | None; `index.jsp` is reached only through the container default | [I] |
| Session cookie | Tomcat's cookie processor; SameSite unset by default [E10] | `web.xml:5-11` | — |

### 4.3 Character encoding, layer by layer

| Layer | Setting | Effect | Basis |
|---|---|---|---|
| Java sources | UTF-8 (`pom.xml:11`) | Fine | [P] |
| JSP source | `page-encoding` UTF-8 for `*.jsp` and `*.jspf` (`web.xml:15-17`) | JSPs are read as UTF-8 | [P] |
| Response | On develop, not set explicitly. Jasper adds `;charset=<page encoding>` to the content type when the page encoding is not the default. An encoding set by a `jsp-property-group` counts as non-default. Since phase 1, `EncodingFilter` also calls `setCharacterEncoding("UTF-8")` on every response (`filter/EncodingFilter.java:31`, 75a8826) | JSP responses are `text/html;charset=UTF-8` | Tomcat 9 source [E8] → [I]; [P] |
| HTML | No `<meta charset>` | Relies on the header. Fine while every page goes through a JSP | [P] |
| Query strings (GET) | Tomcat's `URIEncoding` default is UTF-8 | Fine | [E9] |
| Request bodies (POST) | On develop nothing calls `setCharacterEncoding`. Tomcat 9's `conf/web.xml` has no `<request-character-encoding>`; Tomcat 10.1's sets UTF-8. **Since phase 1**, `EncodingFilter`, the first filter in `web.xml` (`:62-70`), sets UTF-8 on every request whose client named no charset (`EncodingFilter.java:28-30`, 75a8826) | On develop, POST forms are decoded as ISO-8859-1 on Tomcat 9 (review B2). Fixed: they are decoded as UTF-8 | [E7]; the Tomcat 10 change is also in [E4]; [P] |
| Message bundles | On develop `Blog-messages_ru.properties` is raw UTF-8 with no `\u` escapes; `_en` is ASCII. **Since phase 1** both are ASCII, the Russian text written as `\uXXXX` escapes (6197baa) | On develop: correct on Java 9+, which reads property bundles as UTF-8, and garbled on Java 8 (review B7). Now the same on every Java version; `MessageBundlesTest` checks that both bundles are ASCII and decode correctly as ISO-8859-1. **Since phase 6 part 1** (Java 17 minimum) both are UTF-8 without escapes again (058bcba), and `MessageBundlesTest` checks that they are valid UTF-8, because `PropertyResourceBundle` falls back to ISO-8859-1 for a file that is not | [P][E13] |
| TLD | Declares ISO-8859-1 (`blog.tld:1`); the content is ASCII. UTF-8 since phase 6 part 1 | Harmless | [P] |
| JDBC connection | No `characterEncoding` on develop (`db.properties:2`). **Since phase 1** `characterEncoding=UTF-8` (5cec53c; `db.properties:20`) | On develop, with 8.0.16, it followed `character_set_server`: safe on MySQL 8.x defaults, not on `latin1`. Now `utf8mb4` whatever the server's default. **Observed** with 26.10.0 on MySQL 8.4.13: `character_set_client` and `character_set_connection` `utf8mb4`, `collation_connection` `utf8mb4_0900_ai_ci` | [E21][E18]; [O] |
| Database and tables | On develop `utf8` (= `utf8mb3`) with `utf8_unicode_ci`. **Since phase 1** `utf8mb4` with `utf8mb4_unicode_ci` (`create.sql:26-27`, e28a6a4) | On develop: Cyrillic is fine; emoji and other 4-byte characters are not (review F5), and `utf8mb3` is deprecated. Now Cyrillic and a 4-byte emoji both round-trip through the app [O] | [E17]; [O] |
| `create.sql` file | UTF-8, with Cyrillic seed text. Since phase 1 it starts with `SET NAMES utf8mb4` (`create.sql:22`) | On develop the `mysql` client had to be told to load it as `utf8mb4`; now the script sets the client character set itself | [P]; client default [I] |
| `README.md` | UTF-16LE with a BOM on develop; UTF-8 since phase 0 | It was the odd one out; some tools showed it as binary | [P] |

On develop, the weak links were the POST body on Tomcat 9 and a Java 8 runtime for the bundles, and next the server-dependent connection charset and `utf8mb3`. Phase 1 fixed all four, and the phase 2 run observed the result with Connector/J 26.10.0 [O]. What is left is the missing `<meta charset>`, which matters only for a page saved to disk or served some other way [I].

### 4.4 Time zones

- **On develop nothing in the stack set a time zone** [P]:
  - no `serverTimezone` or `connectionTimeZone` in the JDBC URL;
  - no `-Duser.timezone`;
  - no `TimeZone` or `ZoneId` in the code (0 occurrences).
- **Since phases 1 and 2 the JDBC connection does** [P]. Phase 1 set `serverTimezone=UTC` and `sessionVariables=time_zone='%2B00:00'` (5cec53c). Phase 2 replaced them with Connector/J 26.x's `connectionTimeZone=UTC` and `forceConnectionTimeZoneToSession=true` (`db.properties:20`, de8d0db). There is still no `-Duser.timezone` and no `TimeZone` or `ZoneId` in the code.
- **How timestamps travel** [P]:
  - They are created as `new Timestamp(Instant.now().toEpochMilli())` (section 2.1).
  - They are stored in `DATETIME` columns, which hold no time zone.
  - They are read back with `getObject(col, Timestamp.class)` and printed with `Timestamp.toString()` (review B7), through `c:out` (`post.jspf:20`, `postDetail.jsp:15,90`).
- **What the driver does.** With Connector/J 8.0.16 and no zone in the URL, converting between a `Timestamp` and a `DATETIME` uses the server's time zone, and before 8.0.23 an unrecognised server zone blocks connecting [E20]. With `connectionTimeZone=UTC`, the driver converts between the JVM's zone and UTC, so a `DATETIME` holds UTC [P] (`db.properties:10-11`).
- **So, on develop, displayed times depended on three things at once** [I]: the JVM's default zone, the MySQL server's zone, and the driver version. Phase 1 observed this with 8.0.16: with the server at `--default-time-zone=+03:00`, the stored `2021-01-07 14:00:00` was read as 11:00Z (5cec53c) [O].
- **Now they depend only on the JVM's zone.** **Observed** after phase 2, with the JVM in Europe/Minsk (UTC+3) against MySQL 8.4.13 [O]:
  - new timestamps are written as UTC (equal to `UTC_TIMESTAMP()`);
  - they are shown in the JVM's zone;
  - the session `time_zone` is `+00:00`, so `NOW()` and the like are UTC too.
- The seed dates in `create.sql` are still wall-clock literals without a zone; under this setup they read as UTC. **Observed** in the same run: the seed's `2014-7-8 16:38:37` showed as `2014-07-08 19:38:37.0` [O].
- **[R] Make the zone explicit everywhere:**
  - Run the JVM and MySQL in UTC: `-Duser.timezone=UTC` and MySQL `default-time-zone='+00:00'`. Container images default to UTC [I]. Not done; with the JDBC zone set, the JVM's zone now affects only what is displayed.
  - Set the JDBC zone: `serverTimezone=UTC` on 8.0.16, `connectionTimeZone=UTC` after the driver upgrade [E20]. **Done** (5cec53c, de8d0db).
  - Format times for display with an explicit zone. Not done: the pages still print `Timestamp.toString()`.

### 4.5 What the build relies on implicitly

*On develop, the first five points held; phase 0 fixed them.*
- **Plugin versions.** None of the core plugins is pinned on develop (section 2.6), so the output depends on the installed Maven version. Phase 0 pinned them and added the Maven Wrapper.
- **`source`/`target` instead of `release`** (section 3.1). Phase 0 uses `release` 8.
- **Classpath order.** On develop Servlet 4.0 is first on the compile classpath only because `javaee-api` is declared before `javax.servlet-api` (`pom.xml:28-38`) [P]. Gone in phase 0.
- **Transitive scopes.** On develop two API jars reach the WAR only through the JSTL API's POM (section 4.1) [P]. Gone in phase 0.
- **An unused import** ties the Java code to the JSTL implementation jar at compile time (review H6) [P]. Still present after phase 0; removed in phase 1 (52b1bc8).
- **Repositories and network.** Maven Central only, implicitly [P].
- **Context path.** Both the code and the deployment hardcode `/blog` (`pom.xml:88` on develop; the Cargo and Tomcat plugin configurations since phase 0; review B5) [P].
- **Welcome file.** The entry point depends on Tomcat's default welcome-file list (section 4.2) [I].
- **Database seeding** is outside Maven (`CLAUDE.md`) [P]. On develop it was manual; since phase 0 `compose.yaml` runs `create.sql` when its volume is first created, which works since phase 2 [O], and by hand it is `mysql -u root -p < src/main/sql/create.sql` (30f3756). Since phase B part 4 the schema comes from the migration runner, which Maven can start (`exec:exec@migrate`), and the seed from `seed-dev.sql` [P].

### 4.6 Smaller mismatches

- `scripting-invalid` is `false` (`web.xml:18`), although no page uses scripting [P]. [R] Setting it to `true` would enforce the existing style.
- `web.xml` keeps a commented-out JSTL `localizationContext` parameter with the `javax.` name (`web.xml:25-28`). `base.jspf:9` sets the bundle instead [P].
- `login.jsp:1` and `signUp.jsp:1` include `base.jspf` although the prelude already includes it (review §4, item 9) [P].

## 5. Where the stack can go

The options below concern the platform. The functional fixes in review §3 (Stages 1–5) are independent of them and matter more.

### 5.1 Stay on `javax`: current Tomcat 9 and a current JDK

**What it requires:**
- **Container and JDK:** Tomcat 9.0.124, or whichever 9.0.x is current, on JDK 21 or 25 [E1][E28]. No code change.
- **POM** (all **done in phase 0**):
  - Drop `javaee-api` and `javax.el`.
  - Exclude `jakarta.servlet-api` and `jakarta.el-api` from the JSTL dependency (section 4.1); phase 0 pinned the JSTL API to 1.2.7 instead, which has the same effect.
  - Pin the default plugins.
  - Replace `source`/`target` with `maven.compiler.release`.
- **`web.xml`:**
  - Move to the Servlet 4.0 schema.
  - Add `<request-character-encoding>UTF-8</request-character-encoding>` and `<response-character-encoding>UTF-8</response-character-encoding>`. These are Servlet 4.0 descriptor elements; Tomcat 10.1 uses exactly these lines in its own `conf/web.xml` [E7].
  - This fixes review B2 without code [I].
  - **Phase 1 fixed B2 with code instead:** `EncodingFilter` (75a8826), which also works with the 3.1 descriptor. The Servlet 4.0 schema is still to do; with it, the two elements could replace the filter.
- **Database** (all **done in phases 1 and 2**):
  - MySQL 8.4 LTS — MySQL 8.4.13 through `compose.yaml`, with Connector/J 26.10.0 (de8d0db).
  - The schema on `utf8mb4` (review F5) — e28a6a4.
  - An explicit JDBC time zone (section 4.4) — 5cec53c, de8d0db.
- **Later:** switch to Tomcat 9.1.x when 9.0.x support ends on 2027-03-31.
  - For anyone not using the APR/native connectors, the 9.0 → 9.1 step is announced as an ordinary point upgrade [E3].

**What it buys:**
- A supported, patched container until 2030-12-31 at the latest [E3].
- Correct Russian labels (JDK 9+). Since phase 1 the escaped bundle gives them on any JDK (6197baa).
- A smaller and clearer WAR.
- No namespace work now.

**Limits:**
- The Tomcat project itself "strongly encourages" Tomcat 9 users to move to a newer Tomcat rather than stay on 9.1.x [E3].
- JSTL 1.2 and the rest of the `javax` ecosystem will only age.

### 5.2 Migrate to Jakarta EE (Tomcat 10.1 or 11)

**Done in phase 6 part 1 (2026-11-29), on Tomcat 11** (section 2.0; `doc/plan.md` phase 6). How it differed from the plan below: the imports had grown to 140 lines in 77 files (tests included); the JSTL URIs moved to `jakarta.tags.*` although the old ones still work; `web.xml` and `blog.tld` moved to the Servlet 6.1 and Pages 4.0 schemas (the TLD had to change anyway, two signatures name servlet types); `tomcat7-maven-plugin` deploys to Tomcat 11.0.29 (`tomcat7:deploy` and `redeploy` were observed to work) but was replaced by Cargo's remote deployer. The text below is the plan as written before.

**What must change in this code:**
- **Java:** 66 import lines in 21 files after phase 2 (58 in 19 on develop), `javax.servlet` → `jakarta.servlet` (section 2.2). Nothing else in the Java code touches a Java EE API [P]. The unused import of the JSTL jar's shaded Xalan class (review H6), which had to go first, was removed in phase 1 (52b1bc8).
- **Logging:** `log4j-web` → `log4j-jakarta-web`.
- **POM:**
  - `jakarta.servlet:jakarta.servlet-api` as `provided`: Servlet 6.0 for Tomcat 10.1, 6.1 for Tomcat 11.
  - The JSTL 3.0 API and implementation instead of 1.2.6.
  - Remove the `javax` APIs.
  - Versions are in `doc/dependencies.md`.
- **JSPs:** the three taglib URIs in `base.jspf:1-3` can stay, or change to the new names [E11]:
  - JSTL 3.0 still accepts the `java.sun.com` URIs.
  - The new ones are `jakarta.tags.core`, `jakarta.tags.fmt` and `jakarta.tags.functions`.
  - No JSP uses a Java EE class directly [P].
- **`web.xml`:**
  - Moving to the new namespace and the Servlet 6.0/6.1 schema is recommended; older descriptors remain accepted [I].
  - If the commented `javax.servlet.jsp.jstl.fmt.localizationContext` parameter is ever revived, it needs the `jakarta.` name [I].
- **`blog.tld` and `base.tag`:** no change needed. The TLD maps to commons-lang3, not to a Java EE class [I]. (Since phase 5 it maps only to project classes, two of which take a `javax.servlet` type: `CsrfToken.of(HttpSession)` and `Pagination.url(HttpServletRequest, int)`; their signatures change with the imports.)
- **Runtime:** Java 11+ for Tomcat 10.1, Java 17+ for Tomcat 11 [E1].
- **`tomcat7-maven-plugin`:** its remote deploy through the manager text interface keeps working [I], but it should be replaced anyway (section 5.4).

**Ways to do it:**
- **Source change:** a one-time search-and-replace in the source. The change is small enough to review by hand.
- **Conversion:** the Tomcat Migration Tool, or the `webapps-javaee` deploy-time conversion, as a quick trial without touching the source [E4].

**What it buys:**
- Container lines with no announced end date (10.1 and 11) [E1].
- Tomcat 10+'s UTF-8 request and response defaults [E7].
- JSTL 3.0.
- Alignment with current libraries.

**What it costs:**
- The code change is small, but on develop there were no tests to prove it (review H4). After phase 2 there are 110 unit tests, but they do not run the pages in a container, so the migration should still follow a working Tomcat 9 baseline.
- Tomcat 11 needs JDK 17 or newer.

### 5.3 A newer LTS JDK

- **The code is ready.** It compiles cleanly from `--release 8` to `--release 25` and uses no JDK internals [P].
- **Running on 21 or 25 fixed B7 on develop** [E13]; since phase 1 the escaped bundle fixes it on every JDK (6197baa). Java 17+ is needed anyway for Tomcat 11 [E1].
- **Raising `maven.compiler.release` beyond 8 buys only language features**, such as `var`, text blocks for the raw SQL, records for the DTOs and switch expressions. The platform needs none of them.
  - [R] Raise it to 17 together with the move to Tomcat 11. **Done in phase 6 part 1** (abeb653).
- **Temurin 25 has the longest horizon,** at least until Sep 2031 [E12].

### 5.4 Running it locally without installing Tomcat and MySQL by hand

| Option | What it needs | Fit |
|---|---|---|
| Docker Compose, MySQL only | The `mysql:8.4` image [E28]. `create.sql` mounted into `/docker-entrypoint-initdb.d`, which the image runs on first start [E28]. Port 3306 published, so the `localhost` URL in `db.properties` works unchanged | **Added in phase 0** as `compose.yaml` (`mysql:8.4.13`, port bound to `127.0.0.1`), but not run then: the machine had no Docker. It needed review F1 fixed, or the init script would fail on first start [I]. **Phase 1 fixed F1** (e28a6a4), and phase 2 mounts the script from `src/main/sql` (30f3756). **Verified in phase 2** with Docker Engine 29.10.0 and Docker Compose v5.7.1: the image is pulled, the container is healthy after about 10 seconds, `create.sql` runs on first start without errors, and `docker compose down -v` followed by `up` runs it again; the app works against it as `blog` / `blog-dev` [O]. Since phase B part 4 the mounted init file is `docker-init.sh`, with `src/main/sql` and `src/main/resources/db` mounted beside it [O] |
| Docker Compose, MySQL and Tomcat | In addition, an official `tomcat:9.0` image with a JDK 21 or 25 variant [E28], with the WAR mounted into `webapps/` | Needed review H3 first: the JDBC URL must name the database container instead of `localhost`, so the configuration has to live outside the WAR. **Possible since phase 2:** `BLOG_DB_URL` and the other `BLOG_DB_*` variables can be set on the Tomcat container (7d51f2f). Not built or tried |
| Cargo Maven plugin, container `tomcat9x` | `cargo-maven3-plugin` downloads and runs a real Tomcat 9 from Maven. Cargo tests with Tomcat 9.0.123 and needs Java 8+ [E27] | Closest to production with nothing to install. **Added in phase 0**: `./mvnw verify cargo:run` serves the app on Tomcat 9.0.123 at `http://localhost:8080/blog/` [O] |
| Jetty `ee8` Maven plugin | `jetty-ee8-maven-plugin` (Jetty 12.x) runs straight from `src/main/webapp` and `target/classes`, without a WAR [E26]. Maven must run on Java 17+ | Fastest edit-and-reload loop, but a different container from production (class loading, JSP setup). The artifact name is documented; its `org.eclipse.jetty.ee8` groupId is inferred from the documented `ee11` example |
| `tomcat7:run` | Already declared | Not recommended: it embeds Tomcat 7 (Servlet 3.0, EOL 2021) [E1] |

The Compose sketch that stood here was implemented in phase 0 as `compose.yaml` (with a named data volume and a health check). It was first run in phase 2 and works [O].

### 5.5 Recommended path

1. **Now: platform hygiene on `javax`** (section 5.1), done together with review Stages 1–2.
   - Tomcat 9.0.x on JDK 21 or 25 — **done in phase 0** for local runs (Tomcat 9.0.123, JDK 25).
   - MySQL 8.4 LTS — **observed to work** with the 8.0.16 driver in phase 0; `utf8mb4` — **done in phase 1** (e28a6a4).
   - A cleaned POM: the exclusions, pinned plugins and the Maven Wrapper — **done in phase 0**.
   - `web.xml` 4.0 with UTF-8 request and response encoding — UTF-8 **done in phase 1** with `EncodingFilter` (75a8826); the 4.0 descriptor is still to do.
   - Explicit UTC time zones — the JDBC connection's **done in phases 1 and 2** (5cec53c, de8d0db) [O]; nothing sets the JVM's or the server's zone (section 4.4).
   - Compose for MySQL, and Cargo `tomcat9x` for the app — **done in phase 0**; Compose first run and **verified in phase 2** [O].

   *Why:* on develop the app does not work yet (review §1) and has no tests, so the first goal is a reproducible environment that matches production. None of these steps touches Java code.
2. **Then the driver upgrade,** after review D2, to a Connector/J that supports MySQL 8.4 (see `doc/dependencies.md`). **Done in phase 2:** D2 fixed (5d2ee8b), then Connector/J 26.10.0 (de8d0db).
3. **Then Jakarta EE on Tomcat 11 with JDK 21 or 25** (section 5.2), ideally before 2027-03-31. **Done in phase 6 part 1** (Tomcat 11.0.29, `maven.compiler.release` 17, run on JDK 25).
   - If that date slips, Tomcat 9.1.x covers the gap until 2030-12-31 [E3].
   - Raise `maven.compiler.release` to 17 at the same time.

   *Why Tomcat 11 rather than 10.1:* both are supported with no end date set. Tomcat 11 is the current focus of development [E1], and the code needs nothing that either version lacks. The newer line gives a longer runway for the same work.
4. **Optional, later:**
   - Add the Tomcat service to the Compose file, once configuration lives outside the WAR (review H3). Since phase 2 it can come from `BLOG_DB_*` environment variables (7d51f2f).
   - Add a CI job that runs `mvn verify` with the tests the review proposes.

### 5.6 What I would not do

- **No framework rewrite** (Spring Boot, JPA or a full Jakarta EE server). It is out of proportion for about 6,200 lines whose layering already works; review D reaches the same conclusion.
- **No unsupported Tomcat lines** [E1]:
  - no Tomcat 10.0, EOL since 2022-10-31;
  - no 8.5 or older, all EOL;
  - no `tomcat7:run`.
- **No permanent reliance on deploy-time conversion** (`webapps-javaee`). It is fine for a trial, but it leaves the source on a namespace the runtime does not provide.
- **No Maven 4 yet.** 4.0.0-rc-7 is a preview marked "NOT safe for production use" [E24].
- **No MySQL Innovation releases (26.x)** for an installation that is meant to stay put. They are supported only until the next Innovation release [E15]. Stay on an LTS series, 8.4 or 9.7.
- **No JavaScript build chain** for the front end: the one small script (phase 7 part 2) is written by hand and served as it is. If the Google Fonts request matters (offline use, privacy), self-host the font files instead (done in phase 5 part 3).
- **No Java 8 runtime,** even while staying on Tomcat 9. Java 8 still gets builds, but it blocks Tomcat 10.1 and 11. On develop it also caused B7; since phase 1 the escaped Russian bundle no longer depends on the Java version (6197baa).

## 6. Notes on the existing documents (applied)

This section listed corrections to the other documents. All were applied during the reconciliation with develop on 2026-11-16:
- **Review H1, the fix:** H1 now says that the JSTL API also has to be pinned to 1.2.7 or excluded, and gives the `javax.mail`/`activation` addition. Phase 0 implemented exactly that.
- **Review H1, the open question:** H1 now records that Tomcat 9 uses its own EL implementation (read from Tomcat's source).
- **Review B2:** now limited to POST bodies on Tomcat 9 and earlier. Observed for a Cyrillic login [O].
- **Review H3:** now states the character-set and time-zone behaviour of Connector/J 8.0.16 precisely.
- **Review §5:** now mentions that every page loads Google Fonts through the prelude.
- **`doc/arch.md` §1:** now gives the levels the code actually needs (Servlet 3.0 for the descriptor, JSP 2.1, EL 2.1).
- **`doc/features.md` §8:** now mentions the JDK bundled in the VS Code Java extension.

## 7. Not verified

- **What was run.** The phase 0 work ran one combination: Tomcat 9.0.123 (Cargo), JDK 25.0.4.1, MySQL 8.4.13 and Connector/J 8.0.16 [O]. On it, the container started, the JSPs compiled and the pages rendered. Phases 1 and 2 ran the same Tomcat and JDK against MySQL 8.4.13 from `compose.yaml`, phase 2 with Connector/J 26.10.0 [O]; besides the pages, that run checked the character sets and time zone of the connection (sections 4.3 and 4.4), redeploys, and a paused database. Still inferred:
  - every other "runs on" cell in section 3, including Tomcat 10+;
  - which EL implementation Tomcat chooses (read from its source);
  - the response charsets beyond what the pages showed.
- **Phase 6 part 1.** Only Tomcat 11.0.29 on JDK 25.0.4.1 was run. **Phase 6 part 2** ran JDK 17 (build, tests, Tomcat 11.0.29) and Tomcat 10.1.62 on JDK 17. Still not tried: Tomcat 11 or 10.1 on JDK 21, Tomcat versions other than 11.0.29 and 10.1.62, a JDK other than Temurin, Cargo's remote deployer against anything but a local Tomcat 11.0.29 manager, and the CI workflow on GitHub's runners (its commands ran in containers only).
- **Java 8 runtime.** No run used Java 8. That the escaped Russian bundle reads correctly there rests on `MessageBundlesTest`, which decodes it as ISO-8859-1.
- **The WAR.** On develop it holds 14 jars, after phase 0 9 and after phase 2 8, all seen in built WARs [O]; `doc/dependencies.md` §4 lists them.
- **Untested server combinations.** Connector/J 8.0.16 was not tested against MySQL 9.7, 26.x or MariaDB, and MySQL does not document those combinations. Connector/J 26.10.0 was tested only against MySQL 8.4.13; its documentation covers 9.7 and 26.x as "8.4 and higher" [E22], but they were not tried, and MariaDB is not documented.
- **Tomcat details.** How Tomcat 7 handles a 3.1 descriptor, and that the code fails there since phase 1 because of `changeSessionId()` (section 3.2). (The `manager-script` role for `tomcat7:redeploy` worked against Tomcat 9.0.123 [O].)
- **MySQL details.** MySQL 5.7's default character set, and MySQL 5.6's end-of-life date. That `CREATE USER IF NOT EXISTS` needs MySQL 5.7 or later (section 2.3) was not checked against MySQL's documentation.
- **Maven defaults.** Which Maven release binds which default plugin versions. Only the versions m2e resolved here were observed.
- **Jetty.** The `groupId` of the Jetty `ee8` Maven plugin (inferred from the documented `ee11` pattern), and whether its JSP support works for this app.
- **Sources that refused the request (HTTP 403):**
  - Oracle's Java SE support roadmap. JDK support dates here are Eclipse Temurin's only.
  - Two Oracle blog posts on MySQL's release model. MySQL facts come from the MySQL reference manual and the EOL notice instead.
- **Docker init behaviour.** Whether the MySQL image's init step stops at the first SQL error. This was expected given review F1 (the `mysql` client stopped at line 118 of develop's script [O]). Since phase 1 the script has no errors, and in phase 2 the image ran it to the end [O], so the error case was never observed.
- **Google Fonts.** Licensing and privacy implications were not assessed. Since phase 5 part 3 the font is self-hosted under its Apache License 2.0, so the question is moot.

## 8. Sources

All checked on 2026-11-16.

| Id | Source |
|---|---|
| E1 | Apache Tomcat, "Which version do I want?": https://tomcat.apache.org/whichversion.html |
| E2 | Apache Tomcat home page (news items): https://tomcat.apache.org/ |
| E3 | Apache Tomcat, "Tomcat 9.0.x end of support" (posted 2026-02-11): https://tomcat.apache.org/tomcat-9.0.x-eos.html |
| E4 | Apache Tomcat, "Migration guide: Tomcat 10.0.x": https://tomcat.apache.org/migration-10.html |
| E5 | Apache Tomcat 9 documentation, "Class Loader How-To": https://tomcat.apache.org/tomcat-9.0-doc/class-loader-howto.html |
| E6 | Tomcat 9.0.x source, `WebappClassLoaderBase.filter()`: https://raw.githubusercontent.com/apache/tomcat/9.0.x/java/org/apache/catalina/loader/WebappClassLoaderBase.java |
| E7 | Tomcat default `conf/web.xml`, 9.0.x and 10.1.x branches: https://raw.githubusercontent.com/apache/tomcat/9.0.x/conf/web.xml and https://raw.githubusercontent.com/apache/tomcat/10.1.x/conf/web.xml |
| E8 | Tomcat 9.0.x Jasper source, `Validator.java` and `ParserController.java`: https://raw.githubusercontent.com/apache/tomcat/9.0.x/java/org/apache/jasper/compiler/Validator.java and https://raw.githubusercontent.com/apache/tomcat/9.0.x/java/org/apache/jasper/compiler/ParserController.java |
| E9 | Tomcat 9 HTTP connector configuration (`URIEncoding`): https://tomcat.apache.org/tomcat-9.0-doc/config/http.html |
| E10 | Tomcat 9 cookie processor configuration (`sameSiteCookies`): https://tomcat.apache.org/tomcat-9.0-doc/config/cookie-processor.html |
| E11 | Jakarta Standard Tag Library 3.0: https://jakarta.ee/specifications/tags/3.0/ and the specification document https://jakarta.ee/specifications/tags/3.0/jakarta-tags-spec-3.0 |
| E12 | Eclipse Adoptium, Temurin support roadmap: https://adoptium.net/support/ |
| E13 | Oracle, "Internationalization Enhancements in JDK 9" (UTF-8 properties files): https://docs.oracle.com/javase/9/intl/internationalization-enhancements-jdk-9.htm |
| E14 | MySQL Product Support EOL Announcements: https://www.mysql.com/support/eol-notice.html |
| E15 | MySQL 8.4 Reference Manual, release model (Innovation and LTS): https://dev.mysql.com/doc/refman/8.4/en/mysql-releases.html |
| E16 | MySQL 8.4 Reference Manual, "What Is New in MySQL 8.4 since MySQL 8.0": https://dev.mysql.com/doc/refman/8.4/en/mysql-nutshell.html |
| E17 | MySQL 8.4 and 9.7 Reference Manuals, "The utf8mb3 Character Set": https://dev.mysql.com/doc/refman/8.4/en/charset-unicode-utf8mb3.html and https://dev.mysql.com/doc/refman/9.7/en/charset-unicode-utf8mb3.html |
| E18 | MySQL 8.4 Reference Manual, "Server Character Set and Collation": https://dev.mysql.com/doc/refman/8.4/en/charset-server.html |
| E19 | Connector/J 8.0.16 release notes (2019-04-25): https://dev.mysql.com/doc/relnotes/connector-j/en/news-8-0-16.html |
| E20 | Connector/J 8.0.23 release notes (2021-01-18): https://dev.mysql.com/doc/relnotes/connector-j/en/news-8-0-23.html |
| E21 | Connector/J Developer Guide, "Using Character Sets and Unicode": https://dev.mysql.com/doc/connector-j/en/connector-j-reference-charsets.html |
| E22 | Connector/J Developer Guide (26.10), "Compatibility with MySQL and Java Versions": https://dev.mysql.com/doc/connector-j/en/connector-j-versions.html |
| E23 | Connector/J release notes index: https://dev.mysql.com/doc/relnotes/connector-j/en/ |
| E24 | Apache Maven download page and release history: https://maven.apache.org/download.cgi and https://maven.apache.org/docs/history.html; default lifecycle bindings: https://maven.apache.org/ref/current/maven-core/default-bindings.html |
| E25 | Apache JIRA MWAR-405, "Workaround XStream incompatibility with Java9", fixed in 3.1.0: https://issues.apache.org/jira/browse/MWAR-405 |
| E26 | Eclipse Jetty downloads: https://jetty.org/download.html; Jetty Maven plugin: https://jetty.org/docs/jetty/12.1/programming-guide/maven-jetty/jetty-maven-plugin.html |
| E27 | Codehaus Cargo, Tomcat 9.x container: https://codehaus-cargo.github.io/cargo/Tomcat+9.x.html |
| E28 | Docker official image documentation for `tomcat` and `mysql`: https://raw.githubusercontent.com/docker-library/docs/master/tomcat/README.md and https://raw.githubusercontent.com/docker-library/docs/master/mysql/README.md |
| E29 | Apache Tomcat 9 documentation, "JNDI Datasource How-To", section on `DriverManager`, the service provider mechanism and the JRE Memory Leak Prevention Listener (added in the phase 2 update): https://tomcat.apache.org/tomcat-9.0-doc/jndi-datasource-examples-howto.html |
