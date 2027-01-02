package addterrain.mixin;

import addterrain.Feature;
import addterrain.guard.Guard;
import addterrain.stack.FineTiles;
import addterrain.stack.Terrain;
import etcodehome.freeterraforged.world.worldgen.runtime.TerraForgedChunkGenerator;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TERRAIN: before a chunk's biomes are chosen, the tiles of its finished land (the chunk and 16 blocks round it) are built, so the
 * biomes see the land as it will be (Terrain_CellSamplerCacheMixin reads built tiles only).
 */
@Mixin(TerraForgedChunkGenerator.class)
abstract class Terrain_ChunkGeneratorMixin {
    @Inject(method = "createBiomes", at = @At("HEAD"))
    private void addterrain$prepare(RandomState randomState, Blender blender, StructureManager structures, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        Guard.run(Feature.TERRAIN, () -> {
            FineTiles tiles = Terrain.tiles(((TerraForgedChunkGenerator) (Object) this).generatorContext().orElse(null));
            if (tiles != null) {
                tiles.prepare(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ(), 16);
            }
        });
    }
}
