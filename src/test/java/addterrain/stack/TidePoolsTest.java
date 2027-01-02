package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The rock platforms with tide pools on rocky shores (the user, 2027-01-02, and "the little ring water pool", worlds 63/64). */
class TidePoolsTest {
   /** A rocky coast running north to south, its shore wandering round x = 0, steep land west of it; the sea falls one in five. */
   private static float land(double x, double z) {
      double off = x + 9.0 * Math.sin(z / 60.0);
      return (float) (off < 0 ? Math.min(30.0, 0.6 - 0.8 * off) : Math.max(-20.0, -0.2 * off - 0.4));
   }

   private static final Shore SHORE = new Shore(TidePoolsTest::land, (x, z) -> 0.0);
   /** The same coast with flat land behind it. */
   private static float flat(double x, double z) {
      return Math.min(5.0F, land(x, z));
   }

   private final TidePools rocky = new TidePools(5L, TidePoolsTest::land, SHORE::distance, (x, z) -> 0.1, (x, z) -> false);

   @Test
   @DisplayName("A rocky shore under steep land has them here and there, one before flat land hardly ever (the user, world 70, 101340 -1123), a sandy one none, a taken place none")
   void where() {
      int some = 0, squares = 300, level = 0;
      TidePools flat = new TidePools(5L, TidePoolsTest::flat, SHORE::distance, (x, z) -> 0.1, (x, z) -> false);
      TidePools sandy = new TidePools(5L, TidePoolsTest::land, SHORE::distance, (x, z) -> 0.9, (x, z) -> false);
      TidePools taken = new TidePools(5L, TidePoolsTest::land, SHORE::distance, (x, z) -> 0.1, (x, z) -> true);
      for (int gz = 0; gz < squares; gz++) {
         boolean here = false;
         for (int gx = -1; gx <= 0; gx++) {
            here |= this.rocky.square(gx, gz) != null;
            level += flat.square(gx, gz) != null ? 1 : 0;
            assertEquals(null, sandy.square(gx, gz));
            assertEquals(null, taken.square(gx, gz));
         }
         some += here ? 1 : 0;
      }
      System.out.printf("POOLS %d of %d stretches of %d blocks have a platform%n", some, squares, TidePools.GRID);
      System.out.printf("POOLS before flat land %d%n", level);
      assertTrue(level * 8 < some, "before flat land: " + level + ", before steep land " + some);
      assertTrue(some > 0.15 * squares && some < 0.6 * squares, some + " of " + squares);
   }

   @Test
   @DisplayName("Every pool is water at the sea's own level held all round by rock, one to four blocks deep; the platform stands a block or two out of the sea and joins the land")
   void held() {
      int platforms = 0, pools = 0, water = 0, rings = 0;
      for (int gz = 0; gz < 400 && platforms < 40; gz++) {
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
                  assertTrue(h[k] <= Math.max(was, 9.0F), h[k] + " at " + x + " " + z);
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
                  assertTrue(h[k] > -4.6F, "deep " + h[k]);
                  for (int d : new int[] {1, -1, n, -n}) {
                     if (!seen[k + d] && h[k + d] < 0.5F) {
                        seen[k + d] = true;
                        todo.add(k + d);
                     }
                  }
               }
               water += size;
               rings += size > 60 ? 1 : 0;
            }
         }
      }
      System.out.printf("POOLS %d platforms, %d pools, %.1f blocks of water each, %d big ones%n", platforms, pools, water / (double) pools, rings);
      assertTrue(platforms > 30 && pools > 2 * platforms && pools < 12 * platforms, pools + " on " + platforms);
      // (the user, world 70: "bigger pools")
      assertTrue(rings > platforms && water > 36 * pools, rings + " big ones on " + platforms + ", " + water / (double) pools + " blocks of water each");
   }

   @Test
   @DisplayName("No buttons: the platforms' outlines are ragged, the pools no two alike and seldom round")
   void noButtons() {
      int platforms = 0, pools = 0, round = 0;
      double ragged = 0.0;
      java.util.List<Integer> sizes = new java.util.ArrayList<>();
      for (int gz = 0; gz < 400 && platforms < 40; gz++) {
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

   @Test
   @DisplayName("On most stand one to three jagged rocks, or one bigger one, none a post; the rest of it is rough too (the user, world 70, 100988 -2600)")
   void rocks() {
      int platforms = 0, with = 0, big = 0, posts = 0, n = 0;
      double high = 0.0, rough = 0.0;
      for (int gz = 0; gz < 500 && platforms < 60; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            TidePools.Platform p = this.rocky.square(gx, gz);
            if (p == null) {
               continue;
            }
            platforms++;
            with += p.rocks().length > 0 ? 1 : 0;
            assertTrue(p.rocks().length <= 3, p.rocks().length + " rocks");
            for (TidePools.Rock r : p.rocks()) {
               double top = 0.0;
               int area = 0;
               for (int j = -14; j <= 14; j++) {
                  for (int i = -14; i <= 14; i++) {
                     double h = p.rock(r.x() + i, r.z() + j);
                     top = Math.max(top, h);
                     area += r.over(r.x() + i, r.z() + j) > 1.0 ? 1 : 0;
                     if (r.over(r.x() + i, r.z() + j) > 1.0) {
                        rough += Math.abs(r.over(r.x() + i, r.z() + j) - r.over(r.x() + i + 1, r.z() + j));
                        n++;
                     }
                  }
               }
               assertTrue(top > 2.8 && top <= 9.0, "a rock " + top + " high");
               high += top;
               big += area > 60 ? 1 : 0;
               posts += Math.sqrt(area) < 0.55 * top ? 1 : 0;
            }
         }
      }
      System.out.printf("POOLS rocks on %d of %d platforms, %d big, %d posts, %.2f up and down a block%n", with, platforms, big, posts, rough / n);
      assertTrue(with > 0.7 * platforms && with < platforms, "rocks on " + with + " of " + platforms);
      assertTrue(big > 0.15 * platforms && posts == 0, big + " big, " + posts + " posts");
      assertTrue(rough / n > 0.7, "smooth: " + rough / n);
   }

   @Test
   @DisplayName("Under the water a platform runs out into the floor, far here and short there, nowhere a wall (world 70, 113199 3004: ten blocks sheer)")
   void edges() {
      int n = 0, walls = 0, far = 0, platforms = 0;
      for (int gz = 0; gz < 400 && platforms < 40; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            TidePools.Platform p = this.rocky.square(gx, gz);
            if (p == null) {
               continue;
            }
            platforms++;
            int r = TidePools.REACH + 3;
            for (int j = -r; j <= r; j++) {
               for (int i = -r; i <= r; i++) {
                  // (over a floor thirteen deep)
                  double a = this.rocky.apply(-13.0F, p.x() + i, p.z() + j), b = this.rocky.apply(-13.0F, p.x() + i + 1, p.z() + j);
                  if (Math.max(a, b) < -2.0 && a != b && Double.isNaN(0.0 * a) == Double.isNaN(0.0 * b) && !this.rocky.pool(p.x() + i, p.z() + j) && !this.rocky.pool(p.x() + i + 1, p.z() + j)) {
                     n++;
                     walls += Math.abs(a - b) > 3.0 ? 1 : 0;
                  }
               }
            }
         }
      }
      System.out.printf("POOLS under water: %d walls of %d places round %d platforms%n", walls, n, platforms);
      assertTrue(n > 10000 && walls * 300 < n, walls + " walls of " + n);
   }

   @Test
   @DisplayName("The land behind is known at every block of a platform, so its rock can be that land's; beside it there is none")
   void landBehind() {
      int platforms = 0;
      for (int gz = 0; gz < 100; gz++) {
         TidePools.Platform p = this.rocky.square(-1, gz);
         if (p == null) {
            continue;
         }
         platforms++;
         assertTrue(this.rocky.landBehind(p.x(), p.z(), p.rock(p.x(), p.z())) > 5.0);
         assertEquals(0.0, this.rocky.landBehind(p.x(), p.z(), p.rock(p.x(), p.z()) + 4.0));
         assertEquals(0.0, this.rocky.landBehind(p.x() + 400, p.z(), 1.0));
      }
      assertTrue(platforms > 5);
   }
}
