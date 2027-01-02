package addterrain.mixin;

import addterrain.AdditionalTerrain;
import addterrain.ftffix.RiverBanks;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A river's dry banks are laid with the ground of the land beside them (RiverBanks), in FreeTerraForged's worlds. */
@Mixin(value = SurfaceSystem.class, priority = 1100)
abstract class FtfRivers_SurfaceSystemMixin {
    @ModifyVariable(method = "buildSurface", at = @At("HEAD"), argsOnly = true)
    private BiomeManager addterrain$banksAreLand(BiomeManager biomes, RandomState randomState, BiomeManager same, Registry<Biome> registry, boolean legacy,
        WorldGenerationContext context, ChunkAccess chunk, NoiseChunk noiseChunk, SurfaceRules.RuleSource rules) {
        try {
            return (Object) randomState instanceof FTFRandomState ftf && ftf.generatorContext() != null ? RiverBanks.of(biomes, chunk) : biomes;
        } catch (Throwable t) {
            AdditionalTerrain.LOG.error("Additional Terrain: river banks left as they were", t);
            return biomes;
        }
    }
}
