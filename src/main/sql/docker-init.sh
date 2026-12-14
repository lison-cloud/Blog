# shellcheck shell=bash
# Builds the development database when compose.yaml's `db` starts on an empty volume. The MySQL
# image's entrypoint sources this file (it is mounted into /docker-entrypoint-initdb.d without the
# executable bit), so its function docker_process_sql runs each file as root on the temporary
# server, and `set -e` there stops the start at the first error.
#
# It does what a developer does by hand (README, "Database"), except that the migrations are run by
# the mysql client instead of the Java runner, which this image does not have:
#   1. create.sql: the empty database and the accounts blog and blog-migrate;
#   2. schema_version.sql, then every migration in order, each recorded in schema_version with the
#      SHA-256 the runner computes (carriage returns left out), so a later run of
#      by.bsuir.blog.migrate.Migrate against this database finds nothing to do;
#   3. seed-dev.sql.
# compose.yaml mounts src/main/sql at /blog/sql and src/main/resources/db at /blog/db.

if ! declare -F docker_process_sql > /dev/null; then
    echo "docker-init.sh: to be sourced by the mysql image's entrypoint" >&2
    return 1 2> /dev/null || exit 1
fi

blog_init() {
    local script name version description checksum
    docker_process_sql < /blog/sql/create.sql
    docker_process_sql --database=blog < /blog/db/schema_version.sql
    # V001__schema.sql, V002__grants.sql, ...: three digits, so the shell's order is the runner's
    for script in /blog/db/migrations/V[0-9][0-9][0-9]__*.sql; do
        name=${script##*/}
        version=$((10#${name:1:3}))
        description=${name#V[0-9][0-9][0-9]__}
        description=${description%.sql}
        description=${description//_/ }
        checksum=$(tr -d '\r' < "$script" | sha256sum | cut -d ' ' -f 1)
        mysql_note "blog: applying $name"
        docker_process_sql --database=blog < "$script"
        docker_process_sql --database=blog <<-EOSQL
			INSERT INTO schema_version (sv_version, sv_description, sv_script, sv_checksum,
			    sv_appliedAt, sv_durationMillis, sv_success)
			VALUES ($version, '$description', '$name', '$checksum', UTC_TIMESTAMP(), 0, TRUE);
		EOSQL
    done
    mysql_note "blog: loading seed-dev.sql"
    docker_process_sql < /blog/sql/seed-dev.sql
}

blog_init
unset -f blog_init
