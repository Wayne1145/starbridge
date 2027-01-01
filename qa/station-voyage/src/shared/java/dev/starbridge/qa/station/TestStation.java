package dev.starbridge.qa.station;

import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.legacy.LegacyApis;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.station.StationLink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A new Advanced Rocketry station around the Earth: an iron deck with a helm, a chest and room for a launch pad. */
public record TestStation(int id, BlockPos helm, BlockPos pad, UUID ship) {
    /** The deck reaches this far from its middle, which is 4 blocks south-east of the helm. */
    public static final int DECK = 8;

    public static ServerLevel space(MinecraftServer server) {
        for (var level : server.getAllLevels()) if (StationLink.inSpace(level)) return level;
        throw new IllegalStateException("No world for Advanced Rocketry's space dimension");
    }

    /** Unpacks a {@link #register registered} station and puts a deck, a helm and a chest on it. */
    public static TestStation build(ServerLevel space, UUID captain, Object station) throws ReflectiveOperationException {
        unpack(station);
        Object middle = NativeRocket.call(station, "getSpawnLocation");
        int x = middle.getClass().getField("x").getInt(middle), z = middle.getClass().getField("z").getInt(middle);
        var deck = new BlockPos(x, 128, z);
        for (int dx = -DECK; dx <= DECK; dx++)
            for (int dz = -DECK; dz <= DECK; dz++) space.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.IRON_BLOCK.defaultBlockState());

        var helm = deck.offset(-4, 1, -4);
        space.setBlockAndUpdate(helm, Starbridge.SHIP_CORE.get().defaultBlockState());
        var core = (ShipCoreBlockEntity) space.getBlockEntity(helm);
        core.setOwner(captain);
        core.register();
        space.setBlockAndUpdate(helm.east(2), Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) space.getBlockEntity(helm.east(2))).setItem(0, new ItemStack(Items.DIAMOND, 17));
        var tier = ShipCoreBlockEntity.class.getDeclaredField("navigationTier");
        tier.setAccessible(true);
        tier.setInt(core, 2); // Calibration with a schematic has its own tests; Mars needs tier 2.
        charge(core);
        return new TestStation((int) LegacyContract.invoke(LegacyApis.STATION_ID, station), helm, deck.offset(2, 1, 2), core.id());
    }

    /** What the original station assembler does on the ground. */
    public static Object register() throws ReflectiveOperationException {
        Object station = LegacyContract.retrofitGameLoader().loadClass("zmaster587.advancedRocketry.stations.SpaceObject").getConstructor().newInstance();
        NativeRocket.call(LegacyContract.invoke(LegacyApis.SPACE_MANAGER, null), "registerSpaceObject", station, -1);
        return station;
    }

    /** What the launched station module does on reaching orbit, without the module's own blocks. */
    static void unpack(Object station) throws ReflectiveOperationException {
        var blocks = LegacyContract.retrofitGameLoader().loadClass("zmaster587.advancedRocketry.util.StorageChunk").getConstructor().newInstance();
        NativeRocket.call(station, "onModuleUnpack", blocks);
        NativeRocket.call(LegacyContract.invoke(LegacyApis.SPACE_MANAGER, null), "moveStationToBody", station, 0);
    }

    /** The original docking pads this station knows, and whether a returning rocket may choose them. */
    public List<String> dockingPads() throws ReflectiveOperationException {
        var pads = new ArrayList<String>();
        for (Object pad : (List<?>) NativeRocket.call(StationLink.stationAt(helm).orElseThrow().handle(), "getLandingPads")) {
            Object at = NativeRocket.call(pad, "getPos");
            pads.add(at.getClass().getField("x").getInt(at) + ", " + at.getClass().getField("z").getInt(at)
                    + " occupied " + NativeRocket.call(pad, "getOccupied") + " automatic " + NativeRocket.call(pad, "getAllowedForAutoLand"));
        }
        return pads;
    }

    /** A generator beside the helm does this in play. */
    public static void charge(ShipCoreBlockEntity core) {
        var energy = core.getCapability(ForgeCapabilities.ENERGY).resolve().orElseThrow();
        while (energy.receiveEnergy(200_000, false) > 0) { /* until full */ }
    }

    /** Whether something at rest at {@code x}, {@code y}, {@code z} stands on this deck. */
    public boolean carries(double x, double y, double z) {
        return Math.abs(x - helm.getX() - 4) <= DECK && Math.abs(z - helm.getZ() - 4) <= DECK && Math.abs(y - helm.getY()) < 4;
    }
}
