package addterrain.stack;

import java.util.concurrent.ConcurrentHashMap;

/**
 * A quick look whether a shore can lie near a place, so that country far from the sea is never read for one. FreeTerraForged tells land
 * from sea by its coast measure alone (controlPoint: 0 far out, 1 far in), some twenty times cheaper to work out than the land itself.
 * In cells of CELL blocks: surely land where the measure stands clear of the coast's all round, surely sea where it stands clear under
 * the shallows' and the floor lies deep (no island), else it is not known and the land has to be read.
 */
public final class Coastline {
   /** FreeTerraForged's coast measure at a place. */
   interface Measure {
      float at(double x, double z);
   }

   /** Tests only: nothing is known anywhere. */
   static volatile boolean OFF;
   static final int CELL = 64, BLOCK = 256;
   private static final int STEP = 32, N = BLOCK / STEP + 1, CELLS = BLOCK / CELL, KEPT = 1 << 16;
   /** How deep the floor of open sea lies at least (blocks), and at least with as much again as it changes over the cell. */
   private static final float DEEP = -24.0F, CLEAR = -10.0F;
   private static final byte[] LAND = new byte[CELLS * CELLS];

   static {
      java.util.Arrays.fill(LAND, (byte) 1);
   }

   private final Measure measure;
   private final Shore.Land land;
   private final float shallow, coast;
   private final ConcurrentHashMap<Long, byte[]> blocks = new ConcurrentHashMap<>();
   private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, null});

   /** shallow, coast: the measures under which all is sea (but for islands) and over which all is land. */
   Coastline(Measure measure, Shore.Land land, float shallow, float coast) {
      this.measure = measure;
      this.land = land;
      this.shallow = shallow;
      this.coast = coast;
   }

   void clear() {
      this.blocks.clear();
   }

   /** 1 where a box is surely all land, -1 where it is surely all sea, 0 where a shore may lie in it. */
   public int side(double x0, double z0, double x1, double z1) {
      int cx0 = (int) Math.floor(x0 / CELL), cz0 = (int) Math.floor(z0 / CELL), cx1 = (int) Math.floor(x1 / CELL), cz1 = (int) Math.floor(z1 / CELL);
      int side = this.cell(cx0, cz0);
      for (int cz = cz0; cz <= cz1 && side != 0; cz++) {
         for (int cx = cx0; cx <= cx1; cx++) {
            if (this.cell(cx, cz) != side) {
               return 0;
            }
         }
      }
      return side;
   }

   /** The raw land's height as the coast is read from it: a hollow under the sea's level in the middle of the land is no sea. */
   float read(float h, double x, double z) {
      return h > 0.0F || this.cell((int) Math.floor(x / CELL), (int) Math.floor(z / CELL)) <= 0 ? h : 0.5F;
   }

   private int cell(int cx, int cz) {
      if (OFF) {
         return 0;
      }
      int bx = Math.floorDiv(cx, CELLS), bz = Math.floorDiv(cz, CELLS);
      long key = Keys.of(bx, bz);
      Object[] l = this.last.get();
      byte[] b;
      if ((long) l[0] == key) {
         b = (byte[]) l[1];
      } else {
         b = this.blocks.get(key);
         if (b == null) {
            b = this.block(bx, bz);
            if (this.blocks.size() > KEPT) {
               this.blocks.clear();
            }
            this.blocks.put(key, b);
         }
         l[0] = key;
         l[1] = b;
      }
      return b[(cz - bz * CELLS) * CELLS + cx - bx * CELLS];
   }

   private byte[] block(int bx, int bz) {
      int x0 = bx * BLOCK, z0 = bz * BLOCK;
      float[] m = new float[N * N];
      java.util.Arrays.fill(m, Float.NaN);
      // far in it stands high all over: nine places tell
      float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
      for (int k = 0; k < 9; k++) {
         int i = k % 3 * (N - 1) / 2, j = k / 3 * (N - 1) / 2;
         float v = m[j * N + i] = this.measure.at(x0 + i * STEP, z0 + j * STEP);
         low = Math.min(low, v);
         high = Math.max(high, v);
      }
      if (low - Math.max(0.25F, high - low) > this.coast) {
         return LAND;
      }
      byte[] out = new byte[CELLS * CELLS];
      float[] floor = null;
      for (int c = 0; c < out.length; c++) {
         int i0 = c % CELLS * CELL / STEP, j0 = c / CELLS * CELL / STEP;
         low = Float.MAX_VALUE;
         high = -Float.MAX_VALUE;
         for (int k = 0; k < 9; k++) {
            int i = i0 + k % 3, j = j0 + k / 3, o = j * N + i;
            if (Float.isNaN(m[o])) {
               m[o] = this.measure.at(x0 + i * STEP, z0 + j * STEP);
            }
            low = Math.min(low, m[o]);
            high = Math.max(high, m[o]);
         }
         float change = Math.max(0.05F, high - low);
         if (low - change > this.coast) {
            out[c] = 1;
         } else if (high + Math.max(0.02F, high - low) < this.shallow) {
            if (floor == null) {
               floor = new float[N * N];
               java.util.Arrays.fill(floor, Float.NaN);
            }
            float deepest = Float.MAX_VALUE, top = -Float.MAX_VALUE;
            for (int k = 0; k < 9 && top < DEEP; k++) {
               int i = i0 + k % 3, j = j0 + k / 3, o = j * N + i;
               if (Float.isNaN(floor[o])) {
                  floor[o] = this.land.at(x0 + i * STEP, z0 + j * STEP);
               }
               deepest = Math.min(deepest, floor[o]);
               top = Math.max(top, floor[o]);
            }
            if (top < DEEP && top + (top - deepest) < CLEAR) {
               out[c] = -1;
            }
         }
      }
      return out;
   }
}
