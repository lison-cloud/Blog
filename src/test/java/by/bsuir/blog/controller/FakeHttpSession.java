package by.bsuir.blog.controller;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.http.HttpSession;

/**
 * An {@link HttpSession} in memory: attributes, an id that {@link FakeHttpServletRequest} can change,
 * and invalidation. Any other method throws {@code UnsupportedOperationException}.
 */
public final class FakeHttpSession {

    private final Map<String, Object> attributes = new HashMap<>();
    private int idCounter = 1;
    private String id = "session-1";
    private boolean invalidated;

    private final HttpSession proxy = (HttpSession) Proxy.newProxyInstance(FakeHttpSession.class.getClassLoader(),
            new Class<?>[] { HttpSession.class }, (proxy, method, args) -> {
                switch (method.getName()) {
                case "getAttribute":
                    this.checkValid();
                    return this.attributes.get(args[0]);
                case "setAttribute":
                    this.checkValid();
                    this.attributes.put((String) args[0], args[1]);
                    return null;
                case "removeAttribute":
                    this.checkValid();
                    this.attributes.remove(args[0]);
                    return null;
                case "getId":
                    return this.id;
                case "invalidate":
                    this.checkValid();
                    this.invalidated = true;
                    this.attributes.clear();
                    return null;
                case "toString":
                    return "FakeHttpSession " + this.id;
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    throw new UnsupportedOperationException(method.getName());
                }
            });

    private void checkValid() {
        if (this.invalidated) {
            throw new IllegalStateException("session invalidated");
        }
    }

    public HttpSession proxy() {
        return this.proxy;
    }

    /** Gives the session a new id, as HttpServletRequest.changeSessionId does */
    String changeId() {
        this.id = "session-" + (++this.idCounter);
        return this.id;
    }

    public String id() {
        return this.id;
    }

    public Object attribute(String name) {
        return this.attributes.get(name);
    }

    /** The names of the attributes the session holds */
    public Set<String> attributeNames() {
        return new HashSet<>(this.attributes.keySet());
    }

    public FakeHttpSession with(String name, Object value) {
        this.attributes.put(name, value);
        return this;
    }

    public boolean isInvalidated() {
        return this.invalidated;
    }

}
