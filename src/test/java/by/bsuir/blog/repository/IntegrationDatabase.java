package by.bsuir.blog.repository;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.EntityManagerFactory;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;
import by.bsuir.blog.mapper.impl.ConnectionFactoryImpl;
import by.bsuir.blog.mapper.impl.ConnectionPoolImpl;
import by.bsuir.blog.mapper.impl.EntityManagerFactoryImpl;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.migrate.MigrationException;
import by.bsuir.blog.migrate.MigrationScript;
import by.bsuir.blog.migrate.MigrationScripts;
import by.bsuir.blog.migrate.Migrator;
import by.bsuir.blog.migrate.SqlStatements;

/**
 * The real persistence stack (pool, entity manager, transaction manager, metadata) on the MySQL
 * server of the integration tests: the Compose service {@code db-it}, which {@code ./mvnw verify -Pit}
 * starts on port 3307 (system property {@code it.db.port}).
 * <p>
 * {@link #fresh()} first builds the {@code blog} database anew the way a developer does: it runs
 * {@code src/main/sql/create.sql} as root (the empty database and the accounts), the real migration
 * runner as {@code blog-migrate} (so every integration test runs on the schema the migrations build,
 * and exercises them), and {@code src/main/sql/seed-dev.sql} as root. Every test that calls it
 * starts from the same known state whatever the tests before it wrote. It then opens a new pool that
 * connects as the application's account {@code blog}, with the URL settings of
 * {@code db.properties}. The tests call it in {@code @BeforeEach} and {@link #close()} in
 * {@code @AfterEach}. {@link #empty()} and {@link #migrator} are for the runner's own tests.
 */
public final class IntegrationDatabase
        implements AutoCloseable {

    private static final String CREATE_SQL = "src/main/sql/create.sql";
    private static final String SEED_SQL = "src/main/sql/seed-dev.sql";
    private static final String URL_PARAMETERS = "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
            + "&characterEncoding=UTF-8";
    /** The migration runner's account, made by create.sql */
    private static final String MIGRATE_USER = "blog-migrate";
    private static final String MIGRATE_PASSWORD = "blog-migrate-dev";
    private static final String HOST = "127.0.0.1";
    private static final String ROOT_PASSWORD = "root";

    private final ConnectionPool pool;
    private final EntityManagerFactory entityManagerFactory;
    private final Metadata metadata = new BlogMetadata();
    /** Statements prepared on the pool's connections, for {@link #statements()} */
    private final AtomicInteger statements;

    private IntegrationDatabase(ConnectionPool pool, AtomicInteger statements) {
        this.pool = pool;
        this.statements = statements;
        this.entityManagerFactory = new EntityManagerFactoryImpl(pool);
    }

    /** Builds the database anew (create.sql, the migrations, the seed) and opens a pool on it */
    public static IntegrationDatabase fresh() throws IOException, SQLException {
        empty();
        try {
            migrator(MigrationScripts.load(), 10).migrate();
        } catch (MigrationException e) {
            throw new SQLException("the migrations failed: " + e.getMessage(), e);
        }
        runAsRoot(SEED_SQL);
        return open();
    }

    /** Drops and recreates the empty database and the accounts (create.sql), without the schema */
    public static void empty() throws IOException, SQLException {
        runAsRoot(CREATE_SQL);
    }

    /**
     * A migration runner on the test database, as {@code blog-migrate}
     *
     * @param scripts            what it applies
     * @param lockTimeoutSeconds how long it waits for another run
     */
    public static Migrator migrator(List<MigrationScript> scripts, int lockTimeoutSeconds) {
        return new Migrator(() -> DriverManager.getConnection(jdbcUrl("blog"), MIGRATE_USER, MIGRATE_PASSWORD),
                scripts, lockTimeoutSeconds, Clock.systemUTC());
    }

    /** Runs every statement of a script of src/main/sql as root, one by one */
    private static void runAsRoot(String file) throws IOException, SQLException {
        String script = new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
        try (Connection root = root(); Statement st = root.createStatement()) {
            st.setEscapeProcessing(false);
            for (String sql : SqlStatements.split(script)) {
                st.execute(sql);
            }
        }
    }

    /**
     * A second pool on the same database, without reloading it, as a second Tomcat instance has; its
     * statements are counted apart. The test closes it too.
     */
    public IntegrationDatabase another() throws IOException {
        return open();
    }

    /** A new pool on the database as it is */
    private static IntegrationDatabase open() throws IOException {
        Properties settings = new Properties();
        try (InputStream in = IntegrationDatabase.class.getClassLoader().getResourceAsStream("db.properties")) {
            settings.load(in);
        }
        String url = settings.getProperty("url").replace("//localhost:3306/", "//" + HOST + ":" + port() + "/");
        ConnectionFactoryImpl factory = new ConnectionFactoryImpl(url, settings.getProperty("username"),
                settings.getProperty("password"));
        AtomicInteger statements = new AtomicInteger();
        return new IntegrationDatabase(new ConnectionPoolImpl(() -> counting(factory.connect(), statements),
                0, 4, true, 5000, 2, 0), statements);
    }

    /**
     * The connection, which adds one to {@code statements} for every statement prepared or created on
     * it, the way the application sends each query to the server; everything else goes to the
     * connection unchanged
     */
    private static Connection counting(Connection connection, AtomicInteger statements) {
        return (Connection) Proxy.newProxyInstance(IntegrationDatabase.class.getClassLoader(),
                new Class<?>[] { Connection.class }, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("prepareStatement") || name.equals("createStatement")
                            || name.equals("prepareCall")) {
                        statements.incrementAndGet();
                    }
                    try {
                        return method.invoke(connection, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /**
     * How many statements the application has sent through the pool since the last call (or since the
     * pool was opened), not counting the pool's own validity checks
     */
    public int statements() {
        return this.statements.getAndSet(0);
    }

    private static int port() {
        return Integer.getInteger("it.db.port", 3307);
    }

    /** The test server's URL for the database, with the parameters the application requires */
    public static String jdbcUrl(String database) {
        return "jdbc:mysql://" + HOST + ":" + port() + "/" + database + URL_PARAMETERS;
    }

    /** A connection as root, outside the pool, for setting up and inspecting the database */
    public static Connection root() throws SQLException {
        return DriverManager.getConnection(jdbcUrl(""), "root", ROOT_PASSWORD);
    }

    public ConnectionPool pool() {
        return this.pool;
    }

    public EntityManager entityManager() {
        return this.entityManagerFactory.entityManager();
    }

    public EntityManagerFactory entityManagerFactory() {
        return this.entityManagerFactory;
    }

    public Metadata metadata() {
        return this.metadata;
    }

    /**
     * The single number a query returns, read on a connection of its own, so a test can check the
     * rows a repository wrote without going through the repository, e.g.
     * {@code count("SELECT COUNT(*) FROM blog.post_tag WHERE pt_p_id = ?", 3)}
     */
    public long count(String sql, Object... values) throws SQLException {
        try (Connection root = root(); PreparedStatement ps = root.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    /**
     * Runs one statement on a connection of its own, as root, so a test can change rows the way
     * another request or a person at the console would, e.g.
     * {@code execute("UPDATE blog.user SET u_login = ? WHERE u_id = ?", "anna", 6)}
     *
     * @return the number of rows changed
     */
    public int execute(String sql, Object... values) throws SQLException {
        try (Connection root = root(); PreparedStatement ps = root.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]);
            }
            return ps.executeUpdate();
        }
    }

    /** Closes the pool; fails the test if a connection was not handed back (a leaked transaction) */
    @Override
    public void close() throws ConnectionPoolException {
        String state = this.pool.toString();
        this.pool.closeAll();
        assertTrue(state.contains("busy=0,"), "connections still lent when the test ended: " + state);
    }

}
