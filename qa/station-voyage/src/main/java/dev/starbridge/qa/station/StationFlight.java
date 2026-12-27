package dev.starbridge.qa.station;

import com.mojang.authlib.GameProfile;
import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.legacy.LegacyApis;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.compat.rocketry.RocketRouting;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.orbit.OrbitWire;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.station.StationLink;
import dev.starbridge.voyage.Voyages;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import java.net.SocketAddress;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static dev.starbridge.qa.station.StationVoyageQa.require;

/**
 * Earth orbit to the Moon, back to Earth, then to Mars. At every stop the pilot rides one native rocket down
 * to the chosen site and back up to the station.
 * Advanced Rocketry lists the Galacticraft Moon as its own Luna; Mars stands for every world it does not know.
 */
final class StationFlight {
    private static final UUID CAPTAIN = UUID.fromString("6f1d9a52-2f0b-4d0e-9a39-0b7c1b8e7d11");
    private static final int STEP_LIMIT = 4_000, DECK = 8;
    /** Chart positions tried in turn; terrain decides which of them is clear. */
    private static final int[][] SITES = {{40, 40}, {120, -80}, {-160, 60}, {200, 200}, {-240, -200}, {0, 300}, {320, 0}, {-60, -340}};

    /** A pilot with no client process or socket. */
    private static final class NoClient extends Connection {
        NoClient() { super(PacketFlow.SERVERBOUND); }
        @Override public SocketAddress getRemoteAddress() { return null; }
        @Override public boolean isMemoryConnection() { return true; }
        @Override public void send(Packet<?> packet) {}
        @Override public void send(Packet<?> packet, PacketSendListener listener) {}
    }

    private enum Step { BUILD, PARK, DEPART, CRUISE, STOP, SURVEY, LAND, CHIP, BOARD, DESCEND, ASCEND, LEAVE }

    private final Map<String, Object> proof;
    private Step step = Step.BUILD;
    private static final List<String> ROUTE = List.of("moon", "home", "mars");
    private int leg;
    private String target = ROUTE.get(0);
    private ServerPlayer pilot;
    private ServerLevel space;
    private BlockPos helm, pad;
    private UUID ship;
    private UUID rocket;
    private final Set<UUID> landedBefore = new HashSet<>();
    private int stepStart, site, energyBefore, fare;

    StationFlight(Map<String, Object> proof) { this.proof = proof; }

    private void next(Step step, MinecraftServer server) {
        this.step = step;
        stepStart = server.getTickCount();
        Starbridge.LOGGER.info("STATION_VOYAGE step {} toward {}", step, target);
    }

    boolean tick(MinecraftServer server) throws Exception {
        int age = server.getTickCount() - stepStart;
        if (pilot != null) { // What a connection does each tick, and what a client reports after a change of world.
            pilot.hasChangedDimension();
            pilot.doTick();
        }
        if (step != Step.BUILD && age > STEP_LIMIT) throw new IllegalStateException("No progress in " + step + " toward " + target + ": " + status()
                + " pilot " + pilot.level().dimension().location() + pilot.position() + " on "
                + (pilot.isPassenger() ? NativeRocket.describe(pilot.getVehicle()) : "foot"));
        switch (step) {
            case BUILD -> {
                build((DedicatedServer) server);
                next(Step.PARK, server);
            }
            case PARK -> {
                var parked = NativeRocket.parked(space, pad, (int) proof.get("station"));
                if (parked == null) return false;
                rocket = parked.getUUID();
                next(Step.DEPART, server);
            }
            case DEPART -> {
                // The first request may only start the hull measurement; the helm button is pressed again.
                if (age % 20 != 0) return false;
                try {
                    Voyages.depart(pilot, core(), target, true);
                } catch (IllegalStateException refusal) {
                    if (refusal.getMessage().endsWith("measuring")) return false;
                    throw refusal;
                }
                require(OrbitModule.active(core()), "Departure did not start a voyage");
                next(Step.CRUISE, server);
            }
            case CRUISE -> {
                require(OrbitModule.active(core()), "The voyage ended on its own");
                if (!Boolean.TRUE.equals(OrbitModule.status(core()).get("approach"))) return false;
                proof.put(target + "CruiseTicks", age);
                send(OrbitWire.Action.BRAKE);
                next(Step.STOP, server);
            }
            case STOP -> {
                if ((double) OrbitModule.status(core()).get("speed") > 0) return false;
                site = 0;
                next(Step.SURVEY, server);
            }
            case SURVEY -> survey(server, age);
            case LAND -> {
                if (OrbitModule.active(core())) {
                    if (refusedOnConfirm()) next(Step.SURVEY, server);
                    return false;
                }
                arrived(server);
                next(Step.CHIP, server);
            }
            case CHIP -> {
                if (age < 45) return false; // The site is written to parked rockets once a second.
                chip(server);
                next(Step.BOARD, server);
            }
            case BOARD -> {
                var parked = space.getEntity(rocket);
                require(pilot.getVehicle() == parked, "The pilot did not get into the rocket");
                NativeRocket.launch(parked);
                next(Step.DESCEND, server);
            }
            case DESCEND -> {
                if (descended(server)) next(Step.ASCEND, server);
            }
            case ASCEND -> {
                if (ascended(server)) next(Step.LEAVE, server);
            }
            case LEAVE -> {
                // Leaving the seat puts the pilot beside the rocket a tick later; walk back to the helm after that.
                if (age == 10) pilot.teleportTo(space, helm.getX() + .5, helm.getY(), helm.getZ() + 1.5, 180, 0);
                if (age < 20) return false;
                require(atHelm(), "The pilot could not walk back to the helm: " + pilot.position());
                if (leg == ROUTE.size() - 1) {
                    leaveStranded();
                    return true;
                }
                onward(server);
            }
        }
        return false;
    }

    private void onward(MinecraftServer server) {
        target = ROUTE.get(++leg);
        refuel(core());
        next(Step.DEPART, server);
    }

    /** A generator beside the helm does this in play. */
    private static void refuel(ShipCoreBlockEntity core) {
        var energy = core.getCapability(ForgeCapabilities.ENERGY).resolve().orElseThrow();
        while (energy.receiveEnergy(200_000, false) > 0) { /* until full */ }
    }

    private ShipCoreBlockEntity core() {
        return CoreRegistry.find(ship).orElseThrow(() -> new IllegalStateException("The helm is gone"));
    }

    /** The helm unloads while its pilot is on the ground. */
    private Object status() { return CoreRegistry.find(ship).<Object>map(OrbitModule::status).orElse("helm not loaded"); }

    private void build(DedicatedServer server) throws Exception {
        server.getGameRules().getRule(OrbitModule.ORBIT_EVENTS).set(false, server); // Debris and faults are random.
        var link = new NoClient();
        new EmbeddedChannel(link);
        pilot = new ServerPlayer(server, server.overworld(), new GameProfile(CAPTAIN, "StationCaptain"));
        server.getPlayerList().placeNewPlayer(link, pilot);
        require(!server.getPlayerList().isOp(pilot.getGameProfile()), "Expected a pilot without operator rights");
        pilot.setInvulnerable(true); // No space suit: breathing has its own tests.
        var spawn = server.overworld().getSharedSpawnPos();
        pilot.teleportTo(server.overworld(), spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 0, 0);
        refuseOnTheGround(server.overworld());

        int spaceId = StationLink.spaceDimension().orElseThrow(() -> new IllegalStateException("Advanced Rocketry is not running"));
        for (var level : server.getAllLevels()) if (StationLink.inSpace(level)) space = level;
        require(space != null, "No world for Advanced Rocketry's space dimension " + spaceId);
        Object station = newStation();
        Object middle = NativeRocket.call(station, "getSpawnLocation");
        int x = middle.getClass().getField("x").getInt(middle), z = middle.getClass().getField("z").getInt(middle);
        var deck = new BlockPos(x, 128, z);
        for (int dx = -DECK; dx <= DECK; dx++)
            for (int dz = -DECK; dz <= DECK; dz++) space.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.IRON_BLOCK.defaultBlockState());
        int id = (int) LegacyContract.invoke(LegacyApis.STATION_ID, station);

        helm = deck.offset(-4, 1, -4);
        space.setBlockAndUpdate(helm, Starbridge.SHIP_CORE.get().defaultBlockState());
        var core = (ShipCoreBlockEntity) space.getBlockEntity(helm);
        core.setOwner(CAPTAIN);
        core.register();
        ship = core.id();
        space.setBlockAndUpdate(helm.east(2), Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) space.getBlockEntity(helm.east(2))).setItem(0, new ItemStack(Items.DIAMOND, 17));
        pilot.teleportTo(space, helm.getX() + .5, helm.getY(), helm.getZ() + 1.5, 180, 0);
        var tier = ShipCoreBlockEntity.class.getDeclaredField("navigationTier");
        tier.setAccessible(true);
        tier.setInt(core, 2); // Calibration with a schematic has its own tests; Mars needs tier 2.
        refuel(core);
        pad = deck.offset(2, 1, 2);
        NativeRocket.assemble(space, pad);

        var found = StationLink.of(core).orElseThrow(() -> new IllegalStateException("The helm does not find its station"));
        require(found.id() == id && found.orbiting() == 0, "Wrong station under the helm: " + found);
        proof.put("station", id);
        proof.put("helm", helm.asLong());
        proof.put("energyAtStart", core.energy());
    }

    /** A helm on the ground must not start a space voyage. */
    private void refuseOnTheGround(ServerLevel ground) {
        var pos = pilot.blockPosition().above(4);
        var before = ground.getBlockState(pos);
        ground.setBlockAndUpdate(pos, Starbridge.SHIP_CORE.get().defaultBlockState());
        var core = (ShipCoreBlockEntity) ground.getBlockEntity(pos);
        core.setOwner(CAPTAIN);
        String refusal = "";
        try {
            Voyages.depart(pilot, core, "moon", true);
        } catch (RuntimeException expected) {
            refusal = expected.getMessage();
        }
        ground.setBlockAndUpdate(pos, before);
        proof.put("groundRefusal", refusal);
        require("nav.starbridge.state.station".equals(refusal), "A helm on the ground answered: " + refusal);
    }

    private void survey(MinecraftServer server, int age) throws Exception {
        if (age % 12 != 0) return;
        var job = surveyJob();
        var at = SITES[site];
        if (job != null && (int) field(job, "x") == at[0] && (int) field(job, "z") == at[1]) {
            if ((boolean) field(job, "lastClear")) {
                proof.put(target + "Chart", at);
                energyBefore = core().energy();
                var ports = OriginalStarMap.ports(server);
                fare = Voyages.fare(core(), Voyages.origin(core()), ports.get(target));
                send(OrbitWire.Action.LAND);
                next(Step.LAND, server);
                return;
            }
            if ((boolean) field(job, "finished")) nextSite(String.valueOf(field(job, "result")));
        }
        send(OrbitWire.Action.SURVEY);
    }

    /** What a launched station module does on reaching orbit, without the module's own blocks. */
    private static Object newStation() throws Exception {
        var loader = LegacyContract.retrofitGameLoader();
        Object manager = LegacyContract.invoke(LegacyApis.SPACE_MANAGER, null);
        Object station = loader.loadClass("zmaster587.advancedRocketry.stations.SpaceObject").getConstructor().newInstance();
        NativeRocket.call(manager, "registerSpaceObject", station, -1);
        NativeRocket.call(station, "onModuleUnpack", loader.loadClass("zmaster587.advancedRocketry.util.StorageChunk").getConstructor().newInstance());
        NativeRocket.call(manager, "moveStationToBody", station, 0);
        return station;
    }

    /** A second station, saved in orbit of a world no mod provides; the next start has to bring it home. */
    private void leaveStranded() throws Exception {
        Object station = newStation();
        StationLink.enterOrbit(station, SavedStation.NO_WORLD);
        require((int) LegacyContract.invoke(LegacyApis.STATION_ORBITING, station) == SavedStation.NO_WORLD, "The second station did not leave the Earth");
        proof.put("strandedStation", LegacyContract.invoke(LegacyApis.STATION_ID, station));
    }

    /** Confirming scans the site again and may find a creature or a rocket there; the pilot then picks another one. */
    private boolean refusedOnConfirm() throws Exception {
        var job = surveyJob();
        require(job != null, "The landing was dropped without an answer: " + status());
        if (!(boolean) field(job, "finished") || (boolean) field(job, "lastClear")) return false;
        nextSite("confirming " + field(job, "result"));
        return true;
    }

    private void nextSite(String refusal) {
        proof.merge(target + "Refused", refusal + "@" + SITES[site][0] + "," + SITES[site][1], (a, b) -> a + " " + b);
        require(++site < SITES.length, "No clear landing site on " + target + ": " + proof.get(target + "Refused"));
    }

    private void arrived(MinecraftServer server) {
        var port = OriginalStarMap.ports(server).get(target);
        int world = CelestialPort.legacyId(port.dimension()).orElseThrow();
        var station = StationLink.of(core()).orElseThrow();
        require(station.orbiting() == world, "The station orbits " + station.orbiting() + " after flying to " + target);
        require(Voyages.origin(core()).key().equals(target), "The star map still starts from " + Voyages.origin(core()).key());
        require(energyBefore - core().energy() == fare, "Charged " + (energyBefore - core().energy()) + " FE instead of " + fare);
        var landing = RocketRouting.site(server, station.id(), world);
        require(landing != null, "No rocket landing site was stored for " + target);
        var ground = server.getLevel(port.dimension());
        var middle = target.equals("home") ? ground.getSharedSpawnPos() : BlockPos.ZERO;
        require(landing.getX() == middle.getX() + SITES[site][0] && landing.getZ() == middle.getZ() + SITES[site][1],
                "Landing site " + landing + " is not where the chart was clicked");
        require(restsOn(ground, landing), "The landing site is not on the ground: " + landing);
        var chest = (ChestBlockEntity) space.getBlockEntity(helm.east(2));
        require(core().getBlockPos().equals(helm) && atHelm(), "The voyage moved the helm or its pilot: " + pilot.position());
        require(chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 17, "Station cargo changed");
        proof.put(target + "World", world);
        proof.put(target + "Site", landing.asLong());
        proof.put(target + "SiteText", landing.toShortString());
        proof.put(target + "Fare", fare);
    }

    /** The survey reports the highest ground under a rocket's footprint: solid somewhere below that level, clear above it. */
    private static boolean restsOn(ServerLevel ground, BlockPos landing) {
        boolean supported = false;
        for (var at : BlockPos.betweenClosed(landing.offset(-3, 0, -3), landing.offset(3, 0, 3))) {
            if (!ground.getBlockState(at).getCollisionShape(ground, at).isEmpty()) return false;
            supported |= !ground.getBlockState(at.below()).getCollisionShape(ground, at.below()).isEmpty();
        }
        return supported;
    }

    private void chip(MinecraftServer server) throws Exception {
        var parked = space.getEntity(rocket);
        require(parked != null, "The parked rocket is gone");
        int world = (int) proof.get(target + "World");
        var landing = BlockPos.of((long) proof.get(target + "Site"));
        var chip = NativeRocket.chipSite(parked, world);
        require(chip != null && chip[0] == landing.getX() + .5 && chip[1] == landing.getY() && chip[2] == landing.getZ() + .5,
                "The parked rocket's chip holds " + java.util.Arrays.toString(chip) + " instead of " + landing);
        landedBefore.clear();
        for (var level : server.getAllLevels())
            if (level != space) for (var old : NativeRocket.in(level)) landedBefore.add(old.getUUID());
        NativeRocket.board(parked, pilot);
    }

    /** Advanced Rocketry flies the rocket down by itself; it must stop at the site from the chart. */
    private boolean descended(MinecraftServer server) throws Exception {
        var ground = server.getLevel(OriginalStarMap.ports(server).get(target).dimension());
        var landing = BlockPos.of((long) proof.get(target + "Site"));
        for (var level : server.getAllLevels()) {
            require(level == space || level == ground || flown(level) == null, "The rocket for " + target + " went to " + level.dimension().location());
        }
        var landed = flown(ground);
        if (landed == null || NativeRocket.flying(landed) || pilot.getVehicle() != landed) return false;
        proof.put(target + "RocketLandedAt", landed.position().toString());
        require(Math.abs(landed.getX() - landing.getX() - .5) < 2 && Math.abs(landed.getZ() - landing.getZ() - .5) < 2
                && landed.getY() < landing.getY() + 2 && landed.getY() > landing.getY() - 10,
                "The rocket landed at " + landed.position() + " instead of " + landing);
        NativeRocket.refuel(landed);
        NativeRocket.launch(landed);
        return true;
    }

    /** The same rocket, with the same chip, must come to rest on the station's deck. */
    private boolean ascended(MinecraftServer server) throws Exception {
        var ground = server.getLevel(OriginalStarMap.ports(server).get(target).dimension());
        var rockets = NativeRocket.in(space);
        if (rockets.isEmpty() || NativeRocket.flying(rockets.get(0)) || pilot.getVehicle() != rockets.get(0)) return false;
        var back = rockets.get(0);
        proof.put(target + "RocketBackAt", back.position().toString());
        require(rockets.size() == 1 && flown(ground) == null, "The rocket was duplicated on its way back from " + target);
        require(Math.abs(back.getX() - helm.getX() - 4) <= DECK && Math.abs(back.getZ() - helm.getZ() - 4) <= DECK
                && Math.abs(back.getY() - helm.getY()) < 4, "The rocket came back to " + back.position() + ", not to the deck");
        rocket = back.getUUID();
        NativeRocket.refuel(back);
        pilot.stopRiding();
        return true;
    }

    private boolean atHelm() {
        return pilot.level() == space && pilot.blockPosition().equals(helm.south());
    }

    /** The rocket of this leg in {@code level}, or null; a change of world may give it another entity ID. */
    private Entity flown(ServerLevel level) {
        return NativeRocket.in(level).stream().filter(entity -> !landedBefore.contains(entity.getUUID())).findFirst().orElse(null);
    }

    /** Sends what the helm screen sends, through the same server handler. */
    private void send(OrbitWire.Action action) throws ReflectiveOperationException {
        var control = OrbitModule.class.getDeclaredMethod("control", ServerPlayer.class, OrbitWire.Control.class);
        control.setAccessible(true);
        control.invoke(null, pilot, new OrbitWire.Control(ship, action, 0, 0, 0, SITES[site][0], SITES[site][1]));
    }

    private Object surveyJob() throws ReflectiveOperationException {
        var jobs = Class.forName("dev.starbridge.orbit.LandingControl").getDeclaredField("jobs");
        jobs.setAccessible(true);
        return ((Map<?, ?>) jobs.get(null)).get(ship);
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
}
