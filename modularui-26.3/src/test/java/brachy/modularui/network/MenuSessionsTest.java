package brachy.modularui.network;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MenuSessionsTest {

    @Test
    void rejectsActualOldSessionAfterReconnectAndAcceptsCurrentSession() {
        var priorConnection = new MenuSessions<Object>();
        Object priorMenu = new Object();
        long priorId = MenuSessions.nextId();
        priorConnection.bind(priorId, priorMenu);
        assertSame(priorMenu, priorConnection.resolveUpdate(priorId, menu -> menu == priorMenu));
        priorConnection.clear();

        var newConnection = new MenuSessions<Object>();
        Object newMenu = new Object();
        long newId = MenuSessions.nextId();
        newConnection.bind(newId, newMenu);
        var checks = new AtomicInteger();
        assertTrue(newId > priorId && priorId > MenuSessions.NONE);
        assertNull(newConnection.resolveUpdate(priorId, menu -> checks.incrementAndGet() > 0));
        assertEquals(0, checks.get(), "stale session must not reach the menu dispatch predicate");
        assertFalse(newConnection.permitsCloseAll(priorId));
        assertSame(newMenu, newConnection.resolveUpdate(newId, menu -> menu == newMenu));
        assertTrue(newConnection.permitsCloseAll(newId));
    }

    @Test
    void onlyCurrentInteractiveMenuAcceptsUpdatesWhileStackIsRegistered() {
        var sessions = new MenuSessions<Object>();
        long parentId = MenuSessions.nextId();
        long childId = MenuSessions.nextId();
        Object parent = new Object();
        Object child = new Object();
        sessions.bind(parentId, parent);
        sessions.bind(childId, child);

        assertSame(parent, sessions.find(parentId), "suspended parent can still be resolved for reopen");
        assertNull(sessions.resolveUpdate(parentId, menu -> menu == child));
        assertNull(sessions.resolveUpdate(childId, menu -> false));
        assertSame(child, sessions.resolveUpdate(childId, menu -> menu == child));
        assertFalse(sessions.permitsCloseAll(parentId));
        assertTrue(sessions.permitsCloseAll(childId));

        sessions.remove(childId);
        assertEquals(MenuSessions.NONE, sessions.idOf(child));
        assertNull(sessions.resolveUpdate(childId, menu -> true));
        assertSame(parent, sessions.resolveUpdate(parentId, menu -> menu == parent));
        assertTrue(sessions.permitsCloseAll(childId), "the most recent open still identifies this stack");
        assertEquals(1, sessions.clear().size());
        assertFalse(sessions.permitsCloseAll(childId));
    }

    @Test
    void bindingRejectsReservedOrDuplicateIdsAndUsesMenuIdentity() {
        var sessions = new MenuSessions<String>();
        long firstId = MenuSessions.nextId();
        long secondId = MenuSessions.nextId();
        var first = new String("equal");
        var second = new String("equal");
        assertThrows(IllegalStateException.class, () -> sessions.bind(MenuSessions.NONE, first));
        sessions.bind(firstId, first);
        assertThrows(IllegalStateException.class, () -> sessions.bind(firstId, second));
        assertThrows(IllegalStateException.class, () -> sessions.bind(secondId, first));
        sessions.bind(secondId, second);
        assertEquals(firstId, sessions.idOf(first));
        assertEquals(secondId, sessions.idOf(second));
    }
}
