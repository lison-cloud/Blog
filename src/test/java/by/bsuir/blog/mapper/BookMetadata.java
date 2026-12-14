package by.bsuir.blog.mapper;

import by.bsuir.blog.metadata.TableBuilder;

/**
 * The {@link Table} of the test-only table {@code book}, built as the application's tables are. The
 * builder keeps the columns in the order they are added, so the generated SQL text can be compared
 * exactly.
 */
public final class BookMetadata {

    private BookMetadata() {
    }

    /** Columns b_id (the id), b_title and b_pages (which may be NULL) */
    public static Table book() {
        return TableBuilder.of("book", Book::new)
                .id("b_id", Book::getId, Book::setId, Long.class)
                .column("b_title", Book::getTitle, Book::setTitle, String.class)
                .nullable("b_pages", Book::getPages, Book::setPages, Integer.class)
                .build();
    }
}
