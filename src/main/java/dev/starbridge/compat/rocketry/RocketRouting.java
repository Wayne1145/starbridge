package dev.starbridge.compat.rocketry;

import dev.starbridge.Starbridge;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.orbit.LandingGround;
import dev.starbridge.station.StationLink;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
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
 *
 * <p>The crew of one station shares that site. A rocket that finds another one there lands beside it, because a
 * rocket below another one cannot take off.</p>
 */
public final class RocketRouting extends SavedData {
    private static final String NAME = "starbridge_rocket_sites";
    private static final int PERIOD = 20;
    /** From one landed rocket to the next: the surveyed footprint and room to walk between them. */
    static final int APART = 9;
    /** Keeps the ground below loaded while a rocket climbs, so that the rockets standing there are known. */
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("starbridge_rocket_site", Comparator.comparingLong(ChunkPos::toLong), 3 * PERIOD);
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
        var chosen = new ArrayList<GlobalPos>();
        for (ServerLevel level : server.getAllLevels()) {
            if (!StationLink.inSpace(level)) continue;
            for (Entity entity : level.getAllEntities()) {
                if (!OriginalRocketApi.CARRIER.equals(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()))) continue;
                try {
                    data.aim(entity, chosen);
                } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
                    if (!warned) {
                        warned = true;
                        Starbridge.LOGGER.warn("Cannot set a rocket landing site", LegacyContract.cause(failure));
                    }
                }
            }
        }
    }

    private void aim(Entity carrier, List<GlobalPos> chosen) throws ReflectiveOperationException {
        Object rocket = OriginalRocketApi.rocket(carrier);
        if (rocket == null || (boolean) invoke(ROCKET_IN_ORBIT, rocket)) return;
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
        if ((boolean) invoke(ROCKET_IN_FLIGHT, rocket)) {
            site = spot(carrier, station.orbiting(), site, chosen);
            if (site == null) return;
        }
        invoke(STATION_CHIP_TAKEOFF, item, chip, site.getX() + .5f, (float) site.getY(), site.getZ() + .5f, station.orbiting());
    }

    /** Where the climbing {@code carrier} can land at {@code site} or next to it; null while the ground is still loading. */
    private static BlockPos spot(Entity carrier, int world, BlockPos site, List<GlobalPos> chosen) {
        ServerLevel ground = null;
        for (ServerLevel level : carrier.getServer().getAllLevels())
            if (CelestialPort.legacyId(level.dimension()).orElse(Integer.MIN_VALUE) == world) ground = level;
        if (ground == null) return site;
        var middle = new ChunkPos(site);
        ground.getChunkSource().addRegionTicket(TICKET, middle, 3, middle);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
            if (!ground.hasChunk(middle.x + x, middle.z + z) || !ground.areEntitiesLoaded(ChunkPos.asLong(middle.x + x, middle.z + z))) return null;
        var taken = new ArrayList<BlockPos>();
        for (var other : chosen) if (other.dimension() == ground.dimension()) taken.add(other.pos());
        for (Entity other : ground.getAllEntities())
            if (OriginalRocketApi.CARRIER.equals(ForgeRegistries.ENTITY_TYPES.getKey(other.getType()))) taken.add(other.blockPosition());
        for (BlockPos spot : spots(site)) {
            if (taken.stream().anyMatch(other -> blocks(other, spot)) || !spot.equals(site) && !level(ground, spot)) continue;
            chosen.add(GlobalPos.of(ground.dimension(), spot));
            return spot;
        }
        return site;
    }

    /** The site itself, then the places around it, nearest first. */
    static List<BlockPos> spots(BlockPos site) {
        var spots = new ArrayList<BlockPos>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) spots.add(site.offset(x * APART, 0, z * APART));
        spots.sort(Comparator.comparingDouble(spot -> spot.distSqr(site)));
        return spots;
    }

    /** Whether a rocket at {@code other} is in the way of one landing at {@code spot}, at any height. */
    static boolean blocks(BlockPos other, BlockPos spot) {
        return Math.abs(other.getX() - spot.getX()) < APART && Math.abs(other.getZ() - spot.getZ()) < APART;
    }

    /** Nobody surveyed the places around the site: they must be dry and nearly flat. */
    private static boolean level(ServerLevel ground, BlockPos spot) {
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for (int x = spot.getX() - 3; x <= spot.getX() + 3; x++) for (int z = spot.getZ() - 3; z <= spot.getZ() + 3; z++) {
            var column = LandingGround.read(ground, ground.getChunk(x >> 4, z >> 4), x, z, new BlockPos.MutableBlockPos());
            if (column.empty() || column.liquid()) return false;
            low = Math.min(low, column.top());
            high = Math.max(high, column.top());
        }
        return high - low <= 3 && ground.getWorldBorder().isWithinBounds(spot);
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
