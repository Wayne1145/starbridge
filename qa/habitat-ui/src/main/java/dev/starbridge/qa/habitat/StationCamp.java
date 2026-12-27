package dev.starbridge.qa.habitat;

import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.rocketry.RocketRouting;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.orbit.ShipRatings;
import dev.starbridge.qa.station.NativeRocket;
import dev.starbridge.qa.station.TestStation;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.station.StationLink;
import dev.starbridge.voyage.Voyages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;

/** The server's half of {@link CreativeFlightJourney}: it furnishes the station and checks what the client's input did. */
@Mod.EventBusSubscriber(modid = "starbridgehabitatqa")
public final class StationCamp {
    static final BlockPos GC_PAD = new BlockPos(39, 190, 19);

    /** One trip to {@code target} and back. The client sets the first two, the server the rest. */
    static final class Leg {
        final String target;
        volatile int[] clicked;
        volatile boolean launchForPilot;
        volatile boolean approach, arrived, aimed, flying;
        volatile String site = "", landed = "", returned = "";
        volatile int fare;
        private int energy;
        private boolean charged, departed;
        private BlockPos landing;

        Leg(String target) { this.target = target; }
    }

    static volatile TestStation station;
    static volatile Leg leg;
    static volatile boolean ready, galacticraft, galacticraftReady;
    /**
     * The original mod sends each new station to the clients while it is still packed. Here both sides share the station,
     * so that message would pack it again if it came late. In play the station's own launch lies between.
     */
    static volatile boolean registered, clientKnows;
    private static Object module;
    static volatile String status = "";

    private StationCamp() {}

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || !Files.isRegularFile(CreativeFlightJourney.MARKER)) return;
        var server = event.getServer();
        if (server.isDedicatedServer() || server.getPlayerList().getPlayers().isEmpty()) return;
        var pilot = server.getPlayerList().getPlayers().get(0);
        if (module == null) {
            module = TestStation.register();
            registered = true;
        } else if (station == null) { if (clientKnows) furnish(server, pilot); }
        else if (!ready) ready = NativeRocket.parked(TestStation.space(server), station.pad(), station.id()) != null;
        else if (leg != null) follow(server, pilot, leg);
        else if (galacticraft && !galacticraftReady) galacticraftPad(server, pilot);
    }

    private static void furnish(MinecraftServer server, ServerPlayer pilot) throws ReflectiveOperationException {
        NativeRocket.require(pilot.isCreative(), "Expected creative mode");
        server.getGameRules().getRule(OrbitModule.ORBIT_EVENTS).set(false, server); // Debris and faults are random.
        var space = TestStation.space(server);
        var built = TestStation.build(space, pilot.getUUID(), module);
        var helm = built.helm();
        pilot.teleportTo(space, helm.getX() + .5, helm.getY(), helm.getZ() + 1.5, 180, 0);
        NativeRocket.assemble(space, built.pad());
        station = built;
    }

    private static void follow(MinecraftServer server, ServerPlayer pilot, Leg leg) throws ReflectiveOperationException {
        var port = OriginalStarMap.ports(server).get(leg.target);
        int world = CelestialPort.legacyId(port.dimension()).orElseThrow();
        var space = TestStation.space(server);
        if (!leg.arrived) {
            var core = CoreRegistry.find(station.ship()).orElse(null);
            if (core == null) return;
            if (server.getTickCount() % 20 == 0)
                status = StationLink.of(core) + " from " + Voyages.origin(core) + ", energy " + core.energy() + ", tier " + core.navigationTier()
                        + ", rating " + ShipRatings.last(core) + ", measuring " + ShipRatings.measuring(core) + ", cabin " + OrbitModule.cabinBounds(core);
            if (!leg.charged) {
                TestStation.charge(core);
                leg.charged = true;
            }
            if (OrbitModule.active(core)) {
                leg.departed = true;
                leg.approach = Boolean.TRUE.equals(OrbitModule.status(core).get("approach"));
                leg.energy = core.energy();
                leg.fare = Voyages.fare(core, Voyages.origin(core), port);
            } else if (leg.departed) {
                var orbit = StationLink.of(core).orElseThrow();
                NativeRocket.require(orbit.orbiting() == world && Voyages.origin(core).key().equals(leg.target),
                        "The station orbits " + orbit.orbiting() + " instead of " + leg.target);
                int paid = leg.energy - core.energy();
                // The autopilot may correct its position once more in the same tick, for 4 FE at most.
                NativeRocket.require(paid >= leg.fare && paid <= leg.fare + 4, "Charged " + paid + " FE instead of " + leg.fare);
                leg.landing = RocketRouting.site(server, station.id(), world);
                NativeRocket.require(leg.landing != null && leg.landing.getX() == leg.clicked[0] && leg.landing.getZ() == leg.clicked[1],
                        "Landing site " + leg.landing + " is not where the chart was clicked");
                leg.site = leg.landing.toShortString();
                leg.arrived = true;
            }
            return;
        }
        int orbiting = StationLink.stationAt(station.helm()).orElseThrow().orbiting();
        NativeRocket.require(orbiting == world, "The station left its orbit of " + leg.target + " for " + orbiting);
        if (!leg.aimed) {
            var chip = NativeRocket.chipSite(NativeRocket.in(space).get(0), world);
            leg.aimed = chip != null && chip[0] == leg.landing.getX() + .5 && chip[2] == leg.landing.getZ() + .5;
        }
        var rocket = pilot.getVehicle();
        if (rocket == null) return;
        if (leg.launchForPilot) {
            leg.launchForPilot = false;
            NativeRocket.launch(rocket);
        }
        leg.flying = NativeRocket.flying(rocket);
        if (leg.flying) return;
        if (leg.landed.isEmpty() && pilot.level().dimension().equals(port.dimension())) {
            NativeRocket.require(Math.abs(rocket.getX() - leg.landing.getX() - .5) < 2 && Math.abs(rocket.getZ() - leg.landing.getZ() - .5) < 2,
                    "The rocket landed at " + rocket.position() + " instead of " + leg.landing);
            NativeRocket.refuel(rocket);
            leg.landed = text(rocket.position());
        } else if (!leg.landed.isEmpty() && leg.returned.isEmpty() && pilot.level() == space) {
            NativeRocket.require(NativeRocket.in(space).size() == 1 && station.carries(rocket.getX(), rocket.getY(), rocket.getZ()),
                    "The rocket came back to " + rocket.position() + ", not to the deck");
            NativeRocket.refuel(rocket);
            leg.returned = text(rocket.position());
        }
    }

    private static void galacticraftPad(MinecraftServer server, ServerPlayer pilot) {
        // The original rocket item expects the assembled center, with its own TileEntityLandingPad.
        var earth = server.overworld();
        var pad = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("galacticraftcore:tile.landingpadfull")).orElseThrow();
        for (int x = -2; x <= 2; x++) for (int z = -3; z <= 2; z++)
            earth.setBlockAndUpdate(GC_PAD.offset(x, -1, z), Blocks.IRON_BLOCK.defaultBlockState());
        earth.setBlockAndUpdate(GC_PAD, pad.defaultBlockState());
        pilot.teleportTo(earth, 39.5, 190, 16.5, 0, 12);
        galacticraftReady = true;
    }

    private static String text(Vec3 at) {
        return String.format(java.util.Locale.ROOT, "%.1f, %.1f, %.1f", at.x, at.y, at.z);
    }
}
