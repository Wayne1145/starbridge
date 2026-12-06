package dev.starbridge.voyage;

import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.galacticraft.OriginalNavigationTech;
import dev.starbridge.compat.galacticraft.OriginalNavigationTech.Sample;
import dev.starbridge.compat.galacticraft.OriginalStarMap;
import dev.starbridge.compat.galacticraft.OriginalWorkbenchNavigation;
import dev.starbridge.orbit.OrbitModule;
import dev.starbridge.transit.HullTransit;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;

/** Server-side reading of the originals. The request just identifies what the player saw. */
public final class NavigationCalibration {
    public enum Result {
        LEARNED,
        BOUND,
        OWNER,
        KNOWN,
        CHANGED,
        RETURN,
        DENIED,
        UNKNOWN
    }

    private static final int MISSING = -1;
    // Negative sources preserve the existing wire shape and are never interpreted as slots.
    private static final int WORKBENCH = -2;

    public record Entry(Sample sample, int slot) {
        public boolean fromWorkbench() { return slot == WORKBENCH; }
        public boolean available() { return fromWorkbench() || usableSlot(slot); }
    }

    public record Choice(ResourceLocation item, int metadata, int slot) {}

    private NavigationCalibration() {}

    /**
     * One entry per known proof. When several carried items match, a rocket still free for
     * {@code core} wins over one already bound to another ship.
     */
    public static List<Entry> entries(ServerPlayer player, java.util.UUID core) {
        var held = new HashMap<ResourceLocation, Entry>();
        var blocked = new java.util.HashSet<ResourceLocation>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (!usableSlot(slot)) continue;
            var stack = player.getInventory().getItem(slot);
            var found = OriginalNavigationTech.inspect(stack);
            if (found.isPresent()) {
                var sample = found.get();
                boolean bound = sample.rocket() && ShipCoreBlockEntity.boundElsewhere(stack, core);
                if (!held.containsKey(sample.item()) || (!bound && blocked.contains(sample.item()))) {
                    held.put(sample.item(), new Entry(sample, slot));
                    if (bound) blocked.add(sample.item()); else blocked.remove(sample.item());
                }
            }
        }
        var unlocked = OriginalWorkbenchNavigation.unlocked(player);
        return OriginalNavigationTech.examples().stream()
                .map(sample -> held.getOrDefault(sample.item(),
                        new Entry(sample, unlocked.contains(sample) ? WORKBENCH : MISSING)))
                .toList();
    }

    private static boolean usableSlot(int slot) {
        return (slot >= 0 && slot < 36) || slot == 40;
    }

    public static Result apply(
            ServerPlayer player, ShipCoreBlockEntity core, String destination, Choice choice) {
        if (!VoyageNetwork.permitted(player, core)) return Result.DENIED;
        var port = OriginalStarMap.ports(player.serverLevel().getServer()).get(destination);
        if (port == null || port.dimension() == null) return Result.UNKNOWN;
        if (core.navigationTier() >= port.tier()) return Result.KNOWN;
        if (player.distanceToSqr(Vec3.atCenterOf(core.getBlockPos())) > 36
                && !OrbitModule.aboard(player, core)
                && !HullTransit.isAboard(player, core)) return Result.RETURN;
        if (choice.slot() == WORKBENCH) {
            // The client identifies an entry. The workbench pages belong to this connection's player.
            var proof = OriginalWorkbenchNavigation.unlocked(player).stream()
                    .filter(sample -> matches(sample, choice, port.tier()))
                    .findFirst();
            if (proof.isEmpty()) return Result.CHANGED;
            // A NASA page is this player's own unlock: it calibrates only ships they own.
            if (!player.getUUID().equals(core.owner())) return Result.OWNER;
            return core.learnNavigationTechnology(proof.get().stack()) ? Result.LEARNED : Result.KNOWN;
        }
        if (!usableSlot(choice.slot())) return Result.CHANGED;
        var stack = player.getInventory().getItem(choice.slot());
        var sample = OriginalNavigationTech.inspect(stack);
        if (sample.isEmpty() || !matches(sample.get(), choice, port.tier())) return Result.CHANGED;
        return switch (core.learnFromCarried(stack, player.getAbilities().instabuild)) {
            case LEARNED -> Result.LEARNED;
            case BOUND -> Result.BOUND;
            case KNOWN -> Result.KNOWN;
        };
    }

    private static boolean matches(Sample sample, Choice choice, int requiredTier) {
        return sample.item().equals(choice.item()) && sample.metadata() == choice.metadata()
                && sample.tier() >= requiredTier;
    }
}
