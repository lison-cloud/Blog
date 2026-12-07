package by.bsuir.blog.view;

import by.bsuir.blog.dto.Post;

/**
 * The language a post is written in, as the views mark it (S9): a post in English on a Russian page,
 * or the other way round, has its title and text marked with {@code lang}, so that screen readers
 * read it with the right voice and browsers hyphenate it by the right rules.
 */
public final class PostLanguage {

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
}
