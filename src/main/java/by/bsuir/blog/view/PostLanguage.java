package by.bsuir.blog.view;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;

import jakarta.servlet.http.HttpServletRequest;

import by.bsuir.blog.dto.Post;
import by.bsuir.blog.routing.Routes;

/**
 * The language a post is written in, as the views mark it and filter by it (S9): a post in English
 * on a Russian page, or the other way round, has its title and text marked with {@code lang}, so
 * that screen readers read it with the right voice and browsers hyphenate it by the right rules; and
 * the reading lists offer "All · English · Русский", links to the same list in every language or in
 * one.
 */
public final class PostLanguage {

    /** The request parameter of the language filter ({@code Action.LANGUAGE_FILTER}) */
    static final String LANGUAGE_PARAM = "lang";
    /** The request parameter of the page number ({@code Action.PAGE_PARAM}) */
    static final String PAGE_PARAM = "page";

    private PostLanguage() {
    }

    /**
     * The attribute to put in the start tag of a post's title or text: {@code  lang="ru"} (with a space
     * before it) when the post's language is a post language other than the page's, else the empty
     * string, since the page's {@code <html lang>} already says it. Only {@code Post.LANGUAGES} are
     * ever written, so the result needs no escaping. Views call it as {@code blog:langAttribute}.
     */
    public static String langAttribute(String postLanguage, String pageLanguage) {
        if (!Post.isLanguage(postLanguage) || postLanguage.equals(pageLanguage)) {
            return "";
        }
        return " lang=\"" + postLanguage + "\"";
    }

    /**
     * The address of the list this request shows, limited to the posts in {@code language} ({@code en}
     * or {@code ru}), or in every language for anything else (the empty string of "All"). The other
     * parameters of the list are kept (a search's text), and its page number is left out: the
     * filtered list has pages of its own, and starts at the first. A reading page's list has its
     * readable address ({@code /blog/category/develop?lang=ru}); any other list keeps the
     * controller's, with every other parameter of the request in its order. Relative to the server,
     * not HTML-escaped: print it with {@code c:out}. Views call it as {@code blog:languageFilterUrl}.
     */
    public static String filterUrl(HttpServletRequest request, String language) {
        String chosen = Post.isLanguage(language) ? language : null;
        Optional<String> readable = Routes.readable(name -> PAGE_PARAM.equals(name) ? null
                : LANGUAGE_PARAM.equals(name) ? chosen : request.getParameter(name));
        if (readable.isPresent()) {
            return request.getContextPath() + readable.get();
        }
        StringJoiner query = new StringJoiner("&");
        for (Map.Entry<String, String[]> parameter : request.getParameterMap().entrySet()) {
            if (PAGE_PARAM.equals(parameter.getKey()) || LANGUAGE_PARAM.equals(parameter.getKey())) {
                continue;
            }
            for (String value : parameter.getValue()) {
                query.add(encode(parameter.getKey()) + "=" + encode(value));
            }
        }
        if (chosen != null) {
            query.add(LANGUAGE_PARAM + "=" + chosen);
        }
        String path = request.getContextPath() + Routes.CONTROLLER;
        return query.length() == 0 ? path : path + "?" + query;
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
