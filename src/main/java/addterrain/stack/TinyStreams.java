package addterrain.stack;

import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph.DeltaFan;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph.LakeBasin;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph.RiverReach;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Leaves out the streams of FreeTerraForged's plan that are no rivers: a few dozen blocks long from nowhere to the sea, or straight down
 * a steep coast in a gorge of their own. A stream goes only as a whole, with all that runs into it; whatever a lake, a delta or a flood
 * plain belongs to stays.
 */
public final class TinyStreams {
   /** Shorter than this from its farthest spring to the sea, a stream goes; up to STEEP_LENGTH where it falls more than STEEP of its length. */
   static final double SHORT = 260.0, STEEP_LENGTH = 420.0, STEEP = 0.35;
   /** How near its last place lies to a river it runs into (blocks), and the squares these are looked up by. */
   private static final int JOIN = 14, SQUARE = 32;

   private TinyStreams() {
   }

   /** The plan without them (the same one where it has none). unit: a block of height, sea: the water's level, both as the plan's heights. */
   public static HydrologyGraph without(HydrologyGraph graph, float unit, float sea) {
      return without(graph, unit, sea, Integer.MAX_VALUE);
   }

   /** The same, but every stream from the given one on stays: FreeTerraForged adds them for its tall falls, short as they are. */
   public static HydrologyGraph without(HydrologyGraph graph, float unit, float sea, int added) {
      RiverReach[] all = graph == null ? new RiverReach[0] : graph.reaches;
      int n = all.length;
      if (n == 0) {
         return graph;
      }
      double[] length = new double[n];
      Map<Long, List<int[]>> squares = new HashMap<>();
      for (int i = 0; i < n; i++) {
         RiverReach r = all[i];
         for (int k = 0; k < r.xs.length; k++) {
            length[i] += k == 0 ? 0.0 : Math.hypot(r.xs[k] - r.xs[k - 1], r.zs[k] - r.zs[k - 1]);
            squares.computeIfAbsent(key((int) Math.floor(r.xs[k] / SQUARE), (int) Math.floor(r.zs[k] / SQUARE)), q -> new ArrayList<>()).add(new int[] {i, k});
         }
      }
      // what each runs into, and the last of them all
      int[] into = new int[n], last = new int[n];
      for (int i = 0; i < n; i++) {
         into[i] = into(all, squares, i);
      }
      double[] way = new double[n], high = new double[n], longest = new double[n], highest = new double[n];
      boolean[] keep = new boolean[n];
      for (int i = 0; i < n; i++) {
         int at = i, steps = 0;
         way[i] = length[i];
         while (into[at] >= 0 && steps++ < n) {
            at = into[at];
            way[i] += length[at];
         }
         last[i] = at;
         high[i] = all[i].xs.length == 0 ? 0.0 : (all[i].waterY[0] - sea) / unit;
         longest[at] = Math.max(longest[at], way[i]);
         highest[at] = Math.max(highest[at], high[i]);
         keep[at] |= steps >= n || all[i].distributary || all[i].floodplainBraid || all[i].endorheic || i >= added || held(graph, all[i]);
      }
      List<RiverReach> left = new ArrayList<>(n);
      for (int i = 0; i < n; i++) {
         int e = last[i];
         RiverReach r = all[e];
         boolean toSea = r.xs.length > 0 && (r.waterY[r.waterY.length - 1] - sea) / unit < 2.5;
         boolean tiny = longest[e] < SHORT || longest[e] < STEEP_LENGTH && highest[e] > STEEP * longest[e];
         if (keep[e] || !toSea || !tiny) {
            left.add(all[i]);
         }
      }
      return left.size() == n ? graph : new HydrologyGraph(graph.domainMinX, graph.domainMinZ, graph.domainMaxX, graph.domainMaxZ, left.toArray(new RiverReach[0]), graph.lakes, graph.deltas, graph.floodplains, graph.stats);
   }

   private static long key(int x, int z) {
      return (long) x << 32 ^ z & 0xFFFFFFFFL;
   }

   /** The river a stream's last place lies on, or -1. */
   private static int into(RiverReach[] all, Map<Long, List<int[]>> squares, int i) {
      RiverReach r = all[i];
      if (r.xs.length == 0) {
         return -1;
      }
      float x = r.xs[r.xs.length - 1], z = r.zs[r.zs.length - 1];
      int sx = (int) Math.floor(x / SQUARE), sz = (int) Math.floor(z / SQUARE), found = -1;
      double nearest = JOIN;
      for (int dz = -1; dz <= 1; dz++) {
         for (int dx = -1; dx <= 1; dx++) {
            for (int[] p : squares.getOrDefault(key(sx + dx, sz + dz), List.of())) {
               // (not one that only ends there too: two mouths side by side)
               if (p[0] != i && p[1] < all[p[0]].xs.length - 1) {
                  double d = Math.hypot(all[p[0]].xs[p[1]] - x, all[p[0]].zs[p[1]] - z);
                  if (d < nearest) {
                     nearest = d;
                     found = p[0];
                  }
               }
            }
         }
      }
      return found;
   }

   /** A stream in words, for the lab. */
   static String about(HydrologyGraph graph, RiverReach r, float unit, float sea) {
      int n = r.xs.length - 1;
      double length = 0.0;
      for (int k = 1; k <= n; k++) {
         length += Math.hypot(r.xs[k] - r.xs[k - 1], r.zs[k] - r.zs[k - 1]);
      }
      return String.format(java.util.Locale.ROOT, "%d: %.0f long, from %.0f %.0f (%.1f up) to %.0f %.0f (%.1f up)%s%s%s%s", r.id, length, r.xs[0], r.zs[0], (r.waterY[0] - sea) / unit, r.xs[n], r.zs[n], (r.waterY[n] - sea) / unit,
         r.distributary ? ", distributary" : "", r.floodplainBraid ? ", braid" : "", r.endorheic ? ", closed" : "", held(graph, r) ? ", held" : "");
   }

   /** Whether a lake, a delta or a flood plain belongs to it. */
   private static boolean held(HydrologyGraph graph, RiverReach r) {
      for (LakeBasin l : graph.lakes) {
         if (r.maxX > l.minX - JOIN && r.minX < l.maxX + JOIN && r.maxZ > l.minZ - JOIN && r.minZ < l.maxZ + JOIN) {
            return true;
         }
      }
      for (DeltaFan d : graph.deltas) {
         if (r.maxX > d.apexX - JOIN && r.minX < d.apexX + JOIN && r.maxZ > d.apexZ - JOIN && r.minZ < d.apexZ + JOIN) {
            return true;
         }
      }
      for (HydrologyGraph.FloodplainZone f : graph.floodplains) {
         if (f.reachId == r.id) {
            return true;
         }
      }
      return false;
   }
}
