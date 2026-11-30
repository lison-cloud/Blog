package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.repository.exception.TagRepositoryException;

public interface TagRepository
        extends BaseRepository<Tag> {

    List<Tag> getByPostId(Object postId) throws TagRepositoryException;

    /**
     * The tags of all these posts in one query, as (post id, tag title) pairs ordered by post and then
     * by tag id (the order in which tags were created); empty, without a query, for no ids
     */
    List<PostTagRow> getByPostIds(Collection<Long> postIds) throws TagRepositoryException;

    long add(String title) throws TagRepositoryException;

    /**
     * Every tag with the number of posts linked to it, by title, in one query. With {@code liveAt}, only
     * the posts that are published and dated at or before it are counted, and tags with none are left
     * out (the public tag index: a tag of drafts only would reveal them); without it (null), every post
     * is counted and every tag listed (the admin's list).
     */
    List<TagCount> getWithPostCounts(Timestamp liveAt) throws TagRepositoryException;

    Optional<Tag> getByTitle(String title) throws TagRepositoryException;

    void addPostTag(Object tagId, Object postId) throws TagRepositoryException;

    void removePostTag(Object tagId, Object postId) throws TagRepositoryException;

    /** Removes every post_tag link of the post */
    void removePostTagByPostId(Object postId) throws TagRepositoryException;

    /**
     * Links every post of the tag {@code fromId} to the tag {@code intoId} as well, except the posts
     * already linked to it; the links of {@code fromId} stay (for merging two tags)
     */
    void copyPostTags(long fromId, long intoId) throws TagRepositoryException;

    /** Removes every post_tag link of the tag */
    void removePostTagByTagId(Object tagId) throws TagRepositoryException;

}
