package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.view.Notice;

/**
 * The admin's moderation queue (decision 11): the comments that wait for approval, oldest first, a
 * page at a time, each with its post, author, date and text, and the buttons to approve or delete it.
 * A page past the last one (the last comment of the last page was just approved) goes back to the
 * first page; a page number that is not a positive number is 404.
 */
public class AdminCommentsAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/adminComments.jsp");
    static final ActionResult PAGE = ActionResult.redirect("/controller?action=adminComments");

    private final PostCommentService postCommentService;

    public AdminCommentsAction(PostCommentService postCommentService) {
        this.postCommentService = postCommentService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        int number = Action.pageParameter(request);
        if (number < 1) {
            return Action.notFound(response);
        }
        Optional<Page<PostComment>> page;
        try {
            page = this.postCommentService.getWaiting(number);
        } catch (PostCommentServiceException e) {
            throw new ActionException(e);
        }
        if (!page.isPresent()) {
            // the queue got shorter since the page was shown; the notice waits for the first page
            return PAGE;
        }
        request.setAttribute("comments", page.get().getItems());
        request.setAttribute("listPage", page.get());
        Notice.take(request);
        return VIEW;
    }

    /** Where an action on a queued comment goes back to: the page of the queue it was sent from */
    static ActionResult listPage(HttpServletRequest request) {
        int page = Action.pageParameter(request);
        return ActionResult.redirect("/controller?action=adminComments" + (page > 1 ? "&page=" + page : ""));
    }
}
