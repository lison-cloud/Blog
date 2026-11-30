package by.bsuir.blog.service.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import by.bsuir.blog.service.exception.ValidationException;

class ValidationUtilTest {

    @Test
    void testIsPresentedRejectsNull() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isPresented(null));
    }

    @Test
    void testIsPresentedAcceptsAnyObject() {
        assertDoesNotThrow(() -> ValidationUtil.isPresented("text"));
        assertDoesNotThrow(() -> ValidationUtil.isPresented(""));
        assertDoesNotThrow(() -> ValidationUtil.isPresented(0L));
    }

    @Test
    void testIsZeroOrLessRejectsZeroAndNegative() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isZeroOrLess(0));
        assertThrows(ValidationException.class, () -> ValidationUtil.isZeroOrLess(-1));
        assertThrows(ValidationException.class, () -> ValidationUtil.isZeroOrLess(Long.MIN_VALUE));
    }

    @Test
    void testIsZeroOrLessAcceptsPositive() {
        assertDoesNotThrow(() -> ValidationUtil.isZeroOrLess(1));
        assertDoesNotThrow(() -> ValidationUtil.isZeroOrLess(Long.MAX_VALUE));
    }

    @Test
    void testIsZeroLengthRejectsNullAndEmpty() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isZeroLength(null));
        assertThrows(ValidationException.class, () -> ValidationUtil.isZeroLength(""));
    }

    @Test
    void testIsZeroLengthAcceptsNonEmpty() {
        assertDoesNotThrow(() -> ValidationUtil.isZeroLength("a"));
    }

    @Test
    void testIsValidEmailRejectsNullAndEmpty() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail(null));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail(""));
    }

    @Test
    void testIsValidEmailAcceptsAddress() {
        assertDoesNotThrow(() -> ValidationUtil.isValidEmail("reader@example.com"));
    }

    @Test
    void testIsValidPasswordRejectsNullAndEmpty() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidPassword(null));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidPassword(""));
    }

    @Test
    void testIsValidPasswordAcceptsPassword() {
        assertDoesNotThrow(() -> ValidationUtil.isValidPassword("s3cret-Passw0rd"));
    }

    @Test
    void testIsValidLoginRejectsNullAndEmpty() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin(null));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin(""));
    }

    @Test
    void testIsValidLoginAcceptsLogin() {
        assertDoesNotThrow(() -> ValidationUtil.isValidLogin("reader42"));
    }

    private static String repeat(String s, int times) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < times; i++) {
            b.append(s);
        }
        return b.toString();
    }

    @Test
    void testIsValidEmailRejectsTextWithoutAt() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail("reader"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail("@example.com"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail("reader@"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail("re ader@example.com"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail("a@b@example.com"));
    }

    @Test
    void testIsValidEmailAcceptsUpToFiftyCharacters() {
        String fifty = repeat("a", 38) + "@example.com";
        assertDoesNotThrow(() -> ValidationUtil.isValidEmail(fifty));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidEmail("a" + fifty));
    }

    @Test
    void testIsValidLoginAcceptsUpToFiftyCharacters() {
        assertDoesNotThrow(() -> ValidationUtil.isValidLogin(repeat("a", 50)));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin(repeat("a", 51)));
    }

    @Test
    void testIsValidLoginCountsCharactersNotUtf16Units() {
        // MySQL's VARCHAR(50) holds 50 emoji, though each is two Java chars
        assertDoesNotThrow(() -> ValidationUtil.isValidLogin(repeat("\uD83D\uDE00", 50)));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin(repeat("\uD83D\uDE00", 51)));
    }

    @Test
    void testIsValidLoginAcceptsCyrillicSpacesInsideAndHtml() {
        assertDoesNotThrow(() -> ValidationUtil.isValidLogin("Пользователь"));
        assertDoesNotThrow(() -> ValidationUtil.isValidLogin("John Smith"));
        assertDoesNotThrow(() -> ValidationUtil.isValidLogin("<b>bold</b>"));
    }

    @Test
    void testIsValidLoginRejectsWhitespaceAtEitherEnd() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin(" admin"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin("admin "));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin("\tadmin"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin("\u00A0admin"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin(" "));
    }

    @Test
    void testIsValidLoginRejectsControlCharacters() {
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin("ad\nmin"));
        assertThrows(ValidationException.class, () -> ValidationUtil.isValidLogin("ad\u0000min"));
    }

    private static void assertRejected(String message, Executable check) {
        assertEquals(message, assertThrows(ValidationException.class, check).getMessage());
    }

    @Test
    void testMessagesSayWhatIsWrong() {
        assertRejected("null reference", () -> ValidationUtil.isPresented(null));
        assertRejected("less or equal zero", () -> ValidationUtil.isZeroOrLess(0));
        assertRejected("null reference", () -> ValidationUtil.isZeroLength(null));
        assertRejected("zero length", () -> ValidationUtil.isZeroLength(""));
        assertRejected("zero length", () -> ValidationUtil.isValidPassword(""));
        assertRejected("not an email address", () -> ValidationUtil.isValidEmail("reader"));
        assertRejected("email longer than 50", () -> ValidationUtil.isValidEmail(repeat("a", 39) + "@example.com"));
        assertRejected("login longer than 50", () -> ValidationUtil.isValidLogin(repeat("a", 51)));
        assertRejected("login starts or ends with whitespace", () -> ValidationUtil.isValidLogin(" admin"));
        assertRejected("login contains a control character", () -> ValidationUtil.isValidLogin("ad\nmin"));
    }

    @Test
    void testPostTitleMustNotBeBlankAndAtMost75Characters() {
        assertDoesNotThrow(() -> ValidationUtil.isValidPostTitle("Пулы соединений"));
        assertDoesNotThrow(() -> ValidationUtil.isValidPostTitle(repeat("щ", 75)));
        assertRejected("null reference", () -> ValidationUtil.isValidPostTitle(null));
        assertRejected("blank", () -> ValidationUtil.isValidPostTitle(""));
        assertRejected("blank", () -> ValidationUtil.isValidPostTitle(" \t\u00a0"));
        assertRejected("post title longer than 75", () -> ValidationUtil.isValidPostTitle(repeat("щ", 76)));
    }
}
