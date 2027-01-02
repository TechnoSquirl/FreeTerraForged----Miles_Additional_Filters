package addterrain.glaciers;

import static addterrain.glaciers.GlacierMath.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Where glaciers lie. The world is gone through in squares of CORE blocks; a square whose mountains stand high enough above the
 * snow line gets at most one, and of several such squares side by side only one (some ten on four continents). Its place is
 * found from the land itself: the snow country above the snow line drains down its valleys, and the best fed of them carries the
 * ice from near its head down to where the valley's floor comes to a band above the snow line; there it ends in a lake carved into
 * the valley, whose river runs on down to one of FreeTerraForged's rivers or the sea. The ice never reaches below that band, so it
 * never lies beside forest, and never over his rivers.
 */
public final class GlacierPlanner {
   public static final int CORE = 6144;
   static final int MARGIN = 1024;
   static final int COARSE = 64;
   static final int FINE = 16;
   /** How far above the snow line the valley floor stays under the whole glacier (blocks). */
   static final float BAND = 12.0F;
   /** How arctic the cold at its lake must be for its meltwater to stay frozen (0 to 1). */
   static final float FROZEN = 0.5F;
   /** How much fully snow-covered land (coarse cells) a valley must gather from. */
   static final float FED = 10.0F;
   static final float TRUNK_STEP = 4.0F;
   static final int WINDOW = 400;
   /** The river's way is looked for on a grid of ROUTE blocks this far round the lake's outlet. */
   static final int ROUTE = 32, ROUTE_REACH = 1600;
   static boolean DEBUG = Boolean.getBoolean("additional_terrain.glacierDebug");

   private final PlanLand land;
   private final int seed;
   /** Why squares were turned down (for the probe and the log). */
   public static final java.util.concurrent.ConcurrentHashMap<String, Integer> WHY = new java.util.concurrent.ConcurrentHashMap<>();

   public GlacierPlanner(PlanLand land, long seed) {
      this.land = land;
      this.seed = (int) (seed ^ seed >>> 32) * 31 + 40993;
   }

   static void why(String reason) {
      WHY.merge(reason, 1, Integer::sum);
   }

   /** Whether a square's climate is known yet (the world's first moments): until it is, nothing is decided. */
   public boolean known(int sx, int sz) {
      return !Float.isNaN(this.land.snowLine(sx * CORE + CORE / 2, sz * CORE + CORE / 2));
   }

   /** Whether a square has land high above its snow line: a glance at a point every 256 blocks, at the land without rivers. */
   public boolean high(int sx, int sz) {
      long key = (long) sx << 32 ^ (sz & 0xFFFFFFFFL);
      Boolean known = this.highs.get(key);
      if (known == null) {
         if (!this.known(sx, sz)) {
            // nothing kept before the climate is known
            return false;
         }
         known = this.highNow(sx, sz);
         this.highs.put(key, known);
      }
      return known;
   }

   private final java.util.concurrent.ConcurrentHashMap<Long, Boolean> highs = new java.util.concurrent.ConcurrentHashMap<>();

   private boolean highNow(int sx, int sz) {
      int x0 = sx * CORE, z0 = sz * CORE, n = CORE / 256;
      long count = IntStream.range(0, n * n).filter(i -> {
         int x = x0 + 128 + i % n * 256, z = z0 + 128 + i / n * 256;
         float line = this.land.snowLine(x, z);
         return !Float.isNaN(line) && this.land.coarse(x, z) > line + BAND + 70.0F;
      }).count();
      return count >= 3;
   }

   /**
    * Glaciers are rare, some ten on four continents: where several high squares lie side by side, only the one whose number is the
    * highest of the high squares round it (all eight) may have one, so a wide cold range has about one in every three by three.
    */
   boolean chosen(int sx, int sz) {
      float own = hash(sx, sz, this.seed + 4409);
      for (int dz = -1; dz <= 1; dz++) {
         for (int dx = -1; dx <= 1; dx++) {
            if ((dx != 0 || dz != 0) && hash(sx + dx, sz + dz, this.seed + 4409) > own && this.high(sx + dx, sz + dz)) {
               return false;
            }
         }
      }
      return true;
   }

   /** The glaciers of a square (none in most). */
   public List<Glacier> square(int sx, int sz) {
      if (!this.high(sx, sz)) {
         why("not high");
         return Glacier.none();
      }
      if (!this.chosen(sx, sz)) {
         why("neighbours chosen");
         return Glacier.none();
      }
      int ox = sx * CORE - MARGIN, oz = sz * CORE - MARGIN, n = (CORE + 2 * MARGIN) / COARSE;
      float[] h = new float[n * n], line = new float[n * n];
      IntStream.range(0, n * n).parallel().forEach(i -> {
         int x = ox + i % n * COARSE + COARSE / 2, z = oz + i / n * COARSE + COARSE / 2;
         h[i] = this.land.coarse(x, z);
         // the line changes slowly: asked every fourth cell, the same between
         line[i] = i % n % 4 == 0 && i / n % 4 == 0 ? this.land.snowLine(x, z) : Float.NaN;
      });
      for (int i = 0; i < n * n; i++) {
         if (i % n % 4 != 0 || i / n % 4 != 0) {
            line[i] = line[i / n / 4 * 4 * n + i % n / 4 * 4];
         }
      }
      int sea = this.land.seaTop();
      boolean[] water = new boolean[n * n];
      for (int i = 0; i < h.length; i++) {
         water[i] = h[i] <= sea || Float.isNaN(line[i]);
      }
      float[] filled = h.clone();
      int[] next = new int[n * n], order = new int[n * n];
      flood(filled, water, n, n, true, next, order);
      float[] fed = new float[n * n];
      for (int i = 0; i < fed.length; i++) {
         fed[i] = water[i] ? 0.0F : clamp01((h[i] - line[i] - BAND) / 60.0F);
      }
      for (int k = order.length - 1; k >= 0; k--) {
         int i = order[k];
         if (i >= 0 && next[i] >= 0) {
            fed[next[i]] += fed[i];
         }
      }
      // the valley's ends: the last cell above the band before the floor drops below it
      List<float[]> ends = new ArrayList<>();
      int m = MARGIN / COARSE;
      for (int i = 0; i < n * n; i++) {
         int x = i % n, z = i / n, d = next[i];
         if (d < 0 || water[d] || x < m || z < m || x >= n - m || z >= n - m || fed[i] < FED) {
            continue;
         }
         if (filled[i] >= line[i] + BAND && filled[d] < line[d] + BAND && h[d] > sea + 20) {
            ends.add(new float[] {fed[i] * (0.8F + 0.4F * hash(x + ox / COARSE, z + oz / COARSE, this.seed)), i});
         }
      }
      if (ends.isEmpty()) {
         why("no snow-fed valley end");
         return Glacier.none();
      }
      ends.sort((a, b) -> Float.compare(b[0], a[0]));
      for (int t = 0; t < Math.min(6, ends.size()); t++) {
         int i = (int) ends.get(t)[1];
         // its head: up the best-fed way into the snow
         int head = i;
         for (int guard = 0; guard < 200; guard++) {
            int up = -1;
            float most = 0.6F;
            int x = head % n, z = head / n;
            for (int dz = -1; dz <= 1; dz++) {
               for (int dx = -1; dx <= 1; dx++) {
                  int nx = x + dx, nz = z + dz;
                  if (nx < 0 || nz < 0 || nx >= n || nz >= n) {
                     continue;
                  }
                  int j = nz * n + nx;
                  if (next[j] == head && fed[j] > most) {
                     most = fed[j];
                     up = j;
                  }
               }
            }
            if (up < 0) {
               break;
            }
            head = up;
         }
         int hx = ox + head % n * COARSE + COARSE / 2, hz = oz + head / n * COARSE + COARSE / 2;
         int ex = ox + i % n * COARSE + COARSE / 2, ez = oz + i / n * COARSE + COARSE / 2;
         if (Math.hypot(hx - ex, hz - ez) < 300.0) {
            why("valley too short");
            continue;
         }
         Glacier g = this.build(hx, hz, ex, ez);
         if (g != null) {
            return new ArrayList<>(List.of(g));
         }
      }
      return Glacier.none();
   }

   /** One glacier, worked out on a grid of FINE blocks round its valley; null if it doesn't fit. */
   Glacier build(int hx, int hz, int ex, int ez) {
      int cx = (hx + ex) / 2, cz = (hz + ez) / 2;
      int half = Math.max(Math.abs(hx - ex), Math.abs(hz - ez)) / 2 + WINDOW;
      int ox = cx - half, oz = cz - half, n = 2 * half / FINE;
      float[] h = new float[n * n], his = new float[n * n], line = new float[n * n];
      IntStream.range(0, n).parallel().forEach(j -> {
         float[] s = new float[2];
         for (int i = 0; i < n; i++) {
            int x = ox + i * FINE + FINE / 2, z = oz + j * FINE + FINE / 2;
            this.land.fine(x, z, s);
            h[j * n + i] = s[0];
            his[j * n + i] = s[1];
            line[j * n + i] = (i % 4 == 0 && j % 4 == 0) ? this.land.snowLine(x, z) : Float.NaN;
         }
      });
      // the snow line between its samples (it changes slowly)
      for (int j = 0; j < n; j++) {
         for (int i = 0; i < n; i++) {
            if (Float.isNaN(line[j * n + i])) {
               int a = Math.min(n - 1, i / 4 * 4), b = Math.min(n - 1, j / 4 * 4);
               line[j * n + i] = line[b * n + a];
            }
         }
      }
      int sea = this.land.seaTop();
      List<float[]> rivers = this.land.rivers(ox - ROUTE_REACH, oz - ROUTE_REACH, ox + n * FINE + ROUTE_REACH, oz + n * FINE + ROUTE_REACH);
      lay(rivers, his, ox, oz, n, FINE);
      boolean[] wet = new boolean[n * n];
      for (int k = 0; k < wet.length; k++) {
         wet[k] = !Float.isNaN(his[k]) || h[k] <= sea;
      }
      // the valley's floor: from its head down, over filled hollows
      float[] filled = h.clone();
      int[] next = new int[n * n], order = new int[n * n];
      flood(filled, wet, n, n, true, next, order);
      int start = this.highestNear(h, n, (hx - ox) / FINE, (hz - oz) / FINE, 4);
      List<Integer> trunk = new ArrayList<>();
      int at = start;
      boolean hisRiver = false;
      for (int guard = 0; guard < 4 * n && at >= 0; guard++) {
         if (wet[at]) {
            hisRiver = true;
            break;
         }
         if (filled[at] < line[at] + BAND) {
            break;
         }
         trunk.add(at);
         at = next[at];
      }
      // it keeps well away from his rivers: its lake and the start of its own river lie between
      int keep = hisRiver ? 10 : 0;
      if (trunk.size() - keep < 300 / FINE) {
         why((hisRiver ? "his river too near the head" : "trunk too short") + (DEBUG ? " " + trunk.size() + " from " + (ox + start % n * FINE) + " " + (oz + start / n * FINE) : ""));
         return null;
      }
      for (int k = 0; k < keep; k++) {
         trunk.remove(trunk.size() - 1);
      }
      // the lake: on down the valley from the ice's end, as far as the floor stays near the ice's foot (it fills a flat, never a slope)
      int foot = trunk.get(trunk.size() - 1);
      List<Integer> lakeCells = new ArrayList<>();
      at = next[foot];
      for (int guard = 0; lakeCells.size() < 14 && at >= 0 && !wet[at] && h[at] >= h[foot] - 8.0F; guard++) {
         lakeCells.add(at);
         at = next[at];
      }
      if (lakeCells.size() < 3) {
         why("no room for a lake" + (DEBUG ? " " + lakeCells.size() + " foot " + (ox + foot % n * FINE) + " " + (oz + foot / n * FINE) : ""));
         return null;
      }
      // the trunk's line, smoothed, a point every TRUNK_STEP blocks
      float[] px = new float[trunk.size()], pz = new float[trunk.size()];
      for (int k = 0; k < trunk.size(); k++) {
         px[k] = ox + trunk.get(k) % n * FINE + FINE / 2.0F;
         pz[k] = oz + trunk.get(k) / n * FINE + FINE / 2.0F;
      }
      float[][] tl = smoothLine(px, pz, 3, TRUNK_STEP);
      float[] tx = tl[0], tz = tl[1];
      int tn = tx.length;
      float[] floor = new float[tn];
      for (int k = 0; k < tn; k++) {
         floor[k] = this.bilinear(h, n, ox, oz, tx[k], tz[k]);
      }
      for (int k = 1; k < tn; k++) {
         floor[k] = Math.min(floor[k], floor[k - 1]);
      }
      floor = along(floor, 3.0F);
      float length = (tn - 1) * TRUNK_STEP;
      // the ice: thin at its head, thickest along its middle, tapering to a front some blocks high where it ends in its lake
      float most = Math.max(22.0F, Math.min(46.0F, 18.0F + length / 45.0F));
      float[] ts = new float[tn], wl = new float[tn], wr = new float[tn];
      for (int k = 0; k < tn; k++) {
         float t = k / (float) (tn - 1);
         float rise = (float) Math.sqrt(Math.min(1.0F, t / 0.18F));
         float taper = lerp(10.0F / most, 1.0F, (float) Math.pow(clamp01((1.0F - t) / 0.45F), 0.6F));
         ts[k] = floor[k] + most * rise * taper;
         if (k > 0) {
            ts[k] = Math.min(ts[k], ts[k - 1] + 0.2F);
         }
      }
      ts = along(ts, 4.0F);
      for (int k = 0; k < tn; k++) {
         int a = Math.max(0, k - 2), b = Math.min(tn - 1, k + 2);
         float dx = tx[b] - tx[a], dz = tz[b] - tz[a], dl = (float) Math.hypot(dx, dz);
         dx /= dl;
         dz /= dl;
         wl[k] = this.reach(h, n, ox, oz, tx[k], tz[k], -dz, dx, ts[k]);
         wr[k] = this.reach(h, n, ox, oz, tx[k], tz[k], dz, -dx, ts[k]);
      }
      wl = along(wl, 3.0F);
      wr = along(wr, 3.0F);
      // the lake's line: from a little way under the ice's front down to its outlet
      float[] qx = new float[lakeCells.size() + 1], qz = new float[lakeCells.size() + 1];
      qx[0] = tx[Math.max(0, tn - 1 - 6)];
      qz[0] = tz[Math.max(0, tn - 1 - 6)];
      for (int k = 0; k < lakeCells.size(); k++) {
         qx[k + 1] = ox + lakeCells.get(k) % n * FINE + FINE / 2.0F;
         qz[k + 1] = oz + lakeCells.get(k) / n * FINE + FINE / 2.0F;
      }
      float[][] ll = smoothLine(qx, qz, 2, Glacier.LAKE_STEP);
      float[] lx = ll[0], lz = ll[1];
      int ln = lx.length;
      float[] lakeFloor = new float[ln];
      for (int k = 0; k < ln; k++) {
         lakeFloor[k] = this.bilinear(h, n, ox, oz, lx[k], lz[k]);
      }
      int planned = (int) Math.floor(lakeFloor[ln - 1]) - 1;
      float riverHalf = 1.5F;
      float[] lh = new float[ln];
      for (int k = 0; k < ln; k++) {
         int a = Math.max(0, k - 2), b = Math.min(ln - 1, k + 2);
         float dx = lx[b] - lx[a], dz = lz[b] - lz[a], dl = (float) Math.hypot(dx, dz);
         dx /= dl;
         dz /= dl;
         float wide = Math.min(this.reach(h, n, ox, oz, lx[k], lz[k], -dz, dx, planned + 5.0F), this.reach(h, n, ox, oz, lx[k], lz[k], dz, -dx, planned + 5.0F));
         float t = k / (float) (ln - 1);
         // wide where the ice ends, narrowing smoothly into its river at the outlet
         float shape = (float) Math.sin(Math.PI * Math.min(1.0F, 0.35F + 0.65F * t));
         lh[k] = Math.max(riverHalf + 0.5F, Math.min(48.0F, Math.max(10.0F, wide * 0.8F)) * (0.25F + 0.75F * shape));
      }
      lh = along(lh, 2.0F);
      // its end round: over the last stretch the shore closes in a quarter circle to the river's width (never wide to the last point
      // and then cut straight across)
      float round = Math.max(4.0F, Math.min(20.0F, lh[Math.max(0, ln - 1 - 4)]));
      for (int k = ln - 1; k >= 0 && (ln - 1 - k) * Glacier.LAKE_STEP < round; k--) {
         float back = (ln - 1 - k) * Glacier.LAKE_STEP, c = 1.0F - back / round;
         lh[k] = Math.min(lh[k], Math.max(riverHalf + 1.0F, round * (float) Math.sqrt(Math.max(0.0F, 1.0F - c * c))));
      }
      lh[ln - 1] = riverHalf + 1.0F;
      // the river: from the outlet down the land's way to his water or the sea (a flood from the water only, so every way ends
      // there), on a wider, coarser grid of the land without its rivers, with his rivers' lines laid in
      int rox = (int) lx[ln - 1] - ROUTE_REACH, roz = (int) lz[ln - 1] - ROUTE_REACH, rn = 2 * ROUTE_REACH / ROUTE;
      float[] rhgt = new float[rn * rn], rhis = new float[rn * rn];
      Arrays.fill(rhis, Float.NaN);
      IntStream.range(0, rn * rn).parallel().forEach(k -> rhgt[k] = this.land.coarse(rox + k % rn * ROUTE + ROUTE / 2, roz + k / rn * ROUTE + ROUTE / 2));
      lay(rivers, rhis, rox, roz, rn, ROUTE);
      boolean[] rwet = new boolean[rn * rn];
      for (int k = 0; k < rwet.length; k++) {
         rwet[k] = !Float.isNaN(rhis[k]) || rhgt[k] <= sea;
      }
      float[] low = rhgt.clone();
      int[] down = new int[rn * rn], downOrder = new int[rn * rn];
      flood(low, rwet, rn, rn, false, down, downOrder);
      int oi = rn / 2 * rn + rn / 2;
      List<float[]> way = new ArrayList<>();
      way.add(new float[] {lx[ln - 1], lz[ln - 1]});
      float saddle = rhgt[oi];
      boolean reached = rwet[oi];
      for (int q = down[oi], guard = 0; !reached && q >= 0 && guard < 2 * rn; q = down[q], guard++) {
         way.add(new float[] {rox + q % rn * ROUTE + ROUTE / 2.0F, roz + q / rn * ROUTE + ROUTE / 2.0F});
         saddle = Math.max(saddle, rhgt[q]);
         reached = rwet[q];
      }
      if (reached) {
         // on into his water a little, so the river surely meets it
         float[] last = way.get(way.size() - 1), before = way.get(Math.max(0, way.size() - 2));
         way.add(new float[] {last[0] + (last[0] - before[0]) * 0.5F, last[1] + (last[1] - before[1]) * 0.5F});
      }
      if (!reached) {
         why("river reaches no water");
         return null;
      }
      if (saddle > planned + 14.0F) {
         why("river over a ridge");
         return null;
      }
      if (way.size() * ROUTE > 1800) {
         why("river too long" + (DEBUG ? " " + way.size() : ""));
         return null;
      }
      float[] wx = new float[way.size()], wz = new float[way.size()];
      for (int k = 0; k < way.size(); k++) {
         wx[k] = way.get(k)[0];
         wz[k] = way.get(k)[1];
      }
      float[][] rl = smoothLine(wx, wz, 3, 1.0F);
      float[] rx = rl[0], rz = rl[1];
      float[] rh = new float[rx.length];
      for (int k = 0; k < rx.length; k++) {
         rh[k] = Math.min(3.0F, riverHalf + k / 600.0F);
      }
      Glacier.Bed bed = (x, z) -> this.bilinear(h, n, ox, oz, x, z);
      Glacier made = new Glacier(this.seed + hx * 31 + hz, bed, tx, tz, ts, wl, wr, lx, lz, lh, planned, rx, rz, rh);
      // in deep arctic cold its meltwater never thaws: lake and river frozen
      made.frozen = this.land.arctic(Math.round(lx[ln - 1]), Math.round(lz[ln - 1])) >= FROZEN;
      return made;
   }

   /** How far from (x, z) along (dx, dz) the ground stays below a height (blocks), up to 320. */
   private float reach(float[] h, int n, int ox, int oz, float x, float z, float dx, float dz, float below) {
      for (float d = 4.0F; d <= 320.0F; d += 4.0F) {
         if (this.bilinear(h, n, ox, oz, x + dx * d, z + dz * d) > below) {
            return d - 2.0F;
         }
      }
      return 320.0F;
   }

   private int cellOf(float x, float z, int ox, int oz, int n) {
      return cellOf(x, z, ox, oz, n, FINE);
   }

   private static int cellOf(float x, float z, int ox, int oz, int n, int step) {
      int i = (int) Math.floor((x - ox) / step), j = (int) Math.floor((z - oz) / step);
      return i < 0 || j < 0 || i >= n || j >= n ? -1 : j * n + i;
   }

   /** His rivers' lines laid into a grid, a step at a time (a narrow river slips between the samples): the lowest water in each cell. */
   static void lay(List<float[]> rivers, float[] his, int ox, int oz, int n, int step) {
      for (float[] r : rivers) {
         for (int k = 0; k + 5 < r.length; k += 3) {
            float len = (float) Math.hypot(r[k + 3] - r[k], r[k + 4] - r[k + 1]);
            int steps = Math.max(1, (int) Math.ceil(len / 4.0F));
            for (int q = 0; q <= steps; q++) {
               float t = q / (float) steps;
               int c = cellOf(lerp(r[k], r[k + 3], t), lerp(r[k + 1], r[k + 4], t), ox, oz, n, step);
               if (c >= 0) {
                  float w = lerp(r[k + 2], r[k + 5], t);
                  his[c] = Float.isNaN(his[c]) ? w : Math.min(his[c], w);
               }
            }
         }
      }
   }

   private float bilinear(float[] h, int n, int ox, int oz, float x, float z) {
      float fx = (x - ox - FINE / 2.0F) / FINE, fz = (z - oz - FINE / 2.0F) / FINE;
      fx = Math.max(0.0F, Math.min(n - 1.001F, fx));
      fz = Math.max(0.0F, Math.min(n - 1.001F, fz));
      int i = (int) fx, j = (int) fz;
      float tx = fx - i, tz = fz - j;
      return lerp(lerp(h[j * n + i], h[j * n + i + 1], tx), lerp(h[(j + 1) * n + i], h[(j + 1) * n + i + 1], tx), tz);
   }

   private int highestNear(float[] h, int n, int i, int j, int r) {
      int best = -1;
      float most = -Float.MAX_VALUE;
      for (int b = Math.max(0, j - r); b <= Math.min(n - 1, j + r); b++) {
         for (int a = Math.max(0, i - r); a <= Math.min(n - 1, i + r); a++) {
            if (h[b * n + a] > most) {
               most = h[b * n + a];
               best = b * n + a;
            }
         }
      }
      return best;
   }

   static String whyText() {
      return new java.util.TreeMap<>(WHY).toString();
   }

   @SuppressWarnings("unused")
   private static float[] copy(float[] a) {
      return Arrays.copyOf(a, a.length);
   }
}
