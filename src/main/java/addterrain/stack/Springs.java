package addterrain.stack;

import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph.RiverReach;
import etcodehome.freeterraforged.world.worldgen.glacier.Extra;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The streams FreeTerraForged adds for its tall waterfalls may fall right at their spring and run on deep under the hill they came out
 * of: a slot with a dry wall at its end. Its own rivers spring from the foot of such a hill instead; so do these, here.
 */
public final class Springs {
   /** A fall (blocks) so near the spring is one at the spring; the stream is out of the hill where the land stands no higher over it. */
   private static final float FALL = 2.5F, AT_ONCE = 16.0F, OUT = 6.0F;
   /** What is left of a stream must be so long (blocks). */
   private static final float WORTH = 48.0F;

   private Springs() {
   }

   /** The plan with the streams from number from on (those added) springing in the open; the same one where all do. unit: a block of height. */
   public static HydrologyGraph open(HydrologyGraph graph, int from, float unit) {
      List<RiverReach> all = new ArrayList<>(graph.reaches.length);
      boolean same = true;
      for (int i = 0; i < graph.reaches.length; i++) {
         RiverReach r = graph.reaches[i], made = i < from ? r : open(r, unit);
         same &= made == r;
         if (made != null) {
            all.add(made);
         }
      }
      return same ? graph : new HydrologyGraph(graph.domainMinX, graph.domainMinZ, graph.domainMaxX, graph.domainMaxZ, all.toArray(new RiverReach[0]), graph.lakes, graph.deltas,
         graph.floodplains, graph.stats);
   }

   /** The stream from the foot of its hill on, itself where it springs in the open, null where too little of it is. */
   private static RiverReach open(RiverReach r, float unit) {
      int n = r.xs.length, fall = -1, tallest = -1;
      float way = 0.0F;
      for (int i = 1; i < n; i++) {
         way += far(r, i);
         float drop = r.waterY[i - 1] - r.waterY[i];
         if (fall < 0 && way <= AT_ONCE && drop >= FALL * unit) {
            fall = i;
         } else if (tallest < 0 || drop > r.waterY[tallest - 1] - r.waterY[tallest]) {
            tallest = i;
         }
      }
      if (fall < 0 || r.terrainY == null || r.terrainY[fall] - r.waterY[fall] <= OUT * unit) {
         return r;
      }
      int k = fall;
      while (k < n && r.terrainY[k] - r.waterY[k] > OUT * unit) {
         k++;
      }
      float left = 0.0F;
      for (int i = k + 1; i < n; i++) {
         left += far(r, i);
      }
      return k >= tallest || left < WORTH ? null : part(r, k);
   }

   private static float far(RiverReach r, int i) {
      return (float) Math.hypot(r.xs[i] - r.xs[i - 1], r.zs[i] - r.zs[i - 1]);
   }

   private static RiverReach part(RiverReach r, int k) {
      RiverReach made = new RiverReach(r.id, r.strahlerOrder, r.endorheic, r.distributary, r.floodplainBraid, r.floodplainReachId, cut(r.xs, k), cut(r.zs, k), cut(r.waterY, k),
         cut(r.terrainY, k), cut(r.discharge, k), cut(r.bedRadius, k), cut(r.bedDepth, k), cut(r.bankWidth, k), cut(r.vertexInfluence, k), r.maxInfluenceRadius);
      Extra e = r.extra;
      if (e != null) {
         // (the stream's own; its bowl is kept by where it lies)
         e.valleyY = cut(e.valleyY, k);
         e.open = cut(e.open, k);
         e.rock = cut(e.rock, k);
         e.rockLong = cut(e.rockLong, k);
         e.rockTail = cut(e.rockTail, k);
         e.shoe = cut(e.shoe, k);
      }
      made.extra = e;
      return made;
   }

   private static float[] cut(float[] v, int k) {
      return v == null ? null : Arrays.copyOfRange(v, k, v.length);
   }
}
