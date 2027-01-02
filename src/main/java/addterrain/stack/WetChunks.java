package addterrain.stack;

import java.util.function.IntPredicate;

/**
 * Where water stands on FreeTerraForged's raw land, a bit for each column, kept for far more chunks than its own cache keeps whole: every
 * tile asks 28 by 28 chunks for it, most of them asked before by the tiles round it, and working a raw chunk out again costs milliseconds.
 */
final class WetChunks {
   /** Works a chunk out: whether each of its 256 columns (z * 16 + x) is wet. */
   interface Made {
      IntPredicate chunk(int cx, int cz);
   }

   private static final int KEPT = 1 << 16;
   private final Made made;
   private final Store<long[]> kept = new Store<>(KEPT);

   WetChunks(Made made) {
      this.made = made;
   }

   void clear() {
      this.kept.clear();
   }

   long[] at(int cx, int cz) {
      long[] bits = this.kept.get(Keys.of(cx, cz));
      return bits != null ? bits : this.put(cx, cz, this.made.chunk(cx, cz));
   }

   /** Writes a chunk down that was worked out anyway. */
   long[] put(int cx, int cz, IntPredicate wet) {
      long[] bits = new long[4];
      for (int i = 0; i < 256; i++) {
         if (wet.test(i)) {
            bits[i >> 6] |= 1L << i;
         }
      }
      this.kept.put(Keys.of(cx, cz), bits);
      return bits;
   }

   boolean has(int cx, int cz) {
      return this.kept.get(Keys.of(cx, cz)) != null;
   }

   static boolean wet(long[] bits, int i) {
      return (bits[i >> 6] >>> i & 1L) != 0L;
   }
}
