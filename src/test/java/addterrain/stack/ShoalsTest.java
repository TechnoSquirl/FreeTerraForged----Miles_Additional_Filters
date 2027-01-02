package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Sand bars grown out of the sea floor along sandy coasts, no shapes laid on it (the user, world 60: "these should not be pasted in features but natural generation"). */
class ShoalsTest {
   /** A winding low coast along z, the sea floor six blocks under the water at once and 50 deep farther out. */
   private static float raw(double x, double z) {
      double s = x + 70.0 * Math.sin(z / 260.0) + 25.0 * Math.sin(z / 83.0);
      return (float) (s < 0.0 ? Math.min(12.0, 0.9 - 0.03 * s) : Math.max(-50.0, -6.0 - 0.25 * s));
   }

   private final Shore shore = new Shore(ShoalsTest::raw, (x, z) -> 0.0);
   private final Shoals shoals = new Shoals(77L, this.shore);

   private float floor(double x, double z) {
      return Math.max(raw(x, z), (float) this.shoals.sand(x, z));
   }

   @Test
   @DisplayName("Along some of the coast sand stands out of the water off it, in patches of every breadth, low, and never raised on land")
   void inPatches() {
      int rows = 0, with = 0;
      double high = 0.0;
      java.util.List<Integer> breadths = new java.util.ArrayList<>();
      for (int z = 0; z < 60000; z += 20) {
         int run = 0, most = 0;
         for (int x = -130; x < 260; x++) {
            double h = raw(x, z) > 0.0F ? -99.0 : this.shoals.sand(x, z);
            run = h > 0.0 ? run + 1 : 0;
            most = Math.max(most, run);
            high = Math.max(high, h);
         }
         rows++;
         if (most > 0) {
            with++;
            breadths.add(most);
         }
      }
      breadths.sort(null);
      int a = breadths.get(breadths.size() / 10), m = breadths.get(breadths.size() / 2), b = breadths.get(breadths.size() * 9 / 10);
      System.out.printf("shoals: dry sand in %d of %d rows, breadth %d %d %d, highest %.1f%n", with, rows, a, m, b, high);
      assertTrue(with * 100 > rows * 4 && with * 100 < rows * 25, with + " of " + rows);
      assertTrue(b >= 4 * a && b >= 16 && b <= 80, "breadths " + a + " " + m + " " + b);
      assertTrue(high < 4.5, "high " + high);
   }

   @Test
   @DisplayName("Everywhere a slope down to the deep: no wall where the sand ends (world 60, 115594 -2812)")
   void slopes() {
      int places = 0, walls = 0;
      double worst = 0.0;
      for (int z = 0; z < 16000; z += 5) {
         for (int x = -130; x < 340; x++) {
            if (raw(x, z) > 0.0F || raw(x + 1, z) > 0.0F || raw(x, z + 1) > 0.0F) {
               continue;
            }
            float h = this.floor(x, z);
            if (h > raw(x, z) || this.floor(x + 1, z) > raw(x + 1, z)) {
               places++;
               double step = Math.max(Math.abs(h - this.floor(x + 1, z)) - Math.abs(raw(x, z) - raw(x + 1, z)), Math.abs(h - this.floor(x, z + 1)) - Math.abs(raw(x, z) - raw(x, z + 1)));
               walls += step > 2.0 ? 1 : 0;
               worst = Math.max(worst, step);
            }
         }
      }
      System.out.printf("shoals: %d places, %d steps over 2, the worst %.1f%n", places, walls, worst);
      assertTrue(places > 50000);
      assertEquals(0, walls, "walls, the worst " + worst);
   }

   @Test
   @DisplayName("Where it meets the beach it stands no higher than that")
   void joinsTheBeach() {
      for (int z = 0; z < 30000; z += 3) {
         for (int x = -130; x < 130; x++) {
            if (raw(x, z) <= 0.0F && raw(x - 1, z) > 0.0F) {
               assertTrue(this.shoals.sand(x, z) < 1.1, "at " + x + " " + z + ": " + this.shoals.sand(x, z));
            }
         }
      }
   }
}
