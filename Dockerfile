# The blog's container image: Tomcat 11.0.29 on a Java 17 JRE serving the WAR at the root context,
# for Cloud Run (doc/cloud-plan.md, phase B item 11) and the Compose profile "app" (compose.yaml).
#
#   docker build -t blog .
#   docker run --rm -p 127.0.0.1:8081:8080 -e BLOG_DB_URL=... -e BLOG_DB_PASSWORD=... blog
#
# The same image runs the migration runner from the unpacked WAR (the Cloud Run job, compose's
# `migrate`):
#
#   java -cp '/usr/local/tomcat/webapps/ROOT/WEB-INF/classes:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*' by.bsuir.blog.migrate.Migrate
#
# Both base images are pinned by the digest of their multi-platform index, so a rebuild gets the
# same bytes; to update one, look up the new digest (`docker buildx imagetools inspect <tag>`) and
# change the tag in the comment with it. No `# syntax=` line: the Dockerfile frontend built into
# Docker Engine's BuildKit is used, so no unpinned frontend image is pulled.

# --- Build: the WAR, with the Maven wrapper, on the JDK the runtime's JRE matches --------------
# eclipse-temurin:17.0.21.1_2-jdk (Ubuntu 26.04), 2026-12-02
FROM eclipse-temurin@sha256:1d0ac6d98a063ae0e3971141faa815077dbf7a76aff7759fd1123d7256307ca9 AS build
# The wrapper (distributionType=only-script) needs unzip, or it fetches the .tar.gz and fails its
# SHA-256 check
RUN apt-get update \
 && apt-get install -y --no-install-recommends unzip \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /src
# Maven and the dependencies first, in a layer of their own: it is rebuilt only when the POM or the
# wrapper changes, not for every change of the code
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline
# The tests run in CI's other jobs; here only the WAR is built
COPY src/main src/main
RUN ./mvnw -B -q -o -Dmaven.test.skip=true package \
 && mkdir /webapp \
 && cd /webapp \
 && jar xf /src/target/blog.war

# --- Run -----------------------------------------------------------------------------------------
# tomcat:11.0.29-jre17-temurin (Ubuntu 26.04, Temurin 17.0.21.1+2), 2026-12-02
FROM tomcat@sha256:06c71d68418e665f5e5628d60857eac5dcb43794d32dc2463a1d49244e5d95a7

# Edits of the image's conf/server.xml, each checked afterwards so that a changed base image fails
# the build instead of silently keeping the default:
# 1. <Server port="-1">: no shutdown port. The container stops on SIGTERM (Cloud Run, docker stop),
#    and a port that accepts "SHUTDOWN" from localhost is one more thing to defend.
# 2. <Host unpackWARs="false" autoDeploy="false">: the image is immutable. The application is
#    already unpacked in webapps/ROOT and deployed once at startup (deployOnStartup, the default);
#    nothing watches appBase for changes.
# 3. The AccessLogValve is removed: it writes a file inside the container, which Cloud Run loses,
#    and Cloud Run logs every request itself (the Compose proxy logs them locally).
# 4. An ErrorReportValve with showReport="false" and showServerInfo="false": the pages Tomcat makes
#    itself, before the application (a malformed request's 400, for example), show the status only,
#    without Tomcat's version or an exception's message. The application's own errors have their
#    pages in web.xml.
# Then:
# - Tomcat's default applications (manager, host-manager, docs, examples, ROOT) are removed:
#   webapps.dist holds them in this image, and webapps is empty.
# - conf/Catalina/localhost exists, so Tomcat need not create it at startup (it would log an error
#   when it could not, as user blog).
# - The user blog (uid and gid 10001, no home, no shell) owns only what Tomcat writes: logs (the
#   application's blog.log when K_SERVICE is unset), temp and work (compiled JSPs). Everything
#   else, the application included, belongs to root and is read-only for Tomcat, so the image also
#   runs with a read-only root file system and tmpfs on those three directories (compose.yaml).
RUN set -eux; \
    sed -i \
        -e 's|<Server port="8005" shutdown="SHUTDOWN">|<Server port="-1" shutdown="SHUTDOWN">|' \
        -e 's|unpackWARs="true" autoDeploy="true">|unpackWARs="false" autoDeploy="false">|' \
        -e '/<Valve className="org.apache.catalina.valves.AccessLogValve"/,/\/>/d' \
        -e 's|^\( *\)</Host>|\1  <Valve className="org.apache.catalina.valves.ErrorReportValve" showReport="false" showServerInfo="false" />\n\1</Host>|' \
        conf/server.xml; \
    grep -q '<Server port="-1"' conf/server.xml; \
    grep -q 'unpackWARs="false" autoDeploy="false"' conf/server.xml; \
    ! grep -q 'AccessLogValve' conf/server.xml; \
    test "$(grep -c 'ErrorReportValve" showReport="false" showServerInfo="false"' conf/server.xml)" = 1; \
    rm -rf webapps.dist webapps/*; \
    mkdir -p conf/Catalina/localhost; \
    groupadd --system --gid 10001 blog; \
    useradd --system --uid 10001 --gid 10001 --no-create-home --home-dir /nonexistent \
        --shell /usr/sbin/nologin blog; \
    chown -R blog:blog logs temp work

# Tomcat's own log (JULI): only the console, one line per record (OneLineFormatter: time, level,
# thread, logger, message; a stack trace follows on its own lines), and no file handlers, whose
# files a Cloud Run container would lose. The image's file replaced as a whole: it routed the
# messages of [localhost] (a listener's failure, for example) to a file only. The application's
# Log4j writes JSON lines to standard output itself when K_SERVICE is set.
COPY <<EOF conf/logging.properties
handlers = java.util.logging.ConsoleHandler
.handlers = java.util.logging.ConsoleHandler
.level = INFO
java.util.logging.ConsoleHandler.level = ALL
java.util.logging.ConsoleHandler.formatter = org.apache.juli.OneLineFormatter
java.util.logging.ConsoleHandler.encoding = UTF-8
EOF

# The application, unpacked, as the root context: the cloud serves it at /
COPY --from=build /webapp webapps/ROOT

# For a 1 GiB Cloud Run instance with 1 vCPU:
# - MaxRAMPercentage=70: at most about 700 MiB of heap, which leaves about 300 MiB for metaspace,
#   the code cache, thread stacks, the JDBC driver's buffers and the in-memory file system Cloud
#   Run counts against the same limit (temp, work);
# - UseSerialGC: one vCPU gains nothing from a parallel collector (the JVM would pick Serial by
#   itself below 2 CPUs or 1792 MiB; stated so a larger instance does not change it silently);
# - ExitOnOutOfMemoryError: an instance out of heap stops, and Cloud Run starts a new one, instead
#   of limping on;
# - file.encoding=UTF-8: the default since Java 18, stated for 17;
# - PROPERTY_SOURCE=...EnvironmentPropertySource: Tomcat fills ${BLOG_TRUSTED_PROXIES:-} in the
#   application's META-INF/context.xml from the environment.
# The migration runner (plain `java`) does not read JAVA_OPTS; its defaults are enough for one
# connection.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Dorg.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource"

USER 10001:10001
# Cloud Run's default PORT; Tomcat's connector listens there and does not read PORT
EXPOSE 8080
# catalina.sh run execs java in the foreground, so SIGTERM reaches Tomcat, which stops the
# application (the pool closes) and exits
CMD ["catalina.sh", "run"]
