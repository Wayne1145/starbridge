package dev.starbridge.compat.rocketry;

import dev.starbridge.Starbridge;
import dev.starbridge.compat.legacy.LegacyContract;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

import static dev.starbridge.compat.legacy.LegacyApis.ENTITY_DEAD;
import static dev.starbridge.compat.legacy.LegacyApis.LEGACY_WORLD;
import static dev.starbridge.compat.legacy.LegacyApis.WORLD_ENTITIES;

/**
 * Clears the way above a launch pad. Advanced Rocketry hands a departing rocket to the next world before it marks it
 * dead, so Retrofit removes it from that world's list instead of the one it left. The dead rocket would stay behind at
 * orbit height, unseen but solid, and stop the next launch from the same pad.
 */
public final class DepartedRockets {
    private DepartedRockets() {}

    public static void register() {
        if (ModList.get().isLoaded("retrofit")) MinecraftForge.EVENT_BUS.addListener(DepartedRockets::leave);
    }

    private static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !OriginalRocketApi.CARRIER.equals(ForgeRegistries.ENTITY_TYPES.getKey(event.getEntity().getType()))) return;
        try {
            var entities = (List<?>) LegacyContract.get(WORLD_ENTITIES, LegacyContract.invoke(LEGACY_WORLD, null, level));
            var dead = LegacyContract.field(ENTITY_DEAD);
            for (int i = entities.size() - 1; i >= 0; i--) {
                Object entity = entities.get(i);
                if (dead.getBoolean(entity) && entity.getClass().getName().equals(OriginalRocketApi.ROCKET)) entities.remove(i);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            Starbridge.LOGGER.warn("Cannot clear a departed rocket from {}", level.dimension().location(), LegacyContract.cause(failure));
        }
    }
}
