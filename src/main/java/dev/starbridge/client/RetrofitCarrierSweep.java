package dev.starbridge.client;

import dev.starbridge.Starbridge;

import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Works around a client leak in Retrofit 0.6.x. {@code LegacyEntityCore} files each legacy
 * entity in a hash map and only then gives it the server's entity id. A 1.7.10 entity hashes by
 * that id, so the later {@code HOSTS.remove} misses. Retrofit then "removes" the same entity at
 * the start of every client tick for the rest of the session. For an Advanced Rocketry rocket
 * that call throws in {@code setDead}, which logs two lines per rocket per tick and cost frame
 * time after a rocket launch. Rebuilding the map drops the stale entries once Retrofit has had
 * one chance to process them.
 */
@Mod.EventBusSubscriber(modid = Starbridge.ID, value = Dist.CLIENT)
public final class RetrofitCarrierSweep {
    private static final int PERIOD = 20;
    private static final Set<Object> PENDING = Collections.newSetFromMap(new IdentityHashMap<>());
    private static Map<Object, Entity> hosts;
    private static boolean unavailable;
    private static int ticks;

    private RetrofitCarrierSweep() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        // Retrofit sweeps removed carriers at START; prune at END so each one has been through it.
        if (event.phase != TickEvent.Phase.END || unavailable || ++ticks % PERIOD != 0) return;
        var map = hosts();
        if (map == null) return;
        int dropped;
        synchronized (map) {
            if (map.isEmpty() && PENDING.isEmpty()) return;
            dropped = prune(map, Entity::isRemoved, PENDING);
        }
        if (dropped > 0) Starbridge.LOGGER.debug("Released {} removed Retrofit entities", dropped);
    }

    /**
     * Drops entries whose value was already removed at the previous call, then reinserts the rest
     * so that each key sits in the bucket of its current hash. Returns how many were dropped.
     */
    static <K, V> int prune(Map<K, V> hosts, Predicate<? super V> removed, Set<Object> pending) {
        List<Map.Entry<K, V>> live = new ArrayList<>(hosts.size());
        Set<Object> waiting = Collections.newSetFromMap(new IdentityHashMap<>());
        int dropped = 0;
        for (var entry : hosts.entrySet()) {
            K key = entry.getKey();
            V host = entry.getValue();
            if (key == null || host == null) continue;
            if (removed.test(host)) {
                if (pending.contains(host)) {
                    dropped++;
                    continue;
                }
                waiting.add(host);
            }
            live.add(Map.entry(key, host));
        }
        pending.clear();
        pending.addAll(waiting);
        if (dropped == 0) return 0;
        hosts.clear();
        for (var entry : live) hosts.put(entry.getKey(), entry.getValue());
        return dropped;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Entity> hosts() {
        if (hosts != null) return hosts;
        if (!ModList.get().isLoaded("retrofit")) {
            unavailable = true;
            return null;
        }
        try {
            Field field = Class.forName("retrofit.forge.world.LegacyEntityCore").getDeclaredField("HOSTS");
            field.setAccessible(true);
            hosts = (Map<Object, Entity>) field.get(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            unavailable = true;
            Starbridge.LOGGER.info("Retrofit entity table not found; removed-entity cleanup is off: {}", e.toString());
        }
        return hosts;
    }
}
