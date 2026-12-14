-- The migration runner's own table (by.bsuir.blog.migrate.Migrator creates it when it is missing;
-- src/main/sql/docker-init.sh too, before it applies the migrations for the development database).
-- One row per migration script, written before the script runs: sv_success stays 0 until every
-- statement of the script has run, so a failed or interrupted script leaves a row that stops the
-- next run (MySQL commits DDL at once, so a half-run script cannot be rolled back).
CREATE TABLE IF NOT EXISTS schema_version (
    -- the script's number, 1 for V001__schema.sql
    sv_version INT UNSIGNED NOT NULL PRIMARY KEY,
    -- the rest of its file name, underscores as spaces: 'schema'
    sv_description VARCHAR(200) NOT NULL,
    sv_script VARCHAR(255) NOT NULL,
    -- SHA-256 of the script (carriage returns left out), in lower-case hexadecimal
    sv_checksum CHAR(64) CHARACTER SET ascii NOT NULL,
    -- when the script started, UTC
    sv_appliedAt DATETIME NOT NULL,
    sv_durationMillis BIGINT UNSIGNED NOT NULL,
    sv_success BOOLEAN NOT NULL
) ENGINE = InnoDB;
