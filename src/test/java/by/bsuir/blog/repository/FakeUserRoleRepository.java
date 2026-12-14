package by.bsuir.blog.repository;

import java.util.Optional;

import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.repository.exception.UserRoleRepositoryException;

/** The {@code user_role} table in memory, holding the three roles that create.sql seeds */
public final class FakeUserRoleRepository
        extends FakeBaseRepository<UserRole>
        implements UserRoleRepository {

    public static final long ADMIN = 1;
    public static final long WRITER = 2;
    public static final long USER = 3;

    public FakeUserRoleRepository() {
        insert(new UserRole(ADMIN, "admin"));
        insert(new UserRole(WRITER, "writer"));
        insert(new UserRole(USER, "user"));
    }

    @Override
    protected long idOf(UserRole row) {
        return row.getId();
    }

    @Override
    protected void setId(UserRole row, long id) {
        row.setId(id);
    }

    @Override
    public Optional<UserRole> getByRole(String role) throws UserRoleRepositoryException {
        return first(r -> r.getRole().equalsIgnoreCase(role));
    }

}
