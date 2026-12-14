package by.bsuir.blog.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.NoSuchColumnException;

class TableBuilderTest {

    private static Table tag() {
        return TableBuilder.of("tag", Tag::new)
                .id("t_id", Tag::getId, Tag::setId, Long.class)
                .column("t_title", Tag::getTitle, Tag::setTitle, String.class)
                .build();
    }

    @Test
    void testATableHasItsNameIdAndColumnsInTheOrderAdded() {
        Table table = tag();

        assertEquals("tag", table.name());
        assertEquals("t_id", table.id());
        assertEquals(Arrays.asList("t_id", "t_title"), new ArrayList<>(table.columns()));
        assertThrows(UnsupportedOperationException.class, () -> table.columns().remove("t_id"));
    }

    @Test
    void testAFieldReadsAndWritesThroughTheGivenAccessors() {
        Table table = tag();
        Tag tag = table.<Tag> constructor().newInstance();
        Field<Object, Object> title = table.get("t_title");

        title.set(tag, "java");

        assertEquals("java", tag.getTitle());
        assertEquals("java", title.get(tag));
        assertEquals(String.class, title.fClass());
        assertFalse(title.isNull());
        assertNull(table.get("t_nothing"));
    }

    @Test
    void testANullableColumnSaysSo() {
        Table table = TableBuilder.of("tag", Tag::new)
                .nullable("t_title", Tag::getTitle, Tag::setTitle, String.class)
                .build();

        assertTrue(table.get("t_title").isNull());
    }

    @Test
    void testGetColumnGivesTheNameOfAKnownColumnOnly() {
        Table table = tag();

        assertEquals("t_title", table.getColumn("t_title"));
        assertThrows(NoSuchColumnException.class, () -> table.getColumn("t_titel"));
        assertThrows(IllegalArgumentException.class, () -> table.getColumn(""));
        assertThrows(NullPointerException.class, () -> table.getColumn(null));
    }

    @Test
    void testAColumnOrTheIdCannotBeAddedTwice() {
        TableBuilder<Tag> builder = TableBuilder.of("tag", Tag::new).id("t_id", Tag::getId, Tag::setId, Long.class);

        assertThrows(IllegalStateException.class, () -> builder.id("t_other", Tag::getId, Tag::setId, Long.class));
        assertThrows(IllegalArgumentException.class,
                () -> builder.column("t_id", Tag::getId, Tag::setId, Long.class));
        assertThrows(IllegalArgumentException.class, () -> builder.column("", Tag::getTitle, Tag::setTitle, String.class));
    }

    @Test
    void testAProjectionHasNoIdAndCanTakeTheColumnsOfTheTableOfItsSuperclass() {
        Table post = TableBuilder.of("post", PostEntity::new)
                .id("p_id", PostEntity::getId, PostEntity::setId, Long.class)
                .column("p_title", PostEntity::getTitle, PostEntity::setTitle, String.class)
                .build();
        Table rows = TableBuilder.of("post list row", PostRow::new)
                .columnsOf(post)
                .column("u_login", PostRow::getUserLogin, PostRow::setUserLogin, String.class)
                .build();
        PostRow row = rows.<PostRow> constructor().newInstance();

        rows.get("p_id").set(row, 7L);
        rows.get("p_title").set(row, "Pools");
        rows.get("u_login").set(row, "anna");

        assertNull(rows.id());
        assertEquals(Arrays.asList("p_id", "p_title", "u_login"), new ArrayList<>(rows.columns()));
        assertEquals(7, row.getId());
        assertEquals("Pools", row.getTitle());
        assertEquals("anna", row.getUserLogin());
    }

    @Test
    void testTheBuiltTableDoesNotChangeWithTheBuilder() {
        TableBuilder<Tag> builder = TableBuilder.of("tag", Tag::new).id("t_id", Tag::getId, Tag::setId, Long.class);
        Table table = builder.build();

        builder.column("t_title", Tag::getTitle, Tag::setTitle, String.class);

        assertEquals(Arrays.asList("t_id"), new ArrayList<>(table.columns()));
    }
}
