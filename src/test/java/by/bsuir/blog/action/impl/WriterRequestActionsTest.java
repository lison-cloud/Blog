package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.repository.FakeWriterRequestRepository;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.impl.WriterRequestServiceImpl;
import by.bsuir.blog.view.Notice;

/** Requests to become a writer (S15) through the actions: the member's page and form, the admin's list and decisions */
class WriterRequestActionsTest {

    private final ActionFixture blog = new ActionFixture();
    private final FakeWriterRequestRepository requests = new FakeWriterRequestRepository().joining(this.blog.users,
            this.blog.posts, this.blog.comments);
    private final WriterRequestService service = new WriterRequestServiceImpl(this.requests, this.blog.users,
            new FakeUserRoleRepository(), new FakeTransactions(), ActionFixture.CLOCK);

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();
    private Notice lastNotice;

    WriterRequestActionsTest() throws Exception {
        // the stored roles, as AccountCheck keeps the session's in step with them
        role(this.blog.anna, FakeUserRoleRepository.WRITER);
        role(this.blog.boris, FakeUserRoleRepository.WRITER);
        role(this.blog.carl, FakeUserRoleRepository.USER);
        role(this.blog.admin, FakeUserRoleRepository.ADMIN);
    }

    private void role(SessionUser user, long roleId) throws Exception {
        this.blog.users.find(user.getId()).get().setUserRoleId(roleId);
    }

    private FakeHttpServletRequest page(SessionUser user) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("GET", user);
        assertEquals(WriterRequestAction.VIEW,
                new WriterRequestAction(this.service).execute(request.proxy(), this.response.proxy()));
        return request;
    }

    private ActionResult send(SessionUser user, String note, FakeHttpServletResponse to) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("POST", user);
        if (note != null) {
            request.param("note", note);
        }
        ActionResult result = new SendWriterRequestAction(this.service).execute(request.proxy(), to.proxy());
        this.lastNotice = (Notice) request.session().attribute(Notice.ATTRIBUTE);
        this.lastRequest = request;
        return result;
    }

    private FakeHttpServletRequest lastRequest;

    private ActionResult decide(boolean approve, long id, String reason, String page) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.admin).param("id", "" + id);
        if (reason != null) {
            request.param("reason", reason);
        }
        if (page != null) {
            request.param("page", page);
        }
        ActionResult result = new DecideWriterRequestAction(this.service, approve).execute(request.proxy(),
                this.response.proxy());
        this.lastNotice = (Notice) request.session().attribute(Notice.ATTRIBUTE);
        return result;
    }

    private WriterRequestEntity only() {
        assertEquals(1, this.requests.rows().size());
        return this.requests.rows().get(0);
    }

    @Test
    void testAMemberWithoutARequestSeesTheForm() throws Exception {
        FakeHttpServletRequest request = page(this.blog.carl);

        assertEquals(true, request.attribute("mayAsk"));
        assertNull(request.attribute("writerRequest"));
    }

    @Test
    void testAWriterOrAnAdminSeesNoFormAndMayNotSend() throws Exception {
        assertEquals(false, page(this.blog.anna).attribute("mayAsk"));
        assertEquals(false, page(this.blog.admin).attribute("mayAsk"));

        for (SessionUser user : Arrays.asList(this.blog.anna, this.blog.admin)) {
            FakeHttpServletResponse refused = new FakeHttpServletResponse();
            assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"), send(user, "let me", refused));
            assertEquals(HttpServletResponse.SC_FORBIDDEN, refused.status());
        }
        assertTrue(this.requests.rows().isEmpty());
    }

    @Test
    void testAMemberSendsARequestAndThenSeesItWaiting() throws Exception {
        assertEquals(WriterRequestAction.PAGE, send(this.blog.carl, "About PostgreSQL.", this.response));

        assertEquals("blog.writerrequest.sent", this.lastNotice.getKey());
        assertEquals("About PostgreSQL.", only().getNote());
        assertEquals(this.blog.carl.getId(), only().getUserId());
        FakeHttpServletRequest shown = page(this.blog.carl);
        assertTrue(((WriterRequest) shown.attribute("writerRequest")).isWaiting());
        assertEquals(false, shown.attribute("mayAsk"));

        // a second request while it waits is refused with a notice
        assertEquals(WriterRequestAction.PAGE, send(this.blog.carl, "Again.", this.response));
        assertEquals("blog.writerrequest.alreadywaiting", this.lastNotice.getKey());
        assertTrue(this.lastNotice.isFailure());
        assertEquals(1, this.requests.rows().size());
    }

    @Test
    void testABlankOrTooLongNoteShowsTheFormAgainWithTheTypedText() throws Exception {
        for (String note : Arrays.asList(null, "  \n ", new String(new char[501]).replace('\0', 'a'))) {
            assertEquals(WriterRequestAction.VIEW, send(this.blog.carl, note, this.response));
            assertEquals(true, this.lastRequest.attribute("writerrequest_failure"));
            assertEquals("blog.writerrequest.noteinvalid", this.lastRequest.attribute("failure_message"));
            assertEquals(note, this.lastRequest.attribute("noteText"));
            assertEquals(true, this.lastRequest.attribute("mayAsk"));
        }
        assertTrue(this.requests.rows().isEmpty());
    }

    @Test
    void testTheAdminsListHasTheWaitingRequests() throws Exception {
        send(this.blog.carl, "About PostgreSQL.", this.response);
        FakeHttpServletRequest request = ActionFixture.request("GET", this.blog.admin);

        assertEquals(AdminWriterRequestsAction.VIEW,
                new AdminWriterRequestsAction(this.service).execute(request.proxy(), this.response.proxy()));

        @SuppressWarnings("unchecked")
        List<WriterRequest> listed = (List<WriterRequest>) request.attribute("requests");
        assertEquals(1, listed.size());
        assertEquals("carl", listed.get(0).getUserLogin());
        // a page past the last goes back to the first; a malformed one is 404
        FakeHttpServletRequest past = ActionFixture.request("GET", this.blog.admin).param("page", "2");
        assertEquals(AdminWriterRequestsAction.PAGE,
                new AdminWriterRequestsAction(this.service).execute(past.proxy(), this.response.proxy()));
        FakeHttpServletRequest malformed = ActionFixture.request("GET", this.blog.admin).param("page", "-1");
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                new AdminWriterRequestsAction(this.service).execute(malformed.proxy(), this.response.proxy()));
    }

    @Test
    void testApprovingMakesTheMemberAWriterWithANotice() throws Exception {
        send(this.blog.carl, "About PostgreSQL.", this.response);

        assertEquals(ActionResult.redirect("/controller?action=adminWriterRequests&page=2"),
                decide(true, only().getId(), null, "2"));

        assertEquals("blog.writerrequest.approved", this.lastNotice.getKey());
        assertEquals(Arrays.asList("carl"), this.lastNotice.getArgs());
        assertEquals(FakeUserRoleRepository.WRITER, this.blog.users.find(this.blog.carl.getId()).get().getUserRoleId());
        assertEquals(WriterRequest.APPROVED, only().getStatus());

        decide(false, only().getId(), "too late", null);
        assertEquals("blog.writerrequest.gone", this.lastNotice.getKey());
        assertEquals(WriterRequest.APPROVED, only().getStatus());
    }

    @Test
    void testDecliningShowsTheReasonToTheMemberWhoMayAskAgain() throws Exception {
        send(this.blog.carl, "About PostgreSQL.", this.response);

        assertEquals(ActionResult.redirect("/controller?action=adminWriterRequests"),
                decide(false, only().getId(), "Comment a little more first.", null));

        assertEquals("blog.writerrequest.declined", this.lastNotice.getKey());
        assertEquals(FakeUserRoleRepository.USER, this.blog.users.find(this.blog.carl.getId()).get().getUserRoleId());
        FakeHttpServletRequest shown = page(this.blog.carl);
        WriterRequest declined = (WriterRequest) shown.attribute("writerRequest");
        assertTrue(declined.isDeclined());
        assertEquals("Comment a little more first.", declined.getReason());
        assertEquals(true, shown.attribute("mayAsk"));
    }

    @Test
    void testATooLongReasonDecidesNothing() throws Exception {
        send(this.blog.carl, "About PostgreSQL.", this.response);

        decide(false, only().getId(), new String(new char[301]).replace('\0', 'x'), null);

        assertEquals("blog.writerrequest.reasontoolong", this.lastNotice.getKey());
        assertEquals(WriterRequest.WAITING, only().getStatus());
    }

    @Test
    void testAMissingOrMalformedIdIsNotFound() throws Exception {
        for (boolean approve : new boolean[] { true, false }) {
            FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.admin).param("id", "x");
            assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                    new DecideWriterRequestAction(this.service, approve).execute(request.proxy(), this.response.proxy()));
        }
    }
}
