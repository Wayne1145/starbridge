package dev.starbridge.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Original planet ground and dungeon spawners share a block ID, so Retrofit ticks every ground block of the Moon or
 * Mars. Only the metadata that the original block gives a tile entity needs a ticker.
 */
@Pseudo
@Mixin(targets = "retrofit.forge.world.LegacyBlock$WithTile", remap = false)
abstract class OriginalGroundTickerMixin {
    /** Retrofit 0.6.2-beta caches 0 = unknown, 1 = tick, 2 = no ticker per block and metadata. */
    @Shadow @Final private byte[] ticking;

    @Inject(method = "ticks(I)Z", at = @At("HEAD"), require = 1, remap = false)
    private void starbridge$askOriginal(
            int metadata, CallbackInfoReturnable<Boolean> callback) {
        if (ticking[metadata] != 0) return;
        try {
            Object original = getClass().getMethod("legacyBlock").invoke(this);
            if (Boolean.FALSE.equals(
                    original.getClass()
                            .getMethod("hasTileEntity", int.class)
                            .invoke(original, metadata))) {
                ticking[metadata] = 2;
            }
        } catch (ReflectiveOperationException ignored) {
            // Leave the decision to Retrofit when the installed original does not expose the
            // predicate.
        }
    }
}
