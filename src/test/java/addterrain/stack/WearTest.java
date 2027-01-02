package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What rain and rivulets wear out of steep coasts (the user, world 63, 98276 514 and 94876 2664: smooth curtains of rock with a straight top edge). */
class WearTest {
   private final Wear wear = new Wear(77L);

   /** A coast along z, the land west of x = 0: a wall 24 high, or a slope of 45 degrees up to 40; then level country. */
   private static double land(boolean wall, double in) {
      return in <= 0.0 ? 0.5 : wall ? Math.min(24.0, 1.0 + 9.0 * in) : Math.min(40.0, 1.0 + in);
   }

   private double worn(boolean wall, double in, double z) {
      return this.wear.apply(land(wall, in), 1.0, in, 0.0, z, -in, z, 1.0);
   }

   @Test
   @DisplayName("The brow is broken by gullies here and whole there, along walls and along slopes")
   void brokenBrow() {
      for (boolean wall : new boolean[] {true, false}) {
         int cut = 0, whole = 0, n = 0, gullies = 0;
         boolean was = false;
         double at = wall ? 8.0 : 34.0;
         for (int z = 0; z < 24000; z++, n++) {
            double share = this.worn(wall, at, z) / land(wall, at);
            cut += share < 0.8 ? 1 : 0;
            whole += share > 0.9 ? 1 : 0;
            gullies += share < 0.8 && !was ? 1 : 0;
            was = share < 0.8;
         }
         System.out.printf("WEAR %s: cut %d whole %d of %d, a gully every %d blocks, %d wide%n", wall ? "wall" : "slope", cut, whole, n, n / Math.max(1, gullies), cut / Math.max(1, gullies));
         assertTrue(cut * 100 > n * 12 && cut * 100 < n * 62, "cut " + cut + " of " + n);
         assertTrue(whole * 100 > n * 15, "whole " + whole + " of " + n);
         assertTrue(n / gullies > 14 && n / gullies < 60, "a gully every " + n / gullies);
         assertTrue(cut / gullies >= 5, "slits " + cut / gullies + " wide");
      }
   }

   @Test
   @DisplayName("Land is never raised, never worn under the foot, level country farther in is left alone")
   void onlyWorn() {
      for (boolean wall : new boolean[] {true, false}) {
         for (int z = 0; z < 4000; z += 3) {
            for (int in = 1; in < 120; in++) {
               double h = land(wall, in), to = this.worn(wall, in, z);
               assertTrue(to <= h && to >= Math.min(h, 1.0), "from " + h + " to " + to + " at " + in + " " + z);
               assertTrue(in < 80 || to == h, "inland changed at " + in + " " + z);
            }
         }
      }
      // (gentle land by the sea stays as it is)
      for (int in = 1; in < 120; in++) {
         assertEquals(1.0 + 0.25 * in, this.wear.apply(1.0 + 0.25 * in, 1.0, in, 0.0, 5.0 * in, -in, 5.0 * in, 1.0));
      }
   }

   @Test
   @DisplayName("No pits: a gully falls all the way to the sea, and no post or fin stands between two")
   void gulliesFall() {
      int pits = 0, fins = 0, n = 0;
      for (int z = 0; z < 12000; z++) {
         for (int in = 3; in < 70; in++, n++) {
            double h = this.worn(false, in, z), side = Math.max(this.worn(false, in, z - 2), this.worn(false, in, z + 2));
            pits += h < this.worn(false, in - 2, z) - 1.6 ? 1 : 0;
            fins += h > side + 5.0 ? 1 : 0;
         }
      }
      System.out.printf("WEAR pits %d fins %d of %d%n", pits, fins, n);
      assertTrue(pits * 500 < n, "pits " + pits + " of " + n);
      assertTrue(fins * 2000 < n, "fins " + fins + " of " + n);
   }

   @Test
   @DisplayName("Much 0 leaves the land as it is")
   void none() {
      assertEquals(24.0, this.wear.apply(24.0, 1.0, 8.0, 0.0, 40.0, -8.0, 40.0, 0.0));
   }

   @Test
   @DisplayName("No long stretch of a cliff is left smooth (world 63, 98250 500: gullies of a fifth of its height at most over 100 blocks)")
   void noneLeftSmooth() {
      Wear wear = new Wear(7L);
      int smooth = 0, all = 0;
      for (int k = 0; k < 800; k++) {
         double most = 0.0;
         for (int a = 0; a < 100; a++) {
            most = Math.max(most, wear.gully(700.0 * (k % 40) + a, 700.0 * (k / 40)));
         }
         all++;
         smooth += most < 0.35 ? 1 : 0;
      }
      assertTrue(smooth < 0.04 * all, smooth + " of " + all + " stretches of 100 blocks");
   }
}
