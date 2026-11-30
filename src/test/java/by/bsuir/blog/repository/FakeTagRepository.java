package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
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

    /** The post table, for the counts of {@link #getWithPostCounts}; set by the FakePostRepository built on this */
    private FakePostRepository posts;

    void usedBy(FakePostRepository posts) {
        this.posts = posts;
    }

    /** As the SQL's LEFT JOINs and GROUP BY count, ordered by title without case, then by id */
    @Override
    public List<TagCount> getWithPostCounts(Timestamp liveAt) throws TagRepositoryException {
        List<TagCount> counts = new ArrayList<>();
        for (Tag tag : rows()) {
            long count = this.postTags.stream().filter(pt -> pt.get(0) == tag.getId())
                    .map(pt -> this.posts.rows().stream().filter(p -> p.getId() == pt.get(1)).findFirst())
                    .filter(post -> post.isPresent() && (liveAt == null
                            || (post.get().isPublished() && !post.get().getPublishedAt().after(liveAt))))
                    .count();
            if (liveAt != null && count == 0) {
                continue;
            }
            TagCount row = new TagCount();
            row.setId(tag.getId());
            row.setTitle(tag.getTitle());
            row.setPosts(count);
            counts.add(row);
        }
        counts.sort(Comparator.comparing((TagCount t) -> t.getTitle().toLowerCase(Locale.ROOT))
                .thenComparing(TagCount::getId));
        return counts;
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

    /** Stores a tag with this title, as a test's starting data, and returns its id */
    public long insert(String title) throws RepositoryException {
        Tag tag = new Tag();
        tag.setTitle(title);
        return add(tag);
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
    public void removePostTagByPostId(Object postId) throws TagRepositoryException {
        long post = ((Number) postId).longValue();
        this.postTags.removeIf(pt -> pt.get(1) == post);
    }

    @Override
    public void copyPostTags(long fromId, long intoId) throws TagRepositoryException {
        for (List<Long> pt : new ArrayList<>(this.postTags)) {
            if (pt.get(0) == fromId) {
                this.postTags.add(Arrays.asList(intoId, pt.get(1)));
            }
        }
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

    /** The titles, in lower case, of the tags linked to the post; tags are one per title without case */
    Set<String> titlesOf(long postId) {
        Set<Long> tagIds = this.postTags.stream().filter(pt -> pt.get(1) == postId).map(pt -> pt.get(0))
                .collect(Collectors.toSet());
        return where(t -> tagIds.contains(t.getId())).stream().map(t -> t.getTitle().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

}
