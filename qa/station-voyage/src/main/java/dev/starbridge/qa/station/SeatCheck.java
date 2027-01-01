package dev.starbridge.qa.station;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static dev.starbridge.compat.legacy.LegacyApis.ENTITY_MOUNT;
import static dev.starbridge.compat.legacy.LegacyApis.PLAYER_MIRROR;
import static dev.starbridge.compat.legacy.LegacyApis.PLAYER_SYNC_RIDING;
import static dev.starbridge.compat.legacy.LegacyContract.invoke;
import static dev.starbridge.qa.station.NativeRocket.call;
import static dev.starbridge.qa.station.NativeRocket.original;
import static dev.starbridge.qa.station.NativeRocket.require;

/** A player leaves the game in the seat of every Galacticraft vehicle and comes back. Seat, fuel and cargo have to be there. */
final class SeatCheck {
    private static final Set<String> VEHICLES = Set.of("EntitySpaceshipBase", "EntityAdvancedMotion", "EntityBuggy");
    private static final int FUEL = 500;
    private static final BlockPos DECK = new BlockPos(0, 200, 0);

    private final Map<String, Object> proof;
    private final Deque<String> waiting = new ArrayDeque<>();
    private final List<String> lost = new ArrayList<>();
    private ServerPlayer player;
    private Entity vehicle;
    private int since = -1;

    SeatCheck(Map<String, Object> proof) { this.proof = proof; }

    boolean tick(MinecraftServer server) throws Exception {
        var level = server.overworld();
        if (since < 0) {
            BlockPos.betweenClosed(DECK.offset(-9, -1, -9), DECK.offset(9, -1, 9))
                    .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
            for (var type : ForgeRegistries.ENTITY_TYPES) {
                var entity = type.create(level);
                if (entity != null && entity.getClass().getName().startsWith("retrofit.") && vehicle(original(entity))) waiting.add(type.toString());
            }
            require(!waiting.isEmpty(), "No Galacticraft vehicle found");
            player = CrewVoyage.join(server, "StationGuest");
            player.teleportTo(level, DECK.getX() + 4.5, DECK.getY(), DECK.getZ() + .5, 90, 0);
            since = server.getTickCount();
            return false;
        }
        for (var online : List.copyOf(server.getPlayerList().getPlayers())) {
            online.hasChangedDimension();
            online.serverLevel().getChunkSource().move(online);
            online.doTick();
        }
        String name = waiting.peek();
        switch (server.getTickCount() - since) {
            case 40 -> {
                for (var type : ForgeRegistries.ENTITY_TYPES) if (type.toString().equals(name)) vehicle = type.create(level);
                vehicle.moveTo(DECK.getX() + .5, DECK.getY() + .1, DECK.getZ() + .5);
                level.addFreshEntity(vehicle);
                fill();
            }
            case 45 -> {
                Object mirror = invoke(PLAYER_MIRROR, null, player, true);
                invoke(ENTITY_MOUNT, mirror, original(vehicle));
                invoke(PLAYER_SYNC_RIDING, null, player, mirror);
            }
            case 60 -> {
                var saved = vehicle.saveWithoutId(new CompoundTag());
                proof.put(name + " before", "seated " + (player.getVehicle() == vehicle) + " fuel " + fuel(vehicle)
                        + " saved " + saved.getCompound("legacy").size());
                CrewVoyage.leave(server, player);
            }
            case 80 -> player = CrewVoyage.join(server, "StationGuest");
            case 120 -> {
                vehicle = player.getVehicle();
                boolean kept = vehicle != null && fuel(vehicle) == (tank(original(vehicle)) == null ? -1 : FUEL) && cargo(vehicle);
                proof.put(name + " after", vehicle == null ? "on foot" : "seated, fuel " + fuel(vehicle) + " cargo " + cargo(vehicle));
                if (!kept) lost.add(name);
                player.stopRiding();
                level.getEntities(player, player.getBoundingBox().inflate(30)).forEach(Entity::discard);
                player.teleportTo(level, DECK.getX() + 4.5, DECK.getY(), DECK.getZ() + .5, 90, 0);
                waiting.remove();
                since = server.getTickCount();
                if (waiting.isEmpty()) {
                    require(lost.isEmpty(), "Lost when their pilot left the game: " + lost);
                    return true;
                }
            }
            default -> {}
        }
        return false;
    }

    private static boolean vehicle(Object original) {
        for (Class<?> type = original == null ? null : original.getClass(); type != null; type = type.getSuperclass())
            if (VEHICLES.contains(type.getSimpleName())) return true;
        return false;
    }

    private static Object tank(Object original) throws ReflectiveOperationException {
        var field = field(original, "fueltank");
        return field == null ? null : field.get(original);
    }

    private static Field field(Object original, String name) {
        for (Class<?> type = original.getClass(); type != null; type = type.getSuperclass())
            for (Field field : type.getDeclaredFields())
                if (field.getName().toLowerCase(Locale.ROOT).endsWith(name)) {
                    field.setAccessible(true);
                    return field;
                }
        return null;
    }

    private void fill() throws ReflectiveOperationException {
        Object original = original(vehicle);
        var variant = field(original, "rockettype"); // A rocket placed by a player always has one, and a hold of that size.
        var hold = field(original, "cargoitems");
        if (variant != null) {
            variant.set(original, variant.getType().getEnumConstants()[1]);
            hold.set(original, Array.newInstance(hold.getType().getComponentType(), (int) call(original, "func_70302_i_")));
            var item = hold.getType().getComponentType().getClassLoader().loadClass("net.minecraft.item.Item");
            Object diamond = item.getMethod("func_150899_d", int.class).invoke(null, 264);
            Object stack = hold.getType().getComponentType().getConstructor(item).newInstance(diamond);
            if (Array.getLength(hold.get(original)) > 0) Array.set(hold.get(original), 0, stack);
        }
        Object tank = tank(original(vehicle));
        if (tank == null) return;
        var loader = tank.getClass().getClassLoader();
        var fluid = loader.loadClass("net.minecraftforge.fluids.Fluid");
        Object water = loader.loadClass("net.minecraftforge.fluids.FluidRegistry").getField("WATER").get(null);
        call(tank, "setFluid", loader.loadClass("net.minecraftforge.fluids.FluidStack").getConstructor(fluid, int.class).newInstance(water, FUEL));
    }

    /** True as well for a vehicle that has no hold or one without slots. */
    private static boolean cargo(Entity entity) throws ReflectiveOperationException {
        Object original = original(entity);
        if (field(original, "rockettype") == null || (int) call(original, "func_70302_i_") == 0) return true;
        Object hold = field(original, "cargoitems").get(original);
        return hold != null && Array.get(hold, 0) != null;
    }

    /** -1 for a vehicle without a tank. */
    private static int fuel(Entity entity) throws ReflectiveOperationException {
        Object tank = tank(original(entity));
        return tank == null ? -1 : (int) call(tank, "getFluidAmount");
    }
}
