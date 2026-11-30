package by.bsuir.blog.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * What an action requires: who may run it ({@link Access}) and the HTTP methods it accepts. Pages
 * that only show something are {@link #get GET}; everything that changes state is {@link #post POST},
 * so that a link or an image on another site cannot trigger it and every change carries a CSRF token;
 * a form that is shown by GET and sent by POST to the same action is {@link #getAndPost}.
 */
public final class AccessRule {

    public static final String GET = "GET";
    public static final String POST = "POST";
    /** Answered like GET by browsers' and tools' HEAD requests */
    private static final String HEAD = "HEAD";

    private final Access access;
    private final Set<String> methods;

    private AccessRule(Access access, String... methods) {
        this.access = Objects.requireNonNull(access, "access");
        this.methods = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(methods)));
    }

    /** An action that only shows something */
    public static AccessRule get(Access access) {
        return new AccessRule(access, GET);
    }

    /** An action that changes state */
    public static AccessRule post(Access access) {
        return new AccessRule(access, POST);
    }

    /** An action that shows a form on GET and handles it on POST; only the POST may change state */
    public static AccessRule getAndPost(Access access) {
        return new AccessRule(access, GET, POST);
    }

    public Access getAccess() {
        return this.access;
    }

    public Set<String> getMethods() {
        return this.methods;
    }

    /** True if the action accepts this HTTP method; HEAD counts as GET */
    public boolean allowsMethod(String method) {
        return this.methods.contains(HEAD.equals(method) ? GET : method);
    }

    /** The value of the {@code Allow} header of a 405 response */
    public String allowHeader() {
        StringBuilder allow = new StringBuilder();
        for (String method : this.methods) {
            if (allow.length() > 0) {
                allow.append(", ");
            }
            allow.append(method);
            if (GET.equals(method)) {
                allow.append(", ").append(HEAD);
            }
        }
        return allow.toString();
    }

    @Override
    public String toString() {
        return this.access + " " + this.methods;
    }

}
