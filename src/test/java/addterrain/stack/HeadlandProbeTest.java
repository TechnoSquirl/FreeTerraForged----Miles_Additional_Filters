package addterrain.stack;

import addterrain.arches.Headland;
import addterrain.arches.Headlands;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A probe, not a test: with HEADLAND_PROBE=seed,x,z,squares set, lists the headlands FreeTerraForged's default preset with our
 * defaults gets round (x, z) (its own climate), with places on the water to look at each from. Skipped otherwise.
 */
class HeadlandProbeTest {
    @Test
    void probe() {
        String spec = System.getenv("HEADLAND_PROBE");
        Assumptions.assumeTrue(spec != null && !spec.isBlank());
        String[] p = spec.split(",");
        long seed = Long.parseLong(p[0].trim());
        int cx = Integer.parseInt(p[1].trim()), cz = Integer.parseInt(p[2].trim()), r = Integer.parseInt(p[3].trim());
        BigPassTest.world();
        GeneratorContext ctx = BigPassTest.withBigPass(addterrain.settings.TerrainPack.defaults(), seed);
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
        try {
            Headlands hl = BigPass.of(ctx).headlands();
            int g = Headlands.GRID, gx0 = Math.floorDiv(cx, g), gz0 = Math.floorDiv(cz, g), n = 0;
            for (int gz = gz0 - r; gz <= gz0 + r; gz++) {
                for (int gx = gx0 - r; gx <= gx0 + r; gx++) {
                    for (Headland h : hl.square(gx, gz)) {
                        n++;
                        Cell at = new Cell();
                        ctx.heightmap.applyTerrain(at, h.x, h.z);
                        int[] a = h.lookFrom(1, 34.0), b = h.lookFrom(-1, 34.0);
                        System.out.printf("PROBE %s; %.1f over the sea there; look from %d %d or %d %d%n", h, (at.height - ctx.levels.water) / ctx.levels.unit, a[0], a[1], b[0], b[1]);
                    }
                }
            }
            // the cliff coast there: shore on a 16-block grid of the raw land, in a cliff patch
            CoastCliffs cliffs = new CoastCliffs((int) ctx.seed.root());
            int step = 16, x0 = (gx0 - r) * g, z0 = (gz0 - r) * g, side = (2 * r + 1) * g / step;
            float[] h = new float[side * side];
            for (int j = 0; j < side; j++) {
                for (int i = 0; i < side; i++) {
                    Cell c = new Cell();
                    BigPass.of(ctx).raw(c, x0 + i * step, z0 + j * step);
                    h[j * side + i] = c.height - ctx.levels.water;
                }
            }
            long shore = 0, cliff = 0;
            for (int j = 1; j < side - 1; j++) {
                for (int i = 1; i < side - 1; i++) {
                    int k = j * side + i;
                    if (h[k] > 0 && (h[k - 1] <= 0 || h[k + 1] <= 0 || h[k - side] <= 0 || h[k + side] <= 0)) {
                        shore += step;
                        cliff += cliffs.patch(x0 + i * step, z0 + j * step) > 0.55 ? step : 0;
                    }
                }
            }
            System.out.printf("PROBE %d headlands in %d squares round %d %d; coast %.1f km, in cliff patches %.1f km: %.1f per 10 km of it; turned down: %s%n", n,
                (2 * r + 1) * (2 * r + 1), cx, cz, shore / 1000.0, cliff / 1000.0, n * 10000.0 / Math.max(1, cliff), Headlands.turnedDown());
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }
}
