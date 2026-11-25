package by.bsuir.blog;

import java.util.HashMap;
import java.util.Map;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.action.impl.ActionFactoryImpl;
import by.bsuir.blog.action.impl.DefaultAction;
import by.bsuir.blog.action.impl.LoginAction;
import by.bsuir.blog.action.impl.LogoutAction;
import by.bsuir.blog.action.impl.PostDetailAction;
import by.bsuir.blog.action.impl.RelatedPostAction;
import by.bsuir.blog.action.impl.SendCommentAction;
import by.bsuir.blog.action.impl.SendPostAction;
import by.bsuir.blog.action.impl.SignUpAction;
import by.bsuir.blog.action.impl.UserCommentAction;
import by.bsuir.blog.action.impl.UserHomeAction;
import by.bsuir.blog.action.impl.UserPostAction;
import by.bsuir.blog.action.impl.UserProfileAction;
import by.bsuir.blog.action.impl.WritePostAction;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.impl.CategoryServiceImpl;
import by.bsuir.blog.service.impl.PostCommentServiceImpl;
import by.bsuir.blog.service.impl.PostServiceImpl;
import by.bsuir.blog.service.impl.TagServiceImpl;
import by.bsuir.blog.service.impl.UserServiceImpl;

/**
 * Builds the application's objects and connects them: the one place that decides which
 * implementation stands behind each interface. Every object receives what it uses through its
 * constructor, so the order below is the order of the layers, bottom up.
 * <p>
 * {@code PersistenceListener} calls it once at startup. Nothing here connects to the database, so
 * the application starts even when the database is down.
 */
public final class CompositionRoot {

    private CompositionRoot() {
    }

    public static ActionFactory buildActionFactory() {
        // services
        UserService userService = UserServiceImpl.getInstance();
        TagService tagService = TagServiceImpl.getInstance();
        CategoryService categoryService = CategoryServiceImpl.getInstance();
        PostCommentService postCommentService = PostCommentServiceImpl.getInstance();
        PostService postService = PostServiceImpl.getInstance();

        // actions, keyed by the lower-case value of the request's "action" parameter
        Map<String, Action> actions = new HashMap<>();
        Action home = new DefaultAction(postService);
        actions.put("", home);
        actions.put("latestpost", home);
        actions.put("login", new LoginAction(userService));
        actions.put("logout", new LogoutAction());
        actions.put("signup", new SignUpAction(userService));
        actions.put("postdetail", new PostDetailAction(postService));
        actions.put("userprofile", new UserProfileAction(userService));
        actions.put("userpost", new UserPostAction(postService, userService));
        actions.put("usercomment", new UserCommentAction(postService, userService));
        actions.put("writepost", new WritePostAction());
        actions.put("sendpost", new SendPostAction(postService, categoryService, tagService));
        actions.put("sendcomment", new SendCommentAction(postCommentService));
        actions.put("relatedpost", new RelatedPostAction(postService, categoryService, tagService));
        actions.put("userhome", new UserHomeAction(userService));

        return new ActionFactoryImpl(actions);
    }

}
