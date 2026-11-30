package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import by.bsuir.blog.repository.exception.RepositoryException;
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
    void testGetByTitleFindsTagOrGivesEmpty() throws Exception {
        long id = this.tags.insert("java");

        assertEquals(id, this.service.getByTitle("java").get().getId());
        // MySQL compares titles without case
        assertEquals(id, this.service.getByTitle("Java").get().getId());
        assertFalse(this.service.getByTitle("cobol").isPresent());
    }

    // linking the tags of a post, which PostServiceImpl does inside its own transaction

    @Test
    void testLinkTagsLinksExistingTagsAndCreatesMissingOnes() throws Exception {
        long java = this.tags.insert("java");

        List<Tag> linked = TagServiceImpl.linkTags(this.tags, POST_ID, Arrays.asList("java", "jdbc"));

        assertEquals(Arrays.asList("java", "jdbc"), titles(linked));
        assertEquals(java, linked.get(0).getId());
        assertEquals(2, this.tags.rows().size());
        assertTrue(this.tags.isLinked(java, POST_ID));
        assertTrue(this.tags.isLinked(linked.get(1).getId(), POST_ID));
    }

    @Test
    void testValidTitlesSkipBlankTitlesAndATagIsLinkedOnce() throws Exception {
        List<String> titles = TagServiceImpl.validTitles(Arrays.asList("", "java", " ", "Java", " jdbc "));

        List<Tag> linked = TagServiceImpl.linkTags(this.tags, POST_ID, titles);

        assertEquals(Arrays.asList("java", "Java", "jdbc"), titles);
        assertEquals(Arrays.asList("java", "jdbc"), titles(linked));
        assertEquals(Arrays.asList("java", "jdbc"), titles(this.tags.getByPostId(POST_ID)));
    }

    @Test
    void testValidTitlesRejectATooLongTitleAndNoList() {
        String title = new String(new char[101]).replace('\0', 'x');

        assertThrows(ValidationException.class, () -> TagServiceImpl.validTitles(Arrays.asList("java", title)));
        assertThrows(ValidationException.class, () -> TagServiceImpl.validTitles(null));
    }

    @Test
    void testLinkTagsReportsAFailedLinkInsteadOfSkippingIt() {
        // review C4: the failure used to be swallowed, leaving the post with some tags missing
        TagRepository failing = Failing.on(TagRepository.class, this.tags, "addPostTag", 2);

        assertThrows(RepositoryException.class,
                () -> TagServiceImpl.linkTags(failing, POST_ID, Arrays.asList("java", "jdbc")));
    }

    @Test
    void testDeleteRemovesTheTagsLinksFirst() throws Exception {
        List<Tag> linked = TagServiceImpl.linkTags(this.tags, POST_ID, Arrays.asList("java", "jdbc"));
        long java = linked.get(0).getId();

        this.service.delete(java);

        assertFalse(this.tags.find(java).isPresent());
        assertFalse(this.tags.isLinked(java, POST_ID));
        assertTrue(this.tags.isLinked(linked.get(1).getId(), POST_ID));
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testDeleteRemovesUnusedTag() throws Exception {
        long kept = this.tags.insert("java");
        long deleted = this.tags.insert("cobol");

        this.service.delete(deleted);

        assertEquals(Arrays.asList("java"), titles(this.tags.rows()));
        assertTrue(this.tags.find(kept).isPresent());
    }

    @Test
    void testRejectsInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.getByTitle(""));
        assertThrows(ValidationException.class, () -> this.service.get(0));
        assertThrows(ValidationException.class, () -> this.service.delete(0));
        assertTrue(this.tags.rows().isEmpty());
    }

    // administration (U9)

    @Test
    void testRenameChangesTheTitleAndRefusesATakenOne() throws Exception {
        long java = this.tags.insert("java");
        this.tags.insert("jvm");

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
        long java = this.tags.insert("java");
        long jvm = this.tags.insert("JVM");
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
        long java = this.tags.insert("java");

        assertFalse(this.service.merge(java, 999));
        assertFalse(this.service.merge(999, java));
        assertThrows(ValidationException.class, () -> this.service.merge(java, java));
        assertTrue(this.tags.find(java).isPresent());
    }

}
