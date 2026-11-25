package by.bsuir.blog.repository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.TagRepositoryException;

/** The {@code tag} and {@code post_tag} tables in memory, with the unique, case-insensitive title */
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

    /** Counts the calls of {@link #getByPostIds}, for tests of how many queries a page costs */
    public int postIdsQueries;

    @Override
    public List<PostTagRow> getByPostIds(Collection<Long> postIds) throws TagRepositoryException {
        if (postIds.isEmpty()) {
            return new ArrayList<>();
        }
        this.postIdsQueries++;
        // ORDER BY pt_p_id, pt_t_id
        return this.postTags.stream().filter(pt -> postIds.contains(pt.get(1)))
                .sorted(Comparator.<List<Long>, Long>comparing(pt -> pt.get(1)).thenComparing(pt -> pt.get(0)))
                .map(pt -> {
                    PostTagRow row = new PostTagRow();
                    row.setPostId(pt.get(1));
                    row.setTagTitle(this.rows().stream().filter(t -> t.getId() == pt.get(0)).findFirst().get().getTitle());
                    return row;
                }).collect(Collectors.toList());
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
        if (getByTitle(title).isPresent()) {
            throw new TagRepositoryException("Duplicate entry '" + title + "' for key 'tag.t_title'");
        }
        return idOf(insert(tag));
    }

    /** Like the unique key on t_title, which compares without case */
    @Override
    public long add(Tag tag) throws RepositoryException {
        checkTitleFree(tag);
        return super.add(tag);
    }

    @Override
    public void update(Tag tag) throws RepositoryException {
        checkTitleFree(tag);
        super.update(tag);
    }

    private void checkTitleFree(Tag tag) throws DuplicateKeyException {
        if (first(t -> t.getId() != tag.getId() && t.getTitle().equalsIgnoreCase(tag.getTitle())).isPresent()) {
            throw new DuplicateKeyException("Duplicate entry '" + tag.getTitle() + "' for key 'tag.t_title'");
        }
    }

    /** Without case, as MySQL compares in the schema's collation */
    @Override
    public Optional<Tag> getByTitle(String title) throws TagRepositoryException {
        return first(t -> t.getTitle().equalsIgnoreCase(title));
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
        Set<Long> tagIds = where(t -> t.getTitle().equalsIgnoreCase(title)).stream().map(Tag::getId)
                .collect(Collectors.toSet());
        return this.postTags.stream().filter(pt -> tagIds.contains(pt.get(0))).map(pt -> pt.get(1))
                .collect(Collectors.toList());
    }

}
