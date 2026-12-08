package brachy.modularui.network;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

/** Sessions for one player on one side of a live connection, confined to its game thread. */
final class MenuSessions<M> {

    static final long NONE = 0;

    // Unique across player reconnects and menus in this process, with a random starting point for a new process.
    private static final AtomicLong SEQUENCE = new AtomicLong(new SecureRandom().nextLong(1L << 62));

    private final Map<Long, M> byId = new HashMap<>();
    private final Map<M, Long> byMenu = new IdentityHashMap<>();
    private long latest;

    static long nextId() {
        return SEQUENCE.updateAndGet(Math::incrementExact);
    }

    void bind(long id, M menu) {
        if (id <= NONE || byId.containsKey(id) || byMenu.containsKey(menu)) {
            throw new IllegalStateException("Invalid or duplicate menu session " + id);
        }
        byId.put(id, menu);
        byMenu.put(menu, id);
        latest = id;
    }

    M find(long id) {
        return byId.get(id);
    }

    long idOf(M menu) {
        return byMenu.getOrDefault(menu, NONE);
    }

    /** Resolve an update only if this session's menu is active and allowed to interact. */
    M resolveUpdate(long id, Predicate<M> activeAndAllowed) {
        M menu = find(id);
        return menu != null && activeAndAllowed.test(menu) ? menu : null;
    }

    long latest() {
        return latest;
    }

    boolean permitsCloseAll(long id) {
        return id != NONE && id == latest && !byId.isEmpty();
    }

    void remove(long id) {
        M menu = byId.remove(id);
        if (menu != null) byMenu.remove(menu);
    }

    List<M> clear() {
        List<M> previouslyBound = List.copyOf(byId.values());
        byId.clear();
        byMenu.clear();
        latest = NONE;
        return previouslyBound;
    }
}
