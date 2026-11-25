package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.impl.CategoryRepositoryImpl;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryInUseException;
import by.bsuir.blog.service.exception.TitleTakenException;

/** {@link CategoryServiceImpl} on MySQL: the admin's category management. The seed's categories 1-3 have posts. */
class CategoryServiceImplIT {

    private IntegrationDatabase db;
    private CategoryService service;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.service = new CategoryServiceImpl(new CategoryRepositoryImpl(this.db.entityManager(), this.db.metadata()));
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    @Test
    void testCreateRenameAndDeleteACyrillicCategory() throws Exception {
        Category created = this.service.create("Путешествия");
        assertEquals("puteshestviya", created.getSlug());
        assertEquals(4, this.service.getAll().size());

        assertThrows(TitleTakenException.class, () -> this.service.create("ПУТЕШЕСТВИЯ"));
        assertTrue(this.service.rename(created.getId(), "Поездки"));
        Category renamed = this.service.getBySlug("puteshestviya").get();
        assertEquals("Поездки", renamed.getTitle());

        this.service.delete(created.getId());
        assertFalse(this.service.get(created.getId()).isPresent());
        assertEquals(3, this.service.getAll().size());
    }

    @Test
    void testATakenSlugIsNumbered() throws Exception {
        // "develop" is the seed's category Development; its title differs, its slug is taken
        assertEquals("develop-2", this.service.create("Develop").getSlug());
    }

    @Test
    void testDeletingACategoryThatPostsUseIsRefusedAndKeepsIt() throws Exception {
        CategoryInUseException refused = assertThrows(CategoryInUseException.class, () -> this.service.delete(1));

        assertTrue(refused.getMessage().contains("used by posts"));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.category WHERE c_id = 1"));
        // the pool kept working after the refused statement
        assertEquals(3, this.service.getAll().size());
    }

}
