package by.bsuir.blog.action.impl;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;

import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.action.RegisteredAction;

public class ActionFactoryImpl
        implements ActionFactory {

    private final static String ACTION = "action";
    private final static String DEFAULT_ACTION = "";

    private final Map<String, RegisteredAction> actions;

    /**
     * A factory over the given actions, keyed by the lower-case value of the {@code action}
     * parameter; the key "" is the action for a request without one.
     */
    public ActionFactoryImpl(Map<String, RegisteredAction> actions) {
        this.actions = Collections.unmodifiableMap(new HashMap<>(actions));
    }

    @Override
    public Optional<RegisteredAction> getAction(HttpServletRequest request) {
        String actParametr = request.getParameter(ACTION);
        if (actParametr == null)
            actParametr = DEFAULT_ACTION;
        return Optional.ofNullable(actions.get(actParametr.toLowerCase(Locale.ROOT)));
    }

    @Override
    public Set<String> getActionNames() {
        return this.actions.keySet();
    }

}
