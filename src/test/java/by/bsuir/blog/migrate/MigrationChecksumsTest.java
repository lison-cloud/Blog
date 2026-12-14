package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/**
 * Guards the released migration scripts: a script that has run on a database is never edited,
 * because the runner refuses a changed one and the databases that ran the old text would differ
 * from the new ones. Every script of {@code db/migrations} has its checksum here.
 */
class MigrationChecksumsTest {

    /** The checksums of the scripts as released; a new script adds its line */
    private static final Map<String, String> RELEASED = new TreeMap<>(Map.of(
            "V001__schema.sql", "e501b3a3047ef5c868fa6cac55a2f63443e761b3fec3ef8ec998c7d6bb50ed6c",
            "V002__grants.sql", "ac01e44762c6d660e9026ef5c83263fd42cb8cbda1b76ddc4bbd5439aa7dc5d7"));

    @Test
    void testNoReleasedScriptHasChanged() throws MigrationException {
        List<MigrationScript> scripts = MigrationScripts.load();
        for (MigrationScript script : scripts) {
            String released = RELEASED.get(script.fileName());
            if (released == null) {
                fail(script + " is new: once it is final, add its checksum to RELEASED in MigrationChecksumsTest: \""
                        + script.fileName() + "\", \"" + script.checksum() + "\"");
            }
            if (!released.equals(script.checksum())) {
                fail(script + " has changed (checksum " + script.checksum() + ", released " + released + "). A "
                        + "script that may have run anywhere is never edited: restore it, and make the change a new "
                        + "script, V" + String.format("%03d", scripts.get(scripts.size() - 1).version() + 1)
                        + "__<what>.sql. Only a script that has never left your machine may be edited, with its "
                        + "checksum here.");
            }
        }
    }

    @Test
    void testNoReleasedScriptIsMissing() throws MigrationException {
        List<String> names = MigrationScripts.load().stream().map(MigrationScript::fileName).toList();
        assertEquals(List.copyOf(RELEASED.keySet()), names,
                "a released script was removed or renamed: databases have applied it, so it stays");
    }

}
