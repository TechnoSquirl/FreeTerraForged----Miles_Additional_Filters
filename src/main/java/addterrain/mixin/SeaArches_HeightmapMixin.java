package addterrain.mixin;

import addterrain.stack.HeadlandHost;
import addterrain.Feature;
import addterrain.feature.ServerExtras;
import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import addterrain.guard.Guard;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.Rivermap;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SEA_ARCHES: as FreeTerraForged keeps its meta-region landforms (its volcanoes) from being skipped as open ocean when its rivers are
 * planned (MetaRegionLayer.hasInfluence), a place a headland reaches is never skipped either: it is made as land, with the big pass.
 */
@Mixin(Heightmap.class)
abstract class SeaArches_HeightmapMixin implements HeadlandHost {
    @Unique
    private volatile BigPass addterrain$big;

    @Override
    public void addterrain$big(BigPass big) {
        this.addterrain$big = big;
    }

    @Override
    public BigPass addterrain$big() {
        return this.addterrain$big;
    }

    @ModifyExpressionValue(method = "sampleHydrologyTerrain", at = @At(value = "FIELD",
        target = "Letcodehome/freeterraforged/world/worldgen/cell/Cell;controlPoint:F", ordinal = 0))
    private float addterrain$headlandsNotOcean(float controlPoint, @Local(argsOnly = true, ordinal = 0) float x, @Local(argsOnly = true, ordinal = 1) float z,
        @Local(argsOnly = true, ordinal = 2) float shallowOceanCP) {
        BigPass big = this.addterrain$big;
        if (big == null || controlPoint > shallowOceanCP || controlPoint < 0.4F * shallowOceanCP || !ServerExtras.on(Feature.SEA_ARCHES)) {
            return controlPoint;
        }
        return big.standsInSea(x, z) ? Float.MAX_VALUE : controlPoint;
    }

    /** The rivers run on out to the sea through what we have laid before their mouths. */
    @Inject(method = "applyRivers", at = @At("TAIL"))
    private void addterrain$riverMouths(Cell cell, float x, float z, Rivermap rivermap, CallbackInfo ci) {
        BigPass big = this.addterrain$big;
        HydrologyGraph graph = big == null ? null : rivermap.getHydrologyGraph();
        if (graph != null && ServerExtras.on(Feature.SEA_ARCHES)) {
            Guard.run(Feature.SEA_ARCHES, () -> big.riverMouths(cell, x, z, graph));
        }
    }

    /** The same where it carves many cells at once (since 1.0.0106). */
    @Inject(method = "applyRiversBatch", at = @At("TAIL"))
    private void addterrain$riverMouthsOfMany(Cell[] cells, float[] xs, float[] zs, int count, CallbackInfo ci) {
        BigPass big = this.addterrain$big;
        if (big == null || !ServerExtras.on(Feature.SEA_ARCHES)) {
            return;
        }
        Guard.run(Feature.SEA_ARCHES, () -> {
            HydrologyGraph graph = null;
            for (int i = 0; i < count; i++) {
                Cell cell = cells[i];
                if (i == 0 || cell.continentX != cells[i - 1].continentX || cell.continentZ != cells[i - 1].continentZ) {
                    graph = ((Heightmap) (Object) this).continent().getRivermap(cell).getHydrologyGraph();
                }
                if (graph != null) {
                    big.riverMouths(cell, xs[i], zs[i], graph);
                }
            }
        });
    }
}
