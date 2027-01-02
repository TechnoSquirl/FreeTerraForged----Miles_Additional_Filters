package addterrain.glaciers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The glacier's form as the fork made it, on GlacierTest's made-up valley: a front that comes down to its lake in a slope, not a
 * wall; meltwater out of a tunnel through the lake and down a river that reaches his; crevasses, fissures and streams in the ice.
 */
class GlacierFormTest {
   /** Writes a line of numbers to build/glacier-stats.txt (to look at after a run). */
   static void stat(String line) {
      try {
         java.nio.file.Path p = java.nio.file.Path.of("build", "glacier-stats.txt");
         java.nio.file.Files.writeString(p, line + System.lineSeparator(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
      } catch (java.io.IOException e) {
         // only for looking at
      }
   }

   static GlacierTest.Valley valley() {
      return new GlacierTest.Valley(380.0F);
   }

   static Glacier one(GlacierTest.Valley v, long seed) {
      List<Glacier> found = new GlacierPlanner(v, seed).square(0, 0);
      assertEquals(1, found.size(), "one glacier: " + GlacierPlanner.whyText());
      Glacier g = found.get(0);
      assertFalse(g.laid(v).dead, g.laid(v).why);
      return g;
   }

   /** The top of each column as it comes out: ice, else water, else ground. */
   static int top(int[] c) {
      return c[2] != Glacier.NONE ? c[2] : c[1] != Glacier.NONE ? Math.max(c[1], c[0]) : c[0];
   }

   @Test
   @DisplayName("The lake ends round at its outlet: its water narrowing in a curve, its sloped shore going on round the end, never cut straight across")
   void lakeEndsRound() {
      GlacierTest.Valley v = valley();
      Glacier g = one(v, 1234L);
      int n = g.lx.length;
      float[] dir = g.dir(g.lx, g.lz, n - 1);
      float ex = g.lx[n - 1], ez = g.lz[n - 1], half = g.lh[n - 1];
      float[] scratch = new float[4];
      int[] wide = new int[4];
      float[] aheads = {0.0F, 0.4F * half, 0.75F * half, half + 3.0F};
      for (int k = 0; k < aheads.length; k++) {
         for (int s = -60; s <= 60; s++) {
            int x = Math.round(ex + dir[0] * aheads[k] - dir[1] * s * 0.5F), z = Math.round(ez + dir[1] * aheads[k] + dir[0] * s * 0.5F);
            float dep = g.lakeDepth(x, z, scratch);
            wide[k] += !Float.isNaN(dep) && dep > 0.0F ? 1 : 0;
         }
      }
      System.out.println("lake water across its end, half " + half + ": " + java.util.Arrays.toString(wide));
      assertTrue(wide[0] > 0, "water at its last point");
      assertTrue(wide[1] > 0 && wide[1] <= wide[0] && wide[2] < wide[1], "narrowing in a curve past its end: " + java.util.Arrays.toString(wide));
      assertEquals(0, wide[3], "no water past its round end");
      // its shore goes on round the end: a sloped bank there, not uncut land standing as a wall
      int x = Math.round(ex + dir[0] * (half + 3.0F)), z = Math.round(ez + dir[1] * (half + 3.0F));
      float dep = g.lakeDepth(x, z, scratch);
      assertTrue(!Float.isNaN(dep) && dep < 0.0F, "shore past the end: " + dep);
   }

   @Test
   @DisplayName("The front comes down to its lake in a slope: no wall of ice at its edge higher than 11, few over 6")
   void frontTapers() {
      GlacierTest.Valley v = valley();
      Glacier g = one(v, 1234L);
      Glacier.Laid l = g.laid(v);
      assertTrue(l.lake != Glacier.NONE, "a lake: " + g);
      Map<Long, int[]> cols = GlacierTest.columns(g, v);
      int[][] four = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      int edges = 0, high = 0, most = 0;
      String where = "";
      for (Map.Entry<Long, int[]> e : cols.entrySet()) {
         int[] c = e.getValue();
         int x = (int) (e.getKey() >> 32), z = (int) (long) e.getKey();
         if (c[2] == Glacier.NONE || Math.hypot(x - g.snoutX, z - g.snoutZ) > 150.0) {
            continue;
         }
         for (int[] d : four) {
            int[] n = cols.get(GlacierTest.key(x + d[0], z + d[1]));
            int nt = n == null ? v.ground(x + d[0], z + d[1]) : top(n);
            if (n != null && n[2] != Glacier.NONE) {
               continue;
            }
            int wall = c[2] - nt;
            edges++;
            high += wall > 6 ? 1 : 0;
            if (wall > most) {
               most = wall;
               where = x + " " + z;
            }
         }
      }
      stat("front: edges " + edges + ", over 6 " + high + ", highest " + most + " at " + where + "; " + g);
      assertTrue(edges > 50, "the front has an edge: " + edges);
      assertTrue(most <= 11, "the highest wall at the front: " + most + " at " + where);
      assertTrue(high < edges * 0.12, "walls over 6 at the front: " + high + " of " + edges);
   }

   @Test
   @DisplayName("Its meltwater: a tunnel under the ice, level with the lake at its mouth, across the lake and down a river that reaches his")
   void meltwaterReachesHisRiver() {
      GlacierTest.Valley v = valley();
      Glacier g = one(v, 1234L);
      Glacier.Laid l = g.laid(v);
      assertTrue(l.shore > 60, "a tunnel well up under the ice: " + l.shore);
      assertEquals(l.lake, (int) l.level[l.mouth], "level with the lake at its mouth");
      for (int i = 1; i < l.level.length; i++) {
         assertTrue(l.level[i] <= l.level[i - 1] + 0.01F, "the meltwater never runs uphill, at " + i);
      }
      // the water's columns join up, from the lake to beside his river
      Map<Long, int[]> cols = GlacierTest.columns(g, v);
      long start = -1;
      for (Map.Entry<Long, int[]> e : cols.entrySet()) {
         if (e.getValue()[1] == l.lake && e.getValue()[2] == Glacier.NONE) {
            start = e.getKey();
            break;
         }
      }
      assertTrue(start != -1, "the lake has open water");
      Set<Long> seen = new HashSet<>();
      ArrayDeque<Long> todo = new ArrayDeque<>();
      todo.add(start);
      seen.add(start);
      boolean reached = false;
      int[][] four = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      while (!todo.isEmpty() && !reached) {
         long k = todo.poll();
         int x = (int) (k >> 32), z = (int) k;
         for (int[] d : four) {
            int nx = x + d[0], nz = z + d[1];
            if (v.hisWater(nx, nz) != Finished.NONE) {
               reached = true;
               break;
            }
            long nk = GlacierTest.key(nx, nz);
            int[] n = cols.get(nk);
            if (n != null && n[1] != Glacier.NONE && seen.add(nk)) {
               todo.add(nk);
            }
         }
      }
      assertTrue(reached, "the lake's water runs all the way to his river (" + seen.size() + " water columns from the lake)");
   }

   /** Every block the fill sets in a glacier's columns: key (x, z) -> y -> kind; and each column's ice. */
   static Map<Long, Map<Integer, Byte>> blocks(Glacier g, GlacierTest.Valley v, Map<Long, int[]> ice) {
      Map<Long, Map<Integer, Byte>> out = new HashMap<>();
      Glacier.Column c = new Glacier.Column();
      float[] s = new float[4];
      for (int z = g.minZ; z <= g.maxZ; z++) {
         for (int x = g.minX; x <= g.maxX; x++) {
            if (v.hisWater(x, z) != Finished.NONE) {
               continue;
            }
            int ground = v.ground(x, z);
            c.reset(ground);
            if (!g.column(v, x, z, ground, c, s) || c.ice == Glacier.NONE) {
               continue;
            }
            Map<Integer, Byte> set = new HashMap<>();
            GlacierFill.apply(c, x, z, ground, (bx, y, bz, kind) -> set.put(y, kind));
            out.put(GlacierTest.key(x, z), set);
            ice.put(GlacierTest.key(x, z), new int[] {c.ground, c.water, c.ice, c.iceFrom});
         }
      }
      return out;
   }

   @Test
   @DisplayName("Cracks in the ice: fissures and crevasses open from its top; a tunnel with water in it under the ice")
   void cracksAndTunnels() {
      GlacierTest.Valley v = valley();
      Glacier g = one(v, 1234L);
      Map<Long, int[]> ice = new HashMap<>();
      Map<Long, Map<Integer, Byte>> all = blocks(g, v, ice);
      int cracks = 0, lidded = 0, tunnel = 0, open = 0;
      for (Map.Entry<Long, Map<Integer, Byte>> e : all.entrySet()) {
         int[] c = ice.get(e.getKey());
         Map<Integer, Byte> set = e.getValue();
         Byte at = set.get(c[2]), below = set.get(c[2] - 3);
         if (below != null && below == GlacierFill.AIR && at != null && (at == GlacierFill.AIR || at == GlacierFill.POWDER)) {
            cracks++;
            lidded += at == GlacierFill.POWDER ? 1 : 0;
         }
         // water inside the ice with ice over it: its tunnel
         for (int y = c[3]; y < c[2] - 2; y++) {
            Byte k = set.get(y), up = set.get(y + 1);
            if (k != null && k == GlacierFill.WATER && up != null && up == GlacierFill.AIR) {
               boolean roofed = false;
               for (int yy = y + 2; yy <= c[2]; yy++) {
                  Byte r = set.get(yy);
                  roofed |= r != null && r != GlacierFill.AIR && r != GlacierFill.WATER;
               }
               tunnel += roofed ? 1 : 0;
               open += roofed ? 0 : 1;
               break;
            }
         }
      }
      stat("cracks " + cracks + " (lidded " + lidded + "), tunnel " + tunnel + " (open " + open + ") in " + all.size() + " ice columns");
      assertTrue(cracks > 40, "cracks in the ice: " + cracks);
      assertTrue(lidded > 0, "some under a lid of powder snow: " + lidded);
      assertTrue(tunnel > 20, "a tunnel with its stream under the ice: " + tunnel + " (open " + open + ")");
   }

   @Test
   @DisplayName("Streams over the ice on some glaciers (a quarter none), each going down into a tunnel to the river inside; running water in the blocks")
   void streamsOnTheIce() {
      GlacierTest.Valley v = valley();
      int with = 0, without = 0, running = 0;
      for (long seed = 1; seed <= 8; seed++) {
         Glacier g = one(v, seed * 7919L);
         Glacier.Laid l = g.laid(v);
         if (l.sx.length == 0) {
            without++;
            continue;
         }
         with++;
         assertTrue(l.fx.length > 0, "the streams go down into the ice: " + g);
         for (int k = 0; k < l.sx.length; k++) {
            for (int i = 1; i < l.sl[k].length; i++) {
               assertTrue(l.sl[k][i] <= l.sl[k][i - 1], "a stream never runs uphill");
            }
         }
         if (running == 0) {
            Map<Long, int[]> ice = new HashMap<>();
            for (Map<Integer, Byte> set : blocks(g, v, ice).values()) {
               for (byte k : set.values()) {
                  running += k > GlacierFill.RUNNING ? 1 : 0;
               }
            }
         }
      }
      stat("streams: " + with + " glaciers with, " + without + " without, running water blocks " + running);
      assertTrue(with > 0, "some glaciers have streams: " + with + " with, " + without + " without");
      assertTrue(running > 0, "running water in the blocks");
   }
}
