package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without MEASURE_LAB (x:z:half): how fast FreeTerraForged's measure rises inland where its land begins, in a world (COAST_LAB). */
class MeasureLabTest {
    @Test
    void slope() throws Exception {
        String at = System.getenv("MEASURE_LAB"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";"), q = at.split(":");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true), LabCoast.amounts()));
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            BigPass big = BigPass.of(ctx);
            int x0 = Integer.parseInt(q[0]), z0 = Integer.parseInt(q[1]), half = Integer.parseInt(q[2]);
            var continent = ctx.heightmap.continent();
            java.util.ArrayList<Double> shore = new java.util.ArrayList<>(), rise = new java.util.ArrayList<>();
            for (int z = z0 - half; z < z0 + half; z += 24) {
                double before = Double.NaN;
                for (int x = x0 - half; x < x0 + half; x += 2) {
                    double h = big.rawAbove((double) x, (double) z);
                    if (before <= 0.0 && h > 0.0 || before > 0.0 && h <= 0.0) {
                        shore.add((double) cp(continent, x - 1, z));
                        rise.add(Math.hypot(cp(continent, x + 8, z) - cp(continent, x - 10, z), cp(continent, x - 1, z + 9) - cp(continent, x - 1, z - 9)) / 18.0);
                    }
                    before = h;
                }
            }
            java.util.Collections.sort(shore);
            java.util.Collections.sort(rise);
            for (int k = 0; k <= 10; k++) {
                int i = Math.min(shore.size() - 1, shore.size() * k / 10);
                System.out.printf("MEASURE %d%% of %d: at the shore %.4f, a block %.6f%n", 10 * k, shore.size(), shore.get(i), rise.get(i));
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }

    private static float cp(etcodehome.freeterraforged.world.worldgen.cell.continent.Continent c, int x, int z) {
        Cell cell = new Cell();
        c.apply(cell, x, z);
        return cell.controlPoint;
    }
}
