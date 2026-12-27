package by.bsuir.blog.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.view.Notice;

class SessionAttributesTest {

    private static Map<String, Object> roundTrip(String name, Object value) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put(name, value);
        Map<String, Object> decoded = SessionAttributes.decode(SessionAttributes.encode(attributes));
        assertEquals(Collections.singleton(name), decoded.keySet());
        return decoded;
    }

    @Test
    void testTheAccountSurvivesItsEncoding() {
        SessionUser user = new SessionUser(7, "Андрей, & co=1%", "writer", "0f1e2d3c4b5a6978");

        assertEquals(user, roundTrip(SessionUser.ATTRIBUTE, user).get(SessionUser.ATTRIBUTE));
    }

    @Test
    void testEveryStringAttributeSurvivesItsEncoding() {
        for (String name : Arrays.asList(CsrfToken.ATTRIBUTE, SessionUser.LANGUAGE_ATTRIBUTE,
                AccessControl.TARGET_ATTRIBUTE)) {
            for (String value : Arrays.asList("", "ru", "a&b=c,d%e+f g", "Привет, мир",
                    "http://localhost:8080/blog/search?q=a%26b&page=2")) {
                assertEquals(value, roundTrip(name, value).get(name), name);
            }
        }
    }

    @Test
    void testANoticeSurvivesItsEncodingWithItsKindAndArguments() {
        Notice success = (Notice) roundTrip(Notice.ATTRIBUTE, Notice.success("blog.saved", "Пост, & \"x\"", ""))
                .get(Notice.ATTRIBUTE);
        Notice failure = (Notice) roundTrip(Notice.ATTRIBUTE, Notice.failure("blog.category.inuse"))
                .get(Notice.ATTRIBUTE);

        assertEquals(false, success.isFailure());
        assertEquals("blog.saved", success.getKey());
        assertEquals(Arrays.asList("Пост, & \"x\"", ""), success.getArgs());
        assertEquals(true, failure.isFailure());
        assertEquals("blog.category.inuse", failure.getKey());
        assertEquals(Collections.emptyList(), failure.getArgs());
    }

    @Test
    void testSeveralAttributesAreWrittenInTheOrderOfTheirNames() {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put(SessionUser.LANGUAGE_ATTRIBUTE, "ru");
        attributes.put(SessionUser.ATTRIBUTE, new SessionUser(2, "writer", "writer", "ab12"));

        String data = SessionAttributes.encode(attributes);

        assertEquals("account=2%2Cwriter%2Cwriter%2Cab12&lang=ru", data);
        assertEquals(attributes, SessionAttributes.decode(data));
    }

    @Test
    void testNoAttributesAreAnEmptyString() {
        assertEquals("", SessionAttributes.encode(Collections.emptyMap()));
        assertTrue(SessionAttributes.decode("").isEmpty());
    }

    @Test
    void testAnAttributeWithoutACodecIsRefusedNamingIt() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> SessionAttributes.check("cart", "3 books"));

        assertTrue(refused.getMessage().contains("\"cart\""), refused.getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> SessionAttributes.encode(Collections.singletonMap("cart", "3 books")));
    }

    @Test
    void testAValueOfAnotherClassIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> SessionAttributes.check(SessionUser.ATTRIBUTE, "admin"));
        assertThrows(IllegalArgumentException.class, () -> SessionAttributes.check(CsrfToken.ATTRIBUTE, 42));
        assertThrows(IllegalArgumentException.class, () -> SessionAttributes.check(Notice.ATTRIBUTE, null));
        SessionAttributes.check(SessionUser.LANGUAGE_ATTRIBUTE, "en");
    }

    @Test
    void testAStoredNameWithoutACodecIsSkipped() {
        // written by a newer version during a deployment
        Map<String, Object> decoded = SessionAttributes.decode("cart=3&lang=ru");

        assertEquals(Collections.singletonMap(SessionUser.LANGUAGE_ATTRIBUTE, "ru"), decoded);
    }

    @Test
    void testTheRetiredLatestPageOfAStoredSessionIsDroppedAndNeverWrittenAgain() {
        // a session written before LocaleFilter stopped remembering the latest page
        String before = "account=2%2Cwriter%2Cwriter%2Cab12&lang=ru"
                + "&latest=http%253A%252F%252Flocalhost%253A8080%252Fblog%252Ftag%252FC%252B%252B%253Fpage%253D2";

        Map<String, Object> decoded = SessionAttributes.decode(before);

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put(SessionUser.ATTRIBUTE, new SessionUser(2, "writer", "writer", "ab12"));
        expected.put(SessionUser.LANGUAGE_ATTRIBUTE, "ru");
        assertEquals(expected, decoded);
        assertEquals("account=2%2Cwriter%2Cwriter%2Cab12&lang=ru", SessionAttributes.encode(decoded));
        assertThrows(IllegalArgumentException.class, () -> SessionAttributes.check("latest", "/tags"),
                "nothing may store it again");
    }

    @Test
    void testMalformedDataIsRefused() {
        for (String data : Arrays.asList("lang", "=ru", "lang=ru&", "account=1%2Cwriter%2Cwriter",
                "account=x%2Cwriter%2Cwriter%2Cab", "notice=maybe%2Cblog.saved", "notice=success",
                "lang=ru&lang=en", "lang=%GG", "lang=a%2Cb")) {
            assertThrows(IllegalArgumentException.class, () -> SessionAttributes.decode(data), data);
        }
    }
}
