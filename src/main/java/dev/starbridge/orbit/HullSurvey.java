package dev.starbridge.orbit;

import dev.starbridge.compat.vs.VsShipBackend.StorageBounds;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * Reads the live build in bounded slices. Neither block entity nor inventory data goes over the
 * wire. Each sample cell shows its highest block, which is what an outside observer sees, and
 * cells buried inside the hull are dropped before sending.
 */
final class HullSurvey {
    /** Grid cells before culling; a 19 × 8 × 300 cabin samples every second block. */
    static final int MAX_SAMPLES = 12_288;
    /** Worst-case wire size of one voxel: three shorts, three bytes and a block id varint. */
    static final int VOXEL_BYTES = 12;
    private static final int BLOCKS_PER_TICK = 16_384;
    private final StorageBounds bounds;
    private final int width, height, depth, stride, columns, layers, cells;
    private final List<OrbitWire.Voxel> voxels = new ArrayList<>();
    private int cell, offset, best = -1;

    static void validate(StorageBounds b) {
        long w = (long) b.maxX() - b.minX() + 1,
                h = (long) b.maxY() - b.minY() + 1,
                d = (long) b.maxZ() - b.minZ() + 1;
        if (w < 1 || h < 1 || d < 1 || Math.max(w, Math.max(h, d)) > 320 || w * h * d > 2_025_000)
            throw new IllegalArgumentException("orbit.starbridge.bounds");
    }

    /** The smallest sampling step that keeps the grid within {@link #MAX_SAMPLES} cells. */
    static int stride(int width, int height, int depth) {
        int step = 1;
        while ((long) ceil(width, step) * ceil(height, step) * ceil(depth, step) > MAX_SAMPLES) step++;
        return step;
    }

    HullSurvey(StorageBounds bounds) {
        validate(bounds);
        this.bounds = bounds;
        width = bounds.maxX() - bounds.minX() + 1;
        height = bounds.maxY() - bounds.minY() + 1;
        depth = bounds.maxZ() - bounds.minZ() + 1;
        stride = stride(width, height, depth);
        columns = ceil(width, stride);
        layers = ceil(height, stride);
        cells = columns * layers * ceil(depth, stride);
    }

    private static int ceil(int n, int d) {
        return (n + d - 1) / d;
    }

    boolean progress(ServerLevel level) {
        var at = new BlockPos.MutableBlockPos();
        int remaining = BLOCKS_PER_TICK;
        while (cell < cells && remaining > 0) {
            int x = cell % columns * stride,
                    y = cell / columns % layers * stride,
                    z = cell / (columns * layers) * stride;
            int w = Math.min(stride, width - x),
                    h = Math.min(stride, height - y),
                    d = Math.min(stride, depth - z);
            int volume = w * h * d;
            while (offset < volume && remaining > 0) {
                at.set(
                        bounds.minX() + x + offset % w,
                        bounds.minY() + y + offset / (w * d),
                        bounds.minZ() + z + offset / w % d);
                if (!level.hasChunkAt(at)) return false;
                var state = level.getBlockState(at);
                offset++;
                remaining--;
                // Offsets rise layer by layer, so the last solid block seen is the highest one.
                if (!state.isAir()) best = Block.getId(state);
            }
            if (offset == volume) {
                if (best >= 0) voxels.add(new OrbitWire.Voxel(x, y, z, w, h, d, best));
                offset = 0;
                best = -1;
                cell++;
            }
        }
        return cell == cells;
    }

    OrbitWire.Hull result(UUID ship) {
        return new OrbitWire.Hull(ship, width, height, depth, surface(voxels, stride));
    }

    /** Drops cells whose six neighbours are all occupied; they can never be seen. */
    static List<OrbitWire.Voxel> surface(List<OrbitWire.Voxel> cells, int stride) {
        var occupied = new HashSet<Long>(cells.size() * 2);
        for (var v : cells) occupied.add(key(v.x() / stride, v.y() / stride, v.z() / stride));
        var visible = new ArrayList<OrbitWire.Voxel>();
        for (var v : cells) {
            int a = v.x() / stride, b = v.y() / stride, c = v.z() / stride;
            boolean buried = occupied.contains(key(a - 1, b, c)) && occupied.contains(key(a + 1, b, c))
                    && occupied.contains(key(a, b - 1, c)) && occupied.contains(key(a, b + 1, c))
                    && occupied.contains(key(a, b, c - 1)) && occupied.contains(key(a, b, c + 1));
            if (!buried) visible.add(v);
        }
        return List.copyOf(visible);
    }

    private static long key(int a, int b, int c) {
        return ((long) (a + 1) & 0x1fffff) << 42 | ((long) (b + 1) & 0x1fffff) << 21 | ((long) (c + 1) & 0x1fffff);
    }
}
