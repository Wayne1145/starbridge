package dev.starbridge.compat.galacticraft;

import java.util.OptionalInt;

/** Reads the 1.7.10 dimension number back out of a world name: 0 for the overworld, N for {@code retrofit:legacy_dim_N}. */
public final class LegacyDimensionId {
    private static final String PREFIX = "retrofit:legacy_dim_";
    private LegacyDimensionId() {}

    public static OptionalInt parse(String world) {
        if (world == null) return OptionalInt.empty();
        if (world.equals("minecraft:overworld")) return OptionalInt.of(0);
        if (!world.startsWith(PREFIX)) return OptionalInt.empty();
        try { return OptionalInt.of(Integer.parseInt(world.substring(PREFIX.length()))); }
        catch (NumberFormatException invalid) { return OptionalInt.empty(); }
    }
}
