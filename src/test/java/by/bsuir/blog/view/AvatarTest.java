package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class AvatarTest {

    @Test
    void testInitialsAreTheFirstLetterAndTheStartOfALaterPart() {
        assertEquals("A", Avatar.initials("admin"));
        assertEquals("A", Avatar.initials("Andrey2008"));
        assertEquals("JD", Avatar.initials("john_doe"));
        assertEquals("JD", Avatar.initials("john.doe"));
        assertEquals("JD", Avatar.initials("johnDoe"));
        assertEquals("JD", Avatar.initials("John Doe Smith"));
        assertEquals("JD", Avatar.initials("_john-doe_"));
    }

    @Test
    void testInitialsOfCyrillicDigitsAndSymbols() {
        assertEquals("М", Avatar.initials("мегуми"));
        assertEquals("МФ", Avatar.initials("мегуми_фушигуро"));
        assertEquals("2", Avatar.initials("2008"));
        assertEquals("_", Avatar.initials("___"));
        assertEquals("", Avatar.initials(""));
        assertEquals("", Avatar.initials(null));
    }

    /** Markup in a login is not lost but escaped by the view (c:out) */
    @Test
    void testInitialsKeepWhatTheViewMustEscape() {
        assertEquals("<", Avatar.initials("<<<"));
        assertEquals("S", Avatar.initials("<script>"));
    }

    @Test
    void testTheColourDependsOnTheLoginWithoutCase() {
        for (String login : new String[] { "admin", "writer", "Andrey2008", "мегуми" }) {
            int colour = Avatar.colour(login);
            assertTrue(colour >= 0 && colour < Avatar.COLOURS, login);
            assertEquals(colour, Avatar.colour(login.toUpperCase()));
        }
        assertEquals(Math.floorMod("andrey2008".hashCode(), Avatar.COLOURS), Avatar.colour("Andrey2008"));
    }

    @Test
    void testLoginsSpreadOverTheColours() {
        Set<Integer> colours = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            colours.add(Avatar.colour("user" + i));
        }
        assertEquals(Avatar.COLOURS, colours.size());
    }

    /**
     * Every colour has its class in main.css, a background with white text of at least 4.5:1 (the
     * contrast is computed here with the WCAG 2.x formula from the custom property's value)
     */
    @Test
    void testEveryColourHasAClassWithWhiteTextAtLeast45To1() throws Exception {
        String css = new String(Files.readAllBytes(Paths.get("src/main/webapp/css/main.css")), StandardCharsets.UTF_8);
        for (int i = 0; i < Avatar.COLOURS; i++) {
            java.util.regex.Matcher value = java.util.regex.Pattern
                    .compile("--avatar-" + i + ":\\s*#([0-9a-fA-F]{6});").matcher(css);
            assertTrue(value.find(), "--avatar-" + i);
            assertTrue(i == 0 || css.contains(".avatar-" + i + " { background-color: var(--avatar-" + i + "); }"),
                    ".avatar-" + i);
            double contrast = 1.05 / (luminance(value.group(1)) + 0.05);
            assertTrue(contrast >= 4.5, "--avatar-" + i + ": " + contrast);
        }
    }

    private static double luminance(String hex) {
        double[] rgb = new double[3];
        for (int c = 0; c < 3; c++) {
            double v = Integer.parseInt(hex.substring(2 * c, 2 * c + 2), 16) / 255.0;
            rgb[c] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2];
    }
}
