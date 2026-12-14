package by.bsuir.blog.metadata;

import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Map;

import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.CategoryCount;
import by.bsuir.blog.dto.MonthCount;
import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.CommentCountRow;
import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.entities.LikeCountRow;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostCommentRow;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.entities.QueuedCommentRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;

/**
 * The table of every class the application persists, and the result columns of the read-only
 * queries that span tables or count ({@code PostRow}, {@code PostCommentRow}, {@code PostTagRow}, {@code CommentCountRow}, {@code LikeCountRow}, {@code Reactions},
 * {@code CountRow}, {@code AccountRow}, {@code TagCount}, {@code CategoryCount}, {@code MonthCount}, {@code UserSummary}, {@code AuthorCounts}, {@code SessionRow}); immutable once
 * constructed.
 * <p>
 * Each table is written out below with {@link TableBuilder}, and {@code BlogMetadataTest} checks the
 * persisted ones against the schema the migration scripts build ({@code db/migrations};
 * {@code MigratedSchemaIT} against the migrated database). Adding a column means a new migration
 * script that adds it (never an edit of an applied one), the field in the entity or DTO (a wrapper
 * type if it may be NULL), and here, with {@code column} or
 * {@code nullable}; adding a table means also registering its class in the constructor (and in the
 * test's list of persisted classes).
 */
public class BlogMetadata
        implements Metadata {

    // the columns that repositories name in criteria queries, so that a typo is a compile error
    public static final String U_EMAIL = "u_email";
    public static final String U_LOGIN = "u_login";
    public static final String UR_ROLE = "ur_role";
    public static final String P_TITLE = "p_title";
    public static final String P_PINNED = "p_pinned";
    public static final String P_LANG = "p_lang";
    public static final String PC_TEXT = "pc_text";
    public static final String PC_UPDATED_AT = "pc_updatedAt";
    public static final String PC_APPROVED = "pc_approved";
    public static final String C_TITLE_EN = "c_title_en";
    public static final String C_TITLE_RU = "c_title_ru";
    public static final String C_SLUG = "c_slug";
    public static final String T_TITLE = "t_title";

    private final Map<Class<?>, Table> metadata = new HashMap<>();

    public BlogMetadata() {
        Table post = post();
        Table postComment = postComment();
        this.metadata.put(UserEntity.class, user());
        this.metadata.put(PostEntity.class, post);
        this.metadata.put(PostCommentEntity.class, postComment);
        this.metadata.put(UserRole.class, userRole());
        this.metadata.put(UserInfo.class, userInfo());
        this.metadata.put(Tag.class, tag());
        this.metadata.put(Category.class, category());
        this.metadata.put(WriterRequestEntity.class, writerRequest());
        // projections: rows of joins and counts, which no table of the schema holds
        this.metadata.put(PostRow.class, postRow(post));
        this.metadata.put(PostCommentRow.class, postCommentRow(postComment));
        this.metadata.put(QueuedCommentRow.class, queuedCommentRow(postComment));
        this.metadata.put(PostTagRow.class, postTagRow());
        this.metadata.put(CommentCountRow.class, commentCountRow());
        this.metadata.put(LikeCountRow.class, likeCountRow());
        this.metadata.put(Reactions.class, reactions());
        this.metadata.put(CountRow.class, countRow());
        this.metadata.put(AccountRow.class, accountRow());
        this.metadata.put(TagCount.class, tagCount());
        this.metadata.put(CategoryCount.class, categoryCount(this.metadata.get(Category.class)));
        this.metadata.put(MonthCount.class, monthCount());
        this.metadata.put(UserSummary.class, userSummary());
        this.metadata.put(AuthorCounts.class, authorCounts());
        this.metadata.put(SitemapPost.class, sitemapPost());
        this.metadata.put(WriterRequest.class, writerRequestSummary());
        this.metadata.put(SessionRow.class, sessionRow());
    }

    @Override
    public Table entityTable(Class<?> clazz) {
        Table t = this.metadata.get(clazz);
        if (t == null) {
            throw new RuntimeException("no metadata found for clazz: " + clazz.getName());
        }
        return t;
    }

    // the tables of the schema

    private static Table user() {
        return TableBuilder.of("user", UserEntity::new)
                .id("u_id", UserEntity::getId, UserEntity::setId, Long.class)
                .column(U_EMAIL, UserEntity::getEmail, UserEntity::setEmail, String.class)
                .column(U_LOGIN, UserEntity::getLogin, UserEntity::setLogin, String.class)
                .column("u_passwordHash", UserEntity::getPasswordHash, UserEntity::setPasswordHash, String.class)
                .column("u_ur_id", UserEntity::getUserRoleId, UserEntity::setUserRoleId, Long.class)
                .nullable("u_ui_id", UserEntity::getUserInfoId, UserEntity::setUserInfoId, Long.class)
                .build();
    }

    private static Table userRole() {
        return TableBuilder.of("user_role", UserRole::new)
                .id("ur_id", UserRole::getId, UserRole::setId, Long.class)
                .column(UR_ROLE, UserRole::getRole, UserRole::setRole, String.class)
                .build();
    }

    private static Table userInfo() {
        return TableBuilder.of("user_info", UserInfo::new)
                .id("ui_id", UserInfo::getId, UserInfo::setId, Long.class)
                .nullable("ui_name", UserInfo::getName, UserInfo::setName, String.class)
                .nullable("ui_surname", UserInfo::getSurname, UserInfo::setSurname, String.class)
                .nullable("ui_bio", UserInfo::getBio, UserInfo::setBio, String.class)
                .column("ui_registeredAt", UserInfo::getRegisteredAt, UserInfo::setRegisteredAt, Timestamp.class)
                .build();
    }

    private static Table post() {
        return TableBuilder.of("post", PostEntity::new)
                .id("p_id", PostEntity::getId, PostEntity::setId, Long.class)
                .column("p_u_id", PostEntity::getUserId, PostEntity::setUserId, Long.class)
                .column("p_c_id", PostEntity::getCategoryId, PostEntity::setCategoryId, Long.class)
                .column(P_TITLE, PostEntity::getTitle, PostEntity::setTitle, String.class)
                .column("p_slug", PostEntity::getSlug, PostEntity::setSlug, String.class)
                .column("p_published", PostEntity::isPublished, PostEntity::setPublished, Boolean.class)
                .nullable("p_content", PostEntity::getContent, PostEntity::setContent, String.class)
                .column("p_createdAt", PostEntity::getCreatedAt, PostEntity::setCreatedAt, Timestamp.class)
                .nullable("p_updatedAt", PostEntity::getUpdatedAt, PostEntity::setUpdatedAt, Timestamp.class)
                .nullable("p_publishedAt", PostEntity::getPublishedAt, PostEntity::setPublishedAt, Timestamp.class)
                .column(P_PINNED, PostEntity::isPinned, PostEntity::setPinned, Boolean.class)
                // INT UNSIGNED, read as an Integer: a TEXT of at most 65,535 bytes holds far fewer words
                .column("p_wordCount", PostEntity::getWordCount, PostEntity::setWordCount, Integer.class)
                .column(P_LANG, PostEntity::getLanguage, PostEntity::setLanguage, String.class)
                .build();
    }

    private static Table postComment() {
        return TableBuilder.of("post_comment", PostCommentEntity::new)
                .id("pc_id", PostCommentEntity::getId, PostCommentEntity::setId, Long.class)
                .column(PC_TEXT, PostCommentEntity::getText, PostCommentEntity::setText, String.class)
                .column("pc_publishedAt", PostCommentEntity::getPublishedAt, PostCommentEntity::setPublishedAt,
                        Timestamp.class)
                .nullable(PC_UPDATED_AT, PostCommentEntity::getUpdatedAt, PostCommentEntity::setUpdatedAt,
                        Timestamp.class)
                .column("pc_u_id", PostCommentEntity::getUserId, PostCommentEntity::setUserId, Long.class)
                .column("pc_p_id", PostCommentEntity::getPostId, PostCommentEntity::setPostId, Long.class)
                .column(PC_APPROVED, PostCommentEntity::isApproved, PostCommentEntity::setApproved, Boolean.class)
                .build();
    }

    private static Table category() {
        return TableBuilder.of("category", Category::new)
                .id("c_id", Category::getId, Category::setId, Long.class)
                .column(C_TITLE_EN, Category::getTitleEn, Category::setTitleEn, String.class)
                .column(C_TITLE_RU, Category::getTitleRu, Category::setTitleRu, String.class)
                .column(C_SLUG, Category::getSlug, Category::setSlug, String.class)
                .build();
    }

    private static Table tag() {
        return TableBuilder.of("tag", Tag::new)
                .id("t_id", Tag::getId, Tag::setId, Long.class)
                .column(T_TITLE, Tag::getTitle, Tag::setTitle, String.class)
                .build();
    }

    private static Table writerRequest() {
        return TableBuilder.of("writer_request", WriterRequestEntity::new)
                .id("wr_id", WriterRequestEntity::getId, WriterRequestEntity::setId, Long.class)
                .column("wr_u_id", WriterRequestEntity::getUserId, WriterRequestEntity::setUserId, Long.class)
                .column("wr_note", WriterRequestEntity::getNote, WriterRequestEntity::setNote, String.class)
                .column("wr_status", WriterRequestEntity::getStatus, WriterRequestEntity::setStatus, String.class)
                .nullable("wr_reason", WriterRequestEntity::getReason, WriterRequestEntity::setReason, String.class)
                .column("wr_createdAt", WriterRequestEntity::getCreatedAt, WriterRequestEntity::setCreatedAt,
                        Timestamp.class)
                .nullable("wr_decidedAt", WriterRequestEntity::getDecidedAt, WriterRequestEntity::setDecidedAt,
                        Timestamp.class)
                .build();
    }

    // projections: no id, read only

    /** A post of a list: the columns of {@code post}, then its author's login and its category */
    private static Table postRow(Table post) {
        // PostRow is a PostEntity, so the fields of the post table read and write it as they are
        return TableBuilder.of("post list row", PostRow::new)
                .columnsOf(post)
                .column(U_LOGIN, PostRow::getUserLogin, PostRow::setUserLogin, String.class)
                .column(C_TITLE_EN, PostRow::getCategoryTitleEn, PostRow::setCategoryTitleEn, String.class)
                .column(C_TITLE_RU, PostRow::getCategoryTitleRu, PostRow::setCategoryTitleRu, String.class)
                .column(C_SLUG, PostRow::getCategorySlug, PostRow::setCategorySlug, String.class)
                .build();
    }

    /** A comment as it is shown: the columns of {@code post_comment}, then its author's login */
    private static Table postCommentRow(Table postComment) {
        return TableBuilder.of("comment row", PostCommentRow::new)
                .columnsOf(postComment)
                .column(U_LOGIN, PostCommentRow::getUserLogin, PostCommentRow::setUserLogin, String.class)
                .build();
    }

    /** A comment of the admin's queue: as {@link #postCommentRow}, then its post's title and slug */
    private static Table queuedCommentRow(Table postComment) {
        return TableBuilder.of("queued comment row", QueuedCommentRow::new)
                .columnsOf(postComment)
                .column(U_LOGIN, QueuedCommentRow::getUserLogin, QueuedCommentRow::setUserLogin, String.class)
                .column(P_TITLE, QueuedCommentRow::getPostTitle, QueuedCommentRow::setPostTitle, String.class)
                .column("p_slug", QueuedCommentRow::getPostSlug, QueuedCommentRow::setPostSlug, String.class)
                .build();
    }

    /** A tag of a post: the post's id and the tag's title */
    private static Table postTagRow() {
        return TableBuilder.of("post tag row", PostTagRow::new)
                .column("pt_p_id", PostTagRow::getPostId, PostTagRow::setPostId, Long.class)
                .column(T_TITLE, PostTagRow::getTagTitle, PostTagRow::setTagTitle, String.class)
                .build();
    }

    /** The number of comments on a post */
    private static Table commentCountRow() {
        return TableBuilder.of("comment count", CommentCountRow::new)
                .column("pc_p_id", CommentCountRow::getPostId, CommentCountRow::setPostId, Long.class)
                .column("total", CommentCountRow::getTotal, CommentCountRow::setTotal, Long.class)
                .build();
    }

    /**
     * A stored HTTP session without its id: the session store reads and writes {@code http_session}
     * with raw SQL (its id is a hash, and an update checks the version), so the table is no mapped one
     */
    private static Table sessionRow() {
        return TableBuilder.of("http session", SessionRow::new)
                .column("hs_data", SessionRow::getData, SessionRow::setData, String.class)
                .column("hs_version", SessionRow::getVersion, SessionRow::setVersion, Long.class)
                .column("hs_createdAt", SessionRow::getCreatedAt, SessionRow::setCreatedAt, Timestamp.class)
                .column("hs_accessedAt", SessionRow::getAccessedAt, SessionRow::setAccessedAt, Timestamp.class)
                .column("hs_expiresAt", SessionRow::getExpiresAt, SessionRow::setExpiresAt, Timestamp.class)
                .build();
    }

    /** The number of likes of a post */
    private static Table likeCountRow() {
        return TableBuilder.of("like count", LikeCountRow::new)
                .column("pl_p_id", LikeCountRow::getPostId, LikeCountRow::setPostId, Long.class)
                .column("total", LikeCountRow::getTotal, LikeCountRow::setTotal, Long.class)
                .build();
    }

    /** A post's likes, and the viewer's own like and bookmark, counted (COUNT() gives BIGINT) */
    private static Table reactions() {
        return TableBuilder.of("reactions", Reactions::new)
                .column("likes", Reactions::getLikes, Reactions::setLikes, Long.class)
                .column("liked", Reactions::getLikedCount, Reactions::setLikedCount, Long.class)
                .column("saved", Reactions::getSavedCount, Reactions::setSavedCount, Long.class)
                .build();
    }

    /** The result of {@code SELECT COUNT(*) AS total} */
    private static Table countRow() {
        return TableBuilder.of("count", CountRow::new)
                .column("total", CountRow::getTotal, CountRow::setTotal, Long.class)
                .build();
    }

    /** What a session keeps of a user: id, login, password hash (for its stamp) and role */
    private static Table accountRow() {
        return TableBuilder.of("account", AccountRow::new)
                .column("u_id", AccountRow::getId, AccountRow::setId, Long.class)
                .column(U_LOGIN, AccountRow::getLogin, AccountRow::setLogin, String.class)
                .column("u_passwordHash", AccountRow::getPasswordHash, AccountRow::setPasswordHash, String.class)
                .column(UR_ROLE, AccountRow::getRole, AccountRow::setRole, String.class)
                .build();
    }

    /** A tag with the number of its posts */
    private static Table tagCount() {
        return TableBuilder.of("tag with post count", TagCount::new)
                .column("t_id", TagCount::getId, TagCount::setId, Long.class)
                .column(T_TITLE, TagCount::getTitle, TagCount::setTitle, String.class)
                .column("posts", TagCount::getPosts, TagCount::setPosts, Long.class)
                .build();
    }

    /** A category with the number of its posts: the columns of {@code category}, then {@code posts} */
    private static Table categoryCount(Table category) {
        return TableBuilder.of("category with post count", CategoryCount::new)
                .columnsOf(category)
                .column("posts", CategoryCount::getPosts, CategoryCount::setPosts, Long.class)
                .build();
    }

    /** A month with the number of its posts; YEAR() and MONTH() give INT */
    private static Table monthCount() {
        return TableBuilder.of("month with post count", MonthCount::new)
                .column("p_year", MonthCount::getYear, MonthCount::setYear, Integer.class)
                .column("p_month", MonthCount::getMonth, MonthCount::setMonth, Integer.class)
                .column("posts", MonthCount::getPosts, MonthCount::setPosts, Long.class)
                .build();
    }

    /** A post of the sitemap: its slug and the later of its publication and update dates */
    private static Table sitemapPost() {
        return TableBuilder.of("sitemap post", SitemapPost::new)
                .column("p_slug", SitemapPost::getSlug, SitemapPost::setSlug, String.class)
                .column("p_lastModified", SitemapPost::getLastModified, SitemapPost::setLastModified, Timestamp.class)
                .build();
    }

    /** The numbers of an author's posts and comments that a viewer may see; COUNT() gives BIGINT */
    private static Table authorCounts() {
        return TableBuilder.of("author counts", AuthorCounts::new)
                .column("posts", AuthorCounts::getPosts, AuthorCounts::setPosts, Long.class)
                .column("comments", AuthorCounts::getComments, AuthorCounts::setComments, Long.class)
                .build();
    }

    /**
     * A waiting request of the admin's list: the columns of {@code writer_request}, its member's login,
     * and {@code posts} and {@code comments}, counts of the member's posts and comments
     */
    private static Table writerRequestSummary() {
        return TableBuilder.of("writer request summary", WriterRequest::new)
                .column("wr_id", WriterRequest::getId, WriterRequest::setId, Long.class)
                .column("wr_u_id", WriterRequest::getUserId, WriterRequest::setUserId, Long.class)
                .column(U_LOGIN, WriterRequest::getUserLogin, WriterRequest::setUserLogin, String.class)
                .column("wr_note", WriterRequest::getNote, WriterRequest::setNote, String.class)
                .column("wr_status", WriterRequest::getStatus, WriterRequest::setStatus, String.class)
                .nullable("wr_reason", WriterRequest::getReason, WriterRequest::setReason, String.class)
                .column("wr_createdAt", WriterRequest::getCreatedAt, WriterRequest::setCreatedAt, Timestamp.class)
                .nullable("wr_decidedAt", WriterRequest::getDecidedAt, WriterRequest::setDecidedAt, Timestamp.class)
                .column("posts", WriterRequest::getPosts, WriterRequest::setPosts, Long.class)
                .column("comments", WriterRequest::getComments, WriterRequest::setComments, Long.class)
                .build();
    }

    /**
     * A user of the admin's list: {@code ui_registeredAt} is NULL for a user without a user_info row,
     * and {@code posts} and {@code comments} are counts
     */
    private static Table userSummary() {
        return TableBuilder.of("user summary", UserSummary::new)
                .column("u_id", UserSummary::getId, UserSummary::setId, Long.class)
                .column(U_LOGIN, UserSummary::getLogin, UserSummary::setLogin, String.class)
                .column(U_EMAIL, UserSummary::getEmail, UserSummary::setEmail, String.class)
                .column(UR_ROLE, UserSummary::getRole, UserSummary::setRole, String.class)
                .nullable("ui_registeredAt", UserSummary::getRegisteredAt, UserSummary::setRegisteredAt,
                        Timestamp.class)
                .column("posts", UserSummary::getPosts, UserSummary::setPosts, Long.class)
                .column("comments", UserSummary::getComments, UserSummary::setComments, Long.class)
                .build();
    }

}
