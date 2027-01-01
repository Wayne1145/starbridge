package dev.starbridge.compat.rocketry;

import dev.starbridge.Starbridge;
import dev.starbridge.compat.legacy.LegacyContract;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static dev.starbridge.compat.legacy.LegacyApis.ENTITY_MOUNT;
import static dev.starbridge.compat.legacy.LegacyApis.ENTITY_VEHICLE;
import static dev.starbridge.compat.legacy.LegacyApis.PLAYER_MIRROR;
import static dev.starbridge.compat.legacy.LegacyApis.PLAYER_SYNC_RIDING;
import static dev.starbridge.compat.legacy.LegacyContract.invoke;

/**
 * Seats the crew in native rockets. A right click reaches the server as two packets, and the original one, which seats
 * Retrofit's stand-in for the player, comes second. Only the first moves the real player, so Retrofit finds them on
 * foot in the next tick and empties the seat again.
 *
 * <p>The crew also has to keep that seat when a rocket changes worlds. Advanced Rocketry seats the player object it knew before
 * the move in the arriving rocket, but Retrofit gives the player a new one in each world. Nobody then seats the real
 * player, who falls from orbit height while the rocket lands without them.
 *
 * <p>A player who left the game in the seat of an original vehicle comes back with it. If the vehicle ticks before Retrofit
 * has updated the player, it finds its original seat empty and drops them.
 */
public final class RocketRiders {
    /** The arriving rocket appears once its chunk has loaded, usually within two seconds. */
    private static final int PATIENCE = 600;
    private static final Map<UUID, Arrival> arrivals = new HashMap<>();
    /** Players who just right-clicked a rocket, and the tick when waiting for it to seat them ends. */
    private static final Map<UUID, Integer> boarding = new HashMap<>();

    /** The player object from the world that was left, and the tick when waiting for its rocket ends. */
    private record Arrival(Object former, int until) {}

    private RocketRiders() {}

    public static void register() {
        if (!ModList.get().isLoaded("retrofit")) return;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, RocketRiders::click);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, RocketRiders::leave);
        MinecraftForge.EVENT_BUS.addListener(RocketRiders::join);
        // Advanced Rocketry seats its player in Retrofit's handler of this same event, at normal priority.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, RocketRiders::tick);
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            arrivals.clear();
            boarding.clear();
        });
    }

    private static void click(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player
                && OriginalRocketApi.CARRIER.equals(ForgeRegistries.ENTITY_TYPES.getKey(event.getTarget().getType())))
            boarding.put(player.getUUID(), player.server.getTickCount() + 20);
    }

    /** Runs before Retrofit updates the players, which is when it would empty the seat. */
    private static void board(MinecraftServer server) {
        boarding.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || player.isPassenger() || server.getTickCount() > entry.getValue()) return true;
            try {
                Object mirror = invoke(PLAYER_MIRROR, null, player, false);
                if (LegacyContract.get(ENTITY_VEHICLE, mirror) == null) return false;
                invoke(PLAYER_SYNC_RIDING, null, player, mirror);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
                warn(player, failure);
            }
            return true;
        });
    }

    private static void join(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getVehicle() == null) return;
        try {
            Object vehicle = OriginalRocketApi.original(player.getVehicle());
            if (vehicle != null) invoke(ENTITY_MOUNT, invoke(PLAYER_MIRROR, null, player, true), vehicle);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            warn(player, failure);
        }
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
        if (event.phase == TickEvent.Phase.START) {
            board(event.getServer());
            return;
        }
        if (arrivals.isEmpty()) return;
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
        Starbridge.LOGGER.warn("Cannot seat {} in the rocket", player.getScoreboardName(), LegacyContract.cause(failure));
    }
}
