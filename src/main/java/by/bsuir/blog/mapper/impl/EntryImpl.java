package by.bsuir.blog.mapper.impl;

import java.util.LinkedList;
import java.util.List;

import by.bsuir.blog.mapper.Entry;

public class EntryImpl
    implements Entry {

    private String exp;
    private List<Object> obj;

    public EntryImpl(String exp) {
        this.exp = exp;
    }

    public EntryImpl(String exp, Object obj) {
        this(exp);
        this.obj = new LinkedList<>();
        this.obj.add(obj);
    }

    public EntryImpl(String exp, List<Object> obj) {
        this.exp = exp;
        this.obj = obj;
    }

    @Override
    public String exp() {
        return exp;
    }

    @Override
    public List<Object> objects() {
        return obj;
    }
    
}
