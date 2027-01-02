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

/** Skipped without INLAND_MAP (name:x:z:half:step,...): a map of a world's (COAST_LAB) land as it is made: sea blue, inland water green, land grey; and the walls under water. */
class InlandMapLabTest {
    @Test
    void map() throws Exception {
        String at = System.getenv("INLAND_MAP"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
            BigPass big = BigPass.of(ctx);
            float unit = ctx.levels.unit, sea = ctx.levels.water;
            for (String place : at.split(",")) {
                String[] q = place.split(":");
                int x = Integer.parseInt(q[1]), z = Integer.parseInt(q[2]), half = Integer.parseInt(q[3]), step = Integer.parseInt(q[4]), n = 2 * half / step;
                long t0 = System.nanoTime();
                float[] h = new float[n * n], raw = new float[n * n];
                boolean[] lake = new boolean[n * n];
                java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
                    Cell c = new Cell();
                    for (int i = 0; i < n; i++) {
                        int k = j * n + i, bx = x - half + i * step, bz = z - half + j * step;
                        c.reset();
                        big.raw(c, bx, bz);
                        raw[k] = (c.height - sea) / unit;
                        c.reset();
                        ctx.heightmap.applyTerrain(c, bx, bz);
                        h[k] = (c.height - sea) / unit;
                        lake[k] = h[k] <= 0.0F && c.terrain.isLake();
                    }
                });
                BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
                int walls = 0, lakes = 0, wet = 0;
                for (int k = 0; k < n * n; k++) {
                    int g;
                    if (h[k] <= 0.0F) {
                        int d = (int) Math.min(200.0F, -h[k] * 3.5F);
                        g = lake[k] ? 60 << 16 | 230 - d << 8 | 120 : 40 << 16 | (150 - d / 2) << 8 | 255 - d / 2;
                        wet++;
                        lakes += lake[k] ? 1 : 0;
                    } else {
                        int v = (int) Math.min(255.0F, 110.0F + h[k] * 1.6F);
                        g = v << 16 | v << 8 | v;
                    }
                    if (step == 1 && k % n + 1 < n && k / n + 1 < n && h[k] < -1.0F) {
                        for (int o : new int[] {k + 1, k + n}) {
                            if (h[o] < -1.0F && Math.abs(h[k] - h[o]) > 3.0F && Math.abs(raw[k] - raw[o]) < 2.0F) {
                                walls++;
                                g = 0xFF0000;
                            }
                        }
                    }
                    img.setRGB(k % n, k / n, g);
                }
                javax.imageio.ImageIO.write(img, "png", new java.io.File(p[3], "map_" + q[0] + ".png"));
                System.out.println("INMAP " + q[0] + " wet " + wet + ", of it inland " + lakes + ", walls of ours under water " + walls + ", " + (System.nanoTime() - t0) / 1000000 + " ms");
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
        }
    }
}
