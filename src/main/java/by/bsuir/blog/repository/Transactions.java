package by.bsuir.blog.repository;

import by.bsuir.blog.repository.exception.RepositoryException;

/**
 * Runs several repository calls as one database transaction: they all take effect, or none does.
 * <p>
 * The services use it for every operation that writes more than one row, for example:
 *
 * <pre>
 * long id = this.transactions.inTransaction(() -&gt; {
 *     long infoId = this.userInfoRepository.add(info);
 *     entity.setUserInfoId(infoId);
 *     return this.userRepository.add(entity);
 * });
 * </pre>
 *
 * Every repository call made on the current thread while the work runs joins the transaction. If
 * the work returns normally, the transaction commits; if it throws, the transaction is rolled back
 * and the exception propagates unchanged. A call made while a transaction is already running joins
 * it, and only the outermost call commits; if the inner work throws, the whole transaction rolls back
 * even if the outer work catches the exception.
 * <p>
 * This interface keeps the services independent of the persistence library: the implementation
 * ({@code TransactionsImpl}) wraps the mapper's {@code TransactionManager} and reports its failures as
 * {@link RepositoryException}s. Tests of services use an implementation that just runs the work.
 */
public interface Transactions {

    /**
     * Work to run in a transaction.
     *
     * @param <T> what the work returns
     * @param <E> the checked exception the work may throw ({@code RuntimeException} if none); a work
     *        that calls only repositories throws {@link RepositoryException}
     */
    @FunctionalInterface
    interface Work<T, E extends Exception> {
        T execute() throws E;
    }

    /**
     * Runs {@code work} in a transaction, or in the transaction already running on this thread.
     *
     * @return what the work returned
     * @throws E what the work threw, after the transaction was rolled back
     * @throws RepositoryException if the transaction could not be started or committed (it is then
     *         rolled back), for example because no connection was available
     */
    <T, E extends Exception> T inTransaction(Work<T, E> work) throws E, RepositoryException;

}
