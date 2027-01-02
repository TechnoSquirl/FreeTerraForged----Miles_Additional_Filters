package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without WOBBLE_MAP (x:z:half:step): a world's (COAST_LAB) zones by its control points, as its sliders stand and wandering (0.5 and 1). */
class WobbleMapLabTest {
    @Test
    void map() throws Exception {
        String at = System.getenv("WOBBLE_MAP"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";"), q = at.split(":");
        int x = Integer.parseInt(q[0]), z = Integer.parseInt(q[1]), half = Integer.parseInt(q[2]), step = Integer.parseInt(q[3]), n = 2 * half / step;
        BigPassTest.world();
        Preset preset = Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow();
        BigPassTest.usePreset(preset);
        long seed = Long.parseLong(p[2]);
        var ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), seed);
        var cp = preset.world().controlPoints;
        float[] points = {cp.deepOcean, cp.shallowOcean, cp.beach, cp.coast, cp.inland};
        int[] colour = {0x15306B, 0x2C62B8, 0x6FB7E8, 0xF1DFA0, 0xB9C46A, 0x5E8F4A};
        BufferedImage img = new BufferedImage(3 * n + 20, n, BufferedImage.TYPE_INT_RGB);
        for (int k = 0; k < 3; k++) {
            CoastWobble w = new CoastWobble(seed, 0.5 * k, points);
            int kk = k;
            java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
                Cell c = new Cell();
                for (int i = 0; i < n; i++) {
                    int bx = x - half + i * step, bz = z - half + j * step;
                    c.reset();
                    ctx.heightmap.continent().apply(c, bx, bz);
                    float v = w.at(bx, bz, c.controlPoint);
                    int zone = 0;
                    while (zone < 5 && v >= points[zone]) {
                        zone++;
                    }
                    img.setRGB(kk * (n + 10) + i, j, colour[zone]);
                }
            });
        }
        javax.imageio.ImageIO.write(img, "png", new java.io.File(p[3], "wobble.png"));
    }
}
