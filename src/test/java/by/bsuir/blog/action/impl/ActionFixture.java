package by.bsuir.blog.action.impl;

import java.lang.reflect.Proxy;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeReactionRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.ReactionService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.impl.CategoryServiceImpl;
import by.bsuir.blog.service.impl.PostCommentServiceImpl;
import by.bsuir.blog.service.impl.PostServiceImpl;
import by.bsuir.blog.service.impl.ReactionServiceImpl;
import by.bsuir.blog.view.SidebarContent;

/**
 * The real post, comment and category services on the in-memory repositories, with two writers
 * (anna, boris), a user (carl), an admin and two categories, for the tests of the actions that write
 * posts and comments
 */
final class ActionFixture {

    /** Now, for the post service: after the fixture's dates */
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC);

    final FakeCategoryRepository categories = new FakeCategoryRepository();
    final FakeTagRepository tags = new FakeTagRepository();
    final FakePostCommentRepository comments = new FakePostCommentRepository();
    final FakeUserRepository users = new FakeUserRepository();
    final FakePostRepository posts = new FakePostRepository(this.users, this.categories, this.tags, this.comments);
    final FakeReactionRepository reactions = new FakeReactionRepository(this.posts);

    final PostCommentService postCommentService = new PostCommentServiceImpl(this.comments);
    final PostService postService = new PostServiceImpl(this.posts, this.users, this.categories, this.tags,
            this.comments, this.reactions, this.postCommentService, new FakeTransactions(), CLOCK);
    final ReactionService reactionService = new ReactionServiceImpl(this.reactions, CLOCK);
    final CategoryService categoryService = new CategoryServiceImpl(this.categories, Clock.systemUTC());
    /** The sidebar of the reading pages, on the post service */
    final SidebarContent sidebar = new SidebarContent(this.postService);

    final SessionUser anna = user("anna", "writer");
    final SessionUser boris = user("boris", "writer");
    final SessionUser carl = user("carl", "user");
    final SessionUser admin = user("admin", "admin");

    final Category java = category("Java", "java");
    final Category life = category("Life", "life");

    private SessionUser user(String login, String role) {
        UserEntity user = new UserEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setPasswordHash("x");
        this.users.insert(user);
        return new SessionUser(user.getId(), login, role);
    }

    /** A category whose Russian title is the English one with " (ru)" after it */
    private Category category(String title, String slug) {
        Category category = new Category();
        category.setTitleEn(title);
        category.setTitleRu(title + " (ru)");
        category.setSlug(slug);
        return this.categories.insert(category);
    }

    /** A stored published post by this author in the category java */
    PostEntity post(String slug, SessionUser author) {
        PostEntity post = new PostEntity();
        post.setTitle("Title of " + slug);
        post.setSlug(slug);
        post.setContent("Content of " + slug);
        post.setUserId(author.getId());
        post.setCategoryId(this.java.getId());
        post.setCreatedAt(Timestamp.valueOf("2026-01-01 10:00:00"));
        post.setPublished(true);
        post.setPublishedAt(Timestamp.valueOf("2026-01-01 10:00:00"));
        return this.posts.insert(post);
    }

    /** A stored post by this author in the category java, published for 2026-07-01 09:00 UTC, after CLOCK */
    PostEntity scheduled(String slug, SessionUser author) {
        PostEntity post = post(slug, author);
        post.setPublishedAt(Timestamp.from(Instant.parse("2026-07-01T09:00:00Z")));
        return post;
    }

    /** A stored draft by this author in the category java */
    PostEntity draft(String slug, SessionUser author) {
        PostEntity post = new PostEntity();
        post.setTitle("Draft " + slug);
        post.setSlug(slug);
        post.setContent("Content of " + slug);
        post.setUserId(author.getId());
        post.setCategoryId(this.java.getId());
        post.setCreatedAt(Timestamp.valueOf("2026-02-01 10:00:00"));
        post.setPublished(false);
        return this.posts.insert(post);
    }

    /** A stored approved comment by this user on the post */
    PostCommentEntity comment(PostEntity post, SessionUser author, String text) {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setPostId(post.getId());
        comment.setUserId(author.getId());
        comment.setText(text);
        comment.setPublishedAt(Timestamp.valueOf("2026-05-01 12:00:00"));
        comment.setApproved(true);
        return this.comments.insert(comment);
    }

    /** A stored comment by this user on the post that waits for an admin's approval */
    PostCommentEntity waitingComment(PostEntity post, SessionUser author, String text) {
        PostCommentEntity comment = comment(post, author, text);
        comment.setApproved(false);
        return comment;
    }

    /** A user service that knows the fixture's users (id and login) and answers nothing but {@code getByLogin} */
    UserService userService() {
        return (UserService) Proxy.newProxyInstance(ActionFixture.class.getClassLoader(),
                new Class<?>[] { UserService.class }, (proxy, method, args) -> {
                    if ("getByLogin".equals(method.getName())) {
                        String login = (String) args[0];
                        return this.users.rows().stream().filter(u -> u.getLogin().equals(login)).findFirst()
                                .map(u -> {
                                    User user = new User();
                                    user.setId(u.getId());
                                    user.setLogin(u.getLogin());
                                    return user;
                                });
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    /** A request of this method by this user, who passed the controller's checks */
    static FakeHttpServletRequest request(String method, SessionUser user) {
        return new FakeHttpServletRequest(method).session(new FakeHttpSession().with(SessionUser.ATTRIBUTE, user));
    }

}
