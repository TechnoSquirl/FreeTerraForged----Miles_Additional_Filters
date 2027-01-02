package addterrain.falls;

import static addterrain.glaciers.GlacierMath.*;

import java.util.List;

/**
 * What a fall makes of one column of the finished land, from that column alone (so it can run on FreeTerraForged's filtered cells,
 * one region at a time, and every later stage sees it: his water placement, his river gasket, structures, Streams Reflowing):
 * <ul>
 * <li>his water in a run is lowered (Fall.lower) with its bed, so it keeps his depth, and a pool under the big fall;</li>
 * <li>the land beside it is cut back into walls rising steeply from the water to where they meet the land, so the gorge runs into the
 * hill; walls hold the highest water a few blocks upstream, so they never stand lower than water beside them;</li>
 * <li>a split fall keeps a bare rock in the middle of its lip, tapering down to the pool.</li>
 * </ul>
 * Every column only ever comes out lower (the rock stands no higher than his water was). Pure: tested without a world.
 */
public final class FallCarve {
   public static final int NONE = Integer.MIN_VALUE;

   private FallCarve() {
   }

   /**
    * A column at (x, z) with its ground's top at h and his water's top at w (NONE where he has none there). Returns null where no fall
    * changes it, else {new ground's top, new water's top (NONE: no water: a rock or land), 1 if a dividing rock}.
    */
   public static int[] column(List<Fall> falls, int x, int z, int h, int w, float[] scratch) {
      int[] out = null;
      for (Fall f : falls) {
         if (x < f.minX || x > f.maxX || z < f.minZ || z > f.maxZ) {
            continue;
         }
         if (w != NONE) {
            if (!f.holds(x, z)) {
               continue;
            }
            int g = f.lower(w, x, z);
            if (g >= w) {
               continue;
            }
            float u = f.along(w, x, z);
            f.nearest(x, z, scratch);
            if (f.kind == Fall.SPLIT && u > 0.0F && u < 0.2F && scratch[0] < Math.max(1.0F, scratch[2] - 3.0F)) {
               // the dividing rock, in the middle of a wide river
               int top = Math.min(w, (int) Math.floor(g + (w - g) * (1.0F - u / 0.2F)));
               return new int[] {Math.max(h, top), NONE, 1};
            }
            int depth = Math.max(1, w - h);
            int pool = u < 0.1F ? 2 + Math.round(2.0F * (1.0F - u / 0.1F)) : 0;
            int ground = Math.min(h, g - depth - pool);
            if (out == null || g < out[1]) {
               out = new int[] {ground, g, 0};
            }
            continue;
         }
         // the gorge's walls: steep, a little uneven, rising from the water they hold until they meet the land
         float k = 1.2F + 0.6F * noise(x / 7.0F, z / 7.0F, 977);
         float wall = f.wall(x, z, k);
         if (!Float.isNaN(wall) && wall < h && (out == null || wall < out[0])) {
            out = new int[] {(int) wall, NONE, 0};
         }
      }
      return out;
   }
}
