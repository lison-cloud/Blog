package by.bsuir.blog.repository.impl;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.exception.TagRepositoryException;

public class TagRepositoryImpl
        extends AbstractBaseRepository<Tag>
        implements TagRepository {

    private final Table postTagTable;
    private final Table tagCountTable;

    public TagRepositoryImpl(EntityManager entityManager, Metadata metadata) {
        super(entityManager, metadata, Tag.class);
        this.postTagTable = metadata.entityTable(PostTagRow.class);
        this.tagCountTable = metadata.entityTable(TagCount.class);
    }

    @Override
    public List<TagCount> getWithPostCounts(Timestamp liveAt) throws TagRepositoryException {
        // LEFT JOINs keep tags without posts; COUNT(p_id) counts only the posts the ON clause accepts
        String sql = "SELECT t_id, t_title, COUNT(p_id) AS posts FROM tag"
                + " LEFT JOIN post_tag ON pt_t_id = t_id"
                + " LEFT JOIN post ON p_id = pt_p_id" + (liveAt == null ? "" : " AND p_published = 1 AND p_publishedAt <= ?")
                + " GROUP BY t_id, t_title" + (liveAt == null ? "" : " HAVING COUNT(p_id) > 0")
                + " ORDER BY t_title, t_id;";
        try {
            return this.entityManager.<TagCount>createQuery(sql,
                    liveAt == null ? new ArrayList<Object>() : Arrays.<Object>asList(liveAt), this.tagCountTable)
                    .getResultList();
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public List<Tag> getByPostId(Object postId) throws TagRepositoryException {
        try {
            return this.entityManager.<Tag>createQuery(
                    "SELECT " + QueryUtils.cols(this.table)
                            + " FROM tag JOIN post_tag ON tag.t_id=post_tag.pt_t_id WHERE post_tag.pt_p_id=?;",
                    postId, this.table).getResultList();
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public List<PostTagRow> getByPostIds(Collection<Long> postIds) throws TagRepositoryException {
        if (postIds.isEmpty()) {
            return new ArrayList<>();
        }
        String marks = String.join(",", Collections.nCopies(postIds.size(), "?"));
        try {
            return this.entityManager.<PostTagRow>createQuery("SELECT pt_p_id, t_title FROM post_tag"
                    + " JOIN tag ON t_id = pt_t_id WHERE pt_p_id IN (" + marks + ") ORDER BY pt_p_id, pt_t_id;",
                    new ArrayList<Object>(postIds), this.postTagTable).getResultList();
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public long add(String title) throws TagRepositoryException {
        try {
            return this.entityManager.createQuery("INSERT INTO tag(t_title) VALUES (?);", title).generatedKey();
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public Optional<Tag> getByTitle(String title) throws TagRepositoryException {
        CriteriaBuilder cb = this.entityManager.criteriaBuilder();
        CriteriaSelect<Tag> cs = cb.createSelect(this.table);
        try {
            return Optional.ofNullable(this.entityManager.createQuery(
                    cs.select(cs.where(cb.equal(this.table.getColumn("t_title"), title)))).getSingleResult());
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public void addPostTag(Object tagId, Object postId) throws TagRepositoryException {
        List<Object> vals = Arrays.asList(tagId, postId);
        try {
            this.entityManager.createQuery("INSERT INTO post_tag(pt_t_id, pt_p_id) VALUES (?,?)", vals);
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public void removePostTag(Object tagId, Object postId) throws TagRepositoryException {
        List<Object> vals = Arrays.asList(tagId, postId);
        try {
            this.entityManager.createQuery("DELETE FROM post_tag WHERE pt_t_id=? AND pt_p_id=?", vals);
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public void removePostTagByPostId(Object postId) throws TagRepositoryException {
        try {
            this.entityManager.createQuery("DELETE FROM post_tag WHERE pt_p_id=?", postId);
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public void copyPostTags(long fromId, long intoId) throws TagRepositoryException {
        try {
            // MySQL reads the SELECT into a temporary table first, so it may read the table it inserts into
            this.entityManager.createQuery("INSERT INTO post_tag(pt_t_id, pt_p_id) SELECT ?, pt_p_id FROM post_tag"
                    + " WHERE pt_t_id = ? AND pt_p_id NOT IN (SELECT pt_p_id FROM post_tag WHERE pt_t_id = ?);",
                    Arrays.<Object>asList(intoId, fromId, intoId));
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

    @Override
    public void removePostTagByTagId(Object tagId) throws TagRepositoryException {
        try {
            this.entityManager.createQuery("DELETE FROM post_tag WHERE pt_t_id=?", tagId);
        } catch (MapperException e) {
            throw new TagRepositoryException(e);
        }
    }

}
