package by.bsuir.blog.repository.impl;

import java.util.Optional;

import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.exception.UserRepositoryException;

public class UserRepositoryImpl
                extends AbstractBaseRepository<UserEntity>
                implements UserRepository {

        private final Table accountTable;

        public UserRepositoryImpl(EntityManager entityManager, Metadata metadata) {
                super(entityManager, metadata, UserEntity.class);
                this.accountTable = metadata.entityTable(AccountRow.class);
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
                                        cs.select(cs.where(cb.equal(table.getColumn("u_login"), login))))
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
                                        cs.select(cs.where(cb.equal(table.getColumn("u_email"), email))))
                                        .getSingleResult();
                } catch (MapperException e) {
                        throw new UserRepositoryException(e);
                }
                return Optional.ofNullable(obj);
        }

}
