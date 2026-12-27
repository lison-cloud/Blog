package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class JsonStringsTest {

    @Test
    void testTheMetadataServersAnswer() {
        String answer = "{\"access_token\":\"ya29.c.b0AXv0zTPx-Example_token.123\",\"expires_in\":3599,"
                + "\"token_type\":\"Bearer\"}";
        assertEquals(Optional.of("ya29.c.b0AXv0zTPx-Example_token.123"), JsonStrings.member(answer, "access_token"));
        assertEquals(Optional.of("Bearer"), JsonStrings.member(answer, "token_type"));
    }

    @Test
    void testWhitespaceAndOrder() {
        String answer = " {\n  \"token_type\" : \"Bearer\" ,\r\n\t\"expires_in\" : 3599 ,\n  \"access_token\" : \"abc\"\n}\n";
        assertEquals(Optional.of("abc"), JsonStrings.member(answer, "access_token"));
    }

    @Test
    void testAMissingMember() {
        assertEquals(Optional.empty(), JsonStrings.member("{\"expires_in\":3599}", "access_token"));
        assertEquals(Optional.empty(), JsonStrings.member("{}", "access_token"));
    }

    @Test
    void testAMemberThatIsNoString() {
        assertEquals(Optional.empty(), JsonStrings.member("{\"access_token\":null}", "access_token"));
        assertEquals(Optional.empty(), JsonStrings.member("{\"access_token\":{\"a\":\"b\"}}", "access_token"));
    }

    @Test
    void testTheNameInsideAnotherValueIsNotTheMember() {
        String json = "{\"note\":\"\\\"access_token\\\":\\\"fake\\\"\",\"nested\":{\"access_token\":\"inner\","
                + "\"list\":[\"]\",{\"x\":\"}\"}]},\"numbers\":[1,-2.5e3,true,false,null],"
                + "\"access_token\":\"real\"}";
        assertEquals(Optional.of("real"), JsonStrings.member(json, "access_token"));
    }

    @Test
    void testEscapesAreDecoded() {
        String json = "{\"access_token\":\"a\\\"b\\\\c\\/d\\n\\u0041\\u00e9\"}";
        assertEquals(Optional.of("a\"b\\c/d\nAé"), JsonStrings.member(json, "access_token"));
    }

    @Test
    void testWhatIsNotAnObjectIsRefused() {
        for (String wrong : new String[] { "", "[]", "\"access_token\"", "{\"access_token\" \"x\"}",
                "{\"access_token\":\"unterminated}", "{\"a\":1 \"access_token\":\"x\"}", "{\"a\":\"\\x\"}",
                "{\"access_token\":\"\\u12\"}", "{\"a\":,\"access_token\":\"x\"}", "<html>Forbidden</html>" }) {
            assertThrows(IllegalArgumentException.class, () -> JsonStrings.member(wrong, "access_token"), wrong);
        }
    }

    @Test
    void testTheMessageNeverHoldsTheText() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> JsonStrings.member("{\"access_token\":\"ya29.secret", "access_token"));
        assertFalse(e.getMessage().contains("ya29"), e.getMessage());
    }

}
