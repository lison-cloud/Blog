package by.bsuir.blog.action;

import java.util.Optional;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;

public interface ActionFactory {

    /**
     * The action named by the request's {@code action} parameter, with its access rule; empty if no
     * action has that name.
     */
    Optional<RegisteredAction> getAction(HttpServletRequest request);

    /** The lower-case names under which actions are registered; "" is the action for no name */
    Set<String> getActionNames();
}
