package by.bsuir.blog.action;

import java.util.Optional;

import javax.servlet.http.HttpServletRequest;

public interface ActionFactory {

    /** The action named by the request's {@code action} parameter; empty if no action has that name. */
    Optional<Action> getAction(HttpServletRequest request);
}
