package dev.starbridge.client;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.WeakHashMap;

import static org.junit.jupiter.api.Assertions.*;

class RetrofitCarrierSweepTest {
    /** Like a 1.7.10 entity: equality and hash follow an id that is assigned after filing. */
    private static final class Legacy {
        int id;
        Legacy(int id) { this.id = id; }
        @Override public boolean equals(Object o) { return o instanceof Legacy other && other.id == id; }
        @Override public int hashCode() { return id; }
    }

    private static final class Host {
        boolean removed;
    }

    @Test
    void aRenumberedEntryCannotBeRemovedByKeyButIsPrunedAfterOneSweep() {
        var hosts = new WeakHashMap<Legacy, Host>();
        var rocket = new Legacy(1042);
        var host = new Host();
        hosts.put(rocket, host);
        rocket.id = 95;
        hosts.remove(rocket);
        assertEquals(1, hosts.size(), "the bug: the renumbered key is never found");

        Set<Object> pending = Collections.newSetFromMap(new IdentityHashMap<>());
        host.removed = true;
        assertEquals(0, RetrofitCarrierSweep.prune(hosts, h -> h.removed, pending), "Retrofit gets one sweep first");
        assertEquals(1, hosts.size());
        assertEquals(1, RetrofitCarrierSweep.prune(hosts, h -> h.removed, pending));
        assertTrue(hosts.isEmpty());
        assertTrue(pending.isEmpty());
    }

    @Test
    void liveEntriesAreRefiledUnderTheirCurrentHash() {
        var hosts = new WeakHashMap<Legacy, Host>();
        var alive = new Legacy(7);
        var gone = new Legacy(8);
        var goneHost = new Host();
        hosts.put(alive, new Host());
        hosts.put(gone, goneHost);
        alive.id = 300;
        goneHost.removed = true;
        Set<Object> pending = Collections.newSetFromMap(new IdentityHashMap<>());
        pending.add(goneHost);
        assertEquals(1, RetrofitCarrierSweep.prune(hosts, h -> h.removed, pending));
        assertNotNull(hosts.remove(alive), "after the rebuild Retrofit's own removal works again");
        assertTrue(hosts.isEmpty());
    }

    @Test
    void nothingChangesWhileNoHostIsRemoved() {
        var hosts = new WeakHashMap<Legacy, Host>();
        hosts.put(new Legacy(1), new Host());
        Set<Object> pending = Collections.newSetFromMap(new IdentityHashMap<>());
        assertEquals(0, RetrofitCarrierSweep.prune(hosts, h -> h.removed, pending));
        assertEquals(1, hosts.size());
        assertTrue(pending.isEmpty());
    }
}
