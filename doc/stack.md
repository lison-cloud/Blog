*Produced on 2026-11-16 by a Claude Code agent, by reading the project and checking external sources. The WAR was not built and the app was not deployed or run. The only build step was compiling the Java sources into a scratch directory outside the project, to check language levels (see "Method").*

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
- **[R]**: recommendation.

**Path conventions.** As in `doc/review.md`:
- Java files are relative to `src/main/java/by/bsuir/blog/`.
- `webapp/` means `src/main/webapp/`.
- `create.sql`, `db.properties` and the message bundles are in `src/main/resources/`.

**Method.**
- **Tools.** `mvn` and `java` are not on PATH. The JDK bundled with the VS Code Java extension (Eclipse Temurin 25.0.4.1, under `~/.vscode/extensions/redhat.java-1.58.0-linux-x64/jre/`) provided `javac`, `javap`, `jdeps`, `jdeprscan` and `jar`.
- **Compilation.** All 138 source files were compiled with `javac --release N`, for N = 8, 11, 17, 21 and 25.
  - The classpath held only `javax.servlet-api-3.1.0.jar` and `jbcrypt-0.4.jar` from `~/.m2`.
  - The output went to the session scratchpad, not to the project.
  - The resulting bytecode was disassembled to list every external API member the code calls.
- **Dependency set.** It was taken from the IDE, not from a Maven run:
  - The VS Code Java extension's embedded Maven (m2e) resolved the project on 2026-11-16 at 11:54. The `m2e-lastUpdated.properties` markers in `~/.m2` show this.
  - Its classpath cache lists the resolved jars in Maven order. The file is `~/.config/Code/User/workspaceStorage/<id>/redhat.java/jdt_ws/.metadata/.plugins/org.eclipse.jdt.core/variablesAndContainers.dat`.
  - `target/classes` holds IDE-compiled classes with class-file major version 52 (Java 8).
- **Counts** come from `grep` over the sources unless stated otherwise.
- **External facts** come from the primary sources in section 8.

## 1. Summary

**The stack:**
- **Language:** Java 8, both declared and actually required.
  - The code uses lambdas, method references, streams, `Optional` and `java.time.Instant`, and nothing newer.
  - It compiles unchanged up to Java 25.
- **Web:** Servlet, JSP and JSTL 1.2 on the `javax.*` namespace.
  - One servlet and one filter are declared in a Servlet 3.1 `web.xml`.
  - The Java code calls only Servlet 2.x-era methods. The descriptor uses two Servlet 3.0 features.
  - The JSPs use JSP 2.1-level features and EL without any 3.0 syntax.
- **Persistence:** plain JDBC behind a hand-written pool, with MySQL Connector/J 8.0.16 loaded by class name.
  - The schema is MySQL-dialect DDL with `utf8` (utf8mb3).
- **Libraries:** jBCrypt (2 methods used) and commons-lang3 (1 method, called only from a TLD function).
- **Front end:** server-rendered HTML5 and two CSS files, with no JavaScript. Google Fonts is loaded from Google at runtime.
- **Build and deploy:** Maven with `war` packaging.
  - Only `tomcat7-maven-plugin` 2.2 is declared; it deploys through Tomcat's manager text interface.
  - All core plugins are left at Maven's defaults.
- **Tooling:** none. There are no tests, logging library, linter, CI, container files or Maven wrapper.

**Main findings:**
1. **The `javax`/`jakarta` line falls between Tomcat 9 and Tomcat 10.**
   - The WAR runs as written on Tomcat 9.0.x (Servlet 4.0), and would on its planned 9.1.x successor.
   - Tomcat 10.0 and later need a namespace migration [P][E1][E4].
   - Tomcat 9.0.x support ends on **31 March 2027**. A 9.1.x branch will get releases until **31 December 2030** [E3].
2. **The versions the project was built around are out of support, except Java 8 itself.**
   - The containers that implement exactly Servlet 3.1 (Tomcat 8.0 and 8.5) are end-of-life.
   - So is the Tomcat 7 that `tomcat7:run` embeds.
   - So are MySQL 5.6, 5.7 and 8.0, the only servers Connector/J 8.0.16 lists. MySQL 8.0 went out of support on 21 April 2026 [E1][E14][E19].
   - The current Connector/J (26.10) supports only MySQL 8.4 and later [E22]. Database server and driver therefore have to move together.
3. **The platform pieces do not fit together cleanly.**
   - Three copies of the Servlet API and three of the EL API reach the compile classpath.
   - About 11 MB of jars would land in `WEB-INF/lib` for a 0.23 MB application. Most of it is API that the container provides and ignores [P][E6].
   - A Java 8 runtime garbles the Russian UI (review B7) [E13].
   - On Tomcat 9, POST bodies are decoded as ISO-8859-1. Unlike Tomcat 10+, Tomcat 9's default `conf/web.xml` does not set UTF-8 [E7].
   - Nothing pins time zones or plugin versions.
4. **Recommended path** (details in section 5):
   - **Now:** Tomcat 9.0.x on JDK 21 or 25 and MySQL 8.4 LTS.
     - A cleaned POM with pinned plugins.
     - A Servlet 4.0 `web.xml` with UTF-8 request encoding.
     - Docker Compose for MySQL, and Cargo for a local Tomcat.
   - **Then,** once the app works and before Tomcat 9.0 support ends: a mechanical migration to Jakarta EE on Tomcat 11 (Java 17+).

## 2. Stack inventory as actually used

### 2.1 Language and JDK

| Item | Declared | Actually used | Basis |
|---|---|---|---|
| Source/target | `maven.compiler.source` and `target` 1.8 (`pom.xml:12-13`); no `maven.compiler.release` | Java 8 language and API, nothing newer | [P] |
| Class files | — | Major version 52 (Java 8) in `target/classes` | [P] |
| Source encoding | `project.build.sourceEncoding` UTF-8 (`pom.xml:11`) | — | [P] |

**Java 8 features in use** (counted by grep, confirmed in bytecode) [P]:
- **Lambdas:** 6, in 4 files:
  - `service/impl/PostCommentServiceImpl.java:47,63`;
  - `mapper/impl/CriteriaInsertImpl.java:79-80`;
  - `mapper/impl/CriteriaUpdateImpl.java:83-84`;
  - `mapper/util/QueryUtils.java:9-10`.
- **Method references:** 71, all in the 7 `metadata/impl/*Metadata` classes. They are getter/setter pairs and constructors, for example `PostEntityMetadata.java:26-35`. Together with the lambdas they compile to 77 `invokedynamic` call sites.
- **Streams:** `.stream()` 3 times, using only `filter` and `forEach`. `Iterable.forEach` is called twice more.
- **`Optional`:** 29 mentions in 8 files, all in the repository layer. The bytecode calls `Optional.get()` 15 times, `ofNullable` 7 times and `empty` once.
- **`java.time.Instant`:** 3 uses, only to build a `java.sql.Timestamp`:
  - `UserServiceImpl.java:87`;
  - `PostCommentServiceImpl.java:95`;
  - `PostServiceImpl.java:152`.

  Everywhere else dates are `java.sql.Timestamp` (46 mentions in 11 files).
- **`@FunctionalInterface`:** 3 (`mapper/Constructor.java:3`, `mapper/Getter.java:3`, `mapper/Setter.java:3`).
- **`SecureRandom.getInstanceStrong()`**, a Java 8 API (`service/util/impl/AuthenticationUtilImpl.java:19`).

**Java 7 features in use** [P]:
- try-with-resources: 3 (`mapper/util/ConnectionPoolFactory.java:17`, `mapper/impl/QueryExecutorImpl.java:53,107`);
- multi-catch: 20, in 12 files;
- the diamond operator: 64, in 21 files.

**Not used** [P]:
- default or static interface methods, `var`, any `switch`, records, text blocks;
- `List.of` / `Map.of`;
- `java.util.logging`;
- reflection beyond `Class.forName` (`mapper/impl/ConnectionPoolImpl.java:97`);
- annotations other than `@Override` and `@FunctionalInterface`.

**JDK modules** [P]:
- `jdeps` reports dependencies on `java.base` and `java.sql` only, and no JDK-internal APIs.
- `jdeprscan --release 25` finds no use of deprecated APIs.

**True minimum JDK: 8** [P].
- Lambdas, method references, streams and `Optional` rule out Java 7.
- This rests on the feature list, not on a compile: JDK 25's `javac` no longer accepts `--release 7`.

**Highest verified compile level: 25** [P].
- The sources compile without errors at `--release` 8, 11, 17, 21 and 25.
- With `-Xlint:all` the only warnings are 13 redundant casts.

### 2.2 Web tier

| Item | Declared | Actually used | Basis |
|---|---|---|---|
| Servlet API | Schema 3.1 in `webapp/WEB-INF/web.xml:2-3`. `javax.servlet-api` 3.1.0 is `provided` (`pom.xml:33-38`), but `javaee-api` 8.0.1 (Servlet 4.0) is in compile scope and first on the classpath (`pom.xml:28-32`, review H1) | Java code: Servlet 2.x-era methods only (listed below). Descriptor: two Servlet 3.0 features, `<cookie-config><http-only>` and `<tracking-mode>` (`web.xml:7-10`). Nothing from 3.1 or 4.0 | [P] |
| Namespace | `javax.*` | 43 `import javax.servlet…` lines in 17 files: 15 files in `action/`, plus `controller/Controller.java` and `filter/LocaleFilter.java` | [P] |
| Registration | `web.xml` only | One servlet: `Controller` on `/controller`, load-on-startup (`web.xml:31-40`). One filter: `LocaleFilter` on `/controller` (`web.xml:42-50`). No `@WebServlet`-style annotations, no listeners, no `<error-page>`, no `<welcome-file-list>` | [P] |
| JSP | `javax.servlet.jsp-api` 2.3.1 `provided` (`pom.xml:39-44`); no JSP version in any descriptor | JSP 2.0 features: `include-prelude`, tag files via `tagdir`, `<jsp:doBody/>`, EL functions. JSP 2.1 features: `trim-directive-whitespaces` and `default-content-type` (`web.xml:21-22`), and `trimDirectiveWhitespaces` (`webapp/WEB-INF/tags/template/base.tag:1`). No scriptlets, expressions or declarations, although `scripting-invalid` is `false` (`web.xml:18`) | [P]; feature-to-version mapping [I] |
| EL | `org.glassfish:javax.el` 3.0.0 bundled (`pom.xml:50-54`) | 58 `${…}` expressions and no `#{…}`. Only property access, `==`, `!=`, `null` and 3 functions. No EL 3.0 syntax (lambdas, `->`, `;`, `+=`, collection literals, streams). EL 2.1 is enough | [P] |
| JSTL | `org.glassfish.web:jakarta.servlet.jsp.jstl` 1.2.6, compile scope. Its packages are `javax`, despite the artifact name | URIs `http://java.sun.com/jsp/jstl/core`, `…/fmt` and `…/functions` (`webapp/WEB-INF/fragment/base.jspf:1-3`). No `sql:` or `x:` tags. Tag and function counts below the table | [P] |
| Custom TLD | `webapp/WEB-INF/tld/blog.tld`: JSP 2.1 TLD schema, URI `http://www.blog.com/jsp/tld/blog` (`:1-7`) | One EL function, `blog:abbreviate`, mapped to `org.apache.commons.lang3.StringUtils.abbreviate(String,int)` (`:16-20`). It is used once (`webapp/WEB-INF/fragment/post.jspf:49`) | [P] |
| Tag files | `webapp/WEB-INF/tags/template/base.tag` | The page layout. 7 of the 9 pages use it; `login.jsp` and `signin.jsp` build their own HTML | [P] |
| Includes | `include-prelude` adds `style.html` and `base.jspf` to every `*.jsp` and `*.jspf` (`web.xml:15-20`) | `base.jspf` declares the taglibs and sets the locale and bundle (`:7-8`). `index.jsp:1` relies on the prelude for the `c:` prefix | [P] |
| Filter | `LocaleFilter implements Filter` | It overrides `init` and `destroy` explicitly (`filter/LocaleFilter.java:61-65`), so it does not depend on Servlet 4.0's default methods | [P] |
| Session | `web.xml:5-11`: 30-minute timeout, HttpOnly cookie, cookie-only tracking | No `<secure>` flag and no SameSite attribute (Tomcat's default is unset [E10]). No `META-INF/context.xml` | [P] |

**JSTL usage** [P]:
- **Tags:** `c:param` 46, `c:url` 32, `fmt:message` 24, `c:out` 23, `c:choose`/`c:when`/`c:otherwise` 6 each, `c:forEach` 5, `c:if` 2, `c:redirect` 1, `fmt:setLocale` 1, `fmt:setBundle` 1.
- **Functions:** `fn:length` 5, `fn:trim` 1.

**Servlet API members called**, from the compiled bytecode [P]:
- `getParameter` (15 call sites), `setAttribute` on the request (10), `getSession()` (4);
- `HttpSession.getAttribute` and `setAttribute` (5 each);
- `getRequestURL` (2), `getQueryString` (2);
- `getRequestDispatcher` with `RequestDispatcher.forward` (1);
- `HttpServletResponse.sendRedirect` (2), `setHeader` (1);
- `FilterChain.doFilter` (1);
- `HttpServlet.init()` / `destroy()` and `new ServletException(String, Throwable)`.

All of these predate Servlet 3.0 [I].

**Effective levels:** Servlet 3.0 (because of the descriptor), JSP 2.1, EL 2.1 and JSTL 1.2 [I]. The descriptor declares 3.1, so a container must formally support Servlet 3.1, which means Tomcat 8.0 or later [E1].

### 2.3 Persistence

| Item | Declared | Actually used | Basis |
|---|---|---|---|
| Access | — | Plain JDBC through `java.sql` only, with a hand-written pool (`mapper/impl/ConnectionPoolImpl.java`). No `DataSource`, no JNDI | [P] |
| JDBC calls | — | Calls listed below the table | [P]; JDBC version [I] |
| Java ↔ SQL types | — | `Long` (12 columns), `String` (14), `Timestamp` (5) and `Boolean` (1), from the metadata classes | [P] |
| Driver | `mysql:mysql-connector-java` 8.0.16, compile scope (`pom.xml:23-27`). It brings in `protobuf-java` 3.6.1, which serves only the driver's X DevAPI | `com.mysql.cj.jdbc.Driver` is loaded by name from `db.properties:1` via `Class.forName` (`ConnectionPoolImpl.java:97`). JDBC 4 auto-loading makes this unnecessary | [P]; [I] |
| URL | `jdbc:mysql://localhost/blog` (`db.properties:2`) | Default port, no properties: no `serverTimezone`/`connectionTimeZone`, no `characterEncoding`, no `sslMode`/`useSSL`. The driver's defaults apply | [P] |
| Configuration source | `db.properties`, read from the classpath (`ConnectionPoolFactory.java:17,40-42`) | Baked into the WAR (review H3) | [P] |
| Schema dialect | `create.sql` | MySQL-specific; details below the table | [P] |
| Seed-data syntax | `create.sql:102-182` | Relies on MySQL's default `sql_mode`; details below the table | [P]; mode behaviour [I] |
| SQL in code | Raw SQL in 3 repositories: `repository/impl/TagRepositoryImpl.java:38-39,50,60`, `PostCommentRepositoryImpl.java:71-72`, `PostRepositoryImpl.java:85-86,96-97,107-108`. The criteria layer emits `SELECT/INSERT/UPDATE/DELETE … WHERE col=?` and `ORDER BY` (`mapper/impl/AbstractCommonQuery.java:42-50`) | Portable joins and equality filters only; details below the table | [P]; keyword status [I] |

**JDBC calls** [P]:
- `DriverManager.getConnection(url, user, password)` (`ConnectionPoolImpl.java:98`).
- `prepareStatement`, with `RETURN_GENERATED_KEYS` for writes (`QueryExecutorImpl.java:47,99`).
- `setObject` for every parameter (`:133`).
- `ResultSet.getObject(String, Class)` for every column (`:80`). This is a JDBC 4.1 (Java 7) method [I].
- `getGeneratedKeys`, `setAutoCommit`, `commit`, `rollback`, `isClosed` and `close`.

**Schema dialect** (`create.sql`) [P]:
- `DROP DATABASE IF EXISTS` and `USE` (`:1,6`).
- `DEFAULT CHARACTER SET 'utf8' DEFAULT COLLATE 'utf8_unicode_ci'` (`:3-4`).
- `BIGINT UNSIGNED … AUTO_INCREMENT` keys, and `ENGINE = InnoDB` on all 8 tables.
- `TINYINT(1)` as a boolean (`:47`), and `TEXT`.
- `DATETIME` without fractional seconds (`:17,49-51,65`).
- Foreign keys with `ON DELETE/UPDATE CASCADE` or `NO ACTION`. All of them reference primary keys.

**Seed-data syntax** depends on MySQL's default `sql_mode`:
- double-quoted string literals (`:112-114`), which break under `ANSI_QUOTES`;
- backslash-escaped quotes (`:130-131`), which break under `NO_BACKSLASH_ESCAPES`;
- unpadded date literals such as `'2021-1-6 14:00:00'` (`:126,139`).

**SQL in code** [P]:
- No `LIMIT`, CTEs, window functions, JSON, upserts, backtick quoting or MySQL functions.
- Three statements end in `;` (`PostRepositoryImpl.java:86,97`, `PostCommentRepositoryImpl.java:72`). MySQL accepts this.
- The table name `user` is unquoted. It is a non-reserved keyword in MySQL but reserved in PostgreSQL [I].

**Effective database level:** nothing in `create.sql` or the code needs a feature newer than MySQL 5.5-era InnoDB [I]. The real floor and ceiling come from the driver, which officially supports MySQL 5.6, 5.7 and 8.0 [E19] (section 3.4).

### 2.4 Security and utility libraries

| Library | Declared | What the code uses | Basis |
|---|---|---|---|
| jBCrypt | `org.mindrot:jbcrypt` 0.4 (`pom.xml:55-59`) | 2 of its 5 public static methods: `BCrypt.gensalt(int, SecureRandom)` (`AuthenticationUtilImpl.java:32`) and `BCrypt.checkpw` (`:27`). `hashpw` is never called directly, which is the A2 defect. Cost factor 10; randomness from `SecureRandom.getInstanceStrong()` (`:15,19`; review A9) | [P] (bytecode) |
| Apache Commons Lang | `commons-lang3` 3.3.2 (`pom.xml:60-65`) | No Java import at all. One method, `StringUtils.abbreviate(String,int)`, is exposed as the EL function `blog:abbreviate` (`blog.tld:16-20`) and called once (`post.jspf:49`). The jar has 217 class files | [P] |
| JDK crypto | — | `java.security.SecureRandom` only | [P] |

No other security mechanism is part of the stack [P]:
- no container-managed security;
- no CSRF or encoding filter;
- no HTTPS configuration (the deploy URL is `http://localhost:8080`, `pom.xml:76`).

### 2.5 Front end

- **HTML** [P]:
  - The HTML5 doctype comes from `base.tag:6`, `login.jsp:3` and `signin.jsp:3`, after the prelude's output (review B4).
  - Forms use a `type="email"` input (`login.jsp:28`) and `placeholder` attributes.
  - There is no `<meta charset>`; the charset comes from the HTTP header (section 4.3).
  - There is no `<meta name="viewport">`.
- **CSS** [P]: two hand-written files, `webapp/css/main.css` (239 lines) and `login.css` (95 lines), plus inline `style` attributes.
  - Features used: flexbox (`main.css:27,137`, `login.css:20`, `postWrite.jsp:3`), `position: sticky` (`main.css:90`), `box-sizing`, and a hover-only dropdown (`main.css:69`).
  - Not used: `url()`, `@import`, `@font-face`, custom properties, media queries.
  - `base.tag:10-11` links a non-existent `css/style.css` (already in `doc/arch.md` §7).
- **External resources at runtime** [P]:
  - Every JSP response starts with `webapp/WEB-INF/fragment/style.html:1-3`.
  - It preconnects to `fonts.googleapis.com` and `fonts.gstatic.com` and loads the Roboto Slab family from Google Fonts.
  - This is the only third-party request. Without network access, the CSS falls back to `serif`.
- **JavaScript:** none. There are no `<script>` elements and no inline event handlers [P].

### 2.6 Build and deploy

| Item | State | Basis |
|---|---|---|
| Build tool | Maven, POM model 4.0.0, packaging `war`, `finalName` `blog` (`pom.xml:2,5,69`) | [P] |
| Declared plugins | Only `org.apache.tomcat.maven:tomcat7-maven-plugin:2.2` (`pom.xml:71-82`). It targets the manager URL `http://localhost:8080/manager/text` and context `/blog`, with credentials in the POM (review A7) | [P] |
| Default plugins | Compiler, resources, surefire, war, install, deploy, clean and site are unpinned. They come from the default bindings of whatever Maven version runs [E24]. The IDE's embedded Maven resolved: compiler 3.15.0, resources 3.4.0, surefire 3.5.4, war 3.5.1, install and deploy 3.1.4, clean 3.2.0, site 3.12.1 (`~/.m2/repository/org/apache/maven/plugins/`). Another Maven version may pick different ones | [P]; [E24] |
| Compiler configuration | Only the `source`/`target` properties. No `release`, no `-parameters`, no lint flags | [P] |
| WAR configuration | No `maven-war-plugin` section. `web.xml` exists, so the plugin's missing-`web.xml` check does not matter | [P]; [I] |
| Deploy mechanism | `mvn tomcat7:deploy` / `redeploy` uploads the WAR to a running Tomcat through the manager text interface. The Tomcat side needs a manager user allowed to use that interface | [P]; role requirement [I] |
| `tomcat7:run` | Available through the same plugin. It embeds Tomcat 7, which supports Servlet 3.0 and EL 2.2 [E1], below the descriptor's 3.1. The plugin's last release was 2.2, on 2013-11-11 [E2]. It has never been resolved on this machine (it is not in `~/.m2`) | [P][E1][E2] |
| Expected container | Not stated anywhere. The 3.1 descriptor and the plugin's manager URL point to a standalone Tomcat 8 or later; `CLAUDE.md` says Tomcat at `localhost:8080` | [P]; [I] |
| Database setup | Manual: `mysql -u root -p < create.sql` (`CLAUDE.md`). The script currently aborts (review F1) | [P] |

### 2.7 Tooling present or absent

| Tool | State | Basis |
|---|---|---|
| Tests | None. There is no `src/test`. JUnit 3.8.1 is declared (`pom.xml:17-22`) but unused. `target/test-classes` is an empty directory created by the IDE | [P] |
| Logging | None. `System.out.println` appears 4 times (`action/impl/SendPostAction.java:45-46`, `action/impl/LoginAction.java:52`, `filter/LocaleFilter.java:42`), and `printStackTrace` appears in 9 files | [P] |
| Lint / format | None: no Checkstyle, SpotBugs, PMD, `.editorconfig` or formatter configuration | [P] |
| CI | None: no `.github/`, `.gitlab-ci.yml` or `Jenkinsfile` | [P] |
| Containers | None: no `Dockerfile`, Compose file or Tomcat `context.xml` | [P] |
| Maven wrapper | None (`mvnw` and `.mvn/` are absent), so the Maven version is whatever is installed | [P] |
| IDE files | Ignored, not committed. `.gitignore` lists `.classpath`, `.project`, `.vscode/`, `.settings/` and `target/` (Eclipse and VS Code) | [P] |
| Docs | `README.md` is one line, stored as UTF-16LE with a BOM and CRLF line endings. Every other text file is UTF-8 or ASCII | [P] |
| History | Two commits, on 2022-01-20 and 2022-01-21 (`git log`) | [P] |

## 3. Runtime requirements and compatibility

### 3.1 What a machine needs today

**To build:**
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

**To run:**
- **A container:** one implementing Servlet 3.1 to 4.0 on the `javax` namespace. In practice that is Tomcat 9.0.x (section 3.2).
- **A JDK:** 8 or newer for the code, and 9 or newer for correct Russian labels (review B7, [E13]).
- **A database server:** MySQL 5.6, 5.7 or 8.0, per the driver's documentation [E19].
  - 8.4 LTS is very likely to work, but this driver does not document it (section 3.4).
- **The `blog` database:** created by `create.sql`, after fixing review F1.
  - The credentials are `root`/`root` (`db.properties:3-4`); changing them means rebuilding the WAR.
- **The context path:** the app must be deployed under `/blog` (review B5).

### 3.2 Servlet containers

**The decisive facts:**
- The code compiles against, and calls, `javax.servlet.*`.
- Tomcat 10.0 moved every Servlet, JSP, EL and WebSocket API to `jakarta.*`. The migration guide says applications must be recompiled against the new APIs [E4].
- Tomcat 9 is the last line that implements the Java EE (`javax`) specifications [E1][E4].

| Tomcat | Servlet / JSP / EL | Minimum Java [E1] | Status on 2026-11-16 [E1][E2][E3] | Runs this WAR as written? |
|---|---|---|---|---|
| 7.0.x | 3.0 / 2.2 / 2.2 | 6 (7 for WebSocket) | EOL 2021-03-31 | Probably, with warnings. The code needs only Servlet 3.0 features, but the descriptor says 3.1 [I, not tested]. Only relevant through `tomcat7:run` |
| 8.0.x | 3.1 / 2.3 / 3.0 | 7 | EOL 2018-06-30 | Yes; the lowest version that matches the descriptor [I] |
| 8.5.x | 3.1 / 2.3 / 3.0 | 7 | EOL 2024-03-31 | Yes [I] |
| **9.0.x** | 4.0 / 2.3 / 3.0 | 8 | **Supported.** Latest 9.0.124 (2026-11-13). **Support ends 2027-03-31** | **Yes.** The only supported line that does [I] |
| 9.1.x (planned) | as 9.0 | as 9.0 | Releases start shortly before 2027-03-31 and continue until **2030-12-31**. It differs from 9.0 only by dropping the APR/native connectors | Yes [I]; the app configures no connectors |
| 10.0.x | 5.0 / 3.0 / 4.0 | 8 | EOL 2022-10-31 | **No.** The first `jakarta` version |
| 10.1.x | 6.0 / 3.1 / 5.0 | 11 | Supported. Latest 10.1.61 (2026-10-12). No end date set | No; only after migration (section 5.2) |
| 11.0.x | 6.1 / 4.0 / 6.0 | 17 | Supported and the current focus of development. Latest 11.0.29 (2026-11-13). No end date set | No; only after migration |

**Where exactly the line falls.** Tomcat 9.0.x and 9.1.x run this WAR; 10.0.0 and later do not.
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
| 8 (declared) | Yes (`--release 8`) | Yes | Neither (10.1 needs 11, 11 needs 17) | Dec 2030 | Russian bundle garbled (B7, [E13]) |
| 11 | Yes | Yes | 10.1 only | Oct 2027 | — |
| 17 | Yes | Yes | Both | Oct 2027 | The Tomcat 11 floor |
| 21 | Yes | Yes | Both | Dec 2029 | — |
| 25 | Yes; it is also the JDK used for this check | Yes. Official `tomcat:9.0` images ship JDK 8, 11, 17, 21 and 25 variants [E28] | Both | Sep 2031 | Current LTS |

**How "Runs" was judged.** It is inferred, not observed; nothing was run. The inference rests on:
- the minimum Java versions [E1];
- the absence of JDK-internal or removed APIs in the code and its runtime libraries [P]:
  - `jdeps --jdk-internals` reports nothing for the app, Connector/J 8.0.16, jBCrypt or commons-lang3;
  - these libraries and the JSTL implementation are compiled for Java 8 or older (class-file versions 52, 49, 50 and 49).

**One thing to watch:** Connector/J 8.0.16 references `SecurityManager` APIs. JDK 25 still contains them but marks them for removal (`jdeprscan --for-removal`) [P].

### 3.4 Databases

| Server | Status on 2026-11-16 | `create.sql` and the app's SQL | With Connector/J 8.0.16 |
|---|---|---|---|
| MySQL 5.6 | Out of support (date not checked) | Works [I] | Supported [E19] |
| MySQL 5.7 | Oracle Sustaining Support since 2023-10-25 [E14] | Works [I]; see the charset note below | Supported [E19] |
| MySQL 8.0 | End-of-life: Oracle Sustaining Support since 2026-04-21 [E14] | Works [I]. `utf8` is a deprecated alias of `utf8mb3` [E17] | Supported [E19] |
| **MySQL 8.4 LTS** | Supported. LTS series get 5 years of premier and 3 years of extended support [E15] | Works [I]; nothing in the schema hits the 8.4 removals (details below the table) | Not listed, because the driver predates 8.4. Likely to work, but unverified |
| MySQL 9.7 LTS | Supported; the current LTS [E14][E15] | Probably works. `utf8mb3` is still documented, but its removal is announced for "a future major release" [E17] | Not listed; unverified |
| MySQL 26.x Innovation | Supported only until the next Innovation release [E15] | Not checked | Not listed |
| MariaDB | Not checked | The SQL is generic MySQL dialect and should work [I] | MySQL's driver documents MySQL servers only; not checked |

**Why `create.sql` works on MySQL 8.4** [P][E16][E17]:
- No `FLOAT`/`DOUBLE` column uses `AUTO_INCREMENT`.
- All foreign keys reference primary keys, so `restrict_fk_on_non_standard_key` does not apply.
- None of the removed statements or new reserved words (`MANUAL`, `PARALLEL`, `QUALIFY`, `TABLESAMPLE`) appear.
- `utf8mb3` stays supported for the life of 8.4.

**The driver and the server must move together.**
- Every server that Connector/J 8.0.16 supports is now out of support.
- The current Connector/J, 26.10 (released 2026-10-21), documents support for MySQL 8.4 and higher only [E22][E23].
- So upgrading the server to 8.4 LTS is what makes a supported driver possible. The driver upgrade itself depends on review D2; `doc/dependencies.md` covers versions.

**With this driver, the connection character set depends on the server.**
- Up to 8.0.25, when `characterEncoding` is not set, Connector/J takes the connection character set from the server's `character_set_server` [E21].
- MySQL 8.x defaults to `utf8mb4` [E18], so Cyrillic round-trips.
- MySQL 5.7's default is `latin1` [I, not checked here]. Cyrillic input would then be lost.

**The server time zone can stop the connection.**
- Before Connector/J 8.0.23, if the driver could not recognise the server's time zone, it could not connect at all unless `serverTimezone` was set [E20]. The release notes' example is `CEST`.
- `db.properties:2` sets nothing (review H3).

### 3.5 End-of-life summary

| Component | In this project | Status on 2026-11-16 | Source |
|---|---|---|---|
| Java SE | 8 | Temurin builds until at least Dec 2030 | [E12] |
| Servlet 3.1 containers | Tomcat 8.0 / 8.5 | EOL 2018-06-30 / 2024-03-31 | [E1] |
| Tomcat 7 (used by `tomcat7:run`) | 7.0.x | EOL 2021-03-31 | [E1] |
| `tomcat7-maven-plugin` | 2.2 | Last release 2013-11-11; nothing newer announced | [E2] |
| Tomcat 9 (the realistic target) | — | 9.0.x supported until 2027-03-31; 9.1.x until 2030-12-31 | [E3] |
| MySQL servers supported by the driver | 5.6 / 5.7 / 8.0 | All out of support; 8.0 since 2026-04-21 | [E14][E19] |
| MySQL Connector/J | 8.0.16 (released 2019-04-25) | Superseded by the 9.x and 26.x lines. The current 26.10 needs MySQL 8.4 or later | [E19][E22][E23] |
| `utf8mb3` character set | `utf8` in `create.sql:3-4` | Deprecated. Supported for the lives of 8.0 and 8.4; removal expected | [E17] |
| JSTL 1.2 (`javax`) | 1.2.6 | Java EE 8 generation. Jakarta's JSTL 3.0 targets Jakarta EE 10. Maintenance status of 1.2.x not checked | [E11] |
| Maven | Not pinned | 3.10.1 and 3.9.16 current; both run on JDK 8+ | [E24] |

## 4. Coherence of the stack

### 4.1 Declared spec levels versus what is supplied

The m2e-resolved classpath, in Maven order [P]:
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
- **About 11 MB of libraries for a 0.23 MB app** [P]. The 12 runtime jars total 10,997,804 bytes. The app itself is 225,550 bytes of compiled classes and 36,476 bytes of web resources. Most of the 11 MB is one of two things:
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
| JDBC driver | Not used | In `WEB-INF/lib`, loaded by the web-app class loader | Leaks on redeploy (review C5) |
| Connection pool | Tomcat's JDBC pool is available via JNDI, unused | Hand-written pool | Review C1–C5 |
| Database configuration | `context.xml` / JNDI unused | `db.properties` inside the WAR | Review H3 |
| Request/response encoding | Not set in Tomcat 9's `conf/web.xml` [E7] | Not set | Section 4.3 |
| Error pages | Tomcat's default report | None | Review A6 |
| Welcome file | Tomcat's default `<welcome-file-list>` in `conf/web.xml` | None; `index.jsp` is reached only through the container default | [I] |
| Session cookie | Tomcat's cookie processor; SameSite unset by default [E10] | `web.xml:5-11` | — |

### 4.3 Character encoding, layer by layer

| Layer | Setting | Effect | Basis |
|---|---|---|---|
| Java sources | UTF-8 (`pom.xml:11`) | Fine | [P] |
| JSP source | `page-encoding` UTF-8 for `*.jsp` and `*.jspf` (`web.xml:15-17`) | JSPs are read as UTF-8 | [P] |
| Response | Not set explicitly. Jasper adds `;charset=<page encoding>` to the content type when the page encoding is not the default. An encoding set by a `jsp-property-group` counts as non-default | JSP responses are `text/html;charset=UTF-8` | Tomcat 9 source [E8] → [I] |
| HTML | No `<meta charset>` | Relies on the header. Fine while every page goes through a JSP | [P] |
| Query strings (GET) | Tomcat's `URIEncoding` default is UTF-8 | Fine | [E9] |
| Request bodies (POST) | Nothing calls `setCharacterEncoding`. Tomcat 9's `conf/web.xml` has no `<request-character-encoding>`; Tomcat 10.1's sets UTF-8 | POST forms are decoded as ISO-8859-1 on Tomcat 9 (review B2) | [E7]; the Tomcat 10 change is also in [E4] |
| Message bundles | `Blog-messages_ru.properties` is raw UTF-8 with no `\u` escapes; `_en` is ASCII | Correct on Java 9+, which reads property bundles as UTF-8. Garbled on Java 8 (review B7) | [P][E13] |
| TLD | Declares ISO-8859-1 (`blog.tld:1`); the content is ASCII | Harmless | [P] |
| JDBC connection | No `characterEncoding` (`db.properties:2`) | With this driver it follows `character_set_server`: safe on MySQL 8.x defaults, not on `latin1` | [E21][E18] |
| Database and tables | `utf8` (= `utf8mb3`) with `utf8_unicode_ci` (`create.sql:3-4`) | Cyrillic is fine; emoji and other 4-byte characters are not (review F5). Deprecated | [E17] |
| `create.sql` file | UTF-8, with Cyrillic seed text | The `mysql` client must load it as `utf8mb4` | [P]; client default [I] |
| `README.md` | UTF-16LE with a BOM | The odd one out; some tools show it as binary | [P] |

The weak links are the POST body on Tomcat 9 and a Java 8 runtime for the bundles. The next ones are the server-dependent connection charset and `utf8mb3`.

### 4.4 Time zones

- **Nothing in the stack sets a time zone** [P]:
  - no `serverTimezone` or `connectionTimeZone` in the JDBC URL;
  - no `-Duser.timezone`;
  - no `TimeZone` or `ZoneId` in the code (0 occurrences).
- **How timestamps travel** [P]:
  - They are created as `new Timestamp(Instant.now().toEpochMilli())` (section 2.1).
  - They are stored in `DATETIME` columns, which hold no time zone.
  - They are read back with `getObject(col, Timestamp.class)` and printed with `Timestamp.toString()` (review B7).
- **What the driver does.** With Connector/J 8.0.16, converting between a `Timestamp` and a `DATETIME` uses the server's time zone, and before 8.0.23 an unrecognised server zone blocks connecting [E20].
- **So displayed times depend on three things at once** [I]: the JVM's default zone, the MySQL server's zone, and the driver version. The seed dates in `create.sql` are wall-clock literals without a zone.
- **[R] Make the zone explicit everywhere:**
  - Run the JVM and MySQL in UTC: `-Duser.timezone=UTC` and MySQL `default-time-zone='+00:00'`. Container images default to UTC [I].
  - Set the JDBC zone: `serverTimezone=UTC` on 8.0.16, `connectionTimeZone=UTC` after the driver upgrade [E20].
  - Format times for display with an explicit zone.

### 4.5 What the build relies on implicitly

- **Plugin versions.** None of the core plugins is pinned (section 2.6), so the output depends on the installed Maven version.
  - [R] Pin `maven-compiler-plugin`, `maven-resources-plugin`, `maven-war-plugin` and `maven-surefire-plugin` in `<pluginManagement>`.
  - [R] Add the Maven Wrapper to fix the Maven version itself.
- **`source`/`target` instead of `release`** (section 3.1).
- **Classpath order.** Servlet 4.0 is first on the compile classpath only because `javaee-api` is declared before `javax.servlet-api` (`pom.xml:28-38`) [P].
- **Transitive scopes.** Two API jars reach the WAR only through the JSTL API's POM (section 4.1) [P].
- **Repositories and network.** Maven Central only, implicitly [P].
- **Context path.** Both the code and the deployment hardcode `/blog` (`pom.xml:78`, review B5) [P].
- **Welcome file.** The entry point depends on Tomcat's default welcome-file list (section 4.2) [I].
- **Database seeding** is manual and outside Maven (`CLAUDE.md`) [P].

### 4.6 Smaller mismatches

- `scripting-invalid` is `false` (`web.xml:18`), although no page uses scripting [P]. [R] Setting it to `true` would enforce the existing style.
- `web.xml` keeps a commented-out JSTL `localizationContext` parameter with the `javax.` name (`web.xml:26-29`). `base.jspf:8` sets the bundle instead [P].
- `login.jsp:1` and `signin.jsp:1` include `base.jspf` although the prelude already includes it (review §4, item 9) [P].

## 5. Where the stack can go

The options below concern the platform. The functional fixes in review §3 (Stages 1–5) are independent of them and matter more.

### 5.1 Stay on `javax`: current Tomcat 9 and a current JDK

**What it requires:**
- **Container and JDK:** Tomcat 9.0.124, or whichever 9.0.x is current, on JDK 21 or 25 [E1][E28]. No code change.
- **POM:**
  - Drop `javaee-api` and `javax.el`.
  - Exclude `jakarta.servlet-api` and `jakarta.el-api` from the JSTL dependency (section 4.1).
  - Pin the default plugins.
  - Replace `source`/`target` with `maven.compiler.release`.
- **`web.xml`:**
  - Move to the Servlet 4.0 schema.
  - Add `<request-character-encoding>UTF-8</request-character-encoding>` and `<response-character-encoding>UTF-8</response-character-encoding>`. These are Servlet 4.0 descriptor elements; Tomcat 10.1 uses exactly these lines in its own `conf/web.xml` [E7].
  - This fixes review B2 without code [I].
- **Database:**
  - MySQL 8.4 LTS.
  - The schema on `utf8mb4` (review F5).
  - An explicit JDBC time zone (section 4.4).
- **Later:** switch to Tomcat 9.1.x when 9.0.x support ends on 2027-03-31.
  - For anyone not using the APR/native connectors, the 9.0 → 9.1 step is announced as an ordinary point upgrade [E3].

**What it buys:**
- A supported, patched container until 2030-12-31 at the latest [E3].
- Correct Russian labels (JDK 9+).
- A smaller and clearer WAR.
- No namespace work now.

**Limits:**
- The Tomcat project itself "strongly encourages" Tomcat 9 users to move to a newer Tomcat rather than stay on 9.1.x [E3].
- JSTL 1.2 and the rest of the `javax` ecosystem will only age.

### 5.2 Migrate to Jakarta EE (Tomcat 10.1 or 11)

**What must change in this code:**
- **Java:** 43 import lines in 17 files, `javax.servlet` → `jakarta.servlet` (section 2.2). Nothing else in the Java code touches a Java EE API [P].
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
- **`blog.tld` and `base.tag`:** no change needed. The TLD maps to commons-lang3, not to a Java EE class [I].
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
- The code change is small, but there are no tests to prove it (review H4). It should therefore follow a working Tomcat 9 baseline.
- Tomcat 11 needs JDK 17 or newer.

### 5.3 A newer LTS JDK

- **The code is ready.** It compiles cleanly from `--release 8` to `--release 25` and uses no JDK internals [P].
- **Running on 21 or 25 fixes B7** [E13]. Java 17+ is needed anyway for Tomcat 11 [E1].
- **Raising `maven.compiler.release` beyond 8 buys only language features**, such as `var`, text blocks for the raw SQL, records for the DTOs and switch expressions. The platform needs none of them.
  - [R] Raise it to 17 together with the move to Tomcat 11.
- **Temurin 25 has the longest horizon,** at least until Sep 2031 [E12].

### 5.4 Running it locally without installing Tomcat and MySQL by hand

| Option | What it needs | Fit |
|---|---|---|
| Docker Compose, MySQL only | The `mysql:8.4` image [E28]. `create.sql` mounted into `/docker-entrypoint-initdb.d`, which the image runs on first start [E28]. Port 3306 published, so the `localhost` URL in `db.properties` works unchanged | A good first step. It needs review F1 fixed, or the init script fails on first start [I] |
| Docker Compose, MySQL and Tomcat | In addition, an official `tomcat:9.0` image with a JDK 21 or 25 variant [E28], with the WAR mounted into `webapps/` | Needs review H3 first: the JDBC URL must name the database container instead of `localhost`, so the configuration has to live outside the WAR |
| Cargo Maven plugin, container `tomcat9x` | `cargo-maven3-plugin` downloads and runs a real Tomcat 9 from Maven. Cargo tests with Tomcat 9.0.123 and needs Java 8+ [E27] | Closest to production with nothing to install; one plugin block, then `mvn cargo:run` |
| Jetty `ee8` Maven plugin | `jetty-ee8-maven-plugin` (Jetty 12.x) runs straight from `src/main/webapp` and `target/classes`, without a WAR [E26]. Maven must run on Java 17+ | Fastest edit-and-reload loop, but a different container from production (class loading, JSP setup). The artifact name is documented; its `org.eclipse.jetty.ee8` groupId is inferred from the documented `ee11` example |
| `tomcat7:run` | Already declared | Not recommended: it embeds Tomcat 7 (Servlet 3.0, EOL 2021) [E1] |

A minimal Compose sketch for the first row (untested) [R]:

```yaml
services:
  db:
    image: mysql:8.4
    environment:
      MYSQL_ROOT_PASSWORD: root        # matches db.properties; replace once review H3/A7 are fixed
    ports:
      - "3306:3306"
    volumes:
      - ./src/main/resources/create.sql:/docker-entrypoint-initdb.d/01-create.sql:ro
```

### 5.5 Recommended path

1. **Now: platform hygiene on `javax`** (section 5.1), done together with review Stages 1–2.
   - Tomcat 9.0.x on JDK 21 or 25.
   - MySQL 8.4 LTS with `utf8mb4`.
   - A cleaned POM: the exclusions, pinned plugins and the Maven Wrapper.
   - `web.xml` 4.0 with UTF-8 request and response encoding.
   - Explicit UTC time zones.
   - Compose for MySQL, and Cargo `tomcat9x` for the app.

   *Why:* the app does not work yet (review §1) and has no tests, so the first goal is a reproducible environment that matches production. None of these steps touches Java code.
2. **Then the driver upgrade,** after review D2, to a Connector/J that supports MySQL 8.4 (see `doc/dependencies.md`).
3. **Then Jakarta EE on Tomcat 11 with JDK 21 or 25** (section 5.2), ideally before 2027-03-31.
   - If that date slips, Tomcat 9.1.x covers the gap until 2030-12-31 [E3].
   - Raise `maven.compiler.release` to 17 at the same time.

   *Why Tomcat 11 rather than 10.1:* both are supported with no end date set. Tomcat 11 is the current focus of development [E1], and the code needs nothing that either version lacks. The newer line gives a longer runway for the same work.
4. **Optional, later:**
   - Add the Tomcat service to the Compose file, once configuration lives outside the WAR (review H3).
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
- **No JavaScript build chain** for the front end: there is no JavaScript to build. If the Google Fonts request matters (offline use, privacy), self-host the font files instead.
- **No Java 8 runtime,** even while staying on Tomcat 9. Java 8 still gets builds, but it is the cause of B7 and it blocks Tomcat 10.1 and 11.

## 6. Notes on the existing documents

- **Review H1, the fix.** "Remove both" (`javaee-api` and `javax.el`) still leaves two API jars in the WAR, and Servlet 4.0 on the compile classpath.
  - `jakarta.servlet.jsp.jstl-api` 1.2.4 brings `jakarta.servlet-api` 4.0.2 and `jakarta.el-api` 3.0.2 at compile scope. This is in its POM, and both jars appear in the IDE's resolved classpath.
  - The fix therefore also needs exclusions.
  - H1's figures for `javaee-api` (2 MB, 2,405 entries) are right. It also brings `javax.mail` 1.6.2 and `activation` 1.1, another 0.7 MB.
- **Review H1, the open question** ("which EL implementation Tomcat ends up using was not verified").
  - Tomcat 9 always loads `javax.el` from the container; this was checked in its class-loader source.
  - The bundled Glassfish jar has no service entry.
  - So Tomcat's own implementation is almost certainly used (section 4.1); this was not run.
- **Review B2.** Correct for Tomcat 9, with two refinements:
  - It affects POST bodies only. GET query strings are decoded as UTF-8 by default [E9].
  - It is specific to Tomcat 9 and earlier. Tomcat 10+ sets UTF-8 request encoding in its default `conf/web.xml` [E7].
- **Review H3.** Its "depends on the MySQL server's settings" can now be made precise:
  - With Connector/J 8.0.25 or earlier, the connection charset follows `character_set_server`, which is `utf8mb4` by default on MySQL 8.x [E21][E18].
  - Before 8.0.23, an unrecognised server time zone prevents connecting at all [E20].
- **Review §5,** "CSS was only checked for external references (there are none)". This is true of the two CSS files. However, every page loads Google Fonts through the `style.html` prelude (`style.html:1-3`). `doc/features.md` already notes this.
- **`doc/arch.md` §1,** "Java 8, Servlet 3.1, JSP 2.3 + JSTL". These are the declared levels. The code needs only:
  - Servlet 3.0, and only for the descriptor; the Java code calls Servlet 2.x methods;
  - JSP 2.1 and EL 2.1 (section 2.2).

  JSP 2.3 appears only as the version of a `provided` API jar.
- **`doc/features.md` §8,** "Maven, Java, Tomcat and MySQL are not installed here". A JDK is present: Temurin 25.0.4.1 inside the VS Code Java extension, just not on PATH.
- No other statement about the stack in `CLAUDE.md`, `doc/arch.md`, `doc/review.md` or `doc/features.md` was found to be wrong.

## 7. Not verified

- **Nothing was deployed or run.** These are therefore inferred:
  - container start-up and JSP compilation;
  - the class-loading outcome on Tomcat 9 and on Tomcat 10+;
  - which EL implementation is chosen;
  - the response charsets;
  - every "runs on" cell in section 3.
- **The WAR was not built.** Its content is derived from the IDE's resolved classpath and Maven's scope rules, not from a listing of `WEB-INF/lib`.
- **Untested server combinations.** Connector/J 8.0.16 was not tested against MySQL 8.4, 9.7, 26.x or MariaDB, and MySQL does not document those combinations.
- **Tomcat details.** How Tomcat 7 handles a 3.1 descriptor, and the exact manager role that `tomcat7:deploy` needs.
- **MySQL details.** MySQL 5.7's default character set, and MySQL 5.6's end-of-life date.
- **Maven defaults.** Which Maven release binds which default plugin versions. Only the versions m2e resolved here were observed.
- **Jetty.** The `groupId` of the Jetty `ee8` Maven plugin (inferred from the documented `ee11` pattern), and whether its JSP support works for this app.
- **Sources that refused the request (HTTP 403):**
  - Oracle's Java SE support roadmap. JDK support dates here are Eclipse Temurin's only.
  - Two Oracle blog posts on MySQL's release model. MySQL facts come from the MySQL reference manual and the EOL notice instead.
- **Docker init behaviour.** Whether the MySQL image's init step stops at the first SQL error. This is expected given review F1, but was not checked.
- **Google Fonts.** Licensing and privacy implications were not assessed.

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
