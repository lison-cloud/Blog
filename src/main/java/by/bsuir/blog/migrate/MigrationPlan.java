package by.bsuir.blog.migrate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a run is to do, decided from the scripts of this build and the rows of
 * {@code schema_version}, without a database: the scripts not applied yet, in order, or a refusal.
 * <p>
 * It refuses, before anything is changed:
 * <ul>
 * <li>when a script failed or was interrupted (a row with {@code sv_success} 0): MySQL commits DDL
 * statement by statement, so the database may hold part of it, which a person must look at;</li>
 * <li>when an applied script has changed (another checksum): applied scripts are never edited, a
 * change is a new script;</li>
 * <li>when a script not applied yet has a lower number than one that was (it was added out of
 * order, e.g. on a branch merged late): renumber it above the highest applied one.</li>
 * </ul>
 * A row for a script this build does not have is only a warning: an older build (a rollback) runs
 * on a newer schema, which expand-then-contract allows.
 *
 * @param pending  the scripts to apply, by number
 * @param warnings what the runner should log as warnings
 */
public record MigrationPlan(List<MigrationScript> pending, List<String> warnings) {

    public MigrationPlan {
        pending = List.copyOf(pending);
        warnings = List.copyOf(warnings);
    }

    /**
     * @param scripts the build's scripts, by number
     * @param applied the rows of {@code schema_version}
     */
    public static MigrationPlan of(List<MigrationScript> scripts, List<AppliedMigration> applied)
            throws MigrationException {
        for (AppliedMigration row : applied) {
            if (!row.success()) {
                throw new MigrationException(String.format("%s failed or was interrupted (started %s UTC), so the "
                        + "database may hold part of it. Find out which of its statements took effect, undo them or "
                        + "finish the script by hand, then delete its row (DELETE FROM schema_version WHERE "
                        + "sv_version = %d) and run again; README, \"Migrations\"", row.script(), row.appliedAt(),
                        row.version()));
            }
        }

        Map<Integer, MigrationScript> byVersion = new HashMap<>();
        for (MigrationScript script : scripts) {
            byVersion.put(script.version(), script);
        }
        List<String> warnings = new ArrayList<>();
        int highestApplied = 0;
        for (AppliedMigration row : applied) {
            highestApplied = Math.max(highestApplied, row.version());
            MigrationScript script = byVersion.get(row.version());
            if (script == null) {
                warnings.add(String.format("%s was applied (%s UTC) but this build does not have it: an older "
                        + "build is running on a newer schema", row.script(), row.appliedAt()));
            } else if (!script.checksum().equals(row.checksum())) {
                throw new MigrationException(String.format("%s has changed since it was applied (%s UTC): checksum "
                        + "%s, applied %s. Applied scripts are never edited: restore it, and put the change in a "
                        + "new script", script, row.appliedAt(), script.checksum(), row.checksum()));
            } else if (!script.fileName().equals(row.script())) {
                warnings.add(String.format("%s was applied as %s; only its name has changed", script, row.script()));
            }
        }

        List<MigrationScript> pending = new ArrayList<>();
        for (MigrationScript script : scripts) {
            if (applied.stream().noneMatch(row -> row.version() == script.version())) {
                if (script.version() < highestApplied) {
                    throw new MigrationException(String.format("%s is not applied, but a script with a higher number "
                            + "is (V%03d): give it a number above V%03d", script, highestApplied, highestApplied));
                }
                pending.add(script);
            }
        }
        return new MigrationPlan(pending, warnings);
    }

}
