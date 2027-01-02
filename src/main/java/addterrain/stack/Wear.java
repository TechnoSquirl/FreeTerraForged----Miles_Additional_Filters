package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * What rain and rivulets wear out of the steep land by the sea: gullies running straight down to the water, that break its top edge and
 * run out behind it, close together here and hardly any there; harder beds that stand out as ledges for a while and are gone again.
 * Land is only lowered.
 */
final class Wear {
   private final long seed;
   /** The world's slider: how much is worn (1: as it comes, 0: nothing). */
   private final double erosion;
   /** How deep a gully is at most, how far the softer beds are worn back, and how rough the face is. */
   private final double deepest, beds, rough;

   Wear(long seed) {
      this(seed, 1.0);
   }

   Wear(long seed, double erosion) {
      this.seed = seed ^ 0x3EA55L;
      this.erosion = erosion;
      this.deepest = erosion <= 1.0 ? 0.8 : 0.8 + 0.08 * (erosion - 1.0);
      // (never so far back that a bed would hang over the one under it)
      this.beds = erosion <= 1.0 ? 0.85 * erosion : 0.85 + 0.15 * (erosion - 1.0);
      this.rough = 2.0 * erosion;
   }

   /** How deep a gully runs through the foot of the land at a place of the shore (0 none, to 0.8, a little more with the slider up). */
   double gully(double fx, double fz) {
      double much = 0.75 + 0.25 * ArchNoise.smoothstep(-0.3, 0.1, ArchNoise.noise(this.seed + 1, fx / 190.0, fz / 190.0, 0.3));
      // each its own breadth and depth
      double wide = 0.3 + 0.14 * ArchNoise.noise(this.seed + 2, fx / 60.0, fz / 60.0, 0.6), deep = 0.72 + 0.4 * ArchNoise.noise(this.seed + 3, fx / 45.0, fz / 45.0, 0.2);
      double big = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(this.seed + 4, fx / 23.0, fz / 23.0, 0.7)) / wide), rill = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(this.seed + 5, fx / 9.0, fz / 9.0, 0.4)) / 0.45);
      big = big * big * (3.0 - 2.0 * big);
      return Math.min(this.deepest, this.erosion * much * (Math.max(0.0, deep) * big + 0.2 * rill * rill));
   }

   /**
    * The land's height (blocks over the sea), given it (h), the floor at its foot, how far in from its foot it lies, the place of that foot
    * straight out from it (fx, fz), and how much of it all there is (0 to 1).
    */
   double apply(double h, double floor, double in, double fx, double fz, double x, double z, double much) {
      double above = h - floor;
      if (above < 3.0 || in <= 0.0 || much <= 0.0 || this.erosion <= 0.0) {
         return h;
      }
      // on steep land alone: how far in it reaches goes with how high the land stands there
      double reach = in / (16.0 + 1.25 * above), steep = ArchNoise.smoothstep(0.42, 0.75, above / (in + 1.5));
      double on = much * ArchNoise.smoothstep(0.0, 13.0, above) * ArchNoise.smoothstep(1.0, 0.4, reach) * steep;
      if (on <= 0.0) {
         return h;
      }
      // (into the tallest not as deep for their height)
      double to = above - this.gully(fx, fz) * on * (above < 22.0 ? above : 22.0 + 0.3 * (above - 22.0));
      // the harder beds: they dip and swell, stand out for a while and are gone
      double band = 7.0 + 2.2 * ArchNoise.noise(this.seed + 6, x / 90.0, z / 90.0, 0.5), hard = ArchNoise.smoothstep(-0.28, 0.1, ArchNoise.noise(this.seed + 7, x / 58.0, z / 58.0, 0.8));
      double f = (to + 9.0 * ArchNoise.noise(this.seed + 8, x / 120.0, z / 120.0, 0.1) + 1.7 * ArchNoise.noise(this.seed + 9, x / 23.0, z / 23.0, 0.4)) / band, t = f - Math.floor(f);
      to -= this.beds * on * hard * band * Math.max(0.0, t - ArchNoise.smoothstep(0.5, 1.0, t));
      // and the face is rough
      to -= on * this.rough * Math.max(0.0, ArchNoise.noise(this.seed + 10, x / 7.0, z / 7.0, 0.2));
      return Math.min(h, floor + Math.max(0.0, to));
   }
}
