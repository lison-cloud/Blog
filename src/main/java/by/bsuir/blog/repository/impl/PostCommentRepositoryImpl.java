package by.bsuir.blog.repository.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.entities.CommentCountRow;
import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostCommentRow;
import by.bsuir.blog.entities.QueuedCommentRow;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;

public class PostCommentRepositoryImpl
                extends AbstractBaseRepository<PostCommentEntity>
                implements PostCommentRepository {

        /** The comment's columns and its author's login, in one join */
        private final Table rowTable;
        private final Table countTable;
        /** A comment of the queue: as rowTable, then its post's title and slug */
        private final Table queuedTable;
        private final Table countRowTable;

        public PostCommentRepositoryImpl(EntityManager entityManager, Metadata metadata) {
                super(entityManager, metadata, PostCommentEntity.class);
                this.rowTable = metadata.entityTable(PostCommentRow.class);
                this.countTable = metadata.entityTable(CommentCountRow.class);
                this.queuedTable = metadata.entityTable(QueuedCommentRow.class);
                this.countRowTable = metadata.entityTable(CountRow.class);
        }

        @Override
        public List<CommentCountRow> countByPostIds(Collection<Long> postIds) throws PostCommentRepositoryException {
                if (postIds.isEmpty()) {
                        return new ArrayList<>();
                }
                String marks = String.join(",", Collections.nCopies(postIds.size(), "?"));
                try {
                        // pc_p_id has an index (its foreign key's), so this reads only these posts' comments
                        return this.entityManager.<CommentCountRow>createQuery("SELECT pc_p_id, COUNT(*) AS total"
                                        + " FROM post_comment WHERE pc_p_id IN (" + marks + ") AND pc_approved = 1"
                                        + " GROUP BY pc_p_id;",
                                        new ArrayList<Object>(postIds), this.countTable).getResultList();
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public boolean hasApproved(long userId) throws PostCommentRepositoryException {
                try {
                        // stops at the first approved comment it finds in the index (pc_u_id, pc_approved)
                        CountRow count = this.entityManager.<CountRow>createQuery("SELECT COUNT(*) AS total FROM"
                                        + " (SELECT 1 FROM post_comment WHERE pc_u_id = ? AND pc_approved = 1 LIMIT 1) AS approved;",
                                        userId, this.countRowTable).getSingleResult();
                        return count != null && count.getTotal() > 0;
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public long countWaiting() throws PostCommentRepositoryException {
                try {
                        CountRow count = this.entityManager.<CountRow>createQuery(
                                        "SELECT COUNT(*) AS total FROM post_comment WHERE pc_approved = 0;",
                                        new ArrayList<Object>(), this.countRowTable).getSingleResult();
                        return count == null ? 0 : count.getTotal();
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public List<QueuedCommentRow> getWaitingPage(long offset, int limit) throws PostCommentRepositoryException {
                try {
                        return this.entityManager.<QueuedCommentRow>createQuery("SELECT " + QueryUtils.cols(this.queuedTable)
                                        + " FROM post_comment JOIN user ON u_id = pc_u_id JOIN post ON p_id = pc_p_id"
                                        + " WHERE pc_approved = 0 ORDER BY pc_publishedAt, pc_id LIMIT ? OFFSET ?;",
                                        Arrays.<Object>asList(limit, offset), this.queuedTable).getResultList();
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public void updateText(PostCommentEntity comment) throws PostCommentRepositoryException {
                try {
                        this.entityManager.update(this.table, comment,
                                        new HashSet<>(Arrays.asList(BlogMetadata.PC_TEXT, BlogMetadata.PC_UPDATED_AT)));
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public void updateApproved(PostCommentEntity comment) throws PostCommentRepositoryException {
                try {
                        this.entityManager.update(this.table, comment, Collections.singleton(BlogMetadata.PC_APPROVED));
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public List<PostCommentRow> getByUserId(long userId) throws PostCommentRepositoryException {
                return this.select("pc_u_id=?", userId);
        }

        @Override
        public List<PostCommentRow> getByPostId(Object postId) throws PostCommentRepositoryException {
                return this.select("pc_p_id=?", postId);
        }

        @Override
        public Optional<PostCommentRow> getRow(long commentId) throws PostCommentRepositoryException {
                return this.select("pc_id=?", commentId).stream().findFirst();
        }

        /**
         * The comments that meet the condition with their authors' logins, oldest first: by date, and by
         * id for comments of the same second, so that a conversation reads in the order it was written
         * whatever order the server returns rows in without an ORDER BY
         */
        private List<PostCommentRow> select(String condition, Object value) throws PostCommentRepositoryException {
                try {
                        return this.entityManager.<PostCommentRow>createQuery("SELECT " + QueryUtils.cols(this.rowTable)
                                        + " FROM post_comment JOIN user ON u_id = pc_u_id WHERE " + condition
                                        + " ORDER BY pc_publishedAt, pc_id;", value, this.rowTable).getResultList();
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public void removeByPostId(Object postId) throws PostCommentRepositoryException {
                try {
                        this.entityManager.createQuery("DELETE FROM post_comment WHERE pc_p_id=?;", postId);
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

}
