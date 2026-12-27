package dev.starbridge.testing;

import dev.starbridge.Starbridge;
import dev.starbridge.benchmark.BenchmarkModule;
import dev.starbridge.compat.rocketry.ShipyardFixtures;

import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;

/**
 * Starts the server fixtures. Everything under {@code src/fixtures} is part of development runs
 * and of the QA jar ({@code ./gradlew qaJar}); the released jar has none of it.
 */
@Mod.EventBusSubscriber(modid = Starbridge.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Fixtures {
    private Fixtures() {}

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event) {
        event.enqueueWork(() -> {
            BenchmarkModule.register();
            ShipyardFixtures.register();
            OriginalWorldProbe.register();
            DedicatedFlightSmoke.register();
            DedicatedVoyageSmoke.register();
        });
    }
}
