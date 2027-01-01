package dev.starbridge.orbit;

import dev.starbridge.Starbridge;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.rocketry.OriginalShipyard;
import dev.starbridge.compat.vs.VsShipBackend;
import dev.starbridge.compat.vs.VsShipBackend.StorageBounds;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.voyage.CabinPressure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Orbital flight happens in a real space dimension. A launch first parks the cabin above its
 * departure world (the VS ship has just been taken apart there); once VS has finished with that
 * hull, the cabin, its machines, loose entities and crew move together into Advanced Rocketry's
 * space dimension, where the rest of the flight runs. Landing assembles the VS ship from there.
 * Without that dimension the cabin stays above the departure world, as before.
 *
 * <p>Only moves cabins of voyages saved before stations became the ships. Removed in 0.4.0.</p>
 */
public final class OrbitSpace extends SavedData {
    /** Advanced Rocketry's shared space station dimension, as Retrofit 0.6.2 names it. */
    public static final String ADVANCED_ROCKETRY_SPACE = "retrofit:legacy_dim_-2";
    /** VS finishes a cabin detach and restores chunk updates for its viewers within about 60 ticks. */
    static final int SETTLE_TICKS = 70;
    private static final int HOLD_TICKS = 120;
    private static final int PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int CLEAR = PLACE | Block.UPDATE_SUPPRESS_DROPS;
    private static final VsShipBackend VS = new VsShipBackend();

    private static final Map<UUID, Integer> due = new HashMap<>();
    private static final Map<UUID, Hold> holds = new HashMap<>();
    private static final Map<UUID, Integer> reopen = new HashMap<>();
    private static final int REOPEN_TICKS = 40;
    private static final TicketType<ChunkPos> BERTH =
            TicketType.create("starbridge_orbit_berth", Comparator.comparingLong(ChunkPos::toLong), 400);
    private final Map<UUID, Integer> slots = new HashMap<>();
    private int nextSlot;

    private record Hold(ResourceKey<Level> world, Vec3 feet, int until) {}
    private record Cell(BlockPos from, BlockState state, CompoundTag data) {}

    private OrbitSpace() {}

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(OrbitSpace::tick);
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> { due.clear(); holds.clear(); reopen.clear(); });
    }

    /**
     * The dimension orbital flight uses: {@code -Dstarbridge.orbitDimension=<id>} overrides it,
     * {@code none} keeps cabins above their departure world.
     */
    public static Optional<ServerLevel> level(MinecraftServer server) {
        String id = System.getProperty("starbridge.orbitDimension", ADVANCED_ROCKETRY_SPACE).trim();
        if (id.isEmpty() || id.equalsIgnoreCase("none")) return Optional.empty();
        var location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty()
                : Optional.ofNullable(server.getLevel(ResourceKey.create(Registries.DIMENSION, location)));
    }

    private static OrbitSpace get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(OrbitSpace::load, OrbitSpace::new, "starbridge_orbit_space");
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        int now = server.getTickCount();
        guard(server, now);
        reopen(server, now);
        if (now % 5 != 0) return;
        var space = level(server).orElse(null);
        var ledger = OrbitLedger.get(server);
        due.keySet().removeIf(id -> !ledger.legs.containsKey(id));
        if (space == null) return;
        for (var flight : List.copyOf(ledger.legs.values())) {
            var core = CoreRegistry.find(flight.id).orElse(null);
            if (core == null || !(core.getLevel() instanceof ServerLevel level) || level == space) {
                due.remove(flight.id);
                continue;
            }
            int when = due.computeIfAbsent(flight.id, id -> now + SETTLE_TICKS);
            if (when - now > SETTLE_TICKS) continue;
            if (flight.suspended || LandingControl.pending(flight.id)) continue;
            var pilot = server.getPlayerList().getPlayer(flight.captain);
            if (pilot == null || !pilot.isAlive() || !core.authorized(pilot) || !OrbitModule.aboard(pilot, core)) continue;
            try {
                var box = OrbitModule.cabinBounds(core).orElse(null);
                if (box == null) continue;
                // A crew that cannot enter space would keep hundreds of berth chunks loaded for nothing.
                // Recheck every 5 s; each check draws on the cabin vent, so not more often.
                var refusal = refusal(core, box);
                if (refusal != null) {
                    OrbitModule.landingNotice(flight.id, refusal);
                    due.put(flight.id, now + 100 + SETTLE_TICKS);
                    continue;
                }
                // Load the berth in the background while VS settles; never generate it on this thread.
                var corner = get(server).berth(space, flight.from, flight.id, box);
                boolean loaded = warm(space, corner, box);
                if (now < when || !loaded) continue;
                boolean console = OrbitModule.hasConsole(flight.id);
                if (relocate(server, flight, core, space, corner) != null) {
                    due.remove(flight.id);
                    if (console) reopen.put(flight.id, now + REOPEN_TICKS);
                } else due.put(flight.id, now + 100);
            } catch (RuntimeException failure) {
                // Keep flying above the departure world and try again later.
                due.put(flight.id, now + 200);
                Starbridge.LOGGER.warn("Cabin {} stays above {} for now: {}", flight.id, level.dimension().location(), failure.toString());
            }
        }
    }

    /** Changing dimension closes the pilot's helm on the client; open it again once they have arrived. */
    private static void reopen(MinecraftServer server, int now) {
        if (reopen.isEmpty()) return;
        for (var entry : List.copyOf(reopen.entrySet())) {
            if (now < entry.getValue()) continue;
            reopen.remove(entry.getKey());
            var core = CoreRegistry.find(entry.getKey()).orElse(null);
            var flight = OrbitLedger.get(server).legs.get(entry.getKey());
            if (core == null || flight == null) continue;
            var pilot = server.getPlayerList().getPlayer(flight.captain);
            if (pilot == null || OrbitModule.hasConsole(core.id()) || !OrbitModule.aboard(pilot, core)) continue;
            try {
                OrbitModule.open(pilot, core);
            } catch (RuntimeException ignored) {
                // The pilot can open the helm again from the ship core.
            }
        }
    }

    /** Requests the berth's chunks with an expiring ticket; true once all are loaded. */
    private static boolean warm(ServerLevel space, BlockPos corner, StorageBounds box) {
        var chunks = space.getChunkSource();
        boolean loaded = true;
        int maxX = corner.getX() + box.maxX() - box.minX(), maxZ = corner.getZ() + box.maxZ() - box.minZ();
        for (int cx = corner.getX() >> 4; cx <= maxX >> 4; cx++)
            for (int cz = corner.getZ() >> 4; cz <= maxZ >> 4; cz++) {
                var pos = new ChunkPos(cx, cz);
                chunks.addRegionTicket(BERTH, pos, 0, pos);
                loaded &= chunks.getChunkNow(cx, cz) != null;
            }
        return loaded;
    }

    /**
     * Why the cabin must stay above its departure world for now, or {@code null}. Space has no air:
     * everyone aboard needs protection, and animals have none.
     */
    private static String refusal(ShipCoreBlockEntity core, StorageBounds box) {
        var source = (ServerLevel) core.getLevel();
        for (var player : source.players())
            if (OrbitModule.aboard(player, core) && exposed(player)) return "orbit.starbridge.space_needs_air";
        var area = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 3, box.maxZ() + 1);
        if (!source.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, area,
                e -> !(e instanceof net.minecraft.world.entity.player.Player)).isEmpty()) return "orbit.starbridge.space_creatures";
        return null;
    }

    /** Crew who would lose air in space: neither a working cabin vent nor an Advanced Rocketry suit protects them. */
    private static boolean exposed(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return false;
        if (CabinPressure.breathable(player)) return false;
        var head = ForgeRegistries.ITEMS.getKey(player.getItemBySlot(EquipmentSlot.HEAD).getItem());
        var chest = ForgeRegistries.ITEMS.getKey(player.getItemBySlot(EquipmentSlot.CHEST).getItem());
        return !(suitPart(head) && suitPart(chest));
    }

    private static boolean suitPart(ResourceLocation id) {
        return id != null && id.getNamespace().equals("advancedrocketry") && id.getPath().contains("space");
    }

    /** Keep arriving crew on their deck while the new dimension's chunks reach their client. */
    private static void guard(MinecraftServer server, int now) {
        if (holds.isEmpty()) return;
        for (var entry : List.copyOf(holds.entrySet())) {
            var player = server.getPlayerList().getPlayer(entry.getKey());
            var hold = entry.getValue();
            if (player == null || player.level().dimension() != hold.world || now > hold.until) {
                holds.remove(entry.getKey());
                continue;
            }
            if (player.getY() < hold.feet.y - 3 || player.position().distanceToSqr(hold.feet) > 32 * 32) {
                player.teleportTo(player.serverLevel(), hold.feet.x, hold.feet.y, hold.feet.z, player.getYRot(), player.getXRot());
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance = 0;
            }
        }
    }

    /**
     * Moves the cabin of {@code flight} into {@code space} at the loaded berth {@code corner}.
     * Returns the moved core, or {@code null} when the move has to wait: a rider is mounted, someone
     * aboard would have no air, an animal is aboard, or the berth is taken.
     */
    static ShipCoreBlockEntity relocate(MinecraftServer server, OrbitLedger.Leg flight, ShipCoreBlockEntity core,
                                        ServerLevel space, BlockPos corner) {
        var source = (ServerLevel) core.getLevel();
        var box = OrbitModule.cabinBounds(core).orElseThrow(() -> new IllegalStateException("cabin bounds"));
        boolean original = OriginalShipyard.cabinBounds(core).isPresent();
        var area = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 3, box.maxZ() + 1);
        List<ServerPlayer> crew = new ArrayList<>();
        for (var player : List.copyOf(source.players())) {
            if (!OrbitModule.aboard(player, core)) continue;
            if (player.isPassenger() || player.isVehicle()) return null;
            crew.add(player);
        }
        var refusal = refusal(core, box);
        if (refusal != null) {
            OrbitModule.landingNotice(flight.id, refusal);
            return null;
        }
        int width = box.maxX() - box.minX() + 1, height = box.maxY() - box.minY() + 1, depth = box.maxZ() - box.minZ() + 1;
        if (!clear(space, corner, corner.offset(width - 1, height - 1, depth - 1))) {
            get(server).slots.remove(flight.id);
            get(server).setDirty();
            return null;
        }
        var offset = corner.subtract(new BlockPos(box.minX(), box.minY(), box.minZ()));

        // Capture everything before changing either world.
        List<Cell> cells = new ArrayList<>();
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!source.hasChunkAt(pos)) throw new IllegalStateException("cabin chunk unloaded");
            var state = source.getBlockState(pos);
            if (state.isAir()) continue;
            var entity = source.getBlockEntity(pos);
            cells.add(new Cell(pos.immutable(), state, entity == null ? null : entity.saveWithFullMetadata()));
        }
        List<Entity> loose = source.getEntities((Entity) null, area,
                e -> !(e instanceof net.minecraft.world.entity.player.Player) && !e.isPassenger()
                        && e.getSelfAndPassengers().noneMatch(p -> p instanceof net.minecraft.world.entity.player.Player));
        List<CompoundTag> looseData = new ArrayList<>();
        for (var entity : loose) {
            var tag = new CompoundTag();
            if (entity.save(tag)) looseData.add(OrbitBerths.shift(tag, offset));
        }
        BlockPos oldCore = core.getBlockPos(), newCore = oldCore.offset(offset);

        // The old core must leave the registry before its copy registers under the same identity.
        core.release();
        clear(source, cells, BlockPos.ZERO);
        ShipCoreBlockEntity moved;
        try {
            place(space, cells, offset);
            if (!(space.getBlockEntity(newCore) instanceof ShipCoreBlockEntity copy) || !copy.id().equals(flight.id))
                throw new IllegalStateException("console did not arrive");
            moved = copy;
        } catch (RuntimeException failure) {
            clear(space, cells, offset);
            place(source, cells, BlockPos.ZERO);
            if (source.getBlockEntity(oldCore) instanceof ShipCoreBlockEntity back) back.register();
            throw failure;
        }
        moved.register();
        BlockPos min = corner, max = corner.offset(width - 1, height - 1, depth - 1);
        if (original) OriginalShipyard.rebind(moved, min, max);
        else OrbitModule.bindCabin(moved, min, max);

        for (var entity : loose) entity.getSelfAndPassengers().toList().forEach(Entity::discard);
        for (var tag : looseData) {
            var copy = EntityType.loadEntityRecursive(tag, space, e -> e);
            if (copy != null) space.tryAddFreshEntityWithPassengers(copy);
        }
        int until = server.getTickCount() + HOLD_TICKS;
        for (var player : crew) {
            var feet = player.position().add(offset.getX(), offset.getY(), offset.getZ());
            player.teleportTo(space, feet.x, feet.y, feet.z, player.getYRot(), player.getXRot());
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
            holds.put(player.getUUID(), new Hold(space.dimension(), feet, until));
        }
        OrbitModule.relocated(moved, new StorageBounds(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ()));
        server.overworld().getDataStorage().save();
        Starbridge.LOGGER.info("Cabin {} entered orbit in {} at {} with {} crew", flight.id, space.dimension().location(), min.toShortString(), crew.size());
        return moved;
    }

    private static void place(ServerLevel level, List<Cell> cells, BlockPos offset) {
        for (var cell : cells) level.setBlock(cell.from.offset(offset), cell.state, PLACE);
        for (var cell : cells) {
            if (cell.data == null) continue;
            var to = cell.from.offset(offset);
            var entity = level.getBlockEntity(to);
            if (entity == null) throw new IllegalStateException("machine at " + cell.from.toShortString() + " did not arrive");
            var data = cell.data.copy();
            data.putInt("x", to.getX());
            data.putInt("y", to.getY());
            data.putInt("z", to.getZ());
            entity.load(data);
            entity.setChanged();
        }
    }

    private static void clear(ServerLevel level, List<Cell> cells, BlockPos offset) {
        for (var cell : cells) {
            var pos = cell.from.offset(offset);
            var entity = level.getBlockEntity(pos);
            if (entity != null) {
                Clearable.tryClear(entity);
                level.removeBlockEntity(pos);
            }
        }
        for (int i = cells.size() - 1; i >= 0; i--) level.setBlock(cells.get(i).from.offset(offset), Blocks.AIR.defaultBlockState(), CLEAR);
    }

    /** The berth this ship's slot gives; a taken slot is dropped by {@link #relocate} and the next one tried. */
    private BlockPos berth(ServerLevel space, String origin, UUID ship, StorageBounds box) {
        int width = box.maxX() - box.minX() + 1, height = box.maxY() - box.minY() + 1, depth = box.maxZ() - box.minZ() + 1;
        int slot = slots.computeIfAbsent(ship, ignored -> { setDirty(); return nextSlot++; });
        var c = OrbitBerths.corner(origin, slot, width, height, depth, space.getMinBuildHeight(), space.getMaxBuildHeight());
        var corner = new BlockPos(c.x(), c.y(), c.z());
        var far = corner.offset(width - 1, height - 1, depth - 1);
        if (!space.getWorldBorder().isWithinBounds(corner) || !space.getWorldBorder().isWithinBounds(far))
            throw new IllegalStateException("orbital berth outside the world border");
        return corner;
    }

    /** Checks loaded chunks section by section; an unloaded or non-empty section counts as taken. */
    private static boolean clear(ServerLevel space, BlockPos min, BlockPos max) {
        var area = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
        if (VS.intersectsShip(space, area) || !space.getEntities((Entity) null, area, e -> true).isEmpty()) return false;
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++)
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                var chunk = space.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) return false;
                for (int sy = min.getY() >> 4; sy <= max.getY() >> 4; sy++)
                    if (!chunk.getSection(chunk.getSectionIndexFromSectionY(sy)).hasOnlyAir()) return false;
            }
        return true;
    }

    private static OrbitSpace load(CompoundTag tag) {
        var data = new OrbitSpace();
        data.nextSlot = tag.getInt("Next");
        for (var row : tag.getList("Berths", Tag.TAG_COMPOUND)) {
            var berth = (CompoundTag) row;
            if (berth.hasUUID("Ship")) data.slots.put(berth.getUUID("Ship"), berth.getInt("Slot"));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        var rows = new ListTag();
        slots.forEach((ship, slot) -> {
            var row = new CompoundTag();
            row.putUUID("Ship", ship);
            row.putInt("Slot", slot);
            rows.add(row);
        });
        tag.putInt("Next", nextSlot);
        tag.put("Berths", rows);
        return tag;
    }
}
