package dev.starbridge.compat.rocketry;

import dev.starbridge.Starbridge;
import dev.starbridge.compat.legacy.LegacyContract;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static dev.starbridge.compat.legacy.LegacyApis.ENTITY_MOUNT;
import static dev.starbridge.compat.legacy.LegacyApis.ENTITY_VEHICLE;
import static dev.starbridge.compat.legacy.LegacyApis.PLAYER_MIRROR;
import static dev.starbridge.compat.legacy.LegacyApis.PLAYER_SYNC_RIDING;
import static dev.starbridge.compat.legacy.LegacyContract.invoke;

/**
 * Keeps the crew in their seat when a rocket changes worlds. Advanced Rocketry seats the player object it knew before
 * the move in the arriving rocket, but Retrofit gives the player a new one in each world. Nobody then seats the real
 * player, who falls from orbit height while the rocket lands without them.
 */
public final class RocketRiders {
    /** The arriving rocket appears once its chunk has loaded, usually within two seconds. */
    private static final int PATIENCE = 600;
    private static final Map<UUID, Arrival> arrivals = new HashMap<>();

    /** The player object from the world that was left, and the tick when waiting for its rocket ends. */
    private record Arrival(Object former, int until) {}

    private RocketRiders() {}

    public static void register() {
        if (!ModList.get().isLoaded("retrofit")) return;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, RocketRiders::leave);
        // Advanced Rocketry seats its player in Retrofit's handler of this same event, at normal priority.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, RocketRiders::tick);
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> arrivals.clear());
    }

    private static void leave(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        try {
            Object former = invoke(PLAYER_MIRROR, null, player, false);
            if (former != null) arrivals.put(player.getUUID(), new Arrival(former, player.server.getTickCount() + PATIENCE));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            warn(player, failure);
        }
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || arrivals.isEmpty()) return;
        arrivals.entrySet().removeIf(entry -> {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || player.isPassenger() || event.getServer().getTickCount() > entry.getValue().until()) return true;
            try {
                return seat(player, entry.getValue().former());
            } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
                warn(player, failure);
                return true;
            }
        });
    }

    /** False while the rocket the player belongs in has not appeared yet. */
    private static boolean seat(ServerPlayer player, Object former) throws ReflectiveOperationException {
        Object rocket = LegacyContract.get(ENTITY_VEHICLE, former);
        if (rocket == null) return true;
        for (Entity entity : player.serverLevel().getAllEntities()) {
            if (OriginalRocketApi.rocket(entity) != rocket) continue;
            Object mirror = invoke(PLAYER_MIRROR, null, player, true);
            invoke(ENTITY_MOUNT, former, (Object) null);
            invoke(ENTITY_MOUNT, mirror, rocket);
            invoke(PLAYER_SYNC_RIDING, null, player, mirror);
            return true;
        }
        return false;
    }

    private static void warn(ServerPlayer player, Throwable failure) {
        Starbridge.LOGGER.warn("Cannot keep {} seated in the arriving rocket", player.getScoreboardName(), LegacyContract.cause(failure));
    }
}
