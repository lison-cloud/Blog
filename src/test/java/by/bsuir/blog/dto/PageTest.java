package by.bsuir.blog.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

class PageTest {

    @Test
    void testCountRoundsUpAndIsOneForAnEmptyList() {
        assertEquals(1, Page.count(0));
        assertEquals(1, Page.count(1));
        assertEquals(1, Page.count(Page.SIZE));
        assertEquals(2, Page.count(Page.SIZE + 1));
        assertEquals(3, Page.count(3 * Page.SIZE));
        assertEquals(4, Page.count(3 * Page.SIZE + 1));
    }

    @Test
    void testExistsFromOneToTheLastPage() {
        assertTrue(Page.exists(1, 0));
        assertFalse(Page.exists(2, 0));
        assertFalse(Page.exists(0, 25));
        assertFalse(Page.exists(-1, 25));
        assertTrue(Page.exists(3, 25));
        assertFalse(Page.exists(4, 25));
        assertFalse(Page.exists(Integer.MAX_VALUE, 25));
    }

    @Test
    void testOffsetSkipsThePagesBefore() {
        assertEquals(0, Page.offset(1));
        assertEquals(Page.SIZE, Page.offset(2));
        assertEquals(9L * Page.SIZE, Page.offset(10));
        // no int overflow for a huge page number
        assertEquals((long) (Integer.MAX_VALUE - 1) * Page.SIZE, Page.offset(Integer.MAX_VALUE));
    }

    @Test
    void testNewerAndOlderLinks() {
        Page<String> first = new Page<>(Arrays.asList("a"), 1, 25);
        Page<String> middle = new Page<>(Arrays.asList("a"), 2, 25);
        Page<String> last = new Page<>(Arrays.asList("a"), 3, 25);
        Page<String> only = new Page<>(Collections.<String>emptyList(), 1, 0);

        assertFalse(first.isNewer());
        assertTrue(first.isOlder());
        assertTrue(middle.isNewer());
        assertTrue(middle.isOlder());
        assertTrue(last.isNewer());
        assertFalse(last.isOlder());
        assertFalse(only.isNewer());
        assertFalse(only.isOlder());
        assertEquals(3, last.getCount());
        assertEquals(25, last.getTotal());
        assertEquals(1, only.getCount());
    }
}
