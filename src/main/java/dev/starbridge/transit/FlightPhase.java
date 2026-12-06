package dev.starbridge.transit;

import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.orbit.OrbitSpace;
import dev.starbridge.server.CoreRegistry;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/**
 * The one place that says which stage of a voyage a ship is in.
 *
 * <p>A helm on an Advanced Rocketry space station is either parked in some world's orbit or
 * flying the station to another one. The other stages belong to voyages saved by earlier
 * versions, which flew a block cabin down to the surface; they only finish such voyages now.
 * This class only reads each module's state, so it can never disagree with them. Changes are
 * logged once per second, so a server log shows each ship's whole voyage as one line per
 * stage.</p>
 */
@Mod.EventBusSubscriber(modid = Starbridge.ID)
public enum FlightPhase {
    /** On the ground or flying on the surface; no voyage is running. */
    DOCKED,
    /** A station parked in orbit of a world, with its rockets going up and down. */
    IN_ORBIT,
    /** A station flying to another world's orbit. */
    STATION_TRANSIT,
    /** The native assembler is lifting the hull off its pad. */
    LIFTING,
    /** In orbital flight, still in the departure world's sky. */
    ORBIT,
    /** In orbital flight in the shared space dimension. */
    SPACE,
    /** In orbit, with a landing site being surveyed, confirmed or held. */
    LANDING_SURVEY,
    /** The cabin is being assembled into a physics ship and settled for descent. */
    DESCENDING,
    /** The hull is moving to or arriving in another world. */
    TRANSFER;

    private static final int LOG_PERIOD = 20;
    private static final Map<UUID, FlightPhase> LAST = new HashMap<>();

    /** What each module reports for one ship. */
    record Signals(boolean station, boolean lifting, boolean orbit, boolean inSpace, boolean landing,
                   boolean descending, boolean transfer) {}

    /** Later stages win: a descending cabin still has its orbit leg until it lands. */
    static FlightPhase of(Signals s) {
        if (s.station()) return s.orbit() ? STATION_TRANSIT : IN_ORBIT;
        if (s.transfer()) return TRANSFER;
        if (s.descending()) return DESCENDING;
        if (s.orbit()) return s.landing() ? LANDING_SURVEY : s.inSpace() ? SPACE : ORBIT;
        if (s.lifting()) return LIFTING;
        return DOCKED;
    }

    public static FlightPhase of(MinecraftServer server, ShipCoreBlockEntity core) {
        var id = core.id();
        boolean orbit = OrbitModule.active(core);
        if (dev.starbridge.station.StationLink.onStation(core)) return of(new Signals(true, false, orbit, true, false, false, false));
        boolean inSpace = orbit && OrbitSpace.level(server).map(space -> space == core.getLevel()).orElse(false);
        return of(new Signals(false, SurfaceLiftChunks.lifting(id), orbit, inSpace,
                orbit && OrbitModule.landingPending(id), CabinApproach.approaching(server, id),
                HullTransit.inProgress(server, id)));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % LOG_PERIOD != 0) return;
        var server = event.getServer();
        var seen = new HashSet<UUID>();
        for (var core : CoreRegistry.all()) {
            if (core.getLevel() == null || core.getLevel().isClientSide) continue;
            FlightPhase now;
            try {
                now = of(server, core);
            } catch (RuntimeException | LinkageError unavailable) {
                continue;
            }
            seen.add(core.id());
            var before = LAST.put(core.id(), now);
            if (before == null ? now != DOCKED : before != now)
                Starbridge.LOGGER.info("Ship {}: {} -> {}", core.id(), before == null ? DOCKED : before, now);
        }
        // An unloaded core keeps its last phase until it loads again; forget only docked ones.
        LAST.entrySet().removeIf(e -> !seen.contains(e.getKey()) && (e.getValue() == DOCKED || e.getValue() == IN_ORBIT));
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        LAST.clear();
    }
}
