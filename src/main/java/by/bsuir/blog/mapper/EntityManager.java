package by.bsuir.blog.mapper;

import java.util.List;
import java.util.Set;

import by.bsuir.blog.mapper.exception.MapperException;


public interface EntityManager {

    CriteriaBuilder criteriaBuilder();

    Query createQuery(CriteriaInsert q) throws MapperException;

    Query createQuery(CriteriaUpdate q) throws MapperException;

    Query createQuery(CriteriaDelete q) throws MapperException;

    <T> TypedQuery<T> createQuery(CriteriaSelect<T> q) throws MapperException;

    Query createQuery(String s, Object obj) throws MapperException;

    Query createQuery(String s, List<Object> obj) throws MapperException;

    <T> TypedQuery<T> createQuery(String s, Object obj, Table table) throws MapperException;

    <T> TypedQuery<T> createQuery(String s, List<Object> obj, Table table) throws MapperException;

    long add(Table table, Object obj) throws MapperException;

    /**
     * Writes every column of {@code obj} except the id to the row with the id of {@code obj}. Use it
     * when {@code obj} was loaded from the database first (load, modify, save), or when every field
     * of it is set: a field left unset overwrites the column.
     */
    void update(Table table, Object obj) throws MapperException;

    /**
     * Writes only the given columns of {@code obj} to the row with the id of {@code obj}; the other
     * columns keep their values. The id cannot be one of them.
     */
    void update(Table table, Object obj, Set<String> columns) throws MapperException;

    <T> T find(Table table, Object id) throws MapperException;

    void remove(Table table, Object id) throws MapperException;

}
