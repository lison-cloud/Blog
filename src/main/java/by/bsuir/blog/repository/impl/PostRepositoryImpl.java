package by.bsuir.blog.repository.impl;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.MonthCount;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.PostFilter;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.exception.PostRepositoryException;

public class PostRepositoryImpl
                extends AbstractBaseRepository<PostEntity>
                implements PostRepository {

        /** The tables of a list page's rows; the columns of user and category have prefixes of their own */
        private static final String FROM = " FROM post JOIN user ON u_id = p_u_id JOIN category ON c_id = p_c_id";

        private final Table rowTable;
        private final Table countTable;
        private final Table monthTable;
        private final Table sitemapTable;
        private final Table authorTable;
        /** The select list of a list page: the columns of PostRow, with the content cut short */
        private final String rowColumns;

        public PostRepositoryImpl(EntityManager entityManager, Metadata metadata) {
                super(entityManager, metadata, PostEntity.class);
                this.rowTable = metadata.entityTable(PostRow.class);
                this.countTable = metadata.entityTable(CountRow.class);
                this.monthTable = metadata.entityTable(MonthCount.class);
                this.sitemapTable = metadata.entityTable(SitemapPost.class);
                this.authorTable = metadata.entityTable(AuthorCounts.class);
                this.rowColumns = QueryUtils.cols(this.rowTable).replace("p_content",
                                "LEFT(p_content, " + LIST_CONTENT_LENGTH + ") AS p_content");
        }

        @Override
        public Optional<PostEntity> getByTitle(String title) throws PostRepositoryException {
                CriteriaBuilder cb = this.entityManager.criteriaBuilder();
                CriteriaSelect<PostEntity> cs = cb.createSelect(this.table);

                try {
                        return Optional.ofNullable(this.entityManager.createQuery(
                                        cs.select(cs.where(cb.equal(table.getColumn(BlogMetadata.P_TITLE), title))))
                                        .getSingleResult());
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public List<PostEntity> getByUserId(Object userId) throws PostRepositoryException {
                try {
                        return this.entityManager.<PostEntity>createQuery(
                                        "SELECT " + QueryUtils.cols(this.table) + " FROM post WHERE p_u_id = ?"
                                                        // drafts have no publication date
                                                        + " ORDER BY COALESCE(p_publishedAt, p_createdAt) DESC;",
                                        userId, this.table).getResultList();
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public Optional<PostEntity> getBySlug(String slug) throws PostRepositoryException {
                try {
                        return Optional.ofNullable(this.entityManager.<PostEntity>createQuery(
                                        "SELECT " + QueryUtils.cols(this.table) + " FROM post WHERE p_slug=?;", slug,
                                        this.table).getSingleResult());
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public List<PostRow> getPostWithUserComment(long userId) throws PostRepositoryException {
                try {
                        // IN, not a JOIN with post_comment: a post the user commented on several times is listed once
                        return this.entityManager.<PostRow>createQuery("SELECT " + this.rowColumns + FROM
                                        + " WHERE p_id IN (SELECT pc_p_id FROM post_comment WHERE pc_u_id=?)"
                                        + " ORDER BY COALESCE(p_publishedAt, p_createdAt) DESC, p_id DESC;",
                                        userId, this.rowTable).getResultList();
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public List<PostRow> getPage(PostFilter filter, long offset, int limit) throws PostRepositoryException {
                List<Object> values = new ArrayList<>();
                String from = from(filter, values);
                String where = where(filter, values);
                values.add(limit);
                values.add(offset);
                // a member's saved posts in the order they were saved; drafts have no publication date;
                // the id keeps pages apart when dates are equal
                String order = filter.getSavedBy() > 0 ? "b_createdAt DESC"
                                : (filter.isPinnedFirst() ? "p_pinned DESC, " : "") + "COALESCE(p_publishedAt, p_createdAt) DESC";
                try {
                        return this.entityManager.<PostRow>createQuery("SELECT " + this.rowColumns + from + where
                                        + " ORDER BY " + order + ", p_id DESC"
                                        + " LIMIT ? OFFSET ?;", values, this.rowTable).getResultList();
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public List<MonthCount> getMonthCounts(Timestamp liveAt) throws PostRepositoryException {
                try {
                        // the DATETIME values are UTC, and YEAR() and MONTH() read them as stored
                        return this.entityManager.<MonthCount>createQuery("SELECT YEAR(p_publishedAt) AS p_year,"
                                        + " MONTH(p_publishedAt) AS p_month, COUNT(*) AS posts FROM post"
                                        + " WHERE p_published = 1 AND p_publishedAt <= ?"
                                        + " GROUP BY p_year, p_month ORDER BY p_year DESC, p_month DESC;", liveAt,
                                        this.monthTable).getResultList();
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public List<SitemapPost> getSitemapPosts(Timestamp liveAt, int limit) throws PostRepositoryException {
                try {
                        // a post updated before it was published (a scheduled post) changed last at its publication
                        return this.entityManager.<SitemapPost>createQuery("SELECT p_slug,"
                                        + " GREATEST(p_publishedAt, COALESCE(p_updatedAt, p_publishedAt)) AS p_lastModified"
                                        + " FROM post WHERE p_published = 1 AND p_publishedAt <= ?"
                                        + " ORDER BY p_lastModified DESC, p_id DESC LIMIT ?;", Arrays.<Object>asList(liveAt, limit),
                                        this.sitemapTable).getResultList();
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public void updatePinned(PostEntity post) throws PostRepositoryException {
                try {
                        this.entityManager.update(this.table, post, Collections.singleton(BlogMetadata.P_PINNED));
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public AuthorCounts countByAuthor(long userId, PostFilter posts, PostFilter commentedPosts,
                        boolean waitingComments) throws PostRepositoryException {
                List<Object> values = new ArrayList<>();
                values.add(userId);
                String postCondition = visibility(posts, values);
                values.add(userId);
                String commentCondition = visibility(commentedPosts, values);
                try {
                        // two counts in one statement: pc_u_id and p_u_id have indexes (an index and a foreign key's)
                        AuthorCounts counts = this.entityManager.<AuthorCounts>createQuery(
                                        "SELECT (SELECT COUNT(*) FROM post WHERE p_u_id = ?"
                                                        + (postCondition.isEmpty() ? "" : " AND " + postCondition) + ") AS posts,"
                                                        + " (SELECT COUNT(*) FROM post_comment JOIN post ON p_id = pc_p_id WHERE pc_u_id = ?"
                                                        + (waitingComments ? "" : " AND pc_approved = 1")
                                                        + (commentCondition.isEmpty() ? "" : " AND " + commentCondition)
                                                        + ") AS comments;",
                                        values, this.authorTable).getSingleResult();
                        return counts == null ? new AuthorCounts() : counts;
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        @Override
        public long count(PostFilter filter) throws PostRepositoryException {
                List<Object> values = new ArrayList<>();
                String from = from(filter, values);
                String where = where(filter, values);
                try {
                        CountRow count = this.entityManager.<CountRow>createQuery(
                                        "SELECT COUNT(*) AS total" + from + where + ";", values, this.countTable)
                                        .getSingleResult();
                        return count == null ? 0 : count.getTotal();
                } catch (MapperException e) {
                        throw new PostRepositoryException(e);
                }
        }

        /**
         * The tables of the filter's list, {@link #FROM} and, for a member's saved posts, their bookmarks
         * (one row per post: the key is the member and the post); adds the member's id to {@code values}
         */
        private static String from(PostFilter filter, List<Object> values) {
                if (filter.getSavedBy() <= 0) {
                        return FROM;
                }
                values.add(filter.getSavedBy());
                return FROM + " JOIN bookmark ON b_p_id = p_id AND b_u_id = ?";
        }

        /**
         * The condition of the filter's visibility on the columns of {@code post}, empty for posts in any
         * state; adds the values of its parameters to {@code values}
         */
        private static String visibility(PostFilter filter, List<Object> values) {
                if (filter.getLiveAt() == null) {
                        return "";
                }
                // a scheduled post (published, dated later) is hidden like a draft
                String live = "p_published = 1 AND p_publishedAt <= ?";
                values.add(filter.getLiveAt());
                if (filter.getOwnerId() > 0) {
                        values.add(filter.getOwnerId());
                        return "((" + live + ") OR p_u_id = ?)";
                }
                return live;
        }

        /**
         * The WHERE clause of the filter, after {@link #FROM}; adds the values of its parameters to
         * {@code values}. Every value is a parameter, never part of the SQL text.
         */
        private static String where(PostFilter filter, List<Object> values) {
                List<String> conditions = new ArrayList<>();
                String visible = visibility(filter, values);
                if (!visible.isEmpty()) {
                        conditions.add(visible);
                }
                if (filter.getAuthorLogin() != null) {
                        conditions.add("u_login = ?");
                        values.add(filter.getAuthorLogin());
                }
                if (filter.getCategorySlug() != null) {
                        conditions.add("c_slug = ?");
                        values.add(filter.getCategorySlug());
                }
                if (filter.getTagTitle() != null) {
                        // IN, not a join: the row of a post stays one row
                        conditions.add("p_id IN (SELECT pt_p_id FROM post_tag JOIN tag ON t_id = pt_t_id WHERE t_title = ?)");
                        values.add(filter.getTagTitle());
                }
                if (filter.getText() != null) {
                        // the collation utf8mb4_unicode_ci makes LIKE ignore case; \ is LIKE's default escape
                        // character, which QueryUtils.containing puts before %, _ and \ of the text
                        conditions.add("(p_title LIKE ? OR p_content LIKE ?)");
                        String pattern = QueryUtils.containing(filter.getText());
                        values.add(pattern);
                        values.add(pattern);
                }
                if (filter.getLanguage() != null) {
                        conditions.add("p_lang = ?");
                        values.add(filter.getLanguage());
                }
                if (filter.getPublishedFrom() != null) {
                        // a range, not YEAR() and MONTH(), so that an index on p_publishedAt could serve it
                        conditions.add("p_publishedAt >= ?");
                        values.add(filter.getPublishedFrom());
                }
                if (filter.getPublishedBefore() != null) {
                        conditions.add("p_publishedAt < ?");
                        values.add(filter.getPublishedBefore());
                }
                if (filter.getRelatedTo() > 0) {
                        // the post's category is read by a subquery, and so are the posts that share a tag
                        // with it: the caller needs to know nothing of the post but its id
                        conditions.add("p_id <> ? AND (p_c_id = (SELECT related.p_c_id FROM post related WHERE related.p_id = ?)"
                                        + " OR p_id IN (SELECT other.pt_p_id FROM post_tag other"
                                        + " JOIN post_tag own ON own.pt_t_id = other.pt_t_id WHERE own.pt_p_id = ?))");
                        values.add(filter.getRelatedTo());
                        values.add(filter.getRelatedTo());
                        values.add(filter.getRelatedTo());
                }
                return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        }

}
