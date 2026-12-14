package by.bsuir.blog.migrate;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Reads the migration scripts from a directory of the class path: {@code db/migrations}, which is
 * {@code WEB-INF/classes/db/migrations} in the WAR. The directory may be a directory on disk (the
 * exploded WAR, the build's {@code target/classes}) or inside a jar. Every file in it must be a
 * script ({@link MigrationScript#of}); a stray file or two scripts with one number stop the run.
 */
public final class MigrationScripts {

    /** Where the application's scripts are, on the class path */
    public static final String LOCATION = "db/migrations";

    private MigrationScripts() {
    }

    /** The scripts of {@link #LOCATION}, by number */
    public static List<MigrationScript> load() throws MigrationException {
        return load(MigrationScripts.class.getClassLoader(), LOCATION);
    }

    /** The scripts in {@code directory} of the loader's class path, by number */
    public static List<MigrationScript> load(ClassLoader loader, String directory) throws MigrationException {
        URL url = loader.getResource(directory);
        if (url == null) {
            throw new MigrationException("no directory " + directory + " on the class path");
        }
        List<String> names;
        try {
            names = names(url, directory);
        } catch (IOException | URISyntaxException e) {
            throw new MigrationException("cannot list " + url, e);
        }

        List<MigrationScript> scripts = new ArrayList<>();
        for (String name : names) {
            try {
                scripts.add(MigrationScript.of(name, read(loader, directory + "/" + name)));
            } catch (IllegalArgumentException e) {
                throw new MigrationException(e.getMessage() + " (in " + directory + ")");
            }
        }
        scripts.sort(Comparator.comparingInt(MigrationScript::version));
        for (int i = 1; i < scripts.size(); i++) {
            if (scripts.get(i).version() == scripts.get(i - 1).version()) {
                throw new MigrationException("two scripts with one number: " + scripts.get(i - 1) + " and "
                        + scripts.get(i));
            }
        }
        return scripts;
    }

    /** The text of a resource of this class's loader, e.g. {@code db/schema_version.sql} */
    public static String read(String resource) {
        return read(MigrationScripts.class.getClassLoader(), resource);
    }

    private static String read(ClassLoader loader, String resource) {
        try (InputStream in = loader.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("no resource " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The names of the files directly in the directory */
    private static List<String> names(URL url, String directory) throws IOException, URISyntaxException {
        List<String> names = new ArrayList<>();
        if ("file".equals(url.getProtocol())) {
            try (Stream<Path> files = Files.list(Paths.get(url.toURI()))) {
                files.filter(Files::isRegularFile).forEach(file -> names.add(file.getFileName().toString()));
            }
        } else if ("jar".equals(url.getProtocol())) {
            JarURLConnection connection = (JarURLConnection) url.openConnection();
            connection.setUseCaches(false);
            String prefix = connection.getEntryName() + "/";
            try (JarFile jar = connection.getJarFile()) {
                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    String entry = entries.nextElement().getName();
                    String rest = entry.startsWith(prefix) ? entry.substring(prefix.length()) : "";
                    if (!rest.isEmpty() && rest.indexOf('/') < 0) {
                        names.add(rest);
                    }
                }
            }
        } else {
            throw new IOException("cannot list " + directory + " in a " + url.getProtocol() + ": URL");
        }
        return names;
    }

}
