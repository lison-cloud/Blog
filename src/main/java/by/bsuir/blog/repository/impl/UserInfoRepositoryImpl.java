package by.bsuir.blog.repository.impl;

import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.UserInfoRepository;

public class UserInfoRepositoryImpl
        extends AbstractBaseRepository<UserInfo>
        implements UserInfoRepository {

    public UserInfoRepositoryImpl(EntityManager entityManager, Metadata metadata) {
        super(entityManager, metadata, UserInfo.class);
    }

}
