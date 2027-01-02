package addterrain.mixin;

import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.VoronoiHydrologySolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * FreeTerraForged first lays its rivers out over whole regions, on a mesh of places 24 to 216 blocks apart. It reads the land as it will
 * stand, cliffs and beaches, but not what we make in the sea (BigPass.forRivers), which was looked for at each of them. (On the land without
 * our coasts at all the streams of small islands were lost.)
 */
@Mixin(value = VoronoiHydrologySolver.class, remap = false)
abstract class RiverPlan_HydrologySolverMixin {
    @WrapOperation(method = "sampleRange", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;sampleHydrologyTerrain(Letcodehome/freeterraforged/world/worldgen/cell/Cell;FFF)Z"))
    private static boolean addterrain$asItWillStand(Heightmap land, Cell cell, float x, float z, float shallow, Operation<Boolean> original) {
        return BigPass.forRivers(() -> original.call(land, cell, x, z, shallow));
    }
}
