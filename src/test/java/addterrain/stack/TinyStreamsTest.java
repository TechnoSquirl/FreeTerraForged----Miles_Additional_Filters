package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph.LakeBasin;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph.RiverReach;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Streams too short to be rivers are left out of FreeTerraForged's plan (world 57, -1984 2277: 74 blocks from nowhere to the beach). */
class TinyStreamsTest {
   private static final float UNIT = 1.0F / 256.0F, SEA = 63.0F * UNIT;

   /** A straight stream along z from one place to another, its water from so many blocks over the sea to so many. */
   private static RiverReach reach(int id, float x, float z0, float z1, float from, float to) {
      int n = Math.max(2, Math.round(Math.abs(z1 - z0) / 6.0F) + 1);
      float[] xs = new float[n], zs = new float[n], y = new float[n], one = new float[n];
      for (int k = 0; k < n; k++) {
         float t = k / (n - 1.0F);
         xs[k] = x;
         zs[k] = z0 + (z1 - z0) * t;
         y[k] = SEA + (from + (to - from) * t) * UNIT;
         one[k] = 2.0F;
      }
      return new RiverReach(id, 1, false, xs, zs, y, y, one, one, one, one, 24.0F);
   }

   private static HydrologyGraph graph(LakeBasin[] lakes, RiverReach... reaches) {
      return new HydrologyGraph(-2000, -2000, 2000, 2000, reaches, lakes, null);
   }

   private static List<Integer> left(HydrologyGraph g) {
      return Arrays.stream(TinyStreams.without(g, UNIT, SEA).reaches).map(r -> r.id).toList();
   }

   @Test
   @DisplayName("A stream of 74 blocks that rises from nowhere behind the beach goes, and so does one that falls 190 blocks in 230; a river stays")
   void tooShort() {
      assertEquals(List.of(2), left(graph(new LakeBasin[0], reach(0, 0, 74, 0, 20, 0), reach(1, 300, 231, 0, 190, 0), reach(2, 600, 900, 0, 60, 0))));
   }

   @Test
   @DisplayName("One of 167 blocks goes however its last places fall (world 59, 107605 147: a slot through the beach), one of 300 stays")
   void aSlotThroughTheBeach() {
      assertEquals(List.of(2), left(graph(new LakeBasin[0], reach(0, 0, 167, 0, 24, 0), reach(1, 300, 200, 0, 9, 0), reach(2, 600, 300, 0, 20, 0))));
   }

   @Test
   @DisplayName("After its falls are planned, one cut short goes; the short ones added for tall falls stay")
   void cutShort() {
      HydrologyGraph g = graph(new LakeBasin[0], reach(0, 0, 167, 0, 24, 0), reach(1, 300, 600, 0, 20, 0), reach(2, 900, 120, 0, 60, 0));
      assertEquals(List.of(1, 2), Arrays.stream(TinyStreams.without(g, UNIT, SEA, 2).reaches).map(r -> r.id).toList());
      assertEquals(List.of(1), left(g));
   }

   @Test
   @DisplayName("A short stream stays where it is part of a river: running into one, or one of its parts in a row")
   void partOfARiver() {
      HydrologyGraph g = graph(new LakeBasin[0], reach(0, 0, 900, 0, 60, 0), reach(1, 5, 500, 450, 40, 32), reach(2, 600, 400, 200, 20, 10), reach(3, 600, 200, 0, 10, 0));
      assertSame(g, TinyStreams.without(g, UNIT, SEA));
   }

   @Test
   @DisplayName("A tiny stream in two parts goes with both, or its upper half would end on dry land")
   void wholeStream() {
      assertEquals(List.of(2), left(graph(new LakeBasin[0], reach(0, 0, 80, 40, 20, 10), reach(1, 0, 40, 0, 10, 0), reach(2, 600, 900, 0, 60, 0))));
   }

   @Test
   @DisplayName("A lake's outlet stays however short")
   void outlet() {
      LakeBasin lake = new LakeBasin(0, SEA + 10 * UNIT, false, 30.0F, new float[] {0.0F}, new float[] {110.0F}, new float[] {4.0F});
      HydrologyGraph g = graph(new LakeBasin[] {lake}, reach(0, 0, 82, 0, 10, 0));
      assertSame(g, TinyStreams.without(g, UNIT, SEA));
   }
}
