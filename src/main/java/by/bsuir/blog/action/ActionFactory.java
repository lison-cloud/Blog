package by.bsuir.blog.action;

import java.util.Optional;

import javax.servlet.http.HttpServletRequest;

public interface ActionFactory {

    /**
     * The {@code ServletContext} attribute that holds the application's action factory.
     * {@code PersistenceListener} sets it at startup and the {@code Controller} reads it.
     */
    String CONTEXT_ATTRIBUTE = ActionFactory.class.getName();

    /** The action named by the request's {@code action} parameter; empty if no action has that name. */
    Optional<Action> getAction(HttpServletRequest request);
}
