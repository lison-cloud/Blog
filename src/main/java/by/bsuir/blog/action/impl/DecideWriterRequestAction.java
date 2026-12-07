package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WriterRequestServiceException;
import by.bsuir.blog.view.Notice;

/**
 * An admin's decision on a request to become a writer (POST: {@code id}, the list's {@code page}, and
 * for a decline an optional {@code reason}): approving makes the member a writer, which applies on
 * their next request; declining keeps their role and shows them the reason. Goes back to the list
 * with a notice; a request decided meanwhile by another admin is said in the notice, a reason longer
 * than allowed too (nothing is decided then). A missing or malformed id is 404.
 */
public class DecideWriterRequestAction
        implements Action {

    /** The request parameter with the reason for declining */
    static final String REASON_PARAM = "reason";

    private final WriterRequestService writerRequestService;
    private final boolean approve;

    /**
     * @param approve
     *            true for {@code approveWriterRequest}, false for {@code declineWriterRequest}
     */
    public DecideWriterRequestAction(WriterRequestService writerRequestService, boolean approve) {
        this.writerRequestService = writerRequestService;
        this.approve = approve;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long id = Action.idParameter(request, ITEM_ID);
        if (id == 0) {
            return Action.notFound(response);
        }
        try {
            Optional<WriterRequest> decided = this.approve ? this.writerRequestService.approve(id)
                    : this.writerRequestService.decline(id, request.getParameter(REASON_PARAM));
            if (!decided.isPresent()) {
                Notice.flash(request, Notice.failure("blog.writerrequest.gone"));
            } else {
                Notice.flash(request, Notice.success(this.approve ? "blog.writerrequest.approved"
                        : "blog.writerrequest.declined", decided.get().getUserLogin()));
            }
        } catch (ValidationException e) {
            Notice.flash(request, Notice.failure("blog.writerrequest.reasontoolong"));
        } catch (WriterRequestServiceException e) {
            throw new ActionException(e);
        }
        return AdminWriterRequestsAction.listPage(request);
    }
}
