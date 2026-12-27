package dev.starbridge.compat.rocketry;

/** Registers the shipyard fixtures, which need this package's internals. */
public final class ShipyardFixtures {
    private ShipyardFixtures() {}

    public static void register() {
        OriginalShipyardFixture.register();
        LargeDockFixture.register();
    }
}
