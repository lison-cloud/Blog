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
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.EntityManagerFactory;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.impl.EntityManagerFactoryImpl;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.UserRoleRepository;
import by.bsuir.blog.repository.impl.CategoryRepositoryImpl;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.TagRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.repository.impl.UserInfoRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRoleRepositoryImpl;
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
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

/**
 * Builds the application's objects and connects them: the one place that decides which
 * implementation stands behind each interface. Every object receives what it uses through its
 * constructor, so the order below is the order of the layers, bottom up: entity manager,
 * repositories, services, actions, action factory. Each object is created once and shared.
 * <p>
 * {@code PersistenceListener} calls it once at startup. Nothing here connects to the database, so
 * the application starts even when the database is down.
 */
public final class CompositionRoot {

    private CompositionRoot() {
    }

    /**
     * @param pool
     *            the connection pool, which the caller owns and closes when the application stops
     * @return the action factory, through which the controller reaches everything built here
     */
    public static ActionFactory buildActionFactory(ConnectionPool pool) {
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

        // services; some use other services, which must therefore be built first
        UserService userService = new UserServiceImpl(userRepository, userRoleRepository, userInfoRepository,
                postRepository, postCommentRepository, new AuthenticationUtilImpl(), transactions);
        TagService tagService = new TagServiceImpl(tagRepository, transactions);
        CategoryService categoryService = new CategoryServiceImpl(categoryRepository);
        PostCommentService postCommentService = new PostCommentServiceImpl(postRepository, postCommentRepository);
        PostService postService = new PostServiceImpl(postRepository, userRepository, categoryRepository,
                tagRepository, postCommentRepository, postCommentService, transactions);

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
