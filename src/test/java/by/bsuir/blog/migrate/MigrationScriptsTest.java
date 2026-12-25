package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MigrationScriptsTest {

    @TempDir
    Path folder;

    @Test
    void testTheApplicationsScriptsAreOnTheClassPath() throws MigrationException {
        List<MigrationScript> scripts = MigrationScripts.load();
        assertEquals(List.of("V001__schema.sql", "V002__grants.sql"),
                scripts.stream().map(MigrationScript::fileName).toList());
        assertTrue(scripts.get(0).sql().contains("CREATE TABLE http_session"));
    }

    @Test
    void testScriptsInADirectoryAreSortedByNumber() throws Exception {
        Path dir = Files.createDirectories(this.folder.resolve("db/migrations"));
        Files.writeString(dir.resolve("V010__ten.sql"), "SELECT 10;");
        Files.writeString(dir.resolve("V002__two.sql"), "SELECT 2;");
        Files.writeString(dir.resolve("V001__one.sql"), "SELECT 'один';");
        Files.createDirectories(dir.resolve("V003__a_directory.sql"));
        try (URLClassLoader loader = loader(this.folder.toUri().toURL())) {
            List<MigrationScript> scripts = MigrationScripts.load(loader, "db/migrations");
            assertEquals(List.of(1, 2, 10), scripts.stream().map(MigrationScript::version).toList());
            assertEquals("SELECT 'один';", scripts.get(0).sql());
        }
    }

    @Test
    void testScriptsInAJarAreRead() throws Exception {
        Path jar = this.folder.resolve("scripts.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            entry(out, "db/migrations/", null);
            entry(out, "db/migrations/V002__two.sql", "SELECT 2;");
            entry(out, "db/migrations/V001__one.sql", "SELECT 1;");
            entry(out, "db/migrations/old/V009__nested.sql", "SELECT 9;");
            entry(out, "db/other/V005__elsewhere.sql", "SELECT 5;");
        }
        try (URLClassLoader loader = loader(jar.toUri().toURL())) {
            List<MigrationScript> scripts = MigrationScripts.load(loader, "db/migrations");
            assertEquals(List.of("V001__one.sql", "V002__two.sql"),
                    scripts.stream().map(MigrationScript::fileName).toList());
            assertEquals("SELECT 2;", scripts.get(1).sql());
        }
    }

    @Test
    void testAStrayFileIsRefused() throws Exception {
        Path dir = Files.createDirectories(this.folder.resolve("db/migrations"));
        Files.writeString(dir.resolve("V001__one.sql"), "SELECT 1;");
        Files.writeString(dir.resolve("notes.txt"), "");
        try (URLClassLoader loader = loader(this.folder.toUri().toURL())) {
            MigrationException e = assertThrows(MigrationException.class,
                    () -> MigrationScripts.load(loader, "db/migrations"));
            assertTrue(e.getMessage().contains("notes.txt"), e.getMessage());
        }
    }

    @Test
    void testTwoScriptsWithOneNumberAreRefused() throws Exception {
        Path dir = Files.createDirectories(this.folder.resolve("db/migrations"));
        Files.writeString(dir.resolve("V001__one.sql"), "SELECT 1;");
        Files.writeString(dir.resolve("V001__also_one.sql"), "SELECT 1;");
        try (URLClassLoader loader = loader(this.folder.toUri().toURL())) {
            MigrationException e = assertThrows(MigrationException.class,
                    () -> MigrationScripts.load(loader, "db/migrations"));
            assertTrue(e.getMessage().startsWith("two scripts with one number"), e.getMessage());
        }
    }

    @Test
    void testAMissingDirectoryIsRefused() throws Exception {
        try (URLClassLoader loader = loader(this.folder.toUri().toURL())) {
            assertThrows(MigrationException.class, () -> MigrationScripts.load(loader, "db/migrations"));
        }
    }

    /** A loader that sees only the given place */
    private static URLClassLoader loader(URL url) {
        return new URLClassLoader(new URL[] { url }, null);
    }

    private static void entry(JarOutputStream out, String name, String text) throws IOException {
        out.putNextEntry(new JarEntry(name));
        if (text != null) {
            OutputStream stream = out;
            stream.write(text.getBytes(StandardCharsets.UTF_8));
        }
        out.closeEntry();
    }

}
