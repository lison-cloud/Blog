package by.bsuir.blog.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CategoryTest {

    @Test
    void testTitleInGivesTheRussianTitleForRussianAndTheEnglishOneOtherwise() {
        Category category = new Category();
        category.setTitleEn("Development");
        category.setTitleRu("Разработка");

        assertEquals("Разработка", category.titleIn("ru"));
        assertEquals("Development", category.titleIn("en"));
        assertEquals("Development", category.titleIn(null));
        assertEquals("Development", category.titleIn("de"));
    }

}
