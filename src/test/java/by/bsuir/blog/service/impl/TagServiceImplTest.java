package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.ValidationException;

class TagServiceImplTest {

    private static final long POST_ID = 7;

    private final FakeTagRepository tags = new FakeTagRepository();

    private final TagService service = new TagServiceImpl(this.tags);

    private static List<String> titles(List<Tag> tags) {
        return tags.stream().map(Tag::getTitle).collect(Collectors.toList());
    }

    @Test
    void testSaveByTitleCreatesTagWithItsId() throws Exception {
        Tag tag = this.service.save("java").get();

        assertNotEquals(0, tag.getId());
        assertEquals("java", tag.getTitle());
        assertEquals("java", this.tags.find(tag.getId()).get().getTitle());
    }

    @Test
    void testSaveStoresTag() throws Exception {
        Tag tag = new Tag();
        tag.setTitle("jdbc");

        this.service.save(tag);

        assertEquals(Arrays.asList("jdbc"), titles(this.service.getAll()));
    }

    @Test
    void testGetByTitleFindsTagOrGivesEmpty() throws Exception {
        long id = this.service.save("java").get().getId();

        assertEquals(id, this.service.getByTitle("java").get().getId());
        assertFalse(this.service.getByTitle("Java").isPresent());
        assertFalse(this.service.getByTitle("cobol").isPresent());
    }

    @Test
    void testAddPostTagLinksExistingTagsAndCreatesMissingOnes() throws Exception {
        long java = this.service.save("java").get().getId();

        List<Tag> linked = this.service.addPostTag(POST_ID, Arrays.asList("java", "jdbc"));

        assertEquals(Arrays.asList("java", "jdbc"), titles(linked));
        assertEquals(java, linked.get(0).getId());
        assertEquals(2, this.service.getAll().size());
        assertTrue(this.tags.isLinked(java, POST_ID));
        assertTrue(this.tags.isLinked(linked.get(1).getId(), POST_ID));
    }

    @Test
    void testPostTagsAreTheLinkedOnes() throws Exception {
        this.service.addPostTag(POST_ID, Arrays.asList("java", "jdbc"));
        this.service.addPostTag(POST_ID + 1, Arrays.asList("life"));

        assertEquals(Arrays.asList("java", "jdbc"), titles(this.service.getPostTag(POST_ID)));
        assertEquals(Arrays.asList("life"), titles(this.service.getPostTag(POST_ID + 1)));
        assertTrue(this.service.getPostTag(POST_ID + 2).isEmpty());
    }

    @Test
    void testUpdateRenamesTag() throws Exception {
        Tag tag = this.service.save("jva").get();
        tag.setTitle("java");

        this.service.update(tag);

        assertEquals("java", this.tags.find(tag.getId()).get().getTitle());
    }

    @Test
    void testDeleteRemovesUnusedTag() throws Exception {
        long kept = this.service.save("java").get().getId();
        long deleted = this.service.save("cobol").get().getId();

        this.service.delete(deleted);

        assertEquals(Arrays.asList("java"), titles(this.service.getAll()));
        assertTrue(this.tags.find(kept).isPresent());
    }

    @Test
    void testRejectsInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.save((Tag) null));
        assertThrows(ValidationException.class, () -> this.service.save(""));
        assertThrows(ValidationException.class, () -> this.service.save((String) null));
        assertThrows(ValidationException.class, () -> this.service.getByTitle(""));
        assertThrows(ValidationException.class, () -> this.service.getPostTag(0));
        assertThrows(ValidationException.class, () -> this.service.addPostTag(0, Arrays.asList("java")));
        assertThrows(ValidationException.class, () -> this.service.addPostTag(POST_ID, null));
        assertThrows(ValidationException.class, () -> this.service.delete(0));
        assertTrue(this.tags.rows().isEmpty());
    }

}
