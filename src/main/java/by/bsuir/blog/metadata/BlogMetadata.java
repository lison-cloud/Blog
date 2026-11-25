package by.bsuir.blog.metadata;

import java.util.HashMap;
import java.util.Map;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.metadata.impl.AccountRowMetadata;
import by.bsuir.blog.metadata.impl.CategoryMetadata;
import by.bsuir.blog.metadata.impl.CountRowMetadata;
import by.bsuir.blog.metadata.impl.PostCommentEntityMetadata;
import by.bsuir.blog.metadata.impl.PostEntityMetadata;
import by.bsuir.blog.metadata.impl.PostRowMetadata;
import by.bsuir.blog.metadata.impl.PostTagRowMetadata;
import by.bsuir.blog.metadata.impl.TagCountMetadata;
import by.bsuir.blog.metadata.impl.TagMetadata;
import by.bsuir.blog.metadata.impl.UserEntityMetadata;
import by.bsuir.blog.metadata.impl.UserInfoMetadata;
import by.bsuir.blog.metadata.impl.UserRoleMetadata;
import by.bsuir.blog.metadata.impl.UserSummaryMetadata;

/**
 * The table of every class the application persists, and the result columns of the read-only
 * queries that span tables ({@code PostRow}, {@code PostTagRow}, {@code CountRow}, {@code AccountRow}, {@code TagCount}, {@code UserSummary}); immutable once
 * constructed
 */
public class BlogMetadata
        implements Metadata {

    private final Map<Class<?>, Table> metadata = new HashMap<>();

    public BlogMetadata() {
        metadata.put(UserEntity.class, new UserEntityMetadata());
        metadata.put(PostEntity.class, new PostEntityMetadata());
        metadata.put(PostCommentEntity.class, new PostCommentEntityMetadata());
        metadata.put(UserRole.class, new UserRoleMetadata());
        metadata.put(UserInfo.class, new UserInfoMetadata());
        metadata.put(Tag.class, new TagMetadata());
        metadata.put(Category.class, new CategoryMetadata());
        // projections: rows of joins and counts, which no table of the schema holds
        metadata.put(PostRow.class, new PostRowMetadata());
        metadata.put(PostTagRow.class, new PostTagRowMetadata());
        metadata.put(CountRow.class, new CountRowMetadata());
        metadata.put(AccountRow.class, new AccountRowMetadata());
        metadata.put(TagCount.class, new TagCountMetadata());
        metadata.put(UserSummary.class, new UserSummaryMetadata());
    }

    @Override
    public Table entityTable(Class<?> clazz) {
        Table t = metadata.get(clazz);
        if(t==null) {
            throw new RuntimeException("no metadata found for clazz: " + clazz.getName());
        }
        return t;
    }

}
