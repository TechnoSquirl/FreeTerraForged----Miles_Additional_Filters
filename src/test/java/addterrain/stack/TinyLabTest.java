package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.continent.uplift.UpliftContinentGenerator;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.VoronoiHydrologySolver;
import etcodehome.freeterraforged.world.worldgen.util.PosUtil;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without TINY_AT (x:z:r): the streams of a world's plan (COAST_LAB) round a place as they are when TinyStreams looks at them, and why each stays. */
class TinyLabTest {
    @Test
    void tiny() throws Exception {
        String at = System.getenv("TINY_AT"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";"), q = at.split(":");
        BigPassTest.world();
        Preset preset = Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow();
        BigPassTest.usePreset(preset);
        long seed = Long.parseLong(p[2].trim());
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), seed);
        try {
            int x = Integer.parseInt(q[0]), z = Integer.parseInt(q[1]), r = Integer.parseInt(q[2]);
            Cell c = new Cell();
            ctx.heightmap.applyTerrain(c, x, z);
            var k = ((UpliftContinentGenerator) ctx.heightmap.continent()).resolveHydrologyCluster(c.continentX, c.continentZ);
            HydrologyGraph g = VoronoiHydrologySolver.solveDomain(ctx.heightmap, preset.rivers(), ctx.seed.root(), k.minX(), k.minZ(), k.maxX(), k.maxZ(), true, PosUtil.pack(k.canonicalX(), k.canonicalZ()));
            var left = java.util.Set.of(TinyStreams.without(g, ctx.levels.unit, ctx.levels.water).reaches);
            System.out.println("TINY " + left.size() + " of " + g.reaches.length + " left");
            for (HydrologyGraph.RiverReach a : g.reaches) {
                if (a.maxX > x - r && a.minX < x + r && a.maxZ > z - r && a.minZ < z + r) {
                    System.out.println("TINY " + (left.contains(a) ? "stays " : "GOES ") + TinyStreams.about(g, a, ctx.levels.unit, ctx.levels.water));
                }
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
        }
    }
}
