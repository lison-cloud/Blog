package by.bsuir.blog.mapper;

import by.bsuir.blog.mapper.exception.MapperException;

/**
 * Runs several {@link EntityManager} calls as one database transaction: they all commit, or none
 * does.
 * <p>
 * {@link #inTransaction} borrows one connection, binds it to the current thread, and runs the work.
 * Every statement that an entity manager of the same {@link EntityManagerFactory} runs on this thread
 * in the meantime uses that connection, without committing. If the work returns normally the
 * transaction is committed; if it throws anything, it is rolled back and the exception propagates
 * unchanged. Either way auto-commit is restored, the connection goes back to the pool and the thread
 * binding is removed, so a pooled request thread never carries a connection into the next request.
 * <p>
 * A typical service method:
 *
 * <pre>
 * return this.transactions.inTransaction(() -&gt; {
 *     long infoId = this.userInfoRepository.add(info);
 *     entity.setUserInfoId(infoId);
 *     return this.userRepository.add(entity);
 * });
 * </pre>
 *
 * Here the work throws {@code RepositoryException}, so {@code inTransaction} throws
 * {@code RepositoryException} and {@link MapperException}; the service wraps both in its own
 * exception.
 * <p>
 * <b>Nesting.</b> Calling {@code inTransaction} while a transaction is already bound to the thread
 * joins it: the inner work runs on the same connection, and only the outermost call commits or rolls
 * back. If the inner work throws, the whole transaction is marked for rollback, even if the outer
 * work catches the exception; the outermost call then rolls back and throws a
 * {@link MapperException} instead of committing.
 * <p>
 * <b>Failed statements.</b> A statement that fails inside a transaction is reported to the caller as
 * usual. If its error means the connection may be broken, or that the server has rolled the
 * transaction back (SQLState class 40, such as a deadlock), the transaction is marked for rollback
 * too. Other statement errors (a duplicate key, a value too long) undo only that statement, as they
 * do in MySQL, and the work may catch them and go on.
 * <p>
 * The binding belongs to the thread that called {@code inTransaction}: work handed to another thread
 * runs outside the transaction.
 */
public interface TransactionManager {

    /**
     * Work to run in a transaction.
     *
     * @param <T> what the work returns
     * @param <E> the checked exception the work may throw ({@code RuntimeException} if none)
     */
    @FunctionalInterface
    interface Work<T, E extends Exception> {
        T execute() throws E;
    }

    /**
     * Runs {@code work} in a transaction, or in the transaction already bound to this thread.
     *
     * @return what the work returned
     * @throws E what the work threw, after the transaction was rolled back; a failed rollback is added
     *         to it as a suppressed exception
     * @throws MapperException if no connection could be borrowed, the transaction could not be
     *         started or committed (it is then rolled back), or it was marked for rollback; also if
     *         {@code work} is null
     */
    <T, E extends Exception> T inTransaction(Work<T, E> work) throws E, MapperException;

    /** Whether a transaction of this manager is bound to the current thread */
    boolean isActive();

}
