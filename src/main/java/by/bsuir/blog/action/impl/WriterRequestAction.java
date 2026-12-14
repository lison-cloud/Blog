package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WriterRequestServiceException;
import by.bsuir.blog.view.Notice;

/**
 * The logged-in member's "Become a writer" page (S15): the state of their newest request (waiting,
 * approved, or declined with the admin's reason) and, for a member with the role user and no waiting
 * request, the form to ask. A writer or an admin sees that they may write already.
 */
public class WriterRequestAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/writerRequest.jsp");
    static final ActionResult PAGE = ActionResult.redirect("/controller?action=writerRequest");

    private final WriterRequestService writerRequestService;

    public WriterRequestAction(WriterRequestService writerRequestService) {
        this.writerRequestService = writerRequestService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        Notice.take(request);
        return show(this.writerRequestService, request);
    }

    /**
     * Sets {@code writerRequest} (the newest request, if any) and {@code mayAsk} and returns the page;
     * the form's action calls it to show the page again after a refused note
     */
    static ActionResult show(WriterRequestService writerRequestService, HttpServletRequest request)
            throws ActionException {
        SessionUser user = SessionUser.current(request);
        try {
            Optional<WriterRequest> latest = writerRequestService.getLatest(user.getId());
            latest.ifPresent(found -> request.setAttribute("writerRequest", found));
            request.setAttribute("mayAsk", !user.isWriter() && !latest.map(WriterRequest::isWaiting).orElse(false));
        } catch (ValidationException | WriterRequestServiceException e) {
            throw new ActionException(e);
        }
        return VIEW;
    }
}
