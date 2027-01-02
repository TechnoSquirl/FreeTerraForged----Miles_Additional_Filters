package addterrain.glaciers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Where glaciers lie and what they make of the land, on a made-up mountain valley. */
class GlacierTest {
   static final int SEA = 62;
   static final int ZC = 3000;

   /**
    * A valley running east from x = 600 in square (0, 0): its floor falls 0.09 a block from y 520, its sides rise 0.35 a block up to
    * 250 over it; lowland (y 80) everywhere else. His river runs along its floor from x = 2600 on, its water a block under the floor.
    */
   record Valley(float line, float cold) implements PlanLand, Finished {
      Valley(float line) {
         this(line, 0.0F);
      }

      @Override
      public float arctic(int x, int z) {
         return this.cold;
      }

      static float floor(int x) {
         return Math.max(90.0F, 520.0F - 0.09F * (x - 600));
      }

      static boolean river(int x, int z) {
         return x >= 2600 && Math.abs(z - ZC) <= 3;
      }

      float height(int x, int z) {
         int dz = Math.abs(z - ZC);
         if (x < 0 || x > 6000) {
            return 80.0F;
         }
         float f = floor(Math.max(600, x));
         // the sides rise to a ridge 250 over the floor, then fall away outside the range
         float h = dz <= 714 ? f + 0.35F * dz : f + 250.0F - 0.35F * (dz - 714);
         if (x < 800) {
            // its head: a wall rising to the peak, falling away behind it
            h += x >= 450 ? (800 - x) * 0.8F : 280.0F - (450 - x) * 0.9F;
         }
         h = Math.max(80.0F, h);
         return river(x, z) ? floor(x) - 3.0F : h;
      }

      @Override
      public float coarse(int x, int z) {
         return this.height(x, z);
      }

      @Override
      public void fine(int x, int z, float[] out) {
         out[0] = this.height(x, z);
         out[1] = river(x, z) ? floor(x) - 1.0F : Float.NaN;
      }

      @Override
      public List<float[]> rivers(int x0, int z0, int x1, int z1) {
         List<float[]> out = new java.util.ArrayList<>();
         float[] line = new float[3 * 30];
         for (int i = 0; i < 30; i++) {
            line[3 * i] = 2600 + i * 100;
            line[3 * i + 1] = ZC;
            line[3 * i + 2] = floor(2600 + i * 100) - 1.0F;
         }
         out.add(line);
         return out;
      }

      @Override
      public float snowLine(int x, int z) {
         return this.line;
      }

      @Override
      public int seaTop() {
         return SEA;
      }

      @Override
      public int ground(int x, int z) {
         return (int) Math.floor(this.height(x, z));
      }

      @Override
      public int hisWater(int x, int z) {
         return river(x, z) ? (int) Math.floor(floor(x) - 1.0F) : NONE;
      }
   }

   static {
      GlacierPlanner.DEBUG = true;
   }

   private static Glacier one(Valley v) {
      List<Glacier> found = new GlacierPlanner(v, 1234L).square(0, 0);
      assertEquals(1, found.size(), "one glacier in the snowy valley: " + GlacierPlanner.whyText());
      return found.get(0);
   }

   @Test
   @DisplayName("A snowy valley gets one glacier; the same valley below the snow line none")
   void onlyInTheCold() {
      Glacier g = one(new Valley(380.0F));
      assertTrue(g.length > 400.0F, "it runs a long way down its valley: " + g);
      assertTrue(new GlacierPlanner(new Valley(900.0F), 1234L).square(0, 0).isEmpty(), "no glacier where the mountains stay below the snow line");
   }

   @Test
   @DisplayName("The ice stays above the snow line, never down by the woods")
   void iceAboveTheLine() {
      Valley v = new Valley(380.0F);
      Glacier g = one(v);
      float[] s = new float[4];
      int ice = 0;
      for (int z = g.minZ; z <= g.maxZ; z += 3) {
         for (int x = g.minX; x <= g.maxX; x += 3) {
            float top = g.iceAt(x, z, s);
            if (!Float.isNaN(top) && top > v.ground(x, z) + 1) {
               ice++;
               assertTrue(v.ground(x, z) >= v.line() + GlacierPlanner.BAND - 12.0F, "ice at " + x + " " + z + " on ground " + v.ground(x, z));
            }
         }
      }
      assertTrue(ice > 500, "it has ice: " + ice);
   }

   /** The columns of a glacier over its box: ground, water and ice tops. */
   static Map<Long, int[]> columns(Glacier g, Valley v) {
      Map<Long, int[]> out = new HashMap<>();
      Glacier.Column c = new Glacier.Column();
      float[] s = new float[4];
      for (int z = g.minZ; z <= g.maxZ; z++) {
         for (int x = g.minX; x <= g.maxX; x++) {
            if (v.hisWater(x, z) != Finished.NONE) {
               continue;
            }
            int ground = v.ground(x, z);
            c.reset(ground);
            if (g.column(v, x, z, ground, c, s)) {
               out.put(key(x, z), new int[] {c.ground, c.water, c.ice, c.iceFrom, ground});
            }
         }
      }
      return out;
   }

   static long key(int x, int z) {
      return (long) x << 32 ^ (z & 0xFFFFFFFFL);
   }

   @Test
   @DisplayName("Settled on the land: a lake below the ice, a river to his river, only carved, water never above the land beside it")
   void lakeAndRiver() {
      Valley v = new Valley(380.0F);
      Glacier g = one(v);
      Glacier.Laid l = g.laid(v);
      assertFalse(l.dead, l.why);
      assertTrue(l.lake != Glacier.NONE, "it has a lake: " + g);
      int ex = Math.round(g.rx[l.end]), ez = Math.round(g.rz[l.end]);
      assertTrue(v.hisWater(ex, ez) != Finished.NONE, "its river ends in his river: " + g);
      assertEquals(v.hisWater(ex, ez), l.joins, "and comes down to his water's level there: " + g);
      assertTrue(l.rw[l.end - 1] >= l.joins && l.rw[l.end - 1] <= l.joins + 2, "its last water comes down to his level, never below: " + l.rw[l.end - 1]);
      for (int i = 1; i < l.end; i++) {
         assertTrue(l.rw[i] <= l.rw[i - 1], "the river never rises downstream, at " + i);
      }
      Map<Long, int[]> cols = columns(g, v);
      int water = 0, leaks = 0, lake = 0;
      for (Map.Entry<Long, int[]> e : cols.entrySet()) {
         int[] c = e.getValue();
         assertTrue(c[0] <= c[4], "only carved");
         if (c[2] != Glacier.NONE) {
            // on its ground, or in the lake: its foot under water (or over the water where it hangs out), never floating in the air
            assertTrue(c[1] != Glacier.NONE ? c[3] >= c[0] + 1 && c[3] <= c[1] + 1 + 3 : c[3] == c[0] + 1, "ice stands on its ground or in its water: " + java.util.Arrays.toString(c));
         }
         if (c[1] == Glacier.NONE || c[2] != Glacier.NONE) {
            continue;
         }
         water++;
         lake += c[1] == l.lake ? 1 : 0;
         int x = (int) (e.getKey() >> 32), z = (int) (long) e.getKey();
         int[][] four = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
         for (int[] d : four) {
            int nx = x + d[0], nz = z + d[1];
            if (v.hisWater(nx, nz) != Finished.NONE) {
               continue;
            }
            int[] n = cols.get(key(nx, nz));
            int ground = n == null ? v.ground(nx, nz) : n[0];
            // (ice beside it holds it as well as rock)
            boolean wet = n != null && (n[1] != Glacier.NONE || n[2] != Glacier.NONE);
            if (!wet && ground < c[1]) {
               leaks++;
            }
         }
      }
      assertTrue(lake > 200, "the lake has water: " + lake);
      assertTrue(water > lake + 300, "the river has water: " + (water - lake));
      assertEquals(0, leaks, "water stands above the land beside it");
   }

   @Test
   @DisplayName("A glacier whose river can't reach water is not made at all")
   void deadEnd() {
      Valley v = new Valley(380.0F);
      Finished dry = new Finished() {
         @Override
         public int ground(int x, int z) {
            return v.ground(x, z);
         }

         @Override
         public int hisWater(int x, int z) {
            return NONE;
         }

         @Override
         public int seaTop() {
            return SEA;
         }
      };
      Glacier g = one(v);
      Glacier.Laid l = g.laid(dry);
      assertTrue(l.dead, "no glacier: " + l.why);
      Glacier.Column c = new Glacier.Column();
      c.reset(300);
      assertFalse(g.column(dry, g.snoutX, g.snoutZ, 300, c, new float[4]));
   }

   @Test
   @DisplayName("Ice blocks: snow on top for the most part, cracks at most down to the bed, nothing below its base")
   void blocks() {
      Valley v = new Valley(380.0F);
      Glacier g = one(v);
      g.laid(v);
      Glacier.Column c = new Glacier.Column();
      float[] s = new float[4];
      int tops = 0, snow = 0;
      for (int z = g.minZ; z <= g.maxZ; z += 2) {
         for (int x = g.minX; x <= g.maxX; x += 2) {
            int ground = v.ground(x, z);
            c.reset(ground);
            if (!g.column(v, x, z, ground, c, s) || c.ice == Glacier.NONE) {
               continue;
            }
            Map<Integer, Byte> set = new HashMap<>();
            GlacierFill.apply(c, x, z, ground, (bx, y, bz, kind) -> set.put(y, kind));
            int base = c.iceFrom;
            for (int y : set.keySet()) {
               assertTrue(y > Math.min(c.ground, base - 1), "nothing set below the carved ground");
            }
            Byte k = set.get(c.ice);
            tops++;
            Byte above = set.get(c.ice + 1);
            snow += k != null && k == GlacierFill.SNOW || above != null && above > GlacierFill.LAYER && above <= GlacierFill.LAYER + 8 ? 1 : 0;
         }
      }
      assertTrue(tops > 100);
      GlacierFormTest.stat("snow on top: " + snow + " of " + tops);
      assertTrue(snow > tops * 0.7, "mostly snow on top: " + snow + " of " + tops);
   }

   @Test
   @DisplayName("In deep arctic cold the meltwater stays frozen: ice over the lake (water under it where deep), the river ice to its bed; elsewhere open water")
   void frozenMeltwater() {
      for (float cold : new float[] {1.0F, 0.0F}) {
         Valley v = new Valley(380.0F, cold);
         Glacier g = one(v);
         g.laid(v);
         org.junit.jupiter.api.Assertions.assertEquals(cold > 0.5F, g.frozen, "frozen at cold " + cold);
         Glacier.Column c = new Glacier.Column();
         float[] s = new float[4];
         int lakeTops = 0, iceTops = 0, deepWater = 0, riverWater = 0, riverIce = 0;
         for (int z = g.minZ; z <= g.maxZ; z++) {
            for (int x = g.minX; x <= g.maxX; x++) {
               int ground = v.ground(x, z);
               c.reset(ground);
               if (!g.column(v, x, z, ground, c, s) || c.water == Glacier.NONE || c.ice != Glacier.NONE) {
                  continue;
               }
               Map<Integer, Byte> set = new HashMap<>();
               GlacierFill.apply(c, x, z, ground, (bx, y, bz, kind) -> set.put(y, kind));
               Byte top = set.get(c.water);
               if (c.lake) {
                  lakeTops++;
                  iceTops += top != null && top == GlacierFill.ICE ? 1 : 0;
                  for (int y = c.ground + 1; y < c.water - 1; y++) {
                     deepWater += set.get(y) != null && set.get(y) == GlacierFill.WATER ? 1 : 0;
                  }
               } else if (c.river) {
                  for (Byte k : set.values()) {
                     riverWater += k == GlacierFill.WATER || k > GlacierFill.RUNNING && k <= GlacierFill.RUNNING + 8 ? 1 : 0;
                     riverIce += k == GlacierFill.ICE ? 1 : 0;
                  }
               }
            }
         }
         System.out.printf("cold %.1f: lake tops %d (ice %d), deep water %d, river water %d, river ice %d%n", cold, lakeTops, iceTops, deepWater, riverWater, riverIce);
         assertTrue(lakeTops > 50, "lake columns: " + lakeTops);
         if (cold > 0.5F) {
            assertEquals(lakeTops, iceTops, "ice over the whole lake");
            assertTrue(deepWater > 0, "water under the ice where the lake is deep");
            assertEquals(0, riverWater, "no open water in the river");
            assertTrue(riverIce > 0, "the river frozen");
         } else {
            assertEquals(0, iceTops, "open water on the lake");
            assertEquals(0, riverIce, "open water in the river");
         }
      }
   }

   @Test
   @DisplayName("Lines are smoothed and given a point every so many blocks, ends kept")
   void smoothLine() {
      float[][] l = GlacierMath.smoothLine(new float[] {0, 10, 20}, new float[] {0, 10, 0}, 2, 1.0F);
      assertEquals(0.0F, l[0][0]);
      assertEquals(20.0F, l[0][l[0].length - 1], 1.0E-4);
      for (int i = 1; i < l[0].length; i++) {
         assertEquals(1.0, Math.hypot(l[0][i] - l[0][i - 1], l[1][i] - l[1][i - 1]), 0.3);
      }
      assertNotNull(l[1]);
   }
}
