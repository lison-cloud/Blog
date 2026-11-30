package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.TransactionManager;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.exception.RepositoryException;

class TransactionsImplTest {

    /** Runs the work, or fails with {@code failure} without running it */
    private static final class StubTransactionManager
            implements TransactionManager {

        private MapperException failure;
        private int calls;

        @Override
        public <T, E extends Exception> T inTransaction(Work<T, E> work) throws E, MapperException {
            this.calls++;
            if (this.failure != null) {
                throw this.failure;
            }
            return work.execute();
        }

        @Override
        public boolean isActive() {
            return false;
        }
    }

    private final StubTransactionManager manager = new StubTransactionManager();
    private final Transactions transactions = new TransactionsImpl(this.manager);

    @Test
    void testRunsTheWorkInTheManagersTransactionAndReturnsItsResult() throws Exception {
        assertEquals("done", this.transactions.inTransaction(() -> "done"));
        assertEquals(1, this.manager.calls);
    }

    @Test
    void testWorkExceptionPropagatesUnchanged() {
        RepositoryException failure = new RepositoryException("duplicate entry");

        assertSame(failure, assertThrows(RepositoryException.class, () -> this.transactions.inTransaction(() -> {
            throw failure;
        })));
    }

    @Test
    void testManagerFailureBecomesRepositoryException() {
        this.manager.failure = new MapperException("Commit failed");

        RepositoryException e = assertThrows(RepositoryException.class,
                () -> this.transactions.inTransaction(() -> "never"));

        assertSame(this.manager.failure, e.getCause());
    }

    @Test
    void testNullWorkIsRejected() {
        assertThrows(RepositoryException.class, () -> this.transactions.inTransaction(null));
        assertTrue(this.manager.calls == 0);
    }

}
