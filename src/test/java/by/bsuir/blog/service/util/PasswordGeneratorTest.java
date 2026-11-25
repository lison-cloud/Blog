package by.bsuir.blog.service.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PasswordGeneratorTest {

    /** A SecureRandom whose bytes are 0, 1, 2, ... and which counts how many it gave */
    private static final class CountingRandom
            extends SecureRandom {

        private static final long serialVersionUID = 1L;

        int bytes;
        private byte next;

        @Override
        public void nextBytes(byte[] out) {
            for (int i = 0; i < out.length; i++) {
                out[i] = this.next++;
                this.bytes++;
            }
        }
    }

    @Test
    void testPasswordsHaveTheLengthAndOnlyCharactersOfTheAlphabet() {
        PasswordGenerator generator = new PasswordGenerator(new SecureRandom());
        for (int i = 0; i < 1000; i++) {
            String password = generator.generate();
            assertEquals(PasswordGenerator.LENGTH, password.length());
            for (char c : password.toCharArray()) {
                assertTrue(PasswordGenerator.ALPHABET.indexOf(c) >= 0, password);
            }
        }
    }

    @Test
    void testTheAlphabetLeavesOutCharactersThatLookAlikeAndHasNoDuplicates() {
        for (char c : "0Oo1lI".toCharArray()) {
            assertFalse(PasswordGenerator.ALPHABET.indexOf(c) >= 0, "" + c);
        }
        Set<Character> distinct = new HashSet<>();
        for (char c : PasswordGenerator.ALPHABET.toCharArray()) {
            assertTrue(distinct.add(c), "" + c);
        }
        assertEquals(56, distinct.size());
        // 16 characters of 56: over 90 bits
        assertTrue(PasswordGenerator.LENGTH * Math.log(PasswordGenerator.ALPHABET.length()) / Math.log(2) > 90);
    }

    @Test
    void testEveryCharacterComesFromTheGivenRandomSource() {
        CountingRandom random = new CountingRandom();

        String first = new PasswordGenerator(random).generate();

        // one int (four bytes) per character, at least: nothing else decides them
        assertTrue(random.bytes >= 4 * PasswordGenerator.LENGTH, "" + random.bytes);
        CountingRandom again = new CountingRandom();
        assertEquals(first, new PasswordGenerator(again).generate(), "the same random values give the same password");
    }

    @Test
    void testPasswordsDifferAndUseTheWholeAlphabet() {
        PasswordGenerator generator = new PasswordGenerator(new SecureRandom());
        Set<String> passwords = new HashSet<>();
        Set<Character> used = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String password = generator.generate();
            assertTrue(passwords.add(password), "repeated: " + password);
            for (char c : password.toCharArray()) {
                used.add(c);
            }
        }
        assertEquals(PasswordGenerator.ALPHABET.length(), used.size());
        assertNotEquals(generator.generate(), generator.generate());
    }

}
