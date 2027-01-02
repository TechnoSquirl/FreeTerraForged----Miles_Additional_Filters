package addterrain.stack;

import addterrain.arches.ArchNoise;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import org.jetbrains.annotations.Nullable;

/**
 * Rivers run out to the sea. FreeTerraForged ends a river at the shore of its own land; the beaches, sand bars and shoals we lay before that
 * shore it does not know, and they closed the mouth (world 68, 96493 -4205). From each river's end its way on is looked for over the land as
 * it stands, the lowest there is, and where that lies too high a channel of the river's own width is worn into it, out to the deep water.
 */
public final class RiverMouths {
    /** How far from a river's end the way out may lie, and what it is looked for in (blocks). */
    private static final int REACH = 264, STEP = 6, SIDE = 2 * REACH / STEP + 1;
    /** Deep enough to be the sea: no channel is needed there. */
    private static final double DEEP = -4.0;
    /** How far past a channel its banks are worn down. */
    private static final double BANK = 18.0;

    /** The land as it stands (blocks over the sea), without rivers. */
    interface Land {
        double height(double x, double z);
    }

    /** A river's way out from its end, where it had to wear one. */
    static final class Mouth {
        private final double[] xs, zs, half;
        private final long seed;
        final double minX, maxX, minZ, maxZ;

        Mouth(double[] xs, double[] zs, double[] half, long seed) {
            this.xs = xs;
            this.zs = zs;
            this.half = half;
            this.seed = seed;
            double x0 = 1.0E9, x1 = -1.0E9, z0 = 1.0E9, z1 = -1.0E9;
            for (int i = 0; i < xs.length; i++) {
                x0 = Math.min(x0, xs[i]);
                x1 = Math.max(x1, xs[i]);
                z0 = Math.min(z0, zs[i]);
                z1 = Math.max(z1, zs[i]);
            }
            double out = BANK + 16.0;
            this.minX = x0 - out;
            this.maxX = x1 + out;
            this.minZ = z0 - out;
            this.maxZ = z1 + out;
        }

        /** The highest the land may stand at a place (blocks over the sea): far up where it is none of the channel's. */
        double most(double x, double z) {
            if (x < this.minX || x > this.maxX || z < this.minZ || z > this.maxZ) {
                return 99.0;
            }
            double best = 1.0E9, wide = 3.0;
            for (int i = 0; i + 1 < this.xs.length; i++) {
                double dx = this.xs[i + 1] - this.xs[i], dz = this.zs[i + 1] - this.zs[i], len = dx * dx + dz * dz;
                double t = len < 1.0E-6 ? 0.0 : Math.max(0.0, Math.min(1.0, ((x - this.xs[i]) * dx + (z - this.zs[i]) * dz) / len));
                double w = this.half[i] + (this.half[i + 1] - this.half[i]) * t, d = Math.hypot(x - this.xs[i] - dx * t, z - this.zs[i] - dz * t) - w;
                if (d < best) {
                    best = d;
                    wide = w;
                }
            }
            // (its edge wanders)
            best += 1.2 * ArchNoise.noise(this.seed + 1, x / 9.0, z / 9.0, 0.3);
            if (best > BANK) {
                return 99.0;
            }
            if (best < 0.0) {
                double in = Math.min(1.0, -best / wide), deep = Math.min(4.2, 2.0 + 0.28 * wide);
                return -0.4 - (deep - 0.4) * in * (2.0 - in);
            }
            return -0.4 + 0.42 * best + 0.022 * best * best + (best > BANK - 8.0 ? 6.0 * Math.pow((best - BANK + 8.0) / 8.0, 2.0) * 3.0 : 0.0);
        }
    }

    /**
     * The way out of a river that ends at (x, z), flowing toward (dx, dz), half being half its width: null where its mouth is open, or where
     * there is no sea to come to.
     */
    @Nullable
    static Mouth trace(Land land, long seed, double x, double z, double dx, double dz, double half) {
        if (straight(land, x, z, dx, dz)) {
            return null;
        }
        // the cheapest way over the land, low ground before high, to where it lies deep all round
        double[] cost = new double[SIDE * SIDE];
        float[] high = new float[SIDE * SIDE];
        int[] from = new int[SIDE * SIDE];
        java.util.Arrays.fill(cost, Double.MAX_VALUE);
        java.util.Arrays.fill(high, Float.NaN);
        PriorityQueue<double[]> open = new PriorityQueue<>((p, q) -> Double.compare(p[0], q[0]));
        int start = SIDE * (SIDE / 2) + SIDE / 2, end = -1;
        cost[start] = 0.0;
        from[start] = -1;
        open.add(new double[]{0.0, start});
        while (!open.isEmpty()) {
            double[] p = open.poll();
            int i = (int) p[1], cx = i % SIDE, cz = i / SIDE;
            if (p[0] > cost[i]) {
                continue;
            }
            if (at(land, high, x, z, cx, cz) < DEEP && deepRound(land, high, x, z, cx, cz)) {
                end = i;
                break;
            }
            for (int k = 0; k < 8; k++) {
                int nx = cx + (k < 3 ? -1 : k < 5 ? 0 : 1), nz = cz + (k == 0 || k == 3 || k == 5 ? -1 : k == 1 || k == 6 ? 0 : 1);
                if (nx < 0 || nz < 0 || nx >= SIDE || nz >= SIDE) {
                    continue;
                }
                double h = at(land, high, x, z, nx, nz), far = k == 1 || k == 3 || k == 4 || k == 6 ? 1.0 : 1.4142;
                // (clear of high ground beside it, whose foot its banks would take)
                double beside = 0.0;
                for (int q = 0; q < 4; q++) {
                    int bx = nx + (q == 0 ? 2 : q == 1 ? -2 : 0), bz = nz + (q == 2 ? 2 : q == 3 ? -2 : 0);
                    beside = bx < 0 || bz < 0 || bx >= SIDE || bz >= SIDE ? beside : Math.max(beside, at(land, high, x, z, bx, bz) - 5.0);
                }
                double ahead = ((nx - cx) * dx + (nz - cz) * dz) / Math.max(1.0E-6, Math.hypot(dx, dz)) / far;
                double c = p[0] + far * (1.0 + 0.5 * Math.max(0.0, h + 3.0) + 0.25 * Math.max(0.0, h) * Math.max(0.0, h)
                    + 0.5 * beside + 0.3 * (1.0 - ahead) + 0.8 * Math.max(0.0, ArchNoise.noise(seed, (x + nx * STEP) / 34.0, (z + nz * STEP) / 34.0, 0.7)));
                int n = nz * SIDE + nx;
                if (c < cost[n]) {
                    cost[n] = c;
                    from[n] = i;
                    open.add(new double[]{c, n});
                }
            }
        }
        if (end < 0) {
            return null;
        }
        List<double[]> way = new ArrayList<>();
        boolean worn = false;
        for (int i = end; i >= 0; i = from[i]) {
            double px = x + (i % SIDE - SIDE / 2) * STEP, pz = z + (i / SIDE - SIDE / 2) * STEP;
            worn |= at(land, high, x, z, i % SIDE, i / SIDE) > -2.0;
            way.add(0, new double[]{px, pz});
        }
        if (!worn || way.size() < 2) {
            return null;
        }
        // smoothed, so it bends as a river does
        for (int pass = 0; pass < 4; pass++) {
            for (int i = 1; i + 1 < way.size(); i++) {
                double[] a = way.get(i - 1), b = way.get(i), c = way.get(i + 1);
                b[0] = 0.25 * a[0] + 0.5 * b[0] + 0.25 * c[0];
                b[1] = 0.25 * a[1] + 0.5 * b[1] + 0.25 * c[1];
            }
        }
        int n = way.size();
        double[] xs = new double[n], zs = new double[n], wide = new double[n];
        for (int i = 0; i < n; i++) {
            xs[i] = way.get(i)[0];
            zs[i] = way.get(i)[1];
            wide[i] = Math.max(3.0, Math.min(14.0, half)) * (1.0 + Math.min(0.6, 0.02 * i));
        }
        return new Mouth(xs, zs, wide, seed);
    }

    /** Whether water lies open before the river's end already, straight on or a little to a side. */
    private static boolean straight(Land land, double x, double z, double dx, double dz) {
        double far = Math.max(1.0E-6, Math.hypot(dx, dz));
        for (int k = 0; k < 3; k++) {
            double turn = k == 0 ? 0.0 : k == 1 ? 0.5 : -0.5, ux = (dx * Math.cos(turn) - dz * Math.sin(turn)) / far, uz = (dx * Math.sin(turn) + dz * Math.cos(turn)) / far;
            for (int d = 4; d <= REACH; d += 6) {
                double h = land.height(x + ux * d, z + uz * d);
                if (h > (d < 16 ? 0.0 : Math.max(-1.6, -0.06 * d))) {
                    break;
                }
                if (h < DEEP && d > 20) {
                    return true;
                }
            }
        }
        return false;
    }

    private static double at(Land land, float[] high, double x, double z, int cx, int cz) {
        int i = cz * SIDE + cx;
        if (Float.isNaN(high[i])) {
            high[i] = (float) land.height(x + (cx - SIDE / 2) * STEP, z + (cz - SIDE / 2) * STEP);
        }
        return high[i];
    }

    /** Whether it lies deep round a place too: the sea, no pool behind a bar. */
    private static boolean deepRound(Land land, float[] high, double x, double z, int cx, int cz) {
        int deep = 0, looked = 0;
        for (int r = 2; r <= 5; r += 3) {
            for (int k = 0; k < 8; k++) {
                int nx = cx + r * (k < 3 ? -1 : k < 5 ? 0 : 1), nz = cz + r * (k == 0 || k == 3 || k == 5 ? -1 : k == 1 || k == 6 ? 0 : 1);
                if (nx >= 0 && nz >= 0 && nx < SIDE && nz < SIDE) {
                    looked++;
                    deep += at(land, high, x, z, nx, nz) < DEEP + 1.0 ? 1 : 0;
                }
            }
        }
        return looked > 5 && deep >= 0.7 * looked;
    }

    /** A river's end at the sea, its way out looked for once it is needed. */
    private static final class End {
        final double x, z, dx, dz, half;
        private boolean known;
        private Mouth mouth;

        End(double x, double z, double dx, double dz, double half) {
            this.x = x;
            this.z = z;
            this.dx = dx;
            this.dz = dz;
            this.half = half;
        }

        @Nullable
        synchronized Mouth mouth(RiverMouths of) {
            if (!this.known) {
                this.mouth = trace(of.land, of.seed ^ Math.round(this.x) * 31L ^ Math.round(this.z), this.x, this.z, this.dx, this.dz, this.half);
                this.known = true;
            }
            return this.mouth;
        }
    }

    /** Whether a river that ends at a place ends at the sea's shore. */
    interface AtSea {
        boolean test(double x, double z);
    }

    private static final int SQUARE = 7;
    private static final End[] NONE = new End[0];
    private final Land land;
    private final AtSea sea;
    private final long seed;
    /** The ends of a network's rivers, by the squares their ways out may come through. */
    private final Map<Object, Map<Long, End[]>> ends = new java.util.WeakHashMap<>();
    private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[2]);

    RiverMouths(Land land, AtSea sea, long seed) {
        this.land = land;
        this.sea = sea;
        this.seed = seed;
    }

    /** The highest the land may stand at a place for the rivers of a network to run out (blocks over the sea), 99 where none does there. level: the sea's, as the network has heights. */
    double most(HydrologyGraph graph, float level, float block, double x, double z) {
        Object[] last = this.last.get();
        if (last[0] != graph) {
            synchronized (this.ends) {
                last[1] = this.ends.computeIfAbsent(graph, g -> squares(this.of(graph, level, block)));
            }
            last[0] = graph;
        }
        @SuppressWarnings("unchecked")
        End[] near = ((Map<Long, End[]>) last[1]).getOrDefault(Keys.of((int) Math.floor(x) >> SQUARE, (int) Math.floor(z) >> SQUARE), NONE);
        return this.most(near, x, z);
    }

    /** The same for one river of another's making: the line it runs, and half its width at its end. */
    double most(Object river, float[] xs, float[] zs, double half, double x, double z) {
        Map<Long, End[]> squares;
        synchronized (this.ends) {
            squares = this.ends.computeIfAbsent(river, r -> {
                int n = xs.length - 1;
                return n < 4 || !this.sea.test(xs[n], zs[n]) ? Map.of() : squares(List.of(new End(xs[n], zs[n], xs[n] - xs[n - 4], zs[n] - zs[n - 4], half)));
            });
        }
        return squares.isEmpty() ? 99.0 : this.most(squares.getOrDefault(Keys.of((int) Math.floor(x) >> SQUARE, (int) Math.floor(z) >> SQUARE), NONE), x, z);
    }

    private double most(End[] near, double x, double z) {
        double most = 99.0;
        for (End e : near) {
            Mouth m = Math.abs(x - e.x) > REACH + 40 || Math.abs(z - e.z) > REACH + 40 ? null : e.mouth(this);
            most = m == null ? most : Math.min(most, m.most(x, z));
        }
        return most;
    }

    private List<End> of(HydrologyGraph graph, float level, float block) {
        List<End> found = new ArrayList<>();
        for (HydrologyGraph.RiverReach r : graph.reaches) {
            int n = r.xs.length - 1, back = Math.max(0, n - 3);
            if (n < 1 || r.endorheic || r.waterY[n] > level + 1.5F * block || !this.sea.test(r.xs[n], r.zs[n]) || joins(graph, r)) {
                continue;
            }
            found.add(new End(r.xs[n], r.zs[n], r.xs[n] - r.xs[back], r.zs[n] - r.zs[back], r.bedRadius[n]));
        }
        return found;
    }

    /** Whether a river ends in the course of another. */
    private static boolean joins(HydrologyGraph graph, HydrologyGraph.RiverReach r) {
        int n = r.xs.length - 1;
        float x = r.xs[n], z = r.zs[n];
        for (HydrologyGraph.RiverReach o : graph.reaches) {
            if (o == r || x < o.minX - 8.0F || x > o.maxX + 8.0F || z < o.minZ - 8.0F || z > o.maxZ + 8.0F) {
                continue;
            }
            for (int i = 0; i + 1 < o.xs.length; i++) {
                if (Math.hypot(o.xs[i] - x, o.zs[i] - z) < 6.0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Map<Long, End[]> squares(List<End> ends) {
        Map<Long, List<End>> by = new java.util.HashMap<>();
        int far = REACH + 40;
        for (End e : ends) {
            for (int cz = (int) Math.floor(e.z - far) >> SQUARE; cz <= (int) Math.floor(e.z + far) >> SQUARE; cz++) {
                for (int cx = (int) Math.floor(e.x - far) >> SQUARE; cx <= (int) Math.floor(e.x + far) >> SQUARE; cx++) {
                    by.computeIfAbsent(Keys.of(cx, cz), k -> new ArrayList<>()).add(e);
                }
            }
        }
        Map<Long, End[]> made = new java.util.HashMap<>();
        by.forEach((k, v) -> made.put(k, v.toArray(new End[0])));
        return made;
    }
}
