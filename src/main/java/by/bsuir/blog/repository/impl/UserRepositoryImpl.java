package by.bsuir.blog.repository.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.exception.UserRepositoryException;

public class UserRepositoryImpl
                extends AbstractBaseRepository<UserEntity>
                implements UserRepository {

        private final Table accountTable;
        private final Table summaryTable;
        private final Table countTable;

        public UserRepositoryImpl(EntityManager entityManager, Metadata metadata) {
                super(entityManager, metadata, UserEntity.class);
                this.accountTable = metadata.entityTable(AccountRow.class);
                this.summaryTable = metadata.entityTable(UserSummary.class);
                this.countTable = metadata.entityTable(CountRow.class);
        }

        @Override
        public long countByRoleForUpdate(long roleId) throws UserRepositoryException {
                try {
                        CountRow count = this.entityManager.<CountRow>createQuery(
                                        "SELECT COUNT(*) AS total FROM user WHERE u_ur_id = ? FOR UPDATE;", roleId,
                                        this.countTable).getSingleResult();
                        return count == null ? 0 : count.getTotal();
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
        }

        @Override
        public Optional<UserEntity> findForUpdate(long id) throws UserRepositoryException {
                try {
                        return Optional.ofNullable(this.entityManager.<UserEntity>createQuery(
                                        "SELECT " + QueryUtils.cols(this.table) + " FROM user WHERE u_id = ? FOR UPDATE;", id,
                                        this.table).getSingleResult());
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
        }

        @Override
        public long count() throws UserRepositoryException {
                try {
                        CountRow count = this.entityManager.<CountRow>createQuery("SELECT COUNT(*) AS total FROM user;",
                                        new ArrayList<Object>(), this.countTable).getSingleResult();
                        return count == null ? 0 : count.getTotal();
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
        }

        @Override
        public List<UserSummary> getPage(long offset, int limit) throws UserRepositoryException {
                try {
                        // the counts are subqueries per row of the page, by the indexed p_u_id and pc_u_id
                        return this.entityManager.<UserSummary>createQuery("SELECT u_id, u_login, u_email, ur_role,"
                                        + " ui_registeredAt,"
                                        + " (SELECT COUNT(*) FROM post WHERE p_u_id = u_id) AS posts,"
                                        + " (SELECT COUNT(*) FROM post_comment WHERE pc_u_id = u_id) AS comments"
                                        + " FROM user JOIN user_role ON ur_id = u_ur_id LEFT JOIN user_info ON ui_id = u_ui_id"
                                        + " ORDER BY u_id LIMIT ? OFFSET ?;",
                                        Arrays.<Object>asList(limit, offset), this.summaryTable).getResultList();
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
        }

        @Override
        public Optional<AccountRow> getAccount(long id) throws UserRepositoryException {
                try {
                        return Optional.ofNullable(this.entityManager.<AccountRow>createQuery(
                                        "SELECT " + QueryUtils.cols(this.accountTable)
                                                        + " FROM user JOIN user_role ON ur_id = u_ur_id WHERE u_id = ?;",
                                        id, this.accountTable).getSingleResult());
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
        }

        @Override
        public Optional<UserEntity> getByLogin(String login) throws UserRepositoryException {
                CriteriaBuilder cb = this.entityManager.criteriaBuilder();
                CriteriaSelect<UserEntity> cs = cb.createSelect(this.table);

                UserEntity obj = null;
                try {
                        obj = this.entityManager.createQuery(
                                        cs.select(cs.where(cb.equal(table.getColumn(BlogMetadata.U_LOGIN), login))))
                                        .getSingleResult();
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
                return Optional.ofNullable(obj);
        }

        @Override
        public Optional<UserEntity> getByEmail(String email) throws UserRepositoryException {
                CriteriaBuilder cb = this.entityManager.criteriaBuilder();
                CriteriaSelect<UserEntity> cs = cb.createSelect(this.table);

                UserEntity obj = null;
                try {
                        obj = this.entityManager.createQuery(
                                        cs.select(cs.where(cb.equal(table.getColumn(BlogMetadata.U_EMAIL), email))))
                                        .getSingleResult();
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
                return Optional.ofNullable(obj);
        }

}
