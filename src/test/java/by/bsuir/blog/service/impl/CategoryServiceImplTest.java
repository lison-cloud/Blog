package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryInUseException;
import by.bsuir.blog.service.exception.CategoryTitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

class CategoryServiceImplTest {

    private final FakeCategoryRepository categories = new FakeCategoryRepository();

    private final MovingClock clock = new MovingClock(Instant.parse("2026-12-14T10:00:00Z"));

    private final CategoryService service = new CategoryServiceImpl(this.categories, this.clock);

    /** A category whose Russian title is the English one with " (ru)" after it */
    private static Category category(String title, String slug) {
        Category category = new Category();
        category.setTitleEn(title);
        category.setTitleRu(title + " (ru)");
        category.setSlug(slug);
        return category;
    }

    @Test
    void testGetByIdFindsCategoryOrGivesEmpty() throws Exception {
        Category java = this.categories.insert(category("Java", "java"));

        assertEquals("Java", this.service.get(java.getId()).get().getTitleEn());
        assertEquals("Java (ru)", this.service.get(java.getId()).get().getTitleRu());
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
    void testDeleteRemovesUnusedCategory() throws Exception {
        Category kept = this.categories.insert(category("Java", "java"));
        Category deleted = this.categories.insert(category("Cobol", "cobol"));

        this.service.delete(deleted.getId());

        assertFalse(this.service.get(deleted.getId()).isPresent());
        assertTrue(this.service.get(kept.getId()).isPresent());
    }

    @Test
    void testRejectsInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.get(0));
        assertThrows(ValidationException.class, () -> this.service.getBySlug(""));
        assertThrows(ValidationException.class, () -> this.service.getBySlug(null));
        assertThrows(ValidationException.class, () -> this.service.delete(-1));
        assertTrue(this.categories.rows().isEmpty());
    }

    @Test
    void testGetAllIsCachedUntilACategoryChanges() throws Exception {
        this.categories.insert(category("Java", "java"));

        assertEquals(1, this.service.getAll().size());
        assertEquals(1, this.service.getAll().size());
        assertEquals(1, this.categories.getAllQueries, "the second call comes from the cache");

        Category life = this.service.create("Life", "Жизнь");
        assertEquals(2, this.service.getAll().size());
        assertEquals(2, this.categories.getAllQueries);

        this.service.rename(life.getId(), "Living", "Жизнь");
        assertEquals("Living", this.service.getAll().get(1).getTitleEn());

        this.service.delete(life.getId());
        assertEquals(1, this.service.getAll().size());
        assertEquals(4, this.categories.getAllQueries);
    }

    @Test
    void testGetAllIsServedFromTheCacheForSixtySeconds() throws Exception {
        this.categories.insert(category("Java", "java"));
        assertEquals(1, this.service.getAll().size());

        // another instance, or someone by hand, adds a category: this service does not know
        this.categories.insert(category("Life", "life"));
        this.clock.advance(CategoryServiceImpl.CACHE_TTL.minusMillis(1));
        assertEquals(1, this.service.getAll().size(), "still the cached list just before the limit");
        assertEquals(1, this.categories.getAllQueries);

        this.clock.advance(Duration.ofMillis(1));
        assertEquals(2, this.service.getAll().size(), "loaded again at the limit");
        assertEquals(2, this.categories.getAllQueries);

        this.clock.advance(Duration.ofSeconds(59));
        this.service.getAll();
        assertEquals(2, this.categories.getAllQueries, "the new list counts from its own load");
    }

    @Test
    void testTheLimitIsSixtySeconds() {
        assertEquals(Duration.ofSeconds(60), CategoryServiceImpl.CACHE_TTL);
    }

    @Test
    void testALocalChangeInvalidatesTheCacheAtOnce() throws Exception {
        this.categories.insert(category("Java", "java"));
        this.service.getAll();

        this.service.create("Life", "Жизнь");

        assertEquals(2, this.service.getAll().size(), "without waiting for the limit");
        assertEquals(2, this.categories.getAllQueries);
    }

    @Test
    void testAListLoadedDuringAChangeIsNotUsedAfterIt() throws Exception {
        this.categories.insert(category("Java", "java"));
        // the change is written after the rows were read, before the loaded list is stored
        this.categories.whileLoading = () -> {
            try {
                this.service.create("Life", "Жизнь");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        };

        assertEquals(1, this.service.getAll().size(), "the load that raced the change");
        assertEquals(2, this.service.getAll().size(), "the next call does not use it, within the limit");
        assertEquals(2, this.categories.getAllQueries);
        assertEquals(2, this.service.getAll().size());
        assertEquals(2, this.categories.getAllQueries, "the list loaded after the change is cached");
    }

    @Test
    void testAClockSetBackMakesTheCachedListStale() throws Exception {
        this.categories.insert(category("Java", "java"));
        this.service.getAll();

        this.clock.advance(Duration.ofHours(-1));
        this.service.getAll();

        assertEquals(2, this.categories.getAllQueries);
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

    // administration (U9)

    @Test
    void testCreateMakesTheSlugFromTheEnglishTitleAndNumbersItWhileTaken() throws Exception {
        this.categories.insert(category("Old news", "news"));

        Category created = this.service.create("  News  ", "  Новости  ");
        Category again = this.service.create("News!", "Новости!");
        Category cyrillic = this.service.create("Новое", "Новое");
        Category symbols = this.service.create("!!!", "???");

        assertEquals("News", created.getTitleEn());
        assertEquals("Новости", created.getTitleRu());
        assertEquals("news-2", created.getSlug());
        assertEquals("news-3", again.getSlug());
        assertEquals("novoe", cyrillic.getSlug());
        assertEquals("category", symbols.getSlug());
        assertTrue(this.service.getBySlug("news-2").isPresent());
    }

    @Test
    void testCreateRefusesATakenTitleInEitherLanguageOrAnInvalidOne() throws Exception {
        this.service.create("Java", "Джава");

        CategoryTitleTakenException english = assertThrows(CategoryTitleTakenException.class,
                () -> this.service.create("JAVA", "Ява"));
        assertEquals("JAVA", english.getTitle());
        CategoryTitleTakenException russian = assertThrows(CategoryTitleTakenException.class,
                () -> this.service.create("Jawa", "джава"));
        assertEquals("джава", russian.getTitle());
        assertThrows(ValidationException.class, () -> this.service.create("  ", "Пусто"));
        assertThrows(ValidationException.class, () -> this.service.create("Empty", " "));
        assertThrows(ValidationException.class, () -> this.service.create(null, "Ничего"));
        assertThrows(ValidationException.class, () -> this.service.create("Nothing", null));
        String tooLong = new String(new char[76]).replace('\0', 'x');
        assertThrows(ValidationException.class, () -> this.service.create(tooLong, "Длинное"));
        assertThrows(ValidationException.class, () -> this.service.create("Long", tooLong));
        assertEquals(1, this.categories.rows().size());
    }

    @Test
    void testTheSameTitleInBothLanguagesIsAllowed() throws Exception {
        Category design = this.service.create("Design", "Design");

        assertEquals("Design", design.getTitleRu());
    }

    @Test
    void testRenameChangesEitherTitleKeepsTheSlugAndRefusesATakenTitle() throws Exception {
        Category java = this.service.create("Java", "Джава");
        this.service.create("Life", "Жизнь");

        assertTrue(this.service.rename(java.getId(), "Java and the JVM", "Джава"));
        assertEquals("Java and the JVM", this.service.get(java.getId()).get().getTitleEn());
        assertEquals("Джава", this.service.get(java.getId()).get().getTitleRu());
        assertTrue(this.service.rename(java.getId(), "Java and the JVM", "Java и JVM"));
        assertEquals("Java и JVM", this.service.get(java.getId()).get().getTitleRu());
        assertEquals("java", this.service.get(java.getId()).get().getSlug());
        assertEquals("Java и JVM", this.service.getAll().get(0).getTitleRu(), "the cache sees the new title");

        assertThrows(CategoryTitleTakenException.class, () -> this.service.rename(java.getId(), "life", "Джава"));
        assertThrows(CategoryTitleTakenException.class, () -> this.service.rename(java.getId(), "Java", "ЖИЗНЬ"));
        assertTrue(this.service.rename(java.getId(), "JAVA and the jvm", "java И jvm"),
                "its own titles in another case are free");
        assertFalse(this.service.rename(999, "Other", "Другое"));
    }

    @Test
    void testDeletingACategoryThatPostsUseIsRefused() throws Exception {
        FakePostRepository posts = new FakePostRepository(new FakeUserRepository(), this.categories,
                new FakeTagRepository(), new FakePostCommentRepository());
        Category java = this.service.create("Java", "Джава");
        Category empty = this.service.create("Empty", "Пустая");
        PostEntity post = new PostEntity();
        post.setCategoryId(java.getId());
        posts.insert(post);

        assertThrows(CategoryInUseException.class, () -> this.service.delete(java.getId()));
        this.service.delete(empty.getId());

        assertTrue(this.service.get(java.getId()).isPresent());
        assertFalse(this.service.get(empty.getId()).isPresent());
        assertEquals(1, this.service.getAll().size());
    }

}
