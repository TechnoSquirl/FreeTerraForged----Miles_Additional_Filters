package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Small flooded caves one can swim into (they were first laid by noise alone: 28000 hollow blocks round world 68's islands, none open to the sea). */
class SeaHollowsTest {
    /** Islands 44 blocks across every 160 blocks in a sea five blocks deep, their sides steep. */
    private static double isles(double x, double z) {
        // (none at the edge of what is swum through)
        double dx = x - 80.0 - 160.0 * Math.rint((x - 80.0) / 160.0), dz = z - 80.0 - 160.0 * Math.rint((z - 80.0) / 160.0), d = Math.hypot(dx, dz);
        return d < 22.0 ? 14.0 : Math.max(-5.0, 14.0 - 6.0 * (d - 22.0));
    }

    private static final int N = 480, LOW = -40;

    /** {hollow blocks, those the sea reaches, caves, blocks dug up to the open floor or the air}. */
    private static int[] swim(SeaHollows hollows, SeaHollows.Land land) {
        int[] top = new int[N * N];
        boolean[][] dug = new boolean[N * N][];
        int all = 0;
        for (int z = 0; z < N; z++) {
            for (int x = 0; x < N; x++) {
                int t = top[z * N + x] = (int) Math.floor(land.height(x, z));
                boolean[] d = dug[z * N + x] = new boolean[-LOW + 20];
                for (SeaHollows.Hollow h : hollows.near(x, z, x, z)) {
                    for (int y = LOW; y <= t; y++) {
                        d[y - LOW] |= h.digs(x, y, z, t);
                    }
                }
                for (int y = LOW; y <= t; y++) {
                    all += d[y - LOW] ? 1 : 0;
                    assertTrue(!d[y - LOW] || y <= -2, "dug up to the air at " + x + " " + y + " " + z);
                }
            }
        }
        // from the open sea in
        ArrayDeque<int[]> q = new ArrayDeque<>();
        boolean[][] in = new boolean[N * N][-LOW + 20];
        for (int z = 1; z < N - 1; z++) {
            for (int x = 1; x < N - 1; x++) {
                for (int y = top[z * N + x] + 1; y <= 0; y++) {
                    q.add(new int[]{x, y, z});
                }
            }
        }
        int reached = 0;
        while (!q.isEmpty()) {
            int[] p = q.poll();
            for (int k = 0; k < 6; k++) {
                int x = p[0] + (k == 0 ? 1 : k == 1 ? -1 : 0), y = p[1] + (k == 2 ? 1 : k == 3 ? -1 : 0), z = p[2] + (k == 4 ? 1 : k == 5 ? -1 : 0);
                if (x < 0 || z < 0 || x >= N || z >= N || y < LOW || y > 0 || in[z * N + x][y - LOW] || !dug[z * N + x][y - LOW]) {
                    continue;
                }
                in[z * N + x][y - LOW] = true;
                reached++;
                q.add(new int[]{x, y, z});
            }
        }
        return new int[]{all, reached, hollows.near(0, 0, N, N).length};
    }

    @Test
    @DisplayName("the sea reaches into all of them, and there are some at the feet of islands")
    void openToTheSea() {
        int[] n = swim(new SeaHollows(4L, 1.0, SeaHollowsTest::isles, (x, z) -> 0.0), SeaHollowsTest::isles);
        assertTrue(n[2] >= 3 && n[2] <= 20, n[2] + " caves");
        assertTrue(n[0] > 100 * n[2] && n[0] < 1500 * n[2], n[0] + " blocks in " + n[2]);
        assertTrue(n[1] > 0.97 * n[0], n[1] + " of " + n[0] + " reached");
    }

    @Test
    @DisplayName("a rocky level floor has holes down into caves, a sandy one none")
    void holesInTheFloor() {
        SeaHollows.Land level = (x, z) -> -8.0 + 0.5 * Math.sin(x / 20.0);
        int[] rock = swim(new SeaHollows(4L, 1.0, level, (x, z) -> 1.0), level), sand = swim(new SeaHollows(4L, 1.0, level, (x, z) -> 0.0), level);
        assertTrue(rock[2] >= 3 && rock[1] > 0.97 * rock[0], rock[2] + " caves, " + rock[1] + " of " + rock[0] + " reached");
        assertEquals(0, sand[2]);
    }

    @Test
    @DisplayName("on the shallow platform under cliffs too, where the islands off them stand (world 68, 97120 -2737)")
    void shallow() {
        SeaHollows.Land low = (x, z) -> Math.max(-2.7, isles(x, z));
        int[] n = swim(new SeaHollows(4L, 1.0, low, (x, z) -> 0.0), low);
        assertTrue(n[2] >= 3 && n[1] > 0.97 * n[0], n[2] + " caves, " + n[1] + " of " + n[0] + " reached");
    }

    @Test
    @DisplayName("none with the slider at 0, more with more")
    void slider() {
        assertEquals(0, new SeaHollows(4L, 0.0, SeaHollowsTest::isles, (x, z) -> 1.0).near(0, 0, N, N).length);
        int one = new SeaHollows(4L, 0.6, SeaHollowsTest::isles, (x, z) -> 1.0).near(0, 0, N, N).length, three = new SeaHollows(4L, 3.0, SeaHollowsTest::isles, (x, z) -> 1.0).near(0, 0, N, N).length;
        assertTrue(three > one, one + " " + three);
    }
}
