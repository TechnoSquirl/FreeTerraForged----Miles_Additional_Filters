package addterrain.rock;

import addterrain.arches.ArchNoise;

/** The coasts whose rock is chalk: some stretches in mild country. Their cliffs are white, with level broken lines of dark flint and some greyer beds of marl. */
public final class Chalk {
   /** White chalk, a greyer bed of marl, a nodule of flint. */
   public enum Part { WHITE, MARL, FLINT }

   /** How warm a place is (-1 frozen, 1 hot). */
   public interface Warmth {
      float at(double x, double z);
   }

   private static final double APART = 6.0;
   private final long seed;
   private final Warmth warmth;

   public Chalk(long seed, Warmth warmth) {
      this.seed = seed ^ 0xC4A1CL;
      this.warmth = warmth;
   }

   /** How much of chalk a place is (0 to 1). */
   public double much(double x, double z) {
      double much = ArchNoise.smoothstep(0.29, 0.36, ArchNoise.noise(this.seed, x / 1100.0, z / 1100.0, 0.3) + 0.03 * ArchNoise.noise(this.seed + 1, x / 130.0, z / 130.0, 0.5));
      if (much <= 0.0) {
         return 0.0;
      }
      float warm = this.warmth.at(x, z);
      return much * ArchNoise.smoothstep(0.55, 0.4, warm) * ArchNoise.smoothstep(-0.75, -0.6, warm);
   }

   /** Whether a column is chalk: along the edge of its country column by column, more and more. */
   public boolean is(int x, int z, double share) {
      return share > 0.0 && ArchNoise.smoothstep(0.3, 0.7, share * this.much(x, z)) > ArchNoise.unit(this.seed + 2, x, z);
   }

   /** What a block of it is; hollow: as for RockBeds.at. */
   public Part at(RockBeds beds, int x, int y, int z, double hollow) {
      double s = beds.level(x, y, z), line = Math.floor(s / APART), off = s - line * APART - 2.0 * ArchNoise.unit(this.seed + 3, (long) line, 0);
      if (off >= 1.0 && off < 2.0 && ArchNoise.noise(this.seed + 4, x / 6.0, z / 6.0, line * 3.3) > 0.12) {
         return Part.FLINT;
      }
      double marl = ArchNoise.noise(this.seed + 5, s / 5.0, x / 300.0, z / 300.0) + 0.14 * ArchNoise.noise(this.seed + 6, x / 7.0, z / 7.0, y / 7.0) + 0.05 * Math.max(-1.0, Math.min(3.0, hollow));
      return marl > 0.36 ? Part.MARL : Part.WHITE;
   }
}
