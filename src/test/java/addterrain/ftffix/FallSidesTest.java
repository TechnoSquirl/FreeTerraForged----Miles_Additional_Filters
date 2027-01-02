package addterrain.ftffix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** FreeTerraForged cuts the land by a glacier's river back by the nearest water alone: a dead straight wall ran from every fall out into the land. */
class FallSidesTest {
    private static final int N = 61, FALL = 30;
    private static final float HIGH = 78.0F, LOW = 62.0F, BED = 5.0F;

    /** A river along z, a point every 4 blocks, 16 blocks lower from the fall on (at z 120 to 121). */
    private static float[][] river(float low) {
        float[] xs = new float[N], zs = new float[N], water = new float[N], bed = new float[N];
        for (int i = 0; i < N; i++) {
            zs[i] = i < FALL ? 4.0F * i + 4.0F : 4.0F * i + 1.0F;
            water[i] = i < FALL ? HIGH : low;
            bed[i] = BED;
        }
        return new float[][]{xs, zs, water, bed};
    }

    /** What the notch does with the water it goes by: the highest the land may stand there. */
    private static float most(float[][] r, float x, float z) {
        float d = 1.0E9F, near = 0.0F;
        for (int i = 1; i < N; i++) {
            float t = Math.clamp((z - r[1][i - 1]) / (r[1][i] - r[1][i - 1]), 0.0F, 1.0F), off = (float) Math.hypot(x, z - r[1][i - 1] - t * (r[1][i] - r[1][i - 1]));
            if (off < d) {
                d = off;
                near = r[2][i - 1] + t * (r[2][i] - r[2][i - 1]);
            }
        }
        d -= BED;
        return FallSides.water(r[0], r[1], r[2], r[3], 1, N - 1, x, z, near, 1.0F) + 2.2F + 0.9F * d + 0.012F * d * d;
    }

    @Test
    @DisplayName("no wall runs from the fall out into the land")
    void noWall() {
        float[][] r = river(LOW);
        for (int x = (int) BED + 12; x < BED + 48; x++) {
            for (int z = 60; z < 180; z++) {
                float step = Math.abs(most(r, x, z + 1) - most(r, x, z));
                assertTrue(step < 2.6F, step + " at " + x + " " + z);
            }
        }
    }

    @Test
    @DisplayName("the water over the fall is held in all the way to its edge")
    void held() {
        float[][] r = river(LOW);
        for (int z = 20; z <= 119; z++) {
            for (float x = BED; x < BED + 20.0F; x++) {
                assertTrue(most(r, x, z) >= HIGH + 0.5F, most(r, x, z) + " at " + x + " " + z);
            }
        }
    }

    @Test
    @DisplayName("right beside the fall the cliff stays, and so does the land where no fall is near")
    void cliffStays() {
        float[][] r = river(LOW);
        assertTrue(most(r, BED + 2.0F, 118.0F) - most(r, BED + 2.0F, 124.0F) > 12.0F);
        assertEquals(LOW, FallSides.water(r[0], r[1], r[2], r[3], 1, N - 1, BED + 20.0F, 230.0F, LOW, 1.0F), 0.05F);
        float[][] even = river(HIGH);
        assertEquals(HIGH, FallSides.water(even[0], even[1], even[2], even[3], 1, N - 1, 30.0F, 120.0F, HIGH, 1.0F), 1.0E-3F);
    }
}
