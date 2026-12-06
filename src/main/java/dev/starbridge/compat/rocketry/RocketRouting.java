package dev.starbridge.compat.rocketry;

import dev.starbridge.Starbridge;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.station.StationLink;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

import static dev.starbridge.compat.legacy.LegacyApis.*;
import static dev.starbridge.compat.legacy.LegacyContract.invoke;

/**
 * Where an Advanced Rocketry rocket leaving a station lands on the world below.
 *
 * <p>Advanced Rocketry flies the rocket itself: a station chip sends a rocket parked on the
 * station down to the world the station orbits, at the coordinates stored in the chip for that
 * world. When a station arrives in a new orbit, its pilot chooses a landing site on the helm's
 * landing chart; this class stores it and writes it into the chips of the station's parked
 * rockets.</p>
 */
public final class RocketRouting extends SavedData {
    private static final String NAME = "starbridge_rocket_sites";
    private static final int PERIOD = 20;
    private final Map<Long, BlockPos> sites = new HashMap<>();
    private static boolean warned;

    private RocketRouting() {}

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(RocketRouting::tick);
    }

    private static RocketRouting get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RocketRouting::load, RocketRouting::new, NAME);
    }

    static long key(int station, int world) {
        return ((long) station << 32) | (world & 0xffffffffL);
    }

    /** Rockets leaving {@code station} for legacy world {@code world} land at {@code site}. */
    public static void remember(MinecraftServer server, int station, int world, BlockPos site) {
        var data = get(server);
        data.sites.put(key(station, world), site.immutable());
        data.setDirty();
    }

    public static BlockPos site(MinecraftServer server, int station, int world) {
        return get(server).sites.get(key(station, world));
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % PERIOD != 0) return;
        var server = event.getServer();
        var data = get(server);
        if (data.sites.isEmpty()) return;
        for (ServerLevel level : server.getAllLevels()) {
            if (!StationLink.inSpace(level)) continue;
            for (Entity entity : level.getAllEntities()) {
                if (!OriginalRocketApi.CARRIER.equals(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()))) continue;
                try {
                    data.aim(entity);
                } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
                    if (!warned) {
                        warned = true;
                        Starbridge.LOGGER.warn("Cannot set a rocket landing site", LegacyContract.cause(failure));
                    }
                }
            }
        }
    }

    private void aim(Entity carrier) throws ReflectiveOperationException {
        Object rocket = OriginalRocketApi.rocket(carrier);
        if (rocket == null || (boolean) invoke(ROCKET_IN_FLIGHT, rocket)) return;
        Object computer = invoke(STORAGE_GUIDANCE, LegacyContract.get(ROCKET_STORAGE, rocket));
        if (computer == null) return;
        Object chip = invoke(GUIDANCE_SLOT, computer, 0);
        if (chip == null) return;
        Object item = invoke(STACK_ITEM, chip);
        if (!LegacyContract.type(STATION_CHIP_TYPE).isInstance(item)) return;
        var station = StationLink.stationAt(carrier.blockPosition()).orElse(null);
        if (station == null || (long) invoke(STATION_CHIP_ID, null, chip) != station.id()) return;
        BlockPos site = sites.get(key(station.id(), station.orbiting()));
        if (site == null) return;
        invoke(STATION_CHIP_TAKEOFF, item, chip, site.getX() + .5f, (float) site.getY(), site.getZ() + .5f, station.orbiting());
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        var rows = new ListTag();
        sites.forEach((key, site) -> {
            var row = new CompoundTag();
            row.putLong("Key", key);
            row.putLong("Site", site.asLong());
            rows.add(row);
        });
        tag.put("Sites", rows);
        return tag;
    }

    private static RocketRouting load(CompoundTag tag) {
        var data = new RocketRouting();
        for (Tag t : tag.getList("Sites", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) t;
            data.sites.put(row.getLong("Key"), BlockPos.of(row.getLong("Site")));
        }
        return data;
    }
}
