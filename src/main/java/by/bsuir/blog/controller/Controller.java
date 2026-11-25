package by.bsuir.blog.controller;

import java.io.IOException;
import java.util.Optional;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.action.exception.ActionException;

public class Controller
    extends HttpServlet {

    private static final Logger LOGGER = LogManager.getLogger(Controller.class);

    private ActionFactory factory;

    /** Takes the action factory that PersistenceListener built and stored in the ServletContext */
    @Override
    public void init() throws ServletException {
        super.init();
        Object attribute = getServletContext().getAttribute(ActionFactory.CONTEXT_ATTRIBUTE);
        if (!(attribute instanceof ActionFactory)) {
            throw new ServletException("No action factory in the ServletContext attribute "
                    + ActionFactory.CONTEXT_ATTRIBUTE + ": PersistenceListener must be declared in web.xml"
                    + " and must have started without errors");
        }
        this.factory = (ActionFactory) attribute;
    }

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        try {
            Optional<Action> action = factory.getAction(request);
            if (!action.isPresent()) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            String view = action.get().execute(request, response);
            if (!view.startsWith("/blog")) {
                request.getRequestDispatcher(view).forward(request, response);
            } else {
                response.sendRedirect(view);
            }
        } catch (ActionException | ServletException | IOException | RuntimeException e) {
            // the query string is left out of the log because it can hold a password
            LOGGER.error("Failed to handle " + request.getMethod() + " " + request.getRequestURI()
                    + " action=" + request.getParameter("action"), e);
            if (!response.isCommitted()) {
                // web.xml maps 500 to the error page; the client sees no stack trace
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
        }
    }

    @Override
    public void destroy() {
        super.destroy();
    }
}
