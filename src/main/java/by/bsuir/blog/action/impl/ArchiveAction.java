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
 * The archive of a month ({@code year} and {@code month}, 1 to 12): a page of the posts published in
 * it that the public sees, newest first. A missing, malformed or out-of-range year or month, a month
 * without visible posts and a page that does not exist are 404, so that the archive reveals no
 * draft or scheduled post and has no empty pages to crawl.
 */
public class ArchiveAction
        implements Action {

    /** The request attributes naming the listed month for main.jsp */
    static final String ARCHIVE_YEAR = "archiveYear";
    static final String ARCHIVE_MONTH = "archiveMonth";

    private final PostService postService;
    private final SidebarContent sidebar;

    public ArchiveAction(PostService postService, SidebarContent sidebar) {
        this.postService = postService;
        this.sidebar = sidebar;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long year = Action.idParameter(request, YEAR_PARAM);
        long month = Action.idParameter(request, MONTH_PARAM);
        if (year == 0 || month == 0 || year > Integer.MAX_VALUE || month > Integer.MAX_VALUE) {
            return Action.notFound(response);
        }
        String language = Action.languageParameter(request);
        Optional<Page<Post>> page;
        try {
            page = this.postService.getMonthPost((int) year, (int) month, language, Action.pageParameter(request));
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        // a month without posts is 404; a month with posts, but none in the filter's language, is
        // listed empty, so that the filter's links never lead to an error page
        if (!page.isPresent() || (page.get().getTotal() == 0 && language == null)) {
            return Action.notFound(response);
        }
        request.setAttribute(ARCHIVE_YEAR, (int) year);
        request.setAttribute(ARCHIVE_MONTH, (int) month);
        PostList.show(request, page.get());
        this.sidebar.addTo(request);
        return ActionResult.forward("/WEB-INF/pages/main.jsp");
    }
}
