package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.impl.PostCommentServiceImpl;

class SendCommentActionTest {

    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(new FakeCategoryRepository(),
            new FakeTagRepository(), this.comments);

    private final Action action = new SendCommentAction(new PostCommentServiceImpl(this.posts, this.comments));

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    SendCommentActionTest() {
        PostEntity post = new PostEntity();
        post.setSlug("pools");
        this.posts.insert(post);
    }

    /** A comment from the logged-in user anna */
    private static FakeHttpServletRequest comment(String slug, String text) {
        return FakeHttpServletRequest.post()
                .session(new FakeHttpSession().with(SessionUser.ATTRIBUTE, new SessionUser(7, "anna", "user")))
                .param(Action.SLUG_PARAM, slug).param(Action.COMMENT_CONTENT, text);
    }

    @Test
    void testCommentOnAnExistingPostIsStored() throws Exception {
        String view = this.action.execute(comment("pools", "Nice post").proxy(), this.response.proxy());

        assertEquals("/blog", view);
        assertEquals(HttpServletResponse.SC_OK, this.response.status());
        assertEquals("Nice post", this.comments.rows().get(0).getText());
        assertEquals("anna", this.comments.rows().get(0).getUserLogin());
    }

    @Test
    void testCommentOnAMissingPostIsNotFound() throws Exception {
        String view = this.action.execute(comment("no-such-post", "Nice post").proxy(), this.response.proxy());

        assertEquals("/WEB-INF/pages/notFound.jsp", view);
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertTrue(this.comments.rows().isEmpty());
    }

}
