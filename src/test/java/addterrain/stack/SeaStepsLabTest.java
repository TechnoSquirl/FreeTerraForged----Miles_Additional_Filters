package addterrain.stack;

import addterrain.arches.Headland;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without STEPS_AT (x:z:half,...): where the sea's floor drops by STEP blocks or more from one block to the next in a world (COAST_LAB), and which layer makes it. */
class SeaStepsLabTest {
    private static final float STEP = 4.0F;

    @Test
    void steps() throws Exception {
        String at = System.getenv("STEPS_AT"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true), LabCoast.amounts()));
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            BigPass big = BigPass.of(ctx);
            float unit = ctx.levels.unit, sea = ctx.levels.water;
            for (String place : at.split(",")) {
                String[] q = place.split(":");
                int half = Integer.parseInt(q[2]), x0 = Integer.parseInt(q[0]) - half, z0 = Integer.parseInt(q[1]) - half, n = 2 * half;
                long t0 = System.nanoTime();
                float[] h = new float[n * n];
                java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
                    Cell c = new Cell();
                    for (int i = 0; i < n; i++) {
                        float d = big.shore().distance(x0 + i, z0 + j);
                        if (d < -260.0F || d > 60.0F) {
                            h[j * n + i] = Float.NaN;
                            continue;
                        }
                        c.reset();
                        ctx.heightmap.applyTerrain(c, x0 + i, z0 + j);
                        h[j * n + i] = (c.height - sea) / unit;
                    }
                });
                int[] to = new int[n * n];
                int wet = 0, all = 0;
                for (int k = 0; k < n * n; k++) {
                    wet += h[k] < -1.0F ? 1 : 0;
                    for (int o : new int[] {1, -1, n, -n}) {
                        int b = k + o;
                        if (b < 0 || b >= n * n || Math.abs(o) == 1 && b / n != k / n || !(h[k] < -1.0F) || Float.isNaN(h[b])) {
                            continue;
                        }
                        if (h[k] - h[b] >= STEP && (to[k] == 0 || h[b] < h[to[k] - 1])) {
                            to[k] = b + 1;
                        }
                    }
                    all += to[k] != 0 ? 1 : 0;
                }
                // runs of them
                List<int[]> runs = new ArrayList<>();
                boolean[] seen = new boolean[n * n];
                for (int k = 0; k < n * n; k++) {
                    if (to[k] == 0 || seen[k]) {
                        continue;
                    }
                    ArrayDeque<Integer> open = new ArrayDeque<>(List.of(k));
                    seen[k] = true;
                    int size = 0, worst = k;
                    while (!open.isEmpty()) {
                        int a = open.poll();
                        size++;
                        worst = h[a] - h[to[a] - 1] > h[worst] - h[to[worst] - 1] ? a : worst;
                        for (int dz = -2; dz <= 2; dz++) {
                            for (int dx = -2; dx <= 2; dx++) {
                                int i = a % n + dx, j = a / n + dz;
                                if (i >= 0 && j >= 0 && i < n && j < n && to[j * n + i] != 0 && !seen[j * n + i]) {
                                    seen[j * n + i] = true;
                                    open.add(j * n + i);
                                }
                            }
                        }
                    }
                    runs.add(new int[] {size, worst});
                }
                runs.sort((a, b) -> b[0] - a[0]);
                System.out.printf("STEPS %s: %d places of %d under water, %d runs, %d of 8 blocks and longer, in %d s%n", place, all, wet, runs.size(), runs.stream().filter(r -> r[0] >= 8).count(), (System.nanoTime() - t0) / 1000000000L);
                for (int[] r : runs.subList(0, Math.min(runs.size(), 14))) {
                    int k = r[1], b = to[k] - 1;
                    System.out.printf("STEP  run of %d at %d %d: %.1f to %.1f | %s | %s%n", r[0], x0 + k % n, z0 + k / n, h[k], h[b], layers(big, x0 + k % n, z0 + k / n), layers(big, x0 + b % n, z0 + b / n));
                }
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }

    private static String layers(BigPass big, int x, int z) {
        Cell c = new Cell();
        big.raw(c, x, z);
        float raw = (float) big.rawLandForTests().at(x, z), cliff = Math.min(raw, big.cliffCoasts().apply(raw, big.rawLandForTests(), x, z));
        float shelf = big.shore().shelf(cliff, x, z, 1L), beach = big.beaches().apply(shelf, raw, x, z), sand = (float) Math.max(beach, big.shallows(beach, x, z)), ledges = big.ledges(sand, x, z);
        double isle = -99.0, bar = -99.0;
        for (Isle i : big.isles().around(x, z)) {
            isle = Math.max(isle, i.height(x, z));
        }
        for (SandBar s : big.sandBars().around(x, z)) {
            bar = Math.max(bar, big.sandBars().height(s, x, z));
        }
        return String.format("raw %.1f cliff %.1f shelf %.1f beach %.1f sand %.1f ledges %.1f isle %.1f bar %.1f shoal %.1f head %.1f pools %.1f", raw, cliff, shelf, beach, sand, ledges, isle, bar, Math.max(-99.0, big.shoals().sand(x, z)),
            big.headlands().shape(-99.0F, x, z, new Headland[1]), Math.max(-99.0, big.tidePools().rock(x, z)));
    }
}
