package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.dto.Sidebar;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;

class SidebarContentTest {

    /** A post service that answers getSidebar with this, or throws if it is null */
    private static PostService answering(Sidebar sidebar) {
        return (PostService) Proxy.newProxyInstance(SidebarContentTest.class.getClassLoader(),
                new Class<?>[] { PostService.class }, (proxy, method, args) -> {
                    if (!"getSidebar".equals(method.getName())) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    if (sidebar == null) {
                        throw new PostServiceException("the database is down");
                    }
                    return sidebar;
                });
    }

    @Test
    void testThePageGetsTheSidebar() {
        Sidebar sidebar = new Sidebar(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        new SidebarContent(answering(sidebar)).addTo(request.proxy());

        assertSame(sidebar, request.attribute(SidebarContent.ATTRIBUTE));
        assertNull(request.session(), "the sidebar opened a session");
    }

    @Test
    void testAPageGoesOnWithoutASidebarThatCannotBeRead() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        new SidebarContent(answering(null)).addTo(request.proxy());

        assertNull(request.attribute(SidebarContent.ATTRIBUTE));
    }
}
