package by.bsuir.blog;

import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.health.DatabaseReadiness;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.service.SessionService;
import by.bsuir.blog.view.NavigationMenu;

/**
 * What the web layer needs from the objects {@link CompositionRoot} builds: the actions, the check
 * of the session's account that runs before each of them, and the navbar's categories, which the
 * controller uses, the session store, which {@code SessionFilter} uses, and the database's readiness,
 * which {@code HealthServlet} reports. {@code PersistenceListener} stores it in the
 * {@code ServletContext} under {@link #CONTEXT_ATTRIBUTE}, where all three find it.
 */
public final class Application {

    /** The {@code ServletContext} attribute that holds the application */
    public static final String CONTEXT_ATTRIBUTE = Application.class.getName();

    private final ActionFactory actionFactory;
    private final AccountCheck accountCheck;
    private final NavigationMenu navigationMenu;
    private final SessionService sessionService;
    private final DatabaseReadiness databaseReadiness;

    public Application(ActionFactory actionFactory, AccountCheck accountCheck, NavigationMenu navigationMenu,
            SessionService sessionService, DatabaseReadiness databaseReadiness) {
        this.actionFactory = actionFactory;
        this.accountCheck = accountCheck;
        this.navigationMenu = navigationMenu;
        this.sessionService = sessionService;
        this.databaseReadiness = databaseReadiness;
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

    public SessionService getSessionService() {
        return sessionService;
    }

    public DatabaseReadiness getDatabaseReadiness() {
        return databaseReadiness;
    }
}
