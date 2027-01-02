package addterrain.mixin;

import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Its first look over a whole region for cliffs tall enough, every 64 blocks: without our coasts too (RiverPlan_HydrologySolverMixin); each fall it then tries is laid on the finished land. */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.glacier.TallFalls", remap = false)
abstract class RiverPlan_TallFallsMixin {
    @WrapOperation(method = "lambda$add$0", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;sampleHydrologyTerrain(Letcodehome/freeterraforged/world/worldgen/cell/Cell;FFF)Z"), require = 0)
    private static boolean addterrain$atLarge(Heightmap land, Cell cell, float x, float z, float shallow, Operation<Boolean> original) {
        return BigPass.withoutCoasts(() -> original.call(land, cell, x, z, shallow));
    }
}
