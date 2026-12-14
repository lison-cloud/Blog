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
 * {@code isValid}, {@code isClosed}, {@code close}, {@code getAutoCommit}, {@code setAutoCommit},
 * {@code commit} and {@code rollback} from its fields (which can make them fail), hands
 * {@code prepareStatement} to {@link #statements}, records every call in {@link #calls}
 * ({@code setAutoCommit} with its argument, other calls by name and argument count), and throws
 * {@link UnsupportedOperationException} for anything else.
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

    /** Set by {@code setAutoCommit}; connections start in auto-commit mode, as the driver opens them */
    volatile boolean autoCommit = true;
    /** If set, {@code setAutoCommit(false)} throws it */
    volatile SQLException beginFailure;
    /** If set, {@code setAutoCommit(true)} throws it */
    volatile SQLException restoreAutoCommitFailure;
    /** If set, {@code commit} throws it */
    volatile SQLException commitFailure;
    /** If set, {@code rollback} throws it */
    volatile SQLException rollbackFailure;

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
        if (name.equals("setAutoCommit")) {
            this.calls.add("setAutoCommit(" + args[0] + ")");
        } else {
            this.calls.add(args == null || args.length == 0 ? name : name + args.length);
        }
        switch (name) {
        case "setAutoCommit":
            SQLException setFailure = Boolean.TRUE.equals(args[0]) ? this.restoreAutoCommitFailure
                    : this.beginFailure;
            if (setFailure != null) {
                throw setFailure;
            }
            this.autoCommit = (Boolean) args[0];
            return null;
        case "commit":
            if (this.commitFailure != null) {
                throw this.commitFailure;
            }
            return null;
        case "rollback":
            if (this.rollbackFailure != null) {
                throw this.rollbackFailure;
            }
            return null;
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
            return this.autoCommit;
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
