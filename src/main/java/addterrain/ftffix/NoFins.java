package addterrain.ftffix;

import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;

/**
 * No blades of land by the water. FreeTerraForged's waterfalls (1.0.0090) carve a fall's pool into the upper land and the valley below
 * it lower down, and leave the upper land between the two standing: a blade two or three blocks thick, 25 to 35 blocks over the ground
 * on both sides (test server, seed -4478183885875706124, preset download, 9380 5432). Near water, ground at most THICK blocks across
 * that stands RISE or more over the ground on both sides of it is lowered to a block over the higher side; never into the water.
 */
public final class NoFins {
    /** The thickest blade (blocks), how much higher than both sides it must stand (blocks), and how near the water (blocks). */
    static final int THICK = 4, NEAR = 6;
    static final float RISE = 3.0F;
    // (along x and z only: across a corner of wide high ground a diagonal looks like a blade; a slanting blade is still one along x or z)
    private static final int[][] WAYS = {{1, 0}, {0, 1}};

    private NoFins() {
    }

    /**
     * Over a square n by n: ground heights (blocks) and the water's top where a cell is water (NaN where not). Lowers the blades in place;
     * returns how many cells it lowered.
     */
    public static int apply(float[] ground, float[] water, int n) {
        float[] level = new float[n * n];
        boolean[] near = new boolean[n * n];
        for (int i = 0; i < level.length; i++) {
            level[i] = Float.isNaN(water[i]) ? ground[i] : Math.max(ground[i], water[i]);
        }
        // near the water: within NEAR (a box, cheap)
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                if (Float.isNaN(water[z * n + x])) {
                    continue;
                }
                for (int dz = Math.max(0, z - NEAR); dz <= Math.min(n - 1, z + NEAR); dz++) {
                    for (int dx = Math.max(0, x - NEAR); dx <= Math.min(n - 1, x + NEAR); dx++) {
                        near[dz * n + dx] = true;
                    }
                }
            }
        }
        float[] target = new float[n * n];
        java.util.Arrays.fill(target, Float.POSITIVE_INFINITY);
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                int i = z * n + x;
                if (!near[i]) {
                    continue;
                }
                if (!Float.isNaN(water[i])) {
                    // under the water: a post of the bed standing up near its top, over the bed on both sides of it
                    for (int[] d : WAYS) {
                        int ax = x - d[0], az = z - d[1], bx = x + d[0], bz = z + d[1];
                        if (ax < 0 || az < 0 || bx >= n || bz >= n) {
                            continue;
                        }
                        int a = az * n + ax, b = bz * n + bx;
                        if (!Float.isNaN(water[a]) && !Float.isNaN(water[b]) && ground[i] - ground[a] >= RISE && ground[i] - ground[b] >= RISE) {
                            target[i] = Math.min(target[i], Math.max(ground[a], ground[b]) + 1.0F);
                        }
                    }
                    continue;
                }
                for (int[] d : WAYS) {
                    for (int w = 1; w <= THICK; w++) {
                        int ax = x - d[0], az = z - d[1], bx = x + w * d[0], bz = z + w * d[1];
                        if (ax < 0 || az < 0 || ax >= n || az >= n || bx < 0 || bz < 0 || bx >= n || bz >= n) {
                            break;
                        }
                        float low = Float.POSITIVE_INFINITY;
                        boolean dry = true;
                        for (int k = 0; k < w; k++) {
                            int c = (z + k * d[1]) * n + x + k * d[0];
                            low = Math.min(low, level[c]);
                            dry &= Float.isNaN(water[c]);
                        }
                        float a = level[az * n + ax], b = level[bz * n + bx];
                        if (dry && low - a >= RISE && low - b >= RISE) {
                            float to = Math.max(a, b) + 1.0F;
                            for (int k = 0; k < w; k++) {
                                int c = (z + k * d[1]) * n + x + k * d[0];
                                target[c] = Math.min(target[c], to);
                            }
                            break;
                        }
                    }
                }
            }
        }
        int changed = 0;
        for (int i = 0; i < ground.length; i++) {
            if (target[i] < ground[i]) {
                ground[i] = target[i];
                changed++;
            }
        }
        return changed;
    }

    /** The same over one of FreeTerraForged's filter grids (heights in its units), after its waterfalls and glaciers are laid. */
    public static int apply(FilterGrid grid, Levels levels) {
        int n = grid.getTotalSize();
        if (grid.getCellSpacing() != 1.0F || n < 16) {
            return 0;
        }
        Cell[] cells = grid.getBacking();
        float[] ground = new float[n * n], water = new float[n * n];
        boolean any = false;
        for (int i = 0; i < cells.length; i++) {
            Cell c = cells[i];
            ground[i] = c.height / levels.unit;
            boolean wet = (c.terrain.isRiver() || c.terrain.isLake()) && c.riverWaterLevel > 0.0F && c.riverWaterLevel >= c.height;
            water[i] = wet ? c.riverWaterLevel / levels.unit : Float.NaN;
            any |= wet;
        }
        if (!any) {
            return 0;
        }
        float[] was = ground.clone();
        int changed = apply(ground, water, n);
        if (changed > 0) {
            for (int i = 0; i < cells.length; i++) {
                if (ground[i] < was[i]) {
                    cells[i].height = ground[i] * levels.unit;
                }
            }
        }
        return changed;
    }
}
