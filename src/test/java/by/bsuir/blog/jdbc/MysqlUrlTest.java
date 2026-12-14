package by.bsuir.blog.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MysqlUrlTest {

    private static final String GOOD = "jdbc:mysql://localhost:3306/blog?connectionTimeZone=UTC"
            + "&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8&connectTimeout=5000";

    @Test
    void testTheDevelopmentUrlFollowsEveryRule() {
        assertEquals(List.of(), MysqlUrl.problems(GOOD, "BLOG_DB_URL"));
    }

    @Test
    void testNamesAndValuesAreComparedWithoutCase() {
        assertEquals(List.of(), MysqlUrl.problems("jdbc:mysql://h/blog?CONNECTIONTIMEZONE=utc"
                + "&forceconnectiontimezonetosession=TRUE&characterEncoding=utf-8", "BLOG_DB_URL"));
    }

    @Test
    void testEveryMissingParameterIsNamed() {
        assertEquals(List.of("BLOG_DB_URL must set connectionTimeZone=UTC",
                "BLOG_DB_URL must set forceConnectionTimeZoneToSession=true",
                "BLOG_DB_URL must set characterEncoding=UTF-8"),
                MysqlUrl.problems("jdbc:mysql://localhost:3306/blog", "BLOG_DB_URL"));
    }

    @Test
    void testAWrongValueIsRefused() {
        assertEquals(List.of("X must set connectionTimeZone=UTC", "X must set characterEncoding=UTF-8"),
                MysqlUrl.problems("jdbc:mysql://h/blog?connectionTimeZone=Europe/Minsk"
                        + "&forceConnectionTimeZoneToSession=true&characterEncoding=utf8", "X"));
    }

    @Test
    void testAParameterGivenTwiceIsRefusedEvenWhenTheLastIsRight() {
        List<String> problems = MysqlUrl.problems(GOOD.replace("?", "?connectionTimeZone=SERVER&"), "X");

        assertEquals(List.of("X names the parameter connectionTimeZone twice"), problems);
    }

    @Test
    void testAnotherDriverAndAMissingDatabaseAreRefused() {
        assertEquals(List.of("X must start with jdbc:mysql://"), MysqlUrl.problems("jdbc:mariadb://h/blog", "X"));
        assertTrue(MysqlUrl.problems("jdbc:mysql://h:3306?connectionTimeZone=UTC", "X")
                .contains("X names no database (jdbc:mysql://host:port/blog?...)"));
    }

    @Test
    void testAMalformedEncodingIsAProblemNotAnException() {
        assertEquals(List.of("X has a parameter that is not correctly percent-encoded"),
                MysqlUrl.problems(GOOD + "&password=%zz", "X"));
        assertEquals(Map.of(), MysqlUrl.parameters(GOOD + "&password=%zz"));
    }

    @Test
    void testNoProblemShowsAValue() {
        String url = "jdbc:mysql://h/blog?password=s3cret&password=s3cret&user=me";

        for (String problem : MysqlUrl.problems(url, "X")) {
            assertFalse(problem.contains("s3cret"), problem);
        }
        assertEquals("jdbc:mysql://h/blog", MysqlUrl.withoutParameters(url));
    }

    @Test
    void testParametersAreDecodedWithNamesInLowerCase() {
        Map<String, String> parameters = MysqlUrl.parameters("jdbc:mysql://h/blog?sslMode=VERIFY_IDENTITY&a%20b=c%2Fd");

        assertEquals("VERIFY_IDENTITY", parameters.get("sslmode"));
        assertEquals("c/d", parameters.get("a b"));
    }

}
