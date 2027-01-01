package dev.starbridge.orbit;

import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.vs.VsShipBackend;
import dev.starbridge.compat.vs.VsShipBackend.StorageBounds;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Measures each ship block by block, a few thousand blocks per tick, and keeps the last result.
 * The helm asks for a rating when the star chart opens; a launch needs one taken recently from the
 * same hull.
 */
public final class ShipRatings {
    /** A rating older than this (ticks) is measured again before launch. */
    public static final long FRESH_TICKS = 1_200;
    private static final int BLOCKS_PER_TICK = 4_096;
    /** Hulls up to this many cells (e.g. 64×32×32) are measured at once instead of over several ticks. */
    static final int SYNC_CELLS = 65_536;
    /** The plain and the advanced motor. */
    private static final java.util.Set<ResourceLocation> MOTORS = java.util.Set.of(
            new ResourceLocation("advancedrocketry", "rocketmotor"), new ResourceLocation("advancedrocketry", "tile.advrocket"));
    private static final ResourceLocation TANK = new ResourceLocation("advancedrocketry", "fueltank");
    private static final ResourceLocation SEAT = new ResourceLocation("advancedrocketry", "seat");
    private static final ResourceLocation GUIDANCE = new ResourceLocation("advancedrocketry", "tile.guidancecomputer");
    private static final VsShipBackend SHIPS = new VsShipBackend();
    /** Keeps a hull chunk loaded while it is measured; expires by itself so nothing has to release it. */
    private static final TicketType<ChunkPos> MEASURE =
            TicketType.create("starbridge_rating", java.util.Comparator.comparingLong(ChunkPos::toLong), 300);
    /** A chunk that is still not loaded after this many ticks abandons the measurement. */
    static final int WAIT_TICKS = 200;

    private record Measured(ShipRating rating, String dimension, StorageBounds bounds, long tick) {}
    private static final Map<UUID, Measured> RESULTS = new HashMap<>();
    private static final Map<UUID, Scan> SCANS = new HashMap<>();

    private ShipRatings() {}

    /** A rating of this hull, as it stands now, taken within {@link #FRESH_TICKS}. */
    public static Optional<ShipRating> fresh(ShipCoreBlockEntity core) {
        var measured = RESULTS.get(core.id());
        var bounds = bounds(core);
        if (measured == null || bounds.isEmpty() || !(core.getLevel() instanceof ServerLevel level)) return Optional.empty();
        boolean same = measured.bounds().equals(bounds.get()) && measured.dimension().equals(level.dimension().location().toString());
        return same && level.getGameTime() - measured.tick() <= FRESH_TICKS ? Optional.of(measured.rating()) : Optional.empty();
    }

    /** The most recent rating for display, even if it is old. */
    public static Optional<ShipRating> last(ShipCoreBlockEntity core) {
        return Optional.ofNullable(RESULTS.get(core.id())).map(Measured::rating);
    }

    /** Fresh rating, or starts measuring and returns empty. */
    public static Optional<ShipRating> request(ShipCoreBlockEntity core) {
        var fresh = fresh(core);
        if (fresh.isPresent()) return fresh;
        if (SCANS.containsKey(core.id()) || !(core.getLevel() instanceof ServerLevel level)) return Optional.empty();
        var bounds = bounds(core);
        if (bounds.isEmpty()) return Optional.empty();
        var scan = new Scan(core, level, bounds.get());
        // Ordinary hulls are measured on the spot, so a launch or a computer order never waits.
        if (scan.volume <= SYNC_CELLS) {
            scan.advance(SYNC_CELLS);
            if (scan.done()) return Optional.of(finish(scan));
            // A hull chunk is not loaded; it was requested and the rest is measured over the next ticks.
        }
        SCANS.put(core.id(), scan);
        return Optional.empty();
    }

    private static ShipRating finish(Scan scan) {
        var rating = scan.rating();
        RESULTS.put(scan.core.id(), new Measured(rating, scan.level.dimension().location().toString(), scan.bounds, scan.level.getGameTime()));
        scan.core.applyRating(rating);
        return rating;
    }

    public static boolean measuring(ShipCoreBlockEntity core) { return SCANS.containsKey(core.id()); }

    static void tick(MinecraftServer server) {
        if (SCANS.isEmpty()) return;
        int budget = BLOCKS_PER_TICK;
        for (var iterator = SCANS.entrySet().iterator(); iterator.hasNext() && budget > 0; ) {
            var scan = iterator.next().getValue();
            if (scan.core.isRemoved() || scan.core.getLevel() != scan.level) { iterator.remove(); continue; }
            budget = scan.advance(budget);
            if (scan.done()) {
                iterator.remove();
                finish(scan);
            } else if (scan.waitingSince >= 0 && scan.level.getGameTime() - scan.waitingSince > WAIT_TICKS) {
                iterator.remove(); // The chunk never loaded; measure again on the next request.
            }
        }
    }

    static void clear() {
        RESULTS.clear();
        SCANS.clear();
    }

    /** The blocks that fly: the fixed orbital cabin, or the physical VS ship before lift-off. */
    private static Optional<StorageBounds> bounds(ShipCoreBlockEntity core) {
        var cabin = OrbitModule.cabinBounds(core);
        if (cabin.isPresent()) return cabin;
        if (!(core.getLevel() instanceof ServerLevel level)) return Optional.empty();
        try {
            if (!SHIPS.probe().available()) return Optional.empty();
            return SHIPS.inspect(level, core.getBlockPos()).flatMap(ship -> SHIPS.storageBoundsById(level, ship.shipId()));
        } catch (RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    private static final class Scan {
        final ShipCoreBlockEntity core;
        final ServerLevel level;
        final StorageBounds bounds;
        final long volume;
        long index;
        int hull, engines, tanks, seats;
        boolean guidance;
        /** Game time a requested chunk started loading, or -1 while scanning. */
        long waitingSince = -1;
        private long requested = Long.MIN_VALUE;

        Scan(ShipCoreBlockEntity core, ServerLevel level, StorageBounds bounds) {
            this.core = core;
            this.level = level;
            this.bounds = bounds;
            volume = (long) (bounds.maxX() - bounds.minX() + 1) * (bounds.maxY() - bounds.minY() + 1) * (bounds.maxZ() - bounds.minZ() + 1);
        }

        int advance(int budget) {
            int width = bounds.maxX() - bounds.minX() + 1, depth = bounds.maxZ() - bounds.minZ() + 1;
            var at = new BlockPos.MutableBlockPos();
            while (budget > 0 && index < volume) {
                long layer = index / ((long) width * depth), rest = index % ((long) width * depth);
                at.set(bounds.minX() + (int) (rest % width), bounds.minY() + (int) layer, bounds.minZ() + (int) (rest / width));
                // Long hulls reach past the pilot's loaded area. Loading a chunk here would stall the
                // server tick, so ask for it and resume once it is in memory.
                if (!level.hasChunkAt(at)) {
                    var chunk = new ChunkPos(at);
                    if (requested != chunk.toLong()) {
                        level.getChunkSource().addRegionTicket(MEASURE, chunk, 1, chunk);
                        requested = chunk.toLong();
                    }
                    if (waitingSince < 0) waitingSince = level.getGameTime();
                    return budget;
                }
                waitingSince = -1;
                var state = level.getBlockState(at);
                index++;
                budget--;
                if (state.isAir()) continue;
                hull++;
                var id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
                if (MOTORS.contains(id)) engines++;
                else if (TANK.equals(id)) tanks++;
                else if (SEAT.equals(id)) seats++;
                else if (GUIDANCE.equals(id)) guidance = true;
            }
            return budget;
        }

        boolean done() { return index >= volume; }

        ShipRating rating() { return new ShipRating(Math.max(1, hull), engines, tanks, seats, guidance); }
    }
}
