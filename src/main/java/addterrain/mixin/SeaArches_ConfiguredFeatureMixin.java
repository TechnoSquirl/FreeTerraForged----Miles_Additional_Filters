package addterrain.mixin;

import addterrain.Feature;
import addterrain.arches.ArchHooks;
import addterrain.arches.ShoreFeet;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SEA_ARCHES: at the foot of a sea cliff the biome plants nothing and lays no soil: no tree, no bush, no patch of grass on the beach. */
@Mixin(ConfiguredFeature.class)
abstract class SeaArches_ConfiguredFeatureMixin {
    @Inject(method = "place(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void addterrain$nothingAtTheFoot(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos at, CallbackInfoReturnable<Boolean> cir) {
        int over = at.getY() - generator.getSeaLevel();
        if (over >= -1 && over <= ShoreFeet.HIGH && ServerExtras.on(Feature.SEA_ARCHES) && Guard.call(Feature.SEA_ARCHES, () -> ShoreFeet.at(level, at), false)) {
            cir.setReturnValue(false);
        } else if (over >= 0 && ((ConfiguredFeature<?, ?>) (Object) this).feature() instanceof net.minecraft.world.level.levelgen.feature.VegetationPatchFeature
            && ServerExtras.on(Feature.SEA_ARCHES) && Guard.call(Feature.SEA_ARCHES, () -> ArchHooks.seaRock(level, at), false)) {
            // (no carpets of moss or mud on the rocks in the sea)
            cir.setReturnValue(false);
        }
    }
}
