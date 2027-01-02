package addterrain.mixin.biomes;

import addterrain.biomes.ColumnFill;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;

/** A chunk's biomes are filled with its columns' known ones at hand (ColumnFill). */
@Mixin(ChunkAccess.class)
abstract class ColumnBiomes_ChunkAccessMixin {
    @WrapMethod(method = "fillBiomesFromNoise")
    private void addterrain$byColumns(BiomeResolver resolver, Climate.Sampler sampler, Operation<Void> original) {
        ColumnFill.fill((ChunkAccess) (Object) this, () -> original.call(resolver, sampler));
    }
}
