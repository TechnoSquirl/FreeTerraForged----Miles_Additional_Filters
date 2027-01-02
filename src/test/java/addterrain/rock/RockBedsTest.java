package addterrain.rock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The beds and veins in bare rock (the user, world 64, 95523 287 -585: a mountain side of nothing but grey stone). */
class RockBedsTest {
   private final RockBeds beds = new RockBeds(5L);

   @Test
   @DisplayName("Most of a face is its own rock, about a third other beds, a few per cent veins")
   void shares() {
      int[] n = new int[RockBeds.Bed.values().length];
      int all = 0;
      for (int x = 0; x < 3000; x += 3) {
         for (int y = 60; y < 260; y += 3, all++) {
            n[this.beds.at(x, y, 1700 - x / 2, 0.0).ordinal()]++;
         }
      }
      StringBuilder s = new StringBuilder("ROCKBEDS");
      for (RockBeds.Bed b : RockBeds.Bed.values()) {
         s.append(' ').append(b).append(' ').append(Math.round(1000.0 * n[b.ordinal()] / all) / 10.0);
      }
      System.out.println(s);
      double own = n[RockBeds.Bed.OWN.ordinal()] / (double) all, vein = n[RockBeds.Bed.VEIN.ordinal()] / (double) all;
      assertTrue(own > 0.4 && own < 0.75, "own " + own);
      assertTrue(vein > 0.004 && vein < 0.05, "veins " + vein);
      for (RockBeds.Bed b : RockBeds.Bed.values()) {
         assertTrue(n[b.ordinal()] > 0, "no " + b);
      }
   }

   @Test
   @DisplayName("Beds run along a face: one goes on level far longer than it is thick, and no two are alike")
   void beds() {
      int along = 0, up = 0, n = 0;
      java.util.Set<Integer> thick = new java.util.HashSet<>();
      for (int x = 0; x < 2000; x++) {
         int run = 0;
         for (int y = 60; y < 200; y++, n++) {
            RockBeds.Bed b = this.beds.at(x, y, 40, 0.0);
            along += b != this.beds.at(x + 1, y, 40, 0.0) ? 1 : 0;
            boolean other = b != this.beds.at(x, y + 1, 40, 0.0);
            up += other ? 1 : 0;
            run++;
            if (other) {
               thick.add(run);
               run = 0;
            }
         }
      }
      System.out.printf("ROCKBEDS runs: %.1f blocks along, %.1f up, %d thicknesses%n", n / (double) along, n / (double) up, thick.size());
      assertTrue(along * 2.5 < up, "along " + along + " up " + up);
      assertTrue(n / up >= 2 && n / up <= 8, "beds " + n / up + " thick");
      assertTrue(thick.size() > 8);
   }

   @Test
   @DisplayName("Gullies are darker, and the same place is always the same")
   void hollows() {
      int dark = 0, darker = 0;
      for (int x = 0; x < 20000; x += 7) {
         int y = 70 + x % 90;
         dark += this.beds.at(x, y, -x, 0.0) == RockBeds.Bed.DARK ? 1 : 0;
         darker += this.beds.at(x, y, -x, 3.0) == RockBeds.Bed.DARK ? 1 : 0;
         assertEquals(this.beds.at(x, y, -x, 1.0), new RockBeds(5L).at(x, y, -x, 1.0));
      }
      assertTrue(darker > 1.3 * dark, dark + " to " + darker);
   }

   @Test
   @DisplayName("Veins pinch out and start again: none runs unbroken down a whole face like a drawn line")
   void brokenVeins() {
      int followed = 0, whole = 0;
      for (int x = 0; x < 900; x += 3) {
         for (int z = 0; z < 900; z += 9) {
            if (this.beds.at(x, 100, z, 0.0) != RockBeds.Bed.VEIN) {
               continue;
            }
            followed++;
            int px = x, pz = z, y = 101;
            for (; y < 140; y++) {
               int best = 99, bx = 0, bz = 0;
               for (int dx = -3; dx <= 3; dx++) {
                  for (int dz = -3; dz <= 3; dz++) {
                     if (dx * dx + dz * dz < best && this.beds.at(px + dx, y, pz + dz, 0.0) == RockBeds.Bed.VEIN) {
                        best = dx * dx + dz * dz;
                        bx = px + dx;
                        bz = pz + dz;
                     }
                  }
               }
               if (best == 99) {
                  break;
               }
               px = bx;
               pz = bz;
            }
            whole += y == 140 ? 1 : 0;
         }
      }
      assertTrue(followed > 40, "only " + followed + " veins");
      assertTrue(whole < 0.35 * followed, whole + " of " + followed + " unbroken over 40 blocks");
   }

   @org.junit.jupiter.api.Test
   @org.junit.jupiter.api.DisplayName("The slider: none at 0, as they come at 1, more at 2")
   void strength() {
      RockBeds plain = new RockBeds(5L), none = new RockBeds(5L, 0.0), one = new RockBeds(5L, 1.0), two = new RockBeds(5L, 2.0);
      int a = 0, b = 0;
      for (int x = 0; x < 200; x++) {
         for (int y = 50; y < 150; y++) {
            org.junit.jupiter.api.Assertions.assertEquals(RockBeds.Bed.OWN, none.at(x, y, 3, 0.0));
            org.junit.jupiter.api.Assertions.assertEquals(plain.at(x, y, 3, 0.0), one.at(x, y, 3, 0.0));
            a += one.at(x, y, 3, 0.0) == RockBeds.Bed.OWN ? 0 : 1;
            b += two.at(x, y, 3, 0.0) == RockBeds.Bed.OWN ? 0 : 1;
         }
      }
      org.junit.jupiter.api.Assertions.assertTrue(b > 1.2 * a, b + " against " + a);
   }
}
