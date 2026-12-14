package by.bsuir.blog.mapper.impl;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.EntityManagerFactory;
import by.bsuir.blog.mapper.TransactionManager;

/**
 * Builds one {@link EntityManager} and one {@link TransactionManager} on a pool. The entity manager's
 * statements run in the transaction manager's transactions, so the two must come from the same
 * factory.
 */
public class EntityManagerFactoryImpl
        implements EntityManagerFactory {

    private final TransactionManagerImpl transactionManager;
    private final EntityManager entityManager;

    public EntityManagerFactoryImpl(ConnectionPool pool) {
        this.transactionManager = new TransactionManagerImpl(pool);
        this.entityManager = new EntityManagerImpl(new QueryExecutorImpl(pool, this.transactionManager));
    }

    @Override
    public EntityManager entityManager() {
        return this.entityManager;
    }

    @Override
    public TransactionManager transactionManager() {
        return this.transactionManager;
    }

}
