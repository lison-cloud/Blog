package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;

/** {@link TagRepositoryImpl} on MySQL: the tag table and the post_tag links */
class TagRepositoryImplIT {

    private IntegrationDatabase db;
    private TagRepository tags;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.tags = new TagRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private static List<String> titles(List<Tag> tags) {
        return tags.stream().map(Tag::getTitle).sorted().collect(Collectors.toList());
    }

    private long id(String title) throws Exception {
        return this.tags.getByTitle(title).get().getId();
    }

    @Test
    void testGetByPostIdListsTheLinkedTags() throws Exception {
        assertEquals(Arrays.asList("*nix", "Linux", "Software"), titles(this.tags.getByPostId(3)));
        assertEquals(Arrays.asList("Java"), titles(this.tags.getByPostId(1)));
        assertTrue(this.tags.getByPostId(999).isEmpty());
    }

    @Test
    void testGetByTitleFindsTagOrGivesEmpty() throws Exception {
        assertEquals("Big Data", this.tags.getByTitle("Big Data").get().getTitle());
        assertFalse(this.tags.getByTitle("COBOL").isPresent());
    }

    @Test
    void testAddStoresTag() throws Exception {
        Tag tag = new Tag();
        tag.setTitle("Kotlin");

        long tagId = this.tags.add(tag);

        assertEquals(tagId, id("Kotlin"));
    }

    @Test
    void testAddPostTagAndRemovePostTagChangeTheLinks() throws Exception {
        this.tags.addPostTag(id("SQL"), 1);
        assertEquals(Arrays.asList("Java", "SQL"), titles(this.tags.getByPostId(1)));

        this.tags.removePostTag(id("Java"), 1);
        assertEquals(Arrays.asList("SQL"), titles(this.tags.getByPostId(1)));
    }

    @Test
    void testAddPostTagRefusesADuplicateLinkAndAnUnknownPost() throws Exception {
        long java = id("Java");
        assertThrows(RepositoryException.class, () -> this.tags.addPostTag(java, 1));
        assertThrows(RepositoryException.class, () -> this.tags.addPostTag(java, 999));
    }

    @Test
    void testRemovePostTagByPostIdAndByTagIdRemoveEveryLinkOfThatSide() throws Exception {
        this.tags.removePostTagByPostId(3);
        assertTrue(this.tags.getByPostId(3).isEmpty());
        assertEquals(Arrays.asList("Java"), titles(this.tags.getByPostId(1)));

        this.tags.addPostTag(id("Java"), 2);
        this.tags.removePostTagByTagId(id("Java"));
        assertTrue(this.tags.getByPostId(1).isEmpty());
        assertEquals(Arrays.asList(".NET", "C#"), titles(this.tags.getByPostId(2)));
    }

    @Test
    void testRemoveOfLinkedTagIsRefusedByTheForeignKey() throws Exception {
        long java = id("Java");
        assertThrows(RepositoryException.class, () -> this.tags.removeById(java));
    }

    @Test
    void testUpdateRenamesTag() throws Exception {
        Tag tag = this.tags.getByTitle("Big Data").get();
        tag.setTitle("Big data");

        this.tags.update(tag);

        assertEquals("Big data", this.tags.find(tag.getId()).get().getTitle());
    }

    @Test
    void testRemoveDeletesUnlinkedTag() throws Exception {
        long bigData = id("Big Data");

        this.tags.removeById(bigData);

        assertFalse(this.tags.find(bigData).isPresent());
    }

    @Test
    void testSeedHasOneTagPerTitle() throws Exception {
        assertEquals(21, this.tags.getAll().size());
        assertEquals(21, this.db.count("SELECT COUNT(DISTINCT t_title) FROM blog.tag"));
        assertEquals("C", this.tags.getByTitle("C").get().getTitle());
    }

    @Test
    void testTakenTitleIsADuplicateKeyWhateverItsCase() throws Exception {
        Tag java = new Tag();
        java.setTitle("JAVA");
        assertThrows(DuplicateKeyException.class, () -> this.tags.add(java));

        Tag sql = this.tags.getByTitle("SQL").get();
        sql.setTitle("Java");
        assertThrows(DuplicateKeyException.class, () -> this.tags.update(sql));
    }

    @Test
    void testGetByTitleIgnoresCase() throws Exception {
        assertEquals(id("Java"), this.tags.getByTitle("java").get().getId());
    }

    @Test
    void testPostCountsCountVisiblePostsOrEveryPost() throws Exception {
        // a draft tagged with a new tag "draftonly" and with "linux"
        PostEntity entity = new PostEntity();
        entity.setUserId(2);
        entity.setCategoryId(1);
        entity.setTitle("A draft");
        entity.setSlug("a-draft");
        entity.setCreatedAt(Timestamp.valueOf("2026-11-01 10:00:00"));
        long draft = new PostRepositoryImpl(this.db.entityManager(), this.db.metadata()).add(entity);
        long draftOnly = this.tags.add("draftonly");
        this.tags.addPostTag(draftOnly, draft);
        long linux = this.tags.getByTitle("linux").get().getId();
        this.tags.addPostTag(linux, draft);
        long unused = this.tags.add("unused");
        Timestamp now = new Timestamp(System.currentTimeMillis());

        List<TagCount> visible = this.tags.getWithPostCounts(now);
        List<TagCount> all = this.tags.getWithPostCounts(null);

        assertEquals(this.db.count("SELECT COUNT(DISTINCT pt_t_id) FROM blog.post_tag JOIN blog.post ON p_id = pt_p_id"
                + " WHERE p_published = 1"), visible.size());
        assertFalse(visible.stream().anyMatch(t -> t.getId() == draftOnly || t.getId() == unused));
        TagCount linuxVisible = visible.stream().filter(t -> t.getId() == linux).findFirst().get();
        TagCount linuxAll = all.stream().filter(t -> t.getId() == linux).findFirst().get();
        assertEquals(linuxAll.getPosts() - 1, linuxVisible.getPosts());
        assertEquals(0, all.stream().filter(t -> t.getId() == unused).findFirst().get().getPosts());
        assertEquals(1, all.stream().filter(t -> t.getId() == draftOnly).findFirst().get().getPosts());
        assertEquals(this.db.count("SELECT COUNT(*) FROM blog.tag"), all.size());
        // by title: the seed's eight linked tags, Java's post and C#'s and .NET's are visible
        assertTrue(visible.stream().map(TagCount::getTitle).collect(Collectors.toList()).indexOf("Java")
                < visible.stream().map(TagCount::getTitle).collect(Collectors.toList()).indexOf("Linux"));
    }

}
