package addterrain.mixin;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.feature.ServerExtras;
import addterrain.stack.BigPass;
import addterrain.stack.CliffFalls;
import addterrain.stack.HeadlandHost;
import addterrain.stack.Springs;
import addterrain.stack.TinyStreams;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.data.worldgen.preset.settings.RiverSettings;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.VoronoiRiverGenerator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** FreeTerraForged plans streams a few dozen blocks long that rise from nowhere behind a beach: they are left out before its falls are planned. */
@Mixin(value = VoronoiRiverGenerator.class, remap = false)
public abstract class FtfRivers_VoronoiRiverGeneratorMixin {
    @Shadow
    @Final
    private Heightmap heightmap;

    @ModifyExpressionValue(method = "generateRivers", at = @At(value = "INVOKE", target = "Letcodehome/freeterraforged/world/worldgen/cell/rivermap/voronoi/VoronoiHydrologySolver;solveDomain(Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;Letcodehome/freeterraforged/data/worldgen/preset/settings/RiverSettings;JIIIIZJ)Letcodehome/freeterraforged/world/worldgen/cell/rivermap/voronoi/HydrologyGraph;"))
    private HydrologyGraph additionalTerrain$noTinyStreams(HydrologyGraph graph) {
        try {
            HydrologyGraph left = TinyStreams.without(graph, this.heightmap.levels().unit, this.heightmap.levels().water);
            if (left != graph) {
                AdditionalTerrain.LOG.info("Additional Terrain: {} of {} streams too short to be rivers left out", graph.reaches.length - left.reaches.length, graph.reaches.length);
            }
            return left;
        } catch (Throwable t) {
            AdditionalTerrain.LOG.error("Additional Terrain: streams left as planned", t);
            return graph;
        }
    }

    /** The streams it adds for its tall falls spring in the open (Springs). FreeTerraForged plans the falls in rivermap since 1.0.0106. */
    @WrapOperation(method = {"generateRivers", "rivermap"}, at = @At(value = "INVOKE", target = "Letcodehome/freeterraforged/world/worldgen/glacier/FallPlan;plan(Letcodehome/freeterraforged/world/worldgen/cell/rivermap/voronoi/HydrologyGraph;Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Heightmap;Letcodehome/freeterraforged/data/worldgen/preset/settings/RiverSettings;JII)Letcodehome/freeterraforged/world/worldgen/cell/rivermap/voronoi/HydrologyGraph;"))
    private HydrologyGraph additionalTerrain$openSprings(HydrologyGraph graph, Heightmap land, RiverSettings settings, long seed, int x, int z, Operation<HydrologyGraph> plan) {
        HydrologyGraph made = plan.call(graph, land, settings, seed, x, z);
        try {
            HydrologyGraph open = made == null || graph == null ? made : Springs.open(made, graph.reaches.length, land.levels().unit);
            if (open != made) {
                AdditionalTerrain.LOG.info("Additional Terrain: tall streams that sprang in a slot under a hill spring at its foot now ({} left of {})", open.reaches.length - graph.reaches.length,
                    made.reaches.length - graph.reaches.length);
            }
            // (planning its falls it takes the steep heads off some streams: what is left of one may be tiny: world 59, 107605 147)
            HydrologyGraph left = open == null || graph == null ? open : TinyStreams.without(open, land.levels().unit, land.levels().water, graph.reaches.length);
            if (left != open) {
                AdditionalTerrain.LOG.info("Additional Terrain: {} streams left out that its falls had cut short", open.reaches.length - left.reaches.length);
            }
            return this.additionalTerrain$offTheCliffs(left, land, settings, seed, x, z);
        } catch (Throwable t) {
            AdditionalTerrain.LOG.error("Additional Terrain: tall streams left as planned", t);
            return made;
        }
    }

    /** And some fall into the sea off the cliffs we have cut (CliffFalls). */
    @Unique
    private HydrologyGraph additionalTerrain$offTheCliffs(HydrologyGraph graph, Heightmap land, RiverSettings settings, long seed, int x, int z) {
        BigPass big = (Object) land instanceof HeadlandHost host ? host.addterrain$big() : null;
        if (graph == null || big == null || !ServerExtras.on(Feature.SEA_ARCHES)) {
            return graph;
        }
        try {
            return CliffFalls.add(graph, land, settings, seed, x, z, big, big.amounts().cliffFalls());
        } catch (Throwable t) {
            AdditionalTerrain.LOG.error("Additional Terrain: no streams off the sea cliffs", t);
            return graph;
        }
    }
}
