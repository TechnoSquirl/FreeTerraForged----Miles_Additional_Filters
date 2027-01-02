package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rivers run out to the sea through what we have laid before their mouths (world 68, 96493 -4205: a sand bar closed one). */
class RiverMouthsTest {
    /** A river comes from the west to the shore at x 0; the sea gets deep past 110; what: what lies before it. */
    private static RiverMouths.Land land(java.util.function.DoubleBinaryOperator what) {
        return (x, z) -> Math.max(x < 0 ? 4.0 : -0.11 * x, what.applyAsDouble(x, z));
    }

    /** Whether water goes from the river's end out to the deep, over ground at least a block and a half under it. */
    private static boolean open(RiverMouths.Land land, RiverMouths.Mouth m) {
        int r = 260;
        boolean[] seen = new boolean[(2 * r + 1) * (2 * r + 1)];
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        q.add(new int[]{1, 0});
        while (!q.isEmpty()) {
            int[] p = q.poll();
            int i = (p[1] + r) * (2 * r + 1) + p[0] + r;
            if (Math.abs(p[0]) >= r || Math.abs(p[1]) >= r || seen[i]) {
                continue;
            }
            seen[i] = true;
            double h = Math.min(land.height(p[0], p[1]), m == null ? 99.0 : m.most(p[0], p[1]));
            if (h > -1.5 && p[0] > 3) {
                continue;
            }
            if (p[0] > 130) {
                return true;
            }
            q.add(new int[]{p[0] + 1, p[1]});
            q.add(new int[]{p[0], p[1] + 1});
            q.add(new int[]{p[0], p[1] - 1});
        }
        return false;
    }

    private static RiverMouths.Mouth mouth(RiverMouths.Land land) {
        return RiverMouths.trace(land, 7L, 0.0, 0.0, 1.0, 0.0, 3.0);
    }

    @Test
    @DisplayName("a bar right across the mouth is cut through by a channel of the river's kind")
    void throughTheBar() {
        RiverMouths.Land bar = land((x, z) -> x > 15 && x < 70 ? 2.5 : -99.0);
        assertTrue(!open(bar, null), "closed before");
        RiverMouths.Mouth m = mouth(bar);
        assertTrue(open(bar, m), "open after");
        double deepest = 0.0;
        int wide = 0;
        for (int z = -60; z <= 60; z++) {
            deepest = Math.min(deepest, m.most(40, z));
            wide += m.most(40, z) < 0.0 ? 1 : 0;
        }
        assertTrue(deepest < -1.5 && deepest > -5.0, "deep " + deepest);
        assertTrue(wide >= 5 && wide <= 18, "wide " + wide);
    }

    @Test
    @DisplayName("its banks slope down to it, no walls in the sand")
    void banks() {
        RiverMouths.Mouth m = mouth(land((x, z) -> x > 15 && x < 70 ? 2.5 : -99.0));
        for (int x = 20; x < 65; x++) {
            for (int z = -50; z < 50; z++) {
                double a = Math.min(2.5, m.most(x, z)), b = Math.min(2.5, m.most(x, z + 1));
                assertTrue(Math.abs(a - b) < 1.7, x + " " + z + ": " + a + " " + b);
            }
        }
    }

    @Test
    @DisplayName("it goes round a headland, not through it")
    void roundRock() {
        RiverMouths.Land rock = land((x, z) -> x > 20 && x < 80 && Math.abs(z) < 30 ? 25.0 : x > 15 && x < 70 ? 2.0 : -99.0);
        RiverMouths.Mouth m = mouth(rock);
        assertTrue(open(rock, m));
        for (int z = -18; z <= 18; z++) {
            assertEquals(25.0, Math.min(25.0, m.most(50, z)), 1.0E-6, "the rock's middle stays at " + z);
        }
    }

    @Test
    @DisplayName("an open mouth is left alone")
    void openAlready() {
        assertNull(mouth(land((x, z) -> -99.0)));
    }
}
