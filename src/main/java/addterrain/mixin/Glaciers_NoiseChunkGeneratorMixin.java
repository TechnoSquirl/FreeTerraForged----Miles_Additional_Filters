package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.ServerExtras;
import addterrain.glaciers.GlacierHooks;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.runtime.TerraForgedChunkGenerator;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;

/**
 * GLACIERS: once the noise has filled a chunk, the glaciers' ice, their lakes and rivers are put into its blocks (carving only, on
 * the finished land, never into FreeTerraForged's own water). Wrapped outside FreeTerraForged's and Worldgen Accelerator's fast
 * fills, as the sea arches are. Chunks no glacier reaches, and worlds without the feature, are left exactly as they were.
 */
@Mixin(value = NoiseBasedChunkGenerator.class, priority = 2900)
abstract class Glaciers_NoiseChunkGeneratorMixin {
    @WrapMethod(method = "doFill")
    private ChunkAccess addterrain$glaciers(Blender blender, StructureManager structures, RandomState randomState, ChunkAccess chunk,
                                            int minCellY, int cellCountY, Operation<ChunkAccess> original) {
        ChunkAccess done = original.call(blender, structures, randomState, chunk, minCellY, cellCountY);
        if (!ServerExtras.on(Feature.GLACIERS) || !((Object) this instanceof TerraForgedChunkGenerator)
                || !((Object) randomState instanceof FTFRandomState ftf)) {
            return done;
        }
        Guard.run(Feature.GLACIERS, () -> {
            GeneratorContext context = ftf.generatorContext();
            if (context != null) {
                GlacierHooks.fill(context, done);
            }
        });
        return done;
    }
}
