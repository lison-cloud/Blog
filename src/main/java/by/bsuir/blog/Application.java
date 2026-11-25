package by.bsuir.blog;

import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.security.AccountCheck;

/**
 * What the controller needs from the objects {@link CompositionRoot} builds: the actions, and the
 * check of the session's account that runs before each of them. {@code PersistenceListener} stores it
 * in the {@code ServletContext} under {@link #CONTEXT_ATTRIBUTE}, where the controller finds it.
 */
public final class Application {

    /** The {@code ServletContext} attribute that holds the application */
    public static final String CONTEXT_ATTRIBUTE = Application.class.getName();

    private final ActionFactory actionFactory;
    private final AccountCheck accountCheck;

    public Application(ActionFactory actionFactory, AccountCheck accountCheck) {
        this.actionFactory = actionFactory;
        this.accountCheck = accountCheck;
    }

    public ActionFactory getActionFactory() {
        return actionFactory;
    }

    public AccountCheck getAccountCheck() {
        return accountCheck;
    }
}
