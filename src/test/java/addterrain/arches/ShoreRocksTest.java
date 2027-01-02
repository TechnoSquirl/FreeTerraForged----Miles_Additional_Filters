package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The rocks along a rocky shore. */
class ShoreRocksTest {
   private static List<ShoreRocks.Rock> rocks(double many) {
      return new ShoreRocks(5L).near(0, 0, 399, 399, (x, z) -> many, (x, z) -> 60, 60);
   }

   @Test
   @DisplayName("Rounded rocks of every size, more small than great, always broader than high, standing on the floor")
   void broaderThanHigh() {
      List<ShoreRocks.Rock> all = rocks(1.0);
      int small = 0, great = 0;
      for (ShoreRocks.Rock r : all) {
         int x0 = 99, x1 = -99, z0 = 99, z1 = -99, top = -99, n = 0;
         for (int z = -9; z <= 9; z++) {
            for (int x = -9; x <= 9; x++) {
               for (int y = 61; y < 75; y++) {
                  if (r.at(r.x() + x, y, r.z() + z)) {
                     x0 = Math.min(x0, x);
                     x1 = Math.max(x1, x);
                     z0 = Math.min(z0, z);
                     z1 = Math.max(z1, z);
                     top = Math.max(top, y - 60);
                     n++;
                     assertTrue(Math.max(Math.abs(x), Math.abs(z)) <= ShoreRocks.REACH, r + " reaches " + x + " " + z);
                     assertTrue(y == 61 || r.at(r.x() + x, y - 1, r.z() + z) || r.at(r.x() + x - Integer.signum(x), y, r.z() + z - Integer.signum(z)), r + " hangs");
                  }
               }
            }
         }
         assertTrue(n == 0 || top <= Math.max(x1 - x0, z1 - z0) + 1, r + ": " + top + " high, " + (x1 - x0 + 1) + " by " + (z1 - z0 + 1));
         small += r.a() < 2 ? 1 : 0;
         great += r.a() > 3.2 ? 1 : 0;
      }
      System.out.printf("shore rocks: %d on 400 by 400, %d small, %d great%n", all.size(), small, great);
      assertTrue(all.size() > 400 && small > 2 * great && great * 20 > all.size(), all.size() + " " + small + " " + great);
   }

   @Test
   @DisplayName("In the shallows some stand out of the water, by three blocks at most, broad enough to be rocks; the others lie under it (world 59, 107716 227)")
   void someStandOut() {
      for (int deep = 2; deep <= 5; deep++) {
         int floor = 60 - deep, out = 0, all = 0, most = 0;
         for (ShoreRocks.Rock r : new ShoreRocks(5L).near(0, 0, 399, 399, (x, z) -> 1.0, (x, z) -> floor, 60)) {
            int top = -99, wide = 0;
            for (int z = -ShoreRocks.REACH; z <= ShoreRocks.REACH; z++) {
               for (int x = -ShoreRocks.REACH; x <= ShoreRocks.REACH; x++) {
                  for (int y = floor + 1; y < 75; y++) {
                     if (r.at(r.x() + x, y, r.z() + z)) {
                        top = Math.max(top, y - 60);
                        wide = Math.max(wide, Math.max(Math.abs(x), Math.abs(z)) * 2 + 1);
                     }
                  }
               }
            }
            all++;
            out += top > 0 ? 1 : 0;
            most = Math.max(most, top);
            assertTrue(top <= 0 || top + deep <= wide + 1, r + ": " + (top + deep) + " high, " + wide + " wide");
         }
         System.out.printf("shore rocks %d deep: %d, %d out of the water, by %d at most%n", deep, all, out, most);
         assertTrue(out * 10 >= all * 3 && out * 10 <= all * 8 && most <= 5, out + " of " + all + " out, by " + most);
      }
   }

   @Test
   @DisplayName("Fewer where fewer are asked for, none where none; the same from every chunk they reach into")
   void asManyAsAsked() {
      assertEquals(0, rocks(0.0).size());
      assertTrue(rocks(0.3).size() * 2 < rocks(1.0).size());
      ShoreRocks rocks = new ShoreRocks(5L);
      int across = 0;
      List<ShoreRocks.Rock> right = rocks.near(16, 0, 31, 399, (x, z) -> 1.0, (x, z) -> 60, 60);
      for (ShoreRocks.Rock r : rocks.near(0, 0, 15, 399, (x, z) -> 1.0, (x, z) -> 60, 60)) {
         for (int z = -7; z <= 7; z++) {
            if (r.at(16, 61, r.z() + z) && r.z() + z >= 0 && r.z() + z < 400) {
               assertTrue(right.contains(r), r + " cut off at the chunk's edge");
               across++;
            }
         }
      }
      assertTrue(across > 5);
   }

   /** Every rock asked for on a floor, and the blocks round it. */
   private static List<ShoreRocks.Rock> on(ShoreRocks.Floor floor) {
      return new ShoreRocks(5L).near(0, 0, 399, 399, (x, z) -> 1.0, floor, 60);
   }

   @Test
   @DisplayName("No rock sticks in a wall or up a slope: it lies free on the floor at its foot (world 62, 94118 2407)")
   void noneInTheWalls() {
      // a wall along x = 200, its floor before it; no floor is known in it
      int by = 0;
      for (ShoreRocks.Rock r : on((x, z) -> x < 200 ? 60 : Integer.MIN_VALUE)) {
         for (int z = -ShoreRocks.REACH; z <= ShoreRocks.REACH; z++) {
            for (int x = 0; x <= ShoreRocks.REACH; x++) {
               for (int y = 62; y < 72; y++) {
                  assertTrue(r.x() + x < 200 || !r.at(r.x() + x, y, r.z() + z), r + " in the wall");
               }
            }
         }
         by += r.x() > 190 ? 1 : 0;
      }
      assertTrue(by > 20, by + " rocks at the wall's foot");
      // a steep face from x = 200 on: a block up for each block in
      for (ShoreRocks.Rock r : on((x, z) -> 60 + Math.max(0, x - 200))) {
         assertTrue(r.x() <= 202, r + " up the face");
      }
   }

   @Test
   @DisplayName("Few on a beach and in the shallows, more along the foot of a cliff; the slider makes more or none (world 61, 106642 -2092)")
   void mostlyAtTheFoot() {
      double beach = ShoreRocks.many(5.0, 1.0, 0.0, 0.0, 1.0), cliffBeach = ShoreRocks.many(-12.0, 1.0, 1.0, 0.0, 1.0), rocky = ShoreRocks.many(-12.0, 0.0, 1.0, 0.0, 1.0);
      double foot = ShoreRocks.many(-2.0, 0.0, 1.0, 1.0, 1.0), sandFoot = ShoreRocks.many(5.0, 1.0, 1.0, 1.0, 1.0);
      System.out.printf("shore rocks: beach %.2f, before a cliff's beach %.2f, rocky shallows %.2f, foot %.2f, foot on sand %.2f%n", beach, cliffBeach, rocky, foot, sandFoot);
      assertTrue(beach <= 0.03 && cliffBeach <= 0.05 && rocky <= 0.2 && foot >= 0.5 && sandFoot >= 0.25, "too many or too few");
      assertEquals(0.0, ShoreRocks.many(-2.0, 0.0, 1.0, 1.0, 0.0));
      assertEquals(2.0 * rocky, ShoreRocks.many(-12.0, 0.0, 1.0, 0.0, 2.0), 1.0E-9);
      assertEquals(0.0, ShoreRocks.many(90.0, 0.0, 1.0, 0.0, 1.0));
      // a cliff the sea has cut far back into the old land has rocks at its foot too (world 61, 105560 -1905: 72 behind the old shore)
      assertEquals(foot, ShoreRocks.many(90.0, 0.0, 1.0, 1.0, 1.0), 1.0E-9);
   }

   @Test
   @DisplayName("Rocks lie along a cliff's foot though its floor falls away from it, rolled out from the wall where there is no room (world 61, 105626 -1899)")
   void atAFallingFoot() {
      int flat = 0, falling = 0;
      for (ShoreRocks.Rock r : on((x, z) -> x < 200 ? 60 : Integer.MIN_VALUE)) {
         flat += r.x() > 188 && r.x() < 200 ? 1 : 0;
      }
      for (ShoreRocks.Rock r : on((x, z) -> x < 200 ? 60 - (int) Math.round(0.8 * (200 - x)) : Integer.MIN_VALUE)) {
         falling += r.x() > 188 && r.x() < 200 ? 1 : 0;
      }
      System.out.printf("rocks at a wall's foot: %d on a level floor, %d on a falling one%n", flat, falling);
      assertTrue(falling > 0.6 * flat && flat > 40, falling + " and " + flat);
   }
}
