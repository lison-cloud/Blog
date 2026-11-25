package by.bsuir.blog.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.TagRepositoryException;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.TagServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.ValidationUtil;

public class TagServiceImpl
        implements TagService {

    /** t_title is VARCHAR(100); MySQL counts characters (code points) */
    private static final int MAX_TITLE_LENGTH = 100;

    private final TagRepository tagRepository;
    private final Transactions transactions;

    public TagServiceImpl(TagRepository tagRepository, Transactions transactions) {
        this.tagRepository = tagRepository;
        this.transactions = transactions;
    }

    @Override
    public List<Tag> getAll() throws TagServiceException {
        try {
            return this.tagRepository.getAll();
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    @Override
    public List<Tag> getPostTag(long postId) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroOrLess(postId);
        try {
            return this.tagRepository.getByPostId(postId);
        } catch (TagRepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    /** @throws ValidationException also if another tag has the title (compared without case) */
    @Override
    public void save(Tag tag) throws ValidationException, TagServiceException {
        ValidationUtil.isPresented(tag);
        try {
            this.tagRepository.add(tag);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("tag title is taken", e);
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    /** @throws ValidationException also if another tag has the title (compared without case) */
    @Override
    public void update(Tag tag) throws ValidationException, TagServiceException {
        ValidationUtil.isPresented(tag);
        try {
            this.tagRepository.update(tag);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("tag title is taken", e);
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    /** Removes the tag's links to posts and then the tag, in one transaction */
    @Override
    public void delete(long tagId) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroOrLess(tagId);
        try {
            this.transactions.inTransaction(() -> {
                this.tagRepository.removePostTagByTagId(tagId);
                this.tagRepository.removeById(tagId);
                return null;
            });
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    @Override
    public Optional<Tag> get(long tagId) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroOrLess(tagId);
        try {
            return this.tagRepository.find(tagId);
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    @Override
    public List<TagCount> getAllWithCounts() throws TagServiceException {
        try {
            return this.tagRepository.getWithPostCounts(null);
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    @Override
    public boolean rename(long tagId, String title) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroOrLess(tagId);
        ValidationUtil.isNotBlank(title);
        List<String> valid = validTitles(Collections.singletonList(title));
        try {
            // load, modify, save
            Optional<Tag> stored = this.tagRepository.find(tagId);
            if (!stored.isPresent()) {
                return false;
            }
            Optional<Tag> holder = this.tagRepository.getByTitle(valid.get(0));
            if (holder.isPresent() && holder.get().getId() != tagId) {
                throw new TitleTakenException("tag title is taken");
            }
            stored.get().setTitle(valid.get(0));
            this.tagRepository.update(stored.get());
            return true;
        } catch (DuplicateKeyException e) {
            throw new TitleTakenException("tag title is taken", e);
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    @Override
    public boolean merge(long fromId, long intoId) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroOrLess(fromId);
        ValidationUtil.isZeroOrLess(intoId);
        if (fromId == intoId) {
            throw new ValidationException("a tag cannot be merged into itself");
        }
        try {
            return this.transactions.inTransaction(() -> {
                if (!this.tagRepository.find(fromId).isPresent() || !this.tagRepository.find(intoId).isPresent()) {
                    return false;
                }
                this.tagRepository.copyPostTags(fromId, intoId);
                this.tagRepository.removePostTagByTagId(fromId);
                this.tagRepository.removeById(fromId);
                return true;
            });
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    /**
     * Links the post to a tag of each title, creating the tags that do not exist yet, in one
     * transaction: if anything fails, no tag is created and no link is added.
     */
    @Override
    public List<Tag> addPostTag(long postId, List<String> titles) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroOrLess(postId);
        List<String> valid = validTitles(titles);
        try {
            return this.transactions.inTransaction(() -> linkTags(this.tagRepository, postId, valid));
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    /**
     * The titles to tag a post with: empty and blank entries (from splitting a form field on
     * whitespace) are left out, the others are trimmed
     *
     * @throws ValidationException if the list is null or a title is longer than t_title allows
     */
    static List<String> validTitles(List<String> titles) throws ValidationException {
        ValidationUtil.isPresented(titles);
        List<String> valid = new ArrayList<>();
        for (String title : titles) {
            if (title == null || title.trim().isEmpty()) {
                continue;
            }
            String trimmed = title.trim();
            if (trimmed.codePointCount(0, trimmed.length()) > MAX_TITLE_LENGTH) {
                throw new ValidationException("tag longer than " + MAX_TITLE_LENGTH);
            }
            valid.add(trimmed);
        }
        return valid;
    }

    /**
     * Links the post to a tag of each title, creating the missing tags, and returns the linked tags.
     * Two titles that MySQL treats as the same tag (they differ only in case) are linked once. Any
     * failure propagates, so the caller's transaction rolls back; package-private because
     * {@code PostServiceImpl} links the tags of a new or edited post inside its own transaction.
     */
    static List<Tag> linkTags(TagRepository tagRepository, long postId, List<String> titles)
            throws RepositoryException {
        List<Tag> linked = new ArrayList<>();
        Set<Long> linkedIds = new HashSet<>();
        for (String title : titles) {
            Optional<Tag> found = tagRepository.getByTitle(title);
            Tag tag;
            if (found.isPresent()) {
                tag = found.get();
            } else {
                tag = new Tag();
                tag.setTitle(title);
                tag.setId(tagRepository.add(tag));
            }
            if (linkedIds.add(tag.getId())) {
                tagRepository.addPostTag(tag.getId(), postId);
                linked.add(tag);
            }
        }
        return linked;
    }

    @Override
    public Optional<Tag> getByTitle(String title) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroLength(title);

        try {
            return this.tagRepository.getByTitle(title);
        } catch (TagRepositoryException e) {
            throw new TagServiceException(e);
        }
    }

    /** @throws ValidationException also if a tag with the title exists (compared without case) */
    @Override
    public Optional<Tag> save(String title) throws ValidationException, TagServiceException {
        ValidationUtil.isZeroLength(title);

        Tag tag = new Tag();
        tag.setTitle(title);
        try {
            tag.setId(this.tagRepository.add(tag));
        } catch (DuplicateKeyException e) {
            throw new ValidationException("tag title is taken", e);
        } catch (RepositoryException e) {
            throw new TagServiceException(e);
        }
        return Optional.ofNullable(tag);
    }

}
