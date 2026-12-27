package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class SqlStatementsTest {

    @Test
    void testSimpleStatements() {
        assertEquals(List.of("SELECT 1", "SELECT 2"), SqlStatements.split("SELECT 1; SELECT 2;"));
    }

    @Test
    void testTrailingTextWithoutSemicolonIsAStatement() {
        assertEquals(List.of("SELECT 1", "SELECT 2"), SqlStatements.split("SELECT 1; SELECT 2\n"));
    }

    @Test
    void testSemicolonInsideSingleQuotedString() {
        assertEquals(List.of("SELECT 'a;b'"), SqlStatements.split("SELECT 'a;b';"));
    }

    @Test
    void testBackslashEscapedQuote() {
        // SQL: SELECT 'a\';b'; — the escaped quote does not end the string
        assertEquals(List.of("SELECT 'a\\';b'"), SqlStatements.split("SELECT 'a\\';b';"));
    }

    @Test
    void testDoubledQuote() {
        assertEquals(List.of("SELECT 'it''s; fine'"), SqlStatements.split("SELECT 'it''s; fine';"));
    }

    @Test
    void testBackslashBeforeTheClosingQuote() {
        // SQL: SELECT 'a\\'; SELECT 2; — an escaped backslash, then the string ends
        assertEquals(List.of("SELECT 'a\\\\'", "SELECT 2"), SqlStatements.split("SELECT 'a\\\\'; SELECT 2;"));
    }

    @Test
    void testSemicolonInsideDoubleQuotedString() {
        assertEquals(List.of("SELECT \"a;\"\"b\""), SqlStatements.split("SELECT \"a;\"\"b\";"));
    }

    @Test
    void testSemicolonInsideBackticks() {
        assertEquals(List.of("SELECT `a;``b`"), SqlStatements.split("SELECT `a;``b`;"));
    }

    @Test
    void testBackslashIsNoEscapeInBackticks() {
        assertEquals(List.of("SELECT `a\\`", "SELECT 2"), SqlStatements.split("SELECT `a\\`; SELECT 2;"));
    }

    @Test
    void testSemicolonsInComments() {
        String script = "SELECT 1 -- one; two\n;\n# three; four\nSELECT 2 /* five; six */;";
        assertEquals(List.of("SELECT 1 -- one; two", "SELECT 2 /* five; six */"), SqlStatements.split(script));
    }

    @Test
    void testDashesWithoutASpaceAreNoComment() {
        assertEquals(List.of("SELECT 1--1", "SELECT 2"), SqlStatements.split("SELECT 1--1; SELECT 2;"));
    }

    @Test
    void testDashCommentAtTheEndOfTheScript() {
        assertEquals(List.of("SELECT 1"), SqlStatements.split("SELECT 1; --"));
    }

    @Test
    void testLeadingCommentsAreDroppedAndInnerOnesKept() {
        String script = "-- the table\n/* plain */ # hash\nCREATE TABLE t (\n    -- a column\n    c INT\n);";
        assertEquals(List.of("CREATE TABLE t (\n    -- a column\n    c INT\n)"), SqlStatements.split(script));
    }

    @Test
    void testVersionedCommentIsKept() {
        assertEquals(List.of("/*!40101 SET NAMES utf8mb4 */"), SqlStatements.split("/*!40101 SET NAMES utf8mb4 */;"));
    }

    @Test
    void testOnlyCommentsAndBlanksGiveNothing() {
        assertTrue(SqlStatements.split("-- comment\n\n# comment\n/* a; b */\n").isEmpty());
        assertTrue(SqlStatements.split("").isEmpty());
    }

    @Test
    void testEmptyStatementsAreSkipped() {
        assertEquals(List.of("SELECT 1"), SqlStatements.split(";; SELECT 1 ;\n;"));
    }

    @Test
    void testCrLfLineEndings() {
        assertEquals(List.of("SELECT 1", "SELECT 2"), SqlStatements.split("-- x\r\nSELECT 1;\r\nSELECT 2;\r\n"));
    }

    @Test
    void testCyrillicText() {
        assertEquals(List.of("INSERT INTO t VALUES ('Привет; мир')"),
                SqlStatements.split("INSERT INTO t VALUES ('Привет; мир');"));
    }

    @Test
    void testATrickyScript() {
        String script = "/* header; */\n"
                + "INSERT INTO post (p_title, p_content) VALUES ('a;b', 'WS-\\\\*; it\\'s \"q;\" `n;`'); -- done;\n"
                + "SELECT `we;ird``name` FROM t WHERE x = \"y'';\" # end;\n"
                + ";";
        assertEquals(List.of("INSERT INTO post (p_title, p_content) VALUES ('a;b', 'WS-\\\\*; it\\'s \"q;\" `n;`')",
                "SELECT `we;ird``name` FROM t WHERE x = \"y'';\" # end;"), SqlStatements.split(script));
    }

    @Test
    void testUnterminatedStringNamesItsLine() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> SqlStatements.split("SELECT 1;\nSELECT 'text;\n"));
        assertEquals("unterminated string at line 2", e.getMessage());
    }

    @Test
    void testUnterminatedQuotedNameNamesItsLine() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> SqlStatements.split("\n\nSELECT `text;"));
        assertEquals("unterminated quoted name at line 3", e.getMessage());
    }

    @Test
    void testUnterminatedCommentNamesItsLine() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> SqlStatements.split("SELECT 1 /* text;"));
        assertEquals("unterminated comment at line 1", e.getMessage());
    }

    @Test
    void testDelimiterIsRefused() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> SqlStatements.split("SELECT 1;\ndelimiter //\n"));
        assertTrue(e.getMessage().endsWith("line 2"), e.getMessage());
    }

    @Test
    void testAWordStartingWithDelimiterIsNotTheCommand() {
        assertEquals(List.of("DELIMITERS"), SqlStatements.split("DELIMITERS;"));
    }

    @Test
    void testTheMigrationsSplit() {
        // the released scripts are what the runner sends; their statement counts are known
        assertEquals(15, SqlStatements.split(MigrationScripts.read("db/migrations/V001__schema.sql")).size());
        assertEquals(1, SqlStatements.split(MigrationScripts.read("db/migrations/V002__grants.sql")).size());
    }

}
