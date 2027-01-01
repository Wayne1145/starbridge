package dev.starbridge.orbit;

import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.rocketry.OriginalShipyard;
import dev.starbridge.compat.vs.VsShipBackend.StorageBounds;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.station.StationLink;
import dev.starbridge.station.StationVoyage;
import dev.starbridge.voyage.DriveEconomy;
import dev.starbridge.voyage.Voyages;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The orbital pose belongs to the server. Crew and cargo remain in a fixed, ticking block cabin.
 */
public final class OrbitModule {
    private static final Map<UUID, Console> consoles = new HashMap<>();
    private static final Map<UUID, HullSurvey> surveys = new HashMap<>();
    private static final Map<UUID, OrbitWire.Hull> hulls = new HashMap<>();

    private static final class Console {
        final UUID player;
        final Set<UUID> sentHulls = new HashSet<>();
        boolean manual;
        long lastInput = -100, lastButton = -100, lastSurvey = -100;
        dev.starbridge.flight.Vec3d goAround;
        OrbitalFlight.Controls input = OrbitalFlight.Controls.NEUTRAL;
        String notice = "";

        Console(UUID player, boolean manual) {
            this.player = player;
            this.manual = manual;
        }
    }

    private OrbitModule() {}

    /** {@code /gamerule starbridgeOrbitEvents false} turns off debris, faults and distress beacons. */
    public static net.minecraft.world.level.GameRules.Key<net.minecraft.world.level.GameRules.BooleanValue> ORBIT_EVENTS;

    public static void register(IEventBus bus) {
        ORBIT_EVENTS = net.minecraft.world.level.GameRules.register("starbridgeOrbitEvents",
                net.minecraft.world.level.GameRules.Category.MISC, net.minecraft.world.level.GameRules.BooleanValue.create(true));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> { if (e.phase == TickEvent.Phase.END) ShipRatings.tick(e.getServer()); });
        OrbitWire.register();
        CrewWatch.register();
        OrbitSpace.register();
        MinecraftForge.EVENT_BUS.addListener(OrbitModule::tick);
        MinecraftForge.EVENT_BUS.addListener(
                (PlayerEvent.PlayerLoggedOutEvent e) ->
                        consoles.values().removeIf(c -> c.player.equals(e.getEntity().getUUID())));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> LandingControl.clear());
        MinecraftForge.EVENT_BUS.addListener(
                (ServerStoppedEvent e) -> {
                    consoles.clear();
                    surveys.clear();
                    ShipRatings.clear();
                    DEBRIS.clear();
                    hulls.clear();
                    CabinChunks.clear();
                });
    }

    public static void bindCabin(ShipCoreBlockEntity core, BlockPos min, BlockPos max) {
        var level = level(core);
        var bounds =
                new StorageBounds(
                        min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        HullSurvey.validate(bounds);
        if (!inside(bounds, core.getBlockPos()))
            throw new IllegalArgumentException("Core must be inside its cabin");
        var ledger = OrbitLedger.get(level.getServer());
        ledger.cabins.put(
                core.id(),
                new OrbitLedger.Cabin(
                        level.dimension().location().toString(),
                        core.getBlockPos(),
                        min.immutable(),
                        max.immutable()));
        ledger.setDirty();
    }

    private static boolean inside(StorageBounds b, BlockPos p) {
        return p.getX() >= b.minX()
                && p.getX() <= b.maxX()
                && p.getY() >= b.minY()
                && p.getY() <= b.maxY()
                && p.getZ() >= b.minZ()
                && p.getZ() <= b.maxZ();
    }

    public static Optional<StorageBounds> cabinBounds(ShipCoreBlockEntity core) {
        var original = OriginalShipyard.cabinBounds(core);
        if (original.isPresent()) return original;
        var cabin = OrbitLedger.get(level(core).getServer()).cabins.get(core.id());
        return cabin != null && cabin.matches(core)
                ? Optional.of(cabin.bounds())
                : Optional.empty();
    }

    /**
     * The area a landing site must keep clear: the whole cabin for a ship that lands, an Advanced
     * Rocketry rocket for a station, which stays in orbit and sends rockets down instead.
     */
    public static StorageBounds landingFootprint(ShipCoreBlockEntity core) {
        if (StationLink.onStation(core)) return StationLink.ROCKET_FOOTPRINT;
        return cabinBounds(core).orElseThrow(() -> new IllegalStateException("orbit.starbridge.board"));
    }

    private static ServerLevel level(ShipCoreBlockEntity core) {
        if (!(core.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread())
            throw new IllegalStateException("A live server cabin is required");
        return level;
    }

    public static boolean aboard(ServerPlayer player, ShipCoreBlockEntity core) {
        if (core.getLevel() != player.level()
                || !core.loadedForControl()
                || player.isSpectator()
                || !player.isAlive()) return false;
        var bounds = cabinBounds(core);
        if (bounds.isEmpty()) return false;
        // Include the two blocks of headroom above a deck, e.g. jumping and walking down a stair
        // between decks.
        var b = bounds.get();
        var feet = player.blockPosition();
        if (inside(b, feet)) return true;
        for (int i = 1; i <= 2; i++) {
            var floor = feet.below(i);
            if (inside(b, floor)
                    && !player.level()
                            .getBlockState(floor)
                            .getCollisionShape(player.level(), floor)
                            .isEmpty()) return true;
        }
        return false;
    }

    private static void requirePilot(ServerPlayer player, ShipCoreBlockEntity core) {
        if (!core.authorized(player) || !aboard(player, core))
            throw new IllegalStateException("orbit.starbridge.board");
    }

    private static OrbitLedger.Leg leg(ShipCoreBlockEntity core) {
        return OrbitLedger.get(level(core).getServer()).legs.get(core.id());
    }

    public static boolean active(ShipCoreBlockEntity core) {
        return leg(core) != null;
    }

    /** A landing site is being surveyed, confirmed or held for this ship. */
    public static boolean landingPending(UUID id) {
        return LandingControl.pending(id);
    }

    public static boolean manualClaimed(ShipCoreBlockEntity core) {
        var console = consoles.get(core.id());
        return console != null && console.manual;
    }

    public static boolean manualPilot(ShipCoreBlockEntity core) {
        return manualClaimed(core);
    }

    public static Map<String, Object> status(ShipCoreBlockEntity core) {
        var flight = leg(core);
        if (flight == null) return Map.of("active", false);
        var position = flight.pose.position();
        var target = OrbitalFlight.body(flight.to);
        return Map.ofEntries(
                Map.entry("active", true),
                Map.entry("source", flight.from),
                Map.entry("target", flight.to),
                Map.entry("cruise", flight.cruise),
                Map.entry("x", position.x()),
                Map.entry("y", position.y()),
                Map.entry("z", position.z()),
                Map.entry("speed", flight.pose.velocity().length()),
                Map.entry("distance", position.subtract(target).length()),
                Map.entry("approach", OrbitalFlight.canEnter(flight.pose, target)),
                Map.entry("protectedFE", flight.reserve),
                Map.entry("orderSource", flight.suspended ? "none" : flight.issuer.station().name().toLowerCase(java.util.Locale.ROOT)),
                Map.entry("orderComputer", flight.suspended ? -1 : flight.issuer.computer()),
                Map.entry("manual", manualClaimed(core)),
                Map.entry("paused", flight.suspended));
    }

    /** Energy this ship keeps locked while flying {@code from} to {@code target}, at its latest rating. */
    public static int protectedEnergy(ShipCoreBlockEntity core, CelestialPort from, CelestialPort target) {
        return protectedEnergy(from, target, ShipRatings.last(core).map(ShipRating::costFactor).orElse(1.0));
    }

    /** Fare, return reserve and one braking run, held back for the whole flight. */
    private static int protectedEnergy(CelestialPort from, CelestialPort target, double costFactor) {
        return DriveEconomy.protectedEnergy(from.fareTo(target), target.fare(), target.key().equals("home"), costFactor);
    }

    /** Energy a ship with this cost factor needs to launch from {@code from} to {@code target}. */
    public static int requiredEnergy(CelestialPort from, CelestialPort target, double costFactor) {
        return DriveEconomy.launchEnergy(from.fareTo(target), target.fare(), target.key().equals("home"), costFactor);
    }

    /** Uses the ship's latest rating, or the base price before it has been measured. */
    public static int requiredEnergy(ShipCoreBlockEntity core, CelestialPort from, CelestialPort target) {
        return requiredEnergy(from, target, ShipRatings.last(core).map(ShipRating::costFactor).orElse(1.0));
    }

    public static void start(
            ServerPlayer player,
            ShipCoreBlockEntity core,
            String from,
            String target,
            boolean automatic) {
        begin(player, core, from, target, automatic);
    }

    public static void begin(
            ServerPlayer player,
            ShipCoreBlockEntity core,
            String from,
            String target,
            boolean automatic) {
        begin(player, core, from, target, automatic, HelmIssuer.HELM);
    }

    public static void begin(ServerPlayer player, ShipCoreBlockEntity core, String from, String target,
            boolean automatic, HelmIssuer issuer) {
        begin(player, core, from, target, automatic, issuer,
                ShipRatings.request(core).orElseThrow(() -> new IllegalStateException("orbit.starbridge.measuring")));
    }

    /** Launch with a rating measured beforehand, e.g. on the physical ship before it lifted into its cabin. */
    public static void begin(ServerPlayer player, ShipCoreBlockEntity core, String from, String target,
            boolean automatic, HelmIssuer issuer, ShipRating rating) {
        issuer.requireAuthorized(core);
        requirePilot(player, core);
        var server = level(core).getServer();
        var ledger = OrbitLedger.get(server);
        if (ledger.legs.containsKey(core.id()))
            throw new IllegalStateException("orbit.starbridge.already");
        var chart = OriginalStarMap.ports(server);
        var origin = chart.get(from);
        var destination = chart.get(target);
        if (origin == null
                || destination == null
                || destination.dimension() == null
                || from.equals(target))
            throw new IllegalArgumentException("orbit.starbridge.choose");
        if (DriveEconomy.launchEnergy(origin.fareTo(destination), destination.fare(), destination.key().equals("home"), rating.costFactor()) > rating.capacity())
            throw new IllegalStateException("orbit.starbridge.capacity");
        if (core.energy() < requiredEnergy(origin, destination, rating.costFactor()))
            throw new IllegalStateException("orbit.starbridge.launch_fuel");
        var survey =
                new HullSurvey(
                        cabinBounds(core)
                                .orElseThrow(
                                        () -> new IllegalStateException("orbit.starbridge.board")));
        var flight =
                new OrbitLedger.Leg(
                        core.id(),
                        player.getUUID(),
                        from,
                        target,
                        OrbitalFlight.launch(from, target));
        flight.costFactor = rating.costFactor();
        flight.performance = rating.performance();
        flight.reserve = protectedEnergy(origin, destination, flight.costFactor);
        flight.cruise = automatic;
        // This is a live departure. Opening its display must not replace the issuing device with a returning pilot.
        flight.suspended = false;
        flight.issuer = issuer;
        ledger.legs.put(core.id(), flight);
        ledger.setDirty();
        surveys.put(core.id(), survey);
        core.register();
        open(player, core);
    }

    private static OrbitLedger.Leg supervised(ServerPlayer player, ShipCoreBlockEntity core) {
        requirePilot(player, core);
        var flight = leg(core);
        if (flight == null || !flight.captain.equals(player.getUUID()))
            throw new IllegalStateException("orbit.starbridge.no_pilot");
        if (flight.reserve < 0) {
            var server = level(core).getServer();
            var chart = OriginalStarMap.ports(server);
            var from = chart.get(flight.from);
            var target = chart.get(flight.to);
            if (from == null || target == null)
                throw new IllegalStateException("orbit.starbridge.choose");
            flight.reserve = protectedEnergy(from, target, flight.costFactor);
            OrbitLedger.get(server).setDirty();
        }
        return flight;
    }

    public static void open(ServerPlayer player, ShipCoreBlockEntity core) {
        requirePilot(player, core);
        var left = leg(core);
        if (left != null && !left.captain.equals(player.getUUID())) {
            var server = level(core).getServer();
            var captain = server.getPlayerList().getPlayer(left.captain);
            if (captain == null || !core.authorized(captain) || !aboard(captain, core)) {
                left.captain = player.getUUID();
                OrbitLedger.get(server).setDirty();
            }
        }
        var flight = supervised(player, core);
        if (flight.suspended) flight.issuer = HelmIssuer.HELM;
        flight.suspended = false;
        cabinBounds(core).ifPresent(box -> CabinChunks.occupy(core, level(core), box));
        var console = new Console(player.getUUID(), !flight.cruise);
        consoles.put(core.id(), console);
        if (!surveys.containsKey(core.id()) && !hulls.containsKey(core.id()))
            cabinBounds(core).ifPresent(b -> surveys.put(core.id(), new HullSurvey(b)));
        OrbitWire.send(
                player,
                frame(flight, core, OrbitLedger.get(level(core).getServer()), true, false, ""));
    }

    public static void autopilot(ServerPlayer player, ShipCoreBlockEntity core, boolean enabled) {
        var flight = supervised(player, core);
        mode(flight, enabled, false);
        var console = consoles.get(core.id());
        if (console != null) console.manual = !enabled;
    }

    public static void brake(ServerPlayer player, ShipCoreBlockEntity core) {
        mode(supervised(player, core), false, true);
        var console = consoles.get(core.id());
        if (console != null) console.manual = true;
    }

    private static void mode(OrbitLedger.Leg flight, boolean cruise, boolean brake) {
        flight.issuer = HelmIssuer.HELM;
        flight.cruise = cruise;
        flight.braking = brake;
        flight.suspended = false;
        var console = consoles.get(flight.id);
        if (console != null) {
            console.input = OrbitalFlight.Controls.NEUTRAL;
            console.goAround = null;
            console.notice = "";
        }
    }

    private static OrbitLedger.Leg remote(ShipCoreBlockEntity core) {
        if (manualClaimed(core)) throw new IllegalStateException("orbit.starbridge.human");
        var flight = leg(core);
        if (flight == null) throw new IllegalStateException("orbit.starbridge.no_pilot");
        var captain = level(core).getServer().getPlayerList().getPlayer(flight.captain);
        if (captain == null) throw new IllegalStateException("orbit.starbridge.board");
        var result = supervised(captain, core);
        cabinBounds(core).ifPresent(box -> CabinChunks.occupy(core, level(core), box));
        return result;
    }

    public static void remoteAutopilot(ShipCoreBlockEntity core, boolean cruise) {
        remoteAutopilot(core, cruise, HelmIssuer.AGENT);
    }

    public static void remoteAutopilot(ShipCoreBlockEntity core, boolean cruise, HelmIssuer issuer) {
        issuer.requireAuthorized(core);
        var flight = remote(core);
        mode(flight, cruise, !cruise);
        flight.issuer = issuer;
    }

    public static void remoteBrake(ShipCoreBlockEntity core) {
        remoteAutopilot(core, false, HelmIssuer.AGENT);
    }

    /** A revoked device cannot finish a queued departure or continue to drive the active maneuver. */
    public static void revokeOrder(ShipCoreBlockEntity core, HelmIssuer issuer) {
        var flight = leg(core);
        if (flight == null || !flight.issuer.equals(issuer)) return;
        boolean paused = flight.suspended;
        mode(flight, false, true);
        flight.suspended = paused;
        var console = consoles.get(core.id());
        if (console != null) console.notice = "nav.starbridge.lift.permission";
    }

    static void control(ServerPlayer player, OrbitWire.Control data) {
        var console = consoles.get(data.core());
        if (console == null || !console.player.equals(player.getUUID())) return;
        if (data.action() == OrbitWire.Action.LEAVE) {
            LandingControl.dismiss(data.core());
            consoles.remove(data.core());
            return;
        }
        var core = CoreRegistry.find(data.core()).orElse(null);
        if (core == null) return;
        var server = level(core).getServer();
        var ledger = OrbitLedger.get(server);
        var flight = ledger.legs.get(core.id());
        if (flight == null
                || !flight.captain.equals(player.getUUID())
                || !core.authorized(player)
                || !aboard(player, core)) return;
        long now = server.getTickCount();
        try {
            if (data.action() == OrbitWire.Action.INPUT) {
                var input =
                        new OrbitalFlight.Controls(data.thrust(), data.turn(), data.pitch(), false);
                // The client sends a key release once. It may share a tick with the last thrust
                // packet, so neutral input is never dropped.
                if (console.lastInput == now && !input.equals(OrbitalFlight.Controls.NEUTRAL)) return;
                console.input = input;
                console.lastInput = now;
                if (!input.equals(OrbitalFlight.Controls.NEUTRAL)) {
                    flight.issuer = HelmIssuer.HELM;
                    console.manual = true;
                    console.goAround = null;
                    console.notice = "";
                    flight.cruise = flight.braking = false;
                }
                return;
            }
            if (data.action() == OrbitWire.Action.DISMISS_SURVEY) {
                LandingControl.dismiss(core.id());
                if (LandingControl.SURVEY_TIMEOUT.equals(console.notice)) console.notice = "";
                return;
            }
            if (data.action() == OrbitWire.Action.SURVEY) {
                if (now - console.lastSurvey < 10
                        || !LandingMap.contains(data.approachX(), data.approachZ())) return;
                console.lastSurvey = now;
                LandingControl.select(player, core, flight.to, data.approachX(), data.approachZ());
                return;
            }
            if (console.lastButton == now) return;
            console.lastButton = now;
            switch (data.action()) {
                case CRUISE, MANUAL -> autopilot(
                        player, core, data.action() == OrbitWire.Action.CRUISE);
                case BRAKE -> brake(player, core);
                case LAND -> {
                    if (!OrbitalFlight.canEnter(flight.pose, OrbitalFlight.body(flight.to))) {
                        console.notice = "orbit.starbridge.approach_required";
                        return;
                    }
                    if (!LandingMap.contains(data.approachX(), data.approachZ())) {
                        console.notice = "orbit.starbridge.site";
                        return;
                    }
                    if (LandingControl.confirm(player, core.id(), data.approachX(), data.approachZ())) {
                        console.notice = "";
                    }
                }
                case GO_AROUND -> {
                    LandingControl.dismiss(core.id());
                    mode(flight, false, false);
                    console.manual = true;
                    var body = OrbitalFlight.body(flight.to);
                    var away = flight.pose.position().subtract(body);
                    if (away.length() < 1) away = new dev.starbridge.flight.Vec3d(0, 0, 1);
                    console.goAround =
                            body.add(away.normalized().multiply(OrbitalFlight.ENTRY + 380));
                    console.notice = "orbit.starbridge.going_around";
                }
                default -> {}
            }
        } catch (RuntimeException failure) {
            console.notice = dev.starbridge.voyage.VoyageNetwork.feedbackKey(failure);
        }
    }

    static ServerPlayer seatedPilot(MinecraftServer server, UUID id) {
        var console = consoles.get(id);
        return console == null ? null : server.getPlayerList().getPlayer(console.player);
    }

    static void landingNotice(UUID id, String key) {
        var console = consoles.get(id);
        if (console != null) console.notice = key;
    }

    static boolean finishLanding(MinecraftServer server, ServerPlayer pilot, LandingSurvey site) {
        var core = CoreRegistry.find(site.id).orElse(null);
        var ledger = OrbitLedger.get(server);
        var flight = ledger.legs.get(site.id);
        if (core == null || flight == null || !flight.captain.equals(pilot.getUUID())
                || !core.authorized(pilot) || !aboard(pilot, core)) {
            throw new IllegalStateException("orbit.starbridge.board");
        }
        if (!site.hull.equals(landingFootprint(core))) {
            throw new IllegalStateException("orbit.starbridge.landing_hull_changed");
        }
        if (!OrbitalFlight.canEnter(flight.pose, OrbitalFlight.body(flight.to))) {
            throw new IllegalStateException("orbit.starbridge.approach_required");
        }
        var close = frame(flight, core, ledger, false, true, "");
        if (StationLink.onStation(core))
            StationVoyage.arrive(pilot, core, flight.from, flight.to, flight.costFactor, site.level, site.anchor());
        else Voyages.land(pilot, core, flight.from, flight.to, site.level, site.anchor(), flight.costFactor);
        complete(server, site.id);
        OrbitWire.send(pilot, close);
        return true;
    }

    static boolean hasConsole(UUID id) {
        return consoles.containsKey(id);
    }

    /** The cabin moved into the orbital dimension: keep its machinery loaded and its hull survey current. */
    static void relocated(ShipCoreBlockEntity moved, StorageBounds box) {
        var id = moved.id();
        CabinChunks.release(id);
        if (consoles.containsKey(id)) CabinChunks.occupy(moved, level(moved), box);
        if (surveys.containsKey(id) || !hulls.containsKey(id)) surveys.put(id, new HullSurvey(box));
        landingNotice(id, "orbit.starbridge.entered_space");
    }

    public static void complete(MinecraftServer server, UUID id) {
        var ledger = OrbitLedger.get(server);
        ledger.legs.remove(id);
        // A station keeps its extent: its far end may not be loaded when the helm next asks for it.
        if (CoreRegistry.find(id).filter(StationLink::onStation).isEmpty()) ledger.cabins.remove(id);
        ledger.setDirty();
        LandingControl.dismiss(id);
        consoles.remove(id);
        hulls.remove(id);
        surveys.remove(id);
        CabinChunks.release(id);
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        CabinChunks.tick(server.getTickCount());
        LandingControl.tick(server);
        var ledger = OrbitLedger.get(server);
        for (var flight : List.copyOf(ledger.legs.values())) {
            var core = CoreRegistry.find(flight.id).orElse(null);
            var pilot = server.getPlayerList().getPlayer(flight.captain);
            var console = consoles.get(flight.id);
            if (core == null && server.getTickCount() % 20 == 0 && helmGone(server, ledger, flight.id)) {
                complete(server, flight.id);
                continue;
            }
            if (core == null || pilot == null || !core.authorized(pilot) || !aboard(pilot, core)) {
                if (pilot != null && core != null && console != null)
                    OrbitWire.send(
                            pilot,
                            frame(
                                    flight,
                                    core,
                                    ledger,
                                    false,
                                    true,
                                    "orbit.starbridge.leave_cabin"));
                consoles.remove(flight.id);
                flight.suspended = true;
                flight.cruise = flight.braking = false;
                continue;
            }
            if (flight.suspended) continue;
            var survey = surveys.get(flight.id);
            if (survey != null && survey.progress(level(core))) {
                hulls.put(flight.id, survey.result(flight.id));
                surveys.remove(flight.id);
            }
            var input =
                    console != null && server.getTickCount() - console.lastInput <= 7
                            ? console.input
                            : OrbitalFlight.Controls.NEUTRAL;
            if (flight.braking) input = new OrbitalFlight.Controls(0, 0, 0, true);
            var target = OrbitalFlight.body(flight.to);
            if (console != null
                    && console.goAround != null
                    && target.subtract(flight.pose.position()).length()
                            >= OrbitalFlight.ENTRY + 60) {
                console.goAround = null;
                flight.braking = true;
                console.notice = "orbit.starbridge.holding";
            }
            boolean escaping = console != null && console.goAround != null;
            double performance = flight.performance * OrbitEvents.condition(flight.integrity, flight.fault);
            var step =
                    OrbitalFlight.advance(
                            flight.pose,
                            input,
                            escaping ? console.goAround : target,
                            escaping || flight.cruise,
                            true,
                            performance);
            int cost = DriveEconomy.step(step.energy(), flight.costFactor);
            if (cost > 0) {
                var energy = core.getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
                if (energy == null
                        || core.energy() - cost < flight.reserve
                        || energy.extractEnergy(cost, true) != cost) {
                    step = OrbitalFlight.advance(flight.pose, input, target, false, false, performance);
                    cost = 0;
                    flight.cruise = false;
                    if (console != null && !console.notice.startsWith("orbit.starbridge.landing_")) {
                        console.notice = "orbit.starbridge.no_fuel";
                    }
                } else energy.extractEnergy(cost, false);
            }
            if (!flight.pose.equals(step.pose())) {
                flight.pose = step.pose();
                ledger.setDirty();
            }
            if (server.getGameRules().getBoolean(ORBIT_EVENTS)) events(server, ledger, flight, core, console, cost > 0);
            if (console != null && server.getTickCount() % 3 == 0) {
                var frame = frame(flight, core, ledger, false, false, console.notice);
                OrbitWire.send(pilot, frame);
                sendHull(pilot, console, flight.id);
                for (var contact : frame.contacts()) sendHull(pilot, console, contact.core());
            }
        }
    }

    /** The station helm that began this voyage was broken, so nobody can end it any more. */
    private static boolean helmGone(MinecraftServer server, OrbitLedger ledger, UUID id) {
        var cabin = ledger.cabins.get(id);
        if (cabin == null) return false;
        var level = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                new net.minecraft.resources.ResourceLocation(cabin.dimension())));
        return level != null && StationLink.inSpace(level) && level.isLoaded(cabin.core())
                && !(level.getBlockEntity(cabin.core()) instanceof ShipCoreBlockEntity helm && helm.id().equals(id));
    }

    private static final Map<String, List<OrbitEvents.Debris>> DEBRIS = new HashMap<>();
    private static final net.minecraft.resources.ResourceLocation DISTRESS_LOOT =
            new net.minecraft.resources.ResourceLocation("starbridge", "orbit/distress");

    static List<OrbitEvents.Debris> debris(OrbitLedger.Leg flight) {
        return DEBRIS.computeIfAbsent(flight.from + "->" + flight.to, key -> OrbitEvents.debris(flight.from, flight.to));
    }

    static Optional<dev.starbridge.flight.Vec3d> beacon(OrbitLedger.Leg flight) {
        return flight.beaconClaimed || flight.emergency ? Optional.empty() : OrbitEvents.beacon(flight.voyage, flight.from, flight.to);
    }

    /** Debris, drive faults and distress beacons for one flight tick. */
    private static void events(MinecraftServer server, OrbitLedger ledger, OrbitLedger.Leg flight,
                               ShipCoreBlockEntity core, Console console, boolean powered) {
        double speed = flight.pose.velocity().length();
        double damage = OrbitEvents.damage(debris(flight), flight.pose.position(), speed);
        if (damage > 0) {
            flight.integrity = Math.max(0, flight.integrity - damage);
            ledger.setDirty();
            notice(console, "orbit.starbridge.debris_hit");
            if (flight.integrity <= 0 && !flight.emergency) emergencyReturn(server, ledger, flight, core, console);
        }
        if (powered && !flight.fault && OrbitEvents.faultStrikes(server.overworld().getRandom().nextDouble())) {
            flight.fault = true;
            ledger.setDirty();
            notice(console, "orbit.starbridge.fault");
        }
        var beacon = beacon(flight);
        if (beacon.isPresent()) {
            flight.beaconHeld = OrbitEvents.holdAtBeacon(flight.beaconHeld, beacon.get(), flight.pose.position(), speed);
            if (flight.beaconHeld >= OrbitEvents.BEACON_HOLD_TICKS) {
                flight.beaconClaimed = true;
                ledger.setDirty();
                rescue(core);
                notice(console, "orbit.starbridge.rescued");
            }
        }
    }

    private static void notice(Console console, String key) {
        if (console != null && !console.notice.startsWith("orbit.starbridge.landing_")) console.notice = key;
    }

    /**
     * Hull integrity ran out: part of the cabin's stored cargo is lost through the breach, then the
     * ship turns back to the port of departure with enough hull to fly normally.
     */
    private static void emergencyReturn(MinecraftServer server, OrbitLedger ledger, OrbitLedger.Leg flight,
                                        ShipCoreBlockEntity core, Console console) {
        // A station is a home base, not a cargo hold: it turns back without losing its stores.
        int lost = StationLink.onStation(core) ? 0 : breach(core);
        var captain = server.getPlayerList().getPlayer(flight.captain);
        if (captain != null && lost > 0)
            captain.sendSystemMessage(net.minecraft.network.chat.Component.translatable("orbit.starbridge.cargo_lost", lost));
        String origin = flight.from;
        flight.from = flight.to;
        flight.to = origin;
        flight.emergency = true;
        flight.integrity = OrbitEvents.SLOW_INTEGRITY;
        flight.cruise = true;
        flight.braking = false;
        var chart = OriginalStarMap.ports(server);
        var from = chart.get(flight.from);
        var to = chart.get(flight.to);
        // Only the fare: a ship on its way home holds nothing back for another departure and could not turn around.
        if (from != null && to != null) flight.reserve = DriveEconomy.fare(from.fareTo(to), flight.costFactor);
        LandingControl.dismiss(flight.id);
        if (console != null) {
            console.goAround = null;
            console.notice = "orbit.starbridge.emergency";
        }
        ledger.setDirty();
    }

    /** Removes {@link HullBreach#CARGO_LOSS} of every stack in the cabin's containers; returns the items lost. */
    private static int breach(ShipCoreBlockEntity core) {
        var random = java.util.concurrent.ThreadLocalRandom.current();
        int total = 0;
        for (var container : cabinContainers(core)) {
            boolean changed = false;
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                var stack = container.getItem(slot);
                int lost = HullBreach.lost(stack.getCount(), random.nextDouble());
                if (lost == 0) continue;
                stack.shrink(lost);
                if (stack.isEmpty()) container.setItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
                total += lost;
                changed = true;
            }
            if (changed) container.setChanged();
        }
        return total;
    }

    /** Containers inside the cabin whose chunks are loaded. */
    private static java.util.List<net.minecraft.world.Container> cabinContainers(ShipCoreBlockEntity core) {
        var level = level(core);
        var containers = new java.util.ArrayList<net.minecraft.world.Container>();
        cabinBounds(core).ifPresent(box -> {
            for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
                for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                    if (!level.hasChunk(cx, cz)) continue;
                    for (var entity : level.getChunk(cx, cz).getBlockEntities().values())
                        if (entity instanceof net.minecraft.world.Container container && inside(box, entity.getBlockPos()))
                            containers.add(container);
                }
        });
        return containers;
    }

    /** Distress cargo goes into the first cabin container with room, otherwise beside the core. */
    private static void rescue(ShipCoreBlockEntity core) {
        var level = level(core);
        var table = level.getServer().getLootData().getLootTable(DISTRESS_LOOT);
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        net.minecraft.world.phys.Vec3.atCenterOf(core.getBlockPos()))
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        var containers = cabinContainers(core);
        var cargo = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        // Space supplies first (only items this server registers), then the vanilla table.
        for (var pick : DistressCargo.pick(DistressCargo.SPACE,
                id -> net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(new net.minecraft.resources.ResourceLocation(id)),
                java.util.concurrent.ThreadLocalRandom.current(), DistressCargo.ROLLS)) {
            var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(pick.item()));
            if (item != null) cargo.add(new net.minecraft.world.item.ItemStack(item, pick.count()));
        }
        cargo.addAll(table.getRandomItems(params));
        for (var stack : cargo) {
            var remaining = stack;
            for (var container : containers) {
                remaining = insert(container, remaining);
                if (remaining.isEmpty()) break;
            }
            if (!remaining.isEmpty())
                net.minecraft.world.Containers.dropItemStack(level, core.getBlockPos().getX() + 0.5,
                        core.getBlockPos().getY() + 1.2, core.getBlockPos().getZ() + 0.5, remaining);
        }
    }

    private static net.minecraft.world.item.ItemStack insert(net.minecraft.world.Container container, net.minecraft.world.item.ItemStack stack) {
        int limit = Math.min(container.getMaxStackSize(), stack.getMaxStackSize());
        for (int slot = 0; slot < container.getContainerSize() && !stack.isEmpty(); slot++) {
            if (!container.canPlaceItem(slot, stack)) continue;
            var present = container.getItem(slot);
            if (present.isEmpty()) {
                container.setItem(slot, stack.split(limit));
            } else if (net.minecraft.world.item.ItemStack.isSameItemSameTags(present, stack) && present.getCount() < limit) {
                int moved = Math.min(stack.getCount(), limit - present.getCount());
                present.grow(moved);
                stack = stack.copyWithCount(stack.getCount() - moved);
            }
        }
        container.setChanged();
        return stack;
    }

    /** A crew member fixes a drive fault in the cabin by using two iron ingots on the ship core. */
    public static boolean repairFault(ShipCoreBlockEntity core, ServerPlayer player, net.minecraft.world.item.ItemStack held) {
        var flight = leg(core);
        if (flight == null || !flight.fault || !aboard(player, core)
                || !held.is(net.minecraft.world.item.Items.IRON_INGOT)
                || (held.getCount() < 2 && !player.getAbilities().instabuild)) return false;
        if (!player.getAbilities().instabuild) held.shrink(2);
        flight.fault = false;
        OrbitLedger.get(level(core).getServer()).setDirty();
        var console = consoles.get(core.id());
        if (console != null && "orbit.starbridge.fault".equals(console.notice)) console.notice = "orbit.starbridge.repaired";
        return true;
    }

    /** Hull and drive condition for the helm's status card. */
    private static OrbitWire.Condition condition(OrbitLedger.Leg flight) {
        var hazards = debris(flight).stream().map(d -> new OrbitWire.Hazard(d.center(), d.radius())).toList();
        return new OrbitWire.Condition(flight.integrity, flight.fault, flight.emergency,
                flight.performance * OrbitEvents.condition(flight.integrity, flight.fault), flight.costFactor,
                hazards, beacon(flight).orElse(null), flight.beaconHeld);
    }

    private static void sendHull(ServerPlayer player, Console console, UUID id) {
        var hull = hulls.get(id);
        if (hull != null && console.sentHulls.add(id)) OrbitWire.send(player, hull);
    }

    private static OrbitWire.Frame frame(
            OrbitLedger.Leg flight,
            ShipCoreBlockEntity core,
            OrbitLedger ledger,
            boolean open,
            boolean closed,
            String notice) {
        var players = level(core).getServer().getPlayerList();
        var contacts =
                ledger.legs.values().stream()
                        .filter(other -> !other.id.equals(flight.id))
                        .filter(
                                other ->
                                        other.pose
                                                        .position()
                                                        .subtract(flight.pose.position())
                                                        .length()
                                                < OrbitalFlight.CONTACT_RANGE)
                        .sorted(
                                Comparator.comparingDouble(
                                        other ->
                                                other.pose
                                                        .position()
                                                        .subtract(flight.pose.position())
                                                        .length()))
                        .limit(24)
                        .map(other -> {
                            var captain = players.getPlayer(other.captain);
                            return new OrbitWire.Contact(other.id, other.pose.position(),
                                    other.suspended ? dev.starbridge.flight.Vec3d.ZERO : other.pose.velocity(),
                                    other.pose.yaw(), other.pose.pitch(),
                                    captain == null ? "" : captain.getGameProfile().getName());
                        })
                        .toList();
        return new OrbitWire.Frame(
                flight.id,
                open,
                closed,
                flight.to,
                flight.pose.position(),
                flight.pose.velocity(),
                flight.pose.yaw(),
                flight.pose.pitch(),
                OrbitalFlight.body(flight.to),
                core.energy(),
                flight.reserve,
                flight.cruise,
                contacts,
                notice.length() > 256 ? notice.substring(0, 256) : notice,
                condition(flight));
    }
}
