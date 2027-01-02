package addterrain.mixin;

import addterrain.Feature;
import addterrain.arches.ArchHooks;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import net.minecraft.world.level.levelgen.feature.DripstoneClusterFeature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.LargeDripstoneFeature;
import net.minecraft.world.level.levelgen.feature.PointedDripstoneFeature;
import net.minecraft.world.level.levelgen.feature.UnderwaterMagmaFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SEA_ARCHES: the game's dripstone and magma belong in deep caves and ravines; along the coast, under its overhangs and in its caves there is none. */
@Mixin({LargeDripstoneFeature.class, DripstoneClusterFeature.class, PointedDripstoneFeature.class, UnderwaterMagmaFeature.class})
abstract class SeaArches_DripstoneMixin {
    @Inject(method = "place(Lnet/minecraft/world/level/levelgen/feature/FeaturePlaceContext;)Z", at = @At("HEAD"), cancellable = true)
    private void addterrain$noneByTheSea(FeaturePlaceContext<?> context, CallbackInfoReturnable<Boolean> cir) {
        if (ServerExtras.on(Feature.SEA_ARCHES) && Guard.call(Feature.SEA_ARCHES, () -> ArchHooks.bySea(context.level(), context.origin()), false)) {
            cir.setReturnValue(false);
        }
    }
}
