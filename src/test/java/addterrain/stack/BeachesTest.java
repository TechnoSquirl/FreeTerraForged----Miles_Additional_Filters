package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.arches.ArchNoise;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Where a beach's sand gives way to the grass behind it (the user, world 63, 97177 391: a clean line; wanted as at 96332 1066). */
class BeachesTest {
   /** A flat low coast, its shore at x = 0, the land west of it. */
   private static float land(double x, double z) {
      return (float) (x < 0 ? Math.min(3.0, 0.6 - 0.02 * x) : -0.3 * x);
   }

   private static final Shore SHORE = new Shore(BeachesTest::land, (x, z) -> 0.0);
   private final Beaches beaches = new Beaches(31L, BeachesTest::land, SHORE, (x, z) -> -1.0);

   private boolean sand(int x, int z) {
      return !Double.isNaN(this.beaches.sand(x, z, (float) Math.round(land(x, z))));
   }

   @Test
   @DisplayName("Behind a broad beach sand and grass run into each other: tongues and bays, a speckled edge, patches, no line")
   void raggedEdge() {
      int rows = 0, mixed = 0, steps = 0, turns = 0;
      double spread = 0;
      int windows = 0;
      for (int z0 = 0; z0 < 60000 && windows < 40; z0 += 64) {
         boolean wide = true;
         for (int z = z0; z < z0 + 64; z += 16) {
            wide &= this.beaches.broad(-20, z) > 26.0;
         }
         if (!wide) {
            continue;
         }
         windows++;
         double sum = 0, sq = 0;
         for (int z = z0; z < z0 + 64; z++, rows++) {
            int first = 0, last = 0;
            for (int x = -2; x > -100; x--) {
               boolean s = this.sand(x, z);
               first = first == 0 && !s ? -x : first;
               last = s ? -x : last;
               turns += s != this.sand(x - 1, z) ? 1 : 0;
            }
            mixed += last - first;
            sum += first;
            sq += first * (double) first;
         }
         spread += Math.sqrt(Math.max(0.0, sq / 64 - sum / 64 * (sum / 64)));
      }
      System.out.printf("SANDEDGE %d rows: mixed over %.1f blocks, %.1f changes a row, the edge wanders by %.1f%n", rows, mixed / (double) rows, turns / (double) rows, spread / windows);
      assertTrue(rows > 1000, "rows " + rows);
      assertTrue(mixed > 6.0 * rows && mixed < 26.0 * rows, "mixed over " + mixed / (double) rows);
      assertTrue(turns > 2.2 * rows && turns < 9.0 * rows, "changes " + turns / (double) rows);
      assertTrue(spread / windows > 3.0, "wanders by " + spread / windows);
   }

   @Test
   @DisplayName("By the water a broad beach is all sand")
   void wholeByTheWater() {
      int bare = 0, n = 0;
      for (int z = 0; z < 60000; z += 7) {
         if (this.beaches.broad(-8, z) > 26.0) {
            for (int x = -1; x > -10; x--, n++) {
               bare += this.sand(x, z) ? 0 : 1;
            }
         }
      }
      assertTrue(n > 1000 && bare * 200 < n, bare + " bare of " + n);
   }

   @Test
   @DisplayName("Dry land level with the water has the same ragged edge (world 63, 97188 400: cut off 40 blocks in)")
   void levelWithTheWater() {
      int rows = 0, same = 0;
      for (int z = 0; z < 60000; z += 3) {
         if (this.beaches.broad(-20, z) < 26.0) {
            continue;
         }
         rows++;
         for (int x = -25; x > -60; x--) {
            same += Double.isNaN(this.beaches.sand(x, z, 0.0F)) == Double.isNaN(this.beaches.sand(x, z, 1.0F)) ? 1 : 0;
         }
      }
      assertTrue(rows > 300 && same > 0.98 * 35 * rows, same / 35.0 / rows + " the same");
   }

   /** The greatest step under the water, block by block, where the floor lies at the given height before the beach. */
   private static double steepest(Beaches beaches, Shore.Land floor, int x0, int x1, int z1) {
      double most = 0.0;
      for (int z = 0; z < z1; z += 5) {
         float was = Float.NaN;
         for (int x = x0; x < x1; x++) {
            float raw = floor.at(x, z), h = beaches.apply(raw, raw, x, z);
            most = Math.max(most, Float.isNaN(was) ? 0.0 : Math.abs(h - was));
            was = h;
         }
      }
      return most;
   }

   @Test
   @DisplayName("Where the floor falls off steeply a beach runs out into it, no line at some depth (the user, world 70: a straight wall under water)")
   void noLineOverTheDeep() {
      Shore.Land steep = (x, z) -> (float) (x < 0 ? Math.min(3.0, 0.6 - 0.02 * x) : -1.1 * x - 0.5);
      Beaches b = new Beaches(31L, steep, new Shore(steep, (x, z) -> 0.0), (x, z) -> -1.0);
      double most = steepest(b, steep, 2, 60, 3000);
      System.out.printf("BEACH over the deep: a step of %.1f at most%n", most);
      assertTrue(most < 3.0, "a step of " + most);
   }

   @Test
   @DisplayName("Round a speck of land the shore's own distances leave out a beach ends gently too, not at the edge of a tile")
   void noLineRoundASpeck() {
      Shore.Land speck = (x, z) -> (float) (Math.hypot(x - 150, z - 288) < 9.0 ? 1.0 : x < 0 ? 2.0 : -14.0);
      Beaches b = new Beaches(31L, speck, new Shore((x, z) -> x < 0 ? 2.0F : -14.0F, (x, z) -> 0.0), (x, z) -> -1.0);
      double most = 0.0;
      for (int z = 100; z < 480; z += 3) {
         float was = Float.NaN;
         for (int x = 20; x < 460; x++) {
            float raw = speck.at(x, z), h = raw > 0.0F ? Float.NaN : b.apply(raw, raw, x, z);
            most = Math.max(most, Float.isNaN(was) || Float.isNaN(h) ? 0.0 : Math.abs(h - was));
            was = h;
         }
      }
      System.out.printf("BEACH round a speck: a step of %.1f at most%n", most);
      assertTrue(most < 1.5, "a step of " + most);
   }
}
