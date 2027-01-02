package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.biomes.OurBiomes;
import addterrain.biomes.karst.KarstPasses;
import addterrain.guard.Guard;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import etcodehome.freeterraforged.world.worldgen.runtime.TerraForgedChunkGenerator;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** OUR_BIOMES: tower karst's work on a chunk's blocks: its limestone once the surface is laid, its notches before the plants, its growth after them. */
@Mixin(TerraForgedChunkGenerator.class)
abstract class OurBiomes_KarstMixin {
    @Inject(method = "buildSurface(Lnet/minecraft/server/level/WorldGenRegion;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;)V",
        at = @At("TAIL"))
    private void addterrain$limestone(WorldGenRegion region, StructureManager structures, RandomState randomState, ChunkAccess chunk, CallbackInfo ci) {
        if (OurBiomes.worldOn() && (Object) randomState instanceof FTFRandomState ftf) {
            Guard.run(Feature.OUR_BIOMES, () -> KarstPasses.rock(chunk, ftf.generatorContext(), ((NoiseBasedChunkGenerator) (Object) this).getSeaLevel()));
        }
    }

    @Inject(method = "applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V", at = @At("HEAD"))
    private void addterrain$notches(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (OurBiomes.worldOn() && (Object) level.getLevel().getChunkSource().randomState() instanceof FTFRandomState ftf) {
            Guard.run(Feature.OUR_BIOMES, () -> KarstPasses.early(level, chunk, ftf.generatorContext()));
        }
    }

    @Inject(method = "applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V", at = @At("TAIL"))
    private void addterrain$growth(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        addterrain.feature.RingSearch.chunk();
        if (OurBiomes.worldOn() && (Object) level.getLevel().getChunkSource().randomState() instanceof FTFRandomState ftf) {
            Guard.run(Feature.OUR_BIOMES, () -> KarstPasses.late(level, chunk, ftf.generatorContext()));
        }
    }
}
