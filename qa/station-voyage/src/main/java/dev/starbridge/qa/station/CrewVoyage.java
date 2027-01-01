package dev.starbridge.qa.station;

import com.mojang.authlib.GameProfile;
import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.rocketry.RocketRouting;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.orbit.OrbitWire;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.station.StationLink;
import dev.starbridge.voyage.Voyages;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.starbridge.qa.station.NativeRocket.require;

/**
 * Two survival players in the suits from the install guide share a station. Both ride down to the Moon, each in a rocket
 * of their own; one stays there while the other flies the station to Mars. Players also leave the server at awkward moments.
 */
final class CrewVoyage {
    private enum Step {
        BUILD, PARK, EXPOSED, TO_MOON, MATE_GONE, MOON_ORBIT, CHIPS, DOWN, WALK, CAPTAIN_UP, TO_MARS, CAPTAIN_GONE, MARS_ORBIT,
        MATE_FOLLOWS, FETCH, FETCH_ORBIT, MATE_UP, LAST_CHIPS, LAST_DOWN, MATE_AWAY, LAST_LANDING
    }

    private final Map<String, Object> proof;
    private Step step = Step.BUILD;
    private int since, site;
    private ServerLevel space;
    private TestStation station;
    private BlockPos secondPad, left;
    private ServerPlayer captain, mate, guest;
    private boolean asked;

    CrewVoyage(Map<String, Object> proof) { this.proof = proof; }

    boolean tick(MinecraftServer server) throws Exception {
        if (step == Step.BUILD) {
            MinecraftForge.EVENT_BUS.addListener(this::hurt);
            build(server);
            next(Step.PARK, server);
        }
        for (var player : List.copyOf(server.getPlayerList().getPlayers())) { // What a connection does each tick.
            player.hasChangedDimension();
            player.serverLevel().getChunkSource().move(player);
            player.doTick();
            require(player == guest || player.isAlive(), player.getScoreboardName() + " died during " + step + ": " + proof);
        }
        int age = server.getTickCount() - since;
        require(age < 4_000, "No progress in " + step + ": " + where(captain) + "; " + where(mate));
        switch (step) {
            case PARK -> {
                if (NativeRocket.parked(space, station.pad(), station.id()) != null & NativeRocket.parked(space, secondPad, station.id()) != null)
                    next(Step.EXPOSED, server);
            }
            case EXPOSED -> { // What the open deck does to a player without a suit, and to the two with one.
                if (age < 300) return false;
                proof.put("guestHealthAfter15s", guest.getHealth());
                proof.put("crewHealthAfter15s", List.of(captain.getHealth(), mate.getHealth()));
                server.getPlayerList().remove(guest);
                next(Step.TO_MOON, server);
            }
            case TO_MOON -> { if (departed(age, "moon") && age > 200) { left = mate.blockPosition(); leave(server, mate); next(Step.MATE_GONE, server); } }
            case MATE_GONE -> {
                if (age < 100) return false;
                mate = join(server, "StationMate");
                require(mate.level() == space && mate.blockPosition().equals(left), "The mate came back at " + where(mate));
                next(Step.MOON_ORBIT, server);
            }
            case MOON_ORBIT -> { if (arrived(server, age, "moon")) next(Step.CHIPS, server); }
            case CHIPS -> {
                if (age == 45) board(captain);
                if (age == 48) NativeRocket.choosePad(captain.getVehicle(), captain, 0);
                if (age == 50) launch(captain);
                if (age == 55) board(mate);
                if (age == 150) NativeRocket.choosePad(mate.getVehicle(), mate, 1);
                if (age == 160) { launch(mate); next(Step.DOWN, server); }
            }
            case DOWN -> {
                if (!landed(captain, "moon") | !landed(mate, "moon")) return false;
                proof.put("moonLandings", List.of(where(captain), where(mate)));
double apart = Math.max(Math.abs(captain.getX() - mate.getX()), Math.abs(captain.getZ() - mate.getZ()));
                require(apart > 6, "The rockets landed on top of each other: " + proof.get("moonLandings"));
                for (var rider : List.of(captain, mate)) NativeRocket.refuel(rider.getVehicle());
                leave(server, mate); // In the seat of a parked rocket, which has to come back with its pilot.
                next(Step.WALK, server);
            }
            case WALK -> {
                if (age == 60) mate = join(server, "StationMate");
                if (age == 100) {
                    proof.put("rejoinedInParkedRocket", where(mate));
                    require(mate.isPassenger() && NativeRocket.fuel(mate.getVehicle()) > 3_000, "The parked rocket was lost: " + where(mate));
                    mate.stopRiding();
                }
                if (age < 300) return false;
                proof.put("moonHealth", List.of(captain.getHealth(), mate.getHealth()));
                launch(captain);
                next(Step.CAPTAIN_UP, server);
            }
            case CAPTAIN_UP -> {
                if (!aboard(captain)) return false;
                proof.put("captainDockedAt", where(captain));
                onPad(captain, 5);
                toHelm(captain);
                next(Step.TO_MARS, server);
            }
            case TO_MARS -> {
                if (!departed(age, "mars") || age <= 200) return false;
                left = captain.blockPosition();
                leave(server, captain);
                next(Step.CAPTAIN_GONE, server);
            }
            case CAPTAIN_GONE -> {
                if (age < 100) return false;
                proof.put("voyageWithoutCaptain", String.valueOf(CoreRegistry.find(station.ship()).map(OrbitModule::status)
                        .orElse(Map.of("helm", "not loaded"))));
                captain = join(server, "StationCaptain");
                require(captain.level() == space && captain.blockPosition().equals(left), "The captain came back at " + where(captain));
                next(Step.MARS_ORBIT, server);
            }
            case MARS_ORBIT -> {
                if (!asked) { // The voyage waited for its captain, who opens the helm and lets it cruise on.
                    require(age < 600, "The deck did not load for the returning captain");
                    if (age < 40 || CoreRegistry.find(station.ship()).isEmpty()) return false;
                    proof.put("voyageForReturningCaptain", OrbitModule.status(core()).toString());
                    require(OrbitModule.active(core()), "The voyage was lost while its captain was away");
                    OrbitModule.open(captain, core());
                    StationFlight.send(captain, station.ship(), OrbitWire.Action.CRUISE, StationFlight.SITES[0]);
                    asked = true;
                }
                if (arrived(server, age, "mars")) next(Step.MATE_FOLLOWS, server);
            }
            case MATE_FOLLOWS -> { // The station is at another planet now. Whatever the rocket answers, its pilot must not be lost.
                if (age == 5) board(mate);
                if (age < 20) return false;
                require(mate.isPassenger(), "The mate did not get into the rocket on the Moon");
                try {
                    launch(mate);
                    proof.put("moonToStationAtMars", "launched");
                    next(Step.MATE_UP, server);
                } catch (IllegalStateException refusal) {
                    proof.put("moonToStationAtMars", refusal.getMessage());
                    next(Step.FETCH, server);
                }
            }
            case FETCH -> { if (departed(age, "moon")) next(Step.FETCH_ORBIT, server); }
            case FETCH_ORBIT -> {
                if (!arrived(server, age, "moon")) return false;
                launch(mate);
                next(Step.MATE_UP, server);
            }
            case MATE_UP -> {
                if (!aboard(mate)) return false;
                proof.put("mateDockedAt", where(mate));
                onPad(mate, 9);
                proof.put("rocketsOnStation", NativeRocket.in(space).stream().map(rocket -> rocket.position().toString()).toList());
                require(NativeRocket.in(space).size() == 2, "Expected both rockets on the station: " + proof.get("rocketsOnStation"));
                next(Step.LAST_CHIPS, server);
            }
            case LAST_CHIPS -> { if (age == 45) { launch(mate); next(Step.LAST_DOWN, server); } }
            case LAST_DOWN -> { // Leaves while the rocket is on its way down.
                if (mate.level() == space || !NativeRocket.flying(mate.getVehicle()) || mate.getY() > 700) return false;
                proof.put("leftServerAt", where(mate));
                leave(server, mate);
                next(Step.MATE_AWAY, server);
            }
            case MATE_AWAY -> {
                if (age < 100) return false;
                mate = join(server, "StationMate");
                proof.put("rejoinedAt", where(mate));
                require(mate.isPassenger(), "The mate lost the rocket by leaving the server in flight: " + where(mate));
                next(Step.LAST_LANDING, server);
            }
            case LAST_LANDING -> {
                require(mate.isPassenger() && NativeRocket.fuel(mate.getVehicle()) > 0, "The flying rocket was lost: " + where(mate));
                if (!landed(mate, "mars") || mate.getY() > 256) return false;
                proof.put("lastLanding", where(mate));
                proof.put("health", List.of(captain.getHealth(), mate.getHealth()));
                return true;
            }
            default -> throw new IllegalStateException(step.toString());
        }
        return false;
    }

    private void next(Step step, MinecraftServer server) {
        this.step = step;
        since = server.getTickCount();
        asked = false;
        Starbridge.LOGGER.info("CREW_VOYAGE step {}: {}; {}", step, captain == null ? "" : where(captain), mate == null ? "" : where(mate));
    }

    private void build(MinecraftServer server) throws Exception {
        server.getGameRules().getRule(OrbitModule.ORBIT_EVENTS).set(false, server); // Debris and faults are random.
        space = TestStation.space(server);
        captain = join(server, "StationCaptain");
        mate = join(server, "StationMate");
        guest = join(server, "StationGuest");
        station = TestStation.build(space, captain.getUUID(), TestStation.register());
        secondPad = station.pad().north(9);
        var dock = BuiltInRegistries.BLOCK.entrySet().stream().filter(entry -> entry.getKey().location().getNamespace().equals("advancedrocketry")
                && entry.getKey().location().getPath().toLowerCase(java.util.Locale.ROOT).contains("dockingpad")).findFirst().orElseThrow().getValue();
        for (int z : new int[] {5, 9}) { // Placed by hand, because the original pad reports to its station when it is placed.
            captain.teleportTo(space, station.helm().getX() + 1.5, station.helm().getY(), station.helm().getZ() + z + .5, 90, 60);
            var pad = new ItemStack(dock);
            captain.setItemInHand(InteractionHand.MAIN_HAND, pad);
            var floor = station.helm().south(z).below();
            var hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false);
            pad.useOn(new UseOnContext(captain, InteractionHand.MAIN_HAND, hit));
            require(space.getBlockState(station.helm().south(z)).is(dock), "The docking pad was not placed");
        }
        proof.put("dockingPads", station.dockingPads());
        toHelm(captain);
        mate.teleportTo(space, station.helm().getX() - 1.5, station.helm().getY(), station.helm().getZ() + 1.5, 180, 0);
        guest.teleportTo(space, station.helm().getX() - 1.5, station.helm().getY(), station.helm().getZ() + 3.5, 180, 0);
        NativeRocket.assemble(space, station.pad());
        NativeRocket.assemble(space, secondPad);
        for (var player : List.of(captain, mate)) SpaceSuit.wear(player);
        proof.put("sealingRecipes", SpaceSuit.sealingRecipes());
    }

    /** Joins as a survival player without operator rights, with whatever the server saved for that player. */
    static ServerPlayer join(MinecraftServer server, String name) {
        var link = new StationFlight.NoClient();
        new EmbeddedChannel(link);
        var player = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
        server.getPlayerList().placeNewPlayer(link, player);
        player.setGameMode(GameType.SURVIVAL);
        require(!server.getPlayerList().isOp(player.getGameProfile()) && !player.isInvulnerable(), "Expected an ordinary player");
        return player;
    }

    static void leave(MinecraftServer server, ServerPlayer player) { player.connection.onDisconnect(net.minecraft.network.chat.Component.literal("left")); }

    private void toHelm(ServerPlayer player) {
        player.stopRiding();
        player.teleportTo(space, station.helm().getX() + .5, station.helm().getY(), station.helm().getZ() + 1.5, 180, 0);
    }

    private ShipCoreBlockEntity core() { return CoreRegistry.find(station.ship()).orElseThrow(() -> new IllegalStateException("The helm is gone")); }

    /** Presses the helm's autopilot button until the voyage runs; true from then on. */
    private boolean departed(int age, String target) {
        if (asked || OrbitModule.active(core())) return asked = true;
        if (age % 20 != 0) return false;
        TestStation.charge(core());
        try {
            Voyages.depart(captain, core(), target, true);
        } catch (IllegalStateException refusal) {
            if (!refusal.getMessage().endsWith("measuring")) throw refusal;
        }
        return false;
    }

    /** Brakes at the target, surveys sites on the landing chart and confirms the first clear one; true once in orbit. */
    private boolean arrived(MinecraftServer server, int age, String target) throws Exception {
        if (!OrbitModule.active(core())) {
            require(Voyages.origin(core()).key().equals(target), "The voyage to " + target + " ended at " + Voyages.origin(core()).key());
            int world = StationLink.of(core()).orElseThrow().orbiting();
            proof.put(target + "Site", String.valueOf(RocketRouting.site(server, station.id(), world)));
            site = 0;
            return true;
        }
        var status = OrbitModule.status(core());
        if (!Boolean.TRUE.equals(status.get("approach")) || age % 12 != 0) return false;
        if ((double) status.get("speed") > 0) {
            StationFlight.send(captain, station.ship(), OrbitWire.Action.BRAKE, StationFlight.SITES[site]);
            return false;
        }
        var job = StationFlight.surveyJob(station.ship());
        var at = StationFlight.SITES[site];
        boolean mine = job != null && (int) StationFlight.field(job, "x") == at[0] && (int) StationFlight.field(job, "z") == at[1];
        if (mine && (boolean) StationFlight.field(job, "lastClear")) StationFlight.send(captain, station.ship(), OrbitWire.Action.LAND, at);
        else {
            if (mine && (boolean) StationFlight.field(job, "finished")) require(++site < StationFlight.SITES.length, "No clear landing site on " + target);
            StationFlight.send(captain, station.ship(), OrbitWire.Action.SURVEY, StationFlight.SITES[site]);
        }
        return false;
    }

    /** The bridge seats a player a tick after the click, so the seat is checked here. */
    private static void launch(ServerPlayer player) throws ReflectiveOperationException {
        require(player.isPassenger(), player.getScoreboardName() + " did not get into the rocket");
        NativeRocket.launch(player.getVehicle());
    }

    private void board(ServerPlayer player) throws ReflectiveOperationException {
        for (Entity rocket : NativeRocket.in(player.serverLevel())) {
            if (rocket.isVehicle() || NativeRocket.flying(rocket)) continue;
            NativeRocket.board(rocket, player);
            return;
        }
        throw new IllegalStateException("No free rocket for " + where(player));
    }

    private boolean landed(ServerPlayer player, String target) throws ReflectiveOperationException {
        var port = OriginalStarMap.ports(player.server).get(target).dimension();
        return player.level().dimension().equals(port) && player.isPassenger() && !NativeRocket.flying(player.getVehicle());
    }

    private boolean aboard(ServerPlayer player) throws ReflectiveOperationException {
        if (player.level() != space || !player.isPassenger() || NativeRocket.flying(player.getVehicle())) return false;
        var rocket = player.getVehicle();
        require(station.carries(rocket.getX(), rocket.getY(), rocket.getZ()), "The rocket came back to " + rocket.position() + ", not to the deck");
        NativeRocket.refuel(rocket);
        return true;
    }

    private void onPad(ServerPlayer player, int south) {
        var pad = Vec3.atBottomCenterOf(station.helm().south(south));
        require(pad.distanceTo(player.getVehicle().position()) < 3, "The rocket is not on the docking pad its pilot chose: " + where(player));
    }

    private static String where(ServerPlayer player) {
        try {
            return player.getScoreboardName() + " in " + player.level().dimension().location() + " at " + player.position() + " health " + player.getHealth()
                    + (player.isPassenger() ? " riding " + NativeRocket.describe(player.getVehicle()) : " on foot");
        } catch (ReflectiveOperationException unreadable) {
            throw new IllegalStateException(unreadable);
        }
    }

    /** Every hit is reported. Creatures are left out of this test, because these players cannot fight back. */
    private void hurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean creature = event.getSource().getEntity() != null;
        proof.merge("hits", step + " " + player.getScoreboardName() + " " + event.getSource().getMsgId() + (creature ? " (blocked)" : ""),
                (before, hit) -> String.valueOf(before).contains(String.valueOf(hit)) ? before : before + "; " + hit);
        if (creature) event.setCanceled(true);
    }
}
