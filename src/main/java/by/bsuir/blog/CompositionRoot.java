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
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.UserRoleRepository;
import by.bsuir.blog.repository.impl.CategoryRepositoryImpl;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.TagRepositoryImpl;
import by.bsuir.blog.repository.impl.UserInfoRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRoleRepositoryImpl;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.UserInfoService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.impl.CategoryServiceImpl;
import by.bsuir.blog.service.impl.PostCommentServiceImpl;
import by.bsuir.blog.service.impl.PostServiceImpl;
import by.bsuir.blog.service.impl.TagServiceImpl;
import by.bsuir.blog.service.impl.UserInfoServiceImpl;
import by.bsuir.blog.service.impl.UserServiceImpl;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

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
        // repositories
        UserRepository userRepository = UserRepositoryImpl.getInstance();
        UserRoleRepository userRoleRepository = UserRoleRepositoryImpl.getInstance();
        UserInfoRepository userInfoRepository = UserInfoRepositoryImpl.getInstance();
        PostRepository postRepository = PostRepositoryImpl.getInstance();
        PostCommentRepository postCommentRepository = PostCommentRepositoryImpl.getInstance();
        CategoryRepository categoryRepository = CategoryRepositoryImpl.getInstance();
        TagRepository tagRepository = TagRepositoryImpl.getInstance();

        // services; some use other services, which must therefore be built first
        UserInfoService userInfoService = new UserInfoServiceImpl(userInfoRepository);
        UserService userService = new UserServiceImpl(userRepository, userRoleRepository, userInfoService,
                new AuthenticationUtilImpl());
        TagService tagService = new TagServiceImpl(tagRepository);
        CategoryService categoryService = new CategoryServiceImpl(categoryRepository);
        PostCommentService postCommentService = new PostCommentServiceImpl(postRepository, postCommentRepository);
        PostService postService = new PostServiceImpl(postRepository, userRepository, categoryRepository,
                postCommentService, tagService);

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
