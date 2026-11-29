# Blog Web Application

A Java servlet/JSP blog (WAR, Jakarta EE 11) for Tomcat 11, backed by MySQL. The application is unfinished; `doc/plan.md` describes the state and the plan.

## Build and run

You need a JDK 17 or newer (the code is compiled with `--release 17`, and Tomcat 11 needs Java 17; the build was verified with JDK 25). Maven is not needed: the wrapper downloads Maven 3.9.16 on first use. On Windows use `mvnw.cmd` instead of `./mvnw`.

```bash
./mvnw clean verify        # compile, run the unit tests, build target/blog.war
./mvnw clean verify -Pit   # also the integration tests against a throwaway MySQL in Docker
./mvnw test                # unit tests only
./mvnw dependency:tree     # show the resolved dependencies
```

### Database

The application needs MySQL 8.4 or later. The simplest way to get one is Docker Compose:

```bash
docker compose up -d db    # MySQL 8.4.13 on 127.0.0.1:3306, loads create.sql on first start
docker compose down -v     # remove the container and its data, to load create.sql again
```

This was verified on 2026-11-16 with Docker Engine 29.10.0 and Docker Compose v5.7.1: the image is pulled, the container becomes healthy in about ten seconds, `create.sql` runs on first start without errors, and after `docker compose down -v` the next `up` runs it again. Without Docker, load the schema into your own MySQL 8.4 with `mysql -u root -p < src/main/sql/create.sql`.

`create.sql` drops and recreates the `blog` database and loads development seed data: four posts, a few comments and six accounts. The accounts are listed at the top of the script; every password is the login followed by `-dev` (for example `admin` / `admin-dev`). The script also creates the database account the application uses, `blog` / `blog-dev`, which may only read and change rows in the `blog` schema. All of these are for local development only.

The connection settings are in `src/main/resources/db.properties`, and they are local development defaults: `jdbc:mysql://localhost:3306/blog` as `blog` / `blog-dev`. Any key can be overridden by an environment variable of the server process named `BLOG_DB_` followed by the key in upper case with underscores between words, which takes precedence over the file:

```bash
BLOG_DB_URL='jdbc:mysql://db.example.org:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8&connectTimeout=5000&socketTimeout=10000' \
BLOG_DB_USERNAME=blog BLOG_DB_PASSWORD='…' BLOG_DB_MAX_CONNECTIONS=20 \
./mvnw verify cargo:run
```

Give real credentials that way (on a standalone Tomcat, for example in `bin/setenv.sh`), never in `db.properties`. The application starts even if the database is not reachable yet; until it is, pages that need it show an error page, and it connects by itself once the database is up.

### Run locally

```bash
./mvnw verify cargo:run    # Tomcat 11.0.29 at http://localhost:8080/blog/
```

Stop it with Ctrl-C. The first run downloads Tomcat from Maven Central into `target/cargo`. The context path must be `/blog`, because the application hardcodes it in its redirects.

### Deploy to an existing Tomcat

The application runs on Tomcat 11 (Servlet 6.1, `jakarta.*`); it does not run on Tomcat 9 or older.

```bash
./mvnw package cargo:redeploy@manager    # or cargo:deploy@manager, cargo:undeploy@manager
```

uploads the WAR through the Tomcat manager at `http://localhost:8080/manager/text` under `/blog` (another manager: add `-Dtomcat.manager.url=https://host/manager/text`). The manager user needs the `manager-script` role, and its credentials go in `~/.m2/settings.xml`, not in the POM:

```xml
<settings>
  <servers>
    <server>
      <id>tomcatserver</id>
      <configuration>
        <cargo.remote.username>your-manager-user</cargo.remote.username>
        <cargo.remote.password>your-manager-password</cargo.remote.password>
      </configuration>
    </server>
  </servers>
</settings>
```
