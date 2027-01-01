package dev.starbridge.compat.rocketry;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void rocketsAtOneSiteDoNotStandOnEachOther() {
        var site = new BlockPos(40, 64, -40);
        var spots = RocketRouting.spots(site);
        assertEquals(site, spots.get(0));
        assertEquals(25, spots.size());
        for (var spot : spots) for (var other : spots) assertEquals(spot.equals(other), RocketRouting.blocks(other.above(900), spot));
        assertTrue(RocketRouting.blocks(site.offset(3, 5, -3), site));
        assertFalse(RocketRouting.blocks(site.east(RocketRouting.APART), site));
    }
}
