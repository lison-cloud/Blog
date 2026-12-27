package by.bsuir.blog.migrate;

import java.util.Optional;

/**
 * Reads one string member of a JSON object, such as {@code access_token} of the metadata server's
 * answer {@code {"access_token":"ya29...","expires_in":3599,"token_type":"Bearer"}}, without a JSON
 * library. It walks the object's members in order, skipping the values of the others (strings,
 * numbers, literals, nested objects and arrays), so a name that appears inside another value is not
 * mistaken for the member; it decodes the escapes of the value ({@code \" \\ \/ \b \f \n \r \t} and
 * {@code \}{@code uXXXX}). Anything that is not a well-formed object up to the member is refused.
 */
public final class JsonStrings {

    private final String json;
    private int position;

    private JsonStrings(String json) {
        this.json = json;
    }

    /**
     * The string value of the top-level member {@code name}
     *
     * @return empty when the object has no such member, or its value is not a string
     * @throws IllegalArgumentException when the text is not a JSON object
     */
    public static Optional<String> member(String json, String name) {
        return new JsonStrings(json).find(name);
    }

    private Optional<String> find(String name) {
        skipWhitespace();
        expect('{');
        skipWhitespace();
        if (peek() == '}') {
            return Optional.empty();
        }
        while (true) {
            skipWhitespace();
            String key = string();
            skipWhitespace();
            expect(':');
            skipWhitespace();
            if (key.equals(name)) {
                return peek() == '"' ? Optional.of(string()) : Optional.empty();
            }
            skipValue();
            skipWhitespace();
            char next = next();
            if (next == '}') {
                return Optional.empty();
            }
            if (next != ',') {
                throw error("',' or '}' expected");
            }
        }
    }

    private void skipValue() {
        char c = peek();
        if (c == '"') {
            string();
        } else if (c == '{' || c == '[') {
            skipNested();
        } else {
            int start = this.position;
            while (this.position < this.json.length() && "-+.0123456789eEtrufalsn".indexOf(peek()) >= 0) {
                this.position++;
            }
            if (this.position == start) {
                throw error("a value expected");
            }
        }
    }

    /** Skips an object or array, minding the strings in it */
    private void skipNested() {
        int depth = 0;
        do {
            char c = peek();
            if (c == '"') {
                string();
                continue;
            }
            if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
            }
            this.position++;
        } while (depth > 0);
    }

    private String string() {
        expect('"');
        StringBuilder value = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '"') {
                return value.toString();
            }
            if (c < ' ') {
                throw error("control character in a string");
            }
            if (c != '\\') {
                value.append(c);
                continue;
            }
            char escaped = next();
            switch (escaped) {
            case '"', '\\', '/' -> value.append(escaped);
            case 'b' -> value.append('\b');
            case 'f' -> value.append('\f');
            case 'n' -> value.append('\n');
            case 'r' -> value.append('\r');
            case 't' -> value.append('\t');
            case 'u' -> {
                if (this.position + 4 > this.json.length()) {
                    throw error("short \\u escape");
                }
                try {
                    value.append((char) Integer.parseInt(this.json.substring(this.position, this.position + 4), 16));
                } catch (NumberFormatException e) {
                    throw error("bad \\u escape");
                }
                this.position += 4;
            }
            default -> throw error("bad escape \\" + escaped);
            }
        }
    }

    private void skipWhitespace() {
        while (this.position < this.json.length() && " \t\r\n".indexOf(this.json.charAt(this.position)) >= 0) {
            this.position++;
        }
    }

    private void expect(char expected) {
        if (next() != expected) {
            throw error("'" + expected + "' expected");
        }
    }

    private char peek() {
        if (this.position >= this.json.length()) {
            throw error("unexpected end");
        }
        return this.json.charAt(this.position);
    }

    private char next() {
        char c = peek();
        this.position++;
        return c;
    }

    private IllegalArgumentException error(String what) {
        // the text may hold a token, so it is never part of the message
        return new IllegalArgumentException("not a JSON object: " + what + " at character " + this.position);
    }

}
