package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.CommentVisibility;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.ReactionService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ReactionServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;
import by.bsuir.blog.view.SidebarContent;

/**
 * Shows a post with its comments and the posts related to it (same category or a shared tag). A post
 * that does not exist, and a draft the user may not see ({@link PostVisibility}), is 404. Comments
 * waiting for approval are shown only to their author and admins ({@link CommentVisibility}).
 */
public class PostDetailAction
        implements Action {

    /** The request attribute with the posts related to the shown one (a list of dto.Post) */
    static final String RELATED_POSTS = "relatedPosts";

    /** The request attribute with the post's likes and the viewer's own (a dto.Reactions) */
    static final String REACTIONS = "reactions";

    private final PostService postService;
    private final ReactionService reactionService;
    private final SidebarContent sidebar;

    public PostDetailAction(PostService postService, ReactionService reactionService, SidebarContent sidebar) {
        this.postService = postService;
        this.reactionService = reactionService;
        this.sidebar = sidebar;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String postSlug = (String) request.getParameter(SLUG_PARAM);

        Optional<Post> post;
        try {
            post = this.postService.getBySlug(postSlug);
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }

        // a draft is 404 for everyone but its author and admins, like a post that does not exist
        Optional<SessionUser> viewer = SessionUser.of(request);
        if (!post.isPresent() || !PostVisibility.isVisible(post.get(), viewer))
            return Action.notFound(response);

        // comments waiting for approval only for their author and admins
        request.setAttribute("post", CommentVisibility.keepVisible(post.get(), viewer));
        // after pinning or unpinning (PinPostAction)
        Notice.take(request);
        try {
            // only posts the public sees, also under a draft its author is reading
            request.setAttribute(RELATED_POSTS, this.postService.getRelated(post.get().getId()));
            // how many like it, and whether the viewer does (S14), in one query
            request.setAttribute(REACTIONS, this.reactionService.getReactions(post.get().getId(),
                    viewer.map(SessionUser::getId).orElse(0L)));
        } catch (ValidationException | PostServiceException | ReactionServiceException e) {
            throw new ActionException(e);
        }
        this.sidebar.addTo(request);
        return ActionResult.forward("/WEB-INF/pages/postDetail.jsp");
    }

}
