package addterrain.mixin;

import addterrain.Feature;
import addterrain.arches.ArchHooks;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import addterrain.rock.RockHooks;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import etcodehome.freeterraforged.world.worldgen.runtime.TerraForgedChunkGenerator;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SEA_ARCHES: as FreeTerraForged carves its volcanoes' calderas, before a chunk's surface is built, what the sea has worn out of the
 * headlands and the cliff coasts is carved (ArchHooks.fill), so the surface, its soil, sand and rock beds are laid on it as on any land;
 * and once more after (the fast surface writes its rock beds down whole runs under solid rock, filling the water a notch or an opening
 * left under it; the second carve, the same, opens them again); while it is built, over a headland its rock beds are laid from the cliff it leaves (StrataRule reads the height through
 * SeaArches_StrataSourceMixin), so they run level from the cliff out into it. Elsewhere nothing changes.
 */
@Mixin(TerraForgedChunkGenerator.class)
abstract class SeaArches_ChunkGeneratorMixin {
    @Inject(method = "buildSurface(Lnet/minecraft/server/level/WorldGenRegion;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;)V",
        at = @At("HEAD"))
    private void addterrain$bedsFromLand(WorldGenRegion region, StructureManager structures, RandomState randomState, ChunkAccess chunk, CallbackInfo ci) {
        RockHooks.surfaceBegins();
        ArchHooks.bedsEnd();
        if (!ServerExtras.on(Feature.SEA_ARCHES) || !((Object) randomState instanceof FTFRandomState ftf)) {
            return;
        }
        Guard.run(Feature.SEA_ARCHES, () -> {
            NoiseBasedChunkGenerator self = (NoiseBasedChunkGenerator) (Object) this;
            ArchHooks.fill(ftf.generatorContext(), chunk, self.generatorSettings().value().defaultBlock(), self.generatorSettings().value().defaultFluid(), self.getSeaLevel());
        });
        Guard.run(Feature.SEA_ARCHES, () -> ArchHooks.bedsStart(ftf.generatorContext(), chunk));
    }

    @Inject(method = "buildSurface(Lnet/minecraft/server/level/WorldGenRegion;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;)V",
        at = @At("TAIL"))
    private void addterrain$wornAfterSurface(WorldGenRegion region, StructureManager structures, RandomState randomState, ChunkAccess chunk, CallbackInfo ci) {
        ArchHooks.bedsEnd();
        boolean coast = ServerExtras.on(Feature.SEA_ARCHES) && (Object) randomState instanceof FTFRandomState;
        NoiseBasedChunkGenerator self = (NoiseBasedChunkGenerator) (Object) this;
        if (coast) {
            Guard.run(Feature.SEA_ARCHES, () -> {
                ArchHooks.fill(((FTFRandomState) (Object) randomState).generatorContext(), chunk, null, self.generatorSettings().value().defaultFluid(), self.getSeaLevel());
                ArchHooks.sand(((FTFRandomState) (Object) randomState).generatorContext(), chunk, self.getSeaLevel());
            });
        }
        // (what the sea has dug out is bare only now: laid before, the beds were cut through again, thin skins of them left standing: world 66, 89284 65 -4668)
        Guard.run(Feature.TERRAIN, () -> RockHooks.surfaceEnds(region, chunk.getPos().getWorldPosition()));
        if (coast) {
            Guard.run(Feature.SEA_ARCHES, () -> ArchHooks.dress(((FTFRandomState) (Object) randomState).generatorContext(), chunk, self.getSeaLevel()));
        }
    }

    @Inject(method = "applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V", at = @At("TAIL"))
    private void addterrain$cleanRock(net.minecraft.world.level.WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (ServerExtras.on(Feature.SEA_ARCHES) && level.getLevel().getChunkSource().randomState() instanceof Object state && state instanceof FTFRandomState ftf) {
            Guard.run(Feature.SEA_ARCHES, () -> ArchHooks.tidy(ftf.generatorContext(), level, chunk, ((NoiseBasedChunkGenerator) (Object) this).getSeaLevel()));
        }
    }

    @Inject(method = "applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V", at = @At("HEAD"))
    private void addterrain$nothingLeftInTheAir(net.minecraft.world.level.WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (ServerExtras.on(Feature.SEA_ARCHES) && level.getLevel().getChunkSource().randomState() instanceof Object state && state instanceof FTFRandomState ftf) {
            Guard.run(Feature.SEA_ARCHES, () -> ArchHooks.sweep(ftf.generatorContext(), level, chunk, ((NoiseBasedChunkGenerator) (Object) this).getSeaLevel()));
        }
    }

    @Inject(method = "applyCarvers(Lnet/minecraft/server/level/WorldGenRegion;JLnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/biome/BiomeManager;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/GenerationStep$Carving;)V",
        at = @At("HEAD"))
    private void addterrain$noTunnelsThroughCliffs(WorldGenRegion region, long seed, RandomState randomState, net.minecraft.world.level.biome.BiomeManager biomes,
        StructureManager structures, ChunkAccess chunk, net.minecraft.world.level.levelgen.GenerationStep.Carving step, CallbackInfo ci) {
        if (ServerExtras.on(Feature.SEA_ARCHES) && (Object) randomState instanceof FTFRandomState ftf) {
            Guard.run(Feature.SEA_ARCHES, () -> ArchHooks.keepCarversOut(ftf.generatorContext(), chunk, step));
        }
    }
}
