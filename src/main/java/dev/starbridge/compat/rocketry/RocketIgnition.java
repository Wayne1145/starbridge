package dev.starbridge.compat.rocketry;

import com.mojang.blaze3d.platform.InputConstants;
import dev.starbridge.Starbridge;
import dev.starbridge.compat.legacy.LegacyContract;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static dev.starbridge.compat.legacy.LegacyApis.ROCKET_IN_FLIGHT;
import static dev.starbridge.compat.legacy.LegacyApis.ROCKET_PREPARE_LAUNCH;
import static dev.starbridge.compat.legacy.LegacyContract.invoke;

/**
 * Lets the jump key launch a native rocket. Advanced Rocketry tells its pilot to press Space, but waits for a 1.7.10
 * key event that Retrofit only sends for keys the old mods registered, and for a window focus that Retrofit never sets.
 */
@Mod.EventBusSubscriber(modid = Starbridge.ID, value = Dist.CLIENT)
public final class RocketIgnition {
    private RocketIgnition() {}

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        var mc = Minecraft.getInstance();
        if (event.getAction() != InputConstants.PRESS || mc.screen != null || mc.player == null || mc.player.getVehicle() == null
                || !mc.options.keyJump.matches(event.getKey(), event.getScanCode())) return;
        try {
            Object rocket = OriginalRocketApi.rocket(mc.player.getVehicle());
            // The original method also asks the server to launch, which checks who is in the seat.
            if (rocket != null && !(boolean) invoke(ROCKET_IN_FLIGHT, rocket)) invoke(ROCKET_PREPARE_LAUNCH, rocket);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            Starbridge.LOGGER.warn("Cannot launch the rocket with the jump key", LegacyContract.cause(failure));
        }
    }
}
