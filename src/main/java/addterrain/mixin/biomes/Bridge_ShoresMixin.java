package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.arches.ArchHooks;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The Still Life bridge lays its region's talus on soil at the foot of steep coasts: along our cliffs, where hardly any soil is left, that
 * was single blocks of another rock in the face (world 62, 94118 67 2407). There it gets the cliff's own rock. Its jar is not changed;
 * without it, or where it no longer makes this call, nothing happens.
 */
@Pseudo
@Mixin(targets = "stilllife.ftfbridge.Shores")
abstract class Bridge_ShoresMixin {
    @WrapOperation(method = "chunk", at = @At(value = "INVOKE",
        target = "Lstilllife/ftfbridge/Shores;rocky(JIILstilllife/ftfbridge/GroundCover$Climate;FF)Lnet/minecraft/world/level/block/state/BlockState;"), require = 0)
    private static BlockState addterrain$ownRock(long seed, int x, int z, @org.spongepowered.asm.mixin.injection.Coerce Object climate, float temperature, float sample, Operation<BlockState> original,
        @Local(argsOnly = true) ChunkAccess chunk, @Local GeneratorContext context, @Local(name = "y") int y) {
        BlockState own = Guard.call(Feature.SEA_ARCHES, () -> ArchHooks.shoreRock(context, chunk, x, y, z), null);
        return own != null ? own : original.call(seed, x, z, climate, temperature, sample);
    }
}
