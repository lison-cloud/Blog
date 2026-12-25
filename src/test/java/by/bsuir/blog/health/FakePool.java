package by.bsuir.blog.health;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;

/**
 * A pool that lends a fake connection, or fails as the real pool does when the database cannot be
 * reached, and records what was borrowed and handed back
 */
public final class FakePool
        implements ConnectionPool {

    private boolean reachable = true;
    private int borrowed;
    private final List<Connection> freed = new ArrayList<>();
    private final List<Connection> discarded = new ArrayList<>();

    /** Makes later borrows succeed or fail */
    public FakePool reachable(boolean reachable) {
        this.reachable = reachable;
        return this;
    }

    @Override
    public Connection getConnection() throws ConnectionPoolException {
        if (!this.reachable) {
            throw new ConnectionPoolException("Cannot open a database connection",
                    new SQLException("Communications link failure\n\nThe driver has not received any packets"));
        }
        this.borrowed++;
        return (Connection) Proxy.newProxyInstance(FakePool.class.getClassLoader(), new Class<?>[] { Connection.class },
                (proxy, method, args) -> {
                    throw new UnsupportedOperationException("the readiness check must not use the connection: "
                            + method.getName());
                });
    }

    @Override
    public void free(Connection connection) {
        this.freed.add(connection);
    }

    @Override
    public void discard(Connection connection) {
        this.discarded.add(connection);
    }

    @Override
    public void closeAll() {
    }

    public int borrowed() {
        return this.borrowed;
    }

    public int freed() {
        return this.freed.size();
    }

    public int discarded() {
        return this.discarded.size();
    }
}
