package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import addterrain.arches.Headlands;
import addterrain.settings.TerrainExtras;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The quick look whether a shore can lie near a place: never wrong, and what lies far from the sea is worked out without reading the land. */
class CoastlineTest {
    private static final float SHALLOW = 0.25F, COAST = 0.48F;

    /** A continent 6000 blocks across round the origin, its shore in bays, an island 180 across off it at (4200, 0). */
    private static double out(double x, double z) {
        double a = Math.atan2(z, x);
        return Math.hypot(x, z) - 3000 - 160 * Math.sin(9 * a) - 40 * Math.sin(41 * a);
    }

    private static float measure(double x, double z) {
        return (float) Math.max(0.0, Math.min(1.0, 0.37 - out(x, z) / 500));
    }

    private static float land(double x, double z) {
        double o = out(x, z), isle = 90 - Math.hypot(x - 4200, z);
        float h = (float) (o < 0 ? 2 + Math.min(60, -0.2 * o) : -6 - Math.min(100, 0.4 * o));
        return isle > 0 ? (float) (1 + 0.2 * isle) : isle > -250 ? (float) Math.max(h, 0.4 * isle - 2) : h;
    }

    private static Coastline line(AtomicInteger reads) {
        return new Coastline(CoastlineTest::measure, (x, z) -> {
            reads.incrementAndGet();
            return land(x, z);
        }, SHALLOW, COAST);
    }

    @Test
    @DisplayName("A box said to be all land or all sea is, and most of the country and the deep sea are said to be")
    void right() {
        Coastline line = line(new AtomicInteger());
        java.util.Random r = new java.util.Random(3);
        int dry = 0, wet = 0;
        for (int n = 0; n < 4000; n++) {
            double x = r.nextDouble() * 10000 - 5000, z = r.nextDouble() * 10000 - 5000, w = 20 + r.nextDouble() * 500;
            int side = line.side(x, z, x + w, z + w);
            dry += side > 0 ? 1 : 0;
            wet += side < 0 ? 1 : 0;
            for (int k = 0; k < 60 && side != 0; k++) {
                double px = x + r.nextDouble() * w, pz = z + r.nextDouble() * w;
                assertEquals(side > 0, land(px, pz) > 0.0F, px + " " + pz);
            }
        }
        assertTrue(dry > 500 && wet > 1000, dry + " dry, " + wet + " wet");
    }

    @Test
    @DisplayName("Far inland cliffs, beaches, distances and headlands are worked out without reading the land once")
    void nothingReadInland() {
        AtomicInteger reads = new AtomicInteger();
        Coastline line = line(reads);
        Shore.Land counted = (x, z) -> {
            reads.incrementAndGet();
            return land(x, z);
        };
        CoastCliffs cliffs = new CoastCliffs(7L).near(line);
        CoastCliffs.Raw raw = counted::at;
        Shore shore = new Shore(counted, cliffs::patch).near(line);
        Beaches beaches = new Beaches(7L, counted, shore, (x, z) -> 0.0).near(line);
        SandBars bars = new SandBars(7L, counted, shore, (x, z) -> false).near(line);
        Headlands heads = new Headlands(7L, cliffs, new Headlands.Ground() {
            @Override
            public Headlands.Sample at(double x, double z) {
                reads.incrementAndGet();
                return new Headlands.Sample(land(x, z), measure(x, z));
            }

            @Override
            public float temperature(double x, double z) {
                return 0.4F;
            }
        }, 62).near(line);
        java.util.Random r = new java.util.Random(4);
        for (int n = 0; n < 200; n++) {
            double x = r.nextDouble() * 1000 - 500, z = r.nextDouble() * 1000 - 500;
            assertEquals(5.0F, cliffs.apply(5.0F, raw, x, z));
            assertEquals(Shore.FAR, shore.distance(x, z), 0.01F);
            assertEquals(4.0F, beaches.apply(4.0F, 4.0F, x, z));
            assertEquals(0, bars.around(x, z).length);
            assertEquals(5.0F, heads.shape(5.0F, x, z, new addterrain.arches.Headland[1]));
        }
        assertEquals(0, reads.get());
    }

    @Test
    @DisplayName("Along a real world's coast the land is the same with the quick look as without it")
    void sameLand() {
        BigPassTest.world();
        addterrain.feature.ServerExtras.set(new TerrainExtras(java.util.Map.of(Feature.SEA_ARCHES, true)));
        GeneratorContext quick = null, slow = null;
        try {
            quick = BigPassTest.withBigPass(BigPassTest.defaults, 42L);
            java.util.List<float[]> at = new java.util.ArrayList<>();
            java.util.List<Float> was = new java.util.ArrayList<>();
            java.util.Random r = new java.util.Random(9);
            for (int spot = 0; spot < 400 && at.size() < 24 * 60; spot++) {
                double x = r.nextDouble() * 24000 - 12000, z = r.nextDouble() * 24000 - 12000;
                Shore shore = BigPass.of(quick).shore();
                if (Math.abs(shore.distance(x, z)) > 250) {
                    continue;
                }
                for (int k = 0; k < 60; k++) {
                    float px = (float) (x + r.nextDouble() * 300 - 150), pz = (float) (z + r.nextDouble() * 300 - 150);
                    Cell c = new Cell();
                    quick.heightmap.applyTerrain(c, px, pz);
                    at.add(new float[] {px, pz});
                    was.add(c.height);
                }
            }
            assertTrue(at.size() > 600, "coasts found: " + at.size() / 60);
            Coastline.OFF = true;
            slow = BigPassTest.withBigPass(BigPassTest.defaults, 42L);
            for (int k = 0; k < at.size(); k++) {
                Cell c = new Cell();
                slow.heightmap.applyTerrain(c, at.get(k)[0], at.get(k)[1]);
                assertEquals(c.height, was.get(k), 0.0F, "at " + at.get(k)[0] + " " + at.get(k)[1]);
            }
        } finally {
            Coastline.OFF = false;
            addterrain.feature.ServerExtras.clear();
            if (quick != null) {
                quick.close();
            }
            if (slow != null) {
                slow.close();
            }
        }
    }

    @Test
    @DisplayName("While the land is only surveyed its coasts are left out, on that thread alone, and after it they are back")
    void surveyed() {
        BigPassTest.world();
        addterrain.feature.ServerExtras.set(new TerrainExtras(java.util.Map.of(Feature.SEA_ARCHES, true)));
        try (GeneratorContext ctx = BigPassTest.withBigPass(BigPassTest.defaults, 42L)) {
            BigPass big = BigPass.of(ctx);
            assertTrue(big.cliffCoasts() != null);
            boolean[] other = new boolean[1];
            Object in = BigPass.withoutCoasts(() -> {
                Thread t = new Thread(() -> other[0] = big.cliffCoasts() != null);
                t.start();
                try {
                    t.join();
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return big.cliffCoasts();
            });
            assertEquals(null, in);
            assertTrue(other[0]);
            assertTrue(big.cliffCoasts() != null);
        } finally {
            addterrain.feature.ServerExtras.clear();
        }
    }

    @Test
    @DisplayName("Rivers are fitted to the land as it stands: the same as the finished land but for what we made in the sea")
    void forRivers() {
        BigPassTest.world();
        addterrain.feature.ServerExtras.set(new TerrainExtras(java.util.Map.of(Feature.SEA_ARCHES, true)));
        try (GeneratorContext ctx = BigPassTest.withBigPass(BigPassTest.defaults, 42L)) {
            BigPass big = BigPass.of(ctx);
            int land = 0, other = 0, lower = 0, sea = 0, risen = 0, coast = 0;
            for (int k = 0; k < 40000 && land < 1500; k++) {
                int x = (k % 200 - 100) * 128, z = (k / 200 - 100) * 128;
                if (Math.abs(big.shore().distance(x, z)) > 90.0F) {
                    continue;
                }
                for (int q = 0; q < 16; q++) {
                    float px = x + q % 4 * 21, pz = z + q / 4 * 21;
                    etcodehome.freeterraforged.world.worldgen.cell.Cell a = new etcodehome.freeterraforged.world.worldgen.cell.Cell(), b = new etcodehome.freeterraforged.world.worldgen.cell.Cell(),
                        c = new etcodehome.freeterraforged.world.worldgen.cell.Cell();
                    ctx.heightmap.applyTerrain(a, px, pz);
                    BigPass.forRivers(() -> {
                        ctx.heightmap.applyTerrain(b, px, pz);
                        return 0;
                    });
                    BigPass.withoutCoasts(() -> {
                        ctx.heightmap.applyTerrain(c, px, pz);
                        return 0;
                    });
                    float unit = ctx.levels.unit, water = ctx.levels.water;
                    if (c.height > water + 0.5F * unit) {
                        land++;
                        // (what the sea cut away lies under water in both: how deep its floor is there, SeaFloor, is nothing to a river)
                        other += Math.abs(a.height - b.height) > 0.01F * unit && Math.max(a.height, b.height) > water ? 1 : 0;
                        // (lower than it was told: there a river's water would stand over the land)
                        lower += b.height > a.height + 1.0F * unit && b.height > water + 2.0F * unit ? 1 : 0;
                        coast += Math.abs(a.height - c.height) > 0.5F * unit ? 1 : 0;
                    } else {
                        sea++;
                        risen += b.height > water + 0.5F * unit ? 1 : 0;
                    }
                }
            }
            System.out.printf("FORRIVERS land %d, %d of it of our coasts, %d other for rivers, %d lower; sea %d, %d risen%n", land, coast, other, lower, sea, risen);
            assertTrue(land >= 1000 && coast > 50, "land " + land + ", coast " + coast);
            assertTrue(other * 20 <= land, other + " of " + land + " other");
            assertTrue(lower * 200 <= land, lower + " of " + land + " lower");
            assertEquals(0, risen);
        } finally {
            addterrain.feature.ServerExtras.clear();
        }
    }
}
