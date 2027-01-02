package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The dunes behind broad beaches (the user, 2027-01-02: dunes, tide pools and chalk cliffs to finish the coast). */
class DunesTest {
   /** A flat low coast, its shore at x = 0, the land west of it. */
   private static float land(double x, double z) {
      return (float) (x < 0 ? Math.min(3.0, 0.6 - 0.02 * x) : -0.3 * x);
   }

   private static final Shore SHORE = new Shore(DunesTest::land, (x, z) -> 0.0);
   private final Beaches beaches = new Beaches(31L, DunesTest::land, SHORE, (x, z) -> -1.0);

   private float at(int x, int z) {
      float raw = land(x, z);
      return this.beaches.apply(raw, raw, x, z);
   }

   private boolean broad(int z) {
      return this.beaches.broad(-20, z) > 30.0 && this.beaches.broad(-45, z) > 30.0;
   }

   @Test
   @DisplayName("Some broad beaches have dunes three blocks and more high behind them, others lie flat")
   void someHaveThem() {
      int n = 0, high = 0, flat = 0;
      for (int z = 0; z < 120000; z += 24) {
         if (!this.broad(z)) {
            continue;
         }
         double most = 0.0;
         for (int x = -60; x < 0; x++) {
            most = Math.max(most, this.at(x, z) - land(x, z));
         }
         n++;
         high += most > 3.0 ? 1 : 0;
         flat += most < 0.5 ? 1 : 0;
      }
      System.out.printf("DUNES %d rows of broad beach: %d with dunes, %d flat%n", n, high, flat);
      assertTrue(n > 200, "rows " + n);
      assertTrue(high > 0.2 * n && high < 0.6 * n, high + " with dunes of " + n);
      assertTrue(flat > 0.3 * n, flat + " flat of " + n);
   }

   @Test
   @DisplayName("They run along the shore, are nowhere steeper than one in one, and leave the beach by the water and the land behind as they are")
   void ridges() {
      double across = 0, along = 0, steepest = 0;
      String where = "";
      int n = 0;
      for (int z = 0; z < 120000; z += 5) {
         if (!this.broad(z)) {
            continue;
         }
         for (int x = -62; x < 0; x++) {
            double h = this.at(x, z) - land(x, z);
            if (x > -9 || x < -61) {
               assertTrue(h < 0.3, h + " at " + x + " " + z);
            }
            if (h < 1.0) {
               continue;
            }
            double a = Math.abs(this.at(x + 1, z) - this.at(x, z)), b = Math.abs(this.at(x, z + 1) - this.at(x, z));
            if (Math.max(a, b) > steepest) {
               steepest = Math.max(a, b);
               where = x + " " + z + ": " + a + " " + b;
            }
            across += a;
            along += b;
            n++;
         }
      }
      System.out.printf("DUNES %d places: %.2f a block across, %.2f along%n", n, across / n, along / n);
      System.out.println("DUNES steepest at " + where);
      assertTrue(steepest < 1.1, "steep at " + where);
      assertTrue(n > 1000 && across > 1.8 * along, across / n + " across, " + along / n + " along");
   }

   @Test
   @DisplayName("The front of the first dune is sand, those behind are half grown over")
   void grownOver() {
      int front = 0, bare = 0, back = 0, sand = 0;
      for (int z = 0; z < 120000; z += 7) {
         if (!this.broad(z)) {
            continue;
         }
         int first = 0;
         for (int x = -10; x > -60; x--) {
            float h = this.at(x, z);
            boolean s = !Double.isNaN(this.beaches.sand(x, z, Math.round(h)));
            if (h - land(x, z) > 2.0 && first == 0) {
               first = x;
            }
            if (first != 0 && x > first - 4) {
               front++;
               bare += s ? 1 : 0;
            } else if (first != 0 && x < first - 14 && h - land(x, z) > 1.0) {
               back++;
               sand += s ? 1 : 0;
            }
         }
      }
      System.out.printf("DUNES front %d, %d sand; back %d, %d sand%n", front, bare, back, sand);
      assertTrue(front > 500 && bare > 0.85 * front, bare + " of " + front);
      assertTrue(back > 500 && sand > 0.25 * back && sand < 0.75 * back, sand + " of " + back);
   }

   @Test
   @DisplayName("Off a shore that is not broad next to nothing is raised")
   void onlyBroad() {
      for (int z = 0; z < 60000; z += 11) {
         boolean none = true;
         for (int x = -64; x < 0; x += 4) {
            none &= this.beaches.broad(x, z) == 0.0;
         }
         for (int x = -60; x < 0 && none; x += 3) {
            assertEquals(0.0, Math.max(0.0, this.at(x, z) - land(x, z)), 0.9, x + " " + z);
         }
      }
   }

   @Test
   @DisplayName("No little heaps: where a beach is not sweeping it lies flat, and dunes are five blocks and more high (the user, world 67, 102539 125 17680)")
   void noLittleHeaps() {
      int little = 0, rows = 0, big = 0, dunes = 0;
      for (int z = 0; z < 120000; z += 12) {
         if (this.beaches.broad(-20, z) < 8.0) {
            continue;
         }
         rows++;
         double most = 0.0, heap = 0.0;
         for (int x = -60; x < -4; x++) {
            most = Math.max(most, this.at(x, z) - land(x, z));
            heap = Math.max(heap, this.beaches.strandHeaps(-x, x, z));
         }
         little += heap > 0.9 ? 1 : 0;
         dunes += most > 1.5 ? 1 : 0;
         big += most > 4.5 ? 1 : 0;
      }
      System.out.printf("DUNES %d rows of beach, %d with little heaps, %d with dunes, %d big%n", rows, little, dunes, big);
      assertEquals(0, little);
      assertTrue(big > 0.6 * dunes, big + " big of " + dunes);
   }
}
