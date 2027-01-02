package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import addterrain.arches.ArchHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * SEA_ARCHES: FreeTerraForged lays its rock beds down from each column's own top, a share of its height each. A rock over the water
 * is lower than the cliff it grows from, so at the same height it would show another bed (one colour all over). Over a rock the
 * beds are laid as on the land behind it, so they run on level from the cliff into the rock. Elsewhere nothing changes.
 */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.surface.rule.StrataRule$Source")
abstract class SeaArches_StrataSourceMixin {
    @WrapOperation(method = "initBuffer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int addterrain$landBeds(ChunkAccess chunk, Heightmap.Types type, int x, int z, Operation<Integer> original) {
        int height = original.call(chunk, type, x, z);
        if (!ServerExtras.on(Feature.SEA_ARCHES)) {
            return height;
        }
        return Guard.call(Feature.SEA_ARCHES, () -> ArchHooks.bedHeight(chunk, x, z, height), height);
    }
}
