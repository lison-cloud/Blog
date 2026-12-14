package by.bsuir.blog.mapper;

import java.util.Set;

public interface CriteriaUpdate
        extends AbstractQuery {

    /** Sets every column of the table except the id to the value it has in {@code object} */
    CriteriaUpdate set(Object object);

    /**
     * Sets only the given columns to the values they have in {@code object} and leaves every other
     * column of the row as it is. The SET clause lists them in the table's column order. The id, a
     * column the table does not have, or an empty set makes the query invalid.
     */
    CriteriaUpdate set(Object object, Set<String> columns);

    CriteriaUpdate where(Predicate expression);

}
