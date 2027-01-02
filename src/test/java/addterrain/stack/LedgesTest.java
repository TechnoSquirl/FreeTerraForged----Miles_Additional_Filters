package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.arches.ArchNoise;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The rocky shores: ridges of rock running out into the water. */
class LedgesTest {
   @Test
   @DisplayName("Out to the deep they run down in a slope: nowhere cut off in a wall (world 60, 115469 -2967)")
   void noWallAtTheirEnd() {
      Ledges l = new Ledges(9L);
      int steps = 0, ends = 0;
      for (int z = 0; z < 3000; z += 3) {
         double before = l.height(30.0, z, 30.0);
         for (int x = 31; x < 260; x++) {
            double h = l.height(x, z, x);
            if (h == Double.NEGATIVE_INFINITY) {
               ends += before > -70.0 ? 1 : 0;
               break;
            }
            steps += x > 70 && before - h > 2.5 ? 1 : 0;
            before = h;
         }
      }
      assertTrue(ends == 0 && steps == 0, ends + " ends in the water, " + steps + " steps");
   }

   @Test
   @DisplayName("Long ridges, low, out of the water near the land and under it farther out, not along every shore")
   void ridges() {
      Ledges l = new Ledges(9L);
      int dry = 0, near = 0, far = 0, farDry = 0, high = 0, stretches = 0, places = 0;
      for (int z = 0; z < 6000; z += 3) {
         places++;
         stretches += l.much(0, z) > 0.5 ? 1 : 0;
         for (int x = 2; x < 60; x += 3) {
            double h = l.height(x, z, x);
            high += h > 4.5 ? 1 : 0;
            if (x < 25) {
               near++;
               dry += h > 0.5 ? 1 : 0;
            } else if (x > 48) {
               far++;
               farDry += h > 0.5 ? 1 : 0;
            }
         }
      }
      System.out.printf("ledges: along %d of %d, dry near %d of %d, far out %d of %d, too high %d%n", stretches, places, dry, near, farDry, far, high);
      assertTrue(stretches * 5 > places && stretches * 10 < 7 * places, "along " + stretches + " of " + places);
      // (at least a tenth: a third of the beds are gone, see noComb, and the others worn through, see wornUnderWater)
      assertTrue(dry * 10 > near && dry * 10 < near * 6, "dry near the land " + dry + " of " + near);
      assertTrue(farDry * 10 < far && high == 0, "far " + farDry + " of " + far + ", high " + high);
   }

   @Test
   @DisplayName("Ledges belong to shallow floors: over the deep there are none, and going down to it no wall (world 60, 112494 -490)")
   void noneOverTheDeep() {
      float last = Ledges.on(0.0F, 0.5, 1.0);
      for (double x = 0.0; x < 80.0; x += 1.0) {
         float floor = (float) (-1.5 * x);
         float h = Ledges.on(floor, -3.0, 1.0);
         org.junit.jupiter.api.Assertions.assertTrue(h >= floor && Math.abs(h - last) < 4.0F + (x == 0.0 ? 4.0F : 0.0F), "a wall at floor " + floor + ": " + last + " to " + h);
         if (floor < -34.0F) {
            org.junit.jupiter.api.Assertions.assertEquals(floor, h, 1.0E-4F);
         }
         last = h;
      }
      // on a shallow floor they are all there, and where a stretch of them begins they come up out of it bit by bit
      org.junit.jupiter.api.Assertions.assertEquals(0.5F, Ledges.on(-3.0F, 0.5, 1.0), 0.01F);
      org.junit.jupiter.api.Assertions.assertEquals(-9.0F, Ledges.on(-9.0F, 0.5, 0.0), 0.01F);
   }

   @Test
   @DisplayName("No comb: the ridges stand near here and far apart there, and many are missing (world 62, 96560 -70)")
   void noComb() {
      double spread = 0.0;
      int n = 0;
      for (long seed = 1; seed <= 20; seed++) {
         Ledges l = new Ledges(seed);
         // across the beds: the way they change the fastest
         double strike = Math.PI * ArchNoise.unit(seed ^ 0x1ED6E5L, 1, 0), c = Math.cos(strike), s = Math.sin(strike);
         java.util.List<Double> gaps = new java.util.ArrayList<>();
         double last = Double.NaN;
         boolean up = false;
         for (double w = 0.0; w < 3000.0; w += 1.0) {
            boolean dry = l.height(w * c, w * s, 14.0) > 0.3;
            if (dry && !up) {
               if (!Double.isNaN(last) && w - last > 3.0) {
                  gaps.add(w - last);
               }
               last = w;
            }
            up = dry;
         }
         double mean = gaps.stream().mapToDouble(g -> g).average().orElse(0.0);
         spread += Math.sqrt(gaps.stream().mapToDouble(g -> (g - mean) * (g - mean)).average().orElse(0.0)) / mean;
         n++;
      }
      System.out.printf("ledges: gaps between ridges spread %.2f of their mean%n", spread / n);
      assertTrue(spread / n > 0.8, "a comb: " + spread / n);
   }

   @Test
   @DisplayName("Under the water their beds break off in steps one can see over, no walls; and none runs on and on as one thin rib (world 70, 101074 -3030 and 101000 -2569)")
   void wornUnderWater() {
      int n = 0, walls = 0, longest = 0, ribs = 0;
      for (long seed = 1; seed <= 6; seed++) {
         Ledges l = new Ledges(seed);
         for (int z = 0; z < 1500; z++) {
            for (int x = 20; x < 60; x += 2) {
               double a = l.height(x, z, x), b = l.height(x + 1, z, x + 1), c = l.height(x, z + 1, x), d = Math.max(Math.abs(a - b), Math.abs(a - c));
               n++;
               walls += d > 3.0 ? 1 : 0;
            }
         }
         // along the beds: how long the same ridge stands out of the water
         double strike = Math.PI * ArchNoise.unit(seed ^ 0x1ED6E5L, 1, 0), c = Math.cos(strike), s = Math.sin(strike);
         for (double w = 0.0; w < 2400.0; w += 4.0) {
            int run = 0;
            for (double a = 0.0; a < 400.0; a += 1.0) {
               boolean dry = false;
               for (double e = -5.0; e <= 5.0 && !dry; e += 1.0) {
                  dry = l.height((w + e) * c - a * s, (w + e) * s + a * c, 12.0) > 0.0;
               }
               run = dry ? run + 1 : 0;
               longest = Math.max(longest, run);
               ribs += run == 45 ? 1 : 0;
            }
         }
      }
      System.out.printf("ledges: %d walls of %d places, the longest ridge %d, %d over 45 long%n", walls, n, longest, ribs);
      assertTrue(walls * 1000 < n, walls + " walls of " + n);
      assertTrue(ribs < 1400 && longest < 200, "ribs " + ribs + ", the longest " + longest);
   }

   @Test
   @DisplayName("Over a floor that is deep close in the rock follows it down: where a stretch of ledges begins there is no wall")
   void followsTheFloor() {
      for (double floor = -3.0; floor > -30.0; floor -= 1.0) {
         float up = Ledges.on((float) floor, 1.5, 1.0) - (float) floor;
         assertTrue(up < 7.5, up + " up from " + floor);
      }
      // (over a shallow one it stands as high as it is)
      assertTrue(Ledges.on(-2.0F, 1.5, 1.0) > 1.4F);
   }
}
