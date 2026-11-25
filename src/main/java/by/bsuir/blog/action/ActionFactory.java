package by.bsuir.blog.action;

import java.util.Optional;
import java.util.Set;

import javax.servlet.http.HttpServletRequest;

public interface ActionFactory {

    /**
     * The {@code ServletContext} attribute that holds the application's action factory.
     * {@code PersistenceListener} sets it at startup and the {@code Controller} reads it.
     */
    String CONTEXT_ATTRIBUTE = ActionFactory.class.getName();

    /**
     * The action named by the request's {@code action} parameter, with its access rule; empty if no
     * action has that name.
     */
    Optional<RegisteredAction> getAction(HttpServletRequest request);

    /** The lower-case names under which actions are registered; "" is the action for no name */
    Set<String> getActionNames();
}
