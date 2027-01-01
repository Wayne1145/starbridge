package dev.starbridge.station;

import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.LegacyDimensionId;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.compat.vs.VsShipBackend.StorageBounds;
import dev.starbridge.orbit.OrbitModule;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static dev.starbridge.compat.legacy.LegacyApis.*;
import static dev.starbridge.compat.legacy.LegacyContract.invoke;

/**
 * A helm placed on an Advanced Rocketry space station flies that station. The station's blocks
 * stay where they are in the space dimension: Starbridge flies the voyage as an orbital
 * simulation and, on arrival, asks Advanced Rocketry to put the station into the new orbit.
 */
public final class StationLink {
    /** One Advanced Rocketry station, as it was when looked up. */
    public record Station(Object handle, int id, int orbiting) {}

    /** The footprint a landing site is surveyed for: an Advanced Rocketry rocket, not the station. */
    public static final StorageBounds ROCKET_FOOTPRINT = new StorageBounds(0, 0, 0, 6, 23, 6);
    /** Blocks counted when finding the station around a helm; a larger station is cut to this. */
    static final int MAX_BLOCKS = 200_000;
    /** Longest side of a station hull, the limit the orbital hull survey accepts. */
    static final int MAX_SPAN = 320;
    private static final long REBIND_TICKS = 600;
    /** Advanced Rocketry's orbit for a station that is between two worlds. */
    private static final int IN_WARP = Integer.MIN_VALUE;
    private static final Map<UUID, Long> BOUND = new HashMap<>();
    private static boolean warned;

    private StationLink() {}

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> { BOUND.clear(); warned = false; });
        if (ModList.get().isLoaded("retrofit"))
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerStartedEvent e) -> recallStranded());
    }

    /**
     * Brings stations whose world is gone, for example with its mod, back into orbit of the Earth. Advanced Rocketry
     * does this while it loads, before other mods register their worlds, so the dock add-on takes that check out.
     */
    private static void recallStranded() {
        try {
            Object worlds = invoke(WORLD_LIST, null);
            for (Object station : List.copyOf((Collection<?>) invoke(STATION_LIST, invoke(SPACE_MANAGER, null)))) {
                int world = (int) invoke(STATION_ORBITING, station);
                if (world == IN_WARP || (boolean) invoke(WORLD_LISTED, worlds, world) || (boolean) invoke(DIMENSION_REGISTERED, null, world)) continue;
                Starbridge.LOGGER.warn("Station {} orbits world {}, which no longer exists; moving it to the Earth", invoke(STATION_ID, station), world);
                enterOrbit(station, 0);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            Starbridge.LOGGER.warn("Cannot check which worlds the space stations orbit", LegacyContract.cause(failure));
        }
    }

    /** The legacy dimension number of Advanced Rocketry's space dimension, if it is installed. */
    public static OptionalInt spaceDimension() {
        try {
            return OptionalInt.of((int) LegacyContract.get(SPACE_DIM_ID, null));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return OptionalInt.empty();
        }
    }

    public static boolean inSpace(Level level) {
        var space = spaceDimension();
        var here = LegacyDimensionId.parse(level.dimension().location().toString());
        return space.isPresent() && here.isPresent() && space.getAsInt() == here.getAsInt();
    }

    /** The station this helm stands on, looked up live. */
    public static Optional<Station> of(ShipCoreBlockEntity core) {
        if (!(core.getLevel() instanceof ServerLevel level) || !inSpace(level)) return Optional.empty();
        return stationAt(core.getBlockPos());
    }

    public static boolean onStation(ShipCoreBlockEntity core) {
        return of(core).isPresent();
    }

    public static Optional<Station> stationAt(BlockPos pos) {
        try {
            Object manager = invoke(SPACE_MANAGER, null);
            Object station = invoke(STATION_AT, manager, pos.getX(), pos.getZ());
            if (station == null) return Optional.empty();
            return Optional.of(new Station(station, (int) invoke(STATION_ID, station), (int) invoke(STATION_ORBITING, station)));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            if (!warned) {
                warned = true;
                Starbridge.LOGGER.warn("Advanced Rocketry stations are not available", unavailable);
            }
            return Optional.empty();
        }
    }

    /** The star-map destination the station orbits, or null when it orbits a world the map does not list. */
    public static CelestialPort port(MinecraftServer server, Station station) {
        return byLegacyId(server, station.orbiting());
    }

    public static CelestialPort byLegacyId(MinecraftServer server, int legacyId) {
        for (var port : OriginalStarMap.ports(server).values())
            if (CelestialPort.legacyId(port.dimension()).orElse(Integer.MIN_VALUE) == legacyId) return port;
        return null;
    }

    /**
     * Records the station's current extent as the ship's cabin, so ratings, the hull view and the
     * "aboard" check cover the whole station. Re-measured at most every 30 seconds.
     */
    public static void bind(ShipCoreBlockEntity core) {
        if (!(core.getLevel() instanceof ServerLevel level) || !onStation(core)) return;
        long now = level.getGameTime();
        Long last = BOUND.get(core.id());
        if (last != null && now - last < REBIND_TICKS && OrbitModule.cabinBounds(core).isPresent()) return;
        var hull = hull(level, core.getBlockPos(), OrbitModule.cabinBounds(core).orElse(null));
        OrbitModule.bindCabin(core, new BlockPos(hull.minX(), hull.minY(), hull.minZ()),
                new BlockPos(hull.maxX(), hull.maxY(), hull.maxZ()));
        BOUND.put(core.id(), now);
    }

    /**
     * Blocks connected to the helm, within {@link #MAX_SPAN} of it and loaded chunks. Where the station goes on in
     * chunks that are not loaded, it reaches at least as far as it was {@code known} to.
     */
    static StorageBounds hull(ServerLevel level, BlockPos start, StorageBounds known) {
        int half = MAX_SPAN / 2 - 1;
        int minX = start.getX(), minY = start.getY(), minZ = start.getZ(), maxX = minX, maxY = minY, maxZ = minZ;
        boolean cut = false;
        var seen = new HashSet<Long>();
        var open = new ArrayDeque<BlockPos>();
        open.add(start);
        seen.add(start.asLong());
        while (!open.isEmpty() && seen.size() < MAX_BLOCKS) {
            BlockPos at = open.poll();
            minX = Math.min(minX, at.getX()); minY = Math.min(minY, at.getY()); minZ = Math.min(minZ, at.getZ());
            maxX = Math.max(maxX, at.getX()); maxY = Math.max(maxY, at.getY()); maxZ = Math.max(maxZ, at.getZ());
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (Math.abs(next.getX() - start.getX()) > half || Math.abs(next.getZ() - start.getZ()) > half
                        || Math.abs(next.getY() - start.getY()) > half || level.isOutsideBuildHeight(next)) continue;
                if (!level.isLoaded(next)) { cut = true; continue; }
                if (!seen.add(next.asLong())) continue;
                if (!level.getBlockState(next).isAir()) open.add(next);
            }
        }
        // Headroom above the deck, so crew standing on the top floor count as aboard.
        maxY = Math.min(level.getMaxBuildHeight() - 1, Math.min(maxY + 3, start.getY() + half));
        if (!cut || known == null) return new StorageBounds(minX, minY, minZ, maxX, maxY, maxZ);
        return new StorageBounds(Math.min(minX, known.minX()), Math.min(minY, known.minY()), Math.min(minZ, known.minZ()),
                Math.max(maxX, known.maxX()), Math.max(maxY, known.maxY()), Math.max(maxZ, known.maxZ()));
    }

    /** Puts the station into orbit of {@code target} at once, through Advanced Rocketry's own station manager. */
    public static void moveTo(Station station, CelestialPort target) throws ReflectiveOperationException {
        int id = CelestialPort.legacyId(target.dimension())
                .orElseThrow(() -> new IllegalStateException("orbit.starbridge.unavailable"));
        enterOrbit(station.handle(), id);
    }

    /** The same for an original station object and a legacy world number. */
    public static void enterOrbit(Object station, int world) throws ReflectiveOperationException {
        Object manager = invoke(SPACE_MANAGER, null);
        invoke(STATION_MOVE_UNSAID, manager, station, world, false);
        // Advanced Rocketry answers the overworld for every world it does not list, which is all original
        // ones but the Moon, and has just put the station back around Earth. Name the world itself.
        if ((int) invoke(STATION_ORBITING, station) != world)
            invoke(SET_PARENT_WORLD, invoke(STATION_PROPERTIES, station), LegacyContract.create(NEW_WORLD_PROPERTIES, world), false);
        // Only now tell the clients. In single player they share this station and would put it back around Earth.
        invoke(STATION_MOVE, manager, station, world);
    }
}
