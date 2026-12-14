package by.bsuir.blog;

import static by.bsuir.blog.security.Access.ADMIN;
import static by.bsuir.blog.security.Access.ANYONE;
import static by.bsuir.blog.security.Access.MEMBER;
import static by.bsuir.blog.security.Access.WRITER;
import static by.bsuir.blog.security.AccessRule.get;
import static by.bsuir.blog.security.AccessRule.getAndPost;
import static by.bsuir.blog.security.AccessRule.post;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.action.RegisteredAction;
import by.bsuir.blog.action.impl.AboutAction;
import by.bsuir.blog.action.impl.ActionFactoryImpl;
import by.bsuir.blog.action.impl.AdminCategoriesAction;
import by.bsuir.blog.action.impl.AdminCommentsAction;
import by.bsuir.blog.action.impl.AdminTagsAction;
import by.bsuir.blog.action.impl.AdminUsersAction;
import by.bsuir.blog.action.impl.AdminWriterRequestsAction;
import by.bsuir.blog.action.impl.ApproveCommentAction;
import by.bsuir.blog.action.impl.ArchiveAction;
import by.bsuir.blog.action.impl.CreateCategoryAction;
import by.bsuir.blog.action.impl.DecideWriterRequestAction;
import by.bsuir.blog.action.impl.DeleteCategoryAction;
import by.bsuir.blog.action.impl.RenameCategoryAction;
import by.bsuir.blog.action.impl.RenameTagAction;
import by.bsuir.blog.action.impl.ChangePasswordAction;
import by.bsuir.blog.action.impl.ChangeRoleAction;
import by.bsuir.blog.action.impl.DefaultAction;
import by.bsuir.blog.action.impl.DeleteCommentAction;
import by.bsuir.blog.action.impl.DeletePostAction;
import by.bsuir.blog.action.impl.DeleteTagAction;
import by.bsuir.blog.action.impl.DeleteUserAction;
import by.bsuir.blog.action.impl.DeleteWaitingCommentAction;
import by.bsuir.blog.action.impl.EditCommentAction;
import by.bsuir.blog.action.impl.EditPostAction;
import by.bsuir.blog.action.impl.LikePostAction;
import by.bsuir.blog.action.impl.LoginAction;
import by.bsuir.blog.action.impl.LogoutAction;
import by.bsuir.blog.action.impl.MergeTagAction;
import by.bsuir.blog.action.impl.PinPostAction;
import by.bsuir.blog.action.impl.PostDetailAction;
import by.bsuir.blog.action.impl.RelatedPostAction;
import by.bsuir.blog.action.impl.RobotsAction;
import by.bsuir.blog.action.impl.RssAction;
import by.bsuir.blog.action.impl.ResetPasswordAction;
import by.bsuir.blog.action.impl.SavePostAction;
import by.bsuir.blog.action.impl.SavedPostsAction;
import by.bsuir.blog.action.impl.SearchAction;
import by.bsuir.blog.action.impl.SendCommentAction;
import by.bsuir.blog.action.impl.SendPostAction;
import by.bsuir.blog.action.impl.SendWriterRequestAction;
import by.bsuir.blog.action.impl.SettingsAction;
import by.bsuir.blog.action.impl.SignUpAction;
import by.bsuir.blog.action.impl.SitemapAction;
import by.bsuir.blog.action.impl.TagIndexAction;
import by.bsuir.blog.action.impl.UpdateAccountAction;
import by.bsuir.blog.action.impl.UpdateCommentAction;
import by.bsuir.blog.action.impl.UpdatePostAction;
import by.bsuir.blog.action.impl.UpdateProfileAction;
import by.bsuir.blog.action.impl.UserCommentAction;
import by.bsuir.blog.action.impl.UserHomeAction;
import by.bsuir.blog.action.impl.UserPostAction;
import by.bsuir.blog.action.impl.UserProfileAction;
import by.bsuir.blog.action.impl.WritePostAction;
import by.bsuir.blog.action.impl.WriterRequestAction;
import by.bsuir.blog.health.DatabaseReadiness;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.EntityManagerFactory;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.impl.EntityManagerFactoryImpl;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.ReactionRepository;
import by.bsuir.blog.repository.SessionRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.UserRoleRepository;
import by.bsuir.blog.repository.WriterRequestRepository;
import by.bsuir.blog.repository.impl.CategoryRepositoryImpl;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.ReactionRepositoryImpl;
import by.bsuir.blog.repository.impl.SessionRepositoryImpl;
import by.bsuir.blog.repository.impl.TagRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.repository.impl.UserInfoRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRoleRepositoryImpl;
import by.bsuir.blog.repository.impl.WriterRequestRepositoryImpl;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.ReactionService;
import by.bsuir.blog.service.SessionService;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.impl.CategoryServiceImpl;
import by.bsuir.blog.service.impl.PostCommentServiceImpl;
import by.bsuir.blog.service.impl.PostServiceImpl;
import by.bsuir.blog.service.impl.ReactionServiceImpl;
import by.bsuir.blog.service.impl.SessionServiceImpl;
import by.bsuir.blog.service.impl.TagServiceImpl;
import by.bsuir.blog.service.impl.UserServiceImpl;
import by.bsuir.blog.service.impl.WriterRequestServiceImpl;
import by.bsuir.blog.service.util.PasswordGenerator;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;
import by.bsuir.blog.view.AboutText;
import by.bsuir.blog.view.NavigationMenu;
import by.bsuir.blog.view.SidebarContent;

/**
 * Builds the application's objects and connects them: the one place that decides which
 * implementation stands behind each interface. Every object receives what it uses through its
 * constructor, so the order below is the order of the layers, bottom up: entity manager,
 * repositories, services, actions, action factory. Each object is created once and shared.
 * <p>
 * {@code PersistenceListener} calls it once at startup. Nothing here connects to the database, so
 * the application starts even when the database is down; it reads the about page's text from the
 * class path.
 */
public final class CompositionRoot {

    /** How long a session lives after its last access, as Tomcat's session-timeout of 30 minutes did */
    public static final Duration SESSION_IDLE_TIMEOUT = Duration.ofMinutes(30);

    private CompositionRoot() {
    }

    /**
     * @param pool
     *            the connection pool, which the caller owns and closes when the application stops
     * @return the action factory, through which the controller reaches everything built here
     */
    public static ActionFactory buildActionFactory(ConnectionPool pool) {
        return build(pool).getActionFactory();
    }

    /**
     * @param pool
     *            the connection pool, which the caller owns and closes when the application stops
     * @return what the web layer uses: the action factory, through which the controller reaches
     *         everything built here, the check of the session's account, the navbar's categories,
     *         the session store and the database's readiness
     */
    public static Application build(ConnectionPool pool) {
        // persistence: the one entity manager of the application, the tables it maps, and the
        // transactions its statements join (both from the same factory)
        EntityManagerFactory entityManagerFactory = new EntityManagerFactoryImpl(pool);
        EntityManager entityManager = entityManagerFactory.entityManager();
        Transactions transactions = new TransactionsImpl(entityManagerFactory.transactionManager());
        Metadata metadata = new BlogMetadata();

        // repositories
        UserRepository userRepository = new UserRepositoryImpl(entityManager, metadata);
        UserRoleRepository userRoleRepository = new UserRoleRepositoryImpl(entityManager, metadata);
        UserInfoRepository userInfoRepository = new UserInfoRepositoryImpl(entityManager, metadata);
        PostRepository postRepository = new PostRepositoryImpl(entityManager, metadata);
        PostCommentRepository postCommentRepository = new PostCommentRepositoryImpl(entityManager, metadata);
        CategoryRepository categoryRepository = new CategoryRepositoryImpl(entityManager, metadata);
        TagRepository tagRepository = new TagRepositoryImpl(entityManager, metadata);
        WriterRequestRepository writerRequestRepository = new WriterRequestRepositoryImpl(entityManager, metadata);
        ReactionRepository reactionRepository = new ReactionRepositoryImpl(entityManager, metadata);
        SessionRepository sessionRepository = new SessionRepositoryImpl(entityManager, metadata);

        // services; some use other services, which must therefore be built first
        UserService userService = new UserServiceImpl(userRepository, userRoleRepository, userInfoRepository,
                postRepository, postCommentRepository, new AuthenticationUtilImpl(), transactions);
        TagService tagService = new TagServiceImpl(tagRepository, transactions);
        CategoryService categoryService = new CategoryServiceImpl(categoryRepository, Clock.systemUTC());
        PostCommentService postCommentService = new PostCommentServiceImpl(postCommentRepository);
        PostService postService = new PostServiceImpl(postRepository, userRepository, categoryRepository,
                tagRepository, postCommentRepository, reactionRepository, postCommentService, transactions,
                Clock.systemUTC());
        ReactionService reactionService = new ReactionServiceImpl(reactionRepository, Clock.systemUTC());
        WriterRequestService writerRequestService = new WriterRequestServiceImpl(writerRequestRepository,
                userRepository, userRoleRepository, transactions, Clock.systemUTC());
        // the HTTP sessions, shared by every instance (C8); SessionFilter uses it, not the actions
        SessionService sessionService = new SessionServiceImpl(sessionRepository, Clock.systemUTC(),
                new SecureRandom(), SESSION_IDLE_TIMEOUT);

        // actions, keyed by the lower-case value of the request's "action" parameter, each with the
        // rule the controller checks before running it: who may run it and with which HTTP methods
        // (GET for pages that only show something, POST for everything that changes state)
        Map<String, RegisteredAction> actions = new HashMap<>();
        // the sidebar of the reading pages, read for each of them (SidebarContent says why)
        SidebarContent sidebar = new SidebarContent(postService);
        Action home = new DefaultAction(postService, sidebar);
        register(actions, "", get(ANYONE), home);
        register(actions, "latestpost", get(ANYONE), home);
        register(actions, "postdetail", get(ANYONE), new PostDetailAction(postService, reactionService, sidebar));
        register(actions, "relatedpost", get(ANYONE), new RelatedPostAction(postService, categoryService, tagService, sidebar));
        register(actions, "search", get(ANYONE), new SearchAction(postService));
        register(actions, "archive", get(ANYONE), new ArchiveAction(postService, sidebar));
        register(actions, "tags", get(ANYONE), new TagIndexAction(postService, sidebar));
        register(actions, "rss", get(ANYONE), new RssAction(postService));
        register(actions, "sitemap", get(ANYONE), new SitemapAction(postService));
        register(actions, "robots", get(ANYONE), new RobotsAction());
        register(actions, "about", get(ANYONE), new AboutAction(AboutText.fromClassPath(), sidebar));
        register(actions, "userprofile", get(ANYONE), new UserProfileAction(userService, postService));
        register(actions, "userpost", get(ANYONE), new UserPostAction(postService, userService));
        register(actions, "usercomment", get(ANYONE), new UserCommentAction(postService, userService));
        register(actions, "login", getAndPost(ANYONE), new LoginAction(userService));
        register(actions, "signup", getAndPost(ANYONE), new SignUpAction(userService));
        register(actions, "logout", post(MEMBER), new LogoutAction());
        register(actions, "userhome", get(MEMBER), new UserHomeAction(userService, postService));
        register(actions, "settings", get(MEMBER), new SettingsAction(userService));
        register(actions, "updateprofile", post(MEMBER), new UpdateProfileAction(userService));
        register(actions, "updateaccount", post(MEMBER), new UpdateAccountAction(userService));
        register(actions, "changepassword", post(MEMBER), new ChangePasswordAction(userService));
        // asking to become a writer (S15): the page with the request's state and the form, and the POST
        register(actions, "writerrequest", get(MEMBER), new WriterRequestAction(writerRequestService));
        register(actions, "sendwriterrequest", post(MEMBER), new SendWriterRequestAction(writerRequestService));
        register(actions, "sendcomment", post(MEMBER), new SendCommentAction(postCommentService, postService));
        register(actions, "deletecomment", post(MEMBER), new DeleteCommentAction(postCommentService));
        // liking a post (S14), and taking the like back
        register(actions, "likepost", post(MEMBER), new LikePostAction(postService, reactionService, true));
        register(actions, "unlikepost", post(MEMBER), new LikePostAction(postService, reactionService, false));
        // saving a post for later (S14), unsaving it, and the member's private list of saved posts
        register(actions, "savepost", post(MEMBER), new SavePostAction(postService, reactionService, true));
        register(actions, "unsavepost", post(MEMBER), new SavePostAction(postService, reactionService, false));
        register(actions, "saved", get(MEMBER), new SavedPostsAction(postService));
        // editing one's own comment: the form, and the POST from it
        register(actions, "editcomment", get(MEMBER), new EditCommentAction(postCommentService, postService));
        register(actions, "updatecomment", post(MEMBER), new UpdateCommentAction(postCommentService, postService));
        register(actions, "writepost", get(WRITER), new WritePostAction(categoryService));
        register(actions, "sendpost", post(WRITER), new SendPostAction(postService, categoryService));
        register(actions, "editpost", get(WRITER), new EditPostAction(postService, categoryService));
        register(actions, "updatepost", post(WRITER), new UpdatePostAction(postService, categoryService));
        // GET only shows the confirmation page; the POST from it deletes
        register(actions, "deletepost", getAndPost(WRITER), new DeletePostAction(postService));
        // the admin area
        register(actions, "adminusers", get(ADMIN), new AdminUsersAction(userService));
        register(actions, "changerole", post(ADMIN), new ChangeRoleAction(userService));
        register(actions, "deleteuser", post(ADMIN), new DeleteUserAction(userService));
        register(actions, "admincategories", get(ADMIN), new AdminCategoriesAction(categoryService));
        register(actions, "createcategory", post(ADMIN), new CreateCategoryAction(categoryService));
        register(actions, "renamecategory", post(ADMIN), new RenameCategoryAction(categoryService));
        register(actions, "deletecategory", post(ADMIN), new DeleteCategoryAction(categoryService));
        register(actions, "admintags", get(ADMIN), new AdminTagsAction(tagService));
        register(actions, "renametag", post(ADMIN), new RenameTagAction(tagService));
        register(actions, "deletetag", post(ADMIN), new DeleteTagAction(tagService));
        register(actions, "mergetag", post(ADMIN), new MergeTagAction(tagService));
        // pinning a post to the top of the feed
        register(actions, "pinpost", post(ADMIN), new PinPostAction(postService, true));
        register(actions, "unpinpost", post(ADMIN), new PinPostAction(postService, false));
        register(actions, "resetpassword", post(ADMIN),
                new ResetPasswordAction(userService, new PasswordGenerator(new SecureRandom())));
        // the moderation queue: comments of new members wait for an admin's approval (decision 11)
        register(actions, "admincomments", get(ADMIN), new AdminCommentsAction(postCommentService));
        register(actions, "approvecomment", post(ADMIN), new ApproveCommentAction(postCommentService));
        register(actions, "deletewaitingcomment", post(ADMIN), new DeleteWaitingCommentAction(postCommentService));
        // requests to become a writer (S15)
        register(actions, "adminwriterrequests", get(ADMIN), new AdminWriterRequestsAction(writerRequestService));
        register(actions, "approvewriterrequest", post(ADMIN), new DecideWriterRequestAction(writerRequestService, true));
        register(actions, "declinewriterrequest", post(ADMIN), new DecideWriterRequestAction(writerRequestService, false));

        // the readiness check (/health/ready) asks the pool itself, not a repository
        return new Application(new ActionFactoryImpl(actions), new AccountCheck(userService),
                new NavigationMenu(categoryService), sessionService, new DatabaseReadiness(pool));
    }

    /** Adds the action under the name, with its rule; a name can be registered once */
    private static void register(Map<String, RegisteredAction> actions, String name, AccessRule rule, Action action) {
        if (actions.put(name, new RegisteredAction(rule, action)) != null) {
            throw new IllegalArgumentException("action registered twice: " + name);
        }
    }

}
