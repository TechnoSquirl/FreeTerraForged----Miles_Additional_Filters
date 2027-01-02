package addterrain.falls;

import static addterrain.glaciers.GlacierMath.*;

/**
 * One waterfall on one of FreeTerraForged's rivers, where it runs down steep land: over the run his water drops from wTop to wBot;
 * here it keeps his level down to the lip, falls there (h1), runs on lower in a gorge carved into the slope, falls once more (h2),
 * and comes back to his own level where the run ends. Worked out on his water's levels, so it fits his river wherever his carver
 * put it: every level only ever comes out lower (carved), never higher.
 */
public final class Fall {
   public static final int PLAIN = 0, TALL = 1, SPLIT = 2;

   final int seed;
   /** His river's line over the run, a little beyond both ends: positions, his water's top (block y) and his water's half width. */
   final float[] xs, zs, ws, hw;
   final int wTop, wBot, h1, h2;
   final float u2;
   /** How far from the line his water and its banks may lie (his bed, banks and warp). */
   final float radius;
   final int kind;
   public final int lipX, lipZ;
   final int minX, minZ, maxX, maxZ;

   /** Whether it is one tall fall, as from a cliff. */
   public boolean tall() {
      return this.kind == TALL;
   }

   /** How far its water falls in all (blocks). */
   public int drop() {
      return this.h1 + Math.max(0, this.h2);
   }

   Fall(int seed, float[] xs, float[] zs, float[] ws, float[] hw, int wTop, int wBot, int h1, int h2, float radius, int kind, int lipX, int lipZ) {
      this.seed = seed;
      this.xs = xs;
      this.zs = zs;
      this.ws = ws;
      this.hw = hw;
      this.wTop = wTop;
      this.wBot = wBot;
      this.h1 = h1;
      this.h2 = h2;
      int d = wTop - wBot;
      // the second fall comes where the gorge would otherwise climb above his water (see lower)
      this.u2 = h2 <= 0 ? 2.0F : Math.min(0.6F, 0.9F * h1 / (float) (h1 + h2));
      this.radius = radius;
      this.kind = kind;
      this.lipX = lipX;
      this.lipZ = lipZ;
      float x0 = Float.MAX_VALUE, z0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, z1 = -Float.MAX_VALUE;
      for (int i = 0; i < xs.length; i++) {
         x0 = Math.min(x0, xs[i]);
         z0 = Math.min(z0, zs[i]);
         x1 = Math.max(x1, xs[i]);
         z1 = Math.max(z1, zs[i]);
      }
      int reach = (int) Math.ceil(radius) + REACH;
      this.minX = (int) Math.floor(x0) - reach;
      this.minZ = (int) Math.floor(z0) - reach;
      this.maxX = (int) Math.ceil(x1) + reach;
      this.maxZ = (int) Math.ceil(z1) + reach;
      assert d > 0;
      // what the walls beside each point hold: the highest level the water falls to over the 14 blocks upstream of it (and 4 down)
      int n = xs.length;
      float[] at = new float[n];
      for (int i = 1; i < n; i++) {
         at[i] = at[i - 1] + (float) Math.hypot(xs[i] - xs[i - 1], zs[i] - zs[i - 1]);
      }
      this.hold = new float[n];
      for (int i = 0; i < n; i++) {
         float most = -Float.MAX_VALUE;
         for (int j = 0; j < n; j++) {
            if (at[i] - at[j] <= 14.0F && at[j] - at[i] <= 4.0F) {
               most = Math.max(most, this.lowerHeld((int) Math.floor(ws[j])));
            }
         }
         this.hold[i] = most;
      }
   }

   /** The level the gorge's walls hold beside each point of the line (they never stand lower than the water beside or above them). */
   final float[] hold;

   /**
    * The lowest wall the gorge cuts at (x, z): for every stretch of the line whose water is lowered, its held level, a block, and a
    * steep rise from the edge of his water out; NaN where none is lowered near enough.
    */
   float wall(int x, int z, float steep) {
      float best = Float.NaN;
      for (int i = 0; i + 1 < this.xs.length; i++) {
         float held = Math.max(this.hold[i], this.hold[i + 1]);
         if (held >= Math.min(this.ws[i], this.ws[i + 1]) - 0.5F) {
            continue;
         }
         float ax = this.xs[i], az = this.zs[i], dx = this.xs[i + 1] - ax, dz = this.zs[i + 1] - az, l2 = dx * dx + dz * dz;
         float t = l2 <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, ((x - ax) * dx + (z - az) * dz) / l2));
         float ex = ax + dx * t - x, ez = az + dz * t - z;
         float out = (float) Math.sqrt(ex * ex + ez * ez) - lerp(this.hw[i], this.hw[i + 1], t);
         if (out > REACH) {
            continue;
         }
         float wall = (float) Math.ceil(held) + 1.0F + (float) Math.floor(steep * Math.max(0.0F, out));
         if (Float.isNaN(best) || wall < best) {
            best = wall;
         }
      }
      return best;
   }

   /** How far the gorge's walls reach back from its water at most (blocks). */
   static final int REACH = 28;

   public boolean touches(int x0, int z0, int x1, int z1) {
      return x0 <= this.maxX && x1 >= this.minX && z0 <= this.maxZ && z1 >= this.minZ;
   }

   /** Whether (x, z) lies within its radius of its line: his water there belongs to this run. */
   boolean holds(int x, int z) {
      if (x < this.minX || x > this.maxX || z < this.minZ || z > this.maxZ) {
         return false;
      }
      float r2 = this.radius * this.radius;
      for (int i = 0; i + 1 < this.xs.length; i++) {
         float ax = this.xs[i], az = this.zs[i], bx = this.xs[i + 1], bz = this.zs[i + 1];
         float dx = bx - ax, dz = bz - az, l2 = dx * dx + dz * dz;
         float t = l2 <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, ((x - ax) * dx + (z - az) * dz) / l2));
         float ex = ax + dx * t - x, ez = az + dz * t - z;
         if (ex * ex + ez * ez <= r2) {
            return true;
         }
      }
      return false;
   }

   /**
    * The nearest point of its line to (x, z): out[0] how far (blocks), out[1] his water's level there, out[2] his water's half width,
    * out[3] the highest level the water falls to within a few blocks upstream of it (walls hold that).
    */
   void nearest(int x, int z, float[] out) {
      float best = Float.MAX_VALUE;
      int bi = 0;
      float bt = 0.0F;
      for (int i = 0; i + 1 < this.xs.length; i++) {
         float ax = this.xs[i], az = this.zs[i], dx = this.xs[i + 1] - ax, dz = this.zs[i + 1] - az, l2 = dx * dx + dz * dz;
         float t = l2 <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, ((x - ax) * dx + (z - az) * dz) / l2));
         float ex = ax + dx * t - x, ez = az + dz * t - z, e = ex * ex + ez * ez;
         if (e < best) {
            best = e;
            bi = i;
            bt = t;
         }
      }
      out[0] = (float) Math.sqrt(best);
      out[1] = lerp(this.ws[bi], this.ws[bi + 1], bt);
      out[2] = lerp(this.hw[bi], this.hw[bi + 1], bt);
      float most = -Float.MAX_VALUE;
      for (int k = Math.max(0, bi - 2); k <= Math.min(this.ws.length - 1, bi + 1); k++) {
         most = Math.max(most, this.lowerPlain((int) Math.floor(this.ws[k])));
      }
      out[3] = most;
   }

   /** The highest level water at w may keep, the lip's winding taken into account (walls hold that). */
   int lowerHeld(int w) {
      if (w >= this.wTop || w <= this.wBot) {
         return w;
      }
      float u = (this.wTop - w) / (float) (this.wTop - this.wBot);
      return u <= 0.17F ? w : this.lowerPlain(w);
   }

   /** The level water at w falls to, without the lip's winding (for walls). */
   int lowerPlain(int w) {
      if (w >= this.wTop || w <= this.wBot) {
         return w;
      }
      float u = (this.wTop - w) / (float) (this.wTop - this.wBot);
      int d = this.wTop - this.wBot;
      float rest = d - this.h1 - this.h2;
      float g = this.wTop - this.h1 - (u >= this.u2 ? this.h2 : 0) - rest * u;
      return Math.max(this.wBot, Math.min(w, (int) Math.ceil(g)));
   }

   /** How far along the run (0 at the lip, 1 at its end) water at level w lies, with the lip's winding; NaN outside the run. */
   float along(int w, int x, int z) {
      if (w >= this.wTop || w <= this.wBot) {
         return Float.NaN;
      }
      float u = (this.wTop - w) / (float) (this.wTop - this.wBot);
      // the lip winds: here and there his water a block lower still keeps its level, so the edge is never a straight line
      return u - 0.16F * noise(x / 5.0F, z / 5.0F, this.seed + 1) * Math.max(0.0F, 1.0F - u / 0.25F);
   }

   /** The level his water at w comes to at (x, z): w above the lip and past the run's end, lower in between, never higher. */
   public int lower(int w, int x, int z) {
      float u = this.along(w, x, z);
      if (Float.isNaN(u) || u <= 0.0F) {
         return w;
      }
      int d = this.wTop - this.wBot;
      float rest = d - this.h1 - this.h2;
      float g = this.wTop - this.h1 - (u >= this.u2 ? this.h2 : 0) - rest * Math.min(1.0F, u);
      return Math.max(this.wBot, Math.min(w, (int) Math.ceil(g)));
   }

   @Override
   public String toString() {
      return String.format(java.util.Locale.ROOT, "%s fall at %d %d: his water %d down to %d, falls of %d and %d", this.kind == TALL ? "tall" : this.kind == SPLIT ? "split" : "plain",
         this.lipX, this.lipZ, this.wTop, this.wBot, this.h1, this.h2);
   }
}
