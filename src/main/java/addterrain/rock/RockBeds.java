package addterrain.rock;

import addterrain.arches.ArchNoise;

/**
 * What lies where in bare rock: beds of uneven thickness that dip gently one way or another and are bent a little, here and there a thin
 * marked one, now and then a steep vein through them all. By place alone: the same whoever asks.
 */
public final class RockBeds {
   /** The land's own rock, a lighter and a darker bed, a thin one that stands out, a vein. */
   public enum Bed { OWN, LIGHT, DARK, MARK, VEIN }

   private final long seed;

   /** How strongly the beds show: 1 as they come, 0 not at all. */
   private final double strength;

   public RockBeds(long seed) {
      this(seed, 1.0);
   }

   public RockBeds(long seed, double strength) {
      this.strength = strength;
      this.seed = seed ^ 0xBED5L;
   }

   /** A block's height among the beds: they dip by up to one block in seven, and roll. */
   double level(int x, int y, int z) {
      return y + 34.0 * ArchNoise.noise(this.seed + 1, x / 330.0, z / 330.0, 0.3) + 4.0 * ArchNoise.noise(this.seed + 2, x / 70.0, z / 70.0, 0.7);
   }

   /** The bed at a block; hollow: how much the face draws back there, as in a gully (blocks; below 0 where it stands out). */
   public Bed at(int x, int y, int z, double hollow) {
      if (this.strength <= 0.0) {
         return Bed.OWN;
      }
      double s = this.level(x, y, z);
      double crack = ArchNoise.noise(this.seed + 3, x / 9.0, z / 9.0, y / 9.0);
      if (this.vein(x + 2.0 * crack, y, z + 2.0 * crack)) {
         return Bed.VEIN;
      }
      s += 0.6 * crack;
      double thin = ArchNoise.noise(this.seed + 4, s / 7.5, x / 260.0, z / 260.0);
      if (Math.abs(thin - 0.3) < 0.02 * this.strength) {
         return Bed.MARK;
      }
      // (a gully is wet and dark, a rib dry and pale)
      double bed = ArchNoise.noise(this.seed + 5, s / 6.0, x / 340.0, z / 340.0) + 0.5 * ArchNoise.noise(this.seed + 6, s / 3.4, x / 260.0, z / 260.0)
         - 0.06 * Math.max(-1.0, Math.min(3.0, hollow)) + 0.05 * crack;
      return bed > 0.22 / this.strength ? Bed.LIGHT : bed < -0.24 / this.strength ? Bed.DARK : Bed.OWN;
   }

   /** How overgrown rock is at a block (about -0.5 to 0.5): patches a few blocks across. */
   double grown(int x, int y, int z) {
      return ArchNoise.noise(this.seed + 9, x / 5.5, z / 5.5, y / 3.5) + 0.35 * ArchNoise.noise(this.seed + 10, x / 2.3, z / 2.3, y / 2.3);
   }

   /** Steep thin sheets some way apart, in some regions alone. */
   private boolean vein(double x, double y, double z) {
      if (ArchNoise.noise(this.seed + 7, x / 150.0, z / 150.0, 0.5) < 0.04) {
         return false;
      }
      double sheet = ArchNoise.noise(this.seed + 8, (x + 0.35 * y) / 38.0, (z - 0.25 * y) / 38.0, y / 160.0);
      // (they swell and pinch out along the way, and start again further on)
      double wide = 0.3 + 2.2 * ArchNoise.noise(this.seed + 11, x / 13.0, z / 13.0, y / 11.0);
      return Math.abs(sheet) < 0.018 * this.strength * Math.min(1.0, wide);
   }
}
