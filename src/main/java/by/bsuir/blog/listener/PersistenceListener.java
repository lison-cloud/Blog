package by.bsuir.blog.listener;

import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Enumeration;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.CompositionRoot;
import by.bsuir.blog.Application;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;
import by.bsuir.blog.mapper.exception.ConnectionPoolFactoryException;
import by.bsuir.blog.mapper.util.ConnectionPoolFactory;

/**
 * Starts the application when it starts and shuts the persistence layer down when it stops.
 * <p>
 * At startup it builds the connection pool from {@code db.properties}, has
 * {@link CompositionRoot} build the repositories, services and actions on top of it, and stores the
 * resulting {@link Application} in the {@code ServletContext} under
 * {@link Application#CONTEXT_ATTRIBUTE}, where the controller finds it. Listeners run before
 * servlets are created, so it is there before the controller needs it.
 * <p>
 * The database does not have to be reachable at startup: the pool connects when the first
 * request needs it, and until the database answers, requests end on the error page. Only settings
 * that cannot work (a missing file, an unknown driver class, a bad number, a URL without
 * {@code connectionTimeZone=UTC}, {@code forceConnectionTimeZoneToSession=true} or
 * {@code characterEncoding=UTF-8}) stop the application from starting: they are logged at FATAL
 * and thrown, and Tomcat then logs "One or more listeners failed to start" and "Context [...]
 * startup failed due to previous errors", leaves the application stopped (every address of it is
 * 404, the health checks too, so Cloud Run's startup probe fails and the revision is not served)
 * and goes on serving its other applications.
 * <p>
 * At shutdown (undeploy, redeploy, Tomcat stop) it closes every pooled connection, deregisters the
 * JDBC drivers that this application's class loader loaded, and stops MySQL Connector/J's
 * abandoned-connection cleanup thread. Otherwise the connections stay open and the old class
 * loader cannot be garbage-collected after a redeploy.
 */
public class PersistenceListener
        implements ServletContextListener {

    private static final Logger LOGGER = LogManager.getLogger(PersistenceListener.class);

    private static final String DB_PROPERTIES = "db.properties";

    /** Connector/J's cleanup thread; reached by reflection because the driver is a runtime dependency */
    private static final String MYSQL_CLEANUP_THREAD = "com.mysql.cj.jdbc.AbandonedConnectionCleanupThread";

    private ConnectionPool pool;

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
            this.pool = ConnectionPoolFactory.init(DB_PROPERTIES);
        } catch (ConnectionPoolFactoryException e) {
            LOGGER.fatal("Cannot configure the database connection pool: {}", e.getMessage(), e);
            throw new IllegalStateException("Cannot configure the database connection pool", e);
        }
        LOGGER.info("Persistence started: {}", this.pool);

        sce.getServletContext().setAttribute(Application.CONTEXT_ATTRIBUTE, CompositionRoot.build(this.pool));
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        if (this.pool != null) {
            try {
                this.pool.closeAll();
                LOGGER.info("Connection pool closed: {}", this.pool);
            } catch (ConnectionPoolException e) {
                LOGGER.error("Failed to close the connection pool", e);
            }
        }
        deregisterDrivers();
        stopMysqlCleanupThread();
    }

    /** Deregisters the drivers loaded by this web application's class loader, and no others */
    private void deregisterDrivers() {
        ClassLoader webappClassLoader = getClass().getClassLoader();
        Enumeration<Driver> drivers = DriverManager.getDrivers();
        while (drivers.hasMoreElements()) {
            Driver driver = drivers.nextElement();
            if (driver.getClass().getClassLoader() != webappClassLoader) {
                continue;
            }
            try {
                DriverManager.deregisterDriver(driver);
                LOGGER.info("Deregistered JDBC driver {}", driver.getClass().getName());
            } catch (SQLException e) {
                LOGGER.error("Failed to deregister JDBC driver " + driver.getClass().getName(), e);
            }
        }
    }

    /**
     * Calls {@code AbandonedConnectionCleanupThread.checkedShutdown()}, the way Connector/J provides
     * for an application to stop the thread. "Checked" means it stops the thread only if this
     * application's class loader loaded the driver.
     */
    private void stopMysqlCleanupThread() {
        try {
            Class.forName(MYSQL_CLEANUP_THREAD, false, getClass().getClassLoader())
                    .getMethod("checkedShutdown").invoke(null);
            LOGGER.info("Stopped the MySQL driver's abandoned-connection cleanup thread");
        } catch (ClassNotFoundException e) {
            LOGGER.debug("No MySQL driver in this application, so no cleanup thread to stop");
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.error("Failed to stop the MySQL driver's cleanup thread", e);
        }
    }

}
