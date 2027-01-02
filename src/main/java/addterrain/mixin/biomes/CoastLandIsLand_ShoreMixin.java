package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.biomes.IslandLand;
import addterrain.biomes.ShoreClimate;
import addterrain.feature.CoastLandIsLand;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.WorldLookup;
import etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** COAST_LAND_IS_LAND: dry ground in a cell of sea gets the land's climate beside it, as biomes are chosen by, not FreeTerraForged's own as it stands (ShoreClimate). */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.runtime.TerrainBiomeRoleSelection")
abstract class CoastLandIsLand_ShoreMixin {
    @WrapOperation(method = "coastalTarget", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/densityfunction/CellSampler;getCoastalCell(Letcodehome/freeterraforged/world/worldgen/cell/heightmap/WorldLookup;II)Letcodehome/freeterraforged/world/worldgen/cell/Cell;"))
    private static Cell addterrain$dry(WorldLookup lookup, int x, int z, Operation<Cell> original) {
        ShoreClimate.dry(x, z);
        return original.call(lookup, x, z);
    }

    @ModifyReturnValue(method = "coastalTarget", at = @At("RETURN"))
    private static Climate.TargetPoint addterrain$landsClimate(Climate.TargetPoint found, @Local(argsOnly = true) WorldLookup lookup, @Local(argsOnly = true) Levels levels) {
        if (found == null || !CoastLandIsLand.on()) {
            return found;
        }
        return Guard.call(Feature.COAST_LAND_IS_LAND, () -> ShoreClimate.translate(found, (x, z) -> {
            Cell cell = IslandLand.finished(lookup, x, z, null);
            if (cell == null) {
                cell = CellSampler.getCachedOrLookup(lookup, x, z, false);
            }
            return cell.height > levels.water;
        }), found);
    }
}
