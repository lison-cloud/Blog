package by.bsuir.blog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Checks Blog-messages_en and Blog-messages_ru against each other and against the keys used in the
 * views and the Java code. A missing key renders as ???blog.key??? in the page.
 */
class MessageBundlesTest {

    private static final String EN = "Blog-messages_en.properties";
    private static final String RU = "Blog-messages_ru.properties";

    /** fmt:message key="blog.x" or key='blog.x'; keys taken from EL expressions are not checked */
    private static final Pattern VIEW_KEY = Pattern.compile("key\\s*=\\s*[\"'](blog\\.[A-Za-z]+)[\"']");
    /** a message key passed from Java code, e.g. as a request attribute */
    private static final Pattern JAVA_KEY = Pattern.compile("\"(blog\\.[A-Za-z]+)\"");

    private static byte[] read(String resource) throws IOException {
        try (InputStream in = MessageBundlesTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static Properties load(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = MessageBundlesTest.class.getClassLoader().getResourceAsStream(resource)) {
            // Properties.load(InputStream) always decodes ISO-8859-1, as Java 8 reads bundles
            properties.load(in);
        }
        return properties;
    }

    private static Set<String> keysUsedIn(Path root, String suffixes, Pattern pattern) throws IOException {
        Set<String> keys = new TreeSet<>();
        List<Path> files;
        try (Stream<Path> paths = Files.walk(root)) {
            files = paths.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().matches(".*\\.(" + suffixes + ")"))
                    .collect(Collectors.toList());
        }
        for (Path file : files) {
            Matcher m = pattern.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            while (m.find()) {
                keys.add(m.group(1));
            }
        }
        return keys;
    }

    @Test
    void testBundlesHaveTheSameKeys() throws IOException {
        assertEquals(new TreeSet<>(load(EN).stringPropertyNames()), new TreeSet<>(load(RU).stringPropertyNames()));
    }

    @Test
    void testBundlesAreAscii() throws IOException {
        for (String resource : new String[] { EN, RU }) {
            byte[] bytes = read(resource);
            for (int i = 0; i < bytes.length; i++) {
                assertTrue(bytes[i] >= 0, resource + ": non-ASCII byte at offset " + i + "; use a \\uXXXX escape");
            }
        }
    }

    @Test
    void testRussianTextSurvivesJava8Decoding() throws IOException {
        assertEquals("Войти", load(RU).getProperty("blog.login"));
    }

    @Test
    void testEveryKeyUsedExistsInBothBundles() throws IOException {
        Set<String> used = keysUsedIn(Paths.get("src", "main", "webapp"), "jsp|jspf|tag", VIEW_KEY);
        assertFalse(used.isEmpty(), "no keys found; is the working directory the project directory?");
        used.addAll(keysUsedIn(Paths.get("src", "main", "java"), "java", JAVA_KEY));

        Properties en = load(EN);
        Properties ru = load(RU);
        List<String> missing = new ArrayList<>();
        for (String key : used) {
            if (!en.containsKey(key)) {
                missing.add(key + " (en)");
            }
            if (!ru.containsKey(key)) {
                missing.add(key + " (ru)");
            }
        }
        assertEquals(new ArrayList<String>(), missing);
    }

}
