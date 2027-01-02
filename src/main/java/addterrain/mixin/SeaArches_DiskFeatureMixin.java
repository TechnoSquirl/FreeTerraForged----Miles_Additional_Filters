package addterrain.mixin;

import addterrain.Feature;
import addterrain.arches.ArchHooks;
import addterrain.arches.ShoreFeet;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import addterrain.rock.RockHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.DiskFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * SEA_ARCHES: a biome's patches of mud, grass or cobbles end where the bare rock of a shore begins, those begun beside it too (the
 * tide pools' shelves lay under packed mud: world 66, 88545 64 -1477); and where the land is chalk, what rock they lay is chalk.
 */
@Mixin(DiskFeature.class)
abstract class SeaArches_DiskFeatureMixin {
    @WrapOperation(method = "placeColumn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/WorldGenLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean addterrain$bareShelves(WorldGenLevel level, BlockPos at, BlockState state, int flags, Operation<Boolean> original) {
        int over = at.getY() - level.getSeaLevel();
        if (over >= -12 && over <= ShoreFeet.HIGH && ServerExtras.on(Feature.SEA_ARCHES) && Guard.call(Feature.SEA_ARCHES, () -> ArchHooks.rock(level.getBlockState(at)) && ShoreFeet.at(level, at), false)) {
            return false;
        }
        if (over > ShoreFeet.HIGH && ServerExtras.on(Feature.SEA_ARCHES) && Guard.call(Feature.SEA_ARCHES, () -> ArchHooks.rock(level.getBlockState(at)) && ArchHooks.seaRock(level, at), false)) {
            return false;
        }
        BlockState chalk = ServerExtras.on(Feature.SEA_ARCHES) ? Guard.call(Feature.SEA_ARCHES, () -> RockHooks.chalkFor(level, at, state), null) : null;
        return original.call(level, at, chalk == null ? state : chalk, flags);
    }
}
