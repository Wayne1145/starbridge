package dev.starbridge.qa.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;

import java.util.Map;
import java.util.TreeMap;

import static dev.starbridge.qa.station.NativeRocket.require;

/**
 * The Moon's own monsters must live there. Advanced Rocketry's vacuum used to kill them within seconds of appearing, and
 * hundreds of dropped items slowed the server down.
 */
final class MoonMonsters {
    private static final int TICKS = 1_200;
    private final Map<String, Object> proof;
    private final Map<String, Integer> joined = new TreeMap<>(), killed = new TreeMap<>();
    private ServerLevel moon;
    private ServerPlayer player;
    private int began = -1;

    MoonMonsters(Map<String, Object> proof) { this.proof = proof; }

    private static boolean original(Entity entity) {
        return entity instanceof LivingEntity && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals("galacticraftcore");
    }

    private void join(EntityJoinLevelEvent event) {
        if (event.getLevel() == moon && original(event.getEntity())) joined.merge(event.getEntity().getType().toShortString(), 1, Integer::sum);
    }

    private void leave(EntityLeaveLevelEvent event) {
        var entity = event.getEntity();
        if (event.getLevel() == moon && original(entity) && ((LivingEntity) entity).getHealth() <= 0)
            killed.merge(entity.getType().toShortString(), 1, Integer::sum);
    }

    boolean tick(MinecraftServer server) throws Exception {
        if (began < 0) {
            TestStation.space(server);
            moon = server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation("retrofit", "legacy_dim_-28")));
            player = CrewVoyage.join(server, "StationCaptain");
            player.setGameMode(GameType.CREATIVE);
            MinecraftForge.EVENT_BUS.addListener(this::join);
            MinecraftForge.EVENT_BUS.addListener(this::leave);
            player.teleportTo(moon, 40.5, 90, 40.5, 0, 0);
            player.getAbilities().flying = true;
            began = server.getTickCount();
        }
        player.hasChangedDimension();
        player.serverLevel().getChunkSource().move(player);
        player.doTick();
        if (server.getTickCount() - began < TICKS) return false;
        int items = 0, alive = 0;
        for (var entity : moon.getAllEntities()) {
            if (entity instanceof ItemEntity) items++;
            else if (original(entity)) alive++;
        }
        proof.put("joined", joined);
        proof.put("killed", killed);
        proof.put("alive", alive);
        proof.put("items", items);
        int dead = killed.values().stream().mapToInt(Integer::intValue).sum();
        require(alive > 10, "Only " + alive + " monsters are left on the Moon");
        require(dead <= 5, dead + " monsters died with nobody near them");
        return true;
    }
}
