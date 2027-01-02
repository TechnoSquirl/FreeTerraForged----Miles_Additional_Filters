package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The islands off the coasts: of every size, sloping or standing in cliffs, clear of the land. */
public class IslesTest {
   private static float raw(double x, double z) {
      double s = x + 70.0 * Math.sin(z / 260.0) + 25.0 * Math.sin(z / 83.0);
      return (float) (s < 0.0 ? Math.min(12.0, 0.9 - 0.03 * s) : Math.max(-26.0, -6.0 - 0.05 * s));
   }

   private static final Shore SHORE = new Shore(IslesTest::raw, (x, z) -> 0.0);

   /** Some along the test coast. */
   public static List<Isle> some(int want) {
      List<Isle> out = new ArrayList<>();
      for (long seed = 1; seed < 20 && out.size() < want; seed++) {
         Isles isles = new Isles(seed, 62, IslesTest::raw, SHORE, (x, z) -> false);
         for (int gz = 0; gz < 60; gz++) {
            for (int gx = -1; gx <= 0; gx++) {
               out.addAll(List.of(isles.square(gx, gz)));
            }
         }
      }
      return out;
   }

   @Test
   @DisplayName("Islands of every size, small ones more often than great ones, all in the sea and clear of the land")
   void everySize() {
      Map<Isle.Kind, Integer> count = new EnumMap<>(Isle.Kind.class);
      double least = 1.0E9, most = 0.0;
      List<Isle> all = some(400);
      for (Isle i : all) {
         count.merge(i.kind, 1, Integer::sum);
         least = Math.min(least, i.a);
         most = Math.max(most, i.a);
         assertTrue(raw(i.rootX, i.rootZ) > 0.0F, "its root is no land: " + i);
         assertTrue(i.maxX - i.minX < 2 * Isles.REACH + Isles.GRID, "too great: " + i);
         boolean land = i.height(i.x, i.z) > 2.0 || i.kind == Isle.Kind.SKERRY;
         assertTrue(land, "no land at its middle: " + i);
         // water between it and the land
         for (int t = 0; t < 64; t++) {
            for (double r = 0.0; r < 300.0; r += 6.0) {
               double x = i.x + r * Math.cos(t * Math.PI / 32.0), z = i.z + r * Math.sin(t * Math.PI / 32.0);
               assertTrue(!(raw(x, z) > 0.0F) || i.height(x, z) <= 0.0, "joined to the land: " + i);
            }
         }
      }
      System.out.printf("isles: %d, %s, from %.0f to %.0f across%n", all.size(), count, 2 * least, 2 * most);
      assertEquals(Isle.Kind.values().length, count.size());
      assertTrue(count.get(Isle.Kind.ROCK) > count.get(Isle.Kind.GREAT) && most > 110.0 && least < 20.0);
   }

   @Test
   @DisplayName("Their floors run down into the sea without a wall, their shores are part cliff and part beach, and none is a thin post")
   void shapes() {
      int walls = 0, places = 0, cliffs = 0, beaches = 0, shore = 0, posts = 0, edges = 0;
      for (Isle i : some(60)) {
         for (int z = i.minZ; z <= i.maxZ; z += 2) {
            for (int x = i.minX; x <= i.maxX; x += 2) {
               double h = i.height(x, z), e = i.height(x + 2, z);
               if (h == Double.NEGATIVE_INFINITY || e == Double.NEGATIVE_INFINITY) {
                  double at = Math.max(h, e);
                  edges += at > -75.0 ? 1 : 0;
                  continue;
               }
               if (h < -1.0 && e < -1.0 && h > -40.0) {
                  places++;
                  walls += Math.abs(h - e) > 5.0 ? 1 : 0;
               }
               if (h <= 0.0 && e > 0.0) {
                  shore++;
                  double in = i.height(x + 8, z);
                  // (a face, at the water or behind a strip of sand)
                  boolean face = false;
                  for (int q = 0; q <= 16; q += 2) {
                     face |= i.height(x + q + 6, z) - i.height(x + q, z) > 7.0;
                  }
                  cliffs += face ? 1 : 0;
                  beaches += in < 3.0 && in > 0.0 ? 1 : 0;
               }
               if (h > 4.0) {
                  boolean thin = true;
                  for (int k = 0; k < 4; k++) {
                     thin &= i.height(x + (k == 0 ? 3 : k == 1 ? -3 : 0), z + (k == 2 ? 3 : k == 3 ? -3 : 0)) < h - 4.0;
                  }
                  posts += thin ? 1 : 0;
                  if (thin) {
                     System.out.printf("isle post at %d %d, %.1f high: %s%n", x, z, h, i);
                  }
               }
            }
         }
      }
      System.out.printf("isle shapes: %d of %d steep under water; shore %d, cliffs %d, beaches %d; posts %d; cut edges %d%n", walls, places, shore, cliffs, beaches, posts, edges);
      assertTrue(walls * 300 < places, walls + " walls under water of " + places);
      assertTrue(cliffs * 8 > shore && beaches * 8 > shore, "cliffs " + cliffs + " beaches " + beaches + " of " + shore);
      assertEquals(0, posts, "posts");
      assertEquals(0, edges, "its foot cut off over the sea floor");
   }

   @Test
   @DisplayName("Their floors are worn unevenly, no rings round a mound: far out on one side and short on another, with banks and channels, and no steps (world 62, 97318 -1778)")
   void noMounds() {
      double rough = 0.0, spread = 0.0;
      int n = 0, all = 0, steps = 0;
      for (Isle i : some(60)) {
         // (a little wooded one stands on rocks, steps and all)
         if (i.kind == Isle.Kind.SKERRY || i.kind == Isle.Kind.ISLET) {
            continue;
         }
         double least = 1.0E9, most = 0.0;
         for (int w = 0; w < 24; w++) {
            double t = w * Math.PI / 12.0, was = 0.0, sum = 0.0, squares = 0.0;
            int at = 0;
            // how far out the floor lies twelve blocks down
            double e0 = -1.0, e12 = -1.0;
            for (double r = 0.0; r < 2.0 * i.a + 130.0 && e12 < 0.0; r += 1.0) {
               double h = i.height(i.x + r * Math.cos(t), i.z + r * Math.sin(t));
               e0 = h > -1.5 ? r : e0;
               e12 = h < -12.0 ? r : -1.0;
               if (r > 0.0 && h < -2.0 && was < -2.0) {
                  steps += Math.abs(h - was) > 1.9 ? 1 : 0;
                  all++;
               }
               was = h;
            }
            least = Math.min(least, e12 - e0);
            most = Math.max(most, e12 - e0);
            // the same way out from its shore the floor lies now higher, now lower
            for (double a = 0.0; a < 0.5; a += 0.03) {
               double r = 0.0;
               while (i.in(i.x + r * Math.cos(t + a), i.z + r * Math.sin(t + a)) > -28.0 && r < 400.0) {
                  r += 0.5;
               }
               double h = i.height(i.x + r * Math.cos(t + a), i.z + r * Math.sin(t + a));
               sum += h;
               squares += h * h;
               at++;
            }
            rough += Math.sqrt(Math.max(0.0, squares / at - sum * sum / at / at));
            n++;
         }
         spread += most / Math.max(4.0, least);
      }
      spread /= n / 24.0;
      rough /= n;
      System.out.printf("isles' floors: %.1f times as far out on one side as on another, %.2f blocks up and down on the way round, %d steps of %d%n", spread, rough, steps, all);
      assertTrue(rough > 1.5 && spread > 3.0, "mounds: " + rough + " " + spread);
      assertTrue(steps * 400 < all, steps + " steps of " + all);
   }

   @Test
   @DisplayName("About half the steep rocks have a beach round part of their foot, running gently into the water (world 61, 106740 -2331)")
   void beachesRoundRocks() {
      int rocks = 0, with = 0;
      double round = 0.0;
      for (Isle i : some(300)) {
         if (i.kind != Isle.Kind.ROCK) {
            continue;
         }
         rocks++;
         int sand = 0;
         for (int w = 0; w < 64; w++) {
            double t = w * Math.PI / 32.0, r = 0.0;
            while (r < 200.0 && i.in(i.x + r * Math.cos(t), i.z + r * Math.sin(t)) > -3.0) {
               r += 0.25;
            }
            double x = i.x + r * Math.cos(t), z = i.z + r * Math.sin(t), h = i.height(x, z), out = i.height(i.x + (r + 8.0) * Math.cos(t), i.z + (r + 8.0) * Math.sin(t));
            if (h > 0.6 && i.sand(x, z, (int) Math.round(h))) {
               sand++;
               assertTrue(h < 3.0 && h - out < 4.5, "a bank at its foot: " + h + " then " + out);
            }
         }
         with += sand > 6 ? 1 : 0;
         round += sand > 6 ? sand / 64.0 : 0.0;
      }
      System.out.printf("isles: %d of %d steep rocks with a beach, round %.0f%% of them%n", with, rocks, 100.0 * round / Math.max(1, with));
      assertTrue(with * 10 > rocks * 3 && with * 10 < rocks * 8 && round / with > 0.25 && round / with < 0.85, with + " of " + rocks);
   }

   private static int[] counted(double stacks, double islands) {
      int rocks = 0, lands = 0, islets = 0;
      for (long seed = 1; seed < 9; seed++) {
         Isles isles = new Isles(seed, 62, IslesTest::raw, SHORE, (x, z) -> false, stacks, islands);
         for (int gz = 0; gz < 60; gz++) {
            for (Isle i : isles.square(0, gz)) {
               rocks += i.kind == Isle.Kind.SKERRY || i.kind == Isle.Kind.ROCK ? 1 : 0;
               lands += i.kind == Isle.Kind.SKERRY || i.kind == Isle.Kind.ROCK || i.kind == Isle.Kind.ISLET ? 0 : 1;
               islets += i.kind == Isle.Kind.ISLET ? 1 : 0;
            }
         }
      }
      return new int[] {rocks, lands, islets};
   }

   @Test
   @DisplayName("The sliders make more or fewer sea rocks and islands, each its own; at 1 it is as it was")
   void sliders() {
      int[] one = counted(1.0, 1.0), noRocks = counted(0.0, 1.0), noIslands = counted(1.0, 0.0), more = counted(1.8, 1.0);
      System.out.printf("isles by the sliders: %d rocks %d islands; no rocks %d %d; no islands %d %d; more rocks %d %d%n", one[0], one[1], noRocks[0], noRocks[1], noIslands[0], noIslands[1], more[0], more[1]);
      assertEquals(0, noRocks[0]);
      assertEquals(one[1], noRocks[1]);
      assertEquals(0, noIslands[1]);
      assertTrue(noIslands[2] == 0 && one[2] > 30, "islets " + one[2]);
      assertEquals(one[0], noIslands[0]);
      assertTrue(more[0] > 1.4 * one[0] && Math.abs(more[1] - one[1]) <= 0.15 * one[1]);
      Isle a = new Isles(3L, 62, IslesTest::raw, SHORE, (x, z) -> false, 1.0, 1.0).square(0, 7).length > 0 ? new Isles(3L, 62, IslesTest::raw, SHORE, (x, z) -> false, 1.0, 1.0).square(0, 7)[0] : null;
      Isle b = new Isles(3L, 62, IslesTest::raw, SHORE, (x, z) -> false).square(0, 7).length > 0 ? new Isles(3L, 62, IslesTest::raw, SHORE, (x, z) -> false).square(0, 7)[0] : null;
      assertEquals(String.valueOf(b), String.valueOf(a));
   }

   @Test
   @DisplayName("The foot of an isle's arch runs out under water: no wall past its tip, and it is found everywhere it reaches (world 62, 97317 -1694)")
   void archFeet() {
      int arches = 0, places = 0, walls = 0, lost = 0;
      Isles all = new Isles(1L, 62, IslesTest::raw, SHORE, (x, z) -> false);
      List<Isle> some = new ArrayList<>();
      for (int gz = 0; gz < 200; gz++) {
         some.addAll(List.of(all.square(-1, gz)));
         some.addAll(List.of(all.square(0, gz)));
      }
      for (Isle i : some) {
         if (i.arch == null || arches >= 25) {
            continue;
         }
         arches++;
         for (int z = i.arch.minZ - 2; z <= i.arch.maxZ + 2; z++) {
            for (int x = i.arch.minX - 2; x <= i.arch.maxX + 2; x++) {
               double a = Math.max(-13.0, i.arch.raised(x, z, Math.max(-13.0, i.height(x, z))));
               if (a > -12.0 && a > i.height(x, z)) {
                  places++;
                  lost += java.util.Arrays.asList(all.arches(x, z, x, z)).contains(i.arch) ? 0 : 1;
               }
               for (int k = 0; k < 2; k++) {
                  double b = Math.max(-13.0, i.arch.raised(x + k, z + 1 - k, Math.max(-13.0, i.height(x + k, z + 1 - k))));
                  if (Math.max(a, b) < -2.5 && Math.abs(a - b) > 3.0) {
                     walls++;
                     if (walls % 25 == 1) {
                        System.out.printf("isles' arches: wall at %d %d from %.1f to %.1f, %s%n", x, z, a, b, i.arch.where(x, z));
                     }
                  }
               }
            }
         }
      }
      System.out.printf("isles' arches: %d, %d walls and %d not found of %d places%n", arches, walls, lost, places);
      assertTrue(arches > 5 && walls * 400 < places && lost == 0, walls + " walls, " + lost + " lost of " + places);
   }

   @Test
   @DisplayName("Wooded islets: a level top, walls in steps, rocks round the foot, and on most a ring of rocks round a pool")
   void islets() {
      int n = 0, level = 0, stepped = 0, rocks = 0, pools = 0;
      for (Isle i : some(160)) {
         if (i.kind != Isle.Kind.ISLET) {
            continue;
         }
         n++;
         int top = 0, flat = 0, steps = 0, awash = 0;
         double most = 0;
         for (int z = i.z - 50; z <= i.z + 50; z++) {
            for (int x = i.x - 50; x <= i.x + 50; x++) {
               most = Math.max(most, i.height(x, z));
            }
         }
         for (int z = i.z - 50; z <= i.z + 50; z++) {
            for (int x = i.x - 50; x <= i.x + 50; x++) {
               double h = i.height(x, z);
               if (h > most - 3.5) {
                  top++;
                  flat += Math.abs(i.height(x + 1, z) - h) < 1.2 ? 1 : 0;
               }
               steps += h > 0.25 * most && h < 0.75 * most && Math.abs(i.height(x + 1, z) - h) < 1.2 && Math.abs(i.height(x, z + 1) - h) < 1.2 ? 1 : 0;
               awash += h > -0.5 && h < 2.5 ? 1 : 0;
            }
         }
         assertTrue(most > 5.0 && most < 18.0, i + " " + most);
         level += top > 60 && flat * 10 > 7 * top ? 1 : 0;
         stepped += steps > 12 ? 1 : 0;
         rocks += awash > 40 ? 1 : 0;
         pools += pool(i) ? 1 : 0;
      }
      System.out.printf("ISLETS %d: level tops %d, stepped %d, rocks at the foot %d, pools %d%n", n, level, stepped, rocks, pools);
      assertTrue(n > 30, "islets " + n);
      assertTrue(level * 10 > 8 * n && stepped * 10 > 6 * n && rocks * 10 > 8 * n && pools * 10 > 4 * n);
   }

   /** Whether shallow water lies by it with rocks most of the way round. */
   private static boolean pool(Isle i) {
      for (int z = i.z - 40; z <= i.z + 40; z += 2) {
         for (int x = i.x - 40; x <= i.x + 40; x += 2) {
            int shut = 0;
            boolean wide = true;
            for (int t = 0; t < 8 && wide; t++) {
               wide = i.height(x + 3 * Math.cos(t * Math.PI / 4), z + 3 * Math.sin(t * Math.PI / 4)) < -0.5;
            }
            for (int t = 0; t < 24 && wide && i.height(x, z) < -0.5 && i.height(x, z) > -4.0; t++) {
               for (int r = 2; r < 16; r++) {
                  if (i.height(x + r * Math.cos(t * Math.PI / 12), z + r * Math.sin(t * Math.PI / 12)) > 0.0) {
                     shut++;
                     break;
                  }
               }
            }
            if (shut >= 17) {
               return true;
            }
         }
      }
      return false;
   }

   @Test
   @DisplayName("Their slopes go on down into the deepest sea as slopes: no wall far under the water (the user, world 69: \"it should be smooth ... gradual erroded transition\")")
   void noWallInTheDeep() {
      int n = 0, steep = 0;
      double most = 0.0;
      for (Isle i : some(400)) {
         for (double turn = 0.0; turn < 6.28; turn += 0.7) {
            double before = Double.NaN;
            for (int r = 0; r < 260; r++) {
               double x = i.x + r * Math.cos(turn), z = i.z + r * Math.sin(turn), at = Math.max(-82.0, i.height(x, z));
               if (at < -8.0 && before < -8.0) {
                  n++;
                  steep += Math.abs(at - before) > 3.0 ? 1 : 0;
                  most = Math.max(most, Math.abs(at - before));
               }
               before = at;
            }
         }
      }
      System.out.printf("isles in the deep: %d of %d steps over 3, the greatest %.1f%n", steep, n, most);
      assertTrue(n > 10000 && steep * 2000 < n && most < 5.0, steep + " steep of " + n + ", the greatest " + most);
   }
}
