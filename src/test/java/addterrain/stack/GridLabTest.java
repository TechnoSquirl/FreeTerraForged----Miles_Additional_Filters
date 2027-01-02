package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without GRID_LAB (name:x:z:half,...): the finished land of a world (COAST_LAB) block by block, as floats for tools/py/gridview.py. */
class GridLabTest {
    @Test
    void grid() throws Exception {
        String at = System.getenv("GRID_LAB"), spec = System.getenv("COAST_LAB");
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
                int x = Integer.parseInt(q[1]), z = Integer.parseInt(q[2]), half = Integer.parseInt(q[3]), n = 2 * half;
                float[] h = new float[3 * n * n];
                java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
                    Cell c = new Cell();
                    for (int i = 0; i < n; i++) {
                        int k = 3 * (j * n + i), bx = x - half + i, bz = z - half + j;
                        c.reset();
                        ctx.heightmap.applyTerrain(c, bx, bz);
                        h[k] = (c.height - sea) / unit;
                        CoastCliffs.Place pl = big.cliffAt(bx, bz);
                        h[k + 1] = pl == null ? -99.0F : (float) pl.edge();
                        h[k + 2] = pl == null ? 0.0F : (float) pl.under();
                    }
                });
                java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(4 * h.length).order(java.nio.ByteOrder.LITTLE_ENDIAN);
                b.asFloatBuffer().put(h);
                Files.write(Path.of(p[3], "grid_" + q[0] + ".f32"), b.array());
                System.out.println("GRID " + q[0] + " " + n);
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }
}
