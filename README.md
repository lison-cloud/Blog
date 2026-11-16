# Blog Web Application

A Java servlet/JSP blog (WAR) backed by MySQL. The application is unfinished; `doc/plan.md` describes the state and the plan.

## Build and run

You need a JDK 9 or newer (the code is compiled for Java 8 with `--release 8`; the build was verified with JDK 25). Maven is not needed: the wrapper downloads Maven 3.9.16 on first use. On Windows use `mvnw.cmd` instead of `./mvnw`.

```bash
./mvnw clean verify        # compile, run the tests, build target/blog.war
./mvnw test                # tests only
./mvnw dependency:tree     # show the resolved dependencies
```

### Database

The application connects to `jdbc:mysql://localhost/blog` as `root`/`root` (`src/main/resources/db.properties`).

```bash
docker compose up -d db    # MySQL 8.4 on 127.0.0.1:3306, loads create.sql on first start
docker compose down -v     # remove the container and its data, to load create.sql again
```

`compose.yaml` has not been tested yet. Without Docker, load the schema into your own MySQL with `mysql -u root -p < src/main/resources/create.sql`.

`create.sql` drops and recreates the `blog` database and loads development seed data: four posts, a few comments and six accounts. The accounts are listed at the top of the script; every password is the login followed by `-dev` (for example `admin` / `admin-dev`). They are for local development only.

### Run locally

```bash
./mvnw verify cargo:run    # Tomcat 9.0.123 at http://localhost:8080/blog/
```

Stop it with Ctrl-C. The first run downloads Tomcat from Maven Central into `target/cargo`. The context path must be `/blog`, because the application hardcodes it in its redirects.

### Deploy to an existing Tomcat

`./mvnw tomcat7:redeploy` (or `tomcat7:deploy`) uploads the WAR through the Tomcat manager at `http://localhost:8080/manager/text` under `/blog`. The manager user needs the `manager-script` role, and its credentials go in `~/.m2/settings.xml`, not in the POM:

```xml
<settings>
  <servers>
    <server>
      <id>tomcatserver</id>
      <username>your-manager-user</username>
      <password>your-manager-password</password>
    </server>
  </servers>
</settings>
```

Do not use `tomcat7:run`: it starts an embedded Tomcat 7.
