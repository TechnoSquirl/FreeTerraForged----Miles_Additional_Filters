package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph.RiverReach;
import etcodehome.freeterraforged.world.worldgen.glacier.Extra;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The streams FreeTerraForged adds for its tall falls spring where the land is open, not in a slot under a dry wall. */
class SpringsTest {
   private static final float UNIT = 1.0F / 256.0F;

   private static RiverReach reach(int id, float[] xs, float[] water, float[] land) {
      int n = xs.length;
      float[] w = new float[n], t = new float[n], one = new float[n], open = new float[n];
      for (int i = 0; i < n; i++) {
         w[i] = water[i] * UNIT;
         t[i] = land[i] * UNIT;
         one[i] = 2.0F;
         open[i] = i;
      }
      RiverReach r = new RiverReach(id, 2, false, false, false, -1, xs, new float[n], w, t, one.clone(), one.clone(), one.clone(), one.clone(), one.clone(), 40.0F);
      r.extra = new Extra();
      r.extra.open = open;
      r.extra.valleyY = w.clone();
      return r;
   }

   private static HydrologyGraph graph(RiverReach... all) {
      return new HydrologyGraph(0, 0, 1000, 1000, all, new HydrologyGraph.LakeBasin[0], new HydrologyGraph.DeltaFan[0], new HydrologyGraph.FloodplainZone[0], null);
   }

   // the stream at 102852 3188 of World 56, every few blocks
   private static final float[] X = {0, 8, 14, 22, 30, 35, 40, 45, 49, 56, 61, 66, 90, 120, 160, 220};
   private static final float[] WATER = {299.3F, 271.1F, 270.8F, 270.4F, 269.9F, 269.6F, 261.0F, 260.8F, 251.0F, 250.7F, 250.4F, 222.1F, 220.2F, 187.8F, 155.9F, 79.7F};
   private static final float[] LAND = {300.3F, 297.2F, 292.9F, 286.6F, 278.6F, 275.1F, 271.8F, 264.8F, 260.1F, 255.4F, 252.5F, 248.9F, 224.5F, 202.9F, 179.3F, 157.3F};

   @Test
   @DisplayName("An added stream that falls at its spring springs from the foot of that hill instead")
   void springsAtTheFoot() {
      RiverReach first = reach(0, X, WATER, LAND), added = reach(1, X, WATER, LAND);
      HydrologyGraph made = Springs.open(graph(first, added), 1, UNIT);
      assertEquals(2, made.reaches.length);
      assertSame(first, made.reaches[0], "FreeTerraForged's own rivers stay as they are");
      RiverReach r = made.reaches[1];
      assertEquals(35.0F, r.xs[0]);
      assertEquals(1, r.id);
      assertTrue((r.terrainY[0] - r.waterY[0]) / UNIT < 6.0F);
      assertEquals(X.length - 5, r.xs.length);
      assertEquals(r.xs.length, r.extra.open.length);
      assertEquals(5.0F, r.extra.open[0], "what goes with each point goes along");
      assertEquals(r.waterY[0], r.extra.valleyY[0]);
      assertEquals(79.7F * UNIT, r.waterY[r.waterY.length - 1], 1.0E-6F, "the tall fall below is kept");
   }

   @Test
   @DisplayName("One that springs in the open stays the same; one that never comes out of the hill goes")
   void othersStay() {
      float[] even = new float[X.length], under = new float[X.length];
      for (int i = 0; i < X.length; i++) {
         even[i] = LAND[i] - 1.5F;
         under[i] = LAND[i] - 30.0F;
      }
      HydrologyGraph open = graph(reach(0, X, even, LAND));
      assertSame(open, Springs.open(open, 0, UNIT));
      under[0] = LAND[0] - 1.0F;
      assertEquals(0, Springs.open(graph(reach(0, X, under, LAND)), 0, UNIT).reaches.length);
   }
}
