package addterrain.ftffix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** FreeTerraForged lays the land near waterfalls by the nearest of them alone: halfway between two it changed at once, along a dead straight line. */
class FallCliffsTest {
    /** World 68's two falls by 96446 -4154: where they are, and what the land goes by near each. */
    private static final float[][] FALLS = {{96439.5F, -4143.5F, 86.1F}, {96452.5F, -4165.5F, 77.3F}};

    private static float near(float far) {
        float t = Math.clamp((far - 26.0F) / 20.0F, 0.0F, 1.0F);
        return 1.0F - t * t * (3.0F - 2.0F * t);
    }

    private static float land(float x, float z, float y) {
        float[] far = new float[2], near = new float[2], value = new float[2];
        int n = 0;
        for (float[] f : FALLS) {
            float d = (float) Math.hypot(x - f[0], z - f[1]);
            if (d < 46.0F) {
                far[n] = d;
                near[n] = near(d);
                value[n] = y + (f[2] - y) * near(d);
                n++;
            }
        }
        return n == 0 ? y : FallCliffs.mix(far, near, value, n, y);
    }

    @Test
    @DisplayName("no line halfway between two falls, nor where one of them comes into reach")
    void noLine() {
        for (int x = 96455; x < 96510; x++) {
            for (int z = -4170; z < -4100; z++) {
                float step = Math.max(Math.abs(land(x + 1, z, 74.0F) - land(x, z, 74.0F)), Math.abs(land(x, z + 1, 74.0F) - land(x, z, 74.0F)));
                assertTrue(step < 1.6F, step + " at " + x + " " + z);
            }
        }
    }

    @Test
    @DisplayName("close by a fall it alone counts, and where only one is near nothing is changed")
    void nearestCounts() {
        assertEquals(86.1F, land(96439.5F + 5.0F, -4143.5F + 3.0F, 74.0F), 0.05F);
        assertEquals(77.3F, land(96452.5F + 5.0F, -4165.5F - 3.0F, 74.0F), 0.05F);
        assertEquals(81.5F, FallCliffs.mix(new float[]{30.0F}, new float[]{0.9F}, new float[]{81.5F}, 1, 70.0F), 1.0E-4F);
    }
}
