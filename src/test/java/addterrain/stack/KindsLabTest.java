package addterrain.stack;

import addterrain.arches.Headland;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without KINDS_AT (x:z:half,...): how many of each kind of headland and how many arches on isles stand in a square of a world (COAST_LAB), and where. */
class KindsLabTest {
    @Test
    void kinds() throws Exception {
        String at = System.getenv("KINDS_AT"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true), LabCoast.amounts()));
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            BigPass big = BigPass.of(ctx);
            for (String place : at.split(",")) {
                String[] q = place.split(":");
                int x = Integer.parseInt(q[0]), z = Integer.parseInt(q[1]), half = Integer.parseInt(q[2]), g = addterrain.arches.Headlands.GRID;
                var kinds = new java.util.concurrent.ConcurrentSkipListMap<String, Integer>();
                var all = new java.util.concurrent.ConcurrentLinkedQueue<String>();
                int n = 2 * half / g, x0 = (x - half) / g, z0 = (z - half) / g;
                java.util.stream.IntStream.range(0, n * n).parallel().forEach(i -> {
                    for (Headland h : big.headlands().square(x0 + i % n, z0 + i / n)) {
                        String k = h.kind + (h.openings.length == 2 ? " double" : "");
                        kinds.merge(k, 1, Integer::sum);
                        if (h.openings.length > 0) {
                            all.add(k + " " + h);
                        }
                    }
                });
                int m = 2 * half / Isles.GRID, ix = (x - half) / Isles.GRID, iz = (z - half) / Isles.GRID;
                java.util.stream.IntStream.range(0, m * m).parallel().forEach(i -> {
                    for (Isle s : big.isles().square(ix + i % m, iz + i / m)) {
                        kinds.merge("isle" + (s.arch != null ? s.arch.leaning ? " lopsided arch" : " arch" : ""), 1, Integer::sum);
                    }
                });
                int cm = 2 * half / addterrain.arches.SeaCaves.GRID, cx = (x - half) / addterrain.arches.SeaCaves.GRID, cz = (z - half) / addterrain.arches.SeaCaves.GRID;
                java.util.stream.IntStream.range(0, cm * cm).parallel().forEach(i -> {
                    for (addterrain.arches.SeaCave s : big.seaCaves().square(cx + i % cm, cz + i / cm)) {
                        kinds.merge("sea cave", 1, Integer::sum);
                        System.out.println("KIND " + s);
                    }
                });
                int l = 2 * half / BigPass.LOOK, lx = (x - half) / BigPass.LOOK, lz = (z - half) / BigPass.LOOK, t = 2 * half / TidePools.GRID, tx = (x - half) / TidePools.GRID, tz = (z - half) / TidePools.GRID;
                var ours = new java.util.concurrent.ConcurrentSkipListSet<String>();
                java.util.stream.IntStream.range(0, l * l).parallel().forEach(i -> {
                    int[] d = big.dunesIn(lx + i % l, lz + i / l), c = big.chalkIn(lx + i % l, lz + i / l);
                    if (d != null) {
                        kinds.merge("dunes", 1, Integer::sum);
                        ours.add("dunes " + d[0] + " " + d[1]);
                    }
                    if (c != null) {
                        kinds.merge("chalk", 1, Integer::sum);
                        ours.add("chalk " + c[0] + " " + c[1]);
                    }
                });
                java.util.stream.IntStream.range(0, t * t).parallel().forEach(i -> {
                    TidePools.Platform s = big.tidePools().square(tx + i % t, tz + i / t);
                    if (s != null) {
                        kinds.merge("tide pools", 1, Integer::sum);
                        ours.add(s.toString());
                    }
                });
                for (String w : new String[] {"dunes", "chalk", "tide"}) {
                    ours.stream().filter(s -> s.startsWith(w)).limit(9).forEach(s -> System.out.println("KIND " + s));
                }
                System.out.println("KINDS " + place + " " + kinds);
                all.stream().sorted().limit(12).forEach(s -> System.out.println("KIND " + s));
            }
            System.out.println("KINDS why " + addterrain.arches.Headlands.turnedDown());
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }
}
