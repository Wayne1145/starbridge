package dev.starbridge.orbit;

import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DistressCargoTest {
    @Test
    void picksOnlyItemsTheServerRegisters() {
        Set<String> installed = Set.of("advancedrocketry:item.bucketrocketfuel", "advancedrocketry:item.thermite");
        var random = new Random(7);
        for (int i = 0; i < 200; i++) {
            var picks = DistressCargo.pick(DistressCargo.SPACE, installed::contains, random, DistressCargo.ROLLS);
            assertEquals(DistressCargo.ROLLS, picks.size());
            for (var pick : picks) {
                assertTrue(installed.contains(pick.item()), pick.item());
                var candidate = DistressCargo.SPACE.stream().filter(c -> c.item().equals(pick.item())).findFirst().orElseThrow();
                assertTrue(pick.count() >= candidate.min() && pick.count() <= candidate.max());
            }
        }
    }

    @Test
    void nothingWhenNoSpaceModIsInstalled() {
        assertTrue(DistressCargo.pick(DistressCargo.SPACE, id -> false, new Random(1), DistressCargo.ROLLS).isEmpty());
    }

    @Test
    void heavierCandidatesComeUpMoreOften() {
        var random = new Random(3);
        int fuel = 0, thermite = 0;
        Set<String> both = Set.of("advancedrocketry:item.bucketrocketfuel", "advancedrocketry:item.thermite");
        for (int i = 0; i < 4000; i++) {
            var pick = DistressCargo.pick(DistressCargo.SPACE, both::contains, random, 1).get(0);
            if (pick.item().endsWith("bucketrocketfuel")) fuel++; else thermite++;
        }
        assertTrue(fuel > thermite, "weight 14 must beat weight 6: " + fuel + " vs " + thermite);
    }
}
