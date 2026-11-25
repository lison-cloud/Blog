package by.bsuir.blog.action.impl;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import javax.servlet.http.HttpServletRequest;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionFactory;

public class ActionFactoryImpl
        implements ActionFactory {

    private final static String ACTION = "action";
    private final static String DEFAULT_ACTION = "";

    private final Map<String, Action> actions;

    /**
     * A factory over the given actions, keyed by the lower-case value of the {@code action}
     * parameter; the key "" is the action for a request without one.
     */
    public ActionFactoryImpl(Map<String, Action> actions) {
        this.actions = Collections.unmodifiableMap(new HashMap<>(actions));
    }

    @Override
    public Optional<Action> getAction(HttpServletRequest request) {
        String actParametr = request.getParameter(ACTION);
        if (actParametr == null)
            actParametr = DEFAULT_ACTION;
        return Optional.ofNullable(actions.get(actParametr.toLowerCase(Locale.ROOT)));
    }

}
