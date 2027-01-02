package addterrain.falls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Waterfalls on a made-up river of his: flat, then a steep run, then flat again. */
class FallTest {
   /** His water's top along x: 200 down to x = 300, then 22% down to 160 at x = 480, then flat. */
   static float water(float x) {
      return x < 300 ? 200.0F : x < 480 ? 200.0F - (x - 300) * 40.0F / 180.0F : 160.0F;
   }

   static final int HALF = 3;

   static float[] line(float drop) {
      List<Float> pts = new ArrayList<>();
      for (int x = 0; x <= 1000; x += 8) {
         pts.add((float) x);
         pts.add(5.0F);
         pts.add(drop == 0 ? 200.0F : water(x));
         pts.add((float) HALF);
      }
      float[] out = new float[pts.size()];
      for (int i = 0; i < out.length; i++) {
         out[i] = pts.get(i);
      }
      return out;
   }

   static List<Fall> plan(float drop) {
      FallPlanner p = new FallPlanner((x0, z0, x1, z1) -> List.of(line(drop)), 42L);
      return p.square(0, 0);
   }

   @Test
   @DisplayName("A steep run gets one big fall at its top and a small one below; flat rivers none")
   void planned() {
      List<Fall> falls = plan(1);
      assertTrue(falls.size() == 1 || falls.isEmpty(), "at most one fall a run: " + falls);
      // the chance may pass a run over: the seed here gives it one
      assertEquals(1, falls.size(), "this run has its fall");
      Fall f = falls.get(0);
      assertTrue(f.lipX >= 280 && f.lipX <= 320, "its lip is at the run's top: " + f);
      assertTrue(f.h1 > f.h2, "a big one first: " + f);
      assertTrue(f.h1 + f.h2 <= f.wTop - f.wBot);
      assertTrue(plan(0).isEmpty(), "no falls on a flat river");
   }

   @Test
   @DisplayName("His water only ever comes out lower, back at his level past the run")
   void neverHigher() {
      Fall f = plan(1).get(0);
      for (int w = 150; w <= 210; w++) {
         for (int x = 300; x < 500; x += 7) {
            int g = f.lower(w, x, 5);
            assertTrue(g <= w, "lower " + w + " -> " + g);
            assertTrue(g >= f.wBot || g == w);
         }
      }
      assertEquals(f.wTop, f.lower(f.wTop, 300, 5));
      assertEquals(f.wBot, f.lower(f.wBot, 480, 5));
   }

   /** His river along z = 5 (|dz| <= HALF), his bed two under his water, banks rising a block in two from his water. */
   static int[] land(int x, int z) {
      int w = (int) Math.floor(water(x));
      int dz = Math.abs(z - 5);
      return dz <= HALF ? new int[] {w - 2, w} : new int[] {w + 1 + (dz - HALF) / 2 + 6, FallCarve.NONE};
   }

   @Test
   @DisplayName("Carved only; water never above the land beside it; a lip where his water pours over")
   void carved() {
      List<Fall> falls = plan(1);
      int x0 = 260, x1 = 520, z0 = -30, z1 = 40, nx = x1 - x0 + 1, nz = z1 - z0 + 1;
      int[] g = new int[nx * nz], w = new int[nx * nz], g0 = new int[nx * nz], w0 = new int[nx * nz];
      int lowered = 0, walls = 0, tallest = 0;
      float[] scratch = new float[4];
      for (int z = z0; z <= z1; z++) {
         for (int x = x0; x <= x1; x++) {
            int k = (z - z0) * nx + x - x0;
            int[] l = land(x, z);
            g0[k] = l[0];
            w0[k] = l[1];
            int[] r = FallCarve.column(falls, x, z, l[0], l[1], scratch);
            g[k] = r == null ? l[0] : r[0];
            w[k] = r == null ? l[1] : r[1];
            assertTrue(g[k] <= Math.max(l[0], l[1] == FallCarve.NONE ? l[0] : l[1]), "never higher at " + x + " " + z);
            if (r != null && l[1] != FallCarve.NONE && r[1] != FallCarve.NONE) {
               lowered++;
            }
            if (r != null && l[1] == FallCarve.NONE) {
               walls++;
            }
         }
      }
      for (int z = z0 + 1; z < z1; z++) {
         for (int x = x0 + 1; x < x1; x++) {
            int k = (z - z0) * nx + x - x0;
            if (w[k] == FallCarve.NONE) {
               continue;
            }
            for (int d : new int[] {1, -1, nx, -nx}) {
               int j = k + d;
               if (w[j] == FallCarve.NONE) {
                  assertTrue(g[j] >= w[k], "water at " + x + " " + z + " (" + w[k] + ") above the land beside it (" + g[j] + ")");
               } else if (w0[j] != FallCarve.NONE && w[j] == w0[j]) {
                  tallest = Math.max(tallest, w[j] - w[k]);
               }
            }
         }
      }
      assertTrue(lowered > 100, "his water lowered in the run: " + lowered);
      assertTrue(walls > 50, "the gorge's walls cut back: " + walls);
      assertTrue(tallest >= falls.get(0).h1 - 3, "the big fall drops " + tallest + " (its lip winds down a block or two)");
   }
}
