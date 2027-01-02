package addterrain.stack;

import static addterrain.arches.ArchNoise.noise;
import static addterrain.arches.ArchNoise.unit;

import java.util.ArrayList;
import java.util.List;

/**
 * Small flooded caves near the coast. Each begins where one can swim in: at the foot of rock that rises from the sea's floor (a cliff, an
 * island, a ledge), or as a hole in a rocky floor; from there it winds into the rock, down a little, and ends in a wider chamber. At most one in
 * each square of CELL blocks, planned once. Heights are blocks over the sea's top one (y 0: the top layer of water).
 */
public final class SeaHollows {
    private static final int CELL = 56, TRIES = 14, STEP = 2;
    /** How far from its square a cave may reach. */
    private static final int REACH = 44;

    /** The finished ground (blocks over the sea). */
    public interface Land {
        double height(double x, double z);
    }

    /** How rugged the floor is (0 to 1). */
    public interface Rugged {
        double at(double x, double z);
    }

    /** One cave: its line from the way in, and how wide it is along it. */
    public static final class Hollow {
        private final double[] xs, ys, zs, r;
        private final long seed;
        /** How many of its first points lie in the open. */
        private final int open;
        final double minX, maxX, minZ, maxZ;

        Hollow(List<double[]> line, int open, long seed) {
            int n = line.size();
            this.xs = new double[n];
            this.ys = new double[n];
            this.zs = new double[n];
            this.r = new double[n];
            this.open = open;
            this.seed = seed;
            double x0 = 1.0E9, x1 = -1.0E9, z0 = 1.0E9, z1 = -1.0E9;
            for (int i = 0; i < n; i++) {
                double[] p = line.get(i);
                this.xs[i] = p[0];
                this.ys[i] = p[1];
                this.zs[i] = p[2];
                this.r[i] = p[3];
                x0 = Math.min(x0, p[0] - p[3] - 2.0);
                x1 = Math.max(x1, p[0] + p[3] + 2.0);
                z0 = Math.min(z0, p[2] - p[3] - 2.0);
                z1 = Math.max(z1, p[2] + p[3] + 2.0);
            }
            this.minX = x0;
            this.maxX = x1;
            this.minZ = z0;
            this.maxZ = z1;
        }

        public double x() {
            return this.xs[0];
        }

        public double y() {
            return this.ys[0];
        }

        public double z() {
            return this.zs[0];
        }

        /** Whether it digs a block of a column whose ground is top high: under a roof of two blocks, but for its way in; never up to the air. */
        public boolean digs(int x, int y, int z, int top) {
            if (y > -2 || y > top || x < this.minX || x > this.maxX || z < this.minZ || z > this.maxZ) {
                return false;
            }
            double rough = 0.0;
            boolean asked = false;
            for (int i = 0; i < this.xs.length; i++) {
                double dx = x - this.xs[i], dy = y - this.ys[i], dz = z - this.zs[i], r = this.r[i];
                // (rather wide than high)
                double d = Math.sqrt(dx * dx + 1.5 * dy * dy + dz * dz);
                if (d > r + 0.7 || y > top - 2 && i > this.open) {
                    continue;
                }
                if (!asked) {
                    rough = 0.7 * noise(this.seed, x / 4.5, y / 3.5, z / 4.5);
                    asked = true;
                }
                // (its line itself always, so that it stays one cave)
                if (d + rough < r || d < 1.3) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final Hollow[] NONE = new Hollow[0];

    private final long seed;
    private final double much;
    private final Land land;
    private final Rugged rugged;
    private final Store<Hollow[]> squares = new Store<>(4096);

    public SeaHollows(long seed, double much, Land land, Rugged rugged) {
        this.seed = seed + 9900;
        this.much = much;
        this.land = land;
        this.rugged = rugged;
    }

    /** Those that may reach into an area. */
    public Hollow[] near(int x0, int z0, int x1, int z1) {
        if (this.much <= 0.0) {
            return NONE;
        }
        List<Hollow> out = null;
        for (int j = Math.floorDiv(z0 - REACH, CELL); j <= Math.floorDiv(z1 + REACH, CELL); j++) {
            for (int i = Math.floorDiv(x0 - REACH, CELL); i <= Math.floorDiv(x1 + REACH, CELL); i++) {
                for (Hollow h : this.square(i, j)) {
                    if (h.maxX >= x0 && h.minX <= x1 && h.maxZ >= z0 && h.minZ <= z1) {
                        out = out == null ? new ArrayList<>() : out;
                        out.add(h);
                    }
                }
            }
        }
        return out == null ? NONE : out.toArray(new Hollow[0]);
    }

    private Hollow[] square(int i, int j) {
        long key = Keys.of(i, j);
        Hollow[] made = this.squares.get(key);
        if (made == null) {
            Hollow h = unit(this.seed, i, j) < 0.42 * this.much ? this.plan(i, j) : null;
            made = h == null ? NONE : new Hollow[]{h};
            this.squares.put(key, made);
        }
        return made;
    }

    private Hollow plan(int i, int j) {
        long own = addterrain.arches.ArchNoise.hash(this.seed + 1, i, j);
        // the foot of the steepest rise among some places; else a hole in rock
        double best = 3.5, bx = 0.0, bz = 0.0, bh = 0.0, way = 0.0;
        double hx = 0.0, hz = 0.0, hh = Double.NaN;
        for (int k = 0; k < TRIES; k++) {
            double x = (i + unit(own, k, 1)) * CELL, z = (j + unit(own, k, 2)) * CELL, h = this.land.height(x, z);
            if (h > -2.2 || h < -24.0) {
                continue;
            }
            for (int q = 0; q < 8; q++) {
                double a = Math.PI / 4.0 * q, dx = Math.cos(a), dz = Math.sin(a);
                // (over some blocks, then on into the rock: no thin rib)
                double rise = Math.min(this.land.height(x + 9.0 * dx, z + 9.0 * dz), this.land.height(x + 16.0 * dx, z + 16.0 * dz)) - h;
                if (rise > best) {
                    best = rise;
                    bx = x;
                    bz = z;
                    bh = h;
                    way = a;
                }
            }
            if (Double.isNaN(hh) && h < -5.0 && this.rugged.at(x, z) > 0.55) {
                hx = x;
                hz = z;
                hh = h;
            }
        }
        List<double[]> line = new ArrayList<>();
        double wide = 1.9 + 0.9 * unit(own, 3, 3);
        int open;
        double x, y, z;
        if (best > 3.5) {
            x = bx;
            z = bz;
            // in through the side, at the floor's height
            y = Math.min(-3.0, bh + 1.0 + 0.6 * wide);
            for (int k = 0; k < 9 && this.land.height(x + Math.cos(way), z + Math.sin(way)) < y; k++) {
                x += Math.cos(way);
                z += Math.sin(way);
            }
            open = 2;
        } else if (!Double.isNaN(hh) && unit(own, 4, 4) < 0.6) {
            x = hx;
            z = hz;
            way = 2.0 * Math.PI * unit(own, 5, 5);
            double down = 5.0 + 4.0 * unit(own, 6, 6);
            open = 0;
            for (y = hh; y > hh - down; y -= 1.5) {
                line.add(new double[]{x + 0.8 * Math.sin(y), y, z + 0.8 * Math.cos(y), wide + 0.5});
                open++;
            }
        } else {
            return null;
        }
        int steps = 6 + (int) (8.0 * unit(own, 7, 7)), in = 0;
        double bend = 0.34 * (unit(own, 8, 8) - 0.5);
        for (int k = 0; k < steps; k++) {
            double r = wide * (0.85 + 0.3 * unit(own, 20 + k, 9));
            if (k > open && this.land.height(x, z) < y + r + 2.0) {
                break;
            }
            line.add(new double[]{x, y, z, r});
            in++;
            way += bend + 0.5 * (unit(own, 20 + k, 10) - 0.5);
            x += STEP * 0.95 * Math.cos(way);
            z += STEP * 0.95 * Math.sin(way);
            y -= 0.15 + 0.5 * unit(own, 20 + k, 11);
        }
        if (in < 5) {
            return null;
        }
        // the chamber at its end
        double[] last = line.get(line.size() - 1);
        last[3] = Math.min(4.6, Math.max(last[3], Math.min(3.0 + 1.6 * unit(own, 12, 12), this.land.height(last[0], last[2]) - last[1] - 2.0)));
        return new Hollow(line, open, own);
    }
}
