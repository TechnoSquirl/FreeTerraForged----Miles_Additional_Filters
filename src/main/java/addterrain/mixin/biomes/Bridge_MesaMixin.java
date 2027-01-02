package addterrain.mixin.biomes;

import addterrain.rocks.Mesas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Some of the desert provinces are painted country for the Still Life bridge (Lifeforged, by its own authors; its jar is not changed), so it
 * lays their rock in coloured beds of terracotta (Mesas). Without Lifeforged, or with one that has no such provinces, nothing happens.
 */
@Pseudo
@Mixin(targets = "stilllife.ftfbridge.PaintedCountry")
abstract class Bridge_MesaMixin {
    @Inject(method = "at", at = @At("RETURN"), cancellable = true, require = 0)
    private static void addterrain$mesas(@Coerce Object province, long seed, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && Mesas.province(province)) {
            cir.setReturnValue(true);
        }
    }
}
