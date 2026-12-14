package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.repository.FakeWriterRequestRepository;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WriterRequestRefusedException;

class WriterRequestServiceImplTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-07T10:00:00.700Z"), ZoneOffset.UTC);

    private final FakeUserRepository users = new FakeUserRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(this.users, new FakeCategoryRepository(),
            new FakeTagRepository(), this.comments);
    private final FakeWriterRequestRepository requests = new FakeWriterRequestRepository().joining(this.users,
            this.posts, this.comments);
    private final FakeTransactions transactions = new FakeTransactions();
    private final WriterRequestService service = new WriterRequestServiceImpl(this.requests, this.users,
            new FakeUserRoleRepository(), this.transactions, CLOCK);

    private final UserEntity member = user("member", FakeUserRoleRepository.USER);
    private final UserEntity other = user("other", FakeUserRoleRepository.USER);
    private final UserEntity writer = user("writer", FakeUserRoleRepository.WRITER);
    private final UserEntity admin = user("admin", FakeUserRoleRepository.ADMIN);

    private UserEntity user(String login, long roleId) {
        UserEntity user = new UserEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setUserRoleId(roleId);
        return this.users.insert(user);
    }

    private WriterRequestEntity only() {
        assertEquals(1, this.requests.rows().size());
        return this.requests.rows().get(0);
    }

    private WriterRequestRefusedException.Reason refusal(UserEntity user, String note) {
        return assertThrows(WriterRequestRefusedException.class, () -> this.service.ask(user.getId(), note))
                .getReason();
    }

    @Test
    void testAMemberAsksWithANoteAndTheRequestWaits() throws Exception {
        this.service.ask(this.member.getId(), "  I write about databases.\n\nSee my comments.  ");

        WriterRequestEntity stored = only();
        assertEquals(this.member.getId(), stored.getUserId());
        assertEquals("I write about databases.\n\nSee my comments.", stored.getNote(), "trimmed, lines kept");
        assertEquals(WriterRequest.WAITING, stored.getStatus());
        assertEquals(Timestamp.from(Instant.parse("2026-12-07T10:00:00Z")), stored.getCreatedAt(), "whole seconds");
        assertNull(stored.getDecidedAt());
        assertEquals(1, this.transactions.calls());
        WriterRequest latest = this.service.getLatest(this.member.getId()).get();
        assertTrue(latest.isWaiting());
        assertFalse(this.service.getLatest(this.other.getId()).isPresent());
    }

    @Test
    void testOneWaitingRequestAtATime() throws Exception {
        this.service.ask(this.member.getId(), "first");

        assertEquals(WriterRequestRefusedException.Reason.ALREADY_WAITING, refusal(this.member, "second"));
        assertEquals(1, this.requests.rows().size());
        // another member is not concerned
        this.service.ask(this.other.getId(), "mine");
        assertEquals(2, this.requests.rows().size());
    }

    @Test
    void testWritersAdminsAndUnknownUsersCannotAsk() {
        assertEquals(WriterRequestRefusedException.Reason.NOT_A_MEMBER, refusal(this.writer, "x"));
        assertEquals(WriterRequestRefusedException.Reason.NOT_A_MEMBER, refusal(this.admin, "x"));
        assertEquals(WriterRequestRefusedException.Reason.NOT_A_MEMBER,
                assertThrows(WriterRequestRefusedException.class, () -> this.service.ask(99, "x")).getReason());
        assertTrue(this.requests.rows().isEmpty());
    }

    @Test
    void testTheNoteIsRequiredAndShort() {
        assertThrows(ValidationException.class, () -> this.service.ask(this.member.getId(), null));
        assertThrows(ValidationException.class, () -> this.service.ask(this.member.getId(), " \n "));
        assertThrows(ValidationException.class, () -> this.service.ask(this.member.getId(), repeat('a', 501)));
        assertThrows(ValidationException.class, () -> this.service.ask(0, "x"));
        assertTrue(this.requests.rows().isEmpty());
    }

    @Test
    void testANoteOfTheMaximumLengthIsTaken() throws Exception {
        this.service.ask(this.member.getId(), " " + repeat('я', WriterRequestService.MAX_NOTE_LENGTH) + " ");
        assertEquals(WriterRequestService.MAX_NOTE_LENGTH, only().getNote().length());
    }

    private static String repeat(char c, int times) {
        char[] chars = new char[times];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    @Test
    void testApprovingMakesTheMemberAWriter() throws Exception {
        this.service.ask(this.member.getId(), "please");
        long id = only().getId();

        WriterRequest approved = this.service.approve(id).get();

        assertEquals("member", approved.getUserLogin());
        assertTrue(approved.isApproved());
        assertEquals(WriterRequest.APPROVED, only().getStatus());
        assertEquals(Timestamp.from(Instant.parse("2026-12-07T10:00:00Z")), only().getDecidedAt());
        assertEquals(FakeUserRoleRepository.WRITER, this.users.find(this.member.getId()).get().getUserRoleId());
        // decided once: a second approval, or a decline after it, finds nothing waiting
        assertFalse(this.service.approve(id).isPresent());
        assertFalse(this.service.decline(id, "late").isPresent());
        assertEquals(WriterRequest.APPROVED, only().getStatus());
        // and a writer cannot ask again
        assertEquals(WriterRequestRefusedException.Reason.NOT_A_MEMBER, refusal(this.member, "again"));
    }

    @Test
    void testApprovingKeepsTheRoleOfAMemberPromotedMeanwhile() throws Exception {
        this.service.ask(this.member.getId(), "please");
        this.member.setUserRoleId(FakeUserRoleRepository.ADMIN);

        assertTrue(this.service.approve(only().getId()).isPresent());

        assertEquals(FakeUserRoleRepository.ADMIN, this.users.find(this.member.getId()).get().getUserRoleId(),
                "never a demotion");
    }

    @Test
    void testDecliningKeepsTheRoleRecordsTheReasonAndLetsTheMemberAskAgain() throws Exception {
        this.service.ask(this.member.getId(), "please");
        long id = only().getId();

        WriterRequest declined = this.service.decline(id, "  Write a few more comments first.  ").get();

        assertTrue(declined.isDeclined());
        assertEquals("member", declined.getUserLogin());
        assertEquals("Write a few more comments first.", only().getReason());
        assertEquals(FakeUserRoleRepository.USER, this.users.find(this.member.getId()).get().getUserRoleId());
        assertFalse(this.service.approve(id).isPresent(), "decided already");

        this.requests.rows().get(0).setCreatedAt(Timestamp.valueOf("2026-12-01 10:00:00"));
        this.service.ask(this.member.getId(), "again");
        assertEquals(2, this.requests.rows().size());
        assertTrue(this.service.getLatest(this.member.getId()).get().isWaiting(), "the newest is the new one");
    }

    @Test
    void testADeclineWithoutAReasonAndATooLongReason() throws Exception {
        this.service.ask(this.member.getId(), "please");
        long id = only().getId();

        assertThrows(ValidationException.class, () -> this.service.decline(id, repeat('x', 301)));
        assertEquals(WriterRequest.WAITING, only().getStatus());

        assertTrue(this.service.decline(id, "   ").isPresent());
        assertNull(only().getReason());
        assertFalse(this.service.decline(999, null).isPresent());
        assertThrows(ValidationException.class, () -> this.service.approve(0));
    }

    @Test
    void testTheAdminsListHasTheWaitingRequestsOldestFirstWithTheMembersCounts() throws Exception {
        this.service.ask(this.other.getId(), "second");
        this.service.ask(this.member.getId(), "first");
        this.requests.rows().get(1).setCreatedAt(Timestamp.valueOf("2026-12-01 10:00:00"));
        UserEntity third = user("third", FakeUserRoleRepository.USER);
        this.service.ask(third.getId(), "declined");
        this.service.decline(this.requests.rows().get(2).getId(), null);

        Page<WriterRequest> page = this.service.getWaiting(1).get();

        assertEquals(2, page.getTotal());
        assertEquals(Arrays.asList("first", "second"),
                page.getItems().stream().map(WriterRequest::getNote).collect(Collectors.toList()));
        assertEquals("member", page.getItems().get(0).getUserLogin());
        assertEquals(0, page.getItems().get(0).getPosts());
        assertFalse(this.service.getWaiting(2).isPresent());
        assertFalse(this.service.getWaiting(0).isPresent());
    }
}
