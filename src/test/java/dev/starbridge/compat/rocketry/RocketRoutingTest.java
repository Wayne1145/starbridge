package dev.starbridge.compat.rocketry;

import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RocketRoutingTest {
    @Test
    void everyStationKeepsItsOwnSitePerWorld() {
        var keys = new HashSet<Long>();
        // Original worlds have negative numbers; they must not run into the station's half of the key.
        for (int station : new int[] {1, 2, 3, 500})
            for (int world : new int[] {0, -1, -28, -29, -30, 7, Integer.MIN_VALUE, Integer.MAX_VALUE})
                assertTrue(keys.add(RocketRouting.key(station, world)), station + " at " + world);
    }
}
