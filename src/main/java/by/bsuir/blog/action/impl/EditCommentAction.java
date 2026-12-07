package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.security.CommentVisibility;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.ServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * The form to edit one's own comment (GET), which posts to {@link UpdateCommentAction}. Only the
 * comment's author may edit it, compared by user id on the stored comment; admins may delete other
 * people's comments but not change them. An unknown comment, and a comment on a post the user may not
 * see ({@link PostVisibility}), is 404; someone else's is 403.
 */
public class EditCommentAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/commentEdit.jsp");

    private final PostCommentService postCommentService;
    private final PostService postService;

    public EditCommentAction(PostCommentService postCommentService, PostService postService) {
        this.postCommentService = postCommentService;
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        Optional<ActionResult> refused = load(this.postCommentService, this.postService, request, response);
        return refused.orElse(VIEW);
    }

    /**
     * Reads the comment named by the request's {@code commentId} and its post, and sets them as the
     * request attributes {@code comment} and {@code post}, if the logged-in user may edit it; else the
     * answer to give instead: 404 for no comment, or a post the user may not see (checked first, so a
     * draft's comments are not revealed), 403 for someone else's comment
     */
    static Optional<ActionResult> load(PostCommentService postCommentService, PostService postService,
            HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        long commentId = Action.idParameter(request, COMMENT_ID);
        if (commentId == 0) {
            return Optional.of(Action.notFound(response));
        }
        try {
            Optional<PostComment> comment = postCommentService.getById(commentId);
            // someone else's waiting comment is 404, as on the post, so that it is not revealed
            if (!comment.isPresent() || !CommentVisibility.isVisible(comment.get(), Optional.of(user))) {
                return Optional.of(Action.notFound(response));
            }
            Optional<Post> post = postService.getById(comment.get().getPostId());
            if (!post.isPresent() || !PostVisibility.isVisible(post.get(), Optional.of(user))) {
                return Optional.of(Action.notFound(response));
            }
            if (!user.mayEdit(comment.get().getUserId())) {
                return Optional.of(Action.forbidden(response));
            }
            request.setAttribute("comment", comment.get());
            request.setAttribute("post", post.get());
            return Optional.empty();
        } catch (ValidationException e) {
            return Optional.of(Action.notFound(response));
        } catch (ServiceException e) {
            throw new ActionException(e);
        }
    }
}
