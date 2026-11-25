package by.bsuir.blog.repository.impl;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;

public class PostCommentRepositoryImpl
                extends AbstractBaseRepository<PostCommentEntity>
                implements PostCommentRepository {

        public PostCommentRepositoryImpl(EntityManager entityManager, Metadata metadata) {
                super(entityManager, metadata, PostCommentEntity.class);
        }

        @Override
        public List<PostCommentEntity> getByUserLogin(String login) throws PostCommentRepositoryException {
                return this.select("pc_u_login=?", Collections.<Object>singletonList(login));
        }

        @Override
        public List<PostCommentEntity> getByPostId(Object postId) throws PostCommentRepositoryException {
                return this.select("pc_p_id=?", Collections.<Object>singletonList(postId));
        }

        @Override
        public List<PostCommentEntity> getByPostIdAndUserLogin(Object postId, String login)
                        throws PostCommentRepositoryException {
                return this.select("pc_p_id=? AND pc_u_login=?", Arrays.<Object>asList(postId, login));
        }

        /**
         * The comments that meet the condition, oldest first: by date, and by id for comments of the
         * same second, so that a conversation reads in the order it was written whatever order the
         * server returns rows in without an ORDER BY
         */
        private List<PostCommentEntity> select(String condition, List<Object> values) throws PostCommentRepositoryException {
                try {
                        return this.entityManager.<PostCommentEntity>createQuery("SELECT " + QueryUtils.cols(this.table)
                                        + " FROM post_comment WHERE " + condition + " ORDER BY pc_publishedAt, pc_id;",
                                        values, this.table).getResultList();
                } catch (MapperException e) {
                        throw new PostCommentRepositoryException(e);
                }
        }

        @Override
        public void updateUserLogin(String oldLogin, String newLogin) throws PostCommentRepositoryException {
                try {
                        this.entityManager.createQuery("UPDATE post_comment SET pc_u_login=? WHERE pc_u_login=?;",
                                        Arrays.<Object>asList(newLogin, oldLogin));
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
