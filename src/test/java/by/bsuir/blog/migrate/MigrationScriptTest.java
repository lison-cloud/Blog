package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MigrationScriptTest {

    @Test
    void testTheNameGivesNumberAndDescription() {
        MigrationScript script = MigrationScript.of("V012__add_post_summary.sql", "SELECT 1;");
        assertEquals(12, script.version());
        assertEquals("add post summary", script.description());
        assertEquals("V012__add_post_summary.sql", script.fileName());
        assertEquals("V012__add_post_summary.sql", script.toString());
    }

    @Test
    void testOtherNamesAreRefused() {
        for (String name : new String[] { "V1__schema.sql", "V0001__schema.sql", "V001_schema.sql", "V001__.sql",
                "V001__schema.SQL", "v001__schema.sql", "V001__two__parts.sql", "V001__schema_.sql",
                "V001__sch-ema.sql", "V000__zero.sql", "README.md", "V001__schema.sql~" }) {
            assertThrows(IllegalArgumentException.class, () -> MigrationScript.of(name, ""), name);
        }
    }

    @Test
    void testTheChecksumIsTheSha256OfTheText() {
        // sha256("abc"), FIPS 180-2's example
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", MigrationScript.checksum("abc"));
        // e3b0... is the SHA-256 of nothing
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", MigrationScript.checksum(""));
    }

    @Test
    void testTheChecksumIgnoresCarriageReturns() {
        assertEquals(MigrationScript.checksum("SELECT 1;\nSELECT 2;\n"),
                MigrationScript.checksum("SELECT 1;\r\nSELECT 2;\r\n"));
    }

    @Test
    void testTheChecksumIsOfUtf8() {
        // the bytes of "й" in UTF-8 are D0 B9
        assertEquals(MigrationScript.checksum(new String(new byte[] { (byte) 0xD0, (byte) 0xB9 },
                java.nio.charset.StandardCharsets.UTF_8)), MigrationScript.checksum("й"));
    }

}
