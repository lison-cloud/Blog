package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.view.AboutText;
import by.bsuir.blog.view.SidebarContent;
import by.bsuir.blog.view.ViewSession;

/** The about page: what the blog is, in the reader's language (view.AboutText), with the sidebar */
public class AboutAction
        implements Action {

    /** The request attribute with the page's Markdown text */
    static final String ABOUT_TEXT = "aboutText";

    private final AboutText aboutText;
    private final SidebarContent sidebar;

    public AboutAction(AboutText aboutText, SidebarContent sidebar) {
        this.aboutText = aboutText;
        this.sidebar = sidebar;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) {
        // the session's language without creating a session, as the page itself reads it
        request.setAttribute(ABOUT_TEXT, this.aboutText.in(ViewSession.language(request)));
        this.sidebar.addTo(request);
        return ActionResult.forward("/WEB-INF/pages/about.jsp");
    }
}
