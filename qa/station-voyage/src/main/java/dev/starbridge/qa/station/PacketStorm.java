package dev.starbridge.qa.station;

import com.google.gson.JsonParser;
import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.orbit.OrbitWire;
import dev.starbridge.orbit.OrbitalFlight;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.station.StationLink;
import dev.starbridge.voyage.NavigationCalibration;
import dev.starbridge.voyage.VoyageNetwork;
import dev.starbridge.voyage.Voyages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import static dev.starbridge.qa.station.NativeRocket.require;

/**
 * Three players press everything at three helms at once, in an order no script would think of, on two stations.
 * Nothing may throw out of a packet handler or break the helms' books. Then the server stops in the middle of a
 * voyage, and {@link #resume} carries on from the save.
 */
final class PacketStorm {
    private static final int TICKS = 2_400, STORM_TICKS = 300, CALM_TICKS = 500, ACTIONS = 6;
    private static final Path STORM = Path.of("station-voyage-storm.json");

    private record Voyage(String to, int energy) {}

    private final Map<String, Object> proof;
    private final Map<String, Integer> broken = new TreeMap<>(), refused = new TreeMap<>();
    private final Map<UUID, Voyage> flying = new HashMap<>();
    private final Set<UUID> lost = new HashSet<>();
    private final List<ServerPlayer> crew = new ArrayList<>();
    private final List<BlockPos> helms = new ArrayList<>();
    private final Random random = new Random(20270101);
    private List<String> ports;
    private ServerLevel space;
    private TestStation station;
    private final Map<BlockPos, Integer> sites = new HashMap<>();
    private int began = -1, arrivals, departures;
    private long slowest;

    PacketStorm(Map<String, Object> proof) { this.proof = proof; }

    boolean storm(MinecraftServer server) throws Exception {
        int now = server.getTickCount();
        if (began < 0) {
            build(server);
            began = now;
        }
        players(server);
        int age = now - began;
        if (age < 60) return false;
        if (age < TICKS) {
            books(server);
            long start = System.nanoTime();
            // Undisturbed in between, or nothing would ever land.
            if (age % (STORM_TICKS + CALM_TICKS) < STORM_TICKS) for (int i = 0; i < ACTIONS; i++) act(server);
            else if (age % 12 == 0) finish(server);
            slowest = Math.max(slowest, System.nanoTime() - start);
            remember(server);
            return false;
        }
        var captain = crew.get(0);
        if (age == TICKS) {
            captain.setGameMode(GameType.SURVIVAL);
            board(captain, station.helm());
            for (var id : List.copyOf(legs(server).keySet())) OrbitModule.complete(server, (UUID) id);
            flying.clear();
            orbit(core(station.helm()), "home");
            TestStation.charge(core(station.helm()));
            return false;
        }
        if (age < TICKS + 40) return false;
        if (age == TICKS + 40) {
            select(captain, core(station.helm()).id());
            VoyageNetwork.open(captain, core(station.helm()));
            Voyages.depart(captain, core(station.helm()), "mars", true);
        }
        if (age < TICKS + 140) return false;
        crew.forEach(player -> player.setInvulnerable(false));
        var status = OrbitModule.status(core(station.helm()));
        proof.put("helm", station.helm().asLong());
        proof.put("distance", status.get("distance"));
        proof.put("energy", core(station.helm()).energy());
        proof.put("departures", departures);
        proof.put("arrivals", arrivals);
        proof.put("slowestActionsMillis", slowest / 1_000_000);
        proof.put("refused", refused);
        proof.put("broken", broken);
        require(departures > 20 && arrivals > 3, "Too little happened: " + departures + " departures, " + arrivals + " arrivals");
        require(broken.isEmpty(), "Broken: " + broken);
        return true;
    }

    /** The second start: the voyage waits for its captain where it stopped, and can be finished. */
    boolean resume(MinecraftServer server) throws Exception {
        var saved = JsonParser.parseString(Files.readString(STORM)).getAsJsonObject();
        var helm = BlockPos.of(saved.get("helm").getAsLong());
        int now = server.getTickCount();
        if (began < 0) {
            space = TestStation.space(server);
            crew.add(CrewVoyage.join(server, "StationCaptain"));
            began = now;
        }
        players(server);
        var captain = crew.get(0);
        int age = now - began;
        if (age < 60) return false;
        var core = core(helm);
        if (age == 60) {
            proof.put("captainAt", captain.level().dimension().location() + " " + captain.blockPosition().toShortString());
            var status = OrbitModule.status(core);
            proof.put("waiting", status.toString());
            require(Boolean.TRUE.equals(status.get("active")) && Boolean.TRUE.equals(status.get("paused")), "The voyage does not wait: " + status);
            require(Math.abs((double) status.get("distance") - saved.get("distance").getAsDouble()) < 200,
                    "The voyage stopped at " + saved.get("distance") + " and came back at " + status.get("distance"));
            // The ship flew on for a tick or two after the record was written.
            int spent = saved.get("energy").getAsInt() - core.energy();
            require(spent >= 0 && spent <= 20, "Energy " + saved.get("energy") + " came back as " + core.energy());
            click(captain, helm);
            require(Boolean.FALSE.equals(OrbitModule.status(core).get("paused")), "Opening the helm does not resume the voyage");
            near(legs(server).get(core.id()));
            return false;
        }
        if (OrbitModule.active(core)) {
            require(age < 1_200, "No arrival: " + OrbitModule.status(core));
            if (age % 12 == 0) land(captain, helm);
            return false;
        }
        proof.put("arrived", Voyages.origin(core).key());
        require("mars".equals(proof.get("arrived")), "The voyage ended at " + proof.get("arrived"));
        return true;
    }

    /** Brings one voyage after another to its end the way a player does; one player may be the captain of several. */
    private void finish(MinecraftServer server) throws Exception {
        for (var at : helms) {
            if (!(space.getBlockEntity(at) instanceof ShipCoreBlockEntity core)) continue;
            Object leg = legs(server).get(core.id());
            if (leg == null) continue;
            var captain = server.getPlayerList().getPlayer((UUID) StationFlight.field(leg, "captain"));
            if (captain.isSpectator()) captain.setGameMode(GameType.SURVIVAL);
            if (!OrbitModule.aboard(captain, core)) board(captain, at);
            var status = OrbitModule.status(core);
            boolean there = Boolean.TRUE.equals(status.get("approach")), paused = Boolean.TRUE.equals(status.get("paused"));
            if (!there || paused || core.energy() < 1_000_000) {
                energy(core, 2_000_000);
                if (!there) near(leg);
                click(captain, at);
            } else attempt("landing", () -> land(captain, at));
            if (server.getTickCount() % 5 == 0) Starbridge.LOGGER.info("PACKET_STORM_LANDING {} {}", at.toShortString(), status);
            return;
        }
    }

    private void land(ServerPlayer captain, BlockPos helm) throws Exception {
        var core = core(helm);
        int site = sites.getOrDefault(helm, 0);
        var at = StationFlight.SITES[site];
        if ((double) OrbitModule.status(core).get("speed") > 0) {
            StationFlight.send(captain, core.id(), OrbitWire.Action.BRAKE, at);
            return;
        }
        var job = StationFlight.surveyJob(core.id());
        boolean mine = job != null && (int) StationFlight.field(job, "x") == at[0];
        if (mine && (boolean) StationFlight.field(job, "lastClear")) StationFlight.send(captain, core.id(), OrbitWire.Action.LAND, at);
        else {
            if (mine && (boolean) StationFlight.field(job, "finished")) sites.put(helm, site = (site + 1) % StationFlight.SITES.length);
            StationFlight.send(captain, core.id(), OrbitWire.Action.SURVEY, StationFlight.SITES[site]);
        }
    }

    private void build(MinecraftServer server) throws Exception {
        space = TestStation.space(server);
        for (String name : List.of("StationCaptain", "StationMate", "StationOperator")) crew.add(CrewVoyage.join(server, name));
        server.getPlayerList().op(crew.get(2).getGameProfile());
        station = TestStation.build(space, crew.get(0).getUUID(), TestStation.register());
        var other = TestStation.build(space, crew.get(1).getUUID(), TestStation.register());
        var second = station.helm().south(3);
        place(second, crew.get(1).getUUID());
        helms.addAll(List.of(station.helm(), second, other.helm()));
        for (var player : crew) {
            player.setInvulnerable(true);
            board(player, station.helm());
        }
        ports = new ArrayList<>(OriginalStarMap.ports(server).keySet());
    }

    private void place(BlockPos at, UUID owner) throws Exception {
        space.setBlockAndUpdate(at, Starbridge.SHIP_CORE.get().defaultBlockState());
        var helm = (ShipCoreBlockEntity) space.getBlockEntity(at);
        helm.setOwner(owner);
        helm.register();
        var tier = ShipCoreBlockEntity.class.getDeclaredField("navigationTier");
        tier.setAccessible(true);
        tier.setInt(helm, 2);
        TestStation.charge(helm);
    }

    private void players(MinecraftServer server) {
        for (var player : List.copyOf(server.getPlayerList().getPlayers())) {
            player.hasChangedDimension();
            player.serverLevel().getChunkSource().move(player);
            player.doTick();
        }
    }

    private void remember(MinecraftServer server) throws Exception {
        for (var entry : legs(server).entrySet()) {
            var core = CoreRegistry.find((UUID) entry.getKey()).orElse(null);
            if (core != null && flying.put(core.id(), new Voyage((String) StationFlight.field(entry.getValue(), "to"), core.energy())) == null)
                departures++;
        }
    }

    /** What has to hold between two ticks, whatever was pressed. */
    private void books(MinecraftServer server) throws Exception {
        var legs = legs(server);
        for (var at : helms) {
            if (!(space.getBlockEntity(at) instanceof ShipCoreBlockEntity core)) continue;
            int capacity = (int) core.status().get("capacity");
            if (core.energy() < 0 || core.energy() > capacity) fault("energy " + core.energy() + " of " + capacity);
            Object leg = legs.get(core.id());
            var before = leg == null ? flying.remove(core.id()) : null;
            if (leg != null) {
                var pose = (OrbitalFlight.Pose) StationFlight.field(leg, "pose");
                if (!Double.isFinite(pose.position().length()) || !Double.isFinite(pose.velocity().length())) fault("pose " + pose);
            } else if (before != null) {
                arrivals++;
                // Energy, orbit and helm change only between ticks here, so the fare is all that may be missing.
                var here = Voyages.origin(core);
                if (here == null || !here.key().equals(before.to())) fault("a voyage ended somewhere else");
                if (core.energy() >= before.energy()) fault("a voyage was free");
            }
        }
        if (server.getTickCount() % 40 != 0) return;
        // A helm nobody is near is not registered; its voyage waits. Only one without a block is lost.
        for (Object id : legs.keySet()) {
            if (helms.stream().anyMatch(at -> space.getBlockEntity(at) instanceof ShipCoreBlockEntity core && core.id().equals(id))) continue;
            // The mod looks once a second, so a helm broken just now still has its voyage.
            if (!lost.add((UUID) id)) fault("a voyage without a helm");
        }
    }

    private void act(MinecraftServer server) throws Exception {
        int seat = random.nextInt(crew.size());
        var player = crew.get(seat);
        var at = helms.get(random.nextInt(helms.size()));
        if (!(space.getBlockEntity(at) instanceof ShipCoreBlockEntity core)) return;
        switch (random.nextInt(24)) {
            case 0, 1 -> click(player, at);
            case 2, 3, 4, 5, 6, 7 -> {
                var actions = OrbitWire.Action.values();
                var spot = StationFlight.SITES[random.nextInt(2)];
                boolean wild = random.nextInt(10) == 0;
                attempt("helm", () -> method(OrbitModule.class, "control").invoke(null, player, new OrbitWire.Control(core.id(),
                        actions[random.nextInt(actions.length)], wild ? random.nextInt() : random.nextInt(3) - 1, random.nextInt(3) - 1,
                        random.nextInt(3) - 1, wild ? random.nextInt() : spot[0], wild ? random.nextInt() : spot[1])));
            }
            case 8, 9, 10, 11 -> chart(player, core);
            case 12 -> attempt("calibrate", () -> {
                var examples = dev.starbridge.compat.galacticraft.OriginalNavigationTech.examples();
                var sample = examples.get(random.nextInt(examples.size()));
                NavigationCalibration.apply(player, core, port(), new NavigationCalibration.Choice(sample.item(), random.nextInt(4), random.nextInt(50) - 5));
            });
            case 13, 14, 15 -> { // Fly most of the way in one step, or arrivals would be rare.
                Object leg = legs(server).get(core.id());
                if (leg != null) near(leg);
            }
            case 16 -> energy(core, random.nextInt(3) == 0 ? random.nextInt(200_000) : 2_000_000);
            case 17 -> board(player, helms.get(random.nextInt(helms.size())));
            case 18 -> { if (random.nextInt(4) == 0) player.teleportTo(space, at.getX() + 40, at.getY(), at.getZ() + 40, 0, 0); }
            case 19 -> {
                if (random.nextInt(8) != 0) return;
                player.setInvulnerable(false);
                CrewVoyage.leave(server, player);
                server.getPlayerList().deop(player.getGameProfile());
                var back = CrewVoyage.join(server, player.getScoreboardName());
                if (seat == 2) server.getPlayerList().op(back.getGameProfile());
                back.setInvulnerable(true);
                crew.set(seat, back);
                board(back, at);
            }
            case 20 -> attempt("remote", () -> {
                if (random.nextBoolean()) core.setAgentAllowed(true);
                switch (random.nextInt(4)) {
                    case 0 -> Voyages.departRemote(core, port());
                    case 1 -> core.stopFromAgent();
                    case 2 -> core.holdFromComputer(random.nextInt(3));
                    default -> OrbitModule.remoteAutopilot(core, random.nextBoolean());
                }
            });
            case 21 -> {
                if (random.nextInt(6) != 0 || at.equals(station.helm())) return;
                flying.remove(core.id());
                space.destroyBlock(at, false);
                place(at, crew.get(1).getUUID());
            }
            case 22 -> player.setGameMode(random.nextInt(4) == 0 ? GameType.SPECTATOR : random.nextBoolean() ? GameType.CREATIVE : GameType.SURVIVAL);
            default -> attempt("status", () -> {
                core.status();
                Voyages.chart(core);
            });
        }
    }

    private void chart(ServerPlayer player, ShipCoreBlockEntity core) {
        attempt("chart", () -> {
            select(player, core.id());
            if (!(boolean) method(VoyageNetwork.class, "permitted").invoke(null, player, core)) return;
            var input = Arrays.stream(VoyageNetwork.class.getDeclaredClasses()).filter(c -> c.getSimpleName().equals("Input")).findFirst().orElseThrow();
            var make = input.getDeclaredConstructors()[0];
            make.setAccessible(true);
            var actions = VoyageNetwork.Action.values();
            var action = random.nextInt(3) > 0 ? VoyageNetwork.Action.CRUISE : actions[random.nextInt(actions.length)];
            method(VoyageNetwork.class, "act").invoke(null, player, core, make.newInstance(core.id(), action, port(), random.nextInt(12) - 3));
        });
    }

    private String port() {
        int pick = random.nextInt(10);
        return pick == 0 ? "no such world" : pick < 8 ? List.of("home", "moon", "mars").get(pick % 3) : ports.get(random.nextInt(ports.size()));
    }

    private interface Press { void run() throws Exception; }

    private void attempt(String what, Press press) {
        try {
            press.run();
        } catch (Throwable thrown) {
            var cause = thrown instanceof InvocationTargetException wrapped ? wrapped.getCause() : thrown;
            // Computers and the agent's server catch these and pass the message on.
            if (what.equals("remote") && (cause instanceof IllegalStateException || cause instanceof IllegalArgumentException
                    || cause instanceof dev.starbridge.compat.vs.VsShipBackend.BackendException))
                refused.merge(String.valueOf(cause.getMessage()), 1, Integer::sum);
            else {
                if (broken.size() < 5) Starbridge.LOGGER.error("PACKET_STORM {}", what, cause);
                fault(what + ": " + cause);
            }
        }
    }

    private void fault(String what) { broken.merge(what, 1, Integer::sum); }

    private void click(ServerPlayer player, BlockPos at) {
        attempt("click", () -> space.getBlockState(at).use(space, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    /** Puts the ship at rest where it may enter its target's orbit. */
    private static void near(Object leg) throws Exception {
        var pose = leg.getClass().getDeclaredField("pose");
        pose.setAccessible(true);
        var to = (String) StationFlight.field(leg, "to");
        var outside = OrbitalFlight.launch(to, (String) StationFlight.field(leg, "from"));
        var body = OrbitalFlight.body(to);
        var inside = body.add(outside.position().subtract(body).normalized().multiply(OrbitalFlight.ENTRY - 30));
        pose.set(leg, new OrbitalFlight.Pose(inside, outside.velocity(), outside.yaw(), outside.pitch()));
    }

    private void board(ServerPlayer player, BlockPos helm) {
        player.stopRiding();
        player.teleportTo(space, helm.getX() + .5, helm.getY(), helm.getZ() + 1.5, 180, 0);
    }

    private static void energy(ShipCoreBlockEntity core, int amount) {
        var store = core.getCapability(ForgeCapabilities.ENERGY).resolve().orElseThrow();
        store.extractEnergy(store.getEnergyStored(), false);
        while (store.getEnergyStored() < amount && store.receiveEnergy(amount - store.getEnergyStored(), false) > 0) { /* until there */ }
    }

    private static void orbit(ShipCoreBlockEntity core, String port) throws ReflectiveOperationException {
        StationLink.enterOrbit(StationLink.of(core).orElseThrow().handle(),
                CelestialPort.legacyId(OriginalStarMap.ports(((ServerLevel) core.getLevel()).getServer()).get(port).dimension()).orElse(0));
    }

    private static void select(ServerPlayer player, UUID core) { player.getPersistentData().putUUID("starbridge:selected_core", core); }

    private ShipCoreBlockEntity core(BlockPos at) {
        if (space.getBlockEntity(at) instanceof ShipCoreBlockEntity core) return core;
        throw new IllegalStateException("No helm at " + at);
    }

    private static Map<?, ?> legs(MinecraftServer server) throws Exception {
        return (Map<?, ?>) StationFlight.field(method(Class.forName("dev.starbridge.orbit.OrbitLedger"), "get").invoke(null, server), "legs");
    }

    private static Method method(Class<?> type, String name) {
        var method = Arrays.stream(type.getDeclaredMethods()).filter(m -> m.getName().equals(name)).findFirst().orElseThrow();
        method.setAccessible(true);
        return method;
    }
}
