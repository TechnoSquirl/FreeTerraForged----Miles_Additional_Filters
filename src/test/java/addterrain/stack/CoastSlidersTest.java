package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.arches.SeaCave;
import addterrain.arches.SeaCaves;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The coast sliders on the land alone: at 1 everything is as it was, and each changes what it says it does. */
class CoastSlidersTest {
   /** A coast rising half a block in every block to 80. */
   private static float steep(double x, double z) {
      return (float) Math.max(-30.0, Math.min(80.0, -0.5 * x));
   }

   /** One rising faster, to 60. */
   private static float steeper(double x, double z) {
      return (float) Math.max(-30.0, Math.min(60.0, -0.8 * x));
   }

   /** A winding low coast, the sea floor six blocks under the water at once and deep farther out. */
   private static float low(double x, double z) {
      double s = x + 70.0 * Math.sin(z / 260.0) + 25.0 * Math.sin(z / 83.0);
      return (float) (s < 0.0 ? Math.min(12.0, 0.9 - 0.03 * s) : Math.max(-50.0, -6.0 - 0.25 * s));
   }

   /** The same over a shallow sea, where sand can join an islet. */
   private static float shallow(double x, double z) {
      return Math.max(low(x, z), (float) (-6.0 - 0.05 * Math.max(0.0, x + 70.0 * Math.sin(z / 260.0) + 25.0 * Math.sin(z / 83.0))));
   }

   private static final CoastCliffs.Raw STEEP = CoastSlidersTest::steep, STEEPER = CoastSlidersTest::steeper;
   private final Shore shore = new Shore(CoastSlidersTest::low, (x, z) -> 0.0), cliffShore = new Shore(CoastSlidersTest::steep, (x, z) -> 1.0);

   private static CoastCliffs cliffs(double height, double erosion, double beach, double slope) {
      return new CoastCliffs(4413L, 1.0, height, erosion, beach, slope);
   }

   private Beaches beaches(double width, double slope) {
      return new Beaches(77L, CoastSlidersTest::low, this.shore, (x, z) -> 0.0, width, slope);
   }

   private static SeaCaves caves(CoastCliffs cliffs, double many, double size) {
      return new SeaCaves(9L, 62, cliffs, (x, z) -> cliffs.place(STEEPER, x, z), (x, z) -> cliffs.apply(steeper(x, z), STEEPER, x, z), (x, z) -> false, many, size);
   }

   private static String told(SeaCave c) {
      return c + " " + c.half + " " + c.tall + " " + c.depth + " " + c.floor + " " + c.minX + " " + c.maxX + " " + c.minZ + " " + c.maxZ;
   }

   @Test
   @DisplayName("With every slider at 1 the land is bit for bit what it is without them")
   void onesAreToday() {
      CoastCliffs was = new CoastCliffs(4413L), is = cliffs(1.0, 1.0, 1.0, 1.0);
      Beaches beachWas = new Beaches(77L, CoastSlidersTest::low, this.shore, (x, z) -> 0.0), beachIs = this.beaches(1.0, 1.0);
      Shoals shoalWas = new Shoals(77L, this.shore), shoalIs = new Shoals(77L, this.shore, 1.0);
      for (int z = 0; z < 12000; z += 17) {
         for (int x = -200; x < 200; x += 3) {
            float h = steep(x, z), low = low(x, z);
            assertEquals(was.apply(h, STEEP, x, z), is.apply(h, STEEP, x, z), 0.0F);
            assertEquals(was.place(STEEP, x, z), is.place(STEEP, x, z));
            assertEquals(was.wear.apply(30.0, 1.0, 9.0, x, z, x, z, 1.0), is.wear.apply(30.0, 1.0, 9.0, x, z, x, z, 1.0), 0.0);
            assertEquals(was.shallows(STEEP, x, h, x, z), is.shallows(STEEP, x, h, x, z), 0.0);
            assertEquals(this.cliffShore.shelf(h, x, z, 5L), this.cliffShore.shelf(h, x, z, 5L, 1.0), 0.0F);
            assertEquals(beachWas.apply(low, low, x, z), beachIs.apply(low, low, x, z), 0.0F);
            assertEquals(beachWas.sand(x, z, low), beachIs.sand(x, z, low), 0.0);
            assertEquals(shoalWas.sand(x, z), shoalIs.sand(x, z), 0.0);
         }
      }
      CoastCliffs cut = new CoastCliffs(4413L);
      SeaCaves cavesWas = new SeaCaves(9L, 62, cut, (x, z) -> cut.place(STEEPER, x, z), (x, z) -> cut.apply(steeper(x, z), STEEPER, x, z), (x, z) -> false), cavesIs = caves(cut, 1.0, 1.0);
      SandBars barsWas = new SandBars(5L, CoastSlidersTest::shallow, this.shore, (x, z) -> false), barsIs = new SandBars(5L, CoastSlidersTest::shallow, this.shore, (x, z) -> false, SandBars.CHANCE * 1.0F);
      int caves = 0, bars = 0;
      for (int gz = 0; gz < 150; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            SeaCave[] a = cavesWas.square(gx, gz);
            assertEquals(Arrays.stream(a).map(CoastSlidersTest::told).toList(), Arrays.stream(cavesIs.square(gx, gz)).map(CoastSlidersTest::told).toList());
            assertEquals(Arrays.toString(barsWas.square(gx, gz)), Arrays.toString(barsIs.square(gx, gz)));
            caves += a.length;
            bars += barsWas.square(gx, gz).length;
         }
      }
      assertTrue(caves > 10 && bars > 1, caves + " caves, " + bars + " bars");
   }

   @Test
   @DisplayName("Cliff height: higher or lower cliffs along the same coasts, never raised land")
   void cliffHeight() {
      int[] median = new int[3], rows = new int[3];
      double[] by = {0.5, 1.0, 2.0};
      CoastCliffs.Raw land = (x, z) -> (float) Math.max(-30.0, Math.min(150.0, -1.2 * x));
      for (int k = 0; k < 3; k++) {
         CoastCliffs c = cliffs(by[k], 1.0, 1.0, 1.0);
         java.util.List<Integer> walls = new java.util.ArrayList<>();
         for (int z = 0; z < 60000; z += 97) {
            double most = 0.0, high = 0.0;
            for (int x = -170; x <= 0; x++) {
               float h = land.at(x, z), to = c.apply(h, land, x, z);
               assertTrue(to <= h, "raised at " + x + " " + z);
               most = Math.max(most, c.apply(land.at(x - 12, z), land, x - 12, z) - to);
               CoastCliffs.Place p = c.place(land, x, z);
               high = p == null || Math.abs(p.edge()) > 4.0 ? high : Math.max(high, p.high());
            }
            if (high > 0.0) {
               rows[k]++;
               walls.add((int) most);
            }
         }
         java.util.Collections.sort(walls);
         median[k] = walls.get(walls.size() / 2);
      }
      System.out.printf("SLIDER cliff height .5 1 2: median wall %s, rows with a cliff %s%n", Arrays.toString(median), Arrays.toString(rows));
      assertTrue(median[0] * 1.25 < median[1] && median[1] * 1.4 < median[2], "heights " + Arrays.toString(median));
      assertTrue(Math.abs(rows[0] - rows[1]) * 10 < rows[1] && Math.abs(rows[2] - rows[1]) * 10 < rows[1], "not along the same coasts: " + Arrays.toString(rows));
   }

   @Test
   @DisplayName("Cliff erosion: 0 leaves smooth faces and an even edge, 2 wears them more; no pits in the land behind")
   void cliffErosion() {
      double[] worn = new double[3], uneven = new double[3];
      int[] pits = new int[3];
      for (int k = 0; k < 3; k++) {
         CoastCliffs c = cliffs(1.0, k, 1.0, 1.0);
         int n = 0;
         for (int z = 0; z < 12000; z += 3, n++) {
            double h = c.wear.apply(25.0, 1.0, 8.0, 0.0, z, -8.0, z, 1.0);
            assertTrue(h <= 25.0 && h >= 1.0, "worn to " + h);
            assertTrue(k > 0 || h == 25.0, "worn at 0");
            worn[k] += 25.0 - h;
         }
         worn[k] /= n;
         n = 0;
         for (int z = 0; z < 30000; z += 7) {
            CoastCliffs.Place p = c.place(STEEP, -45, z), q = c.place(STEEP, -45, z + 6), r = c.place(STEEP, -45, z + 12);
            if (p != null && q != null && r != null && c.patch(0, z) > 0.99) {
               uneven[k] += Math.abs(p.edge() - 2.0 * q.edge() + r.edge());
               n++;
            }
            // (going inland the land never falls by much: no pits)
            float before = -99.0F;
            for (int x = 0; x > -170; x -= 2) {
               float h = c.apply(steep(x, z), STEEP, x, z);
               pits[k] += before > 5.0F && h < before - 3.0F ? 1 : 0;
               before = h;
            }
         }
         uneven[k] /= n;
      }
      System.out.printf("SLIDER cliff erosion 0 1 2: worn %s, edge uneven by %s, pits %s%n", Arrays.toString(worn), Arrays.toString(uneven), Arrays.toString(pits));
      assertTrue(worn[2] > 1.35 * worn[1], "worn " + Arrays.toString(worn));
      assertTrue(uneven[0] < 0.6 * uneven[1] && uneven[2] > 1.15 * uneven[1], "edge " + Arrays.toString(uneven));
      assertTrue(pits[2] <= pits[1] + 10, "pits " + Arrays.toString(pits));
   }

   @Test
   @DisplayName("Beach width: narrower or broader along low coasts and under cliffs, never ending in a line")
   void beachWidth() {
      double[] broad = new double[3], under = new double[3];
      int[] lines = new int[3];
      double[] by = {0.5, 1.0, 2.0};
      for (int k = 0; k < 3; k++) {
         Beaches b = this.beaches(by[k], 1.0);
         CoastCliffs c = cliffs(1.0, 1.0, by[k], 1.0);
         int[] last = new int[400];
         int rows = 0;
         for (int z = 0; z < 24000; z += 11) {
            int wide = 0;
            for (int x = -300; x < 110; x++) {
               float raw = low(x, z), h = b.apply(raw, raw, x, z);
               assertTrue(h <= Math.max(raw + b.dune(x, z), 0.0) + 1.0E-3, "raised by more than a dune");
               if (raw > 0.0F && !Double.isNaN(b.sand(x, z, h))) {
                  wide++;
               }
            }
            last[Math.min(399, wide)]++;
            broad[k] += wide;
            rows++;
            under[k] += c.wide(0, z);
         }
         broad[k] /= rows;
         under[k] /= rows;
         // a cut-off edge would show as many rows equally broad
         for (int w = 40; w < 400; w++) {
            lines[k] = Math.max(lines[k], last[w]);
         }
         assertTrue(lines[k] * 12 < rows, lines[k] + " of " + rows + " rows end at the same breadth");
      }
      System.out.printf("SLIDER beach width .5 1 2: low coasts %s, under cliffs %s, same breadth %s%n", Arrays.toString(broad), Arrays.toString(under), Arrays.toString(lines));
      assertTrue(broad[0] < 0.75 * broad[1] && broad[2] > 1.4 * broad[1], "low coasts " + Arrays.toString(broad));
      assertTrue(under[0] < 0.55 * under[1] && under[2] > 1.9 * under[1], "under cliffs " + Arrays.toString(under));
   }

   @Test
   @DisplayName("Sea slope: gentler or steeper off low coasts and cliffs, no walls, no land made")
   void seaSlope() {
      double[] deep = new double[3], off = new double[3];
      int[] walls = new int[3];
      double[] by = {0.5, 1.0, 2.0};
      for (int k = 0; k < 3; k++) {
         Beaches b = this.beaches(1.0, by[k]);
         int n = 0;
         for (int z = 0; z < 12000; z += 13) {
            for (int x = -130; x < 300; x++) {
               float raw = low(x, z), h = b.apply(raw, raw, x, z), next = low(x + 1, z);
               if (raw > 0.0F) {
                  continue;
               }
               assertTrue(h <= Math.max(raw, (float) -Beaches.LEAST_DEEP), "land made");
               double d = -this.shore.distance(x, z);
               if (d > 15.0 && d < 35.0) {
                  deep[k] -= h;
                  n++;
               }
               walls[k] += next <= 0.0F && Math.abs(h - b.apply(next, next, x + 1, z)) > 2.5F ? 1 : 0;
            }
         }
         deep[k] /= n;
         n = 0;
         for (int z = 0; z < 4000; z += 13) {
            for (int x = 40; x < 100; x += 3, n++) {
               off[k] -= this.cliffShore.shelf(-30.0F, x, z, 5L, by[k]);
            }
         }
         off[k] /= n;
      }
      System.out.printf("SLIDER sea slope .5 1 2: depth off low coasts %s, off cliffs %s, walls %s%n", Arrays.toString(deep), Arrays.toString(off), Arrays.toString(walls));
      assertTrue(deep[0] < 0.75 * deep[1] && deep[2] > 1.25 * deep[1], "low coasts " + Arrays.toString(deep));
      assertTrue(off[0] < 0.85 * off[1] && off[2] > 1.25 * off[1], "cliffs " + Arrays.toString(off));
      assertTrue(walls[0] <= walls[1] + 5 && walls[2] <= walls[1] + 5, "walls " + Arrays.toString(walls));
   }

   @Test
   @DisplayName("Sand bars: none at 0, more at 2, both the swells off the shore and the tombolos")
   void sandBars() {
      int[] dry = new int[3], bars = new int[3];
      for (int k = 0; k < 3; k++) {
         Shoals s = new Shoals(77L, this.shore, k);
         SandBars b = new SandBars(5L, CoastSlidersTest::shallow, this.shore, (x, z) -> false, SandBars.CHANCE * k);
         for (int z = 0; z < 60000; z += 20) {
            for (int x = -130; x < 260; x += 4) {
               double h = low(x, z) > 0.0F ? -99.0 : s.sand(x, z);
               dry[k] += h > 0.0 ? 1 : 0;
               assertTrue(k > 0 || h < -60.0, "sand at 0");
            }
         }
         for (int gz = 0; gz < 200; gz++) {
            bars[k] += b.square(-1, gz).length + b.square(0, gz).length;
         }
      }
      System.out.printf("SLIDER sand bars 0 1 2: dry %s, tombolos %s%n", Arrays.toString(dry), Arrays.toString(bars));
      assertEquals(0, dry[0] + bars[0]);
      assertTrue(dry[2] > 1.5 * dry[1] && bars[2] > 1.4 * bars[1], Arrays.toString(dry) + Arrays.toString(bars));
   }

   @Test
   @DisplayName("Sea caves: none at 0, many more at 3, still apart")
   void seaCaves() {
      int[] count = new int[4];
      CoastCliffs cut = new CoastCliffs(4413L);
      for (int k = 0; k < 4; k++) {
         SeaCaves caves = caves(cut, k, 1.0);
         java.util.List<SeaCave> all = new java.util.ArrayList<>();
         for (int gz = 0; gz < 500; gz++) {
            for (int gx = -1; gx <= 0; gx++) {
               all.addAll(Arrays.asList(caves.square(gx, gz)));
            }
         }
         count[k] = all.size();
         for (int a = 0; a < all.size(); a++) {
            for (int b = a + 1; b < all.size(); b++) {
               double way = Math.hypot(all.get(a).ox - all.get(b).ox, all.get(a).oz - all.get(b).oz);
               assertTrue(way > 40.0, way + " apart: " + all.get(a) + " and " + all.get(b));
            }
         }
      }
      System.out.printf("SLIDER sea caves 0 1 2 3: %s%n", Arrays.toString(count));
      assertEquals(0, count[0]);
      assertTrue(count[2] > 1.3 * count[1] && count[3] > 1.1 * count[2], Arrays.toString(count));
   }

   @Test
   @DisplayName("Cave size: smaller or bigger ones, about as many, the land whole over them, open all the way in, none past what is looked for")
   void caveSize() {
      double[] by = {0.5, 1.0, 1.5, 2.0}, half = new double[4], tall = new double[4];
      int[] count = new int[4], holed = new int[4];
      CoastCliffs cut = new CoastCliffs(4413L);
      for (int k = 0; k < 4; k++) {
         SeaCaves caves = caves(cut, 1.0, by[k]);
         int shut = 0;
         for (int gz = 0; gz < 400; gz++) {
            for (int gx = -1; gx <= 0; gx++) {
               for (SeaCave c : caves.square(gx, gz)) {
                  count[k]++;
                  half[k] += c.half;
                  tall[k] += c.tall;
                  for (double u = 1.0; u < 0.85 * c.depth; u++) {
                     int[] p = c.at(u);
                     shut += c.open(p[0], p[1], (x, z) -> 300) == null ? 1 : 0;
                  }
                  for (int z = c.minZ; z <= c.maxZ; z++) {
                     for (int x = c.minX; x <= c.maxX; x++) {
                        CoastCliffs.Place p = cut.place(STEEPER, x, z);
                        if (p != null && p.edge() < -8.0) {
                           int[] o = c.open(x, z, (a, b) -> 62 + Math.round(cut.apply(steeper(a, b), STEEPER, a, b)));
                           holed[k] += o != null && o[1] >= 62 + Math.round(cut.apply(steeper(x, z), STEEPER, x, z)) - 2 ? 1 : 0;
                        }
                     }
                  }
                  // found from every box it touches, however far from its square
                  for (int[] q : new int[][] {{c.minX, c.minZ}, {c.minX, c.maxZ}, {c.maxX, c.minZ}, {c.maxX, c.maxZ}}) {
                     assertTrue(Arrays.asList(caves.near(q[0], q[1], q[0], q[1])).contains(c), "not found at its corner: " + c);
                  }
               }
            }
         }
         half[k] /= count[k];
         tall[k] /= count[k];
         assertEquals(0, shut, "shut on the way in at " + by[k]);
      }
      System.out.printf("SLIDER cave size .5 1 1.5 2: %s caves, half width %s, height %s, columns holed %s%n", Arrays.toString(count), Arrays.toString(half), Arrays.toString(tall), Arrays.toString(holed));
      assertTrue(Arrays.stream(holed).max().getAsInt() <= 6, "holes in the land over them " + Arrays.toString(holed));
      assertTrue(half[0] < 0.7 * half[1] && half[2] > 1.15 * half[1] && half[3] > 1.3 * half[1], "widths " + Arrays.toString(half));
      assertTrue(tall[0] < 0.75 * tall[1] && tall[3] > 1.15 * tall[1], "heights " + Arrays.toString(tall));
      assertTrue(count[3] * 10 > count[1] * 8 && count[0] * 10 > count[1] * 8, "how many " + Arrays.toString(count));
   }

   @Test
   @DisplayName("Overhang sliders: no hollow deeper than the deepest nor, where a high cliff hangs over at all, shallower than the shallowest; eight blocks at most as they come")
   void overhangDepth() {
      for (float[] s : new float[][] {{0.0F, 8.0F}, {0.0F, 0.0F}, {5.0F, 5.0F}, {2.0F, 14.0F}, {9.0F, 4.0F}}) {
         CoastCliffs c = cliffs(1.0, 1.0, 1.0, 1.0).overhangs(s[0], s[1]);
         double most = 0.0, sum = 0.0;
         int n = 0;
         for (int z = 0; z < 12000; z += 17) {
            CoastCliffs.Place p = c.place(STEEPER, -6, z);
            if (p != null) {
               most = Math.max(most, p.under());
               sum += p.under();
               n++;
            }
         }
         System.out.printf("OVERHANG %.0f to %.0f: %.1f at most, %.2f on average%n", s[0], s[1], most, sum / n);
         double top = Math.max(s[0], s[1]);
         assertTrue(most <= top + 1.0E-6 && most >= 0.8 * top, most + " of " + top);
      }
      assertEquals(8.0F, addterrain.settings.CoastAmounts.PLAIN.overhangMost());
      assertEquals(0.0F, addterrain.settings.CoastAmounts.PLAIN.overhangLeast());
   }

   @Test
   @DisplayName("Sea caves climb little: five blocks at most on the whole way in, and only some of them (the user, world 67, 101798 66 21603)")
   void cavesRunLevel() {
      SeaCaves caves = caves(new CoastCliffs(4413L), 3.0, 1.0);
      int n = 0, climbing = 0;
      for (int gz = 0; gz < 400; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SeaCave c : caves.square(gx, gz)) {
               double most = 0.0;
               for (double t = 0.0; t <= 1.0; t += 0.05) {
                  most = Math.max(most, c.lift(t));
               }
               n++;
               climbing += most > 2.0 ? 1 : 0;
               assertTrue(most <= 5.5 && most <= 2.5 + 0.16 * c.depth, most + " up over " + c.depth + ": " + c);
            }
         }
      }
      System.out.printf("CAVES %d, %d climbing%n", n, climbing);
      assertTrue(n > 40 && climbing > 0 && climbing * 2 < n, climbing + " of " + n);
   }
}
