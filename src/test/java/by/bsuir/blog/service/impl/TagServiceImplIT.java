package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.repository.Failing;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.impl.TagRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.TagServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/** {@link TagServiceImpl} on the real repository and MySQL */
class TagServiceImplIT {

    private static final String COUNT_TAGS = "SELECT COUNT(*) FROM blog.tag";
    private static final String COUNT_LINKS = "SELECT COUNT(*) FROM blog.post_tag";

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

    private TagService service(TagRepository tags) {
        return new TagServiceImpl(tags, new TransactionsImpl(this.db.entityManagerFactory().transactionManager()));
    }

    @Test
    void testAddPostTagReusesTagsCaseInsensitivelyAndCreatesTheOthers() throws Exception {
        long tags = this.db.count(COUNT_TAGS);

        service(this.tags).addPostTag(2, Arrays.asList("java", "Kotlin", "JAVA"));

        assertEquals(tags + 1, this.db.count(COUNT_TAGS));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_tag JOIN blog.tag ON pt_t_id = t_id"
                + " WHERE pt_p_id = 2 AND t_title = 'Java'"));
        assertEquals(4, this.db.count("SELECT COUNT(*) FROM blog.post_tag WHERE pt_p_id = 2"));
    }

    @Test
    void testAddPostTagThatFailsHalfWayCreatesNoTagAndNoLink() throws Exception {
        long tags = this.db.count(COUNT_TAGS);
        long links = this.db.count(COUNT_LINKS);
        TagService failing = service(Failing.on(TagRepository.class, this.tags, "addPostTag", 2));

        assertThrows(TagServiceException.class, () -> failing.addPostTag(2, Arrays.asList("Kotlin", "Scala")));

        assertEquals(tags, this.db.count(COUNT_TAGS));
        assertEquals(links, this.db.count(COUNT_LINKS));
    }

    @Test
    void testDeleteOfALinkedTagRemovesItsLinksFirst() throws Exception {
        long java = this.tags.getByTitle("Java").get().getId();

        service(this.tags).delete(java);

        assertFalse(this.tags.find(java).isPresent());
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_tag WHERE pt_t_id = ?", java));
    }

    @Test
    void testCreatingATakenTitleIsAValidationError() throws Exception {
        long tags = this.db.count(COUNT_TAGS);

        assertThrows(ValidationException.class, () -> service(this.tags).save("java"));

        assertEquals(tags, this.db.count(COUNT_TAGS));
    }

}
