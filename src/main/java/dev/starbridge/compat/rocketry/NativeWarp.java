package dev.starbridge.compat.rocketry;

import dev.starbridge.compat.legacy.LegacyContract;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import static dev.starbridge.compat.legacy.LegacyApis.WARP_MONITOR;

/**
 * Advanced Rocketry's own warp monitor and the Starbridge helm both move stations. Both work by
 * default; {@code /gamerule starbridgeNativeWarp false} leaves station voyages to the helm.
 */
public final class NativeWarp {
    public static GameRules.Key<GameRules.BooleanValue> RULE;

    private NativeWarp() {}

    public static void register() {
        RULE = GameRules.register("starbridgeNativeWarp", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
        MinecraftForge.EVENT_BUS.addListener(NativeWarp::use);
    }

    private static void use(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || event.getLevel().getGameRules().getBoolean(RULE)) return;
        var tile = event.getLevel().getBlockEntity(event.getPos());
        if (tile == null) return;
        try {
            Object legacy = OriginalRocketApi.call(tile, "legacyTile");
            if (legacy == null || !LegacyContract.type(WARP_MONITOR).isInstance(legacy)) return;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException notLegacy) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        event.getEntity().displayClientMessage(Component.translatable("nav.starbridge.native_warp_off"), true);
    }
}
