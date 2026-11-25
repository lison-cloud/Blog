package by.bsuir.blog.repository;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.repository.exception.TagRepositoryException;

/** The {@code tag} and {@code post_tag} tables in memory */
public final class FakeTagRepository
        extends FakeBaseRepository<Tag>
        implements TagRepository {

    /** post_tag rows as [tag id, post id]; the pair is the primary key */
    private final Set<List<Long>> postTags = new LinkedHashSet<>();

    @Override
    protected long idOf(Tag row) {
        return row.getId();
    }

    @Override
    protected void setId(Tag row, long id) {
        row.setId(id);
    }

    /** Whether post_tag links the tag to the post */
    public boolean isLinked(long tagId, long postId) {
        return this.postTags.contains(Arrays.asList(tagId, postId));
    }

    @Override
    public List<Tag> getByPostId(Object postId) throws TagRepositoryException {
        long post = ((Number) postId).longValue();
        return where(t -> isLinked(t.getId(), post));
    }

    @Override
    public long add(String title) throws TagRepositoryException {
        Tag tag = new Tag();
        tag.setTitle(title);
        return idOf(insert(tag));
    }

    @Override
    public Optional<Tag> getByTitle(String title) throws TagRepositoryException {
        return first(t -> t.getTitle().equals(title));
    }

    @Override
    public void addPostTag(Object tagId, Object postId) throws TagRepositoryException {
        List<Long> row = Arrays.asList(((Number) tagId).longValue(), ((Number) postId).longValue());
        if (!this.postTags.add(row)) {
            throw new TagRepositoryException("Duplicate entry " + row + " for key post_tag.PRIMARY");
        }
    }

    @Override
    public void removePostTag(Object tagId, Object postId) throws TagRepositoryException {
        this.postTags.remove(Arrays.asList(((Number) tagId).longValue(), ((Number) postId).longValue()));
    }

    @Override
    public void removePostTagByPostId(Object postId) throws TagRepositoryException {
        long post = ((Number) postId).longValue();
        this.postTags.removeIf(pt -> pt.get(1) == post);
    }

    @Override
    public void removePostTagByTagId(Object tagId) throws TagRepositoryException {
        long tag = ((Number) tagId).longValue();
        this.postTags.removeIf(pt -> pt.get(0) == tag);
    }

    /** The ids of the posts linked to the tag with this title */
    List<Long> postIdsTagged(String title) {
        Set<Long> tagIds = where(t -> t.getTitle().equals(title)).stream().map(Tag::getId)
                .collect(Collectors.toSet());
        return this.postTags.stream().filter(pt -> tagIds.contains(pt.get(0))).map(pt -> pt.get(1))
                .collect(Collectors.toList());
    }

}
