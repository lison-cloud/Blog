package by.bsuir.blog.session;

/**
 * The session store failed where the servlet API allows no checked exception
 * ({@code HttpServletRequest.getSession}, a write to the response's body). The controller handles it
 * like any other failure of the request (500 and the error page), as it does when the database is
 * down; the rest of the request has no session.
 */
public class SessionStoreException
        extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SessionStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
