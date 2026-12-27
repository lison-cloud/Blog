*Originally written against `main` (aec5da2) on 2026-11-16 by a Claude Code agent, by reading the project and checking external sources, and reconciled with `develop` (28e5c76) the same day. The audit describes the develop POM (`git show 28e5c76:pom.xml`), i.e. the state at the start of phase 0; `pom.xml` line numbers are the develop ones. The phase 0 build commit 3f4978e on `finish-blog` then applied most of section 6, and the phase 0 work built the WAR and ran the app (Tomcat 9.0.123 via Cargo, JDK 25.0.4.1, MySQL 8.4.13, Connector/J 8.0.16); what that changed or observed is marked **Phase 0** and **Observed (2026-11-16)**. Updated the same day for phases 1 and 2 (commits e28a6a4..52b1bc8 and 503a917..2b11202, 2026-11-16): phase 2 replaced the driver with `com.mysql:mysql-connector-j` 26.10.0 without `protobuf-java` (de8d0db) and moved `create.sql` out of the WAR (30f3756), and its runs used Tomcat 9.0.123 via Cargo, JDK 25.0.4.1 and MySQL 8.4.13 started from `compose.yaml`. Those changes are marked **Phase 1** or **Phase 2** with the commit that made them; what the runs showed is marked **Observed**. Line references outside the develop-POM citations were re-checked against the code after phase 2. **Updated on 2026-11-29 for phase 6 part 1** (abeb653..ec5d507): Java 17, the Jakarta namespace on Tomcat 11, and the upgrades the Java 8 target held back. The dependency set since then is in "Phase 6 part 1" after the summary table, and its WAR at the end of section 4; versions were taken from Maven Central's `maven-metadata.xml` and `Last-Modified` headers, and advisories from OSV, on 2026-11-29.*

# Dependency and build-plugin audit: Blog (`by.bsuir:blog`)

This document goes through every artifact declared in `pom.xml`, plus the build plugins. For each one it covers what the artifact is, what the code uses from it, scope, transitive dependencies, upgrade target, known vulnerabilities and licence. The platform as a whole (Java, Servlet and JSP levels; Tomcat, JDK and MySQL versions; migration paths) is covered in `doc/stack.md` and is not repeated here. Findings in `doc/review.md` are cited by their ids, for example "review H1".

**Path conventions.** These follow `doc/review.md`:
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `webapp/` means `src/main/webapp/`.
- `db.properties` is in `src/main/resources/`. `create.sql` was there too until phase 2 moved it to `src/main/sql/` (30f3756); citations of `create.sql` lines in the develop analysis refer to the old file.
- **Since phase B part 4 of `doc/cloud-plan.md`** `create.sql` only drops and recreates the empty database and creates the development accounts; the DDL is in the migration scripts `src/main/resources/db/migrations/V001__schema.sql` and `V002__grants.sql`, and the seed data in `src/main/sql/seed-dev.sql`. Citations of `create.sql` lines here refer to the file before that change.

**How each statement was established.**
- **Verified in the project:** a plain statement with a `path:line` citation. Counts come from `grep` over `src/`.
- **Ext:** checked against an external source on 2026-11-16. The sources are numbered [S1]–[S16] in section 7.
- **Derived:** worked out from scope rules, POMs or source code, but not observed in a build or a running server.
- **Rec:** a recommendation.

**How the dependency tree was established.** There is no Maven or Java on `PATH`, and this audit built nothing. Instead, three sources were used:
1. **The real resolution.** The VS Code Java extension embeds Maven 3.9.16 (m2e), and it had resolved this project's dependencies. It saved the result on 2026-11-16 at 11:54 in `~/.config/Code/User/workspaceStorage/<id>/redhat.java/jdt_ws/.metadata/.plugins/org.eclipse.m2e.jdt/blog.container`. That file is a serialized Java object. It was decoded with a small read-only parser, which gave the resolved artifacts with their scopes, in classpath order.
2. **The POMs.** The POMs in `~/.m2/repository` were read by hand. They agree with the m2e result.
3. **The jars.** The jars in `~/.m2` were inspected with Python `zipfile` and with `javap`/`jar` from the JDK 25.0.4.1 bundled in the extension.

**What was downloaded.** A few jars were downloaded from Maven Central into a scratch directory for `javap` inspection only, and nothing from them was run:
- Connector/J 8.0.17 and 26.10.0;
- protobuf-java 4.36.1;
- the JSTL API 1.2.7 and the JSTL implementation 3.0.1;
- junit-jupiter-api 5.14.4.

For develop's two additions (`log4j-api` and `log4j-core` 2.16.0), the POMs and jars in `~/.m2` (resolved by the IDE on 2026-11-16 at 17:36) were read the same way, and OSV, Maven Central and the Log4j security page were queried. A `log4j-api` 2.26.1 jar was downloaded into a scratch directory to check its class-file version.

**Phase 5 part 1** (2026-11-25) added one dependency, commonmark-java 0.21.0 (§11), checked as described there.

The WAR contents in section 4 were first **derived**. Phase 0 then built both the develop WAR and its own, and their `WEB-INF/lib` listings confirm section 4 (**Observed**). The WAR built after phase 2 is listed there too (**Observed**).

## 1. Summary

| # | Artifact (declared on develop) | Version | Scope | Used? | Verdict | Phase 0 (3f4978e), and phases 1–2 where stated |
|---|---|---|---|---|---|---|
| 1 | `junit:junit` | 3.8.1 (2005) | test | No. Develop has no `src/test`. | **Replace** with `org.junit.jupiter:junit-jupiter` 5.14.4 (test) when tests are written, or remove now. | Replaced by JUnit Jupiter 5.14.4; 32 tests. 68 after phase 1, 110 after phase 2, all without a database |
| 2 | `mysql:mysql-connector-java` | 8.0.16 (2019) | compile | Yes, at runtime only. Loaded by name; no Java import. | **Replace** with `com.mysql:mysql-connector-j` 26.10.0, scope `runtime`, after fixing review D2. | Phase 0: kept at 8.0.16, scope `runtime`. Observed to work with MySQL 8.4.13. **Phase 2:** D2 fixed (5d2ee8b), then replaced by `com.mysql:mysql-connector-j` 26.10.0, `runtime`, with `protobuf-java` excluded (de8d0db); observed to work with MySQL 8.4.13 |
| 3 | `javax:javaee-api` | 8.0.1 | compile (default) | Only its Servlet part, which #4 also provides. | **Remove.** | Removed |
| 4 | `javax.servlet:javax.servlet-api` | 3.1.0 | provided | Yes: 19 files. | **Keep.** Move to 4.0.1 only together with `web.xml` 4.0; see `doc/stack.md`. | Kept. 21 files after phase 2, which added `EncodingFilter` (75a8826) and `PersistenceListener` (ae07432) |
| 5 | `javax.servlet.jsp:javax.servlet.jsp-api` | 2.3.1 | provided | No: 0 Java references. | **Keep** as provided (IDE support only), or remove. | Kept |
| 6 | `org.glassfish.web:jakarta.servlet.jsp.jstl` | 1.2.6 | compile | Yes: `c:`, `fmt:` and `fn:` in every page, and one unused Java import (review H6). | **Keep**, and **pin** its API `jakarta.servlet.jsp.jstl-api` to 1.2.7. | Kept; API pinned to 1.2.7. Phase 1 removed the unused import (52b1bc8) |
| 7 | `org.glassfish:javax.el` | 3.0.0 | compile | No. | **Remove.** | Removed |
| 8 | `org.mindrot:jbcrypt` | 0.4 | compile | Yes: one class. | **Keep.** | Kept |
| 9 | `org.apache.commons:commons-lang3` | 3.3.2 (2014) | compile | Yes: one EL function, called from one JSP. | **Upgrade** to 3.22.0, or replace it with a small method of our own. | 3.21.0 |
| 10 | `org.apache.logging.log4j:log4j-api` | 2.16.0 (2021) | compile (default) | Yes: 13 loggers (develop). | **Upgrade** to 2.26.1 (§10). | 2.26.1 |
| 11 | `org.apache.logging.log4j:log4j-core` | 2.16.0 (2021) | compile (default) | Yes, at runtime: the implementation behind #10, configured by `log4j2.xml`. | **Upgrade** to 2.26.1, scope `runtime`, and add `log4j-web` (§10). | 2.26.1 `runtime`, plus `log4j-web` 2.26.1 `runtime` |
| 12 | `org.commonmark:commonmark` (phase 5 part 1, 7b76ba7) | 0.21.0 (2022-11-17) | compile | Yes: `view.Markdown` renders post bodies. | **Keep** at 0.21.0 while the build targets Java 8; move to the current release with phase 6 (§11). | — |
| 13 | Roboto Slab web font (phase 5 part 3, a87f81d; not a Maven artifact) | 2.002 (upstream files of 2023-10-12) | static files in the WAR, `fonts/roboto-slab/` | Yes: headings and controls, weights 400 and 600 (`css/main.css`). | **Keep** self-hosted (plan decision 6), replacing the Google Fonts request (§12). | — |
| P1 | `org.apache.tomcat.maven:tomcat7-maven-plugin` | 2.2 (2013) | build plugin | `deploy` and `redeploy` (per `CLAUDE.md`). | **Keep for deploy only.** Take the credentials out of the POM, and never use `tomcat7:run`. | Credentials removed; `tomcat7:redeploy` observed to work against Tomcat 9.0.123 |
| P2 | Lifecycle plugins (compiler, resources, surefire, war) | not declared | build | Bound implicitly. | **Pin** compiler 3.16.0, resources 3.5.0, surefire 3.6.1 and war 3.5.1, and use `maven.compiler.release` 8. | Pinned as proposed, plus clean 3.5.0, install 3.2.0, deploy 3.2.0 and dependency 3.11.0; `release` 8. Cargo 1.10.30 added. Phase 2 moved `create.sql` out of `src/main/resources`, so the WAR no longer carries it (30f3756). Phase 3 pinned `maven-failsafe-plugin` 3.6.1 (the Surefire release) and `exec-maven-plugin` 3.6.4 and binds them only in the profile `it` for the integration tests (22c00cb); no dependency was added, and the WAR is unchanged |

### Phase 6 part 1 (2026-11-29)

The POM after ec5d507. Every version is the newest release at least two weeks old, except where the last column says otherwise; OSV lists no advisory for any of them (queried 2026-11-29).

| Artifact | Version (published) | Scope | Change and why |
|---|---|---|---|
| `jakarta.servlet:jakarta.servlet-api` | 6.1.0 (2024-05-24) | provided | Replaces `javax.servlet-api` 3.1.0: Servlet 6.1 is what Tomcat 11 implements (7e5d423) |
| `jakarta.servlet.jsp:jakarta.servlet.jsp-api` | 4.0.0 (2024-05-09) | provided | Replaces `javax.servlet.jsp-api` 2.3.1; Pages 4.0, Tomcat 11's level. IDE support only: no Java class uses it. Its POM declares Servlet 6.1 and EL 6.0 as provided, so no EL API is declared |
| `org.glassfish.web:jakarta.servlet.jsp.jstl` | 3.0.1 (2022-09-29) | compile | Replaces 1.2.6. The latest Jakarta Tags 3.0 implementation; its POM declares its API as provided, hence the next row. Still shades Xalan and BCEL, now under `org.eclipse.tags.shaded` (1,501 classes) |
| `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api` | 3.0.2 (2024-08-22) | compile, with exclusions | Replaces the 1.2.7 pin. Its POM declares `jakarta.servlet-api` 6.0.0 and `jakarta.el-api` 5.0.0 without a scope, so both are excluded (they would otherwise be packaged; Tomcat provides them). 3.1.0 is still a milestone |
| `com.mysql:mysql-connector-j` | 26.10.0 (2026-10-20) | runtime | Unchanged; current |
| `org.mindrot:jbcrypt` | 0.4 (2017) | compile | Unchanged; no later release |
| `org.commonmark:commonmark` | **0.32.0** (2026-11-01) | compile | Was 0.21.0, the last Java 8 build (948b629). 0.33.0 (2026-11-20) is too recent. §11 |
| `org.apache.commons:commons-lang3` | 3.21.0 (2026-09-25) | compile | Unchanged. Not held back by Java 8: 3.22.0 (2026-11-08) also targets Java 8, and nothing is listed against 3.21.0, so the optional move stays optional |
| `org.apache.logging.log4j:log4j-api`, `log4j-core` | 2.26.1 (2026-06-29) | compile, runtime | Unchanged; the latest 2.x. 3.0.0 is still a beta |
| `org.apache.logging.log4j:log4j-jakarta-web` | 2.26.1 (2026-06-29) | runtime | Replaces `log4j-web`, which is for `javax.servlet`. Same classes (`org.apache.logging.log4j.web.Log4jServletContextListener`, `Log4jServletFilter`) and the same `isLog4jAutoInitializationDisabled` parameter, so `web.xml` keeps them |
| `org.junit.jupiter:junit-jupiter` | **6.1.3** (2026-08-07) | test | Was 5.14.4, the last line for Java 8 (8cb2634). JUnit 6 needs Java 17; 6.2.0 is a milestone. It adds `org.jspecify:jspecify` 1.0.0 to the test classpath |
| `cargo-maven3-plugin` | 1.10.30 (2026-10-31) | plugin | Unchanged version; container `tomcat11x` with Tomcat 11.0.29 (2026-11-09), the JVM options of Tomcat's `catalina.sh` (ec5d507), and the execution `manager` for remote deploys (6e6f33c) |
| `tomcat7-maven-plugin` | — | — | **Removed** (6e6f33c); see P1 |
| `exec-maven-plugin` | 3.6.4 | plugin (profile `it`) | Unchanged. 3.7.0 (2026-11-09) is not held back by Java 8 and not needed |
| Lifecycle plugins | clean 3.5.0, resources 3.5.0, compiler 3.16.0, surefire and failsafe 3.6.1, war 3.5.1, install 3.2.0, deploy 3.2.0, dependency 3.11.0 | plugin | Unchanged; all are the newest 3.x releases and work at `release` 17 and with JUnit 6. The 4.0.0 betas were not considered |

`./mvnw dependency:tree` since then (test dependencies shortened):

```
by.bsuir:blog:war:1.0-SNAPSHOT
+- jakarta.servlet:jakarta.servlet-api:jar:6.1.0:provided
+- jakarta.servlet.jsp:jakarta.servlet.jsp-api:jar:4.0.0:provided
+- org.glassfish.web:jakarta.servlet.jsp.jstl:jar:3.0.1:compile
+- jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api:jar:3.0.2:compile
+- com.mysql:mysql-connector-j:jar:26.10.0:runtime
+- org.mindrot:jbcrypt:jar:0.4:compile
+- org.commonmark:commonmark:jar:0.32.0:compile
+- org.apache.commons:commons-lang3:jar:3.21.0:compile
+- org.apache.logging.log4j:log4j-api:jar:2.26.1:compile
+- org.apache.logging.log4j:log4j-core:jar:2.26.1:runtime
+- org.apache.logging.log4j:log4j-jakarta-web:jar:2.26.1:runtime
\- org.junit.jupiter:junit-jupiter:jar:6.1.3:test (api, params, engine, platform 6.1.3; opentest4j 1.3.0, apiguardian 1.1.2, jspecify 1.0.0)
```

**Transitive artifacts that end up in `WEB-INF/lib` on develop** (section 4):

| Transitive artifact | Brought in by | Needed? |
|---|---|---|
| `protobuf-java` 3.6.1 | #2 | Only by the MySQL X DevAPI, which the app does not use. Gone in phase 2: 26.10.0 would bring 4.36.1, which is excluded (de8d0db). |
| `javax.mail` 1.6.2 and `activation` 1.1 | #3 | No. |
| `jakarta.servlet.jsp.jstl-api` 1.2.4 | #6 | Yes. |
| `jakarta.servlet-api` 4.0.2 and `jakarta.el-api` 3.0.2 | #6, via the JSTL API POM | No; these two leak in. Gone in phase 0. |

**Vulnerabilities in what develop ships.** Eighteen CVEs affect the versions shipped on develop: main's twelve plus six in Log4j 2.16.0. None is reachable through the way the application uses the libraries. The upgrades with real security value are the MySQL driver (#2), for defence in depth, and Log4j, because every scanner flags 2.16.0. Both have been made: Log4j in phase 0, the driver in phase 2. Details are in each artifact's section.

| Where | CVEs in range | Exposed? | After phase 0, and phase 2 |
|---|---|---|---|
| Connector/J 8.0.16 | 5, one of them High | Low exposure (see §2). | Phase 2 (de8d0db): gone, replaced by 26.10.0, which had nothing listed as of 2026-11-16 |
| protobuf-java 3.6.1 | 5 | Not reachable. | Phase 2 (de8d0db): gone, excluded and not replaced |
| `org.glassfish:javax.el` 3.0.0 | 1 | Not used by Tomcat. | Removed |
| commons-lang3 3.3.2 | 1 | Different method. | 3.21.0: none listed by OSV |
| Xalan and BCEL shaded inside JSTL 1.2.6 | 2 | Not reachable. | Unchanged |
| Log4j 2.16.0 (`log4j-core` 5, `log4j-api` 1) | 6 | Not reachable (§10). | 2.26.1: none listed |

## 2. Declared dependencies

### §1 `junit:junit` 3.8.1, test (`pom.xml:17-22`)

- **What it is:** JUnit 3, published to Central on 2005-09-20 [S1].
  - *Derived:* it is probably a leftover from the Maven webapp archetype. `pom.xml:7-8` still has the archetype's `<name>` and `<url>`.
- **Use:** none. `src/test` does not exist, `target/test-classes` is empty, and nothing under `src/` mentions `junit`.
- **Scope:** `test` is correct. It is not packaged.
- **Transitive dependencies:** none.
- **Latest versions** (**Ext**, [S1]):
  - `junit:junit` 4.13.2 (2021-02-13), which is in maintenance mode.
  - `org.junit.jupiter:junit-jupiter` 5.14.4 (2026-04-26), the last JUnit 5 release. Its API jar is Java 8 bytecode (class major 52, checked).
  - JUnit 6.x (6.1.3, 2026-08-07) requires Java 17 [S13].
- **Upgrade target:** JUnit Jupiter 5.14.4, as long as the project stays on Java 8.
  - It needs a Surefire 3.x plugin. The Surefire 2.12.4 that Maven 3.8.x binds by default does not run JUnit 5 tests (see P2).
- **Vulnerabilities:** OSV lists none for 3.8.1 [S2].
- **Licence:** Common Public License 1.0 (from its POM).
- **Verdict:** replace when tests are added; until then it is harmless dead weight.

### §2 `mysql:mysql-connector-java` 8.0.16, compile (`pom.xml:23-27`); since phase 2 `com.mysql:mysql-connector-j` 26.10.0, runtime

*The analysis of 8.0.16 below is kept, because it is why the driver was replaced; the **Use** bullets describe the code after phase 2. What phase 2 did and verified is under "Phase 2: the upgrade as done" at the end of this section.*

- **What it is:** MySQL Connector/J, the JDBC driver.
  - GA on 2019-04-25 (**Ext**, [S4]); the Central upload is dated 2019-03-20.
  - At release it was "suitable for use with MySQL Server versions 8.0, 5.7, and 5.6" [S4].
- **Use:** at runtime only. No Java file imports `com.mysql`, before or after phase 2.
  - The driver class is named in `db.properties:8` (`com.mysql.cj.jdbc.Driver`; `:1` on develop).
  - On develop it was loaded with `Class.forName` before every connect (`mapper/impl/ConnectionPoolImpl.java:97`). Since phase 2 it is loaded once, in `mapper/util/ConnectionPoolFactory.java:69` (503a917), because Tomcat does not register a driver from `WEB-INF/lib` through JDBC's service-provider loading (see `doc/stack.md` §2.3). Connections come from `DriverManager.getConnection` in `mapper/impl/ConnectionFactoryImpl.java:29`.
  - `listener/PersistenceListener.java:42,97-98` names `com.mysql.cj.jdbc.AbandonedConnectionCleanupThread` as a string and calls its `checkedShutdown()` through reflection when the application stops (ae07432), so nothing compiles against the driver.
  - The URL is `jdbc:mysql://localhost:3306/blog?…` (`db.properties:20`; `jdbc:mysql://localhost/blog` with no properties at `:2` on develop). It is the classic protocol, not the X DevAPI. Its properties are listed under "Phase 2" below.
  - JDBC features used:
    - `getObject(column, Class)` (`mapper/impl/QueryExecutorImpl.java:169`);
    - `setObject` (`:185`);
    - `getGeneratedKeys` (`:97`);
    - `Connection.isValid` (`mapper/impl/ConnectionPoolImpl.java:154`, since cd467cc).
    - `setAutoCommit`, which develop called, is gone: since d30d998 every statement runs in auto-commit mode.
  - Features not used anywhere in `src/` (grep finds none): `SQLXML`/`getSource`, `LOAD DATA LOCAL`, `mysqlx`, BLOB/CLOB.
- **Scope:** `compile` works, but `runtime` is more accurate. Nothing compiles against the driver, and `runtime` still packages it into `WEB-INF/lib`. Phase 0 made it `runtime`, and the 26.10.0 declaration keeps it (`pom.xml:63`).
  - The alternative is a Tomcat JNDI DataSource. The jar then goes into Tomcat's `lib/`, and the dependency becomes `provided` or is dropped. That is the stack decision covered in `doc/stack.md`.
- **Transitive dependencies:** `com.google.protobuf:protobuf-java:3.6.1`, compile scope, from the driver's POM, so it is packaged.
  - Inside the driver, protobuf is referenced only by the X DevAPI packages: 385 classes in `com.mysql.cj.x`, `com.mysql.cj.protocol.x` and `com.mysql.cj.xdevapi`.
  - No class in `com.mysql.cj.jdbc` references protobuf or the X protocol (checked in the jar). It is dead weight for this app.
  - The same holds for 26.10.0 and protobuf 4.36.1, which phase 2 excluded; see "Phase 2" below.
- **Relocation** (**Ext**):
  - From 8.0.31 on, `mysql:mysql-connector-java` is only a relocation POM pointing to `com.mysql:mysql-connector-j` [S6].
  - The last version under the old coordinates is 8.0.33.
  - New releases: 8.1.0 to 8.4.0 (2024-04-30), 9.0.0 to 9.7.0 (2026-04-22), 26.7.0 (2026-07-29) and **26.10.0 (2026-10-21, latest)** [S1, S4]. On Central the 26.10.0 jar is dated 2026-10-20, and `maven-metadata.xml` lists 26.10.0 as both `latest` and `release` (checked again on 2026-11-16 for phase 2) [S1].
- **About 26.10:**
  - It supports JRE 8 or later and implements JDBC 4.2 [S5]. The 26.10.0 jar is Java 8 bytecode (checked: class major version 52; its manifest says `Created-By: 1.8.0_461-b11` and `Specification-Version: 4.2`).
  - It "supports MySQL 8.4 and higher" [S5].
  - 9.7.0 was the last release documented for "MySQL Server version 8.0 and later" [S4].
- **Upgrade target:** `com.mysql:mysql-connector-j:26.10.0`, if the server is MySQL 8.4 or later. **Phase 2 chose exactly this** (de8d0db): the project's database is MySQL 8.4.13 (`compose.yaml`).
  - If the server must stay on 8.0, there is no clean choice. 9.7.0 is in the affected range of four July 2026 CVEs (see the vulnerabilities list below). Upgrading the server is the better path; see `doc/stack.md`.
  - 26.10.0 pulls `protobuf-java` 4.36.1 (Java 8 bytecode, no OSV advisories) and an optional OCI SDK (`oci-java-sdk-common` 3.95.2), which is not packaged.
- **Breaking changes relevant to this code:**
  - **8.0.17 fixed the NULL-to-0 behaviour that review D2 relies on** (**Ext** [S4], confirmed in bytecode).
    - The release note reads: "`ResultSetImpl.getObject()`, when autoboxing a value of a primitive type retrieved from a column, returned a non-null object when the retrieved value was null (Bug #29446100)".
    - In 8.0.16, `getObject(int, Long.class)` returns `Long.valueOf(getLong(i))`.
    - In 8.0.17 and 26.10.0, the same branch returns `thisRow.getValue(i, longValueFactory)`.
    - So any upgrade past 8.0.16 makes nullable columns read as `null`. Setters that take primitive fields (on develop `entities/UserEntity.java:13`, a `long`) then throw an NPE. That is review D2's latent defect, which becomes live. The order the review asks for still holds: fix D2 first.
    - **Phase 2 fixed D2 first** (5d2ee8b): the field is now a `Long` (`entities/UserEntity.java:14`).
  - **8.0.23 changed time-zone handling** (**Ext** [S4], `news-8-0-23`).
    - It added `connectionTimeZone`, `preserveInstants` and `forceConnectionTimeZoneToSession`, and `serverTimezone` became an alias.
    - Before 8.0.23, a server time zone the driver did not recognise stopped the connection from being established.
    - On develop `db.properties:2` set none of these (review H3). Phase 1 set `serverTimezone=UTC` (5cec53c); phase 2 uses `connectionTimeZone=UTC` with `forceConnectionTimeZoneToSession=true` (de8d0db), and the timestamp behaviour was checked against the real server (below).
  - **Unchanged:** the driver class name `com.mysql.cj.jdbc.Driver` (it is present in the 26.10.0 jar) and the URL syntax.
- **Vulnerabilities** in the declared version (**Ext**, NVD [S3] and OSV [S2]). Oracle publishes CVSS vectors but no technical details for Connector/J CVEs. **Since phase 2 none of these applies:** 8.0.16 is no longer declared or packaged (de8d0db).

  | CVE | Affected | CVSS 3.1 | Fixed in | Preconditions (vector) | This project exposed? |
  |---|---|---|---|---|---|
  | CVE-2020-2934 | ≤ 8.0.19 | 5.0 Medium | 8.0.20 | Network, high complexity, user interaction | Unlikely. The database is on localhost and the URL is fixed. |
  | CVE-2021-2471 | 8.0.0–8.0.26 | 5.9 Medium | 8.0.27 | High privileges. Third-party analysis: XXE in `MysqlSQLXML.getSource` [S15]. | **No.** No `SQLXML` is used. |
  | CVE-2022-21363 | ≤ 8.0.27 | 6.6 Medium | 8.0.28 | High privileges, high complexity | Unlikely. It needs control of the server or the connection settings. |
  | CVE-2023-21971 | ≤ 8.0.32 | 5.3 Medium | 8.0.33 | High privileges, user interaction | Unlikely. |
  | CVE-2023-22102 | ≤ 8.1.0 | **8.3 High** | 8.2.0 | Network, high complexity, user interaction, scope change | Unknown, probably low. It is the main reason to upgrade. |

  - **Not affected** (fixed in or before 8.0.16): CVE-2018-3258 (≤ 8.0.12), CVE-2019-2692 (≤ 8.0.15) and CVE-2020-2875 (≤ 8.0.14).
  - **Coverage gap:** OSV records only 2021-2471, 2022-21363 and 2023-22102 against the old coordinates. A scanner that uses only OSV/GHSA under-reports this artifact.
  - **Advisories on the newer lines**, relevant when choosing a target [S3]:
    - CVE-2025-30706 (9.0.0–9.2.0);
    - CVE-2026-60586, -60623, -60624 and -61082 (9.7.0–9.7.1, up to 7.7 High);
    - CVE-2026-101677, -101678 and -101768 (26.7.0, up to 8.1 High).
    - Nothing was listed against 26.10.0 as of 2026-11-16.
- **Maintenance:** actively maintained under the new coordinates, with quarterly releases.
- **Licence:**
  - 8.0.16: GPLv2 with FOSS exception (from its POM).
  - `mysql-connector-j`: GPLv2 with Universal FOSS Exception 1.0.
- **Verdict:** replace with `com.mysql:mysql-connector-j:26.10.0` in `runtime` scope, after fixing review D2. Check the timestamp behaviour against the real server.
  - **Option:** exclude `protobuf-java`, which saves 1.8 MB. *Derived:* this is safe for `jdbc:mysql://` URLs, but it was not tested.
  - **Phase 2: done**, with the option taken; the exclusion is now verified (below).

**Phase 2: the upgrade as done.**
- **Order.** Review D2 was fixed first (5d2ee8b): `UserEntity.userInfoId` became a `Long`, the metadata of `p_published` was made not nullable to match the schema, and `BlogMetadataTest` checks every column's field type and nullability against `create.sql`. **Observed:** a user whose `u_ui_id` is NULL renders on 26.10.0.
- **Declaration** (`pom.xml:56-70`, de8d0db): `com.mysql:mysql-connector-j:26.10.0`, scope `runtime`, with an `<exclusion>` of `com.google.protobuf:protobuf-java`. The driver class name is unchanged, and the driver is still loaded with `Class.forName` (once, since 503a917).
- **Why this version.** It is the current release [S1]. It supports MySQL 8.4 and higher, JRE 8 or higher and JDBC 4.2 [S5], which matches the project's MySQL 8.4.13 and its Java 8 target, and its classes are Java 8 bytecode (above). Nothing was listed against it as of 2026-11-16, while 9.7.x and 26.7.0 have advisories (above).
- **The `protobuf-java` exclusion, verified.**
  - The 26.10.0 POM declares `protobuf-java` 4.36.1 (compile) and `oci-java-sdk-common` 3.95.2 (optional, so never resolved).
  - `jdeps -verbose:class` on the 26.10.0 jar (checked): the 373 classes that reference `com.google.protobuf` all sit in `com.mysql.cj.x.protobuf` (352), `com.mysql.cj.protocol.x` (19) and `com.mysql.cj.xdevapi` (2).
  - Outside those three packages, only `com.mysql.cj.DataStoreMetadataImpl` and `com.mysql.cj.MysqlxSession` refer to them, and those two are referenced only from `com.mysql.cj.xdevapi`. No class in `com.mysql.cj.jdbc` refers to any of them.
  - **Observed:** without protobuf, every page renders and all six seeded accounts log in. The WAR holds 8 jars instead of 9 (section 4).
- **URL properties** (`db.properties:20`):
  - `connectionTimeZone=UTC`. Phase 1 had set `serverTimezone=UTC` (5cec53c), which is now its alias.
  - `forceConnectionTimeZoneToSession=true`. It replaces phase 1's `sessionVariables=time_zone='%2B00:00'`, whose `+` had to be written `%2B` because the driver URL-decodes property values.
  - `characterEncoding=UTF-8`, set in phase 1 (5cec53c).
  - `connectTimeout=5000`, so a connect to an unreachable server fails after 5 seconds.
  - `socketTimeout=10000` (2b11202). With the database container paused, requests hung in the driver's handshake read (`NativeProtocol.readServerCapabilities`), which `connectTimeout` does not cover. **Observed** with `docker compose pause`: requests now end on the 500 page after 10 to 14 seconds.
- **Observed** with the JVM in Europe/Minsk (UTC+3) against MySQL 8.4.13:
  - timestamps are written as UTC (equal to `UTC_TIMESTAMP()`) and shown in the JVM's zone;
  - the session `time_zone` is `+00:00`;
  - `character_set_client` and `character_set_connection` are `utf8mb4`, and `collation_connection` is `utf8mb4_0900_ai_ci`;
  - Cyrillic text and a 4-byte emoji round-trip.
- **Redeploy.** At shutdown `PersistenceListener` closes the pool, deregisters the JDBC drivers loaded by the web application's class loader and calls `AbandonedConnectionCleanupThread.checkedShutdown()` (ae07432; the method is public and static in 26.10.0, checked). **Observed** on Tomcat 9.0.123: undeploy and redeploy no longer warn about the driver or its cleanup thread, and the manager's `findleaks` reports nothing. The pre-phase-2 WAR, deployed alongside for comparison, still triggered both warnings.
- **Settings and account, for completeness.** Every `db.properties` key can be overridden by an environment variable `BLOG_DB_<KEY>` (7d51f2f), and the application connects as the MySQL account `blog`@`'%'`, which has SELECT, INSERT, UPDATE and DELETE on `blog.*` only (561d1c0). Neither depends on the driver version; `doc/stack.md` §2.3 has the details.

### §3 `javax:javaee-api` 8.0.1, compile by default (`pom.xml:28-32`)

- **What it is:** the complete Java EE 8 API, published 2019-04-08 [S1].
  - The jar is 1,987,147 bytes, with 2,405 entries and 2,251 classes in 134 packages.
  - The largest groups, in classes:

    | Package | Classes |
    |---|---|
    | `javax.faces` | 527 |
    | `javax.persistence` | 207 |
    | `javax.enterprise` | 192 |
    | `javax.servlet` (Servlet 4.0, JSP 2.3, JSTL 1.2) | 165 |
    | `javax.validation` | 143 |
    | `javax.mail` | 140 |
    | `javax.ws` | 137 |
    | `javax.el` | 49 |

- **Use:** only the Servlet API.
  - On develop, 19 files import `javax.servlet` or `javax.servlet.http`, in 58 import lines (§4).
  - Nothing imports any other Java EE package; grep for `javax.persistence`, `.el`, `.faces`, `.ws`, `.mail`, `.inject`, `.annotation`, `.validation`, `.json` and others finds none.
  - On main the compiled classes referenced 11 `javax.servlet` types, all of which exist in Servlet 3.1. Develop's code still compiles against `javax.servlet-api` 3.1.0 alone, both in the scratch compile of this audit and in the phase 0 build, so it still uses nothing newer.
- **Redundancy:** fully redundant with §4.
  - It also comes **first** on the compile classpath. The m2e order is: `junit`, `mysql`, `protobuf`, **`javaee-api`**, `javax.mail`, `activation`, **`javax.servlet-api`**, and so on. So the code compiles against Servlet 4.0 while `web.xml:2-3` declares 3.1.
  - No Servlet-4.0-only API is used today. `LocaleFilter` implements `init` and `destroy` itself (`filter/LocaleFilter.java:62,65`), so the default methods added in 4.0 are not needed.
- **Scope:** wrong. With no `<scope>`, it is `compile`, so the whole jar is packaged.
- **Transitive dependencies:** its POM declares `com.sun.mail:javax.mail:1.6.2` as compile and **not optional**, which in turn pulls `javax.activation:activation:1.1`.
  - Both are packaged; the m2e result lists them as compile.
  - `javax.mail` is the real JavaMail implementation (659 KB), not just the API.
  - Its other dependencies are optional, so they are not resolved.
- **At runtime on Tomcat 9** (**Ext**, Tomcat 9.0.x source [S7]):
  - `javax.servlet.*` (except `javax.servlet.jsp.jstl.*`), `javax.el.*`, `javax.annotation.*`, `javax.websocket.*` and `javax.security.auth.message.*` are loaded from the container first. The WAR's copies are ignored.
  - Everything else would load from the WAR, but nothing asks for it.
  - On the embedded Tomcat 7 of `tomcat7:run`, the whole jar is skipped, because it contains `javax/servlet/Servlet.class` [S8].
- **Latest:** 8.0.1 is final. The successor is `jakarta.platform:jakarta.jakartaee-api`, which is not needed here.
- **Vulnerabilities:** OSV lists none for `javaee-api` 8.0.1, `javax.mail` 1.6.2 or `activation` 1.1.
- **Licence:**
  - `javaee-api`: CDDL + GPLv2 with Classpath Exception.
  - `javax.mail` 1.6.2: CDDL/GPLv2+CE.
  - `activation`: CDDL 1.0.
- **Verdict:** remove. **Phase 0:** removed.

### §4 `javax.servlet:javax.servlet-api` 3.1.0, provided (`pom.xml:33-38`)

- **What it is:** the Servlet 3.1 API, published 2013-04-25.
- **Use:** the main compile-time API of the project.
  - 19 files on develop, all in `action/`, `controller/` and `filter/`.
  - Examples: `controller/Controller.java:17` (`extends HttpServlet`), `filter/LocaleFilter.java:17` (`implements Filter`) and `action/Action.java:23` (the `execute(HttpServletRequest, HttpServletResponse)` signature).
  - On develop it is shadowed on the compile classpath by §3 (and by the Servlet 4.0 jar that §6 pulls in). Since phase 0 it is the only Servlet API on the classpath.
- **Scope:** `provided` is correct. Tomcat supplies the API.
- **Version:** matches `web.xml:2-3` (version 3.1).
  - Latest `javax.servlet-api`: 4.0.1 (2018-04-20).
  - The `javax` namespace continues as `jakarta.servlet:jakarta.servlet-api` 4.0.x (latest 4.0.4, 2020-06-18). From 5.0 on, the packages are `jakarta.*` [S1].
  - **Rec:** stay on 3.1.0 while `web.xml` declares 3.1. Move to 4.0.1 only together with `web.xml` 4.0, once Tomcat 9 is the minimum container (`doc/stack.md`).
- **Transitive dependencies:** none.
- **Vulnerabilities:** none (OSV). It is an API jar, so nothing in it executes.
- **Licence:** CDDL + GPLv2 with Classpath Exception.
- **Verdict:** keep.

### §5 `javax.servlet.jsp:javax.servlet.jsp-api` 2.3.1, provided (`pom.xml:39-44`)

- **What it is:** the JSP 2.3 API, published 2013-04-01.
- **Use:** none at compile time.
  - No Java file imports `javax.servlet.jsp`, and no class in `target/classes` references it.
  - The JSPs, fragments and `webapp/WEB-INF/tags/template/base.tag` are compiled by the container's Jasper, using the container's own JSP API.
  - Its only plausible role is JSP validation in an IDE.
- **Scope:** `provided` is correct if it is kept.
- **Transitive dependencies:**
  - Its POM declares `javax.servlet-api` 3.0.1 and `javax.el-api [3.0-b08,)`, both as provided. They are not transitive, so the open version range is never resolved.
- **Latest:**
  - In the `javax` namespace: 2.3.3 (2018-08-01).
  - As `jakarta.servlet.jsp:jakarta.servlet.jsp-api`: 2.3.6 (2019).
- **Vulnerabilities:** none (OSV).
- **Licence:** CDDL + GPLv2 with Classpath Exception.
- **Verdict:** keep as provided (harmless), or remove. No version change is needed.

### §6 `org.glassfish.web:jakarta.servlet.jsp.jstl` 1.2.6, compile (`pom.xml:45-49`)

- **What it is:** the GlassFish/EE4J implementation of JSTL 1.2, published 2019-01-24.
  - Despite the "jakarta" in its name, its packages are `javax` (`org.apache.taglibs.standard`, 257 classes).
  - The 3.69 MB jar also contains 1,501 **shaded** classes under `com.oracle.wls.shaded`: Xalan-J **2.7.2** (the version was read from the shaded `Version` class), BCEL, java_cup and regexp.
  - Only two JSTL classes use the shaded code: `JSTLXPathFactory` and `JSTLXPathImpl`, the XPath support of the `x:` tags.
- **Use:** heavy.
  - `webapp/WEB-INF/fragment/base.jspf:1-3` declares the `c`, `fn` and `fmt` taglibs with the classic URIs. `web.xml:19-20` includes that file into every JSP as a prelude.
  - Tags used across the JSPs:
    - **`c:`** — 127 tags: `c:param` 46, `c:url` 32, `c:out` 23, and others.
    - **`fmt:`** — 26 tags: `fmt:message` 24, plus `fmt:setLocale` and `fmt:setBundle` at `base.jspf:7-8`.
    - **`fn:`** — 6 calls: `fn:length` 5 and `fn:trim` 1 (`tags/template/base.tag:9`).
  - `webapp/index.jsp:1` uses `c:redirect`.
  - There is no `sql:` or `x:` usage.
  - **Develop adds a Java dependency on the jar's internals:** `service/impl/PostServiceImpl.java:12` imports the shaded class `com.oracle.wls.shaded.org.apache.xpath.functions.Function`. The import is unused, but `javac` fails without this jar on the classpath (checked). See review H6. **Phase 1 removed it** (52b1bc8); no Java file refers to `com.oracle.wls` any more.
  - The tag counts above are main's; develop's are in `doc/stack.md` §2.2.
- **Scope:** `compile` is correct. Tomcat does not ship JSTL.
- **Transitive dependencies:**
  - Its POM declares the Servlet, JSP and EL APIs as provided, so they are not transitive.
  - It declares `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api:1.2.4` in compile scope.
  - **That API POM in turn declares `jakarta.servlet:jakarta.servlet-api:4.0.2` and `jakarta.el:jakarta.el-api:3.0.2` with no scope, which means compile.** See its POM, lines 240-255 in `~/.m2`.
  - So a second Servlet API (4.0, 85 classes) and a second EL API are **packaged into the WAR**. The m2e result lists both as compile.
  - This leak was missed by review H1 (see section 5).
- **Latest:**
  - 1.2.6 is the last `javax`-namespace release of this implementation. 2.0.0 (2020) and 3.0.x (3.0.1, 2022-09-29) are `jakarta`.
  - The JSTL **API** has a later `javax` release: **1.2.7** (2019-08-19).
    - Its jar has the same 22 `javax.servlet.jsp.jstl` classes as 1.2.4 (checked).
    - Its POM declares the Servlet, JSP and EL APIs as `provided` [S1]. Pinning it removes the leak.
  - The other `javax` option, Apache `taglibs-standard-impl` 1.2.5, dates from 2015; it is not an improvement.
- **Vulnerabilities:** OSV lists none for this artifact. The shaded code is invisible to scanners keyed on Maven coordinates.
  - **CVE-2022-34169**, in Xalan-J ≤ 2.7.2 (7.5 High, fixed in 2.7.3) [S2, S3]: integer truncation in the XSLTC compiler, triggered by a malicious stylesheet.
  - **CVE-2022-42920**, in BCEL < 6.6.0 (rated Critical by GHSA) [S2]: out-of-bounds write through BCEL's class-generation API. The version of the shaded BCEL could not be identified.
  - **Exposure: none.** Both are reached only by compiling XSLT.
    - In this jar, `x:transform` uses `TransformerFactory.newInstance()`. There is no `META-INF/services` override, so the JDK's own XSLT is used, not the shaded Xalan.
    - The project uses no `x:` tags at all.
- **Maintenance:** the `javax` line has been frozen since 2019.
- **Licence:** EPL 2.0 or GPLv2 with Classpath Exception.
- **Verdict:** keep 1.2.6, and pin `jakarta.servlet.jsp.jstl-api` to 1.2.7 in `<dependencyManagement>`. **Phase 0:** done; the WAR now holds no Servlet or EL API jar (observed).

### §7 `org.glassfish:javax.el` 3.0.0, compile (`pom.xml:50-54`)

- **What it is:** GlassFish Expression Language 3.0, published 2013-04-25. The jar holds both the `javax.el` API (46 classes) and the `com.sun.el` implementation (110 classes).
- **Use:** none.
  - No Java file references `javax.el` or `com.sun.el`.
  - EL in the JSPs is evaluated by the container.
  - Grep over `webapp/` finds no EL-3.0-only syntax (lambdas, `.stream()`, `+=`, `;`). An EL 2.2 container would also do.
- **At runtime on Tomcat 9** (**Ext**, Tomcat 9.0.x source [S7]):
  - `javax.el.*` is loaded from the container first (`WebappClassLoaderBase.filter`), so this jar's API classes are ignored.
  - `ExpressionFactory.newInstance()` looks for an implementation in this order: ServiceLoader, then `el.properties`, then the `javax.el.ExpressionFactory` system property. If none is found, it uses `org.apache.el.ExpressionFactoryImpl`.
  - This jar has **no** `META-INF/services/javax.el.ExpressionFactory` entry (checked), and neither does any other packaged jar.
  - So Tomcat uses its own EL, and the GlassFish implementation is never used.
  - On Tomcat 7 (`tomcat7:run`), the whole jar is skipped, because it contains `javax/el/Expression.class` [S8].
- **Scope:** it should not be a dependency at all.
- **Transitive dependencies:** none (`junit` is test scope).
- **Vulnerabilities:**
  - **CVE-2021-28170**, 5.3 Medium (**Ext** [S2, S3]): the EL parser accepts some invalid expressions as valid.
  - OSV marks every `org.glassfish:javax.el` version up to 3.0.1-b12 as affected. The fix is in the successor `org.glassfish:jakarta.el` 3.0.4.
  - **Exposure: none.** Tomcat does not use this implementation, and every EL expression comes from the application's own JSPs, never from user input.
- **Latest:** 3.0.1-b12 (2020-10-12), which is still affected. The coordinates are abandoned in favour of `org.glassfish:jakarta.el`.
- **Licence:** CDDL + GPLv2 with Classpath Exception.
- **Verdict:** remove. **Phase 0:** removed.

### §8 `org.mindrot:jbcrypt` 0.4, compile (`pom.xml:55-59`)

- **What it is:** Damien Miller's bcrypt for Java. The Central upload is dated 2017-02-13.
- **Use:** one class.
  - On develop: the import at `service/util/impl/AuthenticationUtilImpl.java:6`, `BCrypt.checkpw` at `:27`, `BCrypt.gensalt(10, SecureRandom.getInstanceStrong())` at `:32`, and the callers at `service/impl/UserServiceImpl.java:76,96,237`.
  - The broken hashing logic is review A2. It is not a library problem. **Observed (2026-11-16):** a real bcrypt hash written into the database by hand lets a user log in.
  - **Phase 1 fixed A2** (cf9aa7d): `BCrypt.hashpw(passwd, BCrypt.gensalt(10, RANDOM))` at `AuthenticationUtilImpl.java:47`, and `BCrypt.checkpw` at `:36`, where a hash jBCrypt cannot parse now counts as a failed log-in instead of an exception. The import is at `:8`; the callers are `UserServiceImpl.java:78,98,246`.
- **Scope:** `compile` is correct; the jar is packaged (17 KB).
- **Transitive dependencies:** none.
- **Latest:** 0.4 is the latest release.
  - The upstream repository's last commit is from 2013-05-10, and its last push from 2017 [S16]. It is unmaintained but small and stable.
- **Behaviour worth knowing** (checked in bytecode): `hashpw` and `checkpw` accept only the `$2$` and `$2a$` prefixes.
  - Anything else throws `IllegalArgumentException("Invalid salt revision")`. That includes `$2b$` and `$2y$` hashes, which many other tools produce.
  - So when review A2's fix seeds real hashes into `create.sql`, they must be `$2a$` hashes. **Phase 1** seeds `$2a$` hashes with cost 10, made with jBCrypt 0.4 (e28a6a4); all six seeded accounts log in (**Observed**).
- **Vulnerabilities:**
  - CVE-2015-0886: an integer overflow that weakens hashes with the maximum cost factor. It affects versions "before 0.4" (NVD [S3]), so 0.4 is not affected.
  - OSV lists nothing for 0.4.
- **Alternative:** `at.favre.lib:bcrypt` 0.10.2 (2023-02-12, Apache-2.0, upstream active as of 2025-03 [S16]) if `$2b$`/`$2y$` interoperability is ever needed. Nothing requires it today.
- **Licence:** ISC (from its POM).
- **Verdict:** keep.

### §9 `org.apache.commons:commons-lang3` 3.3.2, compile (`pom.xml:60-65`)

- **What it is:** Apache Commons Lang, published 2014-04-06.
- **Use:** exactly one method, called from one JSP. There is no Java import.
  - `webapp/WEB-INF/tld/blog.tld:17-20` maps the EL function `blog:abbreviate` to `StringUtils.abbreviate(String, int)`.
  - `base.jspf:4` declares that taglib.
  - The only call is `webapp/WEB-INF/fragment/post.jspf:49`: `${blog:abbreviate(post.content, 400)}`.
- **Scope:** `compile` is fine. It must be packaged, because the EL function class is loaded at runtime.
- **Transitive dependencies:** none. Every dependency in its POM is test scope, in both 3.3.2 and 3.22.0.
- **Latest:** **3.22.0** (2026-11-08) [S1].
  - Its POM targets Java 8 and describes the release as "(Java 8+)".
  - `abbreviate(String, int)` is still public and not deprecated. This was checked in the local 3.20.0 jar; 3.22.0 itself was not disassembled.
- **Vulnerabilities:**
  - **CVE-2025-48924**, 5.3 Medium (NVD [S3]; OSV [S2]), affects 3.0 up to but not including 3.18.0. `ClassUtils.getClass(...)` can throw a `StackOverflowError` on very long input.
  - **Exposure: none.** Only `StringUtils.abbreviate` is used.
- **Licence:** Apache-2.0.
- **Verdict:** upgrade to 3.22.0.
  - **Option:** a five-line `abbreviate` method in the project, with `blog.tld:17` pointed at it. That would remove a 765 KB jar that exists for one call.
- **Phase 5 part 1:** the EL function `blog:abbreviate` is gone; `view.Markdown.excerpt` calls `StringUtils.abbreviate` from Java instead (on the plain text of the Markdown), so the use is still that one method.
- **Phase 0** chose 3.21.0 (2026-09-25) rather than 3.22.0. Both are past the CVE fix, both POMs target Java 8 (checked), and OSV lists nothing for 3.21.0. Moving to 3.22.0 is optional.

### §10 `org.apache.logging.log4j:log4j-api` and `log4j-core` 2.16.0, compile (`pom.xml:66-75`, added on develop)

- **What it is:** Apache Log4j 2. 2.16.0 was released in December 2021 (the jars in `~/.m2` are dated 2021-12-13), as the second Log4Shell fix.
- **Use:**
  - `log4j-api` at compile time: 13 classes declare `private static final Logger LOGGER = LogManager.getLogger(...)` (all actions except `LogoutAction`, plus `UserServiceImpl`), with 11 `error` and 1 `warn` calls (from the bytecode).
  - `log4j-core` at runtime only, as the implementation, configured by `src/main/resources/log4j2.xml`: a console appender and a rolling file appender (review H5). No Java file imports `org.apache.logging.log4j.core`.
- **Scope:** both are declared without a scope, so `compile`. `runtime` is more accurate for `log4j-core`.
- **Transitive dependencies:** `log4j-core`'s POM declares `log4j-api` (compile); everything else in it is optional, provided or test. So the develop WAR gains exactly the two jars (observed).
- **Missing companion:** `log4j-web`. The Log4j manual recommends it in a servlet container so that Log4j is started and stopped with the application (**Ext**, logging.apache.org "Jakarta EE" page; for `javax` applications it is `log4j-web`, not `log4j-jakarta-web`).
- **Latest:** 2.26.1 (2026-06-29) on Maven Central; 2.25.5 (2026-07-01) on the older line. The 2.26.1 `log4j-api` jar is Java 8 bytecode (checked; one class is version 53). The 3.0.0 line is still in beta.
- **Vulnerabilities** (**Ext**: the Log4j security page and OSV, 2026-11-16). Six advisories in these two modules include 2.16.0:
  - `log4j-core`: CVE-2021-45105 (uncontrolled recursion in self-referential lookups; fixed in 2.17.0), CVE-2021-44832 (JDBC appender configuration; fixed in 2.17.1), CVE-2025-68161 (Socket appender TLS host name; 2.25.3), CVE-2026-34477 (TLS `verifyHostName` ignored; 2.25.4), CVE-2026-34480 (`XmlLayout` event loss; 2.25.4);
  - `log4j-api`: CVE-2026-49844 (`MapMessage` JSON encoding; 2.25.5).
  - The page lists two more that include 2.16.0, in `log4j-1.2-api` and `log4j-layout-template-json`, which the project does not use.
  - **Exposure: none.** The configuration uses no context lookups, Socket or JDBC appender, TLS, `XmlLayout`, JSON template layout or `MapMessage`, and the code never writes the Thread Context. 2.16.0 already removed message lookups and disabled JNDI.
  - Nothing is listed against 2.26.1.
- **Licence:** Apache-2.0.
- **Verdict:** upgrade both to 2.26.1, make `log4j-core` `runtime`, and add `log4j-web` 2.26.1 (`runtime`). Keep Log4j 2 rather than switching to SLF4J or `java.util.logging`: the code already uses its API.
- **Phase 0:** done exactly so (3f4978e).
- **Phases 1 and 2** changed the configuration, not the artifacts:
  - `log4j2.xml:5,11` writes `blog.log` to `${sys:catalina.base}/logs`, falling back to `<java.io.tmpdir>/blog/logs` outside Tomcat, instead of develop's hardcoded Windows path (a8cdd0b, review H5).
  - `web.xml:33-40` disables `log4j-web`'s automatic initialisation (`isLog4jAutoInitializationDisabled`) and declares `Log4jServletContextListener` as the first listener, and `web.xml:73-86` maps `Log4jServletFilter` (ae07432). Otherwise `log4j-web` registers its listener after `PersistenceListener` and stops logging before that listener's shutdown messages are written.
  - The last `System.out` call went to a Log4j logger (aba1c02). After phase 2, 9 classes declare a logger. Of the actions only `WritePostAction` still does: the others now throw `ActionException`, and the controller logs it (fb0266c).
- **Phase 6 part 1:** `log4j-web` became `log4j-jakarta-web` 2.26.1 (7e5d423), its `jakarta.servlet` twin with the same class names and parameters; `web.xml` is unchanged apart from its schema. **Observed** on Tomcat 11.0.29: `PersistenceListener`'s shutdown messages are logged, and Tomcat's leak checks report nothing at undeploy.

### §11 `org.commonmark:commonmark` 0.21.0, compile (added in phase 5 part 1, 7b76ba7)

- **What it is:** commonmark-java, a CommonMark (Markdown) parser and HTML renderer. BSD-2-Clause licence.
- **Use:** `view.Markdown`: `Parser` and `HtmlRenderer` (with `escapeHtml(true)`, `sanitizeUrls(true)`, a project `UrlSanitizer` and `softbreak("<br>\n")`), and the node visitor for plain-text excerpts. No extension modules.
- **Why 0.21.0:** it is the last release built for Java 8. **Verified in the jar:** all 156 classes of 0.21.0 are class-file version 51 (Java 7) and its manifest says `Build-Jdk-Spec: 1.8`; 0.22.0 (2024-03-15) is version 55 (Java 11), and so are the releases after it (0.33.0 is the latest listed in Maven Central's metadata on 2026-11-25). 0.21.0 was published on 2022-11-17 (Maven Central's `Last-Modified`), far more than two weeks ago.
- **Transitive dependencies:** none (its POM has test dependencies only). The WAR gains one jar of 170,750 bytes.
- **Vulnerabilities:** none listed. **Ext:** OSV, queried on 2026-11-25 for `org.commonmark:commonmark` (all versions and 0.21.0), returned no advisories.
- **Safety configuration:** raw HTML blocks and inline HTML are escaped, not passed through; link and image addresses go through `Markdown.SchemeSanitizer` (only http, https, mailto; images only http, https; addresses without a scheme allowed), which removes whitespace and control characters before reading the scheme; the renderer escapes text and attributes and adds `rel="nofollow"` to links. `MarkdownTest` covers script elements, HTML blocks, event handlers, `javascript:`/`data:`/`vbscript:` links (also entity-encoded, with a tab, upper case, as autolinks and as reference definitions), attribute break-outs and entities.
- **Alternative considered:** a hand-written renderer for a documented subset, escaping first. Rejected because a maintained CommonMark implementation with raw HTML escaped handles nesting, code spans and link syntax correctly, and a Java-8-compatible release exists; the hand-written parts that matter for safety (the scheme check) are small and tested.
- **Verdict:** keep 0.21.0 while the build targets Java 8; it receives no fixes on that line. Phase 6 (Java 17) should move to the current release, whose API for this use is the same.
- **Phase 6 part 1** (948b629): **0.32.0** (2026-11-01), the newest release at least two weeks old (0.33.0 came out on 2026-11-20); Java 11 bytecode (version 55), a module descriptor, still no dependencies, 221,729 bytes. OSV lists no advisory for any version. The changelog between 0.21.0 and 0.32.0 changes nothing `view.Markdown` uses: `escapeHtml`, `sanitizeUrls`, `urlSanitizer`, `softbreak`, `nodeRendererFactory`, `attributeProviderFactory` and `AbstractVisitor` are unchanged. Three changes matter: 0.23.0 lets the *default* `UrlSanitizer` allow `data:` (the project's `SchemeSanitizer` still refuses it); 0.23.0 makes `LinkReferenceDefinition` a `Block` (it has no children, so the excerpt does not separate it); 0.30.0 caps inline nesting at 100 levels and fixes several quadratic and stack-overflow inputs. **Observed:** on 0.21.0 a body of 20,000 nested emphasis markers or image brackets threw `StackOverflowError` (a 500 for the post page); on 0.32.0 it renders. `MarkdownTest` passes unchanged and has two new tests (the nesting, and a `data:` image through a reference definition).

### §12 Roboto Slab 2.002, web font (static files, added in phase 5 part 3, a87f81d)

- **What it is:** the Roboto Slab typeface by Christian Robertson, the font every page had loaded from Google Fonts (`https://fonts.googleapis.com/css2?family=Roboto+Slab:wght@200;300;400;600`) until phase 5. Apache License 2.0 ("Copyright 2018 The Roboto Slab Project Authors"); Google Fonts' own metadata (`google/fonts`, `apache/robotoslab/METADATA.pb`) says `license: "APACHE2"` and names the same repository as the source.
- **Source:** the official repository `https://github.com/googlefonts/robotoslab`, `fonts/webfonts/RobotoSlab-Regular.woff2` (65,864 bytes, SHA-256 `32a53f81…e9ef5b`) and `RobotoSlab-SemiBold.woff2` (69,048 bytes, `4dd0670c…53ec507a0`), last changed in commit 1be6141 (2023-10-12); `LICENSE.txt` of the same repository. The fonts' name table says "Version 2.002; ttfautohint (v1.8.4)".
- **What is shipped:** `src/main/webapp/fonts/roboto-slab/` with `roboto-slab-400.woff2` (33,068 bytes) and `roboto-slab-600.woff2` (34,668 bytes), `LICENSE.txt` and `NOTICE.txt` (origin and the change, as the licence's §4(b) asks of modified files). Only the two weights the stylesheets use (the Google request also asked for 200 and 300, which no rule used). Declared by two `@font-face` rules at the top of `css/main.css` with `font-display: swap` and the fallback stack `Rockwell, 'DejaVu Serif', Georgia, serif`. Tomcat's default `web.xml` serves `.woff2` as `font/woff2`.
- **The change:** each file was subset to the Latin and Cyrillic ranges that Google Fonts uses for its `latin` and `cyrillic` subsets (U+0000-00FF, U+0131, U+0152-0153, U+02BB-02BC, U+02C6, U+02DA, U+02DC, U+0304, U+0308, U+0329, U+2000-206F, U+20AC, U+2122, U+2191, U+2193, U+2212, U+2215, U+FEFF, U+FFFD, U+0301, U+0400-045F, U+0490-0491, U+04B0-04B1, U+2116): 343 code points instead of 901, glyph outlines and every OpenType layout feature kept. Command, run in `python:3.13.18-slim` with fontTools 4.69.1 and Brotli 1.2.1 from PyPI: `python -m fontTools.subset RobotoSlab-<Weight>.woff2 --unicodes="<the ranges>" --layout-features='*' --flavor=woff2 --output-file=roboto-slab-<weight>.woff2`. To update, repeat it on the new upstream files and update `NOTICE.txt`.
- **Why not unchanged upstream files:** they cover Greek and Vietnamese too and are twice the size (66 and 69 KB); one subset per weight with both languages needs no `unicode-range` split. A variable font (`RobotoSlab[wght].woff2`, 118 KB) would cover every weight but costs more than the two that are used.
- **Vulnerabilities:** not applicable (no code); browsers sanitise web fonts (OTS in Chromium and Firefox).
- **Verdict:** keep. No page makes a third-party request any more (**observed** in the network log of the phase 5 part 3 browser run); `ViewStructureTest` fails on a Google Fonts or other remote reference in a view or stylesheet. The WAR holds 79,763 more bytes uncompressed (the two fonts and the two text files).

## 3. Plugins and build configuration

### P1 `org.apache.tomcat.maven:tomcat7-maven-plugin` 2.2 (`pom.xml:81-92`)

- **Age and status** (**Ext**):
  - Released 2013-11-11 [S9]; the Central upload is dated 2013-11-07.
  - It is still the latest release 13 years later. The project page lists 2.2 as the newest version, and the trunk has never been released.
  - No `tomcat8-maven-plugin` exists on Central.
- **`deploy`, `redeploy` and `undeploy`:** these work through the manager's text interface at `http://localhost:8080/manager/text` (`pom.xml:86`).
  - Later Tomcat versions still serve that interface, so the plugin should still be able to deploy to Tomcat 8.5, 9, 10.1 or 11. **Observed (2026-11-16):** `tomcat7:redeploy` works against a Tomcat 9.0.123 manager, with credentials from `~/.m2/settings.xml`. Tomcat 10.1 and 11 were not tried.
  - The manager user needs the `manager-script` role.
- **`run` and `run-war`** start an embedded **Tomcat 7.0.47**: `tomcat7Version` is set at line 76 of the parent `tomcat-maven-plugin-2.2.pom` [S9].
  - Tomcat 7 implements Servlet 3.0, JSP 2.2 and EL 2.2.
  - Its support ended on 2021-03-31 [S10].
  - Its class loader skips any WAR jar that contains `javax.servlet.Servlet` or `javax.el.Expression` [S8]. With today's POM, that means `javaee-api`, `jakarta.servlet-api`, `jakarta.el-api` and `javax.el`.
  - The app declares Servlet 3.1 (`web.xml:2-3`).
  - **Rec:** do not use `tomcat7:run`. This confirms review H2's remark.
- **Credentials:** on develop `pom.xml:89-90` commits `admin`/`admin` (review A7); phase 0 removed them. The plugin source for 2.2 (`AbstractCatalinaMojo.getManager`, lines 178-217 [S9]) shows how they are chosen:
  - Because `<server>tomcatserver</server>` is set (`pom.xml:87`), the plugin asks Maven for that server's credentials.
  - When `settings.xml` has no matching entry, Maven 3.9.16 returns an *empty* `AuthenticationInfo` rather than failing. This was checked in the bytecode of `maven-compat` 3.9.16. There is no `~/.m2/settings.xml` on this machine.
  - The plugin then falls back to `admin` with an empty password.
  - Finally, **any `<username>` in the POM overrides whatever came from `settings.xml`**.
  - **Result:** on develop the `<server>` element has no effect, and the committed `admin`/`admin` is always used.
  - **Fix:**
    - delete `<username>` and `<password>` from the POM;
    - put the credentials in `~/.m2/settings.xml` under `<server><id>tomcatserver</id>`.
- **Vulnerabilities:** OSV has none for the plugin itself. The embedded Tomcat 7.0.47 is an unsupported server with many published Tomcat CVEs; they were not enumerated, because it should only ever run locally, if at all.
- **Licence:** Apache-2.0.
- **Phase 6 part 1: removed** (6e6f33c). **Observed (2026-11-29):** `tomcat7:deploy` and `tomcat7:redeploy` still work against a Tomcat 11.0.29 manager (a scratch Tomcat with a `manager-script` user). It was replaced anyway, because it is unmaintained, its `run` goal is a trap and it falls back to `admin` with an empty password, while Cargo 1.10.30, already in the POM, has a maintained `tomcat11x` remote deployer: `./mvnw package cargo:redeploy@manager` (also `deploy` and `undeploy`), against `tomcat.manager.url` (default `http://localhost:8080/manager/text`). The credentials are still not in the POM: `<server><id>tomcatserver</id>` in `~/.m2/settings.xml`, now with `<configuration><cargo.remote.username>` and `<cargo.remote.password>` (Cargo's `cargo.server.settings`; a server entry without `<configuration>` makes Cargo 1.10.30 fail with a `NullPointerException`). Deploy, redeploy and undeploy under `/blog` were observed to work, and a wrong or missing password fails the build.
- **Verdict:** keep it for `deploy` and `redeploy` only, without credentials in the POM.
  - **Option:** `org.codehaus.cargo:cargo-maven3-plugin` 1.10.30 (2026-10-31) is maintained, if a maintained deployer is wanted. Its Tomcat-manager support was not examined here.
- **Phase 0:** credentials removed, plugin kept for deploy; Cargo 1.10.30 added for local runs (`./mvnw verify cargo:run`, Tomcat 9.0.123, observed).

### P2 Lifecycle plugins left to Maven's defaults

*Phase 0 pinned these (and clean, install, deploy and dependency) in `<pluginManagement>` and set `maven.compiler.release` 8; the wrapper fixes Maven at 3.9.16. The rest of this section describes develop.*

The develop `pom.xml` declares no compiler, resources, surefire or war plugin. The versions used are therefore whatever the running Maven binds for `war` packaging:

| Plugin | Maven 3.8.8 default [S11] | Maven 3.9.0 [S11] | Maven 3.9.16, the only Maven present (checked in `maven-core-3.9.16.jar`) | Latest stable on Central [S1] | Proposed |
|---|---|---|---|---|---|
| maven-resources-plugin | 2.6 | 3.3.0 | 3.4.0 | 3.5.0 (2026-03-02) | 3.5.0 |
| maven-compiler-plugin | 3.1 | 3.10.1 | 3.15.0 | 3.16.0 (2026-08-30) | 3.16.0 |
| maven-surefire-plugin | 2.12.4 | 3.0.0-M8 | 3.5.4 | 3.6.1 (2026-10-22) | 3.6.1 |
| maven-war-plugin | **2.2** | 3.3.2 | 3.5.1 | 3.5.1 (2025-11-24) | 3.5.1 |
| maven-install-plugin / maven-deploy-plugin | 2.4 / 2.7 | 3.1.0 / 3.0.0 | 3.1.4 / 3.1.4 | n/a | not pinned (not used for a WAR) |

**Why it matters:** the same POM builds differently depending on the Maven version.
- **The local repository** already holds exactly the 3.9.16 set (war 3.5.1, compiler 3.15.0, resources 3.4.0, surefire 3.5.4, plus clean 3.2.0 and site 3.12.1), so the IDE has resolved them.
- **On a Maven 3.8.x or older:**
  - **maven-war-plugin 2.2 fails on JDK 16 or later.** It uses XStream, which reflects into `java.util.Properties` and fails with "Cannot access defaults field of Properties". The usual fix is war 3.3.1 or later [S12].
  - **Surefire 2.12.4 does not run JUnit 5 tests.**
- **The proposed versions** need Maven 3.6.3 or later and Java 8 or later, according to their POMs.

**Compiler settings.** `pom.xml:12-13` sets `maven.compiler.source` and `maven.compiler.target` to 1.8. This was checked with the bundled JDK 25.0.4.1 `javac`:
- `-source 8 -target 8` compiled a call to `java.util.List.of(...)`, a Java 9 API, with only a bootclasspath warning.
- `--release 8` rejected the same call.
- Both print "source/target value 8 is obsolete" on JDK 25.

Today's code uses no post-Java-8 API:
- All 150 classes in `target/classes` are major version 52.
- A grep for common Java 9+ APIs finds nothing.

But nothing enforces that. **Rec:** use `maven.compiler.release` 8.
- That flag requires building on JDK 9 or later.
- If someone must build on JDK 8, put the property in a profile activated by `<jdk>[9,)</jdk>`.

**Resources.** Everything under `src/main/resources` is copied into `WEB-INF/classes`, and `target/classes` already contains `create.sql` and `db.properties`. So the WAR would carry:
- the seed script, which contains a plaintext password (`create.sql:102-103`, review A2);
- the database credentials (`db.properties:3-4`, review A7 and H3).

`WEB-INF` is not web-accessible, but the artifact itself carries both. **Rec:** move `create.sql` out of `src/main/resources` (for example to `src/main/sql`), and update the `mysql < ...` command in `CLAUDE.md` and the volume in `compose.yaml` to match. Phase 0 did not do this.

**Phase 2 did** (30f3756): `create.sql` is now `src/main/sql/create.sql`, which Maven does not package, and `compose.yaml` mounts it from there; `CLAUDE.md` gives the new `mysql` command. The WAR built after phase 2 holds `log4j2.xml`, `db.properties` and the two message bundles in `WEB-INF/classes`, and no `create.sql` (**Observed**). `db.properties` is still packaged, but since phase 2 it holds only local development defaults: the account `blog` / `blog-dev` that `create.sql` creates (561d1c0), instead of `root`/`root`. Every key can be overridden by an environment variable `BLOG_DB_<KEY>` without rebuilding the WAR (7d51f2f).

## 4. Overlaps and the resulting WAR contents

### Resolved dependencies and `WEB-INF/lib` as declared

**Resolved** means m2e's Maven 3.9.16 result. **Packaged** was derived from the scopes; the develop WAR built during phase 0 contained exactly these 14 jars (**Observed**).

| Jar | Size (bytes) | Scope | Brought in by | Needed at runtime? |
|---|---|---|---|---|
| `mysql-connector-java-8.0.16.jar` | 2,293,144 | compile | §2 | Yes |
| `protobuf-java-3.6.1.jar` | 1,421,323 | compile | §2 | No (X DevAPI only) |
| `javaee-api-8.0.1.jar` | 1,987,147 | compile | §3 | No |
| `javax.mail-1.6.2.jar` | 659,031 | compile | §3 | No |
| `activation-1.1.jar` | 62,983 | compile | §3, via `javax.mail` | No |
| `jakarta.servlet.jsp.jstl-1.2.6.jar` | 3,689,362 | compile | §6 | Yes |
| `jakarta.servlet.jsp.jstl-api-1.2.4.jar` | 56,706 | compile | §6 | Yes |
| `jakarta.servlet-api-4.0.2.jar` | 95,067 | compile | §6, via the JSTL API | No; the container wins |
| `jakarta.el-api-3.0.2.jar` | 78,859 | compile | §6, via the JSTL API | No; the container wins |
| `javax.el-3.0.0.jar` | 224,014 | compile | §7 | No |
| `jbcrypt-0.4.jar` | 17,429 | compile | §8 | Yes |
| `commons-lang3-3.3.2.jar` | 412,739 | compile | §9 | Yes (one function) |
| `log4j-api-2.16.0.jar` (develop) | 301,892 | compile | §10 | Yes |
| `log4j-core-2.16.0.jar` (develop) | 1,789,565 | compile | §10 | Yes |
| **Total: 14 jars** | **13,089,261** | | | **7 needed** |

These are on the compile classpath but not packaged:
- `junit-3.8.1` (test);
- `javax.servlet-api-3.1.0` and `javax.servlet.jsp-api-2.3.1` (provided).

### Duplicate classes

Across the packaged jars of develop, **296 class files appear in more than one jar** (the Log4j jars add none):

| Package | Classes | Jars |
|---|---|---|
| `javax.el` | 46 | three: `javaee-api`, `jakarta.el-api`, GlassFish `javax.el` |
| `javax.el` | 3 more | two: `javaee-api`, `jakarta.el-api` |
| `javax.servlet`, `.http`, `.annotation`, `.descriptor` | 85 | `javaee-api` and `jakarta.servlet-api` 4.0.2 |
| `javax.servlet.jsp.jstl.*` | 22 | `javaee-api` and `jakarta.servlet.jsp.jstl-api` 1.2.4 |
| `javax.mail.*` | 140 | `javaee-api` and `javax.mail` 1.6.2 |

On the compile classpath there is also a third Servlet API: the provided `javax.servlet-api` 3.1.0 (79 classes). It comes after `javaee-api`, so the 4.0 classes win.

### Version mediation

**Derived:** Maven had nothing to mediate.
- No artifact is requested at two versions with the same coordinates.
- The duplicates exist because the same API is published under different coordinates, which Maven cannot detect:
  - `javax:javaee-api`, `javax.servlet:javax.servlet-api` and `jakarta.servlet:jakarta.servlet-api` all ship the Servlet API;
  - `org.glassfish:javax.el`, `jakarta.el:jakarta.el-api` and `javaee-api` all ship the EL API.

### What Tomcat 9 does with the duplicates

**Ext:** Tomcat 9.0.x source [S7]; nothing was run.
- **`javax.servlet.*`, `javax.el.*` and `javax.annotation.*`:** the container's classes are used, and the WAR's copies are ignored. This makes the extra Servlet and EL jars harmless on Tomcat 9, but they are still dead weight.
- **`javax.servlet.jsp.jstl.*`:** loaded from the WAR, as Tomcat deliberately excludes it from filtering.
  - Two copies of the same JSTL 1.2 API are present.
  - Which one wins depends on the order in which Tomcat lists `WEB-INF/lib`, and that order is not specified.
  - They are the same specification level, so no failure is expected. *Derived.*
- **`javax.activation`:** *derived*.
  - On Java 8, the JDK's own classes win, because Tomcat checks the JRE first.
  - On Java 11 and later, the JDK no longer has them, so the WAR's copy would load if anything asked. Nothing does.
- **On the Tomcat 7.0.47 of `tomcat7:run`:** four of these jars are not loaded at all (P1).

### WAR after phase 0

**Observed** (`target/blog/WEB-INF/lib` of the phase 0 build): 9 jars, 10,619,484 bytes, and no Servlet or EL API jar.

| Jar | Size (bytes) |
|---|---|
| `mysql-connector-java-8.0.16.jar` (`runtime`) | 2,293,144 |
| `protobuf-java-3.6.1.jar` | 1,421,323 |
| `jakarta.servlet.jsp.jstl-1.2.6.jar` | 3,689,362 |
| `jakarta.servlet.jsp.jstl-api-1.2.7.jar` | 44,343 |
| `jbcrypt-0.4.jar` | 17,429 |
| `commons-lang3-3.21.0.jar` | 749,083 |
| `log4j-api-2.26.1.jar` | 351,428 |
| `log4j-core-2.26.1.jar` | 2,015,459 |
| `log4j-web-2.26.1.jar` | 37,913 |

The driver upgrade of phase 2 would replace the first two rows with `mysql-connector-j-26.10.0.jar` (2,618,793 bytes) and `protobuf-java-4.36.1.jar` (1,795,060). Further reductions are possible:
- excluding protobuf (about 1.4–1.8 MB);
- replacing commons-lang3 with a method of our own (about 0.75 MB).

### WAR after phase 2

**Observed** (`target/blog.war` built from 2b11202): 8,844,514 bytes, with 8 jars totalling 9,523,810 bytes. Phase 2 replaced the first two rows above with the 26.10.0 driver alone and excluded protobuf (de8d0db), so it took the first reduction; commons-lang3 is still there.

| Jar | Size (bytes) |
|---|---|
| `mysql-connector-j-26.10.0.jar` (`runtime`) | 2,618,793 |
| `jakarta.servlet.jsp.jstl-1.2.6.jar` | 3,689,362 |
| `jakarta.servlet.jsp.jstl-api-1.2.7.jar` | 44,343 |
| `jbcrypt-0.4.jar` | 17,429 |
| `commons-lang3-3.21.0.jar` | 749,083 |
| `log4j-api-2.26.1.jar` | 351,428 |
| `log4j-core-2.26.1.jar` | 2,015,459 |
| `log4j-web-2.26.1.jar` | 37,913 |

`WEB-INF/classes` holds `log4j2.xml`, `db.properties`, `Blog-messages_en.properties` and `Blog-messages_ru.properties`, and no `create.sql` (30f3756; see P2).

### WAR after phase 5 part 1

**Observed** (`target/blog.war` built from c08eea2): 9,082,127 bytes, with 9 jars: the eight above and `commonmark-0.21.0.jar` (170,750 bytes, §11).

### WAR after phase 5

**Observed** (`target/blog.war` built from 73269a3): 9,227,033 bytes, the same 9 jars as after phase 5 part 1, plus `fonts/roboto-slab/` (§12).

### WAR after phase 6 part 1

**Observed** (`target/blog.war` built from ec5d507): 9,294,820 bytes, 9 jars totalling 9,769,188 bytes (9,694,560 before), and no Servlet, Pages or EL API jar.

| Jar | Size (bytes) | Before phase 6 |
|---|---|---|
| `mysql-connector-j-26.10.0.jar` (`runtime`) | 2,618,793 | same |
| `jakarta.servlet.jsp.jstl-3.0.1.jar` | 3,711,043 | `jakarta.servlet.jsp.jstl-1.2.6.jar`, 3,689,362 |
| `jakarta.servlet.jsp.jstl-api-3.0.2.jar` | 46,093 | `jakarta.servlet.jsp.jstl-api-1.2.7.jar`, 44,343 |
| `jbcrypt-0.4.jar` | 17,429 | same |
| `commons-lang3-3.21.0.jar` | 749,083 | same |
| `commonmark-0.32.0.jar` | 221,729 | `commonmark-0.21.0.jar`, 170,750 |
| `log4j-api-2.26.1.jar` | 351,428 | same |
| `log4j-core-2.26.1.jar` | 2,015,459 | same |
| `log4j-jakarta-web-2.26.1.jar` | 38,131 | `log4j-web-2.26.1.jar`, 37,913 |

## 5. Claims in `doc/review.md` section H, checked (applied)

This section checked review H1, H2, H4 and A7 against the jars, POMs and external sources, and listed additions and one correction. All were applied to `doc/review.md` during the reconciliation with develop on 2026-11-16:
- **H1:** now includes `javax.mail`/`activation`, the three copies of the `javax.el` API, the finding that Tomcat 9 uses its own EL implementation, and the correction that the fix also needs the JSTL API pinned to 1.2.7 (or exclusions). Phase 0 implemented that fix.
- **H2:** now gives the complete Connector/J CVE list, the protobuf count, the behaviour change at exactly 8.0.17, and the plugin's age and overridden `<server>` setting.
- **H4:** rewritten, since develop added Log4j 2: one `System.out` and no `printStackTrace` remain; phase 0 added tests.
- **A7:** the credential citation now points at the develop lines (`pom.xml:89-90`) and records that phase 0 removed them.

## 6. Proposed `pom.xml` sections (conservative path)

### Missing dependencies

These are observations only:
- **Logging.** Main had no logging library. Develop added Log4j 2 (§10), so none is missing; the plan keeps Log4j 2 rather than adding SLF4J.
- **Test framework.** Develop declares only the unused `junit` 3.8.1; see §1. Phase 0 replaced it with JUnit Jupiter 5.14.4.
- **Connection pool.** The application uses its own pool (`mapper/impl/ConnectionPoolImpl.java`, review C1/C2). **Owner decision (2026-11-16, `doc/plan.md` §2):** the hand-written pool is kept and improved in place, so no pooling library is added. **Phase 2 did so** (503a917..d30d998): validation with `Connection.isValid` on borrow, discarding of broken connections, a bounded wait, a maximum lifetime and a final `closeAll`, with no new dependency. For reference only:
  - on Java 8 the cheapest replacement would be a Tomcat JNDI DataSource, which adds no dependency to the WAR;
  - HikariCP's last Java 8 artifact is 4.0.3 (2021), which its README marks as deprecated. Current HikariCP (7.1.0) needs Java 11 [S14].

### The proposal

This is the conservative path: stay on the `javax` namespace and keep Java 8+ compatibility. It was written against develop's POM. **Phase 0 applied it in commit 3f4978e, with these differences:**
- the driver stays `mysql:mysql-connector-java` 8.0.16 (in `runtime` scope) until review D2 is fixed in phase 2, as (e) below requires. **Phase 2 then applied (e)** (de8d0db, after the D2 fix in 5d2ee8b), with an `<exclusion>` of `protobuf-java` added;
- commons-lang3 is 3.21.0, not 3.22.0 (§9);
- Log4j 2.26.1 (`log4j-api`; `log4j-core` and `log4j-web` in `runtime` scope) is added, as §10 recommends;
- clean, install, deploy and dependency plugins are pinned too, and Cargo is added for local runs;
- versions shared by several artifacts are properties (`log4j.version`, `junit.version`, `tomcat.version`).

```xml
  <properties>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <!-- (a) compile for Java 8 and check calls against the Java 8 API; needs a JDK 9+ to build -->
    <maven.compiler.release>8</maven.compiler.release>
  </properties>

  <dependencyManagement>
    <dependencies>
      <!-- (b) JSTL 1.2.6 pulls jstl-api 1.2.4, whose POM leaks Servlet 4.0 and EL APIs
               into compile scope; 1.2.7 has the same classes and declares them provided -->
      <dependency>
        <groupId>jakarta.servlet.jsp.jstl</groupId>
        <artifactId>jakarta.servlet.jsp.jstl-api</artifactId>
        <version>1.2.7</version>
      </dependency>
    </dependencies>
  </dependencyManagement>

  <dependencies>
    <!-- Provided by the container; never packaged -->
    <dependency>
      <groupId>javax.servlet</groupId>
      <artifactId>javax.servlet-api</artifactId>
      <version>3.1.0</version>   <!-- (c) matches web.xml 3.1; 4.0.1 only together with web.xml 4.0 -->
      <scope>provided</scope>
    </dependency>
    <dependency>
      <groupId>javax.servlet.jsp</groupId>
      <artifactId>javax.servlet.jsp-api</artifactId>
      <version>2.3.1</version>   <!-- (d) IDE support only; safe to delete -->
      <scope>provided</scope>
    </dependency>

    <!-- Packaged into WEB-INF/lib -->
    <dependency>
      <groupId>org.glassfish.web</groupId>
      <artifactId>jakarta.servlet.jsp.jstl</artifactId>
      <version>1.2.6</version>   <!-- last javax-namespace JSTL implementation -->
    </dependency>
    <dependency>
      <groupId>com.mysql</groupId>
      <artifactId>mysql-connector-j</artifactId>
      <version>26.10.0</version> <!-- (e) relocated coordinates; only after fixing review D2 -->
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>org.mindrot</groupId>
      <artifactId>jbcrypt</artifactId>
      <version>0.4</version>
    </dependency>
    <dependency>
      <groupId>org.apache.commons</groupId>
      <artifactId>commons-lang3</artifactId>
      <version>3.22.0</version>  <!-- (f) -->
    </dependency>

    <!-- Tests -->
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
      <version>5.14.4</version>  <!-- (g) last JUnit line that runs on Java 8 -->
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <finalName>blog</finalName>
    <pluginManagement>
      <!-- (h) pin the plugins the war lifecycle binds implicitly -->
      <plugins>
        <plugin>
          <groupId>org.apache.maven.plugins</groupId>
          <artifactId>maven-resources-plugin</artifactId>
          <version>3.5.0</version>
        </plugin>
        <plugin>
          <groupId>org.apache.maven.plugins</groupId>
          <artifactId>maven-compiler-plugin</artifactId>
          <version>3.16.0</version>
        </plugin>
        <plugin>
          <groupId>org.apache.maven.plugins</groupId>
          <artifactId>maven-surefire-plugin</artifactId>
          <version>3.6.1</version>
        </plugin>
        <plugin>
          <groupId>org.apache.maven.plugins</groupId>
          <artifactId>maven-war-plugin</artifactId>
          <version>3.5.1</version>
        </plugin>
      </plugins>
    </pluginManagement>
    <plugins>
      <plugin>
        <groupId>org.apache.tomcat.maven</groupId>
        <artifactId>tomcat7-maven-plugin</artifactId>
        <version>2.2</version>
        <configuration>
          <url>http://localhost:8080/manager/text</url>
          <!-- (i) credentials come from <server><id>tomcatserver</id> in ~/.m2/settings.xml;
                   a <username> here would override them -->
          <server>tomcatserver</server>
          <path>/blog</path>
        </configuration>
      </plugin>
    </plugins>
  </build>
```

### Changes and why

- **Removed `javax:javaee-api`** (§3). It is redundant with the Servlet API, it put Servlet 4.0 first on the compile classpath, and it packaged 2.7 MB including JavaMail.
- **Removed `org.glassfish:javax.el`** (§7). It is unused, never picked up by Tomcat, and in range of CVE-2021-28170.
- **(a) `release` 8 instead of `source`/`target`.** It enforces the Java 8 API, which `source`/`target` does not (P2).
- **(b) JSTL API pinned to 1.2.7.** This stops `jakarta.servlet-api` 4.0.2 and `jakarta.el-api` 3.0.2 from being packaged.
  - An equivalent fix is `<exclusions>` for those two on the JSTL dependency.
- **(c), (d) Container APIs unchanged.** `doc/stack.md` decides the container level.
- **(e) Connector/J 26.10.0 in `runtime` scope** (§2).
  - It removes five CVEs in range from the driver and five from protobuf.
  - It needs MySQL 8.4 or later on the server side.
  - Fix review D2 first: from 8.0.17 on, NULLs arrive as `null`.
  - Re-test `TIMESTAMP` columns, because of the 8.0.23 time-zone change.
  - **Phase 2 did all of this** (5d2ee8b, de8d0db), with MySQL 8.4.13 from `compose.yaml`; the time-zone behaviour of the `DATETIME` columns was checked (§2).
- **(f) commons-lang3 3.22.0.** It is past the CVE-2025-48924 fix and still runs on Java 8.
- **(g) JUnit 3.8.1 replaced by JUnit Jupiter 5.14.4.** Alternatively, drop it until there are tests.
- **(h) Plugins pinned.** The build no longer depends on the Maven version, and war 2.2 cannot fail on a new JDK.
- **(i) Plugin credentials out of the POM.** This closes the `pom.xml:89-90` part of review A7.
- **Not changed:** `jbcrypt` 0.4 (§8), and the absence of a connection-pool library (see "Missing dependencies" above).
- **Log4j (develop's addition, not in the block above):** `log4j-api` 2.26.1, `log4j-core` 2.26.1 in `runtime` scope and `log4j-web` 2.26.1 in `runtime` scope (§10).

### Jakarta-namespace variant

**Applied in phase 6 part 1** (7e5d423, for Tomcat 11), with these differences: Servlet 6.1.0 and Pages 4.0.0; the JSTL API 3.0.2 with the exclusions described below; `release` 17; JUnit 6.1.3 and commonmark 0.32.0 as well; the taglib URIs moved to `jakarta.tags.*` (0582336) although the old ones still work; `tomcat7-maven-plugin` replaced by Cargo's remote deployer (6e6f33c). The current set is under "Phase 6 part 1" in section 1. The text below is the variant as written in phase 0.

This variant is for Tomcat 10.1 or 11. It needs Java 11 or 17 respectively; `doc/stack.md` covers that. It differs in these places only:
- **Servlet API:** `jakarta.servlet:jakarta.servlet-api` 6.0.0 for Tomcat 10.1, or 6.1.0 for Tomcat 11, provided.
- **JSP API:** `jakarta.servlet.jsp:jakarta.servlet.jsp-api` 3.1.1 or 4.0.0, provided and optional.
- **JSTL:** `org.glassfish.web:jakarta.servlet.jsp.jstl` 3.0.1, plus an **explicit** `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api` 3.0.2.
  - The explicit API is needed because the 3.0.1 implementation declares the API as `provided`.
  - The API dependency needs `<exclusions>` for `jakarta.servlet-api` and `jakarta.el-api`. Its 3.0.2 POM again declares Servlet 6.0 and EL 5.0 without a scope (verified in both POMs).
  - Drop the 1.2.7 pin.
- **Compiler:** `maven.compiler.release` 11 or 17.
- **Logging:** `log4j-web` becomes `log4j-jakarta-web` (same version).
- **Code changes:**
  - change `javax.servlet` to `jakarta.servlet` in the 19 files (21 since phase 2, with 66 import lines);
  - the unused import of the JSTL jar's shaded Xalan class (develop's `PostServiceImpl.java:12`, review H6) had to go, since the 3.0.1 implementation was not checked for that package; phase 1 removed it (52b1bc8);
  - update the `web.xml` and `blog.tld` schema namespaces.
- **Unchanged:**
  - The taglib URIs in `base.jspf:1-3`. The 3.0.1 jar still registers `http://java.sun.com/jsp/jstl/core`, `/fmt` and `/functions` alongside `jakarta.tags.*` (checked in its TLDs).
  - Connector/J, jbcrypt, commons-lang3, JUnit and the plugins.

## 7. Sources, and what could not be verified

### Sources

All were checked on 2026-11-16.
- **[S1] Maven Central.**
  - Version lists come from `https://repo1.maven.org/maven2/<group path>/<artifact>/maven-metadata.xml`.
  - Dates come from the directory listings at `https://repo1.maven.org/maven2/<group path>/<artifact>/`. These are upload timestamps; vendor GA dates are given where known.
  - POMs were read at the same paths.
- **[S2] OSV:** `https://api.osv.dev/v1/query` (Maven ecosystem, exact versions), with advisory pages at `https://osv.dev/vulnerability/<id>`.
- **[S3] NVD:**
  - `https://services.nvd.nist.gov/rest/json/cves/2.0?keywordSearch=Connector%2FJ&keywordExactMatch` (35 results);
  - `...?cveId=<id>`;
  - pages at `https://nvd.nist.gov/vuln/detail/<id>`.
- **[S4] MySQL Connector/J release notes:** `https://dev.mysql.com/doc/relnotes/connector-j/en/`, specifically `news-8-0-16.html`, `news-8-0-17.html`, `news-8-0-23.html`, `news-9-7-0.html`, `news-26-7-0.html` and `news-26-10-0.html`.
- **[S5] Connector/J version requirements:** `https://dev.mysql.com/doc/connector-j/en/connector-j-versions.html`.
- **[S6] Relocation POM:** `https://repo1.maven.org/maven2/mysql/mysql-connector-java/8.0.33/mysql-connector-java-8.0.33.pom`.
- **[S7] Tomcat 9.0.x branch source** (branch head, not a tagged release), under `https://github.com/apache/tomcat/blob/9.0.x/java/`:
  - `org/apache/catalina/loader/WebappClassLoaderBase.java`, `filter()` at lines 2584-2653;
  - `javax/el/ExpressionFactory.java`, `discoverClassName` at 303-331;
  - `org/apache/jasper/runtime/JspApplicationContextImpl.java:45`.
- **[S8] Tomcat 7.0.x source:** `https://github.com/apache/tomcat/blob/7.0.x/java/org/apache/catalina/loader/WebappClassLoaderBase.java`, with `triggers` at lines 231-232 and `validateJarFile` at 3899.
- **[S9] Tomcat Maven plugin:**
  - `https://repo1.maven.org/maven2/org/apache/tomcat/maven/tomcat-maven-plugin/2.2/tomcat-maven-plugin-2.2.pom`;
  - `https://github.com/apache/tomcat-maven-plugin/blob/tomcat-maven-plugin-2.2/tomcat7-maven-plugin/src/main/java/org/apache/tomcat/maven/plugin/tomcat7/AbstractCatalinaMojo.java`;
  - `https://tomcat.apache.org/maven-plugin.html`.
- **[S10] Tomcat 7 end of life:** `https://tomcat.apache.org/tomcat-70-eol.html`.
- **[S11] Maven default lifecycle bindings:**
  - `https://github.com/apache/maven/blob/maven-3.8.8/maven-core/src/main/resources/META-INF/plexus/default-bindings.xml` and the same file at tag `maven-3.9.0`;
  - the 3.9.16 values were read from `maven-core-3.9.16.jar` inside the VS Code extension (`org.eclipse.m2e.maven.runtime_3.9.1601`).
- **[S12] maven-war-plugin 2.2 on JDK 16+:** `https://issues.apache.org/jira/browse/NETBEANS-5892` and `https://mastertheboss.com/jboss-frameworks/jboss-maven/solving-unable-to-load-the-mojo-war-in-the-plugin/`. These are secondary sources; the failure was not reproduced.
- **[S13] JUnit 6.0.0 release notes:** `https://docs.junit.org/6.0.0/release-notes/` ("Minimum required Java version is now 17").
- **[S14] HikariCP README:** `https://github.com/brettwooldridge/HikariCP`.
- **[S15] CVE-2021-2471 analyses:** `https://pyn3rd.github.io/2021/10/22/mysql-jdbc-xxe/` and `https://bugzilla.redhat.com/show_bug.cgi?id=2020583`.
- **[S16] GitHub repository metadata:** `https://api.github.com/repos/djmdjm/jBCrypt`, `https://api.github.com/repos/patrickfav/bcrypt` and `https://api.github.com/repos/apache/tomcat-maven-plugin`.
- **[S17] Apache Log4j** (develop reconciliation): the security page `https://logging.apache.org/security.html`, the Jakarta EE integration page `https://logging.apache.org/log4j/2.x/jakarta.html`, and the Maven Central metadata and POMs for `org.apache.logging.log4j:log4j-core`, `log4j-api` and `log4j-web`.

- **[S18] Roboto Slab** (phase 5 part 3, 2026-11-25): `https://github.com/googlefonts/robotoslab` (files read through `https://raw.githubusercontent.com/googlefonts/robotoslab/main/...` and `https://api.github.com/repos/googlefonts/robotoslab/...`), and `https://github.com/google/fonts/tree/main/apache/robotoslab` (`METADATA.pb`, `LICENSE.txt`); fontTools and Brotli from `https://pypi.org/`.

### Not verified

- **The build.** This audit built nothing; there is no Maven CLI on this machine. The phase 0 work then built the develop WAR and its own through the Maven wrapper (Maven 3.9.16), and both `WEB-INF/lib` listings match section 4 (**Observed**); so does the WAR built after phase 2. `./mvnw dependency:tree` is available for further checks.
- **Running on a server.**
  - Tomcat's behaviour with the duplicate jars is read from the 9.0.x branch source, not observed; the phase 0 WAR no longer has them. Tomcat 8.5, 10.1 and 11 were not checked.
  - `tomcat7:redeploy` was observed to work against Tomcat 9.0.123; newer Tomcat lines were not tried.
  - The phase 2 WAR was run on Tomcat 9.0.123 (JDK 25.0.4.1) against MySQL 8.4.13 from `compose.yaml`, including undeploy and redeploy (**Observed**, §2). No other combination was run.
- **Connector/J exposure.** Oracle publishes no technical details for its Connector/J CVEs. Exposure was judged from the CVSS vectors and from how the app uses JDBC.
  - Only CVE-2021-2471 has public third-party analysis.
  - The NVD keyword search finds only CVEs whose text mentions "Connector/J".
  - OSV is incomplete for Oracle CPU advisories.
- **Connector/J upgrade behaviour.**
  - Connector/J 26.10 against a MySQL 8.0 server is outside Oracle's stated support, and was not tested. The 8.0.16 driver was observed to work against MySQL 8.4.13 in phase 0, and 26.10.0 in phase 2. Neither was tried against MySQL 9.7, a 26.x Innovation release or MariaDB.
  - The default of `connectionTimeZone` in 8.0.23 and later is not stated on the pages read. It no longer matters here: since phase 2 the URL sets it (§2).
  - That 8.0.17 and later return `null` for SQL NULL rests on the release note plus the change in bytecode path; `Row.getValue` was not executed. Since 5d2ee8b the code accepts either a `null` or a value for the nullable `u_ui_id`, and a user with a NULL `u_ui_id` was observed to render on 26.10.0, but that does not show which of the two the driver returned.
- **Exclusions.** Excluding `protobuf-java` from the driver is now verified: `jdeps` on the 26.10.0 jar, and a phase 2 run without it (§2). The alternative `<exclusions>` fix for the JSTL API was not tested.
- **Shaded BCEL.** The version of the BCEL shaded into JSTL 1.2.6 was not identified.
- **Maven 4.** Its default bindings were not checked. 4.0 is still at release-candidate stage on Central.
- **Licences** are taken from the artifacts' POMs; there was no legal review. The font's licence is the repository's `LICENSE.txt` and Google Fonts' metadata.
- **commons-lang3 3.21.0 and 3.22.0** were not disassembled. `abbreviate(String, int)` was confirmed in 3.20.0.
- **Log4j 2.26.1:** only the `log4j-api` jar's class-file version was checked; that 2.26.1 works with this configuration rests on the phase 0 run.
