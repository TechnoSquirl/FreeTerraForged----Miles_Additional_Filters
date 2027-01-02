package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** How a shore's bare rock goes over into the sand beside it (the user, world 67: "these should bleed into the actual coast some and dither, not have the border around"). */
class ShoreBlendTest {
   private static ShoreBlend of(int cx, int cz, ArchFill.Ground ground, ShoreBlend.Bare bare) {
      return new ShoreBlend(5L, cx * 16, cz * 16, ground, bare);
   }

   @Test
   @DisplayName("Over some twenty blocks the rock gives way to sand, in patches and single blocks; far in all is rock, far out all sand")
   void dithers() {
      int[] rock = new int[64];
      int n = 0, changes = 0;
      for (int cz = 0; cz < 24; cz++) {
         for (int cx = -2; cx < 2; cx++) {
            ShoreBlend b = of(cx, cz, (x, z) -> 58, (x, z, y) -> x < 0);
            for (int z = 0; z < 16; z++) {
               for (int x = 0; x < 16; x++) {
                  rock[cx * 16 + x + 32] += b.rock(cx * 16 + x, cz * 16 + z) ? 1 : 0;
               }
            }
         }
         n += 16;
      }
      StringBuilder s = new StringBuilder();
      for (int x = -16; x < 16; x++) {
         s.append(Math.round(100.0 * rock[x + 32] / n)).append(' ');
         if (x > -16) {
            changes += Math.abs(rock[x + 32] - rock[x + 31]) > 0.22 * n ? 1 : 0;
         }
      }
      System.out.println("BLEND % rock across the edge: " + s);
      assertEquals(n, rock[32 - 16]);
      assertEquals(0, rock[32 + 15]);
      assertEquals(0, changes, "an edge to be seen: " + s);
      for (int x : new int[] {-5, 4}) {
         assertTrue(rock[x + 32] > 0.08 * n && rock[x + 32] < 0.92 * n, "nothing mixed at " + x + ": " + s);
      }
   }

   @Test
   @DisplayName("The same from both chunks, and where the land next door is not known nearly the same")
   void noSeam() {
      ShoreBlend.Bare bare = (x, z, y) -> x + z < 20;
      int differ = 0;
      for (int cz = -2; cz < 3; cz++) {
         ShoreBlend all = of(0, cz, (x, z) -> 58, bare);
         ShoreBlend alone = of(0, cz, (x, z) -> x >> 4 == 0 ? 58 : 4096, bare);
         for (int k = 0; k < 256; k++) {
            differ += all.rock(k & 15, cz * 16 + (k >> 4)) != alone.rock(k & 15, cz * 16 + (k >> 4)) ? 1 : 0;
         }
      }
      assertEquals(0, differ);
   }

   @Test
   @DisplayName("Rock that stands up out of the sand stays rock all over: no cap of sand on a ridge, and no sand on a step")
   void ridgesStayBare() {
      // a ridge four wide, three high
      ArchFill.Ground ridge = (x, z) -> x >= 6 && x < 10 ? 61 : 58;
      ShoreBlend b = of(0, 0, ridge, (x, z, y) -> x >= 6 && x < 10);
      for (int z = 0; z < 16; z++) {
         for (int x = 6; x < 10; x++) {
            assertTrue(b.rock(x, z), "sand on the ridge at " + x + " " + z);
         }
      }
   }

   @Test
   @DisplayName("Nothing bare near: nothing to do")
   void none() {
      assertTrue(of(0, 0, (x, z) -> 58, (x, z, y) -> false).none());
      assertTrue(!of(0, 0, (x, z) -> 58, (x, z, y) -> x > 20).none());
   }
}
