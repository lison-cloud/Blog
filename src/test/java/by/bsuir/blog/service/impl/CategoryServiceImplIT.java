package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.impl.CategoryRepositoryImpl;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryInUseException;
import by.bsuir.blog.service.exception.CategoryTitleTakenException;

/** {@link CategoryServiceImpl} on MySQL: the admin's category management. The seed's categories 1-3 have posts. */
class CategoryServiceImplIT {

    private IntegrationDatabase db;
    private CategoryService service;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.service = new CategoryServiceImpl(new CategoryRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                Clock.systemUTC());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    @Test
    void testCreateRenameAndDeleteACategoryWithTwoTitles() throws Exception {
        Category created = this.service.create("Travel", "Путешествия");
        assertEquals("travel", created.getSlug());
        assertEquals(4, this.service.getAll().size());

        assertThrows(CategoryTitleTakenException.class, () -> this.service.create("Trips", "ПУТЕШЕСТВИЯ"));
        assertThrows(CategoryTitleTakenException.class, () -> this.service.create("TRAVEL", "Поездки"));
        assertTrue(this.service.rename(created.getId(), "Travel", "Поездки"));
        assertTrue(this.service.rename(created.getId(), "Trips", "Поездки"));
        Category renamed = this.service.getBySlug("travel").get();
        assertEquals("Trips", renamed.getTitleEn());
        assertEquals("Поездки", renamed.getTitleRu());

        this.service.delete(created.getId());
        assertFalse(this.service.get(created.getId()).isPresent());
        assertEquals(3, this.service.getAll().size());
    }

    @Test
    void testATakenSlugIsNumbered() throws Exception {
        // "develop" is the seed's category Development; its titles differ, its slug is taken
        assertEquals("develop-2", this.service.create("Develop", "Развитие").getSlug());
    }

    @Test
    void testTheSeedHasTitlesInBothLanguages() throws Exception {
        Category develop = this.service.getBySlug("develop").get();

        assertEquals("Development", develop.getTitleEn());
        assertEquals("Разработка", develop.getTitleRu());
        assertEquals("Разработка", develop.titleIn("ru"));
        assertEquals("Development", develop.titleIn("en"));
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
