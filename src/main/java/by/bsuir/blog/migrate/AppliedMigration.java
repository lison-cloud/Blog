package by.bsuir.blog.migrate;

import java.time.LocalDateTime;

/**
 * A row of {@code schema_version}: a script the runner started on this database.
 *
 * @param version   the script's number
 * @param script    its file name then
 * @param checksum  its SHA-256 then ({@link MigrationScript#checksum(String)})
 * @param appliedAt when it started, UTC
 * @param success   whether every statement ran; false for a script that failed or was interrupted
 */
public record AppliedMigration(int version, String script, String checksum, LocalDateTime appliedAt,
        boolean success) {
}
