package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.view.SidebarContent;

/**
 * The tag index: every tag with visible posts and how many, each linked to its page of posts
 * (request attribute {@code tags})
 */
public class TagIndexAction
        implements Action {

    private final PostService postService;
    private final SidebarContent sidebar;

    public TagIndexAction(PostService postService, SidebarContent sidebar) {
        this.postService = postService;
        this.sidebar = sidebar;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        try {
            request.setAttribute("tags", this.postService.getTagIndex());
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        this.sidebar.addTo(request);
        return ActionResult.forward("/WEB-INF/pages/tagIndex.jsp");
    }
}
