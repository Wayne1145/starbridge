package dev.starbridge.qa.station;

import dev.starbridge.compat.legacy.LegacyContract;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static dev.starbridge.compat.legacy.LegacyApis.LEGACY_WORLD;

/** One rocket assembled by Advanced Rocketry's own builder, flown by its own launch method. */
public final class NativeRocket {
    private static final ResourceLocation CARRIER = ResourceLocation.parse("advancedrocketry:rocket");

    private NativeRocket() {}

    /** Builds on a 3x3 pad whose north-west corner is {@code pad}, on the station deck. */
    public static void assemble(ServerLevel level, BlockPos pad) throws ReflectiveOperationException {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) put(level, pad.offset(x, 0, z), "launchpad");
        for (int y = 0; y < 6; y++) put(level, pad.offset(-1, y, 1), "structuretower");
        var console = pad.offset(1, 1, -1);
        var builder = ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse("advancedrocketry:rocketbuilder"));
        require(builder != null && builder != Blocks.AIR, "Original rocket builder missing");
        level.setBlock(console, builder.defaultBlockState()
                .setValue((IntegerProperty) builder.getStateDefinition().getProperty("meta"), 2), 3);
        level.setBlock(pad.offset(1, 1, 1), Blocks.IRON_BLOCK.defaultBlockState(), 3);
        put(level, pad.offset(1, 2, 1), "tile.guidancecomputer");
        put(level, pad.offset(1, 3, 1), "seat");
        put(level, pad.offset(0, 1, 1), "rocketmotor");
        put(level, pad.offset(2, 1, 0), "rocketmotor");
        put(level, pad.offset(0, 1, 0), "rocketmotor");
        put(level, pad.offset(0, 2, 1), "fueltank");
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z += 2) put(level, pad.offset(x, 3, z), "fueltank");
        put(level, pad.offset(0, 4, 0), "fueltank"); // Above the seat, so that the seat is not at three quarters of the height.

        Object tile = call(level.getBlockEntity(console), "legacyTile");
        Object world = LegacyContract.invoke(LEGACY_WORLD, null, level);
        Object bounds = call(tile, "getRocketPadBounds", world, console.getX(), console.getY(), console.getZ());
        require(bounds != null, "Original builder does not see its pad and tower");
        Field cache = tile.getClass().getDeclaredField("bbCache");
        cache.setAccessible(true);
        cache.set(tile, bounds);
        call(tile, "assembleRocket");
        String status = String.valueOf(call(tile, "getStatus"));
        require(status.equals("FINISHED"), "Original builder made no rocket: " + status);
    }

    /** The assembled rocket once its chunk shows it, fuelled and holding a chip for {@code station}; null before. */
    public static Entity parked(ServerLevel level, BlockPos pad, int station) throws ReflectiveOperationException {
        for (Entity entity : in(level)) {
            if (entity.distanceToSqr(pad.getX() + 1.5, pad.getY() + 1, pad.getZ() + 1.5) > 64) continue;
            insertChip(original(entity), station);
            refuel(entity);
            return entity;
        }
        return null;
    }

    /** Stands in for a fuelling station beside the rocket. */
    public static void refuel(Entity entity) throws ReflectiveOperationException {
        call(original(entity), "addFuelAmount", call(original(entity), "getFuelCapacity"));
    }

    static int fuel(Entity entity) throws ReflectiveOperationException { return (int) call(original(entity), "getFuelAmount"); }

    private static void insertChip(Object rocket, int station) throws ReflectiveOperationException {
        var loader = LegacyContract.retrofitGameLoader();
        Object item = loader.loadClass("zmaster587.advancedRocketry.api.AdvancedRocketryItems").getField("itemSpaceStationChip").get(null);
        Object stack = loader.loadClass("net.minecraft.item.ItemStack")
                .getConstructor(loader.loadClass("net.minecraft.item.Item")).newInstance(item);
        call(item, "setUUID", stack, (long) station);
        call(computer(rocket), "func_70299_a", 0, stack);
    }

    /** The coordinates a parked rocket's station chip holds for {@code world}, or null. */
    public static double[] chipSite(Entity entity, int world) throws ReflectiveOperationException {
        Object stack = call(computer(original(entity)), "func_70301_a", 0);
        Object site = call(call(stack, "func_77973_b"), "getTakeoffCoords", stack, world);
        if (site == null) return null;
        return new double[] {number(site, "x"), number(site, "y"), number(site, "z")};
    }

    /** What the two packets of a right click do on the server: the modern one comes first, then the original one seats the pilot. */
    static void board(Entity entity, ServerPlayer pilot) throws ReflectiveOperationException {
        Object rider = Class.forName("retrofit.forge.world.LegacyPlayers").getMethod("mirror", Player.class, boolean.class).invoke(null, pilot, true);
        var packets = LegacyContract.retrofitGameLoader().loadClass("zmaster587.advancedRocketry.entity.EntityRocket$PacketType").getEnumConstants();
        byte click = (byte) Arrays.stream(packets).map(String::valueOf).toList().indexOf("SENDINTERACT");
        pilot.interactOn(entity, InteractionHand.MAIN_HAND);
        call(original(entity), "useNetworkData", rider, null, click, null);
    }

    /** What the packet of a docking pad's button in the rocket's own window does; that window numbers the pads from 76. */
    static void choosePad(Entity entity, ServerPlayer pilot, int pad) throws ReflectiveOperationException {
        Object rider = Class.forName("retrofit.forge.world.LegacyPlayers").getMethod("mirror", Player.class, boolean.class).invoke(null, pilot, true);
        call(original(entity), "useNetworkData", rider, null, (byte) (76 + pad), null);
    }

    /** The seat is the third block up; the original puts its pilot a quarter of a block below the seat's floor. */
    public static void requireInSeat(Entity entity, ServerPlayer pilot) {
        require(Math.abs(pilot.getY() - entity.getY() - 1.75) < .05, "The pilot sits at " + pilot.position() + " in the rocket at " + entity.position());
    }

    public static void launch(Entity entity) throws ReflectiveOperationException {
        call(original(entity), "launch");
        require(flying(entity), "Advanced Rocketry refused the launch: " + call(original(entity), "getTextOverlay"));
    }

    /** A crewed rocket first hovers at orbit height with its engine off, then descends by itself. */
    public static boolean flying(Entity entity) throws ReflectiveOperationException {
        return (boolean) call(original(entity), "isInFlight") || (boolean) call(original(entity), "isInOrbit");
    }

    /** What the rocket's own display says to its pilot. */
    public static String display(Entity entity) throws ReflectiveOperationException { return String.valueOf(call(original(entity), "getTextOverlay")); }

    /** For the report when a flight stalls. */
    public static String describe(Entity entity) throws ReflectiveOperationException {
        Object rocket = original(entity);
        return entity.position() + " flying " + call(rocket, "isInFlight") + " in orbit " + call(rocket, "isInOrbit") + " fuel " + call(rocket, "getFuelAmount")
                + " age " + rocket.getClass().getField("field_70173_aa").get(rocket)
                + " ticking " + ((ServerLevel) entity.level()).isPositionEntityTicking(entity.blockPosition());
    }

    /** The loaded rockets of {@code level}. */
    public static List<Entity> in(ServerLevel level) {
        var rockets = new ArrayList<Entity>();
        for (Entity entity : level.getAllEntities())
            if (CARRIER.equals(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()))) rockets.add(entity);
        return rockets;
    }

    private static Object computer(Object rocket) throws ReflectiveOperationException {
        Object computer = call(rocket.getClass().getField("storage").get(rocket), "getGuidanceComputer");
        require(computer != null, "The rocket has no guidance computer");
        return computer;
    }

    private static Object original(Entity entity) throws ReflectiveOperationException {
        return call(call(entity, "core"), "legacy");
    }

    private static double number(Object vector, String field) throws ReflectiveOperationException {
        return ((Number) vector.getClass().getField(field).get(vector)).doubleValue();
    }

    private static void put(ServerLevel level, BlockPos pos, String name) {
        var block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse("advancedrocketry:" + name));
        require(block != null && block != Blocks.AIR, "Original block missing: " + name);
        level.setBlock(pos, block.defaultBlockState(), 3);
    }

    /** Calls a public method by name and argument count; the pinned mods have no ambiguous match here. */
    static Object call(Object target, String name, Object... args) throws ReflectiveOperationException {
        require(target != null, "Nothing to call " + name + " on");
        Method method = Arrays.stream(target.getClass().getMethods())
                .filter(m -> m.getName().equals(name) && m.getParameterCount() == args.length).findFirst()
                .orElseThrow(() -> new NoSuchMethodException(target.getClass().getName() + "." + name));
        return method.invoke(target, args);
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
