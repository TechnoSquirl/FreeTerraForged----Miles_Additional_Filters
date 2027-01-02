package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without MOUTH_AT (x:z:r): where the rivers of a world (COAST_LAB) end round a place, and the land from there straight on. */
class MouthLabTest {
    @Test
    void mouths() throws Exception {
        String at = System.getenv("MOUTH_AT"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";"), q = at.split(":");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true), LabCoast.amounts()));
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            float x = Integer.parseInt(q[0]), z = Integer.parseInt(q[1]), r = Integer.parseInt(q[2]), unit = ctx.levels.unit, sea = ctx.levels.water;
            Cell c = new Cell();
            ctx.heightmap.applyTerrain(c, x, z);
            HydrologyGraph g = ctx.heightmap.continent().getRivermap(c).getHydrologyGraph();
            System.out.println("MOUTH " + (g == null ? "no graph" : g.reaches.length + " reaches"));
            BigPass big = BigPass.of(ctx);
            if (System.getenv("HOLLOW_LAB") != null) {
                long t0 = System.nanoTime();
                SeaHollows.Hollow[] all = big.seaHollows().near((int) (x - r), (int) (z - r), (int) (x + r), (int) (z + r));
                System.out.printf("MOUTH %d underwater caves in %.0f ms%n", all.length, (System.nanoTime() - t0) / 1.0E6);
                for (int k = 0; k < Math.min(40, all.length); k++) {
                    System.out.printf("MOUTH cave %.0f %.0f %.0f, %.0f by %.0f%n", all[k].x(), all[k].y() + 62, all[k].z(), all[k].maxX - all[k].minX, all[k].maxZ - all[k].minZ);
                }
                return;
            }
            if (System.getenv("REEF_LAB") != null) {
                // where lagoons may lie, if it is warm there (the lab knows no bridge)
                java.util.TreeMap<Integer, String> best = new java.util.TreeMap<>();
                for (int j = (int) (z - r); j < z + r; j += 256) {
                    for (int i = (int) (x - r); i < x + r; i += 256) {
                        int n = 0;
                        for (int k = 0; k < 64; k++) {
                            int px = i + (k & 7) * 32, pz = j + (k >> 3) * 32;
                            float d = big.shore().distance(px, pz);
                            n += d < -20.0F && d > -130.0F && big.seaFloor().sandy(px, pz) > 0.8 ? 1 : 0;
                        }
                        best.put(-n * 100000 - best.size(), (i + 128) + " " + (j + 128) + ": " + n);
                    }
                }
                best.values().stream().limit(8).forEach(b -> System.out.println("MOUTH lagoon " + b));
                return;
            }
            if (System.getenv("FALLS_LAB") != null) {
                long t0 = System.nanoTime();
                HydrologyGraph f = CliffFalls.add(g, ctx.heightmap, BigPassTest.preset().rivers(), ctx.seed.root(), c.continentX, c.continentZ, big, Float.parseFloat(System.getenv("FALLS_LAB")));
                System.out.printf("MOUTH domain %d %d to %d %d, %d streams off cliffs in %.0f ms%n", g.domainMinX, g.domainMinZ, g.domainMaxX, g.domainMaxZ, f.reaches.length - g.reaches.length, (System.nanoTime() - t0) / 1.0E6);
                for (int i = g.reaches.length; i < f.reaches.length; i++) {
                    HydrologyGraph.RiverReach a = f.reaches[i];
                    StringBuilder b = new StringBuilder();
                    for (int k = 0; k < a.xs.length; k++) {
                        b.append(String.format(" %.0f,%.0f:%.1f", a.xs[k], a.zs[k], (a.waterY[k] - sea) / unit));
                    }
                    System.out.println("MOUTH fall" + b);
                }
                return;
            }
            for (HydrologyGraph.RiverReach a : g.reaches) {
                int e = a.xs.length - 1;
                if (Math.abs(a.xs[e] - x) > r || Math.abs(a.zs[e] - z) > r || a.waterY[e] > sea + 1.5F * unit) {
                    continue;
                }
                long t0 = System.nanoTime();
                RiverMouths.Mouth m = RiverMouths.trace(big.finishedForTests(), 1L, a.xs[e], a.zs[e], a.xs[e] - a.xs[Math.max(0, e - 3)], a.zs[e] - a.zs[Math.max(0, e - 3)], a.bedRadius[e]);
                System.out.printf("MOUTH way %d ends %.0f %.0f shore %.0f %s in %.1f ms%n", a.id, a.xs[e], a.zs[e], big.shore().distance(a.xs[e], a.zs[e]),
                    m == null ? "open" : String.format("WORN to %.0f %.0f", 0.5 * (m.minX + m.maxX), 0.5 * (m.minZ + m.maxZ)), (System.nanoTime() - t0) / 1.0E6);
            }
            for (HydrologyGraph.RiverReach a : System.getenv("MOUTH_ID") == null ? new HydrologyGraph.RiverReach[0] : g.reaches) {
                int n = a.xs.length - 1;
                if (Math.abs(a.xs[n] - x) > r || Math.abs(a.zs[n] - z) > r) {
                    continue;
                }
                if (System.getenv("MOUTH_ID") != null && Integer.parseInt(System.getenv("MOUTH_ID")) == a.id) {
                    for (int k = Math.max(0, n - 40); k <= n; k++) {
                        Cell t = new Cell(), v = new Cell();
                        ctx.heightmap.applyTerrain(t, a.xs[k], a.zs[k]);
                        ctx.heightmap.apply(v, a.xs[k], a.zs[k], true);
                        System.out.printf("MOUTH at %.0f %.0f water %.1f terrainY %.1f r %.1f deep %.1f | land %.1f river %.1f %s water %.1f%n", a.xs[k], a.zs[k], a.waterY[k], a.terrainY[k], a.bedRadius[k], a.bedDepth[k], (t.height - sea) / unit, (v.height - sea) / unit, v.terrain.getName(), (v.riverWaterLevel - sea) / unit);
                    }
                }
                float dx = a.xs[n] - a.xs[Math.max(0, n - 2)], dz = a.zs[n] - a.zs[Math.max(0, n - 2)], far = (float) Math.max(1.0E-3, Math.hypot(dx, dz));
                StringBuilder s = new StringBuilder();
                for (int k = -40; k <= 200; k += 20) {
                    Cell t = new Cell(), v = new Cell();
                    ctx.heightmap.applyTerrain(t, a.xs[n] + dx / far * k, a.zs[n] + dz / far * k);
                    ctx.heightmap.apply(v, a.xs[n] + dx / far * k, a.zs[n] + dz / far * k, true);
                    s.append(String.format(" %d:%.0f/%.0f", k, (t.height - sea) / unit, (v.height - sea) / unit));
                }
                System.out.printf("MOUTH %d order %d%s%s ends %.0f %.0f water %.1f bed r %.1f deep %.1f n %d | land without/with river:%s%n", a.id, a.strahlerOrder, a.endorheic ? " closed" : "", a.distributary ? " arm" : "", a.xs[n], a.zs[n],
                    a.waterY[n], a.bedRadius[n], a.bedDepth[n], n + 1, s);
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }
}
