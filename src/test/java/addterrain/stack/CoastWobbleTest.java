package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The control points wandering from place to place. */
class CoastWobbleTest {
   private static final float[] WORLD_62 = {0.1581F, 0.4691F, 0.7543F, 0.8505F, 1.0F}, WORLD_61 = {0.0443F, 0.0718F, 0.1246F, 0.1612F, 0.4650F};

   /** Where a point lies at a place: the measure that is made the point's. */
   private static double point(CoastWobble w, double x, double z, float p) {
      double lo = 0.0, hi = 1.0;
      for (int k = 0; k < 30; k++) {
         double mid = 0.5 * (lo + hi);
         if (w.at(x, z, (float) mid) < p) {
            lo = mid;
         } else {
            hi = mid;
         }
      }
      return 0.5 * (lo + hi);
   }

   @Test
   @DisplayName("Every point stays over the one before it and under the next, wherever one looks, and they do wander")
   void inOrder() {
      for (float[] points : new float[][] {WORLD_62, WORLD_61}) {
         CoastWobble w = new CoastWobble(42L, 1.0, points);
         double[] least = {9, 9, 9, 9, 9}, most = new double[5];
         for (int k = 0; k < 600; k++) {
            double x = k * 173.0, z = k * -391.0, before = 0.0;
            for (int i = 0; i < 5; i++) {
               double p = point(w, x, z, points[i]);
               assertTrue(p > before + 1.0E-3, "point " + i + " at " + p + " not over " + before);
               before = p;
               least[i] = Math.min(least[i], p);
               most[i] = Math.max(most[i], p);
            }
            assertEquals(points[4], before, 1.0E-4, "the inland's point stays");
         }
         for (int i = 0; i < 4; i++) {
            System.out.printf("wobble: point %.3f from %.3f to %.3f%n", points[i], least[i], most[i]);
            double room = Math.min(points[i] - (i == 0 ? 0.0F : points[i - 1]), points[i + 1] - points[i]);
            assertTrue(most[i] - least[i] > 0.5 * room, "point " + i + " hardly moves");
         }
      }
   }

   @Test
   @DisplayName("Nothing changes with the slider at 0, far out at sea and far inland; half way it wanders less; always smoothly")
   void still() {
      CoastWobble none = new CoastWobble(42L, 0.0, WORLD_62), half = new CoastWobble(42L, 0.5, WORLD_62), full = new CoastWobble(42L, 1.0, WORLD_62);
      double h = 0.0, f = 0.0;
      for (int k = 0; k < 4000; k++) {
         double x = k * 37.0, z = k * 11.0;
         float v = k % 100 / 100.0F;
         assertEquals(v, none.at(x, z, v));
         assertEquals(0.0F, full.at(x, z, 0.0F));
         assertEquals(1.4F, full.at(x, z, 1.4F));
         h += Math.abs(half.at(x, z, v) - v);
         f += Math.abs(full.at(x, z, v) - v);
         assertTrue(Math.abs(full.at(x + 1.0, z, v) - full.at(x, z, v)) < 0.004, "a jump at " + x);
         assertTrue(full.at(x, z, v + 0.01F) >= full.at(x, z, v), "turned round at " + x);
      }
      assertTrue(h > 0.25 * f && h < 0.75 * f, h + " of " + f);
   }

   @Test
   @DisplayName("The shoreline has bays and points of some ten blocks within each hundred along it, some stretches rugged and some nearly even (the user, world 67, 101997 19153: too smooth)")
   void rugged() {
      float[] points = {0.1924F, 0.3565F, 0.8625F, 0.9296F, 1.0F};
      CoastWobble w = new CoastWobble(42L, 0.5, points).rugged(0.00145);
      double step = 0.00145, shore = points[1] + 0.17 * (points[2] - points[1]), sum = 0.0;
      int n = 0, even = 0, rough = 0;
      for (int z0 = 0; z0 < 60000; z0 += 120) {
         double least = 1.0E9, most = -1.0E9;
         for (int z = z0; z < z0 + 100; z += 4) {
            int x = -600;
            while (x < 600 && w.at(x, z, (float) (shore + step * x)) < shore) {
               x++;
            }
            least = Math.min(least, x);
            most = Math.max(most, x);
         }
         n++;
         sum += most - least;
         even += most - least < 9 ? 1 : 0;
         rough += most - least > 18 ? 1 : 0;
      }
      System.out.printf("SHORELINE over 100 blocks: %.1f on average, %d of %d even, %d rugged%n", sum / n, even, n, rough);
      assertTrue(sum / n > 12.0 && sum / n < 40.0, sum / n + " on average");
      assertTrue(even * 12 > n && rough * 4 > n, even + " even, " + rough + " rugged of " + n);
   }
}
