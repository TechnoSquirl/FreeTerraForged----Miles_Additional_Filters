package addterrain.mixin;

import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Where glaciers lie is looked for every 64 and 128 blocks over whole regions: on the land without our coasts (each such point had a whole
 * square of coast worked out for it alone). The ice itself is laid on the land as it will stand, without what we make in the sea.
 * The numbers in the names are FreeTerraForged 1.0.0106's and change with it: MixinShapesAllTest.everyHookedCallIsThere tells.
 */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.glacier.Glaciers", remap = false)
abstract class RiverPlan_GlaciersMixin {
    @WrapOperation(method = {"lambda$high$9", "lambda$make$11", "lambda$make$13"}, at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;sampleHydrologyTerrain(Letcodehome/freeterraforged/world/worldgen/cell/Cell;FFF)Z"), require = 0)
    private boolean addterrain$atLarge(Heightmap land, Cell cell, float x, float z, float shallow, Operation<Boolean> original) {
        return BigPass.withoutCoasts(() -> original.call(land, cell, x, z, shallow));
    }

    @WrapOperation(method = "lambda$coneSlopeTop$10", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;applyTerrainBatch([Letcodehome/freeterraforged/world/worldgen/cell/Cell;[F[FI)V"), require = 0)
    private void addterrain$cones(Heightmap land, Cell[] cells, float[] xs, float[] zs, int n, Operation<Void> original) {
        BigPass.withoutCoasts(() -> original.call(land, cells, xs, zs, n));
    }

    @WrapOperation(method = "lambda$make$14", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;applyTerrainBatch([Letcodehome/freeterraforged/world/worldgen/cell/Cell;[F[FI)V"), require = 0)
    private void addterrain$asItWillStand(Heightmap land, Cell[] cells, float[] xs, float[] zs, int n, Operation<Void> original) {
        BigPass.forRivers(() -> original.call(land, cells, xs, zs, n));
    }
}
