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
import by.bsuir.blog.action.impl.ActionFactoryImpl;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.exception.RepositoryException;

public class Controller
    extends HttpServlet {

    private static final Logger LOGGER = LogManager.getLogger(Controller.class);

    private ActionFactory factory;

    @Override
    public void init() throws ServletException {
        super.init();
        try {
            AbstractBaseRepository.initRepository("db.properties");
        } catch (RepositoryException e) {
            throw new ServletException("cannot init repository",e);
        }
        this.factory = ActionFactoryImpl.getInstance();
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
