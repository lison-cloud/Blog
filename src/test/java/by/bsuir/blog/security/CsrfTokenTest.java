package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Account;

class CsrfTokenTest {

    private static final Path VIEWS = Paths.get("src", "main", "webapp", "WEB-INF");

    /** A form element up to its end, if its method is post (its action holds a c:url tag, so ">" too) */
    private static final Pattern POST_FORM = Pattern.compile("<form\\b(?:(?!</form>).)*?method=\"post\".*?</form>",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    @Test
    void testTokenIsMadeOnceAndKeptPerSession() {
        FakeHttpSession session = new FakeHttpSession();

        String token = CsrfToken.of(session.proxy());

        assertEquals(token, CsrfToken.of(session.proxy()));
        assertEquals(token, session.attribute(CsrfToken.ATTRIBUTE));
        // 32 bytes, base64url without padding
        assertTrue(token.matches("[A-Za-z0-9_-]{43}"), token);
        assertNotEquals(token, CsrfToken.of(new FakeHttpSession().proxy()));
    }

    @Test
    void testRightTokenMatches() {
        FakeHttpSession session = new FakeHttpSession();
        String token = CsrfToken.of(session.proxy());

        assertTrue(CsrfToken.matches(
                FakeHttpServletRequest.post().session(session).param(CsrfToken.PARAMETER, token).proxy()));
    }

    @Test
    void testMissingOrWrongTokenDoesNotMatch() {
        FakeHttpSession session = new FakeHttpSession();
        String token = CsrfToken.of(session.proxy());
        String lastCharChanged = token.substring(0, token.length() - 1) + (token.endsWith("A") ? "B" : "A");

        assertFalse(CsrfToken.matches(FakeHttpServletRequest.post().session(session).proxy()));
        assertFalse(CsrfToken.matches(
                FakeHttpServletRequest.post().session(session).param(CsrfToken.PARAMETER, "").proxy()));
        assertFalse(CsrfToken.matches(
                FakeHttpServletRequest.post().session(session).param(CsrfToken.PARAMETER, lastCharChanged).proxy()));
        assertFalse(CsrfToken.matches(
                FakeHttpServletRequest.post().session(session).param(CsrfToken.PARAMETER, token + "x").proxy()));
        // another session's token
        assertFalse(CsrfToken.matches(FakeHttpServletRequest.post().session(session)
                .param(CsrfToken.PARAMETER, CsrfToken.of(new FakeHttpSession().proxy())).proxy()));
        // no session, or a session without a token
        assertFalse(CsrfToken.matches(FakeHttpServletRequest.post().param(CsrfToken.PARAMETER, token).proxy()));
        assertFalse(CsrfToken.matches(
                FakeHttpServletRequest.post().session(new FakeHttpSession()).param(CsrfToken.PARAMETER, "").proxy()));
    }

    @Test
    void testConstantTimeComparison() {
        assertTrue(CsrfToken.equalInConstantTime("abc", "abc"));
        assertFalse(CsrfToken.equalInConstantTime("abc", "abd"));
        assertFalse(CsrfToken.equalInConstantTime("abc", "xbc"));
        assertFalse(CsrfToken.equalInConstantTime("abc", "abcd"));
        assertFalse(CsrfToken.equalInConstantTime("abc", ""));
    }

    @Test
    void testLogInRotatesTheToken() {
        FakeHttpSession session = new FakeHttpSession();
        String before = CsrfToken.of(session.proxy());
        Account user = new Account(2, "writer", "writer", "stamp");

        SessionUser.logIn(FakeHttpServletRequest.post().session(session).proxy(), user);

        assertNotEquals(before, CsrfToken.of(session.proxy()));
    }

    @Test
    void testEveryPostFormInTheViewsCarriesTheToken() throws IOException {
        List<Path> views;
        try (Stream<Path> paths = Files.walk(VIEWS)) {
            views = paths.filter(Files::isRegularFile).filter(p -> p.toString().matches(".*\\.(jsp|jspf|tag)"))
                    .collect(Collectors.toList());
        }
        int forms = 0;
        for (Path view : views) {
            Matcher form = POST_FORM.matcher(new String(Files.readAllBytes(view), StandardCharsets.UTF_8));
            while (form.find()) {
                forms++;
                assertTrue(form.group().contains("/WEB-INF/fragment/csrfField.jspf"), view + ": " + form.group());
            }
        }
        assertTrue(forms >= 5, "found only " + forms + " POST forms");
    }


    @Test
    void testTheTokenOfARequestCreatesItsSessionWhenItHasNone() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        String token = CsrfToken.of(request.proxy());

        assertEquals(token, CsrfToken.of(request.session().proxy()));
        assertEquals(token, CsrfToken.of(request.proxy()), "the same session, the same token");
    }

}
