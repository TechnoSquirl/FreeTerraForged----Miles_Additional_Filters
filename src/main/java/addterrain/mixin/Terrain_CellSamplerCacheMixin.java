package addterrain.mixin;

import addterrain.Feature;
import addterrain.guard.Guard;
import addterrain.stack.FineTiles;
import addterrain.stack.Terrain;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.WorldLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * TERRAIN: where FreeTerraForged's 2D cell cache has no filtered chunk yet, it reads the raw land (biomes, the surface); there it gets
 * the finished land of our tiles where they are built already (never builds one), so biomes stand on the land as it will be.
 */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler$Cache2d")
abstract class Terrain_CellSamplerCacheMixin {
    /** For tests on the test server only: -Dadditional_terrain.noCacheFinish=true leaves FreeTerraForged's raw cells as they are. */
    private static final boolean NO_FINISH = Boolean.getBoolean("additional_terrain.noCacheFinish");

    @WrapOperation(method = "getAndUpdate", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/heightmap/WorldLookup;applyCell(Letcodehome/freeterraforged/world/worldgen/cell/Cell;IIZZ)Z"))
    private boolean addterrain$finished(WorldLookup lookup, Cell cell, int x, int z, boolean load, boolean climate, Operation<Boolean> original) {
        boolean result = original.call(lookup, cell, x, z, load, climate);
        if (Guard.enabled(Feature.TERRAIN) && !NO_FINISH) {
            try {
                FineTiles tiles = Terrain.tiles(lookup.getContext());
                if (tiles != null) {
                    tiles.finish(cell, x, z);
                }
            } catch (Throwable t) {
                Guard.switchOff(Feature.TERRAIN, t.toString());
            }
        }
        return result;
    }
}
