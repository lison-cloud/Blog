package by.bsuir.blog.mapper;

public interface EntityManagerFactory {

    EntityManager entityManager();

    /**
     * The transactions that the statements of {@link #entityManager()} join when one is bound to the
     * current thread
     */
    TransactionManager transactionManager();

}
