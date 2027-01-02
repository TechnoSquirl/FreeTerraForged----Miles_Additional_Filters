package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A lab, not a test: how long a real world's land takes, and a fingerprint of it (the same before and after a change that only makes it
 * faster). SPEED_LAB=preset.json;terrain.json;seed and SPEED_AT=tile x:tile z:tiles across; SPEED_THREADS=1,8. Skipped otherwise.
 */
class SpeedLabTest {
    @Test
    void speed() throws Exception {
        String spec = System.getenv("SPEED_LAB");
        Assumptions.assumeTrue(spec != null && !spec.isBlank());
        String[] p = spec.split(";"), at = System.getenv("SPEED_AT").split(":");
        int tx = Integer.parseInt(at[0]), tz = Integer.parseInt(at[1]), n = Integer.parseInt(at[2]);
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        FilterSettings settings = FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow();
        FineTiles.BUILD_AHEAD = false;
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
        for (String t : System.getenv("SPEED_THREADS").split(",")) {
            int threads = Integer.parseInt(t.trim());
            GeneratorContext ctx = BigPassTest.withBigPass(settings, Long.parseLong(p[2].trim()));
            try {
                FineTiles tiles = Terrain.tiles(ctx);
                long t0 = System.nanoTime();
                Thread sampler = System.getenv("SPEED_SAMPLE") == null ? null : sampler();
                ctx.rawChunkCache.getRawChunk(tx * 16, tz * 16);
                if (sampler != null) {
                    sampler.interrupt();
                    sampler.join();
                }
                long t1 = System.nanoTime();
                long[] print = new long[n * n];
                on(threads, n * n, i -> {
                    FineTiles.Data d = tiles.tile(tx + i % n, tz + i / n);
                    long h = 7L;
                    for (int k = 0; k < FineTiles.SIZE * FineTiles.SIZE; k++) {
                        h = h * 1000003L ^ Float.floatToIntBits(d.height(k % FineTiles.SIZE, k / FineTiles.SIZE));
                    }
                    print[i] = h;
                });
                long t2 = System.nanoTime();
                // single columns all over the area, as biomes and the far view ask for them
                int columns = 40000, side = n * FineTiles.SIZE;
                long[] sums = new long[columns];
                on(threads, columns, i -> {
                    int x = tx * 256 + Math.floorMod(i * 7919, side), z = tz * 256 + Math.floorMod(i * 104729, side);
                    Cell cell = new Cell();
                    ctx.heightmap.applyTerrain(cell, x, z);
                    sums[i] = Float.floatToIntBits(cell.height);
                });
                long t3 = System.nanoTime();
                System.out.printf("SPEED %d threads: rivers %d ms, %d tiles %d ms (%d ms each), columns %.2f us of thread time each; tiles %x columns %x%n", threads, (t1 - t0) / 1000000L,
                    n * n, (t2 - t1) / 1000000L, (t2 - t1) / 1000000L / (n * n), (t3 - t2) / 1e3 / columns * threads, java.util.Arrays.hashCode(print), java.util.Arrays.hashCode(sums));
            } finally {
                ctx.close();
            }
        }
        addterrain.feature.ServerExtras.clear();
    }

    /** Looks every 20 ms where the river planning is and says so in the end: the share of its time under each of our and FreeTerraForged's methods. */
    private static Thread sampler() {
        Thread t = new Thread(() -> {
            java.util.Map<String, Integer> under = new java.util.HashMap<>();
            int all = 0;
            while (!Thread.currentThread().isInterrupted()) {
                for (var e : Thread.getAllStackTraces().entrySet()) {
                    if (e.getKey().getState() != Thread.State.RUNNABLE || java.util.Arrays.stream(e.getValue()).noneMatch(x -> x.getClassName().contains("BigPass") || x.getClassName().contains("voronoi"))) {
                        continue;
                    }
                    all++;
                    java.util.Set<String> seen = new java.util.HashSet<>();
                    for (StackTraceElement x : e.getValue()) {
                        String c = x.getClassName();
                        if ((c.startsWith("addterrain") || c.contains("rivermap") || c.contains("glacier")) && seen.add(c + x.getMethodName() + x.getLineNumber())) {
                            under.merge(c.substring(c.lastIndexOf('.') + 1) + "." + x.getMethodName() + ":" + x.getLineNumber(), 1, Integer::sum);
                        }
                    }
                }
                try {
                    Thread.sleep(20L);
                } catch (InterruptedException e) {
                    break;
                }
            }
            int n = all;
            under.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(70).forEach(e -> System.out.printf("SPEED %5.1f%% %s%n", 100.0 * e.getValue() / n, e.getKey()));
        });
        t.start();
        return t;
    }

    private static void on(int threads, int n, IntConsumer work) {
        AtomicInteger next = new AtomicInteger();
        Thread[] all = new Thread[threads];
        java.util.concurrent.atomic.AtomicReference<Throwable> failed = new java.util.concurrent.atomic.AtomicReference<>();
        for (int k = 0; k < threads; k++) {
            all[k] = new Thread(() -> {
                try {
                    for (int i; (i = next.getAndIncrement()) < n; ) {
                        work.accept(i);
                    }
                } catch (Throwable t) {
                    failed.set(t);
                }
            }, "speed-" + k);
            all[k].start();
        }
        for (Thread t : all) {
            try {
                t.join();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
        if (failed.get() != null) {
            throw new RuntimeException(failed.get());
        }
    }
}
