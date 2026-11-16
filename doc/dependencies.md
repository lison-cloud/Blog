*Produced on 2026-11-16 by a Claude Code agent, by reading the project and checking external sources. Nothing was built, deployed or run.*

# Dependency and build-plugin audit: Blog (`by.bsuir:blog`)

This document goes through every artifact declared in `pom.xml`, plus the build plugins. For each one it covers what the artifact is, what the code uses from it, scope, transitive dependencies, upgrade target, known vulnerabilities and licence. The platform as a whole (Java, Servlet and JSP levels; Tomcat, JDK and MySQL versions; migration paths) is covered in `doc/stack.md` and is not repeated here. Findings in `doc/review.md` are cited by their ids, for example "review H1".

**Path conventions.** These follow `doc/review.md`:
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `webapp/` means `src/main/webapp/`.
- `db.properties` and `create.sql` are in `src/main/resources/`.

**How each statement was established.**
- **Verified in the project:** a plain statement with a `path:line` citation. Counts come from `grep` over `src/`.
- **Ext:** checked against an external source on 2026-11-16. The sources are numbered [S1]–[S16] in section 7.
- **Derived:** worked out from scope rules, POMs or source code, but not observed in a build or a running server.
- **Rec:** a recommendation.

**How the dependency tree was established.** There is no Maven or Java on `PATH`, and nothing was built. Instead, three sources were used:
1. **The real resolution.** The VS Code Java extension embeds Maven 3.9.16 (m2e), and it had resolved this project's dependencies. It saved the result on 2026-11-16 at 11:54 in `~/.config/Code/User/workspaceStorage/<id>/redhat.java/jdt_ws/.metadata/.plugins/org.eclipse.m2e.jdt/blog.container`. That file is a serialized Java object. It was decoded with a small read-only parser, which gave the resolved artifacts with their scopes, in classpath order.
2. **The POMs.** The POMs in `~/.m2/repository` were read by hand. They agree with the m2e result.
3. **The jars.** The jars in `~/.m2` were inspected with Python `zipfile` and with `javap`/`jar` from the JDK 25.0.4.1 bundled in the extension.

**What was downloaded.** A few jars were downloaded from Maven Central into a scratch directory for `javap` inspection only, and nothing from them was run:
- Connector/J 8.0.17 and 26.10.0;
- protobuf-java 4.36.1;
- the JSTL API 1.2.7 and the JSTL implementation 3.0.1;
- junit-jupiter-api 5.14.4.

`target/` contains only IDE-compiled classes; there is no WAR and no `WEB-INF/lib`. The WAR contents in section 4 are therefore **derived**.

## 1. Summary

| # | Artifact (declared) | Version | Scope | Used? | Verdict |
|---|---|---|---|---|---|
| 1 | `junit:junit` | 3.8.1 (2005) | test | No. There is no `src/test`. | **Replace** with `org.junit.jupiter:junit-jupiter` 5.14.4 (test) when tests are written, or remove now. |
| 2 | `mysql:mysql-connector-java` | 8.0.16 (2019) | compile | Yes, at runtime only. Loaded by name; no Java import. | **Replace** with `com.mysql:mysql-connector-j` 26.10.0, scope `runtime`, after fixing review D2. |
| 3 | `javax:javaee-api` | 8.0.1 | compile (default) | Only its Servlet part, which #4 also provides. | **Remove.** |
| 4 | `javax.servlet:javax.servlet-api` | 3.1.0 | provided | Yes: 17 files. | **Keep.** Move to 4.0.1 only together with `web.xml` 4.0; see `doc/stack.md`. |
| 5 | `javax.servlet.jsp:javax.servlet.jsp-api` | 2.3.1 | provided | No: 0 Java references. | **Keep** as provided (IDE support only), or remove. |
| 6 | `org.glassfish.web:jakarta.servlet.jsp.jstl` | 1.2.6 | compile | Yes: `c:`, `fmt:` and `fn:` in every page. | **Keep**, and **pin** its API `jakarta.servlet.jsp.jstl-api` to 1.2.7. |
| 7 | `org.glassfish:javax.el` | 3.0.0 | compile | No. | **Remove.** |
| 8 | `org.mindrot:jbcrypt` | 0.4 | compile | Yes: one class. | **Keep.** |
| 9 | `org.apache.commons:commons-lang3` | 3.3.2 (2014) | compile | Yes: one EL function, called from one JSP. | **Upgrade** to 3.22.0, or replace it with a small method of our own. |
| P1 | `org.apache.tomcat.maven:tomcat7-maven-plugin` | 2.2 (2013) | build plugin | `deploy` and `redeploy` (per `CLAUDE.md`). | **Keep for deploy only.** Take the credentials out of the POM, and never use `tomcat7:run`. |
| P2 | Lifecycle plugins (compiler, resources, surefire, war) | not declared | build | Bound implicitly. | **Pin** compiler 3.16.0, resources 3.5.0, surefire 3.6.1 and war 3.5.1, and use `maven.compiler.release` 8. |

**Transitive artifacts that end up in `WEB-INF/lib` today** (section 4):

| Transitive artifact | Brought in by | Needed? |
|---|---|---|
| `protobuf-java` 3.6.1 | #2 | Only by the MySQL X DevAPI, which the app does not use. |
| `javax.mail` 1.6.2 and `activation` 1.1 | #3 | No. |
| `jakarta.servlet.jsp.jstl-api` 1.2.4 | #6 | Yes. |
| `jakarta.servlet-api` 4.0.2 and `jakarta.el-api` 3.0.2 | #6, via the JSTL API POM | No; these two leak in. |

**Vulnerabilities in what is shipped today.** Twelve CVEs affect the versions shipped today. None is reachable through the way the application uses the libraries. The only upgrade with real security value is the MySQL driver (#2), for defence in depth. Details are in each artifact's section.

| Where | CVEs in range | Exposed? |
|---|---|---|
| Connector/J 8.0.16 | 5, one of them High | Low exposure (see §2). |
| protobuf-java 3.6.1 | 5 | Not reachable. |
| `org.glassfish:javax.el` 3.0.0 | 1 | Not used by Tomcat. |
| commons-lang3 3.3.2 | 1 | Different method. |
| Xalan and BCEL shaded inside JSTL 1.2.6 | 2 | Not reachable. |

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

### §2 `mysql:mysql-connector-java` 8.0.16, compile (`pom.xml:23-27`)

- **What it is:** MySQL Connector/J, the JDBC driver.
  - GA on 2019-04-25 (**Ext**, [S4]); the Central upload is dated 2019-03-20.
  - At release it was "suitable for use with MySQL Server versions 8.0, 5.7, and 5.6" [S4].
- **Use:** at runtime only. No Java file imports `com.mysql`.
  - The driver class is named in `db.properties:1` (`com.mysql.cj.jdbc.Driver`).
  - It is loaded with `Class.forName` (`mapper/impl/ConnectionPoolImpl.java:97`) and connected through `DriverManager` (`:98`).
  - The URL is `jdbc:mysql://localhost/blog` (`db.properties:2`). It is the classic protocol, not the X DevAPI.
  - JDBC features used:
    - `getObject(column, Class)` (`mapper/impl/QueryExecutorImpl.java:80`);
    - `setObject`;
    - `setAutoCommit`.
  - Features not used anywhere in `src/` (grep finds none): `SQLXML`/`getSource`, `LOAD DATA LOCAL`, `mysqlx`, BLOB/CLOB.
- **Scope:** `compile` works, but `runtime` is more accurate. Nothing compiles against the driver, and `runtime` still packages it into `WEB-INF/lib`.
  - The alternative is a Tomcat JNDI DataSource. The jar then goes into Tomcat's `lib/`, and the dependency becomes `provided` or is dropped. That is the stack decision covered in `doc/stack.md`.
- **Transitive dependencies:** `com.google.protobuf:protobuf-java:3.6.1`, compile scope, from the driver's POM, so it is packaged.
  - Inside the driver, protobuf is referenced only by the X DevAPI packages: 385 classes in `com.mysql.cj.x`, `com.mysql.cj.protocol.x` and `com.mysql.cj.xdevapi`.
  - No class in `com.mysql.cj.jdbc` references protobuf or the X protocol (checked in the jar). It is dead weight for this app.
- **Relocation** (**Ext**):
  - From 8.0.31 on, `mysql:mysql-connector-java` is only a relocation POM pointing to `com.mysql:mysql-connector-j` [S6].
  - The last version under the old coordinates is 8.0.33.
  - New releases: 8.1.0 to 8.4.0 (2024-04-30), 9.0.0 to 9.7.0 (2026-04-22), 26.7.0 (2026-07-29) and **26.10.0 (2026-10-21, latest)** [S1, S4].
- **About 26.10:**
  - It supports JRE 8 or later and implements JDBC 4.2 [S5]. The 26.10.0 jar is Java 8 bytecode (checked).
  - It "supports MySQL 8.4 and higher" [S5].
  - 9.7.0 was the last release documented for "MySQL Server version 8.0 and later" [S4].
- **Upgrade target:** `com.mysql:mysql-connector-j:26.10.0`, if the server is MySQL 8.4 or later.
  - If the server must stay on 8.0, there is no clean choice. 9.7.0 is in the affected range of four July 2026 CVEs (see the vulnerabilities list below). Upgrading the server is the better path; see `doc/stack.md`.
  - 26.10.0 pulls `protobuf-java` 4.36.1 (Java 8 bytecode, no OSV advisories) and an optional OCI SDK, which is not packaged.
- **Breaking changes relevant to this code:**
  - **8.0.17 fixed the NULL-to-0 behaviour that review D2 relies on** (**Ext** [S4], confirmed in bytecode).
    - The release note reads: "`ResultSetImpl.getObject()`, when autoboxing a value of a primitive type retrieved from a column, returned a non-null object when the retrieved value was null (Bug #29446100)".
    - In 8.0.16, `getObject(int, Long.class)` returns `Long.valueOf(getLong(i))`.
    - In 8.0.17 and 26.10.0, the same branch returns `thisRow.getValue(i, longValueFactory)`.
    - So any upgrade past 8.0.16 makes nullable columns read as `null`. Setters that take primitive fields (`entities/UserEntity.java:13`) then throw an NPE. That is review D2's latent defect, which becomes live. The order the review asks for still holds: fix D2 first.
  - **8.0.23 changed time-zone handling** (**Ext** [S4], `news-8-0-23`).
    - It added `connectionTimeZone`, `preserveInstants` and `forceConnectionTimeZoneToSession`, and `serverTimezone` became an alias.
    - Before 8.0.23, a server time zone the driver did not recognise stopped the connection from being established.
    - `db.properties:2` sets none of these (review H3), so timestamp columns should be re-checked after the upgrade.
  - **Unchanged:** the driver class name `com.mysql.cj.jdbc.Driver` (it is present in the 26.10.0 jar) and the URL syntax.
- **Vulnerabilities** in the declared version (**Ext**, NVD [S3] and OSV [S2]). Oracle publishes CVSS vectors but no technical details for Connector/J CVEs.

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
  - 17 files import `javax.servlet` or `javax.servlet.http`, in 43 import lines (§4).
  - Nothing imports any other Java EE package; grep for `javax.persistence`, `.el`, `.faces`, `.ws`, `.mail`, `.inject`, `.annotation`, `.validation`, `.json` and others finds none.
  - The compiled classes in `target/classes` reference 11 `javax.servlet` types, all of which exist in Servlet 3.1.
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
- **Verdict:** remove.

### §4 `javax.servlet:javax.servlet-api` 3.1.0, provided (`pom.xml:33-38`)

- **What it is:** the Servlet 3.1 API, published 2013-04-25.
- **Use:** the main compile-time API of the project.
  - 17 files, all in `action/`, `controller/` and `filter/`.
  - Examples: `controller/Controller.java:17` (`extends HttpServlet`), `filter/LocaleFilter.java:17` (`implements Filter`) and `action/Action.java:7` (the `execute(HttpServletRequest, HttpServletResponse)` signature).
  - Today it is shadowed on the compile classpath by §3 (and by the Servlet 4.0 jar that §6 pulls in).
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
- **Verdict:** keep 1.2.6, and pin `jakarta.servlet.jsp.jstl-api` to 1.2.7 in `<dependencyManagement>`.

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
- **Verdict:** remove.

### §8 `org.mindrot:jbcrypt` 0.4, compile (`pom.xml:55-59`)

- **What it is:** Damien Miller's bcrypt for Java. The Central upload is dated 2017-02-13.
- **Use:** one class.
  - The import is at `service/util/impl/AuthenticationUtilImpl.java:6`.
  - `BCrypt.checkpw` is called at `:27`, and `BCrypt.gensalt(10, SecureRandom.getInstanceStrong())` at `:32`.
  - The callers are `service/impl/UserServiceImpl.java:71,83,211`.
  - The broken hashing logic is review A2. It is not a library problem.
- **Scope:** `compile` is correct; the jar is packaged (17 KB).
- **Transitive dependencies:** none.
- **Latest:** 0.4 is the latest release.
  - The upstream repository's last commit is from 2013-05-10, and its last push from 2017 [S16]. It is unmaintained but small and stable.
- **Behaviour worth knowing** (checked in bytecode): `hashpw` and `checkpw` accept only the `$2$` and `$2a$` prefixes.
  - Anything else throws `IllegalArgumentException("Invalid salt revision")`. That includes `$2b$` and `$2y$` hashes, which many other tools produce.
  - So when review A2's fix seeds real hashes into `create.sql`, they must be `$2a$` hashes.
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

## 3. Plugins and build configuration

### P1 `org.apache.tomcat.maven:tomcat7-maven-plugin` 2.2 (`pom.xml:71-82`)

- **Age and status** (**Ext**):
  - Released 2013-11-11 [S9]; the Central upload is dated 2013-11-07.
  - It is still the latest release 13 years later. The project page lists 2.2 as the newest version, and the trunk has never been released.
  - No `tomcat8-maven-plugin` exists on Central.
- **`deploy`, `redeploy` and `undeploy`:** these work through the manager's text interface at `http://localhost:8080/manager/text` (`pom.xml:76`).
  - Later Tomcat versions still serve that interface, so the plugin should still be able to deploy to Tomcat 8.5, 9, 10.1 or 11. *Derived; not tested.*
  - The manager user needs the `manager-script` role. That is Tomcat's documented role name; it was not re-checked here.
- **`run` and `run-war`** start an embedded **Tomcat 7.0.47**: `tomcat7Version` is set at line 76 of the parent `tomcat-maven-plugin-2.2.pom` [S9].
  - Tomcat 7 implements Servlet 3.0, JSP 2.2 and EL 2.2.
  - Its support ended on 2021-03-31 [S10].
  - Its class loader skips any WAR jar that contains `javax.servlet.Servlet` or `javax.el.Expression` [S8]. With today's POM, that means `javaee-api`, `jakarta.servlet-api`, `jakarta.el-api` and `javax.el`.
  - The app declares Servlet 3.1 (`web.xml:2-3`).
  - **Rec:** do not use `tomcat7:run`. This confirms review H2's remark.
- **Credentials:** `pom.xml:79-80` commits `admin`/`admin` (review A7). The plugin source for 2.2 (`AbstractCatalinaMojo.getManager`, lines 178-217 [S9]) shows how they are chosen:
  - Because `<server>tomcatserver</server>` is set (`pom.xml:77`), the plugin asks Maven for that server's credentials.
  - When `settings.xml` has no matching entry, Maven 3.9.16 returns an *empty* `AuthenticationInfo` rather than failing. This was checked in the bytecode of `maven-compat` 3.9.16. There is no `~/.m2/settings.xml` on this machine.
  - The plugin then falls back to `admin` with an empty password.
  - Finally, **any `<username>` in the POM overrides whatever came from `settings.xml`**.
  - **Result:** the `<server>` element has no effect today, and the committed `admin`/`admin` is always used.
  - **Fix:**
    - delete `<username>` and `<password>` from the POM;
    - put the credentials in `~/.m2/settings.xml` under `<server><id>tomcatserver</id>`.
- **Vulnerabilities:** OSV has none for the plugin itself. The embedded Tomcat 7.0.47 is an unsupported server with many published Tomcat CVEs; they were not enumerated, because it should only ever run locally, if at all.
- **Licence:** Apache-2.0.
- **Verdict:** keep it for `deploy` and `redeploy` only, without credentials in the POM.
  - **Option:** `org.codehaus.cargo:cargo-maven3-plugin` 1.10.30 (2026-10-31) is maintained, if a maintained deployer is wanted. Its Tomcat-manager support was not examined here.

### P2 Lifecycle plugins left to Maven's defaults

`pom.xml` declares no compiler, resources, surefire or war plugin. The versions used are therefore whatever the running Maven binds for `war` packaging:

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

`WEB-INF` is not web-accessible, but the artifact itself carries both. **Rec:** move `create.sql` out of `src/main/resources` (for example to `src/main/sql`), and update the `mysql < ...` command in `CLAUDE.md` to match.

## 4. Overlaps and the resulting WAR contents

### Resolved dependencies and `WEB-INF/lib` as declared

**Resolved** means m2e's Maven 3.9.16 result. **Packaged** is derived from the scopes.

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
| **Total: 12 jars** | **10,997,804** | | | **5 needed** |

These are on the compile classpath but not packaged:
- `junit-3.8.1` (test);
- `javax.servlet-api-3.1.0` and `javax.servlet.jsp-api-2.3.1` (provided).

### Duplicate classes

Across the 12 packaged jars, **296 class files appear in more than one jar**:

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

### WAR after the proposal in section 6

**Derived:** 6 jars, 8,929,690 bytes, and no package provided by two jars.

| Jar | Size (bytes) |
|---|---|
| `mysql-connector-j-26.10.0.jar` | 2,618,793 |
| `protobuf-java-4.36.1.jar` | 1,795,060 |
| `jakarta.servlet.jsp.jstl-1.2.6.jar` | 3,689,362 |
| `jakarta.servlet.jsp.jstl-api-1.2.7.jar` | 44,343 |
| `jbcrypt-0.4.jar` | 17,429 |
| `commons-lang3-3.22.0.jar` | 764,703 |

Two further reductions are possible:
- Excluding protobuf gives about 7.1 MB.
- Also replacing commons-lang3 with a method of our own gives about 6.4 MB.

## 5. Claims in `doc/review.md` section H, checked

**H1** (`doc/review.md:365-371`):
- **Confirmed: "`javaee-api:8.0.1` is in compile scope"** (`pom.xml:28-32`, no `<scope>`).
- **Confirmed, and incomplete: "2 MB and 2,405 entries".** The jar is 1,987,147 bytes with 2,405 entries.
  - It is not alone. Its POM also pulls `javax.mail` 1.6.2 (a JavaMail *implementation*) and `activation` 1.1 into `WEB-INF/lib`, which adds 722 KB.
- **Confirmed: it "sits ahead of the provided servlet-api:3.1.0 on the compile classpath".** In m2e's resolved order it is 4th and `javax.servlet-api` is 7th.
  - **Addition:** nothing uses a Servlet 4.0-only API today; the bytecode references 11 Servlet types, all present in 3.1. So this is a latent risk, not a current defect.
- **Confirmed: `javax.el:3.0.0` "bundles a second Expression Language implementation"** (`com.sun.el`, 110 classes). "Second" understates it: the WAR has **three** copies of the `javax.el` API.
- **Resolved:** the review left "which EL implementation Tomcat ends up using" unverified.
  - **On Tomcat 9, Tomcat's own `org.apache.el` is used** (§7). The jar has no ServiceLoader registration, and Tomcat loads `javax.el` from the container first. The GlassFish implementation is dead code.
  - On Tomcat 7, the jar is not loaded at all.
- **Correction to "Fix: remove both. The JSTL implementation already pulls in the JSTL API 1.2.4":**
  - Removing those two still leaves a Servlet 4.0 API jar and an EL API jar in the WAR. JSTL API 1.2.4's POM declares `jakarta.servlet-api` 4.0.2 and `jakarta.el-api` 3.0.2 in compile scope (§6).
  - The fix also needs JSTL API 1.2.7, or exclusions on the JSTL dependency.

**H2** (`doc/review.md:373-378`):
- **Confirmed: "`mysql-connector-java 8.0.16` dates from 2019 and has moved to `com.mysql:mysql-connector-j`".** GA was 2019-04-25, and the relocation was verified in the 8.0.33 POM.
- **Confirmed, and the list was incomplete: the CVEs "recalled from memory".**
  - CVE-2021-2471 affects ≤ 8.0.26 and CVE-2022-21363 affects ≤ 8.0.27; both are correct.
  - The version is also in range of CVE-2020-2934, CVE-2023-21971 and **CVE-2023-22102 (8.3 High)**.
  - Its transitive `protobuf-java` 3.6.1 is in range of five more.
  - None of them is practically reachable here (§2).
- **Confirmed and sharpened: "Upgrade only after fixing D2".** The behaviour changes at exactly **8.0.17**, according to the release note and the bytecode (§2). This also answers D2's "which ones was not checked".
- **Confirmed: "`commons-lang3 3.3.2` and `junit 3.8.1` are old".**
  - Their Central dates are 2014-04-06 and 2005-09-20.
  - commons-lang3 3.3.2 is in range of CVE-2025-48924, but this project is not exposed.
- **Confirmed: "`tomcat7-maven-plugin 2.2` is fine for deploying to an external Tomcat 8+, but its embedded `tomcat7:run` only supports Servlet 3.0".** The embedded server is Tomcat 7.0.47, whose support ended in 2021. Deployment to newer Tomcat is derived, not tested.
  - **Addition:** the plugin is unreleased since 2013.
  - **Addition:** its `<server>` setting is overridden by the committed `admin`/`admin` (P1).

**Also confirmed:**
- **H4 ("no tests and no logging"):** grep finds 13 `System.out` / `printStackTrace` calls and no logger.
- **The `pom.xml:79-80` citation in review A7.**

## 6. Proposed `pom.xml` sections (conservative path)

### Missing dependencies

These are observations only:
- **Logging.** There is no logging library. The code uses 13 `System.out` / `printStackTrace` calls (review H4).
  - `java.util.logging` needs no dependency, and Tomcat routes it into its own logs.
  - If a facade is wanted, `org.slf4j:slf4j-api` 2.0.x supports Java 8; the latest stable is 2.0.20 [S1].
- **Test framework.** Only the unused `junit` 3.8.1 is declared; see §1.
- **Connection pool.** The application uses its own pool (`mapper/impl/ConnectionPoolImpl.java`, review C1/C2).
  - On Java 8, the cheapest replacement is a Tomcat JNDI DataSource, which adds no dependency to the WAR.
  - HikariCP's last Java 8 artifact is 4.0.3 (2021), which its README marks as deprecated. Current HikariCP (7.1.0) needs Java 11 [S14].

### The proposal

This is the conservative path: stay on the `javax` namespace and keep Java 8+ compatibility. It is not applied.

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
- **(f) commons-lang3 3.22.0.** It is past the CVE-2025-48924 fix and still runs on Java 8.
- **(g) JUnit 3.8.1 replaced by JUnit Jupiter 5.14.4.** Alternatively, drop it until there are tests.
- **(h) Plugins pinned.** The build no longer depends on the Maven version, and war 2.2 cannot fail on a new JDK.
- **(i) Plugin credentials out of the POM.** This closes the `pom.xml:79-80` part of review A7.
- **Not changed:** `jbcrypt` 0.4 (§8), and the absence of a logging library or connection pool (see "Missing dependencies" above).

### Jakarta-namespace variant

This variant is for Tomcat 10.1 or 11. It needs Java 11 or 17 respectively; `doc/stack.md` covers that. It differs in these places only:
- **Servlet API:** `jakarta.servlet:jakarta.servlet-api` 6.0.0 for Tomcat 10.1, or 6.1.0 for Tomcat 11, provided.
- **JSP API:** `jakarta.servlet.jsp:jakarta.servlet.jsp-api` 3.1.1 or 4.0.0, provided and optional.
- **JSTL:** `org.glassfish.web:jakarta.servlet.jsp.jstl` 3.0.1, plus an **explicit** `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api` 3.0.2.
  - The explicit API is needed because the 3.0.1 implementation declares the API as `provided`.
  - The API dependency needs `<exclusions>` for `jakarta.servlet-api` and `jakarta.el-api`. Its 3.0.2 POM again declares Servlet 6.0 and EL 5.0 without a scope (verified in both POMs).
  - Drop the 1.2.7 pin.
- **Compiler:** `maven.compiler.release` 11 or 17.
- **Code changes:**
  - change `javax.servlet` to `jakarta.servlet` in the 17 files;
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

### Not verified

- **Nothing was built.** There is no Maven CLI on this machine. The dependency tree is m2e's resolution by the same Maven 3.9.16 resolver, and the WAR contents are derived from it. *Derived:* a command-line `mvn` of the same version would produce the same tree and classpath order. `mvn dependency:tree` should confirm it before the POM is changed.
- **Nothing was run on a server.**
  - Tomcat's behaviour with the duplicate jars is read from the 9.0.x branch source, not observed. Tomcat 8.5, 10.1 and 11 were not checked.
  - `tomcat7:deploy` against a Tomcat newer than 7 was not tested.
- **Connector/J exposure.** Oracle publishes no technical details for its Connector/J CVEs. Exposure was judged from the CVSS vectors and from how the app uses JDBC.
  - Only CVE-2021-2471 has public third-party analysis.
  - The NVD keyword search finds only CVEs whose text mentions "Connector/J".
  - OSV is incomplete for Oracle CPU advisories.
- **Connector/J upgrade behaviour.**
  - Connector/J 26.10 against a MySQL 8.0 server is outside Oracle's stated support, and was not tested. The server version in use is not known here (`doc/stack.md`).
  - The default of `connectionTimeZone` in 8.0.23 and later is not stated on the pages read.
  - That 8.0.17 and later return `null` for SQL NULL rests on the release note plus the change in bytecode path. `Row.getValue` was not executed.
- **Exclusions.** Excluding `protobuf-java` from the driver, and the alternative `<exclusions>` fix for the JSTL API, were not tested.
- **Shaded BCEL.** The version of the BCEL shaded into JSTL 1.2.6 was not identified.
- **Maven 4.** Its default bindings were not checked. 4.0 is still at release-candidate stage on Central.
- **Licences** are taken from the artifacts' POMs; there was no legal review.
- **commons-lang3 3.22.0** itself was not disassembled. `abbreviate(String, int)` was confirmed in 3.20.0.
