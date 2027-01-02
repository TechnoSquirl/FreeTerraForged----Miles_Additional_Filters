package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The headlands' sliders: how often arches have two openings, and how far headlands reach out. */
class HeadlandSlidersTest {
   private static Headlands headlands(long seed, double doubles, double reach) {
      return HeadlandsTest.headlands(seed, new HeadlandsTest.Coast(0.6F)).amounts(1.0, 1.0, doubles, reach);
   }

   private static String told(Headland h) {
      return h + " " + h.length + " " + h.left + " " + h.right + " " + h.rootRaw + " " + Arrays.toString(h.openings) + Arrays.toString(h.stacks) + Arrays.toString(h.gap) + h.minX + " " + h.maxX + " " + h.minZ
         + " " + h.maxZ;
   }

   @Test
   @DisplayName("At 1 they are what they are without the sliders")
   void onesAreToday() {
      int n = 0;
      for (long seed = 1; seed < 4; seed++) {
         List<Headland> was = HeadlandsTest.all(HeadlandsTest.headlands(seed, new HeadlandsTest.Coast(0.6F)), -10000, 10000), is = HeadlandsTest.all(headlands(seed, 1.0, 1.0), -10000, 10000);
         assertEquals(was.stream().map(HeadlandSlidersTest::told).toList(), is.stream().map(HeadlandSlidersTest::told).toList());
         n += was.size();
      }
      assertTrue(n > 20, "headlands " + n);
   }

   @Test
   @DisplayName("Double arches: none at 0, most arches at 5, about as many arches as before")
   void doubleArches() {
      double[] by = {0.0, 1.0, 3.0, 5.0};
      int[] arches = new int[4], twos = new int[4];
      for (int k = 0; k < 4; k++) {
         for (long seed = 1; seed <= 12; seed++) {
            for (Headland h : HeadlandsTest.all(headlands(seed, by[k], 1.0), -20000, 20000)) {
               arches[k] += h.kind == Headland.Kind.ARCH ? 1 : 0;
               twos[k] += h.kind == Headland.Kind.ARCH && h.openings.length == 2 ? 1 : 0;
            }
         }
      }
      System.out.printf("SLIDER double arches 0 1 3 5: %s of %s arches%n", Arrays.toString(twos), Arrays.toString(arches));
      assertEquals(0, twos[0]);
      assertTrue(twos[2] > 1.7 * twos[1] && twos[3] > 1.2 * twos[2], Arrays.toString(twos));
      assertTrue(Math.abs(arches[3] - arches[1]) * 4 < arches[1] && Math.abs(arches[0] - arches[1]) * 4 < arches[1], "arches " + Arrays.toString(arches));
   }

   @Test
   @DisplayName("Headland length: shorter or longer, arches as well as bare ones, about as many; rock over every opening; none past what is looked for")
   void headlandLength() {
      double[] by = {0.5, 1.0, 1.5, 2.0}, open = new double[4], bare = new double[4];
      int[] opens = new int[4], bares = new int[4], thin = new int[4], all = new int[4];
      for (int k = 0; k < 4; k++) {
         for (long seed = 1; seed <= 12; seed++) {
            Headlands hl = headlands(seed, 1.0, by[k]);
            for (int gz = -100; gz <= 100; gz++) {
               for (int gx = -2; gx <= 1; gx++) {
                  for (Headland h : hl.square(gx, gz)) {
                     boolean holed = h.kind == Headland.Kind.ARCH || h.kind == Headland.Kind.CAVE || h.kind == Headland.Kind.BROKEN;
                     if (holed) {
                        open[k] += h.length;
                        opens[k]++;
                     } else {
                        bare[k] += h.length;
                        bares[k]++;
                     }
                     for (Headland.Opening o : h.openings) {
                        int[] p = h.at(o.u(), 0.0);
                        all[k]++;
                        if (h.seaY + h.height(p[0], p[1]) < o.apexY() + Headland.ROOF - 1) {
                           thin[k]++;
                        }
                        assertTrue(o.u() + o.halfWidth() < h.length, "an opening past its tip: " + o + " of " + h + " " + h.length);
                     }
                     int x0 = gx * Headlands.GRID, z0 = gz * Headlands.GRID;
                     double far = Math.max(Math.max(x0 - h.minX, h.maxX - x0 - Headlands.GRID), Math.max(z0 - h.minZ, h.maxZ - z0 - Headlands.GRID));
                     assertTrue(far < Headlands.REACH, h + " reaches " + far);
                  }
               }
            }
         }
         open[k] /= opens[k];
         bare[k] /= bares[k];
      }
      System.out.printf("SLIDER thin rock over openings %s of %s%n", Arrays.toString(thin), Arrays.toString(all));
      assertTrue(Arrays.stream(thin).max().getAsInt() <= 2, "too little rock over openings " + Arrays.toString(thin));
      System.out.printf("SLIDER headland length .5 1 1.5 2: with openings %s (%s), bare %s (%s)%n", Arrays.toString(open), Arrays.toString(opens), Arrays.toString(bare), Arrays.toString(bares));
      assertTrue(bare[0] < 0.65 * bare[1] && bare[2] > 1.3 * bare[1] && bare[3] > 1.6 * bare[1], "bare " + Arrays.toString(bare));
      assertTrue(open[0] < 0.9 * open[1] && open[2] > 1.2 * open[1] && open[3] > 1.4 * open[1], "with openings " + Arrays.toString(open));
      for (int k : new int[] {0, 2, 3}) {
         assertTrue((opens[k] + bares[k]) * 10 > (opens[1] + bares[1]) * 8, "fewer: " + Arrays.toString(opens) + Arrays.toString(bares));
      }
   }
}
