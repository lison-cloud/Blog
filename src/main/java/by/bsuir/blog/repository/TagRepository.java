package by.bsuir.blog.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Tag;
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

    Optional<Tag> getByTitle(String title) throws TagRepositoryException;

    void addPostTag(Object tagId, Object postId) throws TagRepositoryException;

    void removePostTag(Object tagId, Object postId) throws TagRepositoryException;

    /** Removes every post_tag link of the post */
    void removePostTagByPostId(Object postId) throws TagRepositoryException;

    /** Removes every post_tag link of the tag */
    void removePostTagByTagId(Object tagId) throws TagRepositoryException;

}
