package dev.starbridge.orbit;

/**
 * What a hull breach costs: when integrity runs out, part of every stack stored in the cabin's
 * containers is lost through the breach. Players' own inventories are untouched. Pure rules.
 */
public final class HullBreach {
    /** Share of each cabin stack lost when integrity reaches zero. */
    public static final double CARGO_LOSS = 0.30;

    private HullBreach() {}

    /**
     * Items lost from one stack of {@code count}. The whole part of {@code count × CARGO_LOSS}
     * is always lost and {@code roll} (0 ≤ roll < 1) decides the remainder, so the average is exact
     * and single items are lost about three times in ten.
     */
    public static int lost(int count, double roll) {
        if (count <= 0) return 0;
        double share = count * CARGO_LOSS;
        int whole = (int) Math.floor(share);
        return Math.min(count, whole + (roll < share - whole ? 1 : 0));
    }
}
