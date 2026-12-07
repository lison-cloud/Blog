package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.exception.WriterRequestServiceException;
import by.bsuir.blog.view.Notice;

/**
 * The admin's list of requests to become a writer that wait (S15), oldest first, a page at a time:
 * each with the member's login, note, date and numbers of posts and comments, Approve, and Decline
 * with an optional reason. A page past the last one (its last request was just decided) goes back to
 * the first page; a page number that is not a positive number is 404.
 */
public class AdminWriterRequestsAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/adminWriterRequests.jsp");
    static final ActionResult PAGE = ActionResult.redirect("/controller?action=adminWriterRequests");

    private final WriterRequestService writerRequestService;

    public AdminWriterRequestsAction(WriterRequestService writerRequestService) {
        this.writerRequestService = writerRequestService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        int number = Action.pageParameter(request);
        if (number < 1) {
            return Action.notFound(response);
        }
        Optional<Page<WriterRequest>> page;
        try {
            page = this.writerRequestService.getWaiting(number);
        } catch (WriterRequestServiceException e) {
            throw new ActionException(e);
        }
        if (!page.isPresent()) {
            return PAGE;
        }
        request.setAttribute("requests", page.get().getItems());
        request.setAttribute("listPage", page.get());
        Notice.take(request);
        return VIEW;
    }

    /** Where a decision goes back to: the page of the list it was sent from */
    static ActionResult listPage(HttpServletRequest request) {
        int page = Action.pageParameter(request);
        return ActionResult.redirect("/controller?action=adminWriterRequests" + (page > 1 ? "&page=" + page : ""));
    }
}
