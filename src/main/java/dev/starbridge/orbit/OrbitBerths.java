package dev.starbridge.orbit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Parking places in the shared orbital dimension. Advanced Rocketry keeps every space station in
 * one dimension near its origin, so cabins park millions of blocks away from them. Each departure
 * world gets its own region of that dimension, and each ship one slot inside it.
 */
public final class OrbitBerths {
    /** First region corner; AR places its stations around the origin, far closer than this. */
    static final int ORIGIN = 4_000_000;
    /** Side of one departure world's region. */
    static final int REGION = 131_072;
    /** Distance between two ship slots; wider than the largest passable hull (302). */
    static final int SPACING = 384;
    static final int ROW = 128;
    static final int ROWS = 320;
    static final int REGIONS = 64;
    /** Preferred cabin centre height. Every original world can store decks around it. */
    static final int CENTRE_Y = 128;

    public record Corner(int x, int y, int z) {}

    private OrbitBerths() {}

    /** Stable region of the departure world {@code origin} (a star chart key). */
    static int region(String origin) {
        return Math.floorMod(origin.hashCode(), REGIONS);
    }

    /** Minimum corner of a {@code width × height × depth} cabin in {@code slot} of {@code origin}'s region. */
    static Corner corner(String origin, int slot, int width, int height, int depth, int minBuild, int maxBuild) {
        if (width < 1 || height < 1 || depth < 1 || width >= SPACING || depth >= SPACING)
            throw new IllegalArgumentException("Cabin does not fit an orbital berth");
        if (height > maxBuild - minBuild - 16)
            throw new IllegalArgumentException("Cabin is taller than the orbital dimension");
        int region = region(origin);
        int place = Math.floorMod(slot, ROW * ROWS);
        int x = ORIGIN + (region % 8) * REGION + (place % ROW) * SPACING;
        int z = ORIGIN + (region / 8) * REGION + (place / ROW) * SPACING;
        int centre = Math.max(minBuild + 8 + height / 2, Math.min(maxBuild - 8 - (height - height / 2), CENTRE_Y));
        return new Corner(x - width / 2, centre - height / 2, z - depth / 2);
    }

    /** Moves a saved entity, its hanging block and its passengers by {@code offset}. */
    static CompoundTag shift(CompoundTag tag, BlockPos offset) {
        var pos = tag.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() == 3) {
            var moved = new ListTag();
            moved.add(DoubleTag.valueOf(pos.getDouble(0) + offset.getX()));
            moved.add(DoubleTag.valueOf(pos.getDouble(1) + offset.getY()));
            moved.add(DoubleTag.valueOf(pos.getDouble(2) + offset.getZ()));
            tag.put("Pos", moved);
        }
        if (tag.contains("TileX", Tag.TAG_INT)) {
            tag.putInt("TileX", tag.getInt("TileX") + offset.getX());
            tag.putInt("TileY", tag.getInt("TileY") + offset.getY());
            tag.putInt("TileZ", tag.getInt("TileZ") + offset.getZ());
        }
        for (var passenger : tag.getList("Passengers", Tag.TAG_COMPOUND)) shift((CompoundTag) passenger, offset);
        return tag;
    }
}
