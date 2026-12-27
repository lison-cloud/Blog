package by.bsuir.blog.migrate;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The migration runner's command: brings the database to the scripts of this build, or, with
 * {@code --promote-admin=<login>}, makes that member an admin and does nothing else. Settings come
 * from the environment ({@link MigrateSettings}); the exit status is 0 on success, 1 when it
 * refused or failed, 2 for wrong arguments.
 * <p>
 * It needs only the WAR's classes and libraries, no servlet container:
 * <pre>
 * java -cp 'WEB-INF/classes:WEB-INF/lib/*' by.bsuir.blog.migrate.Migrate
 * </pre>
 * locally {@code ./mvnw -q compile exec:exec@migrate}. It logs to standard output with
 * {@code log4j2-migrate.xml} instead of the application's file log, unless
 * {@code log4j2.configurationFile} is set.
 */
public final class Migrate {

    private static final String PROMOTE_ADMIN = "--promote-admin=";
    private static final String LOG_CONFIGURATION = "log4j2.configurationFile";

    private Migrate() {
    }

    public static void main(String[] args) {
        // before the first logger is made, which reads the configuration
        if (System.getProperty(LOG_CONFIGURATION) == null) {
            System.setProperty(LOG_CONFIGURATION, "log4j2-migrate.xml");
        }
        int status = run(args, System.getenv());
        LogManager.shutdown();
        System.exit(status);
    }

    /**
     * Runs the command
     *
     * @return the exit status
     */
    static int run(String[] args, Map<String, String> environment) {
        Logger logger = LogManager.getLogger(Migrate.class);
        String promote = null;
        if (args.length == 1 && args[0].startsWith(PROMOTE_ADMIN) && args[0].length() > PROMOTE_ADMIN.length()) {
            promote = args[0].substring(PROMOTE_ADMIN.length());
        } else if (args.length != 0) {
            logger.error("Usage: Migrate [--promote-admin=<login>]; settings in BLOG_MIGRATE_* variables");
            return 2;
        }
        try {
            MigrateSettings settings = MigrateSettings.fromEnvironment(environment);
            logger.info("Migration runner: {} as {}, signing in with {}", settings.shownUrl(), settings.username(),
                    settings.auth() == MigrateSettings.Auth.IAM ? "an IAM token" : "a password");
            Migrator migrator = new Migrator(connections(settings), MigrationScripts.load(),
                    settings.lockTimeoutSeconds(), Clock.systemUTC());
            if (promote != null) {
                migrator.promoteAdmin(promote);
            } else {
                List<MigrationScript> applied = migrator.migrate();
                logger.info("Done: {} script(s) applied", applied.size());
            }
            return 0;
        } catch (MigrationException e) {
            logger.error("Migration stopped: {}", e.getMessage());
            return 1;
        } catch (RuntimeException e) {
            logger.error("Migration stopped by an unexpected error", e);
            return 1;
        }
    }

    /** Connections with the settings' account: its password, or a fresh token over TLS */
    static Migrator.ConnectionSource connections(MigrateSettings settings) {
        MetadataServerToken tokens = settings.auth() == MigrateSettings.Auth.IAM
                ? MetadataServerToken.google(settings.metadataUri())
                : null;
        return () -> {
            Properties properties = new Properties();
            properties.setProperty("user", settings.username());
            properties.setProperty("password", tokens != null ? tokens.fetch() : settings.password());
            Connection connection = DriverManager.getConnection(settings.url(), properties);
            connection.setAutoCommit(true);
            return connection;
        };
    }

}
