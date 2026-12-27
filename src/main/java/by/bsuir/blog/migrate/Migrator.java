package by.bsuir.blog.migrate;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Brings the database named by a connection up to the build's migration scripts, on one
 * connection in auto-commit mode:
 * <ol>
 * <li>takes the server's named lock {@value #LOCK} ({@code GET_LOCK}), waiting at most the lock
 * timeout, so two runs never overlap; the second one then sees what the first applied. The lock
 * is the connection's, so the server frees it also when the runner dies;</li>
 * <li>creates {@code schema_version} if it is missing ({@code db/schema_version.sql});</li>
 * <li>decides what to do from its rows ({@link MigrationPlan}, which refuses changed or failed
 * scripts);</li>
 * <li>applies each missing script: a row with {@code sv_success} 0 first, then the statements one
 * by one ({@link SqlStatements}), then the row marked successful with the time it took. A
 * statement that fails stops the run and leaves the row as it is, so the next run refuses until a
 * person has looked (MySQL commits each DDL statement at once, so nothing can be rolled back).</li>
 * </ol>
 * Statements are sent with JDBC escape processing off, exactly as written. Nothing here is the
 * application's: it uses plain JDBC, not the pool or the mapper.
 */
public final class Migrator {

    /** The name of the server lock that serializes runs */
    public static final String LOCK = "blog-migrate";

    private static final Logger LOGGER = LogManager.getLogger(Migrator.class);
    private static final String SCHEMA_VERSION_SQL = "db/schema_version.sql";
    private static final int SHOWN_STATEMENT = 70;

    /** Opens the connection the runner works on; the caller's credentials, password or token */
    @FunctionalInterface
    public interface ConnectionSource {
        Connection open() throws SQLException, MigrationException;
    }

    private final ConnectionSource connections;
    private final List<MigrationScript> scripts;
    private final int lockTimeoutSeconds;
    private final Clock clock;

    /**
     * @param scripts            the build's scripts, by number ({@link MigrationScripts#load()})
     * @param lockTimeoutSeconds how long to wait for another run to finish
     * @param clock              the source of {@code sv_appliedAt} (UTC)
     */
    public Migrator(ConnectionSource connections, List<MigrationScript> scripts, int lockTimeoutSeconds,
            Clock clock) {
        this.connections = connections;
        this.scripts = List.copyOf(scripts);
        this.lockTimeoutSeconds = lockTimeoutSeconds;
        this.clock = clock;
    }

    /**
     * Applies the missing scripts
     *
     * @return the scripts applied by this run, none when the schema was up to date
     * @throws MigrationException when it refuses or a script fails; the message says what to do
     */
    public List<MigrationScript> migrate() throws MigrationException {
        try (Connection connection = this.connections.open()) {
            lock(connection);
            try {
                for (String sql : SqlStatements.split(MigrationScripts.read(SCHEMA_VERSION_SQL))) {
                    execute(connection, sql);
                }
                MigrationPlan plan = MigrationPlan.of(this.scripts, applied(connection));
                plan.warnings().forEach(LOGGER::warn);
                if (plan.pending().isEmpty()) {
                    LOGGER.info("The schema is up to date: nothing to apply");
                }
                List<MigrationScript> done = new ArrayList<>();
                for (MigrationScript script : plan.pending()) {
                    apply(connection, script);
                    done.add(script);
                }
                return done;
            } finally {
                unlock(connection);
            }
        } catch (SQLException e) {
            throw new MigrationException("database error: " + e.getMessage(), e);
        }
    }

    /**
     * Gives the member with this login the role admin, and does nothing else: how the first admin of
     * a new database is made, after they have signed up. Their next request sees the role
     * ({@code AccountCheck}).
     *
     * @return whether the role changed; false when the member already was an admin
     * @throws MigrationException when there is no member with the login
     */
    public boolean promoteAdmin(String login) throws MigrationException {
        try (Connection connection = this.connections.open()) {
            Optional<String> role = role(connection, login);
            if (role.isEmpty()) {
                throw new MigrationException("no member has the login " + login + ": sign up first");
            }
            if (role.get().equals("admin")) {
                LOGGER.info("{} already is an admin", login);
                return false;
            }
            try (PreparedStatement ps = connection.prepareStatement("UPDATE user SET u_ur_id = "
                    + "(SELECT ur_id FROM user_role WHERE ur_role = 'admin') WHERE u_login = ?")) {
                ps.setString(1, login);
                ps.executeUpdate();
            }
            LOGGER.info("{} is an admin now (was {})", login, role.get());
            return true;
        } catch (SQLException e) {
            throw new MigrationException("database error: " + e.getMessage(), e);
        }
    }

    private static Optional<String> role(Connection connection, String login) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT ur_role FROM user JOIN user_role ON u_ur_id = ur_id WHERE u_login = ?")) {
            ps.setString(1, login);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty();
            }
        }
    }

    private void lock(Connection connection) throws SQLException, MigrationException {
        LOGGER.info("Waiting up to {} s for the lock {}", this.lockTimeoutSeconds, LOCK);
        try (PreparedStatement ps = connection.prepareStatement("SELECT GET_LOCK(?, ?)")) {
            ps.setString(1, LOCK);
            ps.setInt(2, this.lockTimeoutSeconds);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                int result = rs.getInt(1);
                if (rs.wasNull() || result != 1) {
                    throw new MigrationException("another migration run has held the lock " + LOCK + " for "
                            + this.lockTimeoutSeconds + " s; try again when it has finished");
                }
            }
        }
    }

    private static void unlock(Connection connection) {
        try (PreparedStatement ps = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            ps.setString(1, LOCK);
            ps.executeQuery().close();
        } catch (SQLException e) {
            // closing the connection frees the lock too
            LOGGER.warn("Could not release the lock {}: {}", LOCK, e.getMessage());
        }
    }

    private static List<AppliedMigration> applied(Connection connection) throws SQLException {
        List<AppliedMigration> rows = new ArrayList<>();
        try (Statement st = connection.createStatement();
                ResultSet rs = st.executeQuery("SELECT sv_version, sv_script, sv_checksum, sv_appliedAt, sv_success "
                        + "FROM schema_version ORDER BY sv_version")) {
            while (rs.next()) {
                rows.add(new AppliedMigration(rs.getInt(1), rs.getString(2), rs.getString(3),
                        rs.getObject(4, LocalDateTime.class), rs.getBoolean(5)));
            }
        }
        return rows;
    }

    private void apply(Connection connection, MigrationScript script) throws SQLException, MigrationException {
        List<String> statements;
        try {
            statements = SqlStatements.split(script.sql());
        } catch (IllegalArgumentException e) {
            // nothing has run yet, so nothing is recorded
            throw new MigrationException(script + ": " + e.getMessage());
        }
        LOGGER.info("Applying {} ({} statements)", script, statements.size());
        LocalDateTime started = LocalDateTime.now(this.clock).truncatedTo(ChronoUnit.SECONDS);
        long start = System.nanoTime();
        try (PreparedStatement ps = connection.prepareStatement("INSERT INTO schema_version (sv_version, "
                + "sv_description, sv_script, sv_checksum, sv_appliedAt, sv_durationMillis, sv_success) "
                + "VALUES (?, ?, ?, ?, ?, 0, FALSE)")) {
            ps.setInt(1, script.version());
            ps.setString(2, script.description());
            ps.setString(3, script.fileName());
            ps.setString(4, script.checksum());
            ps.setObject(5, started);
            ps.executeUpdate();
        }

        for (int i = 0; i < statements.size(); i++) {
            String sql = statements.get(i);
            LOGGER.debug("{} statement {}: {}", script, i + 1, shown(sql));
            try {
                execute(connection, sql);
            } catch (SQLException e) {
                throw new MigrationException(String.format("%s failed at statement %d of %d (%s): %s. Statements "
                        + "before it have taken effect; the script is recorded as failed, and the next run refuses "
                        + "until it is cleared (README, \"Migrations\")", script, i + 1, statements.size(), shown(sql),
                        e.getMessage()), e);
            }
        }

        long millis = (System.nanoTime() - start) / 1_000_000;
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE schema_version SET sv_success = TRUE, sv_durationMillis = ? WHERE sv_version = ?")) {
            ps.setLong(1, millis);
            ps.setInt(2, script.version());
            ps.executeUpdate();
        }
        LOGGER.info("Applied {} in {} ms", script, millis);
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.setEscapeProcessing(false);
            st.execute(sql);
        }
    }

    /** The statement's start on one line, for the log and messages */
    private static String shown(String sql) {
        String line = sql.replaceAll("\\s+", " ");
        return line.length() <= SHOWN_STATEMENT ? line : line.substring(0, SHOWN_STATEMENT) + "...";
    }

}
