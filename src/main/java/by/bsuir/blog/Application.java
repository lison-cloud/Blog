package by.bsuir.blog;

import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.view.NavigationMenu;

/**
 * What the controller needs from the objects {@link CompositionRoot} builds: the actions, the check
 * of the session's account that runs before each of them, and the navbar's categories. {@code PersistenceListener} stores it
 * in the {@code ServletContext} under {@link #CONTEXT_ATTRIBUTE}, where the controller finds it.
 */
public final class Application {

    /** The {@code ServletContext} attribute that holds the application */
    public static final String CONTEXT_ATTRIBUTE = Application.class.getName();

    private final ActionFactory actionFactory;
    private final AccountCheck accountCheck;
    private final NavigationMenu navigationMenu;

    public Application(ActionFactory actionFactory, AccountCheck accountCheck, NavigationMenu navigationMenu) {
        this.actionFactory = actionFactory;
        this.accountCheck = accountCheck;
        this.navigationMenu = navigationMenu;
    }

    public ActionFactory getActionFactory() {
        return actionFactory;
    }

    public AccountCheck getAccountCheck() {
        return accountCheck;
    }

    public NavigationMenu getNavigationMenu() {
        return navigationMenu;
    }
}
