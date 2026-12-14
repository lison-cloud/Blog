package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WriterRequestRefusedException;
import by.bsuir.blog.service.exception.WriterRequestServiceException;
import by.bsuir.blog.view.Notice;

/**
 * Sends the logged-in member's request to become a writer (POST from the "Become a writer" page:
 * {@code note}) and goes back to that page with a notice. A blank or too long note shows the form
 * again with its message and the typed text; a request while another waits is said in a notice. A
 * writer or an admin may not ask: 403, as the role from the session (checked against the stored one by
 * AccountCheck) says, and as the service finds it.
 */
public class SendWriterRequestAction
        implements Action {

    /** The request parameter with the member's note */
    static final String NOTE_PARAM = "note";

    private final WriterRequestService writerRequestService;

    public SendWriterRequestAction(WriterRequestService writerRequestService) {
        this.writerRequestService = writerRequestService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        if (user.isWriter()) {
            return Action.forbidden(response);
        }
        String note = request.getParameter(NOTE_PARAM);
        try {
            this.writerRequestService.ask(user.getId(), note);
        } catch (ValidationException e) {
            request.setAttribute("writerrequest_failure", true);
            request.setAttribute("failure_message", "blog.writerrequest.noteinvalid");
            request.setAttribute("noteText", note);
            return WriterRequestAction.show(this.writerRequestService, request);
        } catch (WriterRequestRefusedException e) {
            if (e.getReason() == WriterRequestRefusedException.Reason.NOT_A_MEMBER) {
                return Action.forbidden(response);
            }
            Notice.flash(request, Notice.failure("blog.writerrequest.alreadywaiting"));
            return WriterRequestAction.PAGE;
        } catch (WriterRequestServiceException e) {
            throw new ActionException(e);
        }
        Notice.flash(request, Notice.success("blog.writerrequest.sent"));
        return WriterRequestAction.PAGE;
    }
}
