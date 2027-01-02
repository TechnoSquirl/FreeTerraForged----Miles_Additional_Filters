package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * Rocky shores: along some stretches without sand the sea has planed the tilted beds of the coast down to a platform, whose harder beds stand
 * up in long slanting ridges running out into the water, rising gently on one side and broken off on the other. Heights are blocks over the sea.
 */
public final class Ledges {
   /** How far out they run (blocks), and how broad a bed is. */
   static final double OUT = 62.0, BED = 12.0;
   /** Where their foot has run down under the deepest sea. */
   static final double FAR = 190.0;
   private final long seed;
   private final double cos, sin;

   public Ledges(long seed) {
      this.seed = seed ^ 0x1ED6E5L;
      double strike = Math.PI * ArchNoise.unit(this.seed, 1, 0);
      this.cos = Math.cos(strike);
      this.sin = Math.sin(strike);
   }

   /** How much of such a shore lies at a place (0 to 1), by noise alone. */
   public double much(double x, double z) {
      return ArchNoise.smoothstep(0.0, 0.2, ArchNoise.noise(this.seed + 1, x / 280.0, z / 280.0, 0.4));
   }

   /** The rock's height at a place so far out from the foot of the land, Double.NEGATIVE_INFINITY past it. */
   public double height(double x, double z, double out) {
      // (their seaward end ragged)
      double o = out + 11.0 * ArchNoise.noise(this.seed + 2, x / 26.0, z / 26.0, 0.3);
      if (o > FAR - 15.0) {
         return Double.NEGATIVE_INFINITY;
      }
      double w = x * this.cos + z * this.sin + 30.0 * ArchNoise.noise(this.seed + 3, x / 120.0, z / 120.0, 0.2) + 9.0 * ArchNoise.noise(this.seed + 8, x / 37.0, z / 37.0, 0.6) + 1.6 * ArchNoise.noise(this.seed + 4, x / 9.0, z / 9.0, 0.5);
      // (broad beds and narrow ones)
      double f = w / BED + 1.35 * ArchNoise.noise(this.seed + 9, w / 45.0, 0.5, 0.0), bed = Math.floor(f), t = f - bed;
      // a bed rises over most of its breadth and breaks off; each its own height, here whole and there gone
      double ridge = t < 0.64 ? t / 0.64 : (1.0 - t) / 0.36, along = -x * this.sin + z * this.cos;
      // (soft beds are gone altogether; the hard ones are worn through every few steps, or one ran as a thin rib for hundreds of blocks: world 70, 101000 -2569)
      double hard = ArchNoise.unit(this.seed + 5, (int) bed, 0), whole = hard < 0.34 ? 0.12 : 0.64 + 0.36 * (hard - 0.34) / 0.66, broken = ArchNoise.smoothstep(-0.56, -0.1, ArchNoise.noise(this.seed + 6, along / 15.0, bed * 3.7, 0.5))
         * ArchNoise.smoothstep(0.0, 0.24, Math.abs(ArchNoise.noise(this.seed + 10, along / 25.0, bed * 1.9, 0.1)));
      double base = 0.3 - 0.085 * Math.max(0.0, o) - 0.7 * Math.max(0.0, o - OUT);
      // (on their way down to the deep the beds sink into the rubble at their foot)
      ridge *= ArchNoise.smoothstep(OUT + 34.0, OUT, o) * (1.0 - 0.45 * ArchNoise.smoothstep(12.0, 42.0, o));
      return base - 1.1 + 4.9 * ridge * whole * broken + 0.5 * ArchNoise.noise(this.seed + 7, x / 4.0, z / 4.0, 0.2);
   }

   /** How much of what the sea lays or wears on its floor there is by the floor's depth: all on a shallow one, going to none over the deep. */
   static double shallow(double floor) {
      return addterrain.arches.ArchNoise.smoothstep(-34.0, -10.0, floor);
   }

   /** The floor with the rock on it (blocks over the sea; much: 0 to 1). Rock is worn into a floor that is shallow already: none of it over the deep. */
   static float on(float floor, double rock, double much) {
      if (rock <= floor) {
         return floor;
      }
      // (over a floor that lies deep close in it follows that down, or where a stretch of ledges begins a wall stood)
      double up = rock - floor, by = up <= 4.0 ? up : 4.0 + 5.0 * (1.0 - Math.exp(-(up - 4.0) / 8.0));
      return (float) (floor + by * much * shallow(floor));
   }
}
