package by.bsuir.blog.repository;

import by.bsuir.blog.repository.exception.RepositoryException;

/**
 * {@link Transactions} for tests on the in-memory repositories: it runs the work and counts the
 * calls. The fakes cannot roll back, so a test of atomicity belongs in an integration test.
 */
public final class FakeTransactions
        implements Transactions {

    private int calls;

    /** How many times inTransaction was called */
    public int calls() {
        return this.calls;
    }

    @Override
    public <T, E extends Exception> T inTransaction(Work<T, E> work) throws E, RepositoryException {
        this.calls++;
        return work.execute();
    }

}
