package addterrain.ftffix;

/**
 * The land beside a glacier's river with falls. FreeTerraForged cuts it back by the height of the nearest water (Glaciers.notch), which at a
 * fall is the upper river's on one side of a line and the pool's on the other: a dead straight wall as tall as the fall ran along that line,
 * up to 48 blocks out into the land (World 68, 96453 -4155 to 96490 -4140).
 */
public final class FallSides {
    /** How far from the water (blocks) the fall's own cliff stands, and how much more evenly the land goes by all of the river with every block further out. */
    private static final float CLIFF = 4.0F, EVEN = 0.3F;

    private FallSides() {
    }

    /**
     * The water the land at a place goes by (blocks): the nearest beside the river itself, further out more and more that of all the river
     * round it, each piece by how much further off it lies than the nearest. Heights of the river times unit are given in waterY.
     */
    public static float water(float[] xs, float[] zs, float[] waterY, float[] bed, int from, int to, float x, float z, float nearest, float unit) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE, least = Float.MAX_VALUE, half = 0.0F;
        int first = Math.max(1, from), last = Math.min(to, xs.length - 1);
        for (int k = first; k <= last; k++) {
            low = Math.min(low, Math.min(waterY[k - 1], waterY[k]));
            high = Math.max(high, Math.max(waterY[k - 1], waterY[k]));
            float t = along(xs, zs, k, x, z), d = off(xs, zs, k, t, x, z);
            if (d < least) {
                least = d;
                half = bed[k - 1] + t * (bed[k] - bed[k - 1]);
            }
        }
        float scale = EVEN * ((float) Math.sqrt(least) - half - CLIFF);
        if (scale <= 0.05F || high - low < unit) {
            return nearest;
        }
        float near = (float) Math.sqrt(least), far = near + 8.0F * scale, all = 0.0F, sum = 0.0F;
        for (int k = first; k <= last; k++) {
            float t = along(xs, zs, k, x, z), d = off(xs, zs, k, t, x, z);
            if (d >= far * far) {
                continue;
            }
            // (by its length: a fall is one short piece among long ones)
            float much = (float) (Math.exp((near - Math.sqrt(d)) / scale) * Math.hypot(xs[k] - xs[k - 1], zs[k] - zs[k - 1]));
            all += much;
            sum += much * (waterY[k - 1] + t * (waterY[k] - waterY[k - 1]));
        }
        return all > 0.0F ? sum / all / unit : nearest;
    }

    private static float along(float[] xs, float[] zs, int k, float x, float z) {
        float dx = xs[k] - xs[k - 1], dz = zs[k] - zs[k - 1];
        return Math.clamp(((x - xs[k - 1]) * dx + (z - zs[k - 1]) * dz) / (dx * dx + dz * dz + 1.0E-6F), 0.0F, 1.0F);
    }

    private static float off(float[] xs, float[] zs, int k, float t, float x, float z) {
        float ex = x - xs[k - 1] - t * (xs[k] - xs[k - 1]), ez = z - zs[k - 1] - t * (zs[k] - zs[k - 1]);
        return ex * ex + ez * ez;
    }
}
