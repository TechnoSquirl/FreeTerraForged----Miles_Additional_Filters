package addterrain.mixin;

import addterrain.Feature;
import addterrain.falls.FallCells;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;
import etcodehome.freeterraforged.world.worldgen.cell.filter.TerrainFilters;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.FilteredChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * WATERFALLS: right after a region's filters (whichever filters the world has), the falls on his rivers are laid into its cells, so
 * every later stage makes them as part of his river. Without the feature nothing is changed.
 */
@Mixin(FilteredChunkCache.class)
abstract class Waterfalls_FilteredChunkCacheMixin {
    @Shadow
    @Final
    private GeneratorContext context;

    @WrapOperation(method = "generateRegion", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/filter/TerrainFilters;apply(Letcodehome/freeterraforged/world/worldgen/cell/filter/FilterGrid;)V"))
    private void addterrain$falls(TerrainFilters filters, FilterGrid grid, Operation<Void> original) {
        original.call(filters, grid);
        if (ServerExtras.on(Feature.WATERFALLS)) {
            Guard.run(Feature.WATERFALLS, () -> FallCells.apply(this.context, grid));
        }
    }
}
