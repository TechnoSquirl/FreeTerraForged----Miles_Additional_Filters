package addterrain.mixin.biomes;

import addterrain.biomes.ColumnFill;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenBiomeSelection;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;

/** Each cell's biome of a chunk being filled comes up its column where the column's is known (ColumnFill). */
@Mixin(WorldgenBiomeSelection.Executable.class)
abstract class ColumnBiomes_ExecutableMixin {
    @WrapMethod(method = "resolveInCell")
    private Holder<Biome> addterrain$upTheColumn(int quartX, int quartY, int quartZ, Climate.Sampler sampler, long cellX, long cellZ, Operation<Holder<Biome>> original) {
        return ColumnFill.at(quartX, quartY, quartZ, sampler, y -> original.call(quartX, y, quartZ, sampler, cellX, cellZ));
    }
}
