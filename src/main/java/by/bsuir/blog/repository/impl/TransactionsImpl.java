package by.bsuir.blog.repository.impl;

import by.bsuir.blog.mapper.TransactionManager;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.exception.RepositoryException;

/**
 * {@link Transactions} on the mapper's {@link TransactionManager}. It must be the transaction manager
 * of the entity manager the repositories use (both come from one {@code EntityManagerFactory}), or
 * the repositories' statements do not join its transactions.
 */
public class TransactionsImpl
        implements Transactions {

    private final TransactionManager transactionManager;

    public TransactionsImpl(TransactionManager transactionManager) {
        this.transactionManager = transactionManager;
    }

    @Override
    public <T, E extends Exception> T inTransaction(Work<T, E> work) throws E, RepositoryException {
        if (work == null) {
            throw new RepositoryException("The work to run in a transaction is null");
        }
        try {
            return this.transactionManager.inTransaction(work::execute);
        } catch (MapperException e) {
            throw new RepositoryException("Transaction failed", e);
        }
    }

}
