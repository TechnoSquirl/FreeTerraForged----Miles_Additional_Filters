package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The rock platforms with tide pools on rocky shores (the user, 2027-01-02, and "the little ring water pool", worlds 63/64). */
class TidePoolsTest {
   /** A rocky coast running north to south, its shore wandering round x = 0, the land west of it; the sea falls one in five. */
   private static float land(double x, double z) {
      double off = x + 9.0 * Math.sin(z / 60.0);
      return (float) (off < 0 ? Math.min(9.0, 0.6 - 0.35 * off) : Math.max(-20.0, -0.2 * off - 0.4));
   }

   private static final Shore SHORE = new Shore(TidePoolsTest::land, (x, z) -> 0.0);
   private final TidePools rocky = new TidePools(5L, TidePoolsTest::land, SHORE::distance, (x, z) -> 0.1, (x, z) -> false);

   @Test
   @DisplayName("A rocky shore has them here and there, a sandy one none, a taken place none")
   void where() {
      int some = 0, squares = 300;
      TidePools sandy = new TidePools(5L, TidePoolsTest::land, SHORE::distance, (x, z) -> 0.9, (x, z) -> false);
      TidePools taken = new TidePools(5L, TidePoolsTest::land, SHORE::distance, (x, z) -> 0.1, (x, z) -> true);
      for (int gz = 0; gz < squares; gz++) {
         boolean here = false;
         for (int gx = -1; gx <= 0; gx++) {
            here |= this.rocky.square(gx, gz) != null;
            assertEquals(null, sandy.square(gx, gz));
            assertEquals(null, taken.square(gx, gz));
         }
         some += here ? 1 : 0;
      }
      System.out.printf("POOLS %d of %d stretches of %d blocks have a platform%n", some, squares, TidePools.GRID);
      assertTrue(some > 0.15 * squares && some < 0.6 * squares, some + " of " + squares);
   }

   @Test
   @DisplayName("Every pool is water at the sea's own level held all round by rock, one to three blocks deep; the platform stands a block or two out of the sea and joins the land")
   void held() {
      int platforms = 0, pools = 0, water = 0, rings = 0;
      for (int gz = 0; gz < 400 && platforms < 60; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            TidePools.Platform p = this.rocky.square(gx, gz);
            if (p == null) {
               continue;
            }
            platforms++;
            int r = TidePools.REACH + 4, n = 2 * r + 1;
            float[] h = new float[n * n];
            boolean[] pool = new boolean[n * n];
            boolean joins = false;
            for (int j = 0; j < n; j++) {
               for (int i = 0; i < n; i++) {
                  int x = p.x() - r + i, z = p.z() - r + j, k = j * n + i;
                  float was = land(x, z);
                  h[k] = this.rocky.apply(was, x, z);
                  pool[k] = this.rocky.pool(x, z);
                  assertTrue(h[k] <= Math.max(was, 2.6F), h[k] + " at " + x + " " + z);
                  joins |= h[k] > 0.5F && was > 1.0F && Math.hypot(i - r, j - r) < r;
               }
            }
            assertTrue(joins, "stands alone at " + p.x() + " " + p.z());
            // from every pool outwards over what the sea would fill: never past the pools' own rim
            boolean[] seen = new boolean[n * n];
            for (int k0 = 0; k0 < n * n; k0++) {
               // (a neighbour's pool may be cut by the window)
               if (!pool[k0] || seen[k0] || h[k0] > -0.5F || !p.holds(p.x() - r + k0 % n, p.z() - r + k0 / n)) {
                  continue;
               }
               pools++;
               ArrayDeque<Integer> todo = new ArrayDeque<>();
               todo.add(k0);
               seen[k0] = true;
               int size = 0;
               while (!todo.isEmpty()) {
                  int k = todo.poll(), i = k % n, j = k / n;
                  size++;
                  assertTrue(pool[k] && i > 0 && j > 0 && i < n - 1 && j < n - 1, "runs out to the sea at " + i + " " + j + " of " + n + ", pool " + pool[k] + ", " + h[k]);
                  assertTrue(h[k] > -3.6F, "deep " + h[k]);
                  for (int d : new int[] {1, -1, n, -n}) {
                     if (!seen[k + d] && h[k + d] < 0.5F) {
                        seen[k + d] = true;
                        todo.add(k + d);
                     }
                  }
               }
               water += size;
               rings += size > 45 ? 1 : 0;
            }
         }
      }
      System.out.printf("POOLS %d platforms, %d pools, %.1f blocks of water each, %d big ones%n", platforms, pools, water / (double) pools, rings);
      assertTrue(platforms > 30 && pools > 2 * platforms && pools < 9 * platforms, pools + " on " + platforms);
      assertTrue(rings > 10 && rings < 2 * platforms, rings + " big ones");
   }

   @Test
   @DisplayName("No buttons: the platforms' outlines are ragged, the pools no two alike and seldom round")
   void noButtons() {
      int platforms = 0, pools = 0, round = 0;
      double ragged = 0.0;
      java.util.List<Integer> sizes = new java.util.ArrayList<>();
      for (int gz = 0; gz < 400 && platforms < 60; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            TidePools.Platform p = this.rocky.square(gx, gz);
            if (p == null) {
               continue;
            }
            platforms++;
            int r = TidePools.REACH + 4, n = 2 * r + 1;
            int area = 0, edge = 0;
            boolean[] pool = new boolean[n * n], top = new boolean[n * n];
            for (int k = 0; k < n * n; k++) {
               int x = p.x() - r + k % n, z = p.z() - r + k / n;
               pool[k] = p.holds(x, z);
               top[k] = p.rock(x, z) > 0.0;
            }
            for (int k = n; k < n * n - n; k++) {
               if (top[k]) {
                  area++;
                  edge += (top[k - 1] ? 0 : 1) + (top[k + 1] ? 0 : 1) + (top[k - n] ? 0 : 1) + (top[k + n] ? 0 : 1);
               }
            }
            // (1 a square's worth of edge: an oval has as much)
            ragged += edge / (4.0 * Math.sqrt(area));
            for (int k0 = 0; k0 < n * n; k0++) {
               if (!pool[k0]) {
                  continue;
               }
               ArrayDeque<Integer> todo = new ArrayDeque<>();
               todo.add(k0);
               pool[k0] = false;
               java.util.List<int[]> of = new java.util.ArrayList<>();
               double mx = 0.0, mz = 0.0;
               while (!todo.isEmpty()) {
                  int k = todo.poll();
                  of.add(new int[] {k % n, k / n});
                  mx += k % n;
                  mz += k / n;
                  for (int d : new int[] {1, -1, n, -n}) {
                     if (pool[k + d]) {
                        pool[k + d] = false;
                        todo.add(k + d);
                     }
                  }
               }
               if (of.size() < 8) {
                  continue;
               }
               pools++;
               sizes.add(of.size());
               double far = 0.0;
               for (int[] c : of) {
                  far = Math.max(far, Math.hypot(c[0] - mx / of.size(), c[1] - mz / of.size()) + 0.5);
               }
               round += of.size() / (Math.PI * far * far) > 0.72 ? 1 : 0;
            }
         }
      }
      sizes.sort(null);
      System.out.printf("POOLS outline %.2f of a square's, %d of %d pools round, sizes %d %d %d%n", ragged / platforms, round, pools, sizes.get(pools / 10), sizes.get(pools / 2), sizes.get(9 * pools / 10));
      assertTrue(ragged / platforms > 1.5, "smooth outlines");
      assertTrue(round * 5 < pools, round + " round of " + pools);
      assertTrue(sizes.get(9 * pools / 10) > 4 * sizes.get(pools / 10), "all alike");
   }

   @Test
   @DisplayName("Off a steep shore the sea is too deep for one")
   void notOverTheDeep() {
      TidePools.Land steep = (x, z) -> (float) (x < 0 ? 5.0 : Math.max(-40.0, -3.0 * x - 6.0));
      Shore shore = new Shore(steep::at, (x, z) -> 0.0);
      TidePools none = new TidePools(5L, steep, shore::distance, (x, z) -> 0.1, (x, z) -> false);
      for (int gz = 0; gz < 100; gz++) {
         assertEquals(null, none.square(0, gz));
         assertEquals(null, none.square(-1, gz));
      }
   }
}
