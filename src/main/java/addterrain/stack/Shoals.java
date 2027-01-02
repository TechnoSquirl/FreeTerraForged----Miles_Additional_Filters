package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * Sand the sea has heaped up off sandy coasts, as a shape of the sea floor itself: along some stretches the floor off the shore is a broad
 * shallow, and on it lies a swell of sand that wanders nearer the shore and farther off, broad here and thin there. Where it is high enough
 * it stands out of the water: long low islands with gaps between, a lagoon behind them, or a spit where it runs in to the beach. Seaward it
 * slopes down until it meets the floor that was there. Worked out place by place from the distance to the shore and noise: nothing is laid
 * down, so nothing ends in an edge. Heights are blocks over the sea.
 */
public final class Shoals {
   private final long seed;
   private final Shore shore;
   /** The world's slider: none at all, and how many more stretches have them (0: as they come). */
   private final boolean none;
   private final double more;

   Shoals(long seed, Shore shore) {
      this(seed, shore, 1.0);
   }

   /** With the world's slider: how much sand there is (1: as it comes, 0: none). */
   Shoals(long seed, Shore shore, double amount) {
      this.none = !(amount > 0.0);
      this.more = amount > 1.0 ? 0.12 * (amount - 1.0) : 0.55 * (amount - 1.0);
      this.seed = seed ^ 0x5408A15L;
      this.shore = shore;
   }

   /** How much of such a stretch a place lies on (0 to 1), by slow noise alone. */
   double much(double x, double z) {
      return this.none ? 0.0 : ArchNoise.smoothstep(0.0, 0.42, ArchNoise.noise(this.seed + 1, x / 480.0, z / 480.0, 0.4) + this.more);
   }

   /** The sand's height at a place, Double.NEGATIVE_INFINITY where there is none. */
   public double sand(double x, double z) {
      double much = this.much(x, z);
      if (much <= 0.0) {
         return Double.NEGATIVE_INFINITY;
      }
      double off = -this.shore.distance(x, z);
      // (the shore is known to a few blocks only: asked of wet places alone, one may read as just inland)
      if (off < -Shore.STEP || off >= Shore.FAR - 1.0) {
         return Double.NEGATIVE_INFINITY;
      }
      off = Math.max(0.0, off);
      much *= 1.0 - ArchNoise.smoothstep(0.1, 0.9, this.shore.cliff(x, z));
      // where the swell lies, how broad it is, how high it stands
      double way = Math.max(4.0, 50.0 + 64.0 * ArchNoise.noise(this.seed + 2, x / 210.0, z / 210.0, 0.3) + 15.0 * ArchNoise.noise(this.seed + 3, x / 64.0, z / 64.0, 0.3) + 7.0 * ArchNoise.noise(this.seed + 9, x / 25.0, z / 25.0, 0.5));
      double wide = 17.0 + 13.0 * ArchNoise.noise(this.seed + 4, x / 85.0, z / 85.0, 0.6), t = (off - way) / wide;
      double swell = Math.exp(-(t < 0.0 ? 1.7 : 0.8) * t * t);
      double high = -3.0 + 6.4 * ArchNoise.smoothstep(-0.3, 0.6, ArchNoise.noise(this.seed + 5, x / 130.0, z / 130.0, 0.2) + 0.55 * ArchNoise.noise(this.seed + 6, x / 41.0, z / 41.0, 0.7) + 0.22 * ArchNoise.noise(this.seed + 10, x / 17.0, z / 17.0, 0.1));
      // the shallow it lies on, and the slope down to the deep
      double edge = way + wide, shallow = -1.9 - 0.022 * Math.min(off, edge) - SandBar.fall(Math.max(0.0, off - edge), 0.05, 0.0035);
      double h = shallow + Math.max(0.0, high - shallow) * swell + 0.35 * ArchNoise.noise(this.seed + 7, x / 12.0, z / 12.0, 0.4);
      // (toward the ends of the stretch the whole of it sinks under the floor)
      h -= 130.0 * (1.0 - much) * (1.0 - much);
      if (h > 1.4) {
         h += 0.9 * Math.max(0.0, ArchNoise.noise(this.seed + 8, x / 15.0, z / 15.0, 0.2)) * ArchNoise.smoothstep(1.4, 2.6, h);
      }
      // it joins the beach as low as that
      return h > 0.5 ? Math.min(h, 0.5 + 0.05 * Math.max(0.0, off - 4.0)) : h;
   }
}
