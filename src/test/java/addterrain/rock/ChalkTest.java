package addterrain.rock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Which coasts are chalk (the user, 2027-01-02: white chalk cliffs along some coasts). */
class ChalkTest {
   private final Chalk chalk = new Chalk(77L, (x, z) -> 0.0F);

   @Test
   @DisplayName("Chalk country is some of the coasts, in stretches hundreds of blocks long")
   void stretches() {
      int in = 0, n = 0, turns = 0;
      boolean was = false;
      for (int z = 0; z < 400000; z += 20, n++) {
         boolean is = this.chalk.much(500.0, z) > 0.5;
         in += is ? 1 : 0;
         turns += is != was ? 1 : 0;
         was = is;
      }
      double share = in / (double) n, stretch = 40.0 * in / Math.max(1, turns);
      System.out.printf("CHALK %.1f%% of a line, %.0f blocks a stretch%n", 100 * share, stretch);
      assertTrue(share > 0.08 && share < 0.25, "share " + share);
      assertTrue(stretch > 250.0, "stretch " + stretch);
   }

   @Test
   @DisplayName("None in hot or frozen country")
   void mildAlone() {
      Chalk hot = new Chalk(77L, (x, z) -> 0.7F), frozen = new Chalk(77L, (x, z) -> -0.85F);
      for (int z = 0; z < 100000; z += 50) {
         assertEquals(0.0, hot.much(0.0, z));
         assertEquals(0.0, frozen.much(0.0, z));
      }
   }

   @Test
   @DisplayName("Mostly white, with a little flint in thin broken lines that lie level")
   void white() {
      RockBeds beds = new RockBeds(3L);
      int[] of = new int[Chalk.Part.values().length];
      int n = 0, along = 0, up = 0;
      for (int x = 0; x < 300; x++) {
         for (int y = 60; y < 110; y++, n++) {
            Chalk.Part p = this.chalk.at(beds, x, y, 7, 0.0);
            of[p.ordinal()]++;
            if (p == Chalk.Part.FLINT) {
               along += this.chalk.at(beds, x + 1, y, 7, 0.0) == Chalk.Part.FLINT ? 1 : 0;
               up += this.chalk.at(beds, x, y + 1, 7, 0.0) == Chalk.Part.FLINT ? 1 : 0;
            }
         }
      }
      double white = of[Chalk.Part.WHITE.ordinal()] / (double) n, flint = of[Chalk.Part.FLINT.ordinal()] / (double) n;
      System.out.printf("CHALK %.0f%% white, %.1f%% flint, %d beside, %d over%n", 100 * white, 100 * flint, along, up);
      assertTrue(white > 0.78, "white " + white);
      assertTrue(flint > 0.008 && flint < 0.06, "flint " + flint);
      assertTrue(along > 3 * up, along + " beside, " + up + " over");
   }
}
