package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Where water stands is asked of 784 chunks for every tile, most of them asked before: each is worked out once (world 60: twelve times over). */
class WetChunksTest {
   private static boolean wet(int x, int z) {
      return (x * 31 + z * 17 & 7) == 0;
   }

   @Test
   @DisplayName("A chunk seen once is not worked out again, and reads back as it was")
   void onceOnly() {
      AtomicInteger made = new AtomicInteger();
      WetChunks.Made raw = (cx, cz) -> {
         made.incrementAndGet();
         boolean[] w = new boolean[256];
         for (int i = 0; i < 256; i++) {
            w[i] = wet(cx * 16 + (i & 15), cz * 16 + (i >> 4));
         }
         return i -> w[i];
      };
      WetChunks wet = new WetChunks(raw);
      // four tiles beside each other, 28 by 28 chunks each, 16 apart
      for (int t = 0; t < 4; t++) {
         int x0 = (t & 1) * 16 - 6, z0 = (t >> 1) * 16 - 6;
         for (int cz = z0; cz < z0 + 28; cz++) {
            for (int cx = x0; cx < x0 + 28; cx++) {
               long[] bits = wet.at(cx, cz);
               for (int i = 0; i < 256; i++) {
                  assertEquals(wet(cx * 16 + (i & 15), cz * 16 + (i >> 4)), WetChunks.wet(bits, i));
               }
            }
         }
      }
      assertEquals(44 * 44, made.get());
   }
}
