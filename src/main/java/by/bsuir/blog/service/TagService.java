package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.service.exception.TagServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

public interface TagService {
    List<Tag> getAll() throws TagServiceException;

    List<Tag> getPostTag(long postId) throws ValidationException, TagServiceException;

    List<Tag> addPostTag(long postId, List<String> list) throws ValidationException, TagServiceException;

    void save(Tag tag) throws ValidationException, TagServiceException;

    Optional<Tag> save(String title) throws ValidationException, TagServiceException;

    Optional<Tag> getByTitle(String title) throws ValidationException, TagServiceException;

    void update(Tag tag) throws ValidationException, TagServiceException;

    /** Removes the tag's links to posts and then the tag, in one transaction; nothing for an unknown id */
    void delete(long tagId) throws ValidationException, TagServiceException;

    /** The tag with this id; empty if there is none */
    Optional<Tag> get(long tagId) throws ValidationException, TagServiceException;

    /** Every tag with the number of posts it is linked to, drafts and scheduled posts included, by title */
    List<TagCount> getAllWithCounts() throws TagServiceException;

    /**
     * Gives the tag another title (trimmed, at most 100 characters). Its page's address is its title,
     * so the old address stops working.
     *
     * @return false, and nothing changed, if there is no tag with the id
     * @throws TitleTakenException
     *             if another tag has the title (compared without case); merge them instead
     */
    boolean rename(long tagId, String title) throws ValidationException, TagServiceException;

    /**
     * Merges the tag {@code fromId} into {@code intoId}: every post of the first is linked to the
     * second (once), and the first is deleted, in one transaction.
     *
     * @return false, and nothing changed, if either tag does not exist
     * @throws ValidationException
     *             if the two ids are the same
     */
    boolean merge(long fromId, long intoId) throws ValidationException, TagServiceException;
}
