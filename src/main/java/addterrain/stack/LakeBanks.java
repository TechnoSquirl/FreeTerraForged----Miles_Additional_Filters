package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * The land round the lakes that lie in hollows FreeTerraForged cut into high country by the sea: he ends the land in a wall there, as at the
 * sea's shore (world 67, 108212 10754). Here it falls to the water in a slope, gentler on some sides and steeper on others.
 */
final class LakeBanks {
   /** How far from a lake the land is as it was (blocks). */
   static final double FAR = 150.0;

   private LakeBanks() {
   }

   /** The land (h, blocks over the water) so far from a lake's shore (d): never raised. */
   static float apply(float h, double d, double x, double z) {
      if (d >= FAR || h <= 1.0F) {
         return h;
      }
      d = Math.max(0.0, d);
      d += ArchNoise.smoothstep(4.0, 40.0, d) * (9.0 * ArchNoise.noise(0x1A51L, x / 45.0, z / 45.0, 0.4) + 3.0 * ArchNoise.noise(0x1A52L, x / 15.0, z / 15.0, 0.1));
      double side = 1.0 + 0.55 * ArchNoise.noise(0x1A4EL, x / 150.0, z / 150.0, 0.3), rough = ArchNoise.noise(0x1A4FL, x / 26.0, z / 26.0, 0.6) + 0.4 * ArchNoise.noise(0x1A50L, x / 9.0, z / 9.0, 0.2);
      double most = 1.0 + side * (0.3 * d + 0.0052 * d * d) * (1.0 + 0.09 * rough);
      // (rounded where it meets the high land, and gone into the land as it was far off)
      double r = Math.min(14.0, 0.5 * h), t = Math.max(0.0, Math.min(1.0, 0.5 + 0.5 * (most - h) / r)), to = most + (h - most) * t - r * t * (1.0 - t);
      return (float) Math.min(h, Math.max(1.0, to + (h - to) * ArchNoise.smoothstep(90.0, FAR, d)));
   }
}
