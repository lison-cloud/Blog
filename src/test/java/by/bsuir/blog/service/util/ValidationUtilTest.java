package by.bsuir.blog.service.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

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
}
