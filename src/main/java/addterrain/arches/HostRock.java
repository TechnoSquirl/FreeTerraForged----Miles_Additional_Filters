package addterrain.arches;

import java.util.function.Predicate;

/** Which rock stands for soil that is bared, or for a block fallen from a cliff: the rock beside it, not a bed far under it. */
final class HostRock {
   /** How far round it is looked for, and how far down (blocks). */
   private static final int ROUND = 6, DOWN = 60, CLOSE = 10;

   interface Blocks<T> {
      T at(int x, int y, int z);
   }

   private HostRock() {
   }

   /** The rock for level ground bared at (x, y, z): the first bed close under it (so the next chunk finds the same), else as at(). */
   static <T> T under(Blocks<T> blocks, Predicate<T> rock, int x0, int z0, int x, int y, int z, T none) {
      for (int k = 1; k <= CLOSE; k++) {
         T t = blocks.at(x, y - k, z);
         if (rock.test(t)) {
            return t;
         }
      }
      return at(blocks, rock, x0, z0, x, y, z, 0, none);
   }

   /**
    * The rock for the block at (x, y, z), looked for in the chunk whose first block is (x0, z0) alone: on its own level beside it, the
    * nearest first, then up to up blocks higher (a face over a floor), then under it; else the given one.
    */
   static <T> T at(Blocks<T> blocks, Predicate<T> rock, int x0, int z0, int x, int y, int z, int up, T none) {
      for (int r = 0; r <= ROUND; r++) {
         for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
               int qx = x + dx, qz = z + dz;
               if (Math.max(Math.abs(dx), Math.abs(dz)) != r || qx < x0 || qx > x0 + 15 || qz < z0 || qz > z0 + 15) {
                  continue;
               }
               for (int k = up; k >= 0; k--) {
                  T t = r == 0 && k == 0 ? null : blocks.at(qx, y + k, qz);
                  if (t != null && rock.test(t)) {
                     return t;
                  }
               }
            }
         }
      }
      for (int k = 1; k < DOWN; k++) {
         T t = blocks.at(x, y - k, z);
         if (rock.test(t)) {
            return t;
         }
      }
      return none;
   }
}
