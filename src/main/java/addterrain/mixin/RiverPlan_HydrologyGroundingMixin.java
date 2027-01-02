package addterrain.mixin;

import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rivers and lakes are fitted to the land as it will stand, without what we make in the sea (BigPass.forRivers). */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGrounding", remap = false)
abstract class RiverPlan_HydrologyGroundingMixin {
    @WrapOperation(method = {"sampleTerrainH", "sampleBasinGridCell", "sampleTerrainForCarver"}, at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;sampleHydrologyTerrain(Letcodehome/freeterraforged/world/worldgen/cell/Cell;FFF)Z"), require = 0)
    private static boolean addterrain$asItWillStand(Heightmap land, Cell cell, float x, float z, float shallow, Operation<Boolean> original) {
        return BigPass.forRivers(() -> original.call(land, cell, x, z, shallow));
    }
}
