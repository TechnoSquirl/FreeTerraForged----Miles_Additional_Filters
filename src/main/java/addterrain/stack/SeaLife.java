package addterrain.stack;

import static addterrain.arches.ArchNoise.noise;
import static addterrain.arches.ArchNoise.smoothstep;
import static addterrain.arches.ArchNoise.unit;

/** What grows on the sea's floor: corals in heads and on reefs where it is warm, woods of kelp on cool rock, meadows of sea grass on the sand between. */
public final class SeaLife {
    /** The squares coral heads and boulders stand in (blocks). */
    private static final int CELL = 8;

    private final long seed;
    private final SeaFloor floor;
    private final double corals, plants;

    public SeaLife(long seed, SeaFloor floor, double corals, double plants) {
        this.seed = seed + 9100;
        this.floor = floor;
        this.corals = corals;
        this.plants = plants;
    }

    /** How high a coral stands at a place whose floor lies so deep (blocks; 0 none). */
    public int coral(int x, int z, int depth) {
        if (this.corals <= 0.0 || depth < 3 || depth > 26) {
            return 0;
        }
        double warm = smoothstep(0.3, 0.5, this.floor.warmth(x, z));
        if (warm <= 0.0) {
            return 0;
        }
        double rock = this.floor.rugged(x, z), reef = this.floor.reefs(x, z), garden = smoothstep(0.0, 0.3, noise(this.seed, x / 62.0, z / 62.0, 0.3));
        double chance = warm * this.corals * (0.03 + 0.42 * garden * rock + 0.3 * garden * reef) * smoothstep(26.0, 14.0, depth);
        return this.head(x, z, chance, Math.min(5, depth - 2), 0L);
    }

    /** The corals of a reef's crest, which stand close together: how high at a place (0 none), crest being how much of it that is. */
    public int reef(int x, int z, int depth, double crest) {
        if (this.corals <= 0.0 || depth < 2 || crest < 0.15) {
            return 0;
        }
        return this.head(x, z, Math.min(0.9, 1.3 * crest * Math.min(1.5, this.corals)), Math.min(3, depth - 1), 40L);
    }

    /** How high a boulder of the coast's rock stands on a rugged floor (0 none). */
    public int boulder(int x, int z, int depth) {
        double rock = depth < 4 ? 0.0 : this.floor.rugged(x, z);
        return rock < 0.3 ? 0 : this.head(x, z, 0.22 * rock * smoothstep(-0.1, 0.3, noise(this.seed + 1, x / 55.0, z / 55.0, 0.8)), Math.min(5, depth - 2), 80L);
    }

    /** A knoll of a few blocks in some of the squares: how high at a place. */
    private int head(int x, int z, double chance, int most, long salt) {
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL), high = 0;
        if (most < 1 || chance <= 0.0) {
            return 0;
        }
        for (int j = cz - 1; j <= cz + 1; j++) {
            for (int i = cx - 1; i <= cx + 1; i++) {
                if (unit(this.seed + salt + 2, i, j) >= chance) {
                    continue;
                }
                double mx = (i + unit(this.seed + salt + 3, i, j)) * CELL, mz = (j + unit(this.seed + salt + 4, i, j)) * CELL, r = 1.1 + 2.7 * unit(this.seed + salt + 5, i, j);
                double d = Math.hypot(x - mx, z - mz) / r + 0.35 * noise(this.seed + salt + 6, x / 2.7, z / 2.7, i * 3.1 + j);
                if (d < 1.0) {
                    high = Math.max(high, (int) Math.ceil(r * (0.75 + 0.5 * unit(this.seed + salt + 7, i, j)) * Math.sqrt(1.0 - d)));
                }
            }
        }
        return Math.min(most, high);
    }

    /** Which of five corals grows at a place: a head is of one kind, with a few others among it. */
    public int kind(int x, int z) {
        if (unit(this.seed + 14, x, z) < 0.1) {
            return (int) (5.0 * unit(this.seed + 15, x, z));
        }
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        long best = 0;
        double near = 1.0E9;
        for (int j = cz - 1; j <= cz + 1; j++) {
            for (int i = cx - 1; i <= cx + 1; i++) {
                double d = Math.hypot(x - (i + unit(this.seed + 3, i, j)) * CELL, z - (j + unit(this.seed + 4, i, j)) * CELL);
                if (d < near) {
                    near = d;
                    best = (long) (5.0 * unit(this.seed + 8, i, j));
                }
            }
        }
        return (int) best;
    }

    /** How high kelp stands at a place (blocks; 0 none). */
    public int kelp(int x, int z, int depth) {
        if (this.plants <= 0.0 || depth < 4 || depth > 34) {
            return 0;
        }
        double cool = smoothstep(0.25, 0.05, this.floor.warmth(x, z)) * smoothstep(-0.75, -0.55, this.floor.warmth(x, z));
        double wood = cool * this.plants * smoothstep(-0.05, 0.25, noise(this.seed + 9, x / 44.0, z / 44.0, 0.1)) * (0.08 + 0.3 * this.floor.rugged(x, z));
        return unit(this.seed + 10, x, z) < wood ? Math.max(2, (int) ((depth - 1) * (0.45 + 0.55 * unit(this.seed + 11, x, z)))) : 0;
    }

    /** Whether sea grass grows at a place. */
    public boolean grass(int x, int z, int depth) {
        if (this.plants <= 0.0 || depth < 2 || depth > 22 || this.floor.warmth(x, z) < -0.5) {
            return false;
        }
        return unit(this.seed + 12, x, z) < 0.42 * this.plants * smoothstep(0.12, 0.4, noise(this.seed + 13, x / 37.0, z / 37.0, 0.5)) * (1.0 - 0.7 * this.floor.rugged(x, z));
    }
}
