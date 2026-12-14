package by.bsuir.blog.repository.impl;

import java.util.Optional;

import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.UserRoleRepository;
import by.bsuir.blog.repository.exception.UserRoleRepositoryException;

/** The {@code user_role} table; {@code find} and {@code getAll} are inherited */
public class UserRoleRepositoryImpl
        extends AbstractBaseRepository<UserRole>
        implements UserRoleRepository {

    public UserRoleRepositoryImpl(EntityManager entityManager, Metadata metadata) {
        super(entityManager, metadata, UserRole.class);
    }

    @Override
    public Optional<UserRole> getByRole(String role) throws UserRoleRepositoryException {
        CriteriaBuilder cb = this.entityManager.criteriaBuilder();
        CriteriaSelect<UserRole> cs = cb.createSelect(this.table);
        try {
            return Optional.ofNullable(this.entityManager
                    .createQuery(cs.select(cs.where(cb.equal(this.table.getColumn(BlogMetadata.UR_ROLE), role))))
                    .getSingleResult());
        } catch (MapperException e) {
            throw new UserRoleRepositoryException(e);
        }
    }

}
