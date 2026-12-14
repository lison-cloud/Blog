package by.bsuir.blog.migrate;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits an SQL script into its statements at the semicolons that end them, the way the mysql
 * client does, so the runner can send them one by one and the driver needs no
 * {@code allowMultiQueries}.
 * <p>
 * A semicolon does not end a statement inside a string ({@code '...'} or {@code "..."}, where a
 * backslash escapes the next character and a doubled quote stands for one), a quoted name
 * ({@code `...`}, where a doubled backtick stands for one) or a comment ({@code -- } up to the end
 * of the line, the dash pair followed by a space, a tab or the line's end as MySQL requires;
 * {@code #} up to the end of the line; {@code /* ... *&#47;}, versioned {@code /*!...*&#47;} ones
 * included, which are kept in the statement for the server to read). A statement is returned
 * without the semicolon, starting at its first character that is not white space or a comment;
 * comments inside it are kept. Scripts of only comments give no statement, and text after the last
 * semicolon is a statement too.
 * <p>
 * Not supported, and refused where it can be seen: the client's {@code DELIMITER} command (so no
 * procedures or triggers with bodies); an unterminated string, quoted name or comment. The server's
 * {@code NO_BACKSLASH_ESCAPES} mode is not assumed.
 */
public final class SqlStatements {

    private SqlStatements() {
    }

    /**
     * @throws IllegalArgumentException for an unterminated string, quoted name or comment, or a
     *                                  {@code DELIMITER} command
     */
    public static List<String> split(String script) {
        List<String> statements = new ArrayList<>();
        int length = script.length();
        // where the current statement's first significant character is, or -1 before it
        int start = -1;
        int i = 0;
        while (i < length) {
            char c = script.charAt(i);
            if (c == '\'' || c == '"' || c == '`') {
                if (start < 0) {
                    start = i;
                }
                i = endOfQuoted(script, i);
            } else if (c == '#' || isDashComment(script, i)) {
                i = endOfLine(script, i);
            } else if (c == '/' && i + 1 < length && script.charAt(i + 1) == '*') {
                int end = script.indexOf("*/", i + 2);
                if (end < 0) {
                    throw new IllegalArgumentException("unterminated comment at " + position(script, i));
                }
                boolean versioned = i + 2 < length && script.charAt(i + 2) == '!';
                if (versioned && start < 0) {
                    start = i;
                }
                i = end + 2;
            } else if (c == ';') {
                if (start >= 0) {
                    statements.add(statement(script, start, i));
                }
                start = -1;
                i++;
            } else {
                if (start < 0 && !Character.isWhitespace(c)) {
                    start = i;
                    if (startsWithDelimiter(script, i)) {
                        throw new IllegalArgumentException(
                                "DELIMITER is a command of the mysql client, not SQL, at " + position(script, i));
                    }
                }
                i++;
            }
        }
        if (start >= 0) {
            statements.add(statement(script, start, length));
        }
        return statements;
    }

    private static String statement(String script, int start, int end) {
        return script.substring(start, end).strip();
    }

    /** The index just after the quote that closes the one at {@code open} */
    private static int endOfQuoted(String script, int open) {
        char quote = script.charAt(open);
        int i = open + 1;
        while (i < script.length()) {
            char c = script.charAt(i);
            if (c == '\\' && quote != '`') {
                i += 2;
            } else if (c == quote) {
                if (i + 1 < script.length() && script.charAt(i + 1) == quote) {
                    i += 2;
                } else {
                    return i + 1;
                }
            } else {
                i++;
            }
        }
        String what = quote == '`' ? "quoted name" : "string";
        throw new IllegalArgumentException("unterminated " + what + " at " + position(script, open));
    }

    /** {@code --} followed by a space, a control character or the end: MySQL's rule for the comment */
    private static boolean isDashComment(String script, int i) {
        if (!script.startsWith("--", i)) {
            return false;
        }
        return i + 2 >= script.length() || script.charAt(i + 2) <= ' ';
    }

    private static int endOfLine(String script, int i) {
        int end = script.indexOf('\n', i);
        return end < 0 ? script.length() : end + 1;
    }

    private static boolean startsWithDelimiter(String script, int i) {
        String word = "DELIMITER";
        return script.regionMatches(true, i, word, 0, word.length())
                && (i + word.length() == script.length() || Character.isWhitespace(script.charAt(i + word.length())));
    }

    /** "line 12" of the index, for messages */
    private static String position(String script, int index) {
        int line = 1;
        for (int i = 0; i < index; i++) {
            if (script.charAt(i) == '\n') {
                line++;
            }
        }
        return "line " + line;
    }

}
