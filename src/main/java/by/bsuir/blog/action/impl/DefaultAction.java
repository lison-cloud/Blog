package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.SidebarContent;

/**
 * The feed: a page of the published posts, the pinned ones first, then newest first; a page that does
 * not exist is 404
 */
public class DefaultAction
        implements Action {

    private final PostService postService;
    private final SidebarContent sidebar;

    public DefaultAction(PostService postService, SidebarContent sidebar) {
        this.postService = postService;
        this.sidebar = sidebar;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        Optional<Page<Post>> page;
        try {
            page = this.postService.getFeed(Action.languageParameter(request), Action.pageParameter(request));
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException("Can't get posts", e);
        }
        if (!page.isPresent()) {
            return Action.notFound(response);
        }
        PostList.show(request, page.get());
        // the pinned posts come first here, and their cards say so
        request.setAttribute(PostList.PINNED_FIRST, Boolean.TRUE);
        this.sidebar.addTo(request);
        return ActionResult.forward("/WEB-INF/pages/main.jsp");
    }

}
