package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Low coasts: a shore that slopes into the sea, and the sand built up off it (spits, tombolos, barrier islands). */
class SandBarsTest {
   /** A winding low coast along z as FreeTerraForged makes it: land a block over the water, then the sea floor six under it at once. */
   private static float raw(double x, double z) {
      double s = x + 70.0 * Math.sin(z / 260.0) + 25.0 * Math.sin(z / 83.0);
      return (float) (s < 0.0 ? Math.min(12.0, 0.9 - 0.03 * s) : Math.max(-26.0, -6.0 - 0.05 * s));
   }

   private final Shore shore = new Shore(SandBarsTest::raw, (x, z) -> 0.0);
   private final Beaches beaches = new Beaches(77L, SandBarsTest::raw, this.shore, (x, z) -> 0.0);

   private float land(double x, double z) {
      float raw = raw(x, z);
      return this.beaches.apply(raw, raw, x, z);
   }

   @Test
   @DisplayName("A low coast slopes into the water: no drop at the shore (FreeTerraForged's is six blocks: world 53, 108700 -3800), no land made or lost")
   void shoreSlopes() {
      int steps = 0, was = 0, rows = 0, changed = 0;
      double sixOut = 0.0;
      for (int z = 0; z < 4000; z += 7) {
         for (int x = -260; x < 200; x++) {
            assertEquals(raw(x, z) > 0.0F, this.land(x, z) > 0.0F, "land made or lost at " + x + " " + z);
            assertTrue(this.land(x, z) <= Math.max(raw(x, z) + this.beaches.dune(x, z), -Beaches.LEAST_DEEP) + 1.0E-3, "raised over the water at " + x + " " + z);
            if (raw(x, z) > 0.0F && raw(x + 1, z) <= 0.0F) {
               rows++;
               was += raw(x, z) - raw(x + 2, z) > 3.0F ? 1 : 0;
               steps += this.land(x, z) - this.land(x + 2, z) > 3.0F ? 1 : 0;
               sixOut += this.land(x + 6, z);
            }
            changed += this.shore.distance(x, z) < -140.0 && this.land(x, z) != raw(x, z) ? 1 : 0;
         }
      }
      System.out.printf("shore: %d rows, drops over 3 blocks at the water: %d, now %d; six blocks out %.1f deep%n", rows, was, steps, -sixOut / rows);
      assertTrue(rows > 400 && was == rows);
      assertEquals(0, steps, "drops at the shore");
      assertTrue(sixOut / rows > -3.0, "too deep six blocks out: " + sixOut / rows);
      assertEquals(0, changed, "changed far out at sea");
   }

   @Test
   @DisplayName("Tombolos, some and not everywhere: low sand in the sea, sloping, from the land to an islet")
   void someTombolos() {
      SandBars bars = new SandBars(5L, SandBarsTest::raw, this.shore, (x, z) -> false);
      int squares = 0, count = 0, joined = 0, steep = 0, sand = 0;
      for (int gz = 0; gz < 120; gz++) {
         squares++;
         for (int gx = -1; gx <= 0; gx++) {
            for (SandBar b : bars.square(gx, gz)) {
               count++;
               assertTrue(b.maxX - b.minX < 2 * SandBars.REACH && b.maxZ - b.minZ < 2 * SandBars.REACH, "too great: " + b);
               assertTrue(b.minX >= gx * SandBars.GRID - SandBars.REACH && b.maxX <= (gx + 1) * SandBars.GRID + SandBars.REACH
                  && b.minZ >= gz * SandBars.GRID - SandBars.REACH && b.maxZ <= (gz + 1) * SandBars.GRID + SandBars.REACH, "reaches too far from its square: " + b);
               for (int z = b.minZ; z <= b.maxZ; z += 3) {
                  for (int x = b.minX; x <= b.maxX; x += 3) {
                     double h = b.sand(x, z), n = b.sand(x + 1, z);
                     assertTrue(h < 6.0, "sand " + h + " high: " + b);
                     if (h > -2.0 && n > -20.0) {
                        sand++;
                        steep += Math.abs(h - n) > 1.2 ? 1 : 0;
                     }
                  }
               }
               int last = b.x.length - 1;
               // grown out of the land
               joined += this.shore.distance(b.x[0], b.z[0]) > -4.0 && b.sand(b.x[2], b.z[2]) > 0.3 ? 1 : 0;
               for (int k = 0; k <= last; k++) {
                  assertTrue(Math.max(b.height(b.x[k], b.z[k]), raw(b.x[k], b.z[k])) > 0.0, "a tombolo under water on its way: " + b);
               }
               assertTrue(b.rock(b.islet[0], b.islet[1]) > 4.0, "no islet: " + b);
            }
         }
      }
      System.out.printf("tombolos: %d in %d squares of coast; %d joined; steep %d of %d%n", count, squares, joined, steep, sand);
      assertTrue(count >= 4 && count < squares / 3, count + " in " + squares);
      assertEquals(count, joined, "not where they should be");
      assertTrue(steep * 100 <= sand, "steep sand " + steep + " of " + sand);
   }

   @Test
   @DisplayName("The islet's rock runs down under the water to a deep floor as a slope (world 70, 98757 -4707: fourteen blocks sheer)")
   void isletsFoot() {
      SandBars bars = new SandBars(5L, SandBarsTest::raw, this.shore, (x, z) -> false);
      int n = 0, walls = 0;
      for (int gz = 0; gz < 60; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SandBar b : bars.square(gx, gz)) {
               for (int z = (int) b.islet[1] - 110; z < b.islet[1] + 110; z += 2) {
                  for (int x = (int) b.islet[0] - 110; x < b.islet[0] + 110; x++) {
                     double h = Math.max(-34.0, b.rock(x, z)), to = Math.max(-34.0, b.rock(x + 1, z));
                     if (Math.max(h, to) < -2.0 && h != to) {
                        n++;
                        walls += Math.abs(h - to) > 2.5 ? 1 : 0;
                     }
                  }
               }
            }
         }
      }
      System.out.printf("islets' rock under water: %d walls of %d places%n", walls, n);
      assertTrue(n > 5000 && walls * 1000 < n, walls + " walls of " + n);
   }

   @Test
   @DisplayName("Under the water the sand falls away in a slope on every side, round its ends too, down to the deep: nowhere a wall (world 59, 108854 -864)")
   void slopesOnEverySide() {
      SandBars bars = new SandBars(5L, SandBarsTest::raw, this.shore, (x, z) -> false);
      int places = 0, walls = 0, edges = 0;
      for (int gz = 0; gz < 60; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SandBar b : bars.square(gx, gz)) {
               for (int z = b.minZ; z <= b.maxZ; z += 2) {
                  for (int x = b.minX; x < b.maxX; x++) {
                     double h = b.sand(x, z), n = b.sand(x + 1, z);
                     if (h == Double.NEGATIVE_INFINITY != (n == Double.NEGATIVE_INFINITY)) {
                        // (where it ends it lies deeper than these seas)
                        edges += Math.max(h, n) > -27.0 ? 1 : 0;
                     } else if (h != Double.NEGATIVE_INFINITY && Math.max(h, n) < 0.0) {
                        places++;
                        walls += Math.abs(h - n) > 1.3 ? 1 : 0;
                     }
                  }
               }
            }
         }
      }
      System.out.printf("sand under water: %d places, %d walls, ends over the deep at %d%n", places, walls, edges);
      assertTrue(places > 100000);
      assertTrue(walls * 2000 <= places && edges * 2000 <= places, walls + " walls, " + edges + " ends, of " + places);
   }

   @Test
   @DisplayName("Along some sandy coasts a beach runs far in, nearly flat, with low dunes; along others it is narrow (balance: the user, world 59)")
   void sprawlingBeaches() {
      int rows = 0, broad = 0, steps = 0;
      double most = 0.0;
      for (int z = 0; z < 60000; z += 23) {
         int wide = 0;
         float before = Float.NaN;
         for (int x = -170; x < 110; x++) {
            float h = this.land(x, z);
            if (h > 0.0F && !Double.isNaN(this.beaches.sand(x, z, h))) {
               wide++;
               assertTrue(h <= raw(x, z) + this.beaches.dune(x, z) + 1.0E-3, "raised by more than a dune");
               steps += !Float.isNaN(before) && Math.abs(before - h) > 1.3F ? 1 : 0;
            }
            before = h;
         }
         rows++;
         broad += wide >= 25 ? 1 : 0;
         most = Math.max(most, wide);
      }
      System.out.printf("beaches: %d of %d rows broad, the broadest %.0f, %d steps%n", broad, rows, most, steps);
      assertTrue(broad * 100 >= rows * 15 && broad * 100 <= rows * 50 && most >= 45, broad + " of " + rows + ", " + most);
      assertTrue(steps * 20 <= rows, steps + " steps in " + rows);
   }

   @Test
   @DisplayName("Sand joins the beach without a line: where it meets the land it stands no higher than the land there (world 57, -1724 1620)")
   void joinsTheBeach() {
      SandBars bars = new SandBars(5L, SandBarsTest::raw, this.shore, (x, z) -> false);
      int along = 0, step = 0;
      double most = 0.0;
      for (int gz = 0; gz < 60; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SandBar b : bars.square(gx, gz)) {
               for (int z = b.minZ; z <= b.maxZ; z++) {
                  for (int x = b.minX; x <= b.maxX; x++) {
                     if (raw(x, z) <= 0.0F && raw(x - 1, z) > 0.0F && b.sand(x, z) > 0.0) {
                        double up = Math.max(this.land(x, z), bars.height(b, x, z)) - this.land(x - 1, z);
                        along++;
                        step += up > 0.5 ? 1 : 0;
                        if (up > most) {
                           most = up;
                           System.out.printf("sand at %d %d: up %.2f, sand %.2f, rock %.2f, beach %.2f, %.1f off, %s%n", x, z, up, b.sand(x, z), b.rock(x, z), this.land(x - 1, z), -this.shore.distance(x, z), b);
                        }
                     }
                  }
               }
            }
         }
      }
      System.out.printf("sand at the beach: %d columns, a step up in %d, at most %.2f%n", along, step, most);
      assertTrue(along > 100, "joined along " + along);
      assertEquals(0, step, "steps where the sand meets the beach");
   }

   @Test
   @DisplayName("Whatever thread asks first, whatever square is planned first, they are the same")
   void theSameWhoeverAsks() {
      SandBars a = new SandBars(5L, SandBarsTest::raw, this.shore, (x, z) -> false);
      SandBars b = new SandBars(5L, SandBarsTest::raw, new Shore(SandBarsTest::raw, (x, z) -> 0.0), (x, z) -> false);
      Beaches other = new Beaches(77L, SandBarsTest::raw, this.shore, (x, z) -> 0.0);
      for (int gz = 30; gz >= 0; gz--) {
         b.square(-1, gz);
      }
      for (int gz = 0; gz <= 30; gz++) {
         assertEquals(java.util.Arrays.toString(a.square(-1, gz)), java.util.Arrays.toString(b.square(-1, gz)));
      }
      for (int k = 4000; k > 0; k--) {
         double x = -200 + k * 37 % 400, z = k * 13 % 900;
         assertEquals(this.land(x, z), other.apply(raw(x, z), raw(x, z), x, z));
      }
   }
}
