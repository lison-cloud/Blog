package by.bsuir.blog.service.impl;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.dto.Sidebar;
import by.bsuir.blog.dto.Sitemap;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.entities.CommentCountRow;
import by.bsuir.blog.entities.LikeCountRow;
import by.bsuir.blog.entities.PostCommentRow;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.PostFilter;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.ReactionRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.PostRepositoryException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.UserRepositoryException;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.ReadingTime;
import by.bsuir.blog.service.util.SlugUtil;
import by.bsuir.blog.service.util.ValidationUtil;

public class PostServiceImpl
        implements PostService {

    /**
     * p_title and p_slug are unique, and so is t_title: a tag created by a concurrent request between
     * the lookup and the insert of linkTags is reported the same way, and saving again succeeds
     */
    private static final String TAKEN = "post title or slug is taken";

    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final TagRepository tagRepository;
    private final PostCommentRepository postCommentRepository;
    /** The likes (S14): counted for the cards of a list page, deleted with their post */
    private final ReactionRepository reactionRepository;

    private final PostCommentService postCommentService;
    private final Transactions transactions;
    /**
     * The one source of the current time for posts: creation, update and publication dates, and the
     * moment that decides whether a scheduled post is visible yet, in lists and on its page alike
     */
    private final Clock clock;

    /**
     * Writes go to the repositories, inside {@code transactions} where they touch several rows; the
     * comment service is used only to read a post's comments as {@code PostComment}s.
     *
     * @param clock
     *            the current time ({@code Clock.systemUTC()} in the application, a fixed clock in tests)
     */
    public PostServiceImpl(PostRepository postRepository, UserRepository userRepository,
            CategoryRepository categoryRepository, TagRepository tagRepository,
            PostCommentRepository postCommentRepository, ReactionRepository reactionRepository,
            PostCommentService postCommentService, Transactions transactions, Clock clock) {
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.tagRepository = tagRepository;
        this.postCommentRepository = postCommentRepository;
        this.reactionRepository = reactionRepository;
        this.postCommentService = postCommentService;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * Now, by the service's clock, in whole seconds: the DATETIME columns hold seconds and MySQL
     * rounds a fraction to the nearest one, so a post published at 12:00:00.7 would be stored as
     * 12:00:01 and stay hidden from a list asked for at 12:00:00.8.
     */
    private Timestamp now() {
        return Timestamp.from(this.clock.instant().truncatedTo(ChronoUnit.SECONDS));
    }

    /** Whether a post with these values is published but dated after {@code now} */
    private static boolean isScheduled(boolean published, Timestamp publishedAt, Timestamp now) {
        return published && publishedAt != null && publishedAt.after(now);
    }

    /**
     * In two queries whatever the number of posts and comments: the posts with their authors (one
     * join), and all of the user's comments, which are then given to their posts (none for a user who
     * commented on nothing)
     */
    @Override
    public List<Post> getWithUserComment(long userId) throws ValidationException, PostServiceException {
        ValidationUtil.isZeroOrLess(userId);

        Timestamp now = now();
        List<Post> posts = new ArrayList<>();
        try {
            List<PostRow> rows = this.postRepository.getPostWithUserComment(userId);
            if (rows.isEmpty()) {
                return posts;
            }
            Map<Long, List<PostComment>> comments = new HashMap<>();
            for (PostCommentRow entity : this.postCommentRepository.getByUserId(userId)) {
                comments.computeIfAbsent(entity.getPostId(), id -> new ArrayList<>()).add(toComment(entity));
            }
            for (PostRow row : rows) {
                // the title, slug, author and what the action needs to leave out drafts the viewer may not see
                Post post = convertToPost(row, Collections.<String>emptyList(), now);
                post.setComments(comments.getOrDefault(row.getId(), new ArrayList<>()));
                posts.add(post);
            }
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
        return posts;
    }

    private static PostComment toComment(PostCommentRow entity) {
        PostComment comment = new PostComment();
        comment.setId(entity.getId());
        comment.setText(entity.getText());
        comment.setPublishedAt(entity.getPublishedAt());
        comment.setUpdatedAt(entity.getUpdatedAt());
        comment.setPostId(entity.getPostId());
        comment.setUserId(entity.getUserId());
        comment.setUserLogin(entity.getUserLogin());
        comment.setApproved(entity.isApproved());
        return comment;
    }

    @Override
    public AuthorCounts getAuthorCounts(long authorId, long viewerId, boolean viewerIsAdmin)
            throws ValidationException, PostServiceException {
        ValidationUtil.isZeroOrLess(authorId);
        Timestamp now = now();
        PostFilter posts = authorId == viewerId ? PostFilter.any() : PostFilter.published(now);
        PostFilter commented = viewerIsAdmin ? PostFilter.any() : PostFilter.published(now).withOwner(viewerId);
        try {
            // waiting comments only for their author and admins, as the Comments tab shows them
            return this.postRepository.countByAuthor(authorId, posts, commented, viewerIsAdmin || authorId == viewerId);
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    @Override
    public List<TagCount> getTagIndex() throws PostServiceException {
        try {
            return this.tagRepository.getWithPostCounts(now());
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    /** The tags by their number of visible posts, the most first; the tag index's query, sorted again */
    private static final Comparator<TagCount> MOST_USED = Comparator.comparingLong(TagCount::getPosts).reversed()
            .thenComparing(tag -> tag.getTitle().toLowerCase(Locale.ROOT));

    @Override
    public Sidebar getSidebar() throws PostServiceException {
        Timestamp now = now();
        try {
            List<TagCount> tags = new ArrayList<>(this.tagRepository.getWithPostCounts(now));
            tags.sort(MOST_USED);
            return new Sidebar(this.categoryRepository.getWithPostCounts(now),
                    tags.subList(0, Math.min(SIDEBAR_TAGS, tags.size())), this.postRepository.getMonthCounts(now));
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    @Override
    public Sitemap getSitemap() throws PostServiceException {
        Timestamp now = now();
        try {
            return new Sitemap(this.postRepository.getSitemapPosts(now, SITEMAP_POSTS),
                    this.categoryRepository.getWithPostCounts(now), this.tagRepository.getWithPostCounts(now),
                    this.postRepository.getMonthCounts(now));
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    @Override
    public Optional<Post> getBySlug(String slug) throws ValidationException, PostServiceException {
        ValidationUtil.isZeroLength(slug);
        try {
            return this.toFullPost(this.postRepository.getBySlug(slug));
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    @Override
    public List<Post> getRelated(long postId) throws ValidationException, PostServiceException {
        ValidationUtil.isZeroOrLess(postId);
        Timestamp now = now();
        try {
            List<Post> related = new ArrayList<>();
            for (PostRow row : this.postRepository.getPage(PostFilter.published(now).relatedTo(postId), 0,
                    RELATED_POSTS)) {
                related.add(convertToPost(row, Collections.<String>emptyList(), now));
            }
            return related;
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    @Override
    public Optional<Post> getById(long postId) throws ValidationException, PostServiceException {
        ValidationUtil.isZeroOrLess(postId);
        try {
            return this.toFullPost(this.postRepository.find(postId));
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    /** The post with its author's login and its comments */
    private Optional<Post> toFullPost(Optional<PostEntity> eOptional) throws ValidationException, PostServiceException {
        Post post = null;
        try {
            if (!eOptional.isPresent())
                return Optional.empty();
            PostEntity entity = eOptional.get();
            post = this.convertToPost(entity);
            post.setUserLogin(
                    this.userRepository.find(entity.getUserId()).get().getLogin());
            post.setComments(
                    this.postCommentService.getPostComment(entity.getId()));
        } catch (RepositoryException | PostCommentServiceException e) {
            throw new PostServiceException(e);
        }
        return Optional.of(post);
    }

    /**
     * Changes the stored post with the id of {@code post}: its title, slug, content, category,
     * language, published flag and tags (the links are replaced; missing tags are created). The author and the
     * creation date are kept. {@code updatedAt} becomes now. A published post gets the publication
     * date {@code post} carries (a later one schedules it); without one, publishing a draft dates it
     * now and a published post keeps its date. Taking a post back to draft clears the date, as drafts
     * have none. Everything in one transaction.
     *
     * @throws TitleTakenException if another post has the title
     * @throws ValidationException also if another post has the slug
     * @throws PostServiceException if no post has that id, or the database fails
     */
    @Override
    public void update(Post post) throws ValidationException, PostServiceException {
        this.validate(post);
        ValidationUtil.isZeroLength(post.getSlug());
        ValidationUtil.isZeroOrLess(post.getId());
        List<String> tags = TagServiceImpl.validTitles(tagsOf(post));
        this.checkTitleFree(post.getTitle(), post.getId());

        Timestamp now = now();
        boolean found;
        try {
            found = this.transactions.inTransaction(() -> {
                Optional<PostEntity> stored = this.postRepository.find(post.getId());
                if (!stored.isPresent()) {
                    return false;
                }
                // load, modify, save: the columns not named here keep the values just read
                PostEntity entity = stored.get();
                entity.setTitle(post.getTitle());
                entity.setSlug(post.getSlug());
                entity.setContent(post.getContent());
                entity.setWordCount(ReadingTime.words(post.getContent()));
                entity.setCategoryId(post.getCategory().getId());
                entity.setLanguage(post.getLanguage());
                if (!post.isPublished()) {
                    entity.setPublishedAt(null);
                } else if (post.getPublishedAt() != null) {
                    entity.setPublishedAt(post.getPublishedAt());
                } else if (!entity.isPublished() || entity.getPublishedAt() == null) {
                    entity.setPublishedAt(now);
                }
                entity.setPublished(post.isPublished());
                entity.setUpdatedAt(now);
                this.postRepository.update(entity);

                this.tagRepository.removePostTagByPostId(entity.getId());
                TagServiceImpl.linkTags(this.tagRepository, entity.getId(), tags);
                return true;
            });
        } catch (DuplicateKeyException e) {
            throw new ValidationException(TAKEN, e);
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
        if (!found) {
            throw new PostServiceException("no post with id " + post.getId());
        }
        post.setUpdatedAt(now);
    }

    /**
     * Stores the post, creates the tags it names that do not exist yet and links them, in one
     * transaction: if anything fails, nothing is stored. The author is the user named by
     * {@code userLogin}; the creation date is now. A published post is dated with the publication date
     * {@code post} carries, now if it carries none; a later date schedules it. A draft has no
     * publication date, whatever {@code post} carries.
     * The slug is made from the title ({@link SlugUtil}), whatever {@code post} carries, with "-2",
     * "-3", ... appended while another post has it; {@code post} gets the id and the slug.
     *
     * @throws TitleTakenException if another post has the title
     * @throws ValidationException if the title is blank or over 75 characters, the language is not
     *             one of {@code Post.LANGUAGES}, a tag is invalid, or
     *             another post took the title or the slug between the check and the insert
     */
    @Override
    public void save(Post post) throws ValidationException, PostServiceException {
        this.validate(post);
        List<String> tags = TagServiceImpl.validTitles(tagsOf(post));
        this.checkTitleFree(post.getTitle(), 0);

        Timestamp stamp = now();
        post.setCreatedAt(stamp);
        if (!post.isPublished()) {
            post.setPublishedAt(null);
        } else if (post.getPublishedAt() == null) {
            post.setPublishedAt(stamp);
        }
        PostEntity entity = this.convertToPostEntity(post);
        try {
            post.setId(this.transactions.inTransaction(() -> {
                entity.setSlug(this.freeSlug(SlugUtil.slugOf(post.getTitle())));
                long id = this.postRepository.add(entity);
                TagServiceImpl.linkTags(this.tagRepository, id, tags);
                return id;
            }));
        } catch (DuplicateKeyException e) {
            throw new ValidationException(TAKEN, e);
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
        post.setSlug(entity.getSlug());
    }

    /** The slug itself if no post has it, else the first of slug-2, slug-3, ... that none has */
    private String freeSlug(String slug) throws RepositoryException {
        String candidate = slug;
        for (int n = 2; this.postRepository.getBySlug(candidate).isPresent(); n++) {
            candidate = SlugUtil.withSuffix(slug, n);
        }
        return candidate;
    }

    /**
     * What every stored post needs (an updated one also a slug); the database would refuse the rest
     * with a less useful error
     */
    private void validate(Post post) throws ValidationException {
        ValidationUtil.isPresented(post);
        ValidationUtil.isValidPostTitle(post.getTitle());
        ValidationUtil.isPresented(post.getCategory());
        ValidationUtil.isValidPostLanguage(post.getLanguage());
    }

    /**
     * Refuses a title that another post than the one with {@code postId} (0 for a new post) has;
     * MySQL compares titles without case. The unique key still catches a post saved in between.
     */
    private void checkTitleFree(String title, long postId) throws TitleTakenException, PostServiceException {
        Optional<PostEntity> holder;
        try {
            holder = this.postRepository.getByTitle(title);
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
        if (holder.isPresent() && holder.get().getId() != postId) {
            throw new TitleTakenException("post title is taken");
        }
    }

    private static List<String> tagsOf(Post post) {
        return post.getTags() == null ? Collections.<String>emptyList() : post.getTags();
    }

    /**
     * Deletes the post with its comments, its likes, its bookmarks and its tag links (the tags themselves stay), in
     * one transaction. Deleting a post that does not exist does nothing.
     */
    @Override
    public void delete(long postId) throws ValidationException, PostServiceException {
        ValidationUtil.isZeroOrLess(postId);
        try {
            this.transactions.inTransaction(() -> {
                // post_comment, post_like, bookmark and post_tag refer to the post, so they go first
                this.postCommentRepository.removeByPostId(postId);
                this.reactionRepository.removeByPostId(postId);
                this.tagRepository.removePostTagByPostId(postId);
                this.postRepository.removeById(postId);
                return null;
            });
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    private Post convertToPost(PostEntity entity) throws ValidationException, PostServiceException {
        Post post = new Post();

        post.setId(entity.getId());
        post.setTitle(entity.getTitle());
        post.setSlug(entity.getSlug());
        post.setContent(entity.getContent());
        post.setReadingMinutes(ReadingTime.minutes(entity.getWordCount()));
        post.setLanguage(entity.getLanguage());

        post.setPublished(entity.isPublished());
        post.setScheduled(isScheduled(entity.isPublished(), entity.getPublishedAt(), now()));
        post.setPinned(entity.isPinned());
        post.setPublishedAt(entity.getPublishedAt());
        post.setUpdatedAt(entity.getUpdatedAt());
        post.setCreatedAt(entity.getCreatedAt());

        try {
            post.setCategory(
                    this.categoryRepository.find(entity.getCategoryId()).orElseThrow(PostServiceException::new));
            List<String> tag = this.tagRepository.getByPostId(post.getId()).stream().map(t -> t.getTitle())
                    .collect(Collectors.toList());
            post.setTags(tag);
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
        return post;
    }

    private PostEntity convertToPostEntity(Post post) throws ValidationException, PostServiceException {
        PostEntity entity = new PostEntity();

        entity.setId(post.getId());
        entity.setTitle(post.getTitle());
        entity.setSlug(post.getSlug());
        entity.setContent(post.getContent());
        entity.setWordCount(ReadingTime.words(post.getContent()));
        entity.setLanguage(post.getLanguage());

        entity.setPublished(post.isPublished());
        entity.setPublishedAt(post.getPublishedAt());
        entity.setUpdatedAt(post.getUpdatedAt());
        entity.setCreatedAt(post.getCreatedAt());

        try {
            entity.setUserId(
                    this.userRepository.getByLogin(post.getUserLogin())
                            .orElseThrow(PostServiceException::new).getId());
        } catch (UserRepositoryException e) {
            throw new PostServiceException(e);
        }
        entity.setCategoryId(
                post.getCategory().getId());

        return entity;
    }

    @Override
    public Optional<Page<Post>> getLatestPost(String language, int page) throws ValidationException, PostServiceException {
        return this.page(inLanguage(PostFilter.published(now()), language), page);
    }

    @Override
    public Optional<Page<Post>> getFeed(String language, int page) throws ValidationException, PostServiceException {
        return this.page(inLanguage(PostFilter.published(now()).pinnedFirst(), language), page);
    }

    /**
     * The filter limited to the posts in {@code language}, or as it is for null (every language)
     *
     * @throws ValidationException
     *             if the language is neither null nor a post's language
     */
    private static PostFilter inLanguage(PostFilter filter, String language) throws ValidationException {
        if (language == null) {
            return filter;
        }
        ValidationUtil.isValidPostLanguage(language);
        return filter.withLanguage(language);
    }

    /** Load, modify, save: only the pinned column is written, so an edit at the same time keeps its changes */
    @Override
    public boolean setPinned(long postId, boolean pinned) throws ValidationException, PostServiceException {
        ValidationUtil.isZeroOrLess(postId);
        try {
            Optional<PostEntity> stored = this.postRepository.find(postId);
            if (!stored.isPresent()) {
                return false;
            }
            stored.get().setPinned(pinned);
            this.postRepository.updatePinned(stored.get());
            return true;
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    @Override
    public Optional<Page<Post>> getTagPost(String tag, String language, int page)
            throws ValidationException, PostServiceException {
        ValidationUtil.isZeroLength(tag);
        return this.page(inLanguage(PostFilter.published(now()).withTag(tag), language), page);
    }

    @Override
    public Optional<Page<Post>> getCategoryPost(String categorySlug, String language, int page)
            throws ValidationException, PostServiceException {
        ValidationUtil.isZeroLength(categorySlug);
        return this.page(inLanguage(PostFilter.published(now()).withCategory(categorySlug), language), page);
    }

    @Override
    public Optional<Page<Post>> getMonthPost(int year, int month, String language, int page)
            throws ValidationException, PostServiceException {
        if (year < MIN_YEAR || year > MAX_YEAR || month < 1 || month > 12) {
            throw new ValidationException("no such month: " + year + "-" + month);
        }
        YearMonth archived = YearMonth.of(year, month);
        YearMonth next = archived.plusMonths(1);
        Timestamp from = Timestamp.from(archived.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant());
        // no upper bound after December 9999: DATETIME ends there, and MySQL would refuse the year 10000
        Timestamp before = next.getYear() > MAX_YEAR ? null
                : Timestamp.from(next.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant());
        return this.page(inLanguage(PostFilter.published(now()).publishedBetween(from, before), language), page);
    }

    @Override
    public Optional<Page<Post>> getUserPost(String login, String language, int page)
            throws ValidationException, PostServiceException {
        ValidationUtil.isValidLogin(login);
        return this.page(inLanguage(PostFilter.any().withAuthor(login), language), page);
    }

    @Override
    public Optional<Page<Post>> getPublishedUserPost(String login, String language, int page)
            throws ValidationException, PostServiceException {
        ValidationUtil.isValidLogin(login);
        return this.page(inLanguage(PostFilter.published(now()).withAuthor(login), language), page);
    }

    @Override
    public Optional<Page<Post>> getSavedPost(long userId, String language, int page)
            throws ValidationException, PostServiceException {
        ValidationUtil.isZeroOrLess(userId);
        return this.page(inLanguage(PostFilter.published(now()).withOwner(userId).savedBy(userId), language), page);
    }

    @Override
    public Optional<Page<Post>> search(String text, long viewerId, String language, int page)
            throws ValidationException, PostServiceException {
        if (text == null || text.trim().isEmpty()) {
            throw new ValidationException("the search text is empty");
        }
        String trimmed = text.trim();
        if (trimmed.length() > MAX_SEARCH_LENGTH) {
            trimmed = trimmed.substring(0, MAX_SEARCH_LENGTH);
        }
        return this.page(inLanguage(PostFilter.published(now()).withOwner(viewerId).withText(trimmed), language), page);
    }

    /**
     * Page {@code number} of the posts that pass the filter, in five queries whatever the page size
     * (review G1): the count, the posts with their authors and categories, the tags of those posts,
     * their numbers of comments and their numbers of likes. A page that does not exist costs only the count, an empty one
     * only the count and the posts.
     */
    private Optional<Page<Post>> page(PostFilter filter, int number) throws PostServiceException {
        if (number < 1) {
            return Optional.empty();
        }
        // the same moment as the filter's, so that a post is either listed or marked scheduled
        Timestamp now = filter.getLiveAt() != null ? filter.getLiveAt() : now();
        try {
            long total = this.postRepository.count(filter);
            if (!Page.exists(number, total)) {
                return Optional.empty();
            }
            List<PostRow> rows = total == 0 ? Collections.<PostRow>emptyList()
                    : this.postRepository.getPage(filter, Page.offset(number), Page.SIZE);

            List<Long> ids = rows.stream().map(PostRow::getId).collect(Collectors.toList());
            Map<Long, List<String>> tags = new HashMap<>();
            for (PostTagRow tag : this.tagRepository.getByPostIds(ids)) {
                tags.computeIfAbsent(tag.getPostId(), id -> new ArrayList<>()).add(tag.getTagTitle());
            }
            Map<Long, Long> commentCounts = new HashMap<>();
            for (CommentCountRow count : this.postCommentRepository.countByPostIds(ids)) {
                commentCounts.put(count.getPostId(), count.getTotal());
            }
            Map<Long, Long> likeCounts = new HashMap<>();
            for (LikeCountRow count : this.reactionRepository.countLikesByPostIds(ids)) {
                likeCounts.put(count.getPostId(), count.getTotal());
            }
            List<Post> posts = new ArrayList<>();
            for (PostRow row : rows) {
                Post post = convertToPost(row, tags.getOrDefault(row.getId(), new ArrayList<>()), now);
                post.setCommentCount(commentCounts.getOrDefault(row.getId(), 0L));
                post.setLikeCount(likeCounts.getOrDefault(row.getId(), 0L));
                posts.add(post);
            }
            return Optional.of(new Page<>(posts, number, total));
        } catch (RepositoryException e) {
            throw new PostServiceException(e);
        }
    }

    /** A post of a list page: everything but the comments, and the content possibly cut short */
    private static Post convertToPost(PostRow row, List<String> tags, Timestamp now) {
        Post post = new Post();
        post.setId(row.getId());
        post.setTitle(row.getTitle());
        post.setSlug(row.getSlug());
        post.setContent(row.getContent());
        // from the stored count: the content of a list row is cut short
        post.setReadingMinutes(ReadingTime.minutes(row.getWordCount()));
        post.setLanguage(row.getLanguage());
        post.setPublished(row.isPublished());
        post.setScheduled(isScheduled(row.isPublished(), row.getPublishedAt(), now));
        post.setPinned(row.isPinned());
        post.setPublishedAt(row.getPublishedAt());
        post.setUpdatedAt(row.getUpdatedAt());
        post.setCreatedAt(row.getCreatedAt());
        post.setUserLogin(row.getUserLogin());
        Category category = new Category();
        category.setId(row.getCategoryId());
        category.setTitleEn(row.getCategoryTitleEn());
        category.setTitleRu(row.getCategoryTitleRu());
        category.setSlug(row.getCategorySlug());
        post.setCategory(category);
        post.setTags(tags);
        return post;
    }

}
