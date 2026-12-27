package by.bsuir.blog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The real {@code log4j2.xml} and {@code log4j2-migrate.xml}: JSON lines for Cloud Logging when
 * {@code K_SERVICE} (a Cloud Run service) or {@code CLOUD_RUN_JOB} (a Cloud Run job) is set, the
 * readable logs otherwise. Log4j's {@code EnvironmentArbiter} reads the process environment, which a
 * test cannot change, and a configuration is read once per process, so each case runs
 * {@link Writer} in a JVM of its own with the test class path and the environment it needs; nothing
 * leaks into the other tests.
 */
class LogConfigTest {

    /** Every kind of character a JSON string must escape, and some it must keep as they are */
    static final String TRICKY = "Привет, \"quoted\" back\\slash /slash\nnew line\r\ttab \u0001\u001f\u007f "
            + "\u2028 € 😀 end";
    static final String EXCEPTION_TEXT = "bad \"value\"\nsecond line";
    static final String THREAD = "worker \"1\"\\";

    private static final Set<String> FIELDS = Set.of("severity", "time", "message", "logger", "thread");
    private static final Pattern TIME = Pattern.compile("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z");

    @TempDir
    Path catalinaBase;

    @Test
    void testInCloudRunTheApplicationWritesOneJsonObjectPerLine() throws Exception {
        List<String> lines = run("log4j2.xml", "K_SERVICE", "by.bsuir.blog.service.Example");

        List<Map<String, String>> entries = parseAll(lines);
        assertEquals(4, entries.size(), "INFO and ERROR of the application, WARN and ERROR of a library: " + lines);
        checkEntries(entries, "by.bsuir.blog.service.Example");
        assertFalse(Files.exists(this.catalinaBase.resolve("logs")), "no file in Cloud Run");
    }

    @Test
    void testElsewhereTheApplicationKeepsItsFileLog() throws Exception {
        List<String> lines = run("log4j2.xml", null, "by.bsuir.blog.service.Example");

        assertFalse(lines.isEmpty());
        for (String line : lines) {
            assertFalse(line.startsWith("{"), "plain text on the console: " + line);
        }
        Path file = this.catalinaBase.resolve("logs").resolve("blog.log");
        assertTrue(Files.exists(file), "the file appender is chosen");
        String log = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(log.contains("INFO  by.bsuir.blog.service.Example"), log);
        assertTrue(log.contains(TRICKY), log);
        assertFalse(log.contains("library warning"), "only the application's lines go to the file");
    }

    @Test
    void testInACloudRunJobTheMigrationRunnerWritesJsonLines() throws Exception {
        List<String> lines = run("log4j2-migrate.xml", "CLOUD_RUN_JOB", "by.bsuir.blog.migrate.Example");

        List<Map<String, String>> entries = parseAll(lines);
        assertEquals(4, entries.size(), lines.toString());
        checkEntries(entries, "by.bsuir.blog.migrate.Example");
    }

    @Test
    void testElsewhereTheMigrationRunnerWritesPlainLines() throws Exception {
        List<String> lines = run("log4j2-migrate.xml", null, "by.bsuir.blog.migrate.Example");

        assertTrue(lines.get(0).matches("\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z INFO  Привет.*"),
                lines.get(0));
        assertFalse(Files.exists(this.catalinaBase.resolve("logs")));
    }

    @Test
    void testTheJsonCheckerRefusesWhatIsNotJson() {
        for (String bad : List.of("", "{", "{\"a\":\"b\"} x", "{\"a\":\"b\nc\"}", "{\"a\":\"\\x\"}", "{\"a\":b}",
                "{\"a\":\"\\u12\"}", "{\"a\":\"b\",}", "{'a':\"b\"}")) {
            try {
                Json.parseObject(bad);
                fail("accepted " + bad);
            } catch (IllegalArgumentException expected) {
                // refused
            }
        }
        assertEquals(Map.of("a", "b\n\"\u00e9"), Json.parseObject(" {\"a\" : \"b\\n\\\"\\u00E9\"} "));
    }

    /** The four entries {@link Writer} leaves, in order: INFO, ERROR with a trace, library WARN and ERROR */
    private static void checkEntries(List<Map<String, String>> entries, String logger) {
        for (Map<String, String> entry : entries) {
            assertEquals(FIELDS, entry.keySet(), entry.toString());
            assertTrue(TIME.matcher(entry.get("time")).matches(), entry.get("time"));
            Instant.parse(entry.get("time"));
            assertEquals(THREAD, entry.get("thread"));
        }

        Map<String, String> info = entries.get(0);
        assertEquals("INFO", info.get("severity"));
        assertEquals(logger, info.get("logger"));
        assertEquals(TRICKY, info.get("message"), "every character comes back as it was logged");

        Map<String, String> error = entries.get(1);
        assertEquals("ERROR", error.get("severity"));
        String message = error.get("message");
        assertTrue(message.startsWith("it failed\njava.lang.IllegalStateException: " + EXCEPTION_TEXT + "\n\tat "),
                message);
        assertTrue(message.contains("\nCaused by: java.io.IOException: cause"), message);

        assertEquals("WARNING", entries.get(2).get("severity"), "Cloud Logging's name for WARN");
        assertEquals("org.example.Library", entries.get(2).get("logger"));
        assertEquals("library warning", entries.get(2).get("message"), "no line break without a trace");
        assertEquals("CRITICAL", entries.get(3).get("severity"), "Cloud Logging's name for FATAL");
    }

    private static List<Map<String, String>> parseAll(List<String> lines) {
        List<Map<String, String>> entries = new ArrayList<>();
        for (String line : lines) {
            entries.add(Json.parseObject(line));
        }
        return entries;
    }

    /**
     * Runs {@link Writer} with the configuration file and, when {@code variable} is not null, that
     * environment variable set
     *
     * @return its standard output's lines
     */
    private List<String> run(String configuration, String variable, String logger)
            throws IOException, InterruptedException {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        ProcessBuilder builder = new ProcessBuilder(java.toString(), "-cp", System.getProperty("java.class.path"),
                "-Dlog4j2.configurationFile=" + configuration, "-Dcatalina.base=" + this.catalinaBase,
                "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", Writer.class.getName(), logger);
        builder.environment().remove("K_SERVICE");
        builder.environment().remove("CLOUD_RUN_JOB");
        if (variable != null) {
            builder.environment().put(variable, "blog");
        }
        builder.redirectError(ProcessBuilder.Redirect.INHERIT);
        Process process = builder.start();
        byte[] output;
        try (InputStream out = process.getInputStream()) {
            output = out.readAllBytes();
        }
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "the writer ends");
        assertEquals(0, process.exitValue());
        String text = new String(output, StandardCharsets.UTF_8);
        assertTrue(text.isEmpty() || text.endsWith("\n"), "whole lines: " + text);
        return text.isEmpty() ? List.of() : List.of(text.split("\n"));
    }

    /** Logs the entries the tests expect, in a JVM of its own */
    static final class Writer {

        private Writer() {
        }

        public static void main(String[] args) {
            Thread.currentThread().setName(THREAD);
            org.apache.logging.log4j.Logger application = LogManager.getLogger(args[0]);
            org.apache.logging.log4j.Logger library = LogManager.getLogger("org.example.Library");
            application.debug("not logged: below INFO");
            application.info(TRICKY);
            application.error("it failed", new IllegalStateException(EXCEPTION_TEXT, new IOException("cause")));
            library.info("not logged: libraries only from WARN");
            library.warn("library warning");
            library.fatal("library failure");
            LogManager.shutdown();
        }
    }

    /**
     * A strict JSON reader (RFC 8259) for one object per line: values may be any JSON value, and
     * those that are strings are returned (the log's fields are all strings)
     */
    static final class Json {

        private final String text;
        private int at;

        private Json(String text) {
            this.text = text;
        }

        /** The object's string members, in order; anything that is not exactly one JSON object is refused */
        static Map<String, String> parseObject(String text) {
            Json json = new Json(text);
            json.space();
            Map<String, String> object = json.object();
            json.space();
            if (json.at != text.length()) {
                throw json.error("text after the object");
            }
            return object;
        }

        private Map<String, String> object() {
            expect('{');
            Map<String, String> members = new LinkedHashMap<>();
            space();
            if (peek() == '}') {
                this.at++;
                return members;
            }
            while (true) {
                space();
                String name = string();
                space();
                expect(':');
                space();
                Object value = value();
                if (members.containsKey(name)) {
                    throw error("member " + name + " twice");
                }
                members.put(name, value instanceof String s ? s : String.valueOf(value));
                space();
                char c = next();
                if (c == '}') {
                    return members;
                }
                if (c != ',') {
                    throw error("expected , or }");
                }
            }
        }

        private Object value() {
            char c = peek();
            if (c == '"') {
                return string();
            }
            if (c == '{') {
                return object();
            }
            if (c == '[') {
                this.at++;
                space();
                if (peek() == ']') {
                    this.at++;
                    return "[]";
                }
                while (true) {
                    space();
                    value();
                    space();
                    char d = next();
                    if (d == ']') {
                        return "[...]";
                    }
                    if (d != ',') {
                        throw error("expected , or ]");
                    }
                }
            }
            for (String literal : List.of("true", "false", "null")) {
                if (this.text.startsWith(literal, this.at)) {
                    this.at += literal.length();
                    return literal;
                }
            }
            java.util.regex.Matcher number = Pattern.compile("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?")
                    .matcher(this.text).region(this.at, this.text.length());
            if (number.lookingAt()) {
                this.at = number.end();
                return number.group();
            }
            throw error("no value");
        }

        private String string() {
            expect('"');
            StringBuilder s = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') {
                    return s.toString();
                }
                if (c < 0x20) {
                    throw error("unescaped control character");
                }
                if (c != '\\') {
                    s.append(c);
                    continue;
                }
                char e = next();
                switch (e) {
                    case '"', '\\', '/' -> s.append(e);
                    case 'b' -> s.append('\b');
                    case 'f' -> s.append('\f');
                    case 'n' -> s.append('\n');
                    case 'r' -> s.append('\r');
                    case 't' -> s.append('\t');
                    case 'u' -> {
                        if (this.at + 4 > this.text.length()
                                || !this.text.substring(this.at, this.at + 4).matches("[0-9a-fA-F]{4}")) {
                            throw error("bad \\u escape");
                        }
                        s.append((char) Integer.parseInt(this.text.substring(this.at, this.at + 4), 16));
                        this.at += 4;
                    }
                    default -> throw error("bad escape \\" + e);
                }
            }
        }

        private void space() {
            while (this.at < this.text.length() && " \t\n\r".indexOf(this.text.charAt(this.at)) >= 0) {
                this.at++;
            }
        }

        private char peek() {
            if (this.at >= this.text.length()) {
                throw error("unexpected end");
            }
            return this.text.charAt(this.at);
        }

        private char next() {
            char c = peek();
            this.at++;
            return c;
        }

        private void expect(char c) {
            if (next() != c) {
                throw error("expected " + c);
            }
        }

        private IllegalArgumentException error(String what) {
            return new IllegalArgumentException(what + " at " + this.at + " in " + this.text);
        }
    }

}
