package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.ValidationException;

class CategoryServiceImplTest {

    private final FakeCategoryRepository categories = new FakeCategoryRepository();

    private final CategoryService service = new CategoryServiceImpl(this.categories);

    private static Category category(String title, String slug) {
        Category category = new Category();
        category.setTitle(title);
        category.setSlug(slug);
        return category;
    }

    @Test
    void testSaveStoresCategoryAndGetAllListsIt() throws Exception {
        this.service.save(category("Java", "java"));
        this.service.save(category("Life", "life"));

        assertEquals(Arrays.asList("java", "life"),
                this.service.getAll().stream().map(Category::getSlug).collect(Collectors.toList()));
    }

    @Test
    void testGetByIdFindsCategoryOrGivesEmpty() throws Exception {
        Category java = this.categories.insert(category("Java", "java"));

        assertEquals("Java", this.service.get(java.getId()).get().getTitle());
        assertFalse(this.service.get(java.getId() + 1).isPresent());
    }

    @Test
    void testGetBySlugFindsCategoryOrGivesEmpty() throws Exception {
        Category java = this.categories.insert(category("Java", "java"));

        assertEquals(java.getId(), this.service.getBySlug("java").get().getId());
        // MySQL compares slugs without case
        assertEquals(java.getId(), this.service.getBySlug("Java").get().getId());
        assertFalse(this.service.getBySlug("cobol").isPresent());
    }

    @Test
    void testUpdateChangesCategory() throws Exception {
        Category java = this.categories.insert(category("Jva", "java"));
        Category renamed = category("Java", "java");
        renamed.setId(java.getId());

        this.service.update(renamed);

        assertEquals("Java", this.service.get(java.getId()).get().getTitle());
    }

    @Test
    void testDeleteRemovesUnusedCategory() throws Exception {
        Category kept = this.categories.insert(category("Java", "java"));
        Category deleted = this.categories.insert(category("Cobol", "cobol"));

        this.service.delete(deleted.getId());

        assertFalse(this.service.get(deleted.getId()).isPresent());
        assertTrue(this.service.get(kept.getId()).isPresent());
    }

    @Test
    void testRejectsInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.save(null));
        assertThrows(ValidationException.class, () -> this.service.update(null));
        assertThrows(ValidationException.class, () -> this.service.get(0));
        assertThrows(ValidationException.class, () -> this.service.getBySlug(""));
        assertThrows(ValidationException.class, () -> this.service.getBySlug(null));
        assertThrows(ValidationException.class, () -> this.service.delete(-1));
        assertTrue(this.categories.rows().isEmpty());
    }

    @Test
    void testTakenSlugIsAValidationError() throws Exception {
        this.service.save(category("Java", "java"));
        Category life = category("Life", "life");
        this.service.save(life);
        Category renamed = category("Life", "JAVA");
        renamed.setId(life.getId());

        assertThrows(ValidationException.class, () -> this.service.save(category("Java again", "java")));
        assertThrows(ValidationException.class, () -> this.service.update(renamed));
        assertEquals(Arrays.asList("java", "life"),
                this.service.getAll().stream().map(Category::getSlug).collect(Collectors.toList()));
    }

    @Test
    void testGetAllIsCachedUntilACategoryChanges() throws Exception {
        this.categories.insert(category("Java", "java"));

        assertEquals(1, this.service.getAll().size());
        assertEquals(1, this.service.getAll().size());
        assertEquals(1, this.categories.getAllQueries, "the second call comes from the cache");

        this.service.save(category("Life", "life"));
        assertEquals(2, this.service.getAll().size());
        assertEquals(2, this.categories.getAllQueries);

        Category life = this.service.getBySlug("life").get();
        life.setTitle("Living");
        this.service.update(life);
        assertEquals("Living", this.service.getAll().get(1).getTitle());

        this.service.delete(life.getId());
        assertEquals(1, this.service.getAll().size());
        assertEquals(4, this.categories.getAllQueries);
    }

    @Test
    void testGetAllListsInIdOrderAndCannotBeChanged() throws Exception {
        Category second = category("B", "b");
        second.setId(5);
        this.categories.insert(second);
        Category first = category("A", "a");
        first.setId(2);
        this.categories.insert(first);

        List<Category> all = this.service.getAll();

        assertEquals(Arrays.asList("a", "b"), all.stream().map(Category::getSlug).collect(Collectors.toList()));
        assertThrows(UnsupportedOperationException.class, () -> all.add(category("C", "c")));
    }

}
