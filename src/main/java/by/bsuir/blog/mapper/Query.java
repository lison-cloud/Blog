package by.bsuir.blog.mapper;

public interface Query {

    long generatedKey();

    /**
     * The number of rows an INSERT, UPDATE or DELETE matched (Connector/J counts the rows found, not
     * only the rows whose values changed); 0 for a SELECT
     */
    int updatedRows();
}
