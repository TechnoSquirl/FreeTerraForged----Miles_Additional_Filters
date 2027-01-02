package addterrain.stack;

/**
 * How far the filters may lower the land near the sea. They change nothing at the water's edge (FineTiles.fade), so where they sank a
 * coast's plateau by 30 or 40 blocks its old edge was left standing as a rib along the shore, and headlands stood alone in front of it
 * (world 49, 112552 -3976: 34 blocks at the edge, 6 behind it). Near the sea the lowering now grows with the distance from it, SLOPE
 * blocks a block, so land never falls away behind its shore; from FROM to TO blocks off the filters come in whole.
 */
public final class BySea {
   /** The sea is looked for on a grid of STEP blocks, as far as TO blocks from a place. */
   static final int STEP = 16, FROM = 220, TO = 400;
   /** The lowering allowed at the shore (small gullies and flutes stay whole) and for each block off it. */
   static final float FREE = 4.0F, SLOPE = 0.10F;

   /** By a river or a lake the same, over a shorter way: from WATER_TO blocks off the lowering is whole. */
   static final float WATER_TO = 64.0F, WATER_FROM = 18.0F, WATER_FREE = 0.6F, WATER_SLOPE = 0.015F;

   /** How much of a lowering (blocks) stays so far from a river or lake (blocks). */
   static float byWater(float lowering, float distance) {
      if (lowering < 0.0F) {
         return -byWater(-lowering, distance);
      }
      if (distance >= WATER_TO) {
         return lowering;
      }
      float most = WATER_FREE + WATER_SLOPE * distance, near = most * (1.0F - (float) Math.exp(-lowering / most));
      float t = Math.max(0.0F, (distance - WATER_FROM) / (WATER_TO - WATER_FROM));
      return near + (lowering - near) * t * t * (3.0F - 2.0F * t);
   }

   /** The filters' detail by the sea: how much of it at most (blocks), and between which heights over the sea it comes in. */
   static final float DETAIL = 3.5F, DETAIL_FROM = 3.0F, DETAIL_TO = 12.0F;

   private BySea() {
   }

   /** The detail of a lowering kept at a place so high over the sea (blocks): all of a small one, ever less of more. */
   static float detail(float lowering, float above) {
      float t = Math.max(0.0F, Math.min(1.0F, (above - DETAIL_FROM) / (DETAIL_TO - DETAIL_FROM)));
      return t * t * (3.0F - 2.0F * t) * DETAIL * (float) Math.tanh(lowering / DETAIL);
   }

   /** What a square of n by n places is lowered at large: averaged over some 25 blocks round each. */
   static float[] broad(float[] lowered, int n) {
      float[] from = lowered;
      for (int pass = 0; pass < 4; pass++) {
         boolean across = (pass & 1) == 0;
         float[] to = new float[from.length];
         int r = 9, step = across ? 1 : n, line = across ? n : 1;
         for (int j = 0; j < n; j++) {
            float sum = 0.0F;
            for (int k = -r; k <= r; k++) {
               sum += from[j * line + Math.max(0, k) * step];
            }
            for (int i = 0; i < n; i++) {
               to[j * line + i * step] = sum / (2 * r + 1);
               sum += from[j * line + Math.min(n - 1, i + r + 1) * step] - from[j * line + Math.max(0, i - r) * step];
            }
         }
         from = to;
      }
      return from;
   }

   /** The land's height over the sea at a place (blocks), rivers aside. */
   interface Land {
      float at(int x, int z);
   }

   /** How much of a lowering (blocks, 0 or more) stays at a place so far from the sea (blocks): all of a small one, ever less of more. */
   static float kept(float lowering, float distance) {
      if (lowering < 0.0F) {
         // a lift the same: it would stand as a rib as well
         return -kept(-lowering, distance);
      }
      if (distance >= TO) {
         return lowering;
      }
      float most = FREE + SLOPE * distance;
      float near = most * (1.0F - (float) Math.exp(-lowering / most));
      float t = Math.max(0.0F, Math.min(1.0F, (distance - FROM) / (TO - FROM)));
      return near + (lowering - near) * t * t * (3.0F - 2.0F * t);
   }

   /** How far every place of a square (n by n blocks from x0, z0, both on the grid) lies from the sea, TO at most; null: no sea near. */
   static float[] distance(Land land, int x0, int z0, int n) {
      int pad = TO / STEP + 1, side = n / STEP + 2 * pad + 1;
      boolean[] sea = new boolean[side * side];
      boolean any = false;
      for (int j = 0; j < side; j++) {
         for (int i = 0; i < side; i++) {
            sea[j * side + i] = land.at(x0 + (i - pad) * STEP, z0 + (j - pad) * STEP) <= 0.0F;
            any |= sea[j * side + i];
         }
      }
      if (!any) {
         return null;
      }
      float[] d = FineTiles.toWater(sea, side, TO / (float) STEP);
      float[] out = new float[n * n];
      for (int z = 0; z < n; z++) {
         int j = z / STEP + pad;
         float fz = (z % STEP) / (float) STEP;
         for (int x = 0; x < n; x++) {
            int i = x / STEP + pad;
            float fx = (x % STEP) / (float) STEP;
            float a = d[j * side + i] * (1 - fx) + d[j * side + i + 1] * fx, b = d[(j + 1) * side + i] * (1 - fx) + d[(j + 1) * side + i + 1] * fx;
            out[z * n + x] = (a * (1 - fz) + b * fz) * STEP;
         }
      }
      return out;
   }
}
