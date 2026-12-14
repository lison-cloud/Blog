package by.bsuir.blog.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class SidebarTest {

    private static MonthCount month(int year, int month, long posts) {
        MonthCount count = new MonthCount();
        count.setYear(year);
        count.setMonth(month);
        count.setPosts(posts);
        return count;
    }

    private static Sidebar sidebar(MonthCount... months) {
        return new Sidebar(new ArrayList<>(), new ArrayList<>(), Arrays.asList(months));
    }

    @Test
    void testTheMonthsAreGroupedByYearNewestFirstWithTheirTotals() {
        Sidebar sidebar = sidebar(month(2026, 11, 2), month(2026, 3, 1), month(2022, 1, 1), month(2021, 12, 1),
                month(2021, 1, 4));

        List<ArchiveYear> years = sidebar.getYears();
        assertEquals(Arrays.asList(2026, 2022, 2021), years.stream().map(ArchiveYear::getYear).collect(Collectors.toList()));
        assertEquals(Arrays.asList(3L, 1L, 5L), years.stream().map(ArchiveYear::getPosts).collect(Collectors.toList()));
        assertEquals(Arrays.asList(11, 3), years.get(0).getMonths().stream().map(MonthCount::getMonth)
                .collect(Collectors.toList()));
        assertEquals(Arrays.asList(12, 1), years.get(2).getMonths().stream().map(MonthCount::getMonth)
                .collect(Collectors.toList()));
        // the months themselves are kept as they came
        assertEquals(5, sidebar.getMonths().size());
    }

    @Test
    void testAYearsMonthsStayTogetherAndNoMonthIsLost() {
        Sidebar sidebar = sidebar(month(2021, 12, 1), month(2022, 1, 1), month(2021, 6, 2));

        assertEquals(2, sidebar.getYears().size());
        assertEquals(Arrays.asList(12, 6), sidebar.getYears().get(0).getMonths().stream().map(MonthCount::getMonth)
                .collect(Collectors.toList()));
        assertEquals(4, sidebar.getYears().stream().mapToLong(ArchiveYear::getPosts).sum());
    }

    @Test
    void testABlogWithoutPostsHasNoYears() {
        assertTrue(sidebar().getYears().isEmpty());
    }
}
