package addterrain.glaciers;

import static addterrain.glaciers.GlacierMath.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One valley glacier, its lake and its river, in absolute heights (block y), worked out once from the land before the filters
 * (GlacierPlanner) and then laid on the finished land (settle): the ice is a surface that stands in its valley, so there is ice
 * wherever it is above the ground; the lake is carved into the valley below the ice's front and holds its water by the ground round
 * it; the river runs from the lake's end, carved down the land, to one of FreeTerraForged's rivers or the sea. Nothing here ever
 * raises the ground.
 *
 * <p>Settling also lays out the meltwater (as the fork's glaciers had it): a line from far up under the ice, through the tunnel it
 * has melted there and out of the cave in the ice's front, across the lake and down the river; a second tunnel that joins the first;
 * the streams that run over the ice and the tunnels they melt down to the river inside it. The front comes down to the lake in a
 * long broken slope (GlacierShape), never in a wall.
 */
public final class Glacier {
   /** The ice grid's cells (blocks). */
   static final int CELL = 8;
   static final int NONE = Finished.NONE;
   static final float NO_ICE = -1.0E6F;
   /** The meltwater's line has a point every so many blocks. */
   static final float STEP = 4.0F;
   /** How far up under the ice its tunnel reaches (points of the meltwater's line). */
   static final int TUNNEL = 110;
   /** In unit tests: no log. */
   static boolean TESTING = false;

   /** The land the glacier was planned on (before the filters): its valley without the bumps the filters add. */
   public interface Bed {
      float at(float x, float z);
   }

   final int seed;
   /** The trunk, head first, a point every few blocks: position, the ice's surface (y), how far the valley holds it to the left and right. */
   final float[] tx, tz, ts, wl, wr;
   /** The ice's surface on a grid of CELL blocks from (gx0, gz0); along: blocks from the head; side: blocks from the trunk; bed: the planned land. */
   final int gx0, gz0, gw, gh;
   final float[] surface, along, side, reachOf, bed;
   final float length;
   /**
    * Where on it the year's snow just melts away (its equilibrium line): about a third of its length up from its foot. Below it the
    * ice is bare in places and streams run over it; above it, it lies under snow.
    */
   final float snowLine;
   /** Its meltwater frozen (lake and river ice): its lake lies about as high as snow lies all year (arctic cold). */
   boolean frozen;
   /** The lake's line, from under the ice's front down to its outlet, and its half widths; null with no lake. */
   final float[] lx, lz, lh;
   final int plannedLevel;
   /** The river's line, from the lake's outlet (or the ice's end) down, a point every block, and its half widths. */
   final float[] rx, rz, rh;
   public final int snoutX, snoutZ;
   final int minX, minZ, maxX, maxZ;
   /** The highest the ice's top can be: no block of this glacier is above it. */
   final int topY;
   private volatile Laid laid;

   Glacier(int seed, Bed bedLand, float[] tx, float[] tz, float[] ts, float[] wl, float[] wr, float[] lx, float[] lz, float[] lh,
           int plannedLevel, float[] rx, float[] rz, float[] rh) {
      this.seed = seed;
      this.tx = tx;
      this.tz = tz;
      this.ts = ts;
      this.wl = wl;
      this.wr = wr;
      this.lx = lx;
      this.lz = lz;
      this.lh = lh;
      this.plannedLevel = plannedLevel;
      this.rx = rx;
      this.rz = rz;
      this.rh = rh;
      int n = tx.length;
      this.snoutX = Math.round(tx[n - 1]);
      this.snoutZ = Math.round(tz[n - 1]);
      float len = 0.0F;
      float[] at = new float[n];
      for (int i = 1; i < n; i++) {
         len += (float) Math.hypot(tx[i] - tx[i - 1], tz[i] - tz[i - 1]);
         at[i] = len;
      }
      this.length = len;
      // the ice's box: the trunk and how far it spreads
      float x0 = Float.MAX_VALUE, z0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, z1 = -Float.MAX_VALUE, top = -Float.MAX_VALUE;
      for (int i = 0; i < n; i++) {
         float r = Math.max(wl[i], wr[i]) + 60.0F;
         x0 = Math.min(x0, tx[i] - r);
         z0 = Math.min(z0, tz[i] - r);
         x1 = Math.max(x1, tx[i] + r);
         z1 = Math.max(z1, tz[i] + r);
         top = Math.max(top, ts[i]);
      }
      this.gx0 = (int) Math.floor(x0 / CELL) * CELL;
      this.gz0 = (int) Math.floor(z0 / CELL) * CELL;
      this.gw = (int) Math.ceil((x1 - this.gx0) / CELL) + 2;
      this.gh = (int) Math.ceil((z1 - this.gz0) / CELL) + 2;
      this.surface = new float[this.gw * this.gh];
      this.along = new float[this.gw * this.gh];
      this.side = new float[this.gw * this.gh];
      this.reachOf = new float[this.gw * this.gh];
      this.bed = new float[this.gw * this.gh];
      this.spread(at);
      // where the nearest point of the trunk jumps (round a bend) the surface would step: smoothed over a dozen blocks
      blur(this.surface, this.gw, this.gh);
      for (int j = 0; j < this.gh; j++) {
         for (int i = 0; i < this.gw; i++) {
            this.bed[j * this.gw + i] = bedLand == null ? this.surface[j * this.gw + i] - 20.0F : bedLand.at(this.gx0 + i * CELL, this.gz0 + j * CELL);
         }
      }
      this.topY = (int) Math.ceil(top) + 5;
      this.snowLine = ts[(int) (0.65F * (n - 1))];
      int bx0 = this.gx0, bz0 = this.gz0, bx1 = this.gx0 + this.gw * CELL, bz1 = this.gz0 + this.gh * CELL;
      if (lx != null) {
         for (int i = 0; i < lx.length; i++) {
            bx0 = Math.min(bx0, (int) (lx[i] - lh[i] - SHORE - 4));
            bz0 = Math.min(bz0, (int) (lz[i] - lh[i] - SHORE - 4));
            bx1 = Math.max(bx1, (int) (lx[i] + lh[i] + SHORE + 4));
            bz1 = Math.max(bz1, (int) (lz[i] + lh[i] + SHORE + 4));
         }
      }
      for (int i = 0; i < rx.length; i++) {
         bx0 = Math.min(bx0, (int) (rx[i] - BANK - rh[i]));
         bz0 = Math.min(bz0, (int) (rz[i] - BANK - rh[i]));
         bx1 = Math.max(bx1, (int) (rx[i] + BANK + rh[i]));
         bz1 = Math.max(bz1, (int) (rz[i] + BANK + rh[i]));
      }
      this.minX = bx0;
      this.minZ = bz0;
      this.maxX = bx1;
      this.maxZ = bz1;
   }

   /** How far a river's banks may be cut back from its water (blocks): deep cuts slope back one block across per block down. */
   static final int BANK = 24;

   public boolean touches(int x0, int z0, int x1, int z1) {
      return x0 <= this.maxX && x1 >= this.minX && z0 <= this.maxZ && z1 >= this.minZ;
   }

   /** The ice's surface at every cell of its grid, from the trunk: level across the valley, ending where the valley's sides rise above it. */
   private void spread(float[] at) {
      int n = this.tx.length;
      for (int j = 0; j < this.gh; j++) {
         for (int i = 0; i < this.gw; i++) {
            float px = this.gx0 + i * CELL, pz = this.gz0 + j * CELL;
            int best = -1;
            float bestD = Float.MAX_VALUE;
            for (int k = 0; k < n; k++) {
               float d = (px - this.tx[k]) * (px - this.tx[k]) + (pz - this.tz[k]) * (pz - this.tz[k]);
               if (d < bestD) {
                  bestD = d;
                  best = k;
               }
            }
            int c = j * this.gw + i;
            int a = Math.max(0, best - 1), b = Math.min(n - 1, best + 1);
            float dx = this.tx[b] - this.tx[a], dz = this.tz[b] - this.tz[a], dl = (float) Math.hypot(dx, dz);
            if (dl <= 0.0F) {
               dx = 1.0F;
               dz = 0.0F;
               dl = 1.0F;
            }
            dx /= dl;
            dz /= dl;
            float ox = px - this.tx[best], oz = pz - this.tz[best];
            float ahead = ox * dx + oz * dz, across = ox * -dz + oz * dx;
            float s = at[best] + ahead;
            float d = Math.abs(across);
            float reach = across >= 0.0F ? this.wl[best] : this.wr[best];
            float top = this.ts[best];
            // the surface falls away, never ends in a cut: past its front (where its lake or its thinning on the land shapes the end;
            // see GlacierShape) and above its head, and beyond where its valley holds it, so its edge is wherever it meets the land
            if (best == n - 1 && ahead > 0.0F) {
               top -= 0.45F * ahead + 0.035F * ahead * ahead;
            } else if (best == 0 && ahead < -8.0F) {
               top -= 0.3F * (ahead + 8.0F) * (ahead + 8.0F);
            }
            top -= 0.0015F * d * d;
            if (d > reach) {
               top -= 0.1F * (d - reach) * (d - reach);
            }
            this.surface[c] = Math.max(NO_ICE, top);
            this.along[c] = s;
            this.side[c] = across;
            this.reachOf[c] = reach;
         }
      }
   }

   /** Smooths a grid (a 1-2-1 kernel, twice each way). */
   static void blur(float[] v, int w, int h) {
      float[] t = new float[v.length];
      for (int pass = 0; pass < 2; pass++) {
         for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
               t[j * w + i] = 0.25F * v[j * w + Math.max(0, i - 1)] + 0.5F * v[j * w + i] + 0.25F * v[j * w + Math.min(w - 1, i + 1)];
            }
         }
         for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
               v[j * w + i] = 0.25F * t[Math.max(0, j - 1) * w + i] + 0.5F * t[j * w + i] + 0.25F * t[Math.min(h - 1, j + 1) * w + i];
            }
         }
      }
   }

   /** Whether a point lies inside the ice's grid (with room for its smoothing). */
   boolean onGrid(float x, float z) {
      float fx = (x - this.gx0) / CELL, fz = (z - this.gz0) / CELL;
      return fx >= 1.0F && fz >= 1.0F && fx <= this.gw - 2.001F && fz <= this.gh - 2.001F;
   }

   /**
    * The ice's smooth surface at a point (a B-spline over its grid: no seams), NaN off the grid. Writes along, side and how far the
    * valley holds it there into out[0], out[1], out[3].
    */
   float smoothAt(float x, float z, float[] out) {
      if (!this.onGrid(x, z)) {
         return Float.NaN;
      }
      float fx = (x - this.gx0) / CELL, fz = (z - this.gz0) / CELL;
      int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
      float ax = fx - ix, az = fz - iz;
      int c = iz * this.gw + ix;
      if (out != null) {
         out[0] = lerp(lerp(this.along[c], this.along[c + 1], ax), lerp(this.along[c + this.gw], this.along[c + this.gw + 1], ax), az);
         out[1] = lerp(lerp(this.side[c], this.side[c + 1], ax), lerp(this.side[c + this.gw], this.side[c + this.gw + 1], ax), az);
         out[3] = lerp(lerp(this.reachOf[c], this.reachOf[c + 1], ax), lerp(this.reachOf[c + this.gw], this.reachOf[c + this.gw + 1], ax), az);
      }
      return smoothSample(this.surface, this.gw, this.gh, fx, fz);
   }

   /** The land the ice lies on as it was planned (its valley without the filters' bumps). */
   float bedAt(float x, float z) {
      float fx = Math.max(0.0F, Math.min(this.gw - 1.001F, (x - this.gx0) / CELL)), fz = Math.max(0.0F, Math.min(this.gh - 1.001F, (z - this.gz0) / CELL));
      int ix = (int) fx, iz = (int) fz;
      float ax = fx - ix, az = fz - iz;
      int c = iz * this.gw + ix;
      return lerp(lerp(this.bed[c], this.bed[c + 1], ax), lerp(this.bed[c + this.gw], this.bed[c + this.gw + 1], ax), az);
   }

   /** How thick the ice is as planned (blocks over the planned land), 0 off it. */
   float thickAt(float x, float z) {
      float s = this.smoothAt(x, z, null);
      return Float.isNaN(s) ? 0.0F : Math.max(0.0F, s - this.bedAt(x, z));
   }

   /** The ice's surface at a column as the blocks get it, NaN where there is none (for tests and probes: on the planned land). */
   float iceAt(int x, int z, float[] out) {
      Laid l = this.laid;
      float s = l == null ? this.smoothAt(x, z, out) : GlacierShape.top(this, l, x, z, this.bedAt(x, z), out);
      return Float.isNaN(s) || s <= NO_ICE ? Float.NaN : s;
   }

   // ------------------------------------------------------------------------------------------ laid on the finished land

   /** What settling worked out: the lake's level (NONE: no lake), the river's water at each point, where it ends; dead: nothing is made. */
   static final class Laid {
      boolean dead;
      String why = "";
      int lake = NONE;
      int[] rw;
      /** The level each point's banks hold: the highest water a few points upstream (the lake's by the outlet). */
      int[] bank;
      int[] reach;
      int end;
      int joins;
      /** The river's points near each 8-block square of the land. */
      Map<Long, int[]> buckets = new HashMap<>();
      long nanos;

      /**
       * The meltwater's line, a point every STEP blocks: up under the ice (its tunnel), from shore on across the lake (to lakeEnd), then
       * down its river; mouth: the point at the ice's front (where its cave opens); level: the water's height all along it.
       */
      float[] px, pz, level;
      int shore, mouth, lakeEnd;
      /** The lake's level, or where there is no lake the river's first water. */
      int lakeTop;
      float lakeWide;
      /** A second tunnel that joins the first. */
      float[] bx = new float[0], bz = new float[0], bl = new float[0];
      /** The streams over the ice, from their heads down, a point every 2 blocks: position, water's height, how far grown (0 a rill, 1 full). */
      float[][] sx = new float[0][], sz = new float[0][], sl = new float[0][], sg = new float[0][];
      /** The tunnels the streams melted down to the river inside the ice: from where each joins it up to the surface. */
      float[][] fx = new float[0][], fz = new float[0][], fl = new float[0][];
   }

   /** The settled state, worked out the first time it is asked for (once per glacier, on whatever thread asks). */
   Laid laid(Finished land) {
      Laid l = this.laid;
      if (l == null) {
         synchronized (this) {
            l = this.laid;
            if (l == null) {
               long t0 = System.nanoTime();
               l = this.settle(land);
               l.nanos = System.nanoTime() - t0;
               this.laid = l;
               if (!TESTING) {
                  addterrain.AdditionalTerrain.LOG.info("Additional Terrain: glacier laid on the land in {} ms: {}", l.nanos / 1000000L, this);
               }
            }
         }
      }
      return l;
   }

   boolean settled() {
      return this.laid != null;
   }

   private Laid settle(Finished land) {
      Laid l = new Laid();
      int sea = land.seaTop();
      if (this.lx != null) {
         // the rim: every column beside the lake's water that is not in it (as the columns will lay it), but where its river leaves
         int rim = Integer.MAX_VALUE;
         boolean his = false;
         int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
         for (int k = 0; k < this.lx.length; k++) {
            int r = (int) Math.ceil(this.lh[k] * 1.15F) + 3;
            x0 = Math.min(x0, (int) this.lx[k] - r);
            z0 = Math.min(z0, (int) this.lz[k] - r);
            x1 = Math.max(x1, (int) this.lx[k] + r);
            z1 = Math.max(z1, (int) this.lz[k] + r);
         }
         int w = x1 - x0 + 1, h = z1 - z0 + 1;
         boolean[] in = new boolean[w * h];
         float[] scratch = new float[4];
         for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
               float dep = this.lakeDepth(x, z, scratch);
               in[(z - z0) * w + x - x0] = !Float.isNaN(dep) && dep > 0.0F;
            }
         }
         int[][] four = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
         for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
               if (!in[(z - z0) * w + x - x0]) {
                  continue;
               }
               his |= land.hisWater(x, z) != NONE;
               for (int[] d : four) {
                  int nx = x + d[0], nz = z + d[1];
                  boolean inside = nx >= x0 && nx <= x1 && nz >= z0 && nz <= z1 && in[(nz - z0) * w + nx - x0];
                  if (inside || this.nearOutlet(nx, nz)) {
                     continue;
                  }
                  rim = Math.min(rim, land.ground(nx, nz));
                  his |= land.hisWater(nx, nz) != NONE;
               }
            }
         }
         int level = rim - 1;
         if (his) {
            l.why += "lake: his water in it; ";
         } else if (level < this.plannedLevel - 16 || level <= sea + 1) {
            l.why += "lake: rim too low (" + level + " for " + this.plannedLevel + "); ";
         } else {
            l.lake = level;
         }
      }
      int n = this.rx.length;
      l.rw = new int[n];
      l.reach = new int[n];
      int w = l.lake != NONE ? l.lake : land.ground(Math.round(this.rx[0]), Math.round(this.rz[0])) - 1;
      int end = -1, join = NONE;
      for (int i = 0; i < n; i++) {
         int cx = Math.round(this.rx[i]), cz = Math.round(this.rz[i]);
         int hw = land.hisWater(cx, cz);
         if (hw != NONE) {
            end = i;
            join = hw;
            break;
         }
         int g = land.ground(cx, cz);
         if (g < sea) {
            end = i;
            join = sea;
            break;
         }
         float[] dir = this.dir(this.rx, this.rz, i);
         int least = g;
         float half = this.rh[i] + 1.0F;
         for (float d = 1.0F; d <= half + 0.01F; d += 1.0F) {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
               int gx = Math.round(this.rx[i] - dir[1] * d * sgn), gz = Math.round(this.rz[i] + dir[0] * d * sgn);
               int gg = land.ground(gx, gz);
               if (land.hisWater(gx, gz) == NONE) {
                  least = Math.min(least, gg);
               }
            }
         }
         w = Math.min(w, least - 1);
         l.rw[i] = w;
         // how far its banks are cut back: one across for one down, out to where they meet the land beside
         int far = (int) this.rh[i] + 2;
         for (int d = far; d <= far + BANK; d += 3) {
            int ga = land.ground(Math.round(this.rx[i] - dir[1] * d), Math.round(this.rz[i] + dir[0] * d));
            int gb = land.ground(Math.round(this.rx[i] + dir[1] * d), Math.round(this.rz[i] - dir[0] * d));
            if (Math.max(ga, gb) - w > d - this.rh[i]) {
               far = d + 3;
            }
         }
         l.reach[i] = Math.min((int) this.rh[i] + BANK, far);
      }
      if (end < 0) {
         l.dead = true;
         l.why += "its river does not reach a river or the sea";
         return l;
      }
      l.end = end;
      l.joins = join;
      // the last of it comes down to the level of the water it runs into, never below
      for (int i = end - 1; i >= 0 && l.rw[i] < join; i--) {
         l.rw[i] = join;
      }
      l.bank = new int[n];
      float outlet = this.lh != null ? this.lh[this.lh.length - 1] + 5.0F : 0.0F;
      for (int i = 0; i < end; i++) {
         l.bank[i] = l.rw[Math.max(0, i - (int) Math.ceil(this.rh[i]) - 2)];
         if (l.lake != NONE && i <= outlet) {
            l.bank[i] = Math.max(l.bank[i], l.lake);
         }
      }
      for (int i = 0; i < end; i++) {
         int r = (int) Math.ceil(this.rh[i]) + l.reach[i] + 1;
         int cx = Math.round(this.rx[i]), cz = Math.round(this.rz[i]);
         for (int bz = Math.floorDiv(cz - r, 8); bz <= Math.floorDiv(cz + r, 8); bz++) {
            for (int bx = Math.floorDiv(cx - r, 8); bx <= Math.floorDiv(cx + r, 8); bx++) {
               long key = (long) bx << 32 ^ (bz & 0xFFFFFFFFL);
               int[] old = l.buckets.get(key);
               int[] now = old == null ? new int[1] : java.util.Arrays.copyOf(old, old.length + 1);
               now[now.length - 1] = i;
               l.buckets.put(key, now);
            }
         }
      }
      this.melt(l, land);
      GlacierStreams.branch(this, l);
      GlacierStreams.streams(this, l);
      return l;
   }

   /**
    * The meltwater's line: up the trunk from the lake's start (TUNNEL points at most), across the lake and down the river, a point
    * every STEP blocks. Its level: the lake's in the lake and in the cave and a good way in (30 points), then up with the bed under the
    * ice, a block in a point at most; the river's below the lake.
    */
   private void melt(Laid l, Finished land) {
      int tn = this.tx.length;
      int lakeFrom = Math.max(1, tn - 7);
      int k0 = Math.max(0, lakeFrom - TUNNEL);
      List<float[]> pts = new ArrayList<>();
      for (int k = k0; k < lakeFrom; k++) {
         pts.add(new float[] {this.tx[k], this.tz[k], Float.NaN});
      }
      l.shore = pts.size();
      l.lakeTop = l.lake != NONE ? l.lake : l.rw[0];
      if (l.lake != NONE) {
         float wide = 0.0F;
         for (int k = 0; k < this.lx.length; k++) {
            pts.add(new float[] {this.lx[k], this.lz[k], l.lake});
            wide += this.lh[k];
         }
         l.lakeWide = wide / this.lx.length;
         l.lakeEnd = pts.size() - 1;
         l.mouth = Math.min(l.shore + 6, l.lakeEnd);
      } else {
         // no lake: the tunnel comes out at the snout, where its river begins
         pts.add(new float[] {this.tx[tn - 1], this.tz[tn - 1], l.lakeTop});
         l.lakeEnd = l.shore - 1;
         l.mouth = l.shore;
      }
      for (int i = (int) STEP; i < l.end; i += (int) STEP) {
         pts.add(new float[] {this.rx[i], this.rz[i], l.rw[i]});
      }
      pts.add(new float[] {this.rx[l.end], this.rz[l.end], l.joins});
      int m = pts.size();
      l.px = new float[m];
      l.pz = new float[m];
      l.level = new float[m];
      for (int i = 0; i < m; i++) {
         l.px[i] = pts.get(i)[0];
         l.pz[i] = pts.get(i)[1];
         l.level[i] = pts.get(i)[2];
      }
      float climb = l.lakeTop;
      for (int i = l.shore - 1; i >= 0; i--) {
         int bed = land.ground(Math.round(l.px[i]), Math.round(l.pz[i]));
         // (level with the lake in the cave and a good way in, or it ended above the lake)
         if (i < l.mouth - 30 && bed - 1 > climb + 1) {
            climb += 1.0F;
         }
         l.level[i] = climb;
      }
   }

   private boolean nearOutlet(int x, int z) {
      float r = this.rh.length > 0 ? this.rh[0] + 3.0F : 4.0F;
      return this.rx.length > 0 && Math.hypot(x - this.rx[0], z - this.rz[0]) <= r;
   }

   /** The unit direction of a line at a point. */
   float[] dir(float[] xs, float[] zs, int k) {
      int a = Math.max(0, k - 2), b = Math.min(xs.length - 1, k + 2);
      float dx = xs[b] - xs[a], dz = zs[b] - zs[a], d = (float) Math.hypot(dx, dz);
      return d <= 0.0F ? new float[] {1.0F, 0.0F} : new float[] {dx / d, dz / d};
   }

   // ------------------------------------------------------------------------------------------ a column

   /** What becomes of one column: its ground, its water's top (NONE: none), its ice's top (NONE: none) and what the ice is like there. */
   public static final class Column {
      public int ground;
      public int water = NONE;
      public int ice = NONE;
      /** Where the ice begins (its lowest block; under water or over a hollow by the lake), and the ice's own place: blocks from its head and from its middle. */
      public int iceFrom;
      public float along, side, fraction;
      public boolean lake, river;
      /** The ice's surface as worked out (not yet in blocks), its smooth form (no towers or thinning) and how that slopes. */
      float height, smooth, slopeX, slopeZ;
      /** The air under ice that hangs out over the lake: up to this y (NONE: none). */
      int hollow;
      /** A floating piece of ice broken off its front. */
      boolean berg;
      /** The stream over the ice nearest to the column, or null (GlacierStreams.stream). */
      float[] stream;
      Glacier of;
      Laid laid;

      void reset(int g) {
         this.ground = g;
         this.water = NONE;
         this.ice = NONE;
         this.iceFrom = NONE;
         this.hollow = NONE;
         this.lake = false;
         this.river = false;
         this.berg = false;
         this.stream = null;
         this.of = null;
         this.laid = null;
      }
   }

   /**
    * The column at (x, z) whose top solid block is at y g as the chunk was filled, and that is not FreeTerraForged's water. Carves
    * only: the ground never comes out higher than g. Returns false where this glacier leaves the column as it is.
    */
   boolean column(Finished land, int x, int z, int g, Column out, float[] scratch) {
      if (x < this.minX || x > this.maxX || z < this.minZ || z > this.maxZ) {
         return false;
      }
      Laid l = this.laid(land);
      if (l.dead) {
         return false;
      }
      boolean any = false;
      int ground = out.ground;
      boolean lake = false;
      float dep = Float.NaN;
      // the lake
      if (l.lake != NONE) {
         dep = this.lakeDepth(x, z, scratch);
         if (!Float.isNaN(dep)) {
            if (dep > 0.0F) {
               ground = Math.min(ground, l.lake - (int) Math.ceil(dep));
               out.water = Math.max(out.water, l.lake);
               out.lake = true;
               lake = true;
               any = true;
            } else {
               // a shore sloping gently down to the water, never a carved wall round it
               int shore = l.lake + (int) Math.ceil(-dep * 0.6F);
               if (shore < ground) {
                  ground = shore;
                  any = true;
               }
            }
         }
      }
      // the river
      int[] near = l.buckets.get((long) Math.floorDiv(x, 8) << 32 ^ (Math.floorDiv(z, 8) & 0xFFFFFFFFL));
      if (near != null) {
         float best = Float.MAX_VALUE;
         int bestI = -1;
         int carved = Integer.MAX_VALUE;
         for (int i : near) {
            float d = (float) Math.hypot(x - this.rx[i], z - this.rz[i]);
            float half = this.rh[i];
            if (d > half + l.reach[i]) {
               continue;
            }
            // the banks hold the water beside them, which upstream (a block or two back) may stand higher, and by the outlet the lake's
            int prof = d <= half ? l.rw[i] - 1 - Math.round(1.2F * (1.0F - d * d / (half * half))) : l.bank[i] + (int) Math.ceil(d - half);
            carved = Math.min(carved, prof);
            if (d < best) {
               best = d;
               bestI = i;
            }
         }
         if (bestI >= 0) {
            if (carved < ground) {
               ground = carved;
               any = true;
            }
            if (best <= this.rh[bestI] && ground < l.rw[bestI]) {
               out.water = Math.max(out.water, l.rw[bestI]);
               out.river = true;
               any = true;
            }
         }
      }
      // the ice
      float s = GlacierShape.top(this, l, x, z, ground, scratch);
      if (s > NO_ICE) {
         float along = scratch[0], side = scratch[1];
         if (lake) {
            // at its front the ice stands in the shallow water, its foot under water, hanging out over it in places; further out pieces float
            float hang = GlacierShape.hang(this, x, z);
            int deep = l.lake - ground;
            if (deep < 1.6F + 1.8F * hang && s > l.lake + 2.0F && GlacierShape.aside(this, l, x, z) < 0.35F) {
               int top = (int) Math.floor(s);
               int hollow = top < l.lake + 19 ? NONE : Math.min(top - 4, l.lake + Math.round(1.6F * hang));
               out.ice = top;
               out.fraction = s - top;
               out.iceFrom = hollow != NONE ? hollow + 1 : Math.max(ground + 1, Math.round(l.lake - 2.0F * (s - l.lake)));
               out.hollow = hollow;
               any = true;
            }
         } else if (s - ground > (s < this.snowLine ? 2.6F : 1.2F)) {
            // the tunnels' streams and the streams over the ice run in ice: the rock under them worn down (carving only)
            ground = GlacierShape.worn(this, l, x, z, s, ground, out);
            out.ice = (int) Math.floor(s);
            out.fraction = s - out.ice;
            out.iceFrom = ground + 1;
            any = true;
         }
         if (out.ice != NONE) {
            out.height = s;
            out.along = along;
            out.side = side;
            float[] tmp = new float[4];
            out.smooth = this.smoothAt(x, z, tmp);
            out.slopeX = (this.smoothAt(x + 4, z, tmp) - this.smoothAt(x - 4, z, tmp)) / 8.0F;
            out.slopeZ = (this.smoothAt(x, z + 4, tmp) - this.smoothAt(x, z - 4, tmp)) / 8.0F;
            if (Float.isNaN(out.slopeX) || Float.isNaN(out.slopeZ)) {
               out.slopeX = 0.0F;
               out.slopeZ = 0.0F;
            }
         }
      }
      if (lake && out.ice == NONE) {
         // pieces of ice broken off its front, afloat
         int berg = GlacierShape.berg(this, x, z, GlacierShape.front(this, l, x, z));
         if (berg > 0 && l.lake - ground > 2) {
            out.ice = l.lake + berg;
            out.iceFrom = Math.max(ground + 1, l.lake + 1 - 2 * berg);
            out.berg = true;
            out.height = out.ice;
            any = true;
         }
      }
      if (any) {
         out.ground = ground;
         out.of = this;
         out.laid = l;
      }
      return any;
   }

   /**
    * How deep the lake is at a column (blocks, more than 0 in its water), less than 0 on its shore (minus the blocks from its
    * water's edge, up to SHORE), NaN away from it. scratch[2]: blocks from the ice's front along the lake.
    */
   float lakeDepth(int x, int z, float[] scratch) {
      int n = this.lx.length;
      int best = -1;
      float bestD = Float.MAX_VALUE;
      for (int k = 0; k < n; k++) {
         float d = (x - this.lx[k]) * (x - this.lx[k]) + (z - this.lz[k]) * (z - this.lz[k]);
         if (d < bestD) {
            bestD = d;
            best = k;
         }
      }
      float[] dir = this.dir(this.lx, this.lz, best);
      float ox = x - this.lx[best], oz = z - this.lz[best];
      float ahead = ox * dir[0] + oz * dir[1];
      if (best == 0 && ahead < -1.0F) {
         return Float.NaN;
      }
      // past its outlet it ends round: the water and the sloped shore measured from the last point (never cut straight across)
      float d = best == n - 1 && ahead > 0.0F ? (float) Math.hypot(ox, oz) : Math.abs(ox * -dir[1] + oz * dir[0]);
      float half = this.lakeHalf(x, z, best);
      scratch[2] = best * LAKE_STEP;
      if (d < half) {
         float ends = Math.min(1.0F, Math.min(best, n - 1 - best) / 3.0F);
         return 1.0F + 6.0F * (1.0F - d * d / (half * half)) * ends;
      }
      if (d < half + SHORE) {
         return -(d - half) - 0.01F;
      }
      return Float.NaN;
   }

   /** The lake's half width at a point of its line, wavering a little along its shore (never an even arc). */
   float lakeHalf(int x, int z, int k) {
      return this.lh[k] * (0.88F + 0.24F * noise(x / 13.0F, z / 13.0F, this.seed + 3));
   }

   /** How far from its water the lake's shore is sloped (blocks). */
   static final float SHORE = 16.0F;

   /** The lake's line has a point every so many blocks. */
   static final float LAKE_STEP = 4.0F;

   @Override
   public String toString() {
      Laid l = this.laid;
      return String.format(java.util.Locale.ROOT, "glacier snout %d %d, %.0f long, ice up to y %d, lake %s, river %d blocks%s", this.snoutX, this.snoutZ,
         this.length, this.topY, l == null ? "?" : l.lake == NONE ? "none" : "at y " + l.lake, this.rx.length,
         l == null ? "" : l.dead ? " (not made: " + l.why + ")" : ", joins at y " + l.joins + " after " + l.end + ", " + l.sx.length + " streams, "
            + l.fx.length + " shafts" + (l.why.isEmpty() ? "" : " (" + l.why + ")"));
   }

   /** Points to look at it from: over the lake, and above the ice's middle. */
   public int[] view() {
      int mid = this.tx.length / 2;
      return new int[] {this.snoutX, this.snoutZ, Math.round(this.tx[mid]), Math.round(this.tz[mid]), Math.round(this.ts[mid])};
   }

   /**
    * Where to stand to look at it (x, y, z, yaw): on the lake's shore (or by the snout without one), a little way down the valley,
    * facing up it towards the ice's front. Needs the glacier settled; y is 2 over the ground or the lake's water there.
    */
   public int[] standingSpot(Finished land) {
      Laid l = this.laid(land);
      float ux = this.tx[Math.max(0, this.tx.length - 25)] - this.snoutX, uz = this.tz[Math.max(0, this.tz.length - 25)] - this.snoutZ;
      float ul = (float) Math.hypot(ux, uz);
      ux = ul > 0.0F ? ux / ul : 1.0F;
      uz = ul > 0.0F ? uz / ul : 0.0F;
      int x, z;
      if (l.lake != NONE && l.px != null) {
         int i = Math.min(l.lakeEnd, l.mouth + 10);
         float[] d = this.dir(l.px, l.pz, i);
         // to the side of the lake, on its shore: the whole front in view
         float half = this.lh[Math.min(this.lh.length - 1, i - l.shore)] + 6.0F;
         x = Math.round(l.px[i] - d[1] * half);
         z = Math.round(l.pz[i] + d[0] * half);
      } else {
         x = Math.round(this.snoutX - ux * 30.0F);
         z = Math.round(this.snoutZ - uz * 30.0F);
      }
      int y = land.ground(x, z);
      if (l.lake != NONE) {
         y = Math.max(y, l.lake);
      }
      float yaw = (float) Math.toDegrees(Math.atan2(-(this.snoutX - x), this.snoutZ - z));
      return new int[] {x, y + 2, z, Math.round(yaw)};
   }

   static List<Glacier> none() {
      return new ArrayList<>(0);
   }
}
