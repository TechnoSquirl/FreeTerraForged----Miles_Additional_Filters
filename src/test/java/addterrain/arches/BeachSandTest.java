package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** How sand lies on a beach. */
class BeachSandTest {
   /** A beach along z with a step of two blocks at x = 8, a wall behind it from x = 2 on, the water from x = 14. */
   private static int shore(int x, int z) {
      return x <= 2 ? 90 : x <= 8 ? 65 : x <= 13 ? 63 : 62;
   }

   @Test
   @DisplayName("No line of stones along a beach's steps: they are sand, and slump to single blocks; the wall's foot is rock (world 59, 108837 -393)")
   void noStoneLines() {
      BeachSand lies = new BeachSand(0, 0, BeachSandTest::shore);
      for (int z = 0; z < 16; z++) {
         for (int x = 3; x < 16; x++) {
            assertTrue(!lies.rock(x, z, shore(x, z)), "rock at " + x + " " + z);
            if (x < 15) {
               int a = shore(x, z) - lies.slumped(x, z), b = shore(x + 1, z) - lies.slumped(x + 1, z);
               assertTrue(Math.abs(a - b) <= 1, "a step of " + (a - b) + " at " + x + " " + z);
            }
         }
      }
      // where the wall begins, its sand two blocks lower
      assertTrue(new BeachSand(0, 0, (x, z) -> x <= 2 ? 90 : x == 3 ? 67 : 63).rock(3, 5, 63));
   }

   @Test
   @DisplayName("No single blocks of sand stand up out of a beach, nor in a row along its wall's foot; a low dune stays")
   void noLoneBumps() {
      ArchFill.Ground beach = (x, z) -> x <= 2 ? 90 : (x == 3 && z % 2 == 0 || x == 9 && z == 7) ? 66 : x >= 11 && x <= 13 && z >= 4 && z <= 8 ? 66 : 65;
      BeachSand lies = new BeachSand(0, 0, beach);
      for (int z = 0; z < 16; z++) {
         for (int x = 3; x < 11; x++) {
            assertEquals(65, beach.top(x, z) - lies.slumped(x, z), "a bump at " + x + " " + z);
         }
      }
      assertEquals(66, beach.top(12, 6) - lies.slumped(12, 6));
   }

   @Test
   @DisplayName("The brink of a real drop is rock and stays as high as it is; land not known is no wall; the same from both chunks")
   void brinks() {
      ArchFill.Ground drop = (x, z) -> x <= 8 ? 64 : 55;
      BeachSand lies = new BeachSand(0, 0, drop);
      assertTrue(lies.rock(8, 4, 64));
      assertEquals(0, lies.slumped(8, 4));
      assertTrue(!lies.rock(7, 4, 64));
      assertTrue(!new BeachSand(0, 0, (x, z) -> x > 15 ? 4096 : 66).rock(15, 4, 63));
      ArchFill.Ground steps = (x, z) -> 70 - Math.floorDiv(x + z, 5) * 2;
      for (int cx = -2; cx < 2; cx++) {
         BeachSand a = new BeachSand(cx * 16, 0, steps), b = new BeachSand(cx * 16 + 16, 0, steps);
         for (int z = 0; z < 16; z++) {
            int l = steps.top(cx * 16 + 15, z) - a.slumped(cx * 16 + 15, z), r = steps.top(cx * 16 + 16, z) - b.slumped(cx * 16 + 16, z);
            assertTrue(Math.abs(l - r) <= 1, "a step at the chunks' edge: " + l + " " + r);
         }
      }
   }

   @Test
   @DisplayName("A beach running in under an overhanging cliff lies as it does before it: no line of rock or water under the cliff's edge (world 61, 106338 -1300)")
   void underOverhang() {
      // the finished land's top is the cliff's from x = 7 on, its floor the beach
      ArchFill.Ground top = (x, z) -> x <= 6 ? 62 : x == 7 ? 65 : x == 8 ? 67 : 75;
      BeachSand lies = new BeachSand(0, 0, BeachSand.shore(top, (x, z) -> 62));
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            assertTrue(!lies.rock(x, z, 62), "rock at " + x + " " + z);
            assertEquals(0, lies.slumped(x, z), "sand taken away at " + x + " " + z);
         }
      }
      // where the floor is not known the land's top counts
      assertEquals(75, BeachSand.shore(top, (x, z) -> Integer.MIN_VALUE).top(12, 3));
   }

   @Test
   @DisplayName("No ridge of sand one block wide, straight or aslant; the same from both chunks (world 61, 106330 -1303)")
   void noRidges() {
      for (ArchFill.Ground ridge : new ArchFill.Ground[] {(x, z) -> x == 15 ? 63 : 62, (x, z) -> z == 6 ? 64 : 62, (x, z) -> x + 2 * z == 20 || x + 2 * z == 21 ? 63 : 62}) {
         for (int cx = 0; cx <= 16; cx += 16) {
            BeachSand lies = new BeachSand(cx, 0, ridge);
            for (int z = 0; z < 16; z++) {
               for (int x = cx; x < cx + 16; x++) {
                  assertEquals(62, ridge.top(x, z) - lies.slumped(x, z), "a ridge at " + x + " " + z);
               }
            }
         }
      }
      // a bank broader than that stays
      ArchFill.Ground bank = (x, z) -> x >= 5 && x <= 7 ? 63 : 62;
      assertEquals(0, new BeachSand(0, 0, bank).slumped(6, 6));
      assertEquals(0, new BeachSand(0, 0, bank).slumped(5, 6));
   }
}
