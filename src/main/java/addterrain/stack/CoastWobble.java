package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * FreeTerraForged's control points (where deep sea, shallows, beach, coast and inland begin, along its measure from the sea to the inland)
 * wandering from place to place: here the shallows are broad and the coast narrow, there the other way round. Not the points are moved, but
 * the measure, so whoever reads it sees the same coast: FreeTerraForged's land, sea, climates and rivers as well as our own coasts. Each
 * point always stays over the one before it and under the next.
 */
public final class CoastWobble {
   /** How far the widths between two points swing at most: e to the power of this. */
   private static final double SWING = 1.35;
   /** How much FreeTerraForged's measure rises over the size of a continent about its shores (measured in world 67: 0.00145 a block of 2502). */
   public static final double RISE = 3.6;
   private final long seed;
   private final double amount;
   private final float[] points;
   private double rise;

   /** points: the measures where deep sea, shallows, beach, coast and inland begin, rising. */
   public CoastWobble(long seed, double amount, float... points) {
      this.seed = seed ^ 0xC0A57L;
      this.amount = amount;
      this.points = points;
   }

   /** The measure at a place (blocks) FreeTerraForged would measure v at. */
   public float at(double x, double z, float v) {
      int n = this.points.length;
      float end = this.points[n - 1];
      if (this.amount <= 0.0 || !(v > 0.0F) || v >= end) {
         return v;
      }
      // how wide each stretch is here, all of them together as wide as ever
      double sum = 0.0;
      double[] wide = new double[n];
      for (int i = 0; i < n; i++) {
         double gap = Math.max(0.0, this.points[i] - (i == 0 ? 0.0F : this.points[i - 1]));
         double swing = ArchNoise.noise(this.seed + i, x / 760.0, z / 760.0, 0.37 * i) + 0.35 * ArchNoise.noise(this.seed + 20 + i, x / 230.0, z / 230.0, 0.19 * i);
         sum += wide[i] = gap * Math.exp(this.amount * SWING * swing);
      }
      if (!(sum > 0.0)) {
         return v;
      }
      double from = 0.0, t = v * (sum / end);
      for (int i = 0; i < n; i++) {
         if (wide[i] > 0.0 && (t <= from + wide[i] || i == n - 1)) {
            double before = i == 0 ? 0.0 : this.points[i - 1];
            return (float) this.rugged(x, z, before + (this.points[i] - before) * Math.min(1.0, (t - from) / wide[i]));
         }
         from += wide[i];
      }
      return v;
   }

   /** How far up from the shallows' point to the beach's FreeTerraForged's land comes out of the water, about (share). */
   private static final double SHORE = 0.17;
   /** How far bays and points reach at most (blocks). */
   private static final double REACH = 21.0;

   /** With the shoreline rugged: how much the measure rises from one block to the next about it, as FreeTerraForged makes it (0: left even). */
   public CoastWobble rugged(double rise) {
      this.rise = Math.max(0.0, rise);
      return this;
   }

   /**
    * The measure with the shoreline worn into bays and points some thirty to a hundred blocks long, more along some stretches than along
    * others: what wanders alone over hundreds of blocks leaves it drawn with a ruler between (world 67, 101997 19153). Only about the
    * shore: the coast behind it and the deep before it lie as they did.
    */
   private double rugged(double x, double z, double v) {
      if (this.rise <= 0.0 || this.points.length < 3) {
         return v;
      }
      double shallow = this.points[1], gap = this.points[2] - shallow, shore = shallow + SHORE * gap, land = 0.5 * gap, sea = shore - 0.5 * (this.points[0] + shallow), off = v - shore;
      if (gap <= 0.0 || off >= land || off <= -sea) {
         return v;
      }
      double near = 1.0 - ArchNoise.smoothstep(0.0, 1.0, off > 0.0 ? off / land : -off / sea);
      double much = 0.22 + 0.78 * ArchNoise.smoothstep(-0.35, 0.3, ArchNoise.noise(this.seed + 40, x / 420.0, z / 420.0, 0.6));
      double bays = 1.0 * ArchNoise.noise(this.seed + 43, x / 125.0, z / 125.0, 0.1) + 1.15 * ArchNoise.noise(this.seed + 41, x / 56.0, z / 56.0, 0.3) + 0.55 * ArchNoise.noise(this.seed + 42, x / 24.0, z / 24.0, 0.8);
      // (never so far that the measure turns round)
      double most = Math.min(Math.min(1.0, 1.6 * this.amount) * REACH * this.rise, 0.5 * Math.min(land, sea));
      return v + most * near * much * Math.max(-1.0, Math.min(1.0, bays));
   }
}
