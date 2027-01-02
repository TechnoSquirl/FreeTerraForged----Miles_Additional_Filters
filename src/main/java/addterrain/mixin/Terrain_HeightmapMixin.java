package addterrain.mixin;

import addterrain.stack.HeadlandHost;
import addterrain.stack.BigPass;
import addterrain.stack.Terrain;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import etcodehome.freeterraforged.data.worldgen.preset.settings.WorldSettings;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.CellPopulator;
import etcodehome.freeterraforged.world.worldgen.cell.climate.Climate;
import etcodehome.freeterraforged.world.worldgen.cell.continent.Continent;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.TerrainCeiling;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.meta.MetaRegionLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * TERRAIN, the big pass: as Heightmap.make builds the world's heightmap, its terrain populator (the land and sea blend with islands)
 * is wrapped in ours (BigPass), so FreeTerraForged's rivers are planned on the land as our terrain types shape it. A world without
 * our settings gets FreeTerraForged's populator untouched (Terrain.wrap gives it back as it is).
 */
@Mixin(Heightmap.class)
abstract class Terrain_HeightmapMixin {
    @WrapOperation(method = "make", at = @At(value = "NEW", target = "(Letcodehome/freeterraforged/world/worldgen/cell/CellPopulator;Letcodehome/freeterraforged/world/worldgen/cell/CellPopulator;Letcodehome/freeterraforged/world/worldgen/cell/continent/Continent;Letcodehome/freeterraforged/world/worldgen/cell/climate/Climate;Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Levels;Letcodehome/freeterraforged/data/worldgen/preset/settings/WorldSettings$ControlPoints;FLetcodehome/freeterraforged/world/worldgen/cell/heightmap/TerrainCeiling;Letcodehome/freeterraforged/world/worldgen/cell/terrain/meta/MetaRegionLayer;)Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;"))
    private static Heightmap addterrain$bigPass(CellPopulator terrain, CellPopulator region, Continent continent, Climate climate, Levels levels,
        WorldSettings.ControlPoints controlPoints, float terrainFrequency, TerrainCeiling terrainCeiling, MetaRegionLayer metaRegions,
        Operation<Heightmap> original, @Local(argsOnly = true) GeneratorContext ctx) {
        CellPopulator ours = Terrain.wrap(ctx, terrain, terrainFrequency, levels);
        Heightmap made = original.call(ours, region, continent, climate, levels, controlPoints, terrainFrequency, terrainCeiling, metaRegions);
        if (ours instanceof BigPass big) {
            big.bind(made);
            if ((Object) made instanceof HeadlandHost host) {
                host.addterrain$big(big);
            }
        }
        return made;
    }
}
