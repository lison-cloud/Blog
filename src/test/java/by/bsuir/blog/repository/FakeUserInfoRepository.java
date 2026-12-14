package by.bsuir.blog.repository;

import by.bsuir.blog.dto.UserInfo;

/** The {@code user_info} table in memory */
public final class FakeUserInfoRepository
        extends FakeBaseRepository<UserInfo>
        implements UserInfoRepository {

    @Override
    protected long idOf(UserInfo row) {
        return row.getId();
    }

    @Override
    protected void setId(UserInfo row, long id) {
        row.setId(id);
    }

}
