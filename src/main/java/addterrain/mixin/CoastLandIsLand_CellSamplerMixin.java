package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.CoastLandIsLand;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.TerrainType;
import etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * COAST_LAND_IS_LAND: FTF's {@code isElevatedCoastalMountain} also says yes for coast land as high as a coastal mountain. Asked for
 * every cell, so with the feature off it costs one volatile read, and nothing is made.
 */
@Mixin(CellSampler.class)
abstract class CoastLandIsLand_CellSamplerMixin {
    @ModifyReturnValue(method = "isElevatedCoastalMountain", at = @At("RETURN"))
    private static boolean addterrain$highCoastIsLand(boolean ftfSays, @Local(argsOnly = true) Cell cell, @Local(argsOnly = true) Levels levels) {
        if (ftfSays || !CoastLandIsLand.on()) {
            return ftfSays;
        }
        try {
            return CoastLandIsLand.isLand(cell.terrain == TerrainType.COAST, cell.height, levels.water, levels.unit);
        } catch (Throwable t) {
            Guard.switchOff(Feature.COAST_LAND_IS_LAND, t.toString());
            CoastLandIsLand.refresh();
            return ftfSays;
        }
    }
}
