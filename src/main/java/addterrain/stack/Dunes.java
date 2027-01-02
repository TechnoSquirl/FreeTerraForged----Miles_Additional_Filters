package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * The great dunes the wind has heaped up behind some sweeping beaches, none on narrow ones: a ridge of sand along the shore, a higher one behind it with a hollow
 * between, each gentle toward the sea and steeper behind, broken here and there where the wind has blown through. By place alone.
 */
public final class Dunes {
   /** How far in from the water they begin and end (blocks). */
   static final double FROM = 8.0, TO = 64.0;
   /** From one ridge to the next, and how broad a ridge is on its seaward and its landward side. */
   private static final double APART = 18.0, SEAWARD = 18.0, LANDWARD = 15.0;
   private final long seed;
   private final Wide wide;

   /** How broad the beach is at a place (blocks). */
   interface Wide {
      double at(double x, double z);
   }

   Dunes(long seed, Wide wide) {
      this.seed = seed ^ 0xD0E5L;
      this.wide = wide;
   }

   /** The grid how much there is of them is smoothed on (blocks), and over how many of its points to each side: they run out over some sixty blocks. */
   private static final int GRID = 16, SPREAD = 2;
   private final Store<Float> made = new Store<>(1 << 15);

   /** How much of them a stretch of coast has (0 to 1), broad beaches only. */
   double much(double x, double z) {
      double gx = x / GRID, gz = z / GRID;
      int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz);
      double fx = ArchNoise.smoothstep(0.0, 1.0, gx - ix), fz = ArchNoise.smoothstep(0.0, 1.0, gz - iz);
      double a = this.muchAt(ix, iz) * (1.0 - fx) + this.muchAt(ix + 1, iz) * fx, b = this.muchAt(ix, iz + 1) * (1.0 - fx) + this.muchAt(ix + 1, iz + 1) * fx;
      return ArchNoise.smoothstep(0.1, 0.85, a * (1.0 - fz) + b * fz);
   }

   private float muchAt(int ix, int iz) {
      long key = Keys.of(ix, iz);
      Float m = this.made.get(key);
      if (m == null) {
         double sum = 0.0, all = 0.0;
         for (int j = -SPREAD; j <= SPREAD; j++) {
            for (int i = -SPREAD; i <= SPREAD; i++) {
               double x = (ix + i) * (double) GRID, z = (iz + j) * (double) GRID, w = (SPREAD + 1 - Math.abs(i)) * (SPREAD + 1 - Math.abs(j));
               double some = ArchNoise.smoothstep(0.0, 0.14, ArchNoise.noise(this.seed, x / 340.0, z / 340.0, 0.3));
               sum += some <= 0.0 ? 0.0 : w * some * ArchNoise.smoothstep(20.0, 36.0, this.wide.at(x, z));
               all += w;
            }
         }
         this.made.put(key, m = (float) (sum / all));
      }
      return m;
   }

   /** Where in the dunes a place lies: how far in from the water, the shore's own wander taken with it. */
   private double in(double d, double x, double z) {
      return d + 4.5 * ArchNoise.noise(this.seed + 1, x / 75.0, z / 75.0, 0.4) + 0.6 * ArchNoise.noise(this.seed + 2, x / 24.0, z / 24.0, 0.7);
   }

   private static double crest(int ridge) {
      return FROM + 16.5 + ridge * APART;
   }

   /** How high the sand is heaped up at a place so far in from the water (blocks). */
   double height(double d, double x, double z) {
      if (d <= FROM || d >= TO) {
         return 0.0;
      }
      double much = this.much(x, z);
      if (much <= 0.0) {
         return 0.0;
      }
      double in = this.in(d, x, z), high = 0.0;
      for (int ridge = 0; ridge < 2; ridge++) {
         double off = in - crest(ridge), u = off / (off < 0.0 ? SEAWARD : LANDWARD);
         if (Math.abs(u) >= 1.0) {
            continue;
         }
         double tall = (ridge == 0 ? 6.2 : 7.0) * (1.0 + 0.3 * ArchNoise.noise(this.seed + 3, x / 58.0, z / 58.0, ridge * 5.3));
         double whole = ArchNoise.smoothstep(-0.6, 0.0, ArchNoise.noise(this.seed + 4, x / 55.0, z / 55.0, ridge * 7.1)), bump = (1.0 - u * u) * (1.0 - u * u);
         high += tall * whole * bump;
      }
      return high * much * ArchNoise.smoothstep(FROM, FROM + 10.0, d) * ArchNoise.smoothstep(TO - 2.0, TO - 6.0, d);
   }

   /** Whether a place in the dunes is bare sand: the whole face of the first toward the sea, patches behind it. */
   boolean bare(double d, double x, double z, double speck) {
      double in = this.in(d, x, z) - crest(0) - 2.0 - 2.0 * speck;
      return in <= 0.0 || ArchNoise.noise(this.seed + 5, x / 8.0, z / 8.0, 0.2) + 0.16 * speck > 0.02 + 0.004 * in;
   }
}
