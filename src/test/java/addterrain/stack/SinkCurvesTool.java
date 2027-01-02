package addterrain.stack;

import addterrain.settings.TerrainPack;
import addterrain.stack.filter.TerrainStack;
import addterrain.stack.types.TypeStack;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.filter.CliffRelaxation;
import etcodehome.freeterraforged.world.worldgen.cell.filter.Erosion;
import etcodehome.freeterraforged.world.worldgen.cell.filter.Filter;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Not a test: measures the Sink curves shipped in sink.json (how far each type's filters lower land of each height at large), on
 * FreeTerraForged's own land of its default preset, seed 42. Runs only with AT_CALIBRATE set to the file to write.
 */
class SinkCurvesTool {
    @Test
    void calibrate() throws Exception {
        String to = System.getenv("AT_CALIBRATE");
        if (to == null || to.isEmpty()) {
            return;
        }
        StackFiltersTest.world();
        GeneratorContext ctx = StackFiltersTest.context();
        float sea = ctx.levels.water, unit = ctx.levels.unit;
        // the reference land: the highest tiles near the spawn, and some of middling and low land
        List<int[]> tiles = new ArrayList<>();
        List<float[]> stats = new ArrayList<>();
        Cell c = new Cell();
        for (int tz = -12; tz <= 12; tz++) {
            for (int tx = -12; tx <= 12; tx++) {
                float most = -1e9F, sum = 0;
                int n = 0;
                for (int z = 0; z < 256; z += 32) {
                    for (int x = 0; x < 256; x += 32) {
                        ctx.heightmap.applyTerrain(c.reset(), tx * 256 + x, tz * 256 + z);
                        float h = (c.height - sea) / unit;
                        most = Math.max(most, h);
                        sum += Math.max(0, h);
                        n++;
                    }
                }
                tiles.add(new int[] {tx, tz});
                stats.add(new float[] {most, sum / n});
            }
        }
        Integer[] order = IntStream.range(0, tiles.size()).boxed().toArray(Integer[]::new);
        Arrays.sort(order, (a, b) -> Float.compare(stats.get(b)[0], stats.get(a)[0]));
        List<int[]> chosen = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            chosen.add(tiles.get(order[i]));
        }
        Arrays.sort(order, (a, b) -> Float.compare(Math.abs(stats.get(a)[1] - 40), Math.abs(stats.get(b)[1] - 40)));
        for (int i = 0, k = 0; k < 3 && i < order.length; i++) {
            if (!chosen.contains(tiles.get(order[i]))) {
                chosen.add(tiles.get(order[i]));
                k++;
            }
        }
        System.out.println("CALIBRATE tiles " + chosen.stream().map(Arrays::toString).toList());
        // the dry land of each tile and FreeTerraForged's own filters on it, once
        Filter[] before = {CliffRelaxation.factory(ctx, 1).apply(0), Erosion.factory(ctx).apply(0), CliffRelaxation.factory(ctx, 2).apply(0)};
        int total = FineTiles.TOTAL;
        List<Cell[]> lands = new ArrayList<>();
        List<float[]> raws = new ArrayList<>();
        for (int[] t : chosen) {
            int x0 = t[0] * 256 - FineTiles.BORDER, z0 = t[1] * 256 - FineTiles.BORDER;
            Cell[] cells = new Cell[total * total];
            float[] raw = new float[cells.length];
            for (int i = 0; i < cells.length; i++) {
                Cell cell = cells[i] = new Cell();
                ctx.heightmap.applyTerrain(cell, x0 + i % total, z0 + i / total);
                ctx.heightmap.applyClimate(cell, x0 + i % total, z0 + i / total, true);
                cell.riverMask = 1.0F;
                raw[i] = (cell.height - sea) / unit;
            }
            FineTiles.Grid grid = new FineTiles.Grid(x0, z0, cells);
            for (Filter f : before) {
                f.apply(grid, x0, z0, 1);
            }
            for (Cell cell : cells) {
                cell.temperature = 0.5F + 0.5F * cell.temperature;
                cell.moisture = 0.5F + 0.5F * cell.moisture;
            }
            lands.add(cells);
            raws.add(raw);
        }
        FilterSettings settings = TerrainPack.defaults();
        TypeStack ts = TypeStack.of(settings, settings.types);
        Map<String, float[]> bySignature = new HashMap<>();
        JsonObject curves = new JsonObject();
        TerrainStack.HeightSource dry = (x, z) -> {
            Cell d = new Cell();
            ctx.heightmap.applyTerrain(d, x, z);
            return d.height;
        };
        for (int g = 1; g < TerrainStack.GROUPS.length; g++) {
            String group = TerrainStack.GROUPS[g];
            for (int s = 1; s < ts.settings.presetCount(group); s++) {
                String prefix = FilterSettings.presetGroup(group, s);
                StringBuilder sig = new StringBuilder();
                ts.settings.runOrder().stream().filter(k -> k.startsWith(prefix + "/") || k.startsWith(prefix + "@")).forEach(k ->
                    sig.append(k.substring(prefix.length())).append(FilterSettings.StackEntry.CODEC.encodeStart(JsonOps.INSTANCE, ts.settings.stack.get(k)).getOrThrow()));
                if (sig.length() == 0) {
                    continue;
                }
                int type = ts.typeOf(g, s);
                String name = group + "/" + settings.types.list.get(type).name;
                float[] curve = bySignature.get(sig.toString());
                if (curve == null) {
                    long t0 = System.nanoTime();
                    curve = measure(ctx, ts.settings, g, s, chosen, lands, raws, dry);
                    bySignature.put(sig.toString(), curve);
                    System.out.printf("CALIBRATE %s: %s (%d ms)%n", name, Arrays.toString(curve), (System.nanoTime() - t0) / 1000000);
                }
                JsonArray a = new JsonArray();
                for (float v : curve) {
                    a.add(Math.round(v * 100) / 100.0F);
                }
                curves.add(name, a);
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("bin", Sink.BIN);
        out.addProperty("sigma", Sink.SIGMA);
        out.addProperty("measured", "FreeTerraForged's default preset, seed 42, tiles " + chosen.stream().map(Arrays::toString).toList());
        out.add("curves", curves);
        Files.writeString(Path.of(to), new GsonBuilder().setPrettyPrinting().create().toJson(out));
        StackFiltersTest.close();
    }

    private static float[] measure(GeneratorContext ctx, FilterSettings settings, int g, int slot, List<int[]> chosen, List<Cell[]> lands,
        List<float[]> raws, TerrainStack.HeightSource dry) {
        double[] sum = new double[Sink.POINTS];
        double[] count = new double[Sink.POINTS];
        int total = FineTiles.TOTAL;
        for (int k = 0; k < chosen.size(); k++) {
            int x0 = chosen.get(k)[0] * 256 - FineTiles.BORDER, z0 = chosen.get(k)[1] * 256 - FineTiles.BORDER;
            Cell[] cells = new Cell[total * total];
            float[] was = new float[cells.length];
            for (int i = 0; i < cells.length; i++) {
                cells[i] = new Cell();
                cells[i].copyFrom(lands.get(k)[i]);
                was[i] = cells[i].height;
            }
            TerrainStack.PREVIEW_GROUP.set(g);
            TerrainStack.PREVIEW_SLOT.set(slot);
            TerrainStack stack;
            try {
                stack = new TerrainStack(settings, ctx.levels, (int)ctx.seed.root());
            } finally {
                TerrainStack.PREVIEW_GROUP.remove();
                TerrainStack.PREVIEW_SLOT.remove();
            }
            stack.apply(new FineTiles.Grid(x0, z0, cells), dry);
            float[] out = new float[cells.length];
            for (int i = 0; i < cells.length; i++) {
                out[i] = cells[i].height;
            }
            FineTiles.detailOnly(cells, was, total, Sink.SIGMA);
            float[] raw = raws.get(k);
            for (int z = FineTiles.BORDER; z < total - FineTiles.BORDER; z++) {
                for (int x = FineTiles.BORDER; x < total - FineTiles.BORDER; x++) {
                    int i = z * total + x;
                    float h = raw[i];
                    if (!(h > 0.0F)) {
                        continue;
                    }
                    float low = (out[i] - cells[i].height) / ctx.levels.unit;
                    float u = h / Sink.BIN;
                    int b = Math.min(Sink.POINTS - 2, (int)u);
                    float f = Math.min(1.0F, u - b);
                    sum[b] += (1 - f) * low;
                    count[b] += 1 - f;
                    sum[b + 1] += f * low;
                    count[b + 1] += f;
                }
            }
        }
        float[] curve = new float[Sink.POINTS];
        int last = -1;
        for (int b = 0; b < Sink.POINTS; b++) {
            if (count[b] >= 50) {
                curve[b] = (float)(sum[b] / count[b]);
                if (last >= 0 && b - last > 1) {
                    for (int q = last + 1; q < b; q++) {
                        curve[q] = curve[last] + (curve[b] - curve[last]) * (q - last) / (b - last);
                    }
                }
                last = b;
            } else if (last < 0) {
                curve[b] = Float.NaN;
            }
        }
        // below the first point measured: down to nothing at the sea; past the last: its slope, gently
        int first = 0;
        while (first < Sink.POINTS && Float.isNaN(curve[first])) {
            first++;
        }
        for (int b = 0; b < first && first < Sink.POINTS; b++) {
            curve[b] = curve[first] * b / (float)first;
        }
        if (last >= 1) {
            float slope = Math.max(-0.5F, Math.min(0.0F, (curve[last] - curve[last - 1])));
            for (int b = last + 1; b < Sink.POINTS; b++) {
                curve[b] = curve[last] + slope * (b - last);
            }
        }
        return Sink.monotone(curve);
    }
}
