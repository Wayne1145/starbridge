package dev.starbridge.qa.station;

import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.CelestialPort;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.orbit.ShipRatings;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.station.StationLink;
import dev.starbridge.station.StationVoyage;
import dev.starbridge.voyage.DriveEconomy;
import dev.starbridge.voyage.VoyageNetwork;
import dev.starbridge.voyage.Voyages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.starbridge.qa.station.NativeRocket.require;

/** Things that go wrong around the helm: an absent captain, a wrecked hull, a far end of the station that is not loaded. */
final class HelmFaults {
    /** From the helm to the fuel tanks at the far end of the station, outside a view distance of 4. */
    private static final int FAR = 140;
    private static final int TANKS = 16;

    private enum Step { BUILD, OPERATOR, TAKEOVER, WRECK, LIMP, GHOST, BEAM, UNLOAD, PARTIAL }

    private final Map<String, Object> proof;
    private final List<String> broken = new ArrayList<>();
    private Step step = Step.BUILD;
    private int since;
    private ServerLevel space;
    private TestStation station;
    private ServerPlayer captain, operator;
    private UUID second;
    private double distance;

    HelmFaults(Map<String, Object> proof) { this.proof = proof; }

    boolean tick(MinecraftServer server) throws Exception {
        if (step == Step.BUILD) {
            build(server);
            next(Step.OPERATOR, server);
        }
        for (var player : List.copyOf(server.getPlayerList().getPlayers())) {
            player.hasChangedDimension();
            player.serverLevel().getChunkSource().move(player);
            player.doTick();
        }
        int age = server.getTickCount() - since;
        switch (step) {
            case OPERATOR -> { // An operator flies somebody else's station and leaves the game on the way.
                if (age == 60) Voyages.depart(operator, core(), "moon", true);
                if (age == 80) {
                    click(captain, station.helm());
                    check("operator keeps the helm while aboard", operator.getUUID().equals(field(leg(station.ship()), "captain")), "");
                    CrewVoyage.leave(server, operator);
                }
                if (age == 90) next(Step.TAKEOVER, server);
            }
            case TAKEOVER -> {
                if (age == 1) click(captain, station.helm());
                if (age < 5) return false;
                check("owner takes over from an absent captain", Boolean.FALSE.equals(OrbitModule.status(core()).get("paused")), OrbitModule.status(core()));
                OrbitModule.complete(server, station.ship());
                next(Step.WRECK, server);
            }
            case WRECK -> { // Home from Mars with just enough energy to be allowed to leave.
                if (age == 1) {
                    orbit("mars");
                    VoyageNetwork.open(captain, core());
                    var map = OriginalStarMap.ports(server);
                    energy(OrbitModule.requiredEnergy(core(), map.get("mars"), map.get("home")));
                    Voyages.depart(captain, core(), "home", true);
                }
                if (age < 120) return false;
                Object leg = leg(station.ship());
                method(OrbitModule.class, "emergencyReturn").invoke(null, server, ledger(server), leg, core(), consoles().get(station.ship()));
                distance = (double) OrbitModule.status(core()).get("distance");
                next(Step.LIMP, server);
            }
            case LIMP -> {
                if (age < 300) return false;
                var status = OrbitModule.status(core());
                check("a wrecked station turns back", Boolean.TRUE.equals(status.get("cruise")) && (double) status.get("distance") < distance,
                        "energy " + core().energy() + " from " + distance + " " + status);
                OrbitModule.complete(server, station.ship());
                fare();
                rescue();
                tanks();
                engines();
                move();
                next(Step.GHOST, server);
            }
            case GHOST -> { // A second helm is broken during its voyage.
                var at = station.helm().south(2);
                if (age == 1) {
                    space.setBlockAndUpdate(at, Starbridge.SHIP_CORE.get().defaultBlockState());
                    var helm = (ShipCoreBlockEntity) space.getBlockEntity(at);
                    helm.setOwner(captain.getUUID());
                    helm.register();
                    TestStation.charge(helm);
                    second = helm.id();
                    orbit("home");
                    select(captain, second);
                    VoyageNetwork.open(captain, helm);
                    Voyages.depart(captain, helm, "moon", true);
                }
                if (age == 10) space.destroyBlock(at, false);
                if (age < 30) return false;
                check("the voyage of a broken helm ends", leg(second) == null, "");
                OrbitModule.complete(server, second);
                next(Step.BEAM, server);
            }
            case BEAM -> {
                if (age == 1) force(true);
                if (age < 100) return false;
                beam();
                select(captain, station.ship());
                open(true);
                require(core().status().get("capacity").equals(2_000_000 + TANKS * 250_000), "Tanks not counted: " + core().status().get("capacity"));
                TestStation.charge(core());
                proof.put("energyWithTanks", core().energy());
                force(false);
                next(Step.UNLOAD, server);
            }
            case UNLOAD -> {
                if (space.hasChunkAt(station.helm().east(FAR))) { require(age < 1_200, "The far end stays loaded"); return false; }
                open(true);
                next(Step.PARTIAL, server);
            }
            case PARTIAL -> {
                if (age == 20) OrbitModule.complete(server, station.ship()); // What an arrival does.
                if (age == 30) open(false);
                if (age < 60) return false;
                check("energy survives an unloaded far end", core().energy() == (int) proof.get("energyWithTanks"), core().energy());
                require(broken.isEmpty(), "Broken: " + broken);
                return true;
            }
            default -> throw new IllegalStateException(step.toString());
        }
        return false;
    }

    private void next(Step step, MinecraftServer server) {
        this.step = step;
        since = server.getTickCount();
        Starbridge.LOGGER.info("HELM_FAULTS step {}", step);
    }

    private void check(String what, boolean good, Object seen) {
        proof.put(what, good + " " + seen);
        if (!good) broken.add(what);
    }

    private void build(MinecraftServer server) throws Exception {
        server.getGameRules().getRule(OrbitModule.ORBIT_EVENTS).set(false, server);
        space = TestStation.space(server);
        captain = CrewVoyage.join(server, "StationCaptain");
        operator = CrewVoyage.join(server, "StationMate");
        server.getPlayerList().op(operator.getGameProfile());
        station = TestStation.build(space, captain.getUUID(), TestStation.register());
        for (var player : List.of(captain, operator)) {
            player.teleportTo(space, station.helm().getX() + .5, station.helm().getY(), station.helm().getZ() + 1.5, 180, 0);
            player.setInvulnerable(true);
            select(player, station.ship());
        }
    }

    /** Arrives at the Moon from a voyage that began at the Earth, although the station is at Mars by then. */
    private void fare() throws Exception {
        orbit("mars");
        TestStation.charge(core());
        var map = OriginalStarMap.ports(captain.server);
        int before = core().energy();
        StationVoyage.arrive(captain, core(), "home", "moon", 1, captain.server.getLevel(map.get("moon").dimension()), Vec3.ZERO);
        int paid = before - core().energy(), due = DriveEconomy.fare(map.get("mars").fareTo(map.get("moon")), 1.0);
        check("the fare counts from where the station is", paid == due, "paid " + paid + ", due " + due);
    }

    private void rescue() throws Exception {
        open(true);
        var at = station.helm().east(2);
        space.removeBlockEntity(at);
        space.setBlockAndUpdate(at, Blocks.FURNACE.defaultBlockState());
        for (int i = 0; i < 6; i++) method(OrbitModule.class, "rescue").invoke(null, core());
        var furnace = (FurnaceBlockEntity) space.getBlockEntity(at);
        boolean fuel = furnace.getItem(1).isEmpty() || furnace.canPlaceItem(1, furnace.getItem(1));
        check("rescued cargo keeps out of slots it does not fit", fuel && furnace.getItem(2).isEmpty(),
                List.of(furnace.getItem(0), furnace.getItem(1), furnace.getItem(2)));
        space.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(station.helm()).inflate(20))
                .forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** One vent takes a full heavy tank, then half a one. Galacticraft reads what is left from the original item damage. */
    private void tanks() throws Exception {
        var at = station.helm().south(4);
        var item = ForgeRegistries.ITEMS.getValue(net.minecraft.resources.ResourceLocation.parse("galacticraftcore:item.oxygentankheavyfull"));
        var damage = item.getClass().getMethod("meta", ItemStack.class);
        var vent = net.minecraft.resources.ResourceLocation.parse("starbridge:oxygen_vent");
        space.setBlockAndUpdate(at, ForgeRegistries.BLOCKS.getValue(vent).defaultBlockState());
        var full = new ItemStack(item);
        captain.setItemInHand(InteractionHand.MAIN_HAND, full);
        click(captain, at);
        int first = space.getBlockEntity(at).saveWithoutMetadata().getInt("Oxygen");
        check("a full tank is emptied", first == 270 && (int) damage.invoke(item, full) == 2_700, first + " s, damage " + damage.invoke(item, full));
        var half = new ItemStack(item);
        half.setDamageValue(1_350);
        captain.setItemInHand(InteractionHand.MAIN_HAND, half);
        click(captain, at);
        int more = space.getBlockEntity(at).saveWithoutMetadata().getInt("Oxygen") - first;
        check("half a tank gives half", more == 135 && (int) damage.invoke(item, half) == 2_700, more + " s, damage " + damage.invoke(item, half));
        captain.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        captain.closeContainer();
    }

    private void engines() throws Exception {
        var types = dev.starbridge.compat.legacy.LegacyContract.retrofitGameLoader().loadClass("zmaster587.advancedRocketry.api.AdvancedRocketryBlocks");
        var motor = (Block) Arrays.stream(Class.forName("retrofit.forge.world.LegacyContent").getMethods())
                .filter(m -> m.getName().equals("byLegacy") && m.getParameterCount() == 1).findFirst().orElseThrow()
                .invoke(null, types.getField("blockAdvEngine").get(null));
        proof.put("advancedMotor", String.valueOf(ForgeRegistries.BLOCKS.getKey(motor)));
        int before = motors(Blocks.IRON_BLOCK);
        int plain = motors(ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.parse("advancedrocketry:rocketmotor")));
        require(plain == before + 3, "Plain motors not counted: " + before + " -> " + plain);
        int advanced = motors(motor);
        check("advanced motors count", advanced == plain, before + " without, " + plain + " plain, " + advanced + " advanced");
    }

    /** A second helm is calibrated with a schematic and a rocket, mined and put down again. */
    private void move() throws Exception {
        var at = station.helm().south(3);
        space.setBlockAndUpdate(at, Starbridge.SHIP_CORE.get().defaultBlockState());
        var helm = (ShipCoreBlockEntity) space.getBlockEntity(at);
        helm.setOwner(captain.getUUID());
        helm.register();
        TestStation.charge(helm);
        var examples = dev.starbridge.compat.galacticraft.OriginalNavigationTech.examples();
        var rocket = examples.stream().filter(s -> s.rocket() && s.tier() == 3).findFirst().orElseThrow().stack();
        require(helm.learnFromCarried(rocket, false) == ShipCoreBlockEntity.Proof.LEARNED, "The rocket does not calibrate the helm");
        int energy = helm.energy();
        captain.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
        require(captain.gameMode.destroyBlock(at), "The helm was not mined");
        var drops = space.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(3));
        require(drops.size() == 1, "Dropped " + drops);
        var item = drops.get(0).getItem().copy();
        drops.get(0).discard();
        captain.setItemInHand(InteractionHand.MAIN_HAND, item);
        var onto = at.below();
        captain.gameMode.useItemOn(captain, space, item, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(onto).add(0, .5, 0), Direction.UP, onto, false));
        require(space.getBlockEntity(at) instanceof ShipCoreBlockEntity, "The helm was not put down");
        var again = (ShipCoreBlockEntity) space.getBlockEntity(at);
        again.register();
        check("a helm keeps its calibration and energy when it is moved", again.navigationTier() == 3 && again.energy() == energy
                        && !ShipCoreBlockEntity.boundElsewhere(rocket, again.id()) && captain.getUUID().equals(again.owner()),
                "tier " + again.navigationTier() + ", energy " + again.energy() + " of " + energy
                        + ", rocket refused " + ShipCoreBlockEntity.boundElsewhere(rocket, again.id()) + ", item " + item.getTag());
        space.removeBlock(at, false);
    }

    private int motors(Block block) throws Exception {
        for (int x = 0; x < 3; x++) space.setBlockAndUpdate(station.helm().offset(5 + x, 0, 0), block.defaultBlockState());
        ((Map<?, ?>) field(ShipRatings.class, "RESULTS")).clear(); // A rating is kept for a minute.
        open(true);
        return ShipRatings.last(core()).orElseThrow().engines();
    }

    private void beam() {
        var tank = ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.parse("advancedrocketry:fueltank"));
        for (int x = TestStation.DECK; x <= FAR; x++)
            space.setBlock(station.helm().offset(x, -1, 4), (x > FAR - TANKS ? tank : Blocks.IRON_BLOCK).defaultBlockState(), 2);
    }

    private void force(boolean on) {
        for (int x = station.helm().getX() >> 4; x <= station.helm().getX() + FAR >> 4; x++)
            space.setChunkForced(x, station.helm().getZ() + 4 >> 4, on);
    }

    /** Opens the star chart, which measures the station; at most every 30 seconds unless {@code again}. */
    private void open(boolean again) throws Exception {
        if (again) ((Map<?, ?>) field(StationLink.class, "BOUND")).clear();
        VoyageNetwork.open(captain, core());
    }

    private void click(ServerPlayer player, BlockPos at) {
        try {
            space.getBlockState(at).use(space, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        } catch (RuntimeException failure) { // The server logs it and drops the click.
            proof.put("click in " + step, failure.toString());
        }
    }

    private void orbit(String port) throws ReflectiveOperationException {
        StationLink.enterOrbit(StationLink.of(core()).orElseThrow().handle(),
                CelestialPort.legacyId(OriginalStarMap.ports(captain.server).get(port).dimension()).orElse(0));
    }

    private void energy(int amount) {
        var store = core().getCapability(ForgeCapabilities.ENERGY).resolve().orElseThrow();
        store.extractEnergy(store.getEnergyStored(), false);
        while (store.getEnergyStored() < amount) store.receiveEnergy(amount - store.getEnergyStored(), false);
    }

    private static void select(ServerPlayer player, UUID core) { player.getPersistentData().putUUID("starbridge:selected_core", core); }

    private ShipCoreBlockEntity core() { return CoreRegistry.find(station.ship()).orElseThrow(() -> new IllegalStateException("The helm is gone")); }

    private static Object ledger(MinecraftServer server) throws Exception {
        return method(Class.forName("dev.starbridge.orbit.OrbitLedger"), "get").invoke(null, server);
    }

    private Object leg(UUID ship) throws Exception { return ((Map<?, ?>) field(ledger(captain.server), "legs")).get(ship); }

    private static Map<?, ?> consoles() throws Exception { return (Map<?, ?>) field(OrbitModule.class, "consoles"); }

    private static Object field(Object holder, String name) throws Exception {
        var type = holder instanceof Class<?> statics ? statics : holder.getClass();
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(holder instanceof Class<?> ? null : holder);
    }

    private static Method method(Class<?> type, String name) {
        var method = Arrays.stream(type.getDeclaredMethods()).filter(m -> m.getName().equals(name)).findFirst().orElseThrow();
        method.setAccessible(true);
        return method;
    }
}
