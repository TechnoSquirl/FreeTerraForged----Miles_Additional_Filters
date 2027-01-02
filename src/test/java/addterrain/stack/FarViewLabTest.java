package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A lab, not a test: how fast the land comes when it is asked for as the far view asks (tiles of 8 x 8 chunks, nearest first, on many
 * threads, a few ms of other work a chunk), with its regions of 4 x 4 chunks made ahead on threads of their own or not.
 * FAR_LAB=preset.json;terrain.json;seed, FAR_AT=block x:block z:tiles out from it, FAR_RUNS=threads:ahead threads:tiles ahead:ms a chunk,...
 */
class FarViewLabTest {
    @Test
    void farView() throws Exception {
        String spec = System.getenv("FAR_LAB");
        Assumptions.assumeTrue(spec != null && !spec.isBlank());
        if (System.getenv("FAR_PROPS") != null) {
            for (String one : System.getenv("FAR_PROPS").split(",")) {
                System.setProperty("additional_terrain." + one.split("=")[0], one.split("=")[1]);
            }
        }
        if (System.getenv("FAR_TIMES") != null) {
            System.setProperty("additional_terrain.tileTimes", "true");
        }
        String[] p = spec.split(";"), at = System.getenv("FAR_AT").split(":");
        int cx = Integer.parseInt(at[0]) >> 7, cz = Integer.parseInt(at[1]) >> 7, out = Integer.parseInt(at[2]);
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        FilterSettings settings = FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow();
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
        List<int[]> jobs = new ArrayList<>();
        for (int z = -out; z < out; z++) {
            for (int x = -out; x < out; x++) {
                jobs.add(new int[] {cx + x, cz + z, (2 * x + 1) * (2 * x + 1) + (2 * z + 1) * (2 * z + 1)});
            }
        }
        jobs.sort(Comparator.comparingInt(j -> j[2]));
        for (String run : System.getenv("FAR_RUNS").split(",")) {
            String[] r = run.split(":");
            int threads = Integer.parseInt(r[0]), helpers = Integer.parseInt(r[1]), far = Integer.parseInt(r[2]);
            double ms = Double.parseDouble(r[3]);
            GeneratorContext ctx = BigPassTest.withBigPass(settings, Long.parseLong(p[2].trim()));
            try {
                ctx.rawChunkCache.getRawChunk(cx * 8, cz * 8);
                AtomicInteger next = new AtomicInteger(), ahead = new AtomicInteger();
                LongAdder waited = new LongAdder(), cpu = new LongAdder(), chunksDone = new LongAdder();
                List<Thread> work = new ArrayList<>(), help = new ArrayList<>();
                var times = java.lang.management.ManagementFactory.getThreadMXBean();
                long gc0 = gc(), t0 = System.nanoTime();
                for (int k = 0; k < helpers; k++) {
                    Thread t = new Thread(() -> {
                        // each region of the next tiles, a different one a thread
                        for (int i; (i = ahead.getAndIncrement()) < jobs.size() * 4; ) {
                            int[] j = jobs.get(i / 4);
                            while (i / 4 > next.get() + far && next.get() < jobs.size()) {
                                java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
                            }
                            ctx.filteredChunkCache.getFilteredChunk(j[0] * 8 + 4 * (i & 1), j[1] * 8 + 4 * (i >> 1 & 1));
                        }
                        cpu.add(times.getCurrentThreadCpuTime());
                    }, "ahead-" + k);
                    help.add(t);
                    t.start();
                }
                for (int k = 0; k < threads; k++) {
                    Thread t = new Thread(() -> {
                        for (int i; (i = next.getAndIncrement()) < jobs.size(); ) {
                            int[] j = jobs.get(i);
                            for (int c = 0; c < 64; c++) {
                                int x = j[0] * 8 + (c & 7), z = j[1] * 8 + (c >> 3);
                                long a = System.nanoTime();
                                for (int rz = z - 2 & -4; rz <= (z + 2 & -4); rz += 4) {
                                    for (int rx = x - 4 & -4; rx <= (x + 2 & -4); rx += 4) {
                                        ctx.filteredChunkCache.getFilteredChunk(rx, rz);
                                    }
                                }
                                long b = System.nanoTime();
                                waited.add(b - a);
                                chunksDone.increment();
                                while (System.nanoTime() - b < ms * 1e6) {
                                    Thread.onSpinWait();
                                }
                            }
                        }
                        cpu.add(times.getCurrentThreadCpuTime());
                    }, "far-" + k);
                    work.add(t);
                    t.start();
                }
                Thread look = System.getenv("FAR_SAMPLE") == null ? null : look();
                StringBuilder curve = new StringBuilder();
                for (long was = 0; work.stream().anyMatch(Thread::isAlive); ) {
                    Thread.sleep(2000L);
                    long now = chunksDone.sum();
                    int building = 0;
                    for (var e : Thread.getAllStackTraces().values()) {
                        for (StackTraceElement x : e) {
                            if (x.getClassName().endsWith("FineTiles") && x.getMethodName().equals("build")) {
                                building++;
                                break;
                            }
                        }
                    }
                    curve.append(' ').append((now - was) / 2).append('/').append(building);
                    was = now;
                }
                System.out.println("FAR processors " + Runtime.getRuntime().availableProcessors());
                System.out.println("FAR chunks a second/tiles being built, every 2 s:" + curve);
                if (look != null) {
                    look.interrupt();
                    look.join();
                }
                double s = (System.nanoTime() - t0) / 1e9;
                for (Thread t : help) {
                    t.join();
                }
                System.out.printf("FAR %s: %d chunks in %.1f s, %.0f a second; at their land %.0f%% of the threads' time; these threads used %.1f cores; %d ms of garbage collection, heap %d of %d MB%n", run, jobs.size() * 64, s,
                    jobs.size() * 64 / s, 100.0 * waited.sum() / 1e9 / s / threads, cpu.sum() / 1e9 / s, gc() - gc0,
                    (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20, Runtime.getRuntime().maxMemory() >> 20);
                if (System.getenv("FAR_TIMES") != null) {
                    addterrain.stack.filter.TerrainStack.PROFILE.entrySet().stream().sorted((x, y) -> Long.compare(y.getValue(), x.getValue())).limit(40)
                        .forEach(e -> System.out.printf("FAR stage %s %d ms%n", e.getKey(), e.getValue() / 1000000L));
                }
            } finally {
                ctx.close();
            }
        }
        addterrain.feature.ServerExtras.clear();
    }

    private static long gc() {
        return java.lang.management.ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(g -> g.getCollectionTime()).sum();
    }

    /** Looks every 25 ms what every thread of the land is at: running, or waiting where. */
    private static Thread look() {
        Thread t = new Thread(() -> {
            java.util.Map<String, Integer> at = new java.util.HashMap<>();
            int n = 0;
            while (!Thread.currentThread().isInterrupted()) {
                n++;
                for (var e : Thread.getAllStackTraces().entrySet()) {
                    StringBuilder s = new StringBuilder(e.getKey().getName().replaceAll("[0-9]+", "#")).append(e.getKey().getState() == Thread.State.RUNNABLE ? " RUNS " : " WAITS ");
                    int k = 0;
                    for (StackTraceElement x : e.getValue()) {
                        String c = x.getClassName();
                        if ((c.startsWith("addterrain") || c.startsWith("etcodehome")) && k++ < 5) {
                            s.append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(x.getMethodName()).append(':').append(x.getLineNumber()).append(" < ");
                        }
                    }
                    if (k > 0) {
                        at.merge(s.toString(), 1, Integer::sum);
                    }
                }
                try {
                    Thread.sleep(25L);
                } catch (InterruptedException e) {
                    break;
                }
            }
            int all = n;
            at.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(45).forEach(e -> System.out.printf("FAR %6.2f %s%n", (double) e.getValue() / all, e.getKey()));
        });
        t.start();
        return t;
    }
}
