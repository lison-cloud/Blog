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
import by.bsuir.blog.repository.Failing;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.service.exception.TagServiceException;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

class TagServiceImplTest {

    private static final long POST_ID = 7;

    private final FakeTagRepository tags = new FakeTagRepository();

    private final FakeTransactions transactions = new FakeTransactions();

    private final TagService service = new TagServiceImpl(this.tags, this.transactions);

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
        // MySQL compares titles without case
        assertEquals(id, this.service.getByTitle("Java").get().getId());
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
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testAddPostTagSkipsBlankTitlesAndLinksATagOnce() throws Exception {
        List<Tag> linked = this.service.addPostTag(POST_ID, Arrays.asList("", "java", " ", "java", " jdbc "));

        assertEquals(Arrays.asList("java", "jdbc"), titles(linked));
        assertEquals(Arrays.asList("java", "jdbc"), titles(this.service.getPostTag(POST_ID)));
    }

    @Test
    void testAddPostTagRejectsTooLongTitleBeforeWritingAnything() {
        StringBuilder title = new StringBuilder();
        for (int i = 0; i < 101; i++) {
            title.append('x');
        }

        assertThrows(ValidationException.class,
                () -> this.service.addPostTag(POST_ID, Arrays.asList("java", title.toString())));
        assertTrue(this.tags.rows().isEmpty());
    }

    @Test
    void testAddPostTagReportsAFailedLinkInsteadOfSkippingIt() {
        // review C4: the failure used to be swallowed, leaving the post with some tags missing
        TagService failing = new TagServiceImpl(Failing.on(TagRepository.class, this.tags, "addPostTag", 2),
                this.transactions);

        assertThrows(TagServiceException.class, () -> failing.addPostTag(POST_ID, Arrays.asList("java", "jdbc")));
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
    void testDeleteRemovesTheTagsLinksFirst() throws Exception {
        List<Tag> linked = this.service.addPostTag(POST_ID, Arrays.asList("java", "jdbc"));
        long java = linked.get(0).getId();

        this.service.delete(java);

        assertFalse(this.tags.find(java).isPresent());
        assertFalse(this.tags.isLinked(java, POST_ID));
        assertTrue(this.tags.isLinked(linked.get(1).getId(), POST_ID));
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

    @Test
    void testTakenTitleIsAValidationError() throws Exception {
        Tag kotlin = this.service.save("kotlin").get();
        Tag same = new Tag();
        same.setTitle("Kotlin");
        Tag renamed = new Tag();
        renamed.setId(this.service.save("scala").get().getId());
        renamed.setTitle("KOTLIN");

        assertThrows(ValidationException.class, () -> this.service.save("kotlin"));
        assertThrows(ValidationException.class, () -> this.service.save(same));
        assertThrows(ValidationException.class, () -> this.service.update(renamed));
        assertEquals(Arrays.asList("kotlin", "scala"), titles(this.service.getAll()));
        assertEquals(kotlin.getId(), this.service.getByTitle("KOTLIN").get().getId());
    }

    // administration (U9)

    @Test
    void testRenameChangesTheTitleAndRefusesATakenOne() throws Exception {
        long java = this.tags.add("java");
        this.tags.add("jvm");

        assertTrue(this.service.rename(java, "  Java 8 "));
        assertEquals("Java 8", this.tags.find(java).get().getTitle());
        assertThrows(TitleTakenException.class, () -> this.service.rename(java, "JVM"));
        assertTrue(this.service.rename(java, "JAVA 8"), "its own title in another case is free");
        assertThrows(ValidationException.class, () -> this.service.rename(java, " "));
        assertThrows(ValidationException.class, () -> this.service.rename(java, new String(new char[101]).replace('\0', 'x')));
        assertFalse(this.service.rename(999, "other"));
    }

    @Test
    void testMergeLinksThePostsOnceAndDeletesTheMergedTag() throws Exception {
        long java = this.tags.add("java");
        long jvm = this.tags.add("JVM");
        this.tags.addPostTag(java, 1);
        this.tags.addPostTag(jvm, 1);
        this.tags.addPostTag(jvm, 2);

        assertTrue(this.service.merge(jvm, java));

        assertTrue(this.tags.isLinked(java, 1));
        assertTrue(this.tags.isLinked(java, 2));
        assertFalse(this.tags.isLinked(jvm, 1));
        assertFalse(this.tags.find(jvm).isPresent());
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testMergeOfUnknownOrEqualTags() throws Exception {
        long java = this.tags.add("java");

        assertFalse(this.service.merge(java, 999));
        assertFalse(this.service.merge(999, java));
        assertThrows(ValidationException.class, () -> this.service.merge(java, java));
        assertTrue(this.tags.find(java).isPresent());
    }

}
