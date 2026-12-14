package by.bsuir.blog.action;

import java.util.Objects;

import by.bsuir.blog.security.AccessRule;

/**
 * An action together with the rule that says who may run it and how. The action factory holds only
 * these, so an action cannot be registered without a rule.
 */
public final class RegisteredAction {

    private final AccessRule rule;
    private final Action action;

    public RegisteredAction(AccessRule rule, Action action) {
        this.rule = Objects.requireNonNull(rule, "rule");
        this.action = Objects.requireNonNull(action, "action");
    }

    public AccessRule getRule() {
        return this.rule;
    }

    public Action getAction() {
        return this.action;
    }

}
