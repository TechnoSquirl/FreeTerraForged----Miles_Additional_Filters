package addterrain.stack;

import addterrain.arches.ArchNoise;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where a world's low coasts have tombolos (spits and barriers are the sea floor's own shape: Shoals). Planned square by square of GRID blocks from the seed and the raw
 * land alone (as the headlands are), so any thread gets the same: some squares with a low coast hold one, most none.
 */
public final class SandBars {
   public static final int GRID = 640;
   /** The farthest any of them reaches from its square (blocks). */
   static final int REACH = 640;
   /** How many squares with a coast try for one. */
   static final double CHANCE = 0.12;
   private static final SandBar[] NONE = new SandBar[0];

   /** What else takes a place: a headland's land there, or a cliff coast. */
   interface Taken {
      boolean at(double x, double z);
   }

   private final long seed;
   private final double chance;
   private final Shore.Land land;
   private final Shore shore;
   private final Taken taken;
   private final ConcurrentHashMap<Long, SandBar[]> squares = new ConcurrentHashMap<>();
   private Coastline line;
   private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, NONE});

   SandBars(long seed, Shore.Land land, Shore shore, Taken taken) {
      this(seed, land, shore, taken, CHANCE);
   }

   SandBars(long seed, Shore.Land land, Shore shore, Taken taken, double chance) {
      this.seed = seed ^ 0x5A4DBA45L;
      this.land = land;
      this.shore = shore;
      this.taken = taken;
      this.chance = chance;
   }

   /** With a quick look whether a shore can lie near (else the land is read everywhere). */
   SandBars near(Coastline line) {
      this.line = line;
      return this;
   }

   void clear() {
      this.squares.clear();
   }

   private static long key(int x, int z) {
      return Keys.of(x, z);
   }

   /** Those that reach into a box of blocks. */
   public SandBar[] near(int x0, int z0, int x1, int z1) {
      List<SandBar> found = null;
      for (int gz = Math.floorDiv(z0 - REACH, GRID); gz <= Math.floorDiv(z1 + REACH, GRID); gz++) {
         for (int gx = Math.floorDiv(x0 - REACH, GRID); gx <= Math.floorDiv(x1 + REACH, GRID); gx++) {
            for (SandBar b : this.square(gx, gz)) {
               if (b.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(b);
               }
            }
         }
      }
      return found == null ? NONE : found.toArray(NONE);
   }

   /** Those near a place, kept per thread for its cell of 64 blocks. */
   SandBar[] around(double x, double z) {
      int cx = (int) Math.floor(x) >> 6, cz = (int) Math.floor(z) >> 6;
      long key = key(cx, cz);
      Object[] c = this.last.get();
      if ((long) c[0] != key) {
         c[1] = this.near(cx << 6, cz << 6, (cx << 6) + 63, (cz << 6) + 63);
         c[0] = key;
      }
      return (SandBar[]) c[1];
   }

   /** The land one of them makes at a place: where its sand joins the beach it starts as low as that, and rises to its own height on the way out. */
   double height(SandBar b, double x, double z) {
      double sand = b.sand(x, z);
      if (sand > 0.6) {
         sand = Math.min(sand, 0.5 + 0.05 * Math.max(0.0, this.off(x, z) - 4.0));
      }
      return Math.max(sand, b.rock(x, z));
   }

   /** The one of a square, if it has one (planned once, then kept). */
   public SandBar[] square(int gx, int gz) {
      long key = key(gx, gz);
      SandBar[] made = this.squares.get(key);
      if (made != null) {
         return made;
      }
      SandBar b = this.plan(gx, gz);
      made = b == null ? NONE : new SandBar[] {b};
      if (this.squares.size() > 1 << 14) {
         this.squares.clear();
      }
      SandBar[] was = this.squares.putIfAbsent(key, made);
      return was != null ? was : made;
   }

   private static double pick(long r, int n, double from, double to) {
      return from + (to - from) * ArchNoise.unit(r, n, 0);
   }

   /** How far out at sea a place lies (blocks; under 0 on land). */
   private double off(double x, double z) {
      return -this.shore.distance(x, z);
   }

   /** The way out to sea at a place (a unit vector), or null where there is none to tell. */
   private double[] out(double x, double z) {
      double e = 20.0, gx = this.off(x + e, z) - this.off(x - e, z), gz = this.off(x, z + e) - this.off(x, z - e), l = Math.hypot(gx, gz);
      return l < 6.0 ? null : new double[] {gx / l, gz / l};
   }

   /** Open sea shallow enough to be built up, nothing else there. */
   private boolean free(double x, double z, double deepest) {
      float h = this.land.at(x, z);
      return h <= 0.0F && h > -deepest && !this.taken.at(x, z);
   }

   private SandBar plan(int gx, int gz) {
      long s = ArchNoise.hash(this.seed, gx, gz);
      if (ArchNoise.unit(s, 1, 0) >= this.chance) {
         return null;
      }
      if (this.line != null && this.line.side(gx * GRID - 96, gz * GRID - 96, (gx + 1) * GRID + 96, (gz + 1) * GRID + 96) != 0) {
         return null;
      }
      int n = 10, step = GRID / n;
      List<long[]> places = new ArrayList<>();
      for (int j = 0; j < n; j++) {
         for (int i = 0; i < n; i++) {
            int x = gx * GRID + i * step + step / 2, z = gz * GRID + j * step + step / 2;
            if (Math.abs(this.shore.distance(x, z)) < 0.75 * step) {
               places.add(new long[] {ArchNoise.hash(s, x, z), x, z});
            }
         }
      }
      places.sort((p, q) -> Long.compare(p[0], q[0]));
      for (int k = 0; k < Math.min(8, places.size()); k++) {
         double x = places.get(k)[1], z = places.get(k)[2];
         // to the shore itself
         for (int m = 0; m < 6; m++) {
            double[] o = this.out(x, z);
            if (o == null) {
               break;
            }
            double d = this.off(x, z);
            x -= o[0] * d;
            z -= o[1] * d;
         }
         double[] o = this.out(x, z);
         if (o == null || Math.abs(this.off(x, z)) > 6.0 || !this.low(x, z, o)) {
            continue;
         }
         long r = ArchNoise.hash(s, 50 + k, 3);
         SandBar made = this.tombolo(r, x, z, o);
         if (made != null) {
            return made;
         }
      }
      return null;
   }

   /** Whether the coast at a shore place is low: no cliff there, the land behind it low. */
   private boolean low(double x, double z, double[] o) {
      for (int t = 12; t <= 48; t += 12) {
         float h = this.land.at(x - o[0] * t, z - o[1] * t);
         if (h <= 0.0F || h > 14.0F) {
            return false;
         }
      }
      return !this.taken.at(x, z) && !this.taken.at(x - o[0] * 10.0, z - o[1] * 10.0);
   }

   private SandBar made(long r, List<double[]> line, double[] islet, double x, double z, double[] o) {
      int n = line.size();
      double[] a = new double[n], b = new double[n], w = new double[n], c = new double[n];
      for (int k = 0; k < n; k++) {
         a[k] = line.get(k)[0];
         b[k] = line.get(k)[1];
         w[k] = line.get(k)[2];
         c[k] = line.get(k)[3];
      }
      return new SandBar(r, a, b, w, c, islet, (int) Math.round(x - o[0] * 16.0), (int) Math.round(z - o[1] * 16.0));
   }

   /** Sand joining the land to a rocky islet off it. */
   private SandBar tombolo(long r, double x, double z, double[] o) {
      double a = pick(r, 1, 22.0, 42.0), b = a * pick(r, 2, 0.6, 0.95), length = pick(r, 3, 60.0, 125.0), turn = pick(r, 4, -0.35, 0.35);
      double cx = o[0] * Math.cos(turn) - o[1] * Math.sin(turn), cz = o[0] * Math.sin(turn) + o[1] * Math.cos(turn);
      double ix = x + cx * (length + 0.7 * a), iz = z + cz * (length + 0.7 * a);
      if (this.off(ix, iz) < 0.55 * length + a) {
         return null;
      }
      for (int k = 0; k < 12; k++) {
         double t = k * Math.PI / 6.0;
         if (!this.free(ix + (a + 14.0) * Math.cos(t), iz + (a + 14.0) * Math.sin(t), 26.0)) {
            return null;
         }
      }
      double bend = pick(r, 5, -0.16, 0.16) * length, waist = pick(r, 6, 5.0, 9.0), crest = pick(r, 7, 1.1, 1.9);
      List<double[]> line = new ArrayList<>();
      int n = 9;
      for (int k = 0; k <= n; k++) {
         double t = k / (double) n, u = -8.0 + t * (length + 8.0 + 0.4 * a), v = bend * 4.0 * t * (1.0 - t), e = 2.0 * t - 1.0;
         double px = x + cx * u - cz * v, pz = z + cz * u + cx * v;
         if (u > 14.0 && u < length - 6.0 && !this.free(px, pz, 24.0)) {
            return null;
         }
         line.add(new double[] {px, pz, waist + 17.0 * Math.pow(Math.abs(e), 2.6), crest});
      }
      double tall = pick(r, 8, 9.0, 24.0);
      return this.made(r, line, new double[] {ix, iz, a, b, Math.PI * ArchNoise.unit(r, 9, 0), tall, 2.0 * Math.PI * ArchNoise.unit(r, 10, 0)}, x, z, o);
   }
}
