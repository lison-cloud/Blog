package by.bsuir.blog.repository;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Wraps a repository so that one of its methods fails, for tests of what a service leaves behind when
 * a statement fails half-way through its work.
 */
public final class Failing {

    private Failing() {
    }

    /**
     * {@code target}, except that the {@code call}-th call (counting from 1) of every method named
     * {@code method} throws the first checked exception that method declares, a
     * {@code RepositoryException} or one of its subclasses, without calling {@code target}
     */
    public static <T> T on(Class<T> type, T target, String method, int call) {
        AtomicInteger calls = new AtomicInteger();
        Object proxy = Proxy.newProxyInstance(Failing.class.getClassLoader(), new Class<?>[] { type },
                (p, m, args) -> {
                    if (m.getName().equals(method) && calls.incrementAndGet() == call) {
                        throw (Exception) m.getExceptionTypes()[0].getConstructor(String.class)
                                .newInstance("failure injected into " + method);
                    }
                    try {
                        return m.invoke(target, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        return type.cast(proxy);
    }

}
