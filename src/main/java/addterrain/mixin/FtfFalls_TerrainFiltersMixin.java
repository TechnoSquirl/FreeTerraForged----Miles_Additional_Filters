package addterrain.mixin;

import addterrain.ftffix.NoFins;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;
import etcodehome.freeterraforged.world.worldgen.cell.filter.TerrainFilters;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FreeTerraForged's own filters (worlds without our terrain stack): no blades of land by its waterfalls (NoFins), right after it has laid
 * its waterfalls and glaciers. With the terrain stack, StackFilters does the same at the same point.
 */
@Mixin(value = TerrainFilters.class, remap = false)
public abstract class FtfFalls_TerrainFiltersMixin {
    @Shadow
    @Final
    private Levels levels;

    @Inject(method = "apply(Letcodehome/freeterraforged/world/worldgen/cell/filter/FilterGrid;)V",
        at = @At(value = "INVOKE", target = "Letcodehome/freeterraforged/world/worldgen/glacier/Tiles;lay(Letcodehome/freeterraforged/world/worldgen/cell/filter/FilterGrid;)V", shift = At.Shift.AFTER))
    private void additionalTerrain$noFins(FilterGrid grid, CallbackInfo ci) {
        NoFins.apply(grid, this.levels);
    }
}
