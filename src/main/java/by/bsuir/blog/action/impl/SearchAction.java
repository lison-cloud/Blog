package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Search (GET, anyone): a page of the posts whose title or text contains the text in {@code q}, among
 * those the reader may see (published ones, and their own drafts and scheduled posts). Without a text
 * the page shows a hint, not every post; a page past the last is 404. The view prints the text with
 * {@code c:out}.
 */
public class SearchAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/search.jsp");

    private final PostService postService;

    public SearchAction(PostService postService) {
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        String text = request.getParameter(SEARCH_TEXT);
        if (text == null || text.trim().isEmpty()) {
            return VIEW;
        }
        long viewerId = SessionUser.of(request).map(SessionUser::getId).orElse(0L);

        Optional<Page<Post>> page;
        try {
            page = this.postService.search(text, viewerId, Action.languageParameter(request),
                    Action.pageParameter(request));
        } catch (ValidationException e) {
            return VIEW;
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        if (!page.isPresent()) {
            return Action.notFound(response);
        }
        request.setAttribute("searchText", text.trim());
        PostList.show(request, page.get());
        return VIEW;
    }
}
