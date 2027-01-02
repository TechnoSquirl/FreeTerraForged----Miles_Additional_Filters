package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The sea's floor varies from stretch to stretch (the user, world 68: "varying depth ... random deeper ledges ... pure sand also is good"). */
class SeaFloorTest {
    /** A floor that slopes off evenly from a straight shore at x 0. */
    private static double slope(double x) {
        return -0.4 - 0.16 * x;
    }

    private static final SeaFloor COOL = new SeaFloor(5L, 1.0, (x, z) -> -0.3), WARM = new SeaFloor(5L, 1.0, (x, z) -> 0.8);

    @Test
    @DisplayName("some stretches stay as they were, plain sand; others break off in ledges; none walls")
    void stretches() {
        int plain = 0, all = 0, broken = 0;
        for (int z = 0; z < 24000; z += 200) {
            double most = 0.0, steepest = 0.0;
            for (int x = 20; x < 140; x++) {
                double a = COOL.apply(slope(x), -x, x, z), b = COOL.apply(slope(x + 1), -x - 1, x + 1, z);
                most = Math.max(most, Math.abs(a - slope(x)));
                steepest = Math.max(steepest, Math.abs(a - b));
                assertTrue(Math.abs(a - b) < 2.0, "a wall at " + x + " " + z + ": " + a + " " + b);
            }
            all++;
            plain += most < 0.6 ? 1 : 0;
            broken += most > 3.5 ? 1 : 0;
        }
        assertTrue(plain > 0.15 * all && plain < 0.7 * all, plain + " plain of " + all);
        assertTrue(broken > 0.25 * all, broken + " with ledges of " + all);
    }

    @Test
    @DisplayName("the shore and the shallows stay, and nothing comes near the surface")
    void shoreStays() {
        for (SeaFloor f : new SeaFloor[]{COOL, WARM}) {
            for (int z = 0; z < 6000; z += 37) {
                for (int x = 0; x < 160; x += 3) {
                    double was = slope(x), is = f.apply(was, -x, x, z);
                    assertTrue(was < -2.5 || is == was, "moved at the shore");
                    assertTrue(is <= Math.max(was, -1.4), "near the surface: " + was + " to " + is);
                }
                assertEquals(3.0, f.apply(3.0, 20, 5, z));
            }
        }
    }

    @Test
    @DisplayName("warm sandy coasts have lagoons behind reefs, cool ones don't")
    void reefs() {
        int warm = 0, cool = 0;
        for (int z = 0; z < 20000; z += 50) {
            warm += reef(WARM, z) ? 1 : 0;
            cool += reef(COOL, z) ? 1 : 0;
        }
        assertTrue(warm > 30, "warm " + warm);
        assertEquals(0, cool);
    }

    /** Whether the floor comes up again by three blocks or more out to sea, to lie under less than five. */
    private static boolean reef(SeaFloor f, int z) {
        double low = 0.0;
        for (int x = 10; x < 160; x++) {
            double h = f.apply(slope(x), -x, x, z);
            if (h > low + 2.5 && h > -5.0) {
                return true;
            }
            low = Math.min(low, h);
        }
        return false;
    }

    @Test
    @DisplayName("round an island off the coast the floor falls away as a slope, no wall (world 69, 94959 59 840: twelve blocks sheer)")
    void slopesRoundIslands() {
        SeaFloor rocky = new SeaFloor(5L, 1.6, (x, z) -> 0.0, (x, z) -> 1.0);
        int steep = 0, n = 0;
        double most = 0.0;
        for (int z = 0; z < 9000; z += 90) {
            double before = Double.NaN;
            for (int x = 30; x < 150; x++) {
                // an island's side: from its shore at 60 down to the floor at 84
                double was = Math.max(-9.5, -0.4 - 0.4 * Math.max(0.0, Math.abs(x - 70) - 10.0)), is = rocky.apply(was, -x, x, z);
                if (!Double.isNaN(before)) {
                    n++;
                    steep += Math.abs(is - before) > 2.5 ? 1 : 0;
                    most = Math.max(most, Math.abs(is - before));
                }
                before = is;
            }
        }
        System.out.printf("SEAFLOOR round islands: %d of %d steps over 2.5, the greatest %.1f%n", steep, n, most);
        assertTrue(steep == 0, steep + " walls, the greatest " + most);
    }

    @Test
    @DisplayName("before mountains the sea gets deep soon, before low land it stays shallow far out (the user, world 69: \"more mountains = less flat and vice versa\")")
    void deepByMountains() {
        double high = 0.0, low = 0.0, most = 0.0;
        int n = 0;
        for (int z = 0; z < 20000; z += 100) {
            n++;
            high += COOL.deeper(-35.0, 1.0, 0.0, 35, z);
            low += COOL.deeper(-35.0, 0.0, 0.0, 35, z);
            assertEquals(0.0, COOL.deeper(-2.0, 1.0, 0.0, 2, z), 0.05, "at the shore itself");
            assertEquals(0.0, COOL.deeper(12.0, 1.0, 0.0, -12, z), 0.0, "on land");
            assertTrue(COOL.deeper(-20.0, 1.0, 1.0, 20, z) < 0.5 * COOL.deeper(-20.0, 1.0, 0.0, 20, z) + 0.3, "a beach goes on gently");
            for (int x = 0; x < 260; x++) {
                most = Math.max(most, Math.abs(COOL.deeper(-x, 1.0, 0.0, x, z) - COOL.deeper(-x - 1, 1.0, 0.0, x + 1, z)));
            }
        }
        System.out.printf("SEAFLOOR 35 out: %.1f deeper before mountains, %.1f before low land, %.2f a block at most%n", high / n, low / n, most);
        assertTrue(high / n > 6.0 && high / n < 14.0, "before mountains " + high / n);
        assertEquals(0.0, low / n, 0.01);
        assertTrue(most < 0.8, "so steep " + most);
    }

    @Test
    @DisplayName("quiet shallows by low shores are mostly sand, deep rocky floors are not (the user, world 69, 94824 82 817)")
    void sandInBays() {
        int bay = 0, rock = 0, deep = 0, under = 0, n = 0;
        for (int z = 0; z < 4000; z += 7) {
            for (int x = 0; x < 300; x += 7) {
                n++;
                bay += COOL.sand(x, z, 3, 0, 0.0) ? 1 : 0;
                rock += COOL.sand(x, z, 3, 3, 0.0) ? 1 : 0;
                under += COOL.sand(x, z, 4, 2, 1.0) ? 1 : 0;
                deep += COOL.sand(x, z, 20, 0, 1.0) ? 1 : 0;
            }
        }
        System.out.printf("SEAFLOOR sand: %d%% of a bay, %d%% where steep, %d%% deep under cliffs%n", 100 * bay / n, 100 * rock / n, 100 * deep / n);
        assertTrue(bay > 0.55 * n && bay < 0.92 * n, "a bay " + bay + " of " + n);
        assertTrue(under > 0.45 * n, "a bay under high land " + under + " of " + n);
        assertTrue(rock < 0.1 * n && deep < 0.35 * n, rock + " " + deep + " of " + n);
    }

    @Test
    @DisplayName("none of it where the slider is at 0")
    void off() {
        SeaFloor f = new SeaFloor(5L, 0.0, (x, z) -> 0.8);
        for (int x = 0; x < 160; x++) {
            assertEquals(slope(x), f.apply(slope(x), -x, x, 77));
        }
    }

    @Test
    @DisplayName("corals grow where it is warm, kelp where it is cool, neither up to the surface")
    void life() {
        int[] warm = new int[3], cool = new int[3], none = new int[3];
        for (int z = 0; z < 3000; z += 3) {
            for (int x = 0; x < 900; x += 3) {
                count(new SeaLife(9L, WARM, 1.0, 1.0), x, z, warm);
                count(new SeaLife(9L, COOL, 1.0, 1.0), x, z, cool);
                count(new SeaLife(9L, WARM, 0.0, 0.0), x, z, none);
            }
        }
        assertTrue(warm[0] > 2000 && warm[1] == 0, "warm: corals " + warm[0] + ", kelp " + warm[1]);
        assertTrue(cool[0] == 0 && cool[1] > 2000, "cool: corals " + cool[0] + ", kelp " + cool[1]);
        assertEquals(0, none[0] + none[1] + none[2]);
        assertTrue(warm[0] < 0.3 * 300000, "not everywhere: " + warm[0]);
    }

    private static void count(SeaLife life, int x, int z, int[] n) {
        int depth = 9, coral = life.coral(x, z, depth);
        assertTrue(coral <= depth - 2, "a coral " + coral + " high");
        int kelp = coral > 0 ? 0 : life.kelp(x, z, depth);
        assertTrue(kelp <= depth - 1);
        n[0] += coral > 0 ? 1 : 0;
        n[1] += kelp > 0 ? 1 : 0;
        n[2] += coral == 0 && kelp == 0 && life.grass(x, z, depth) ? 1 : 0;
    }

    @Test
    @DisplayName("the floor off a cliff coast is mostly rock, off a low one mostly not (the user, world 68: \"like erosion carries into the sub water\")")
    void rockUnderCliffs() {
        SeaFloor off = new SeaFloor(5L, 1.0, (x, z) -> 0.0, (x, z) -> 1.0);
        int cliff = 0, low = 0;
        for (int z = 0; z < 60000; z += 100) {
            cliff += off.rugged(40, z) > 0.5 ? 1 : 0;
            low += COOL.rugged(40, z) > 0.5 ? 1 : 0;
        }
        assertTrue(cliff > 0.65 * 600 && cliff < 0.97 * 600, "cliff " + cliff);
        assertTrue(low < 0.5 * 600 && low > 0.15 * 600, "low " + low);
    }

    @Test
    @DisplayName("a coral head is mostly of one kind")
    void headsOfOneKind() {
        SeaLife life = new SeaLife(9L, WARM, 1.0, 1.0);
        int same = 0, all = 0;
        for (int z = 0; z < 600; z++) {
            for (int x = 0; x < 600; x++) {
                if (life.coral(x, z, 9) > 0 && life.coral(x + 1, z, 9) > 0) {
                    all++;
                    same += life.kind(x, z) == life.kind(x + 1, z) ? 1 : 0;
                }
            }
        }
        assertTrue(all > 300 && same > 0.72 * all, same + " of " + all);
    }

    @Test
    @DisplayName("going down past sixty deep the floor has no step: its ledges run out (world 70, 100951 -2238)")
    void noStepInTheDeep() {
        SeaFloor rocky = new SeaFloor(5L, 1.6, (x, z) -> 0.0, (x, z) -> 1.0);
        int steep = 0, n = 0;
        double most = 0.0;
        for (int z = 0; z < 9000; z += 30) {
            double before = Double.NaN;
            for (int x = 60; x < 200; x++) {
                double is = rocky.apply(-30.0 - 0.35 * (x - 60), -x, x, z);
                if (!Double.isNaN(before)) {
                    n++;
                    steep += Math.abs(is - before) > 2.5 ? 1 : 0;
                    most = Math.max(most, Math.abs(is - before));
                }
                before = is;
            }
        }
        System.out.printf("SEAFLOOR down to the deep: %d of %d steps over 2.5, the greatest %.1f%n", steep, n, most);
        assertTrue(steep == 0, steep + " steps, the greatest " + most);
    }

    @Test
    @DisplayName("No reef is built up out of the deep: where the floor falls off before it, it runs out (nine hundred blocks of wall, a world of seed 77)")
    void noReefOutOfTheDeep() {
        SeaFloor sandy = new SeaFloor(5L, 1.6, (x, z) -> 1.0, (x, z) -> 0.0);
        int steep = 0, n = 0;
        double most = 0.0, up = 0.0;
        for (int z = 0; z < 9000; z += 30) {
            double before = Double.NaN;
            for (int x = 20; x < 200; x++) {
                double floor = -6.0 - 0.9 * Math.max(0.0, x - 40), is = sandy.apply(floor, -x, x, z);
                up = Math.max(up, sandy.reefs(x, z) > 0.5 && floor < -66.0 ? is - floor : 0.0);
                if (!Double.isNaN(before)) {
                    n++;
                    steep += Math.abs(is - before) > 3.0 ? 1 : 0;
                    most = Math.max(most, Math.abs(is - before));
                }
                before = is;
            }
        }
        System.out.printf("SEAFLOOR reefs before the deep: %d of %d steps over 3, the greatest %.1f, %.1f up out of the deep%n", steep, n, most, up);
        assertTrue(steep * 1000 < n && up < 2.0, steep + " steps, the greatest " + most + ", " + up + " up");
    }
}
