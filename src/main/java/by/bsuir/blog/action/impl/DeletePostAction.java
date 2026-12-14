package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Deletes a post with its comments and tag links, in two steps: a GET (with {@code postSlug}) only
 * asks for confirmation on a page of its own, and the POST from that page (with {@code postId})
 * deletes. Its author may delete it, and an admin may delete any post; the check is made on the
 * stored post with the session user in both steps. An unknown post is 404, someone else's 403.
 * Afterwards the author goes to their list of posts, an admin who deleted another member's post to
 * the home page.
 */
public class DeletePostAction
        implements Action {

    static final ActionResult CONFIRM_VIEW = ActionResult.forward("/WEB-INF/pages/postDelete.jsp");

    private final PostService postService;

    public DeletePostAction(PostService postService) {
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        boolean confirmed = AccessRule.POST.equals(request.getMethod());

        Optional<Post> post;
        try {
            if (confirmed) {
                long postId = Action.idParameter(request, POST_ID);
                post = postId == 0 ? Optional.empty() : this.postService.getById(postId);
            } else {
                post = this.postService.getBySlug(request.getParameter(SLUG_PARAM));
            }
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        // someone else's draft is 404, as on its page, so that its existence is not revealed
        if (!post.isPresent() || !PostVisibility.isVisible(post.get(), Optional.of(user))) {
            return Action.notFound(response);
        }
        if (!user.mayDelete(post.get().getUserLogin())) {
            return Action.forbidden(response);
        }

        if (!confirmed) {
            request.setAttribute("post", post.get());
            return CONFIRM_VIEW;
        }
        try {
            this.postService.delete(post.get().getId());
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException(e);
        }
        if (user.isAuthor(post.get().getUserLogin())) {
            return ActionResult.redirect(
                    "/controller?action=userPost&" + USER_LOGIN + "=" + PostEditor.encode(user.getLogin()));
        }
        return ActionResult.home();
    }

}
