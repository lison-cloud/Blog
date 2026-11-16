package by.bsuir.blog.mapper.impl;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A {@link Connection} made with {@link Proxy}, for tests that need no database. It answers
 * {@code isValid}, {@code isClosed}, {@code close} and {@code getAutoCommit} from its fields,
 * hands {@code prepareStatement} to {@link #statements}, records every call in {@link #calls}, and
 * throws {@link UnsupportedOperationException} for anything else.
 */
final class FakeConnection
        implements InvocationHandler {

    @FunctionalInterface
    interface StatementSource {
        PreparedStatement prepare(String sql) throws SQLException;
    }

    private static final AtomicInteger NEXT_ID = new AtomicInteger();

    final int id = NEXT_ID.incrementAndGet();
    final Connection connection;
    final List<String> calls = Collections.synchronizedList(new ArrayList<>());

    /** What {@code isValid} answers while the connection is open */
    volatile boolean valid = true;
    volatile boolean closed;
    /** If set, {@code isValid} throws it, as a misbehaving driver might */
    volatile RuntimeException validationFailure;
    volatile StatementSource statements;

    FakeConnection() {
        this.connection = (Connection) Proxy.newProxyInstance(FakeConnection.class.getClassLoader(),
                new Class<?>[] { Connection.class }, this);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String name = method.getName();
        switch (name) {
        case "toString":
            return "FakeConnection#" + this.id;
        case "hashCode":
            return System.identityHashCode(proxy);
        case "equals":
            return proxy == args[0];
        default:
            break;
        }
        this.calls.add(args == null || args.length == 0 ? name : name + args.length);
        switch (name) {
        case "isValid":
            if (this.validationFailure != null) {
                throw this.validationFailure;
            }
            return this.valid && !this.closed;
        case "isClosed":
            return this.closed;
        case "close":
            this.closed = true;
            return null;
        case "getAutoCommit":
            return true;
        case "prepareStatement":
            if (this.statements == null) {
                throw new UnsupportedOperationException(name);
            }
            return this.statements.prepare((String) args[0]);
        default:
            throw new UnsupportedOperationException(name);
        }
    }

}
