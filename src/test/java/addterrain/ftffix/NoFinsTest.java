package addterrain.ftffix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** FreeTerraForged's waterfalls leave blades of the upper land between a fall's pool and the valley below it: they go. */
class NoFinsTest {
    static final int N = 40;
    static final float NONE = Float.NaN;

    /** Land at 6 everywhere, a pool (water at 0, bed -5) in rows 10-19, and the given rows set to a height. */
    static float[][] land() {
        float[] h = new float[N * N], w = new float[N * N];
        java.util.Arrays.fill(h, 6.0F);
        java.util.Arrays.fill(w, NONE);
        for (int z = 10; z < 20; z++) {
            for (int x = 0; x < N; x++) {
                h[z * N + x] = -5.0F;
                w[z * N + x] = 0.0F;
            }
        }
        return new float[][] {h, w};
    }

    static void rows(float[] h, int z0, int z1, int x0, int x1, float v) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                h[z * N + x] = v;
            }
        }
    }

    @Test
    @DisplayName("A blade two blocks thick, 30 over the pool and the valley beside it, is lowered to just over the higher side")
    void bladeLowered() {
        float[][] l = land();
        rows(l[0], 20, 21, 5, 30, 30.0F);
        int changed = NoFins.apply(l[0], l[1], N);
        assertTrue(changed > 0);
        for (int x = 5; x <= 30; x++) {
            assertTrue(l[0][20 * N + x] <= 7.01F && l[0][21 * N + x] <= 7.01F, "lowered at " + x + ": " + l[0][20 * N + x]);
            assertTrue(l[0][20 * N + x] >= 1.0F, "never down to the water");
        }
    }

    @Test
    @DisplayName("A post of the bed standing up to just under the water's top is lowered into the bed")
    void postInWaterLowered() {
        float[][] l = land();
        rows(l[0], 14, 14, 20, 20, -0.5F);
        NoFins.apply(l[0], l[1], N);
        assertTrue(l[0][14 * N + 20] <= -3.99F, "post lowered: " + l[0][14 * N + 20]);
    }

    @Test
    @DisplayName("Wide high ground by the water, a blade far from water and a plain slope stay as they are")
    void othersKept() {
        float[][] l = land();
        rows(l[0], 20, 27, 5, 30, 30.0F);
        float[] before = l[0].clone();
        assertEquals(0, NoFins.apply(l[0], l[1], N), "a ridge 8 wide is land, not a blade");
        assertEquals(java.util.Arrays.toString(before), java.util.Arrays.toString(l[0]));

        float[][] far = land();
        rows(far[0], 32, 33, 5, 30, 30.0F);
        assertEquals(0, NoFins.apply(far[0], far[1], N), "far from any water");

        float[][] slope = land();
        for (int z = 20; z < N; z++) {
            rows(slope[0], z, z, 0, N - 1, 6.0F + 3.0F * (z - 20));
        }
        assertEquals(0, NoFins.apply(slope[0], slope[1], N), "a slope rising from the water");
    }
}
