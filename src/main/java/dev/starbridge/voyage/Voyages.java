package dev.starbridge.voyage;

import dev.starbridge.orbit.HelmIssuer;

import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.station.StationLink;
import dev.starbridge.transit.HullTransit;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** All normal ship, computer and agent itineraries resolve against the original world's live registry. */
public final class Voyages {
    public enum Availability { READY, CURRENT, MISSING_WORLD, UNKNOWN_PORT, ASSEMBLY, TECHNOLOGY, FUEL, SETTLING, MEASURING, CAPACITY, STATION }
    private Voyages() {}

    static Availability availability(ShipCoreBlockEntity core, CelestialPort from, CelestialPort target, boolean settling) {
        if (target.dimension() == null) return Availability.MISSING_WORLD;
        if (from == null) return Availability.UNKNOWN_PORT;
        if (target.key().equals(from.key())) return Availability.CURRENT;
        if (settling) return Availability.SETTLING;
        if (!StationLink.onStation(core)) return Availability.STATION;
        if (core.navigationTier() < target.tier()) return Availability.TECHNOLOGY;
        var rating = dev.starbridge.orbit.ShipRatings.request(core);
        if (rating.isEmpty()) return Availability.MEASURING;
        int launch = OrbitModule.requiredEnergy(from, target, rating.get().costFactor());
        if (launch > rating.get().capacity()) return Availability.CAPACITY;
        if (core.energy() < launch) return Availability.FUEL;
        return Availability.READY;
    }
    /**
     * Where a voyage from this helm starts: the world its station orbits, or for a helm elsewhere
     * the world it stands in (which can only fly on the surface).
     */
    public static CelestialPort origin(ShipCoreBlockEntity core) {
        if (!(core.getLevel() instanceof ServerLevel source)) return null;
        var station = StationLink.of(core);
        if (station.isPresent()) return StationLink.port(source.getServer(), station.get());
        return OriginalStarMap.byLevel(source);
    }
    public static Map<String,Object> chart(ShipCoreBlockEntity core) {
        if (!(core.getLevel() instanceof ServerLevel source)) return Map.of();
        var from = origin(core);
        boolean settling = HullTransit.inProgress(source.getServer(), core.id());
        Map<String,Object> routes = new LinkedHashMap<>();
        double cost = dev.starbridge.orbit.ShipRatings.last(core).map(dev.starbridge.orbit.ShipRating::costFactor).orElse(1.0);
        for (var target : OriginalStarMap.ports(source.getServer()).values()) {
            Availability state = availability(core,from,target,settling);
            routes.put(target.key(),Map.of("provider",target.provider(),"dimension",target.dimension() == null ? "" : target.dimension().location().toString(),
                    "name",target.title(),"tier",target.tier(),"available",state==Availability.READY,"current",state==Availability.CURRENT,
                    "condition",state.name(),"fare",from==null || target.key().equals(from.key()) ? 0 : DriveEconomy.fare(from.fareTo(target),cost),"returnReserve",DriveEconomy.reserve(target.fare(),cost),
                    "launchEnergy",from==null || target.key().equals(from.key()) ? 0 : OrbitModule.requiredEnergy(core,from,target)));
        }
        var rating = dev.starbridge.orbit.ShipRatings.last(core);
        Map<String,Object> ship = rating.<Map<String,Object>>map(r -> Map.of("hullBlocks",r.hullBlocks(),"engines",r.engines(),"tanks",r.tanks(),
                "thrustToWeight",r.thrustToWeight(),"costFactor",r.costFactor(),"capacity",r.capacity())).orElse(Map.of());
        return Map.of("energy",core.energy(),"navigationTier",core.navigationTier(),"routes",routes,"ship",ship);
    }
    public static void departRemote(ShipCoreBlockEntity core, String name) {
        departRemote(core, name, HelmIssuer.AGENT);
    }
    public static void departRemote(ShipCoreBlockEntity core, String name, HelmIssuer issuer) {
        issuer.requireAuthorized(core);
        if (!(core.getLevel() instanceof ServerLevel source) || core.owner() == null) throw new IllegalStateException("Load the ship and board its bridge");
        ServerPlayer captain = source.getServer().getPlayerList().getPlayer(core.owner());
        if (captain == null) throw new IllegalStateException("The owner must be aboard");
        if (dev.starbridge.network.PilotModule.isBeingPiloted(core.id()) || OrbitModule.manualClaimed(core)) throw new IllegalStateException("Manual pilot has priority");
        if (OrbitModule.active(core)) {
            if (!name.equals(OrbitModule.status(core).get("target"))) throw new IllegalStateException("Finish this orbit before choosing another target");
            OrbitModule.remoteAutopilot(core, true, issuer);
        } else depart(captain, core, name, true, issuer);
    }
    public static void depart(ServerPlayer captain, ShipCoreBlockEntity core, String name, boolean automatic) {
        depart(captain, core, name, automatic, HelmIssuer.HELM);
    }
    public static void depart(ServerPlayer captain, ShipCoreBlockEntity core, String name, boolean automatic, HelmIssuer issuer) {
        issuer.requireAuthorized(core);
        ServerLevel source = captain.serverLevel();
        if (!captain.isAlive() || captain.isSpectator() || !core.authorized(captain) || core.getLevel()!=source || !core.loadedForControl())
            throw new IllegalStateException("nav.starbridge.flight.board");
        // Only a space station crosses space. A physics ship stays a surface craft.
        StationLink.bind(core);
        CelestialPort from = origin(core);
        CelestialPort target = OriginalStarMap.ports(source.getServer()).get(name);
        if (target==null) throw new IllegalArgumentException("orbit.starbridge.choose");
        var state = availability(core, from, target, HullTransit.inProgress(source.getServer(), core.id()));
        if (state != Availability.READY) throw new IllegalStateException("nav.starbridge.state." + state.name().toLowerCase(java.util.Locale.ROOT));
        if (OrbitModule.cabinBounds(core).isEmpty() || !OrbitModule.aboard(captain,core)) throw new IllegalStateException("nav.starbridge.flight.board");
        var rating = dev.starbridge.orbit.ShipRatings.request(core).orElseThrow(() -> new IllegalStateException("orbit.starbridge.measuring"));
        OrbitModule.begin(captain, core, from.key(), target.key(), automatic, issuer, rating);
    }

    /** The FE a landing on this route debits this ship, at its latest rating, exactly as {@link #land} charges it. */
    public static int fare(ShipCoreBlockEntity core, CelestialPort from, CelestialPort to) {
        return DriveEconomy.fare(from.fareTo(to), dev.starbridge.orbit.ShipRatings.last(core).map(dev.starbridge.orbit.ShipRating::costFactor).orElse(1.0));
    }

    /** Where to survey: around a ship's recorded berth {@code home}, or on the ground with chart positions counted from {@code origin}. */
    public record ApproachTarget(ServerLevel level, Vec3 home, BlockPos origin) {
        public ApproachTarget(ServerLevel level, Vec3 home) { this(level, home, BlockPos.ZERO); }
    }

    public static ApproachTarget approachTarget(ShipCoreBlockEntity core, String targetKey) {
        var server = ((ServerLevel)core.getLevel()).getServer();
        var target = OriginalStarMap.ports(server).get(targetKey);
        if (target == null || target.dimension() == null || server.getLevel(target.dimension()) == null)
            throw new IllegalStateException("orbit.starbridge.unavailable");
        // A station's rockets land around the world spawn; the chart shows offsets from it.
        if (targetKey.equals("home") && StationLink.onStation(core))
            return new ApproachTarget(server.overworld(), null, server.overworld().getSharedSpawnPos());
        Vec3 home = targetKey.equals("home") ? VoyageLog.get(server).home(core.id()) : null;
        if (targetKey.equals("home") && home == null) throw new IllegalStateException("orbit.starbridge.site_unavailable");
        return new ApproachTarget(server.getLevel(target.dimension()), home);
    }

    /** The selected berth has already passed the bounded server survey. Recheck the live route before converting blocks. */
    public static void land(ServerPlayer captain, ShipCoreBlockEntity core, String fromKey, String targetKey,
                            ServerLevel destination, Vec3 anchor) {
        land(captain, core, fromKey, targetKey, destination, anchor, 1.0);
    }

    /** {@code costFactor} is the ship rating captured at launch; it scales the fare paid on landing. */
    public static void land(ServerPlayer captain, ShipCoreBlockEntity core, String fromKey, String targetKey,
                            ServerLevel destination, Vec3 anchor, double costFactor) {
        ServerLevel source = captain.serverLevel();
        if (core.getLevel()!=source || !core.authorized(captain) || core.originalRocket()==null || !core.loadedForControl())
            throw new IllegalStateException("orbit.starbridge.board");
        var map=OriginalStarMap.ports(source.getServer());
        var from=map.get(fromKey); var target=map.get(targetKey);
        if (from == null || target == null || from.key().equals(target.key())
                || !destination.dimension().equals(target.dimension())) {
            throw new IllegalStateException("orbit.starbridge.landing_route_changed");
        }
        if (core.navigationTier() < target.tier()) {
            throw new IllegalStateException("nav.starbridge.state.technology");
        }
        int fare = DriveEconomy.fare(from.fareTo(target), costFactor);
        if (core.energy() < (long) fare + DriveEconomy.reserve(target.fare(), costFactor)) {
            throw new IllegalStateException("orbit.starbridge.landing_low_energy");
        }
        var fixedCabin = OrbitModule.cabinBounds(core);
        if (fixedCabin.isPresent()) {
            dev.starbridge.transit.CabinApproach.begin(captain,core,fixedCabin.get(),destination,anchor,target.key(),fare);
        } else HullTransit.begin(core,captain,destination,anchor,target.key(),fare);
    }
    public static void arrived(ServerPlayer player,String name,UUID leg) {
        if (Boolean.getBoolean("starbridge.voyageSmoke")) { PrototypeVoyages.arrived(player,name,leg); return; }
        var body=OriginalStarMap.byLevel(player.serverLevel());
        if (body!=null && body.key().equals(name)) player.displayClientMessage(Component.translatable("nav.starbridge.touchdown",body.title()),true);
    }
}
