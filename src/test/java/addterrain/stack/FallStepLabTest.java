package addterrain.stack;

import addterrain.ftffix.FallSides;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.VoronoiRiverCarver;
import etcodehome.freeterraforged.world.worldgen.glacier.FallCarver;
import etcodehome.freeterraforged.world.worldgen.glacier.Glaciers;
import etcodehome.freeterraforged.world.worldgen.glacier.Tiles;
import etcodehome.freeterraforged.world.worldgen.glacier.WCell;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without STEP_AT (x:z:r): the falls of a glacier's river near a place of a world (COAST_LAB), and where the land beside them steps. */
class FallStepLabTest {
    @Test
    void steps() throws Exception {
        String at = System.getenv("STEP_AT"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";"), q = at.split(":");
        int x0 = Integer.parseInt(q[0]), z0 = Integer.parseInt(q[1]), r = Integer.parseInt(q[2]);
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true), LabCoast.amounts()));
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            Tiles tiles = Tiles.of(ctx);
            System.out.println("STEP tiles " + tiles + " glaciers " + (tiles == null ? null : tiles.glaciers));
            float unit = ctx.levels.unit;
            if (System.getenv("STEP_TILE") != null) {
                // the tile's own steps: a square of 160 round the place, heights after each
                int tx = (x0 - 80) >> 4 << 4, tz = (z0 - 80) >> 4 << 4;
                java.lang.reflect.Method spots = Tiles.class.getDeclaredMethod("spots", int.class, int.class), erode = Tiles.class.getDeclaredMethod("erode", int.class, int.class, List.class, List.class, WCell[][].class);
                spots.setAccessible(true);
                erode.setAccessible(true);
                List<Glaciers.Glacier> near = tiles.glaciers.near(tx, tz, tx + 159, tz + 159);
                List<?> sp = (List<?>) spots.invoke(tiles, tx, tz);
                WCell[] raw = new WCell[25600];
                for (int i = 0; i < raw.length; i++) {
                    WCell b = raw[i] = new WCell();
                    ctx.heightmap.apply(b, tx + i % 160, tz + i / 160, true);
                    b.uncarved = b.height;
                }
                float[] a0 = heights(raw, unit);
                tiles.glaciers.drain(near, raw, tx, tz, 160);
                float[] a1 = heights(raw, unit);
                WCell[][] wet = new WCell[1][];
                WCell[] cells = (WCell[]) erode.invoke(tiles, tx, tz, near, sp, wet);
                float[] a2 = heights(cells, unit);
                tiles.glaciers.land(near, cells, tx, tz, 160, wet[0]);
                float[] a3 = heights(cells, unit);
                System.out.printf("STEP tile %d %d, %d falls round it%n", tx, tz, sp.size());
                String[] l = System.getenv("STEP_LINE").split(":");
                for (int k = 0; k < Integer.parseInt(l[4]); k++) {
                    int x = Integer.parseInt(l[0]) + k * Integer.parseInt(l[2]), z = Integer.parseInt(l[1]) + k * Integer.parseInt(l[3]), i = (z - tz) * 160 + x - tx;
                    System.out.printf("STEP line %d %d: rivers %.1f, its river %.1f, worn %.1f, its lake %.1f; mask %.2f gorge %.2f rock %s uncarved %.1f%n", x, z, a0[i], a1[i], a2[i], a3[i], cells[i].riverMask, cells[i].gorge, cells[i].rock, cells[i].uncarved / unit);
                }
                return;
            }
            for (Glaciers.Glacier g : tiles.glaciers.near(x0 - r, z0 - r, x0 + r, z0 + r)) {
                java.lang.reflect.Field f = Glaciers.Glacier.class.getDeclaredField("river");
                f.setAccessible(true);
                HydrologyGraph.RiverReach river = (HydrologyGraph.RiverReach) f.get(g);
                if (river == null) {
                    continue;
                }
                for (int i = 1; i < river.xs.length; i++) {
                    double len = Math.hypot(river.segDx[i], river.segDz[i]);
                    float drop = (river.waterY[i - 1] - river.waterY[i]) / unit;
                    if (Math.abs(river.xs[i] - x0) < r && Math.abs(river.zs[i] - z0) < r && drop > 1.0F) {
                        System.out.printf("STEP fall %d at %.0f %.0f from %.1f drop %.1f long %.2f bed %.1f%n", i, river.xs[i], river.zs[i], river.waterY[i - 1] / unit, drop, len, river.bedRadius[i]);
                                            }
                }
                etcodehome.freeterraforged.world.worldgen.cell.Cell at0 = new etcodehome.freeterraforged.world.worldgen.cell.Cell();
                ctx.heightmap.apply(at0, x0, z0, true);
                FallCarver carver = ((VoronoiRiverCarver) ctx.heightmap.continent().getRivermap(at0).getCarver()).getFalls();
                int n = 2 * r + 1;
                float[] h = new float[n * n], before = new float[n * n], now = new float[n * n];
                java.lang.reflect.Method notch = Glaciers.class.getDeclaredMethod("notch", WCell.class, HydrologyGraph.RiverReach.class, int.class, int.class, int.class, int.class);
                notch.setAccessible(true);
                boolean[] wet = new boolean[n * n];
                for (int i = 0; i < n * n; i++) {
                    WCell c = new WCell();
                    ctx.heightmap.applyTerrain(c, x0 - r + i % n, z0 - r + i / n);
                    carver.apply(c, river, 1, river.xs.length - 1, x0 - r + i % n, z0 - r + i / n);
                    before[i] = c.height / unit;
                    if (!c.terrain.isRiver()) {
                        notch.invoke(tiles.glaciers, c, river, 1, river.xs.length - 1, x0 - r + i % n, z0 - r + i / n);
                    }
                    h[i] = c.height / unit;
                    now[i] = before[i];
                    int x = x0 - r + i % n, z = z0 - r + i / n;
                    if (!c.terrain.isRiver() && h[i] < before[i]) {
                        // (as the mod has it now: the same slope over other water)
                        float[] o = nearest(river, x, z);
                        now[i] = Math.min(before[i], h[i] + FallSides.water(river.xs, river.zs, river.waterY, river.bedRadius, 1, river.xs.length - 1, x, z, o[2] / unit, unit) - o[2] / unit);
                    }
                    wet[i] = c.terrain.isRiver();
                }
                String line = System.getenv("STEP_LINE");
                if (line != null) {
                    String[] l = line.split(":");
                    for (int k = 0; k < Integer.parseInt(l[4]); k++) {
                        int x = Integer.parseInt(l[0]) + k * Integer.parseInt(l[2]), z = Integer.parseInt(l[1]) + k * Integer.parseInt(l[3]);
                        WCell a = new WCell(), b = new WCell();
                        ctx.heightmap.applyTerrain(a, x, z);
                        ctx.heightmap.apply(b, x, z, true);
                        int i = (z - z0 + r) * n + x - x0 + r;
                        float[] o = nearest(river, x, z);
                        System.out.printf("STEP line %d %d: land %.1f, the land's rivers %.1f, its river %.1f, notch %.1f, notch now %.1f; river %.0f off at %.0f water %.1f%n", x, z, a.height / unit, b.height / unit, before[i], h[i], now[i],
                            o[0], o[1], o[2] / unit);
                    }
                }
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }

    private static float[] nearest(HydrologyGraph.RiverReach r, float x, float z) {
        float[] best = {1.0E9F, 0.0F, 0.0F};
        for (int i = 0; i < r.xs.length; i++) {
            float d = (float) Math.hypot(x - r.xs[i], z - r.zs[i]);
            if (d < best[0]) {
                best = new float[]{d, i, r.waterY[i]};
            }
        }
        return best;
    }

    private static float[] heights(WCell[] cells, float unit) {
        float[] h = new float[cells.length];
        for (int i = 0; i < h.length; i++) {
            h[i] = cells[i].height / unit;
        }
        return h;
    }
}
