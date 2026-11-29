package dev.starbridge.orbit;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class HullBreachTest {
    @Test
    void aFullStackLosesAboutAThird() {
        assertEquals(19, HullBreach.lost(64, .99));
        assertEquals(20, HullBreach.lost(64, .0));
        assertEquals(0, HullBreach.lost(0, .0));
    }

    @Test
    void singleItemsAreLostThreeTimesInTen() {
        var random = new Random(11);
        int lost = 0, trials = 20_000;
        for (int i = 0; i < trials; i++) lost += HullBreach.lost(1, random.nextDouble());
        assertEquals(.30, lost / (double) trials, .015);
    }

    @Test
    void neverMoreThanTheStack() {
        for (int count = 1; count <= 64; count++)
            for (double roll : new double[] {0, .5, .999}) {
                int lost = HullBreach.lost(count, roll);
                assertTrue(lost >= 0 && lost <= count);
            }
    }
}
