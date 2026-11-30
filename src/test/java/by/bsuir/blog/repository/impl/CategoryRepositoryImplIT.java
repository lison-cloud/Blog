package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;

/** {@link CategoryRepositoryImpl} on MySQL: seeded with develop (1), admin (2) and design (3) */
class CategoryRepositoryImplIT {

    private IntegrationDatabase db;
    private CategoryRepository categories;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.categories = new CategoryRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private static Category category(String title, String slug) {
        Category category = new Category();
        category.setTitle(title);
        category.setSlug(slug);
        return category;
    }

    @Test
    void testGetBySlugFindsCategoryOrGivesEmpty() throws Exception {
        Category develop = this.categories.getBySlug("develop").get();

        assertEquals(1, develop.getId());
        assertEquals("Development", develop.getTitle());
        assertFalse(this.categories.getBySlug("cooking").isPresent());
    }

    @Test
    void testAddUpdateAndRemoveACategory() throws Exception {
        long id = this.categories.add(category("Cooking", "cooking"));
        assertEquals("Cooking", this.categories.getBySlug("cooking").get().getTitle());

        Category renamed = category("Food", "food");
        renamed.setId(id);
        this.categories.update(renamed);
        assertEquals("Food", this.categories.find(id).get().getTitle());
        assertFalse(this.categories.getBySlug("cooking").isPresent());

        this.categories.removeById(id);
        assertFalse(this.categories.find(id).isPresent());
        assertEquals(3, this.categories.getAll().size());
    }

    @Test
    void testRemoveOfCategoryWithPostsIsRefusedByTheForeignKey() {
        assertThrows(RepositoryException.class, () -> this.categories.removeById(1));
    }

    @Test
    void testTakenSlugIsADuplicateKeyWhateverItsCase() throws Exception {
        assertThrows(DuplicateKeyException.class, () -> this.categories.add(category("Dev", "develop")));
        assertThrows(DuplicateKeyException.class, () -> this.categories.add(category("Dev", "Develop")));
        Category admin = this.categories.getBySlug("admin").get();
        admin.setSlug("design");
        assertThrows(DuplicateKeyException.class, () -> this.categories.update(admin));
        assertEquals(3, this.categories.getAll().size());
    }

}
