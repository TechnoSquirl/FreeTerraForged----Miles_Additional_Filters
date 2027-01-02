package addterrain.falls;

import static addterrain.glaciers.GlacierMath.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Where his rivers get waterfalls: along each of his river lines, the runs where his water falls faster than 15% (over 24 blocks)
 * are steep land. A run that drops at least MIN_DROP gets one big fall at its top and, if it drops far enough, one small one further
 * down; the rest of its drop is left as rapids. Tall falls (ten blocks and more) are rare. Lips lie at least SPACING apart.
 */
public final class FallPlanner {
   public static final int GRID = 1024;
   static final float STEEP = 0.15F;
   static final int MIN_DROP = 6;
   static final float SPACING = 96.0F;
   /** How many of the steep runs get falls. */
   static final float CHANCE = 0.75F;

   /** His river lines: x, z, water's top (block y) a point, and how wide his water and banks are (half, blocks) there. */
   public interface Rivers {
      List<float[]> lines(int x0, int z0, int x1, int z1);
   }

   private final Rivers rivers;
   private final int seed;

   public FallPlanner(Rivers rivers, long seed) {
      this.rivers = rivers;
      this.seed = (int) (seed ^ seed >>> 32) * 17 + 8111;
   }

   /** The falls whose lips lie in a square of GRID blocks. Lines come four floats a point: x, z, water, half width. */
   public List<Fall> square(int gx, int gz) {
      int x0 = gx * GRID, z0 = gz * GRID;
      List<Fall> out = new ArrayList<>();
      for (float[] line : this.rivers.lines(x0 - 64, z0 - 64, x0 + GRID + 64, z0 + GRID + 64)) {
         this.runs(line, x0, z0, out);
      }
      // lips too near another's: the first found keeps its fall
      List<Fall> kept = new ArrayList<>();
      for (Fall f : out) {
         boolean clear = true;
         for (Fall k : kept) {
            clear &= Math.hypot(f.lipX - k.lipX, f.lipZ - k.lipZ) >= SPACING;
         }
         if (clear) {
            kept.add(f);
         }
      }
      return kept;
   }

   private void runs(float[] line, int x0, int z0, List<Fall> out) {
      int n = line.length / 4;
      if (n < 3) {
         return;
      }
      float[] s = new float[n];
      for (int i = 1; i < n; i++) {
         s[i] = s[i - 1] + (float) Math.hypot(line[4 * i] - line[4 * i - 4], line[4 * i + 1] - line[4 * i - 3]);
      }
      boolean[] steep = new boolean[n];
      for (int i = 0; i < n; i++) {
         int a = i, b = i;
         while (a > 0 && s[i] - s[a] < 12.0F) {
            a--;
         }
         while (b < n - 1 && s[b] - s[i] < 12.0F) {
            b++;
         }
         float ds = s[b] - s[a];
         steep[i] = ds > 8.0F && (line[4 * a + 2] - line[4 * b + 2]) / ds >= STEEP;
      }
      int i = 0;
      while (i < n) {
         if (!steep[i]) {
            i++;
            continue;
         }
         int a = i, b = i;
         // a run: steep points, gaps of up to 10 blocks bridged
         while (b + 1 < n && (steep[b + 1] || this.bridged(steep, s, b))) {
            b++;
         }
         while (b > a && !steep[b]) {
            b--;
         }
         i = b + 1;
         int top = (int) Math.floor(line[4 * a + 2]), bottom = (int) Math.floor(line[4 * b + 2]);
         int d = top - bottom;
         float len = s[b] - s[a];
         int lipX = Math.round(line[4 * a]), lipZ = Math.round(line[4 * a + 1]);
         if (d < MIN_DROP || len < 16.0F || lipX < x0 || lipX >= x0 + GRID || lipZ < z0 || lipZ >= z0 + GRID) {
            continue;
         }
         float luck = hash(lipX, lipZ, this.seed);
         if (luck >= CHANCE) {
            continue;
         }
         float half = 0.0F;
         for (int k = a; k <= b; k++) {
            half = Math.max(half, line[4 * k + 3]);
         }
         int kind = Fall.PLAIN, h1, h2;
         float pick = hash(lipX, lipZ, this.seed + 1);
         if (d >= 18 && pick < 0.3F) {
            // one tall fall, as from a cliff
            kind = Fall.TALL;
            h1 = Math.min(d - 2, 34);
            h2 = 0;
         } else if (d >= 12) {
            // one big and one small
            h1 = Math.min(9, Math.round(0.6F * d));
            h2 = Math.min(5, Math.round(0.25F * d));
         } else {
            h1 = Math.round(0.75F * d);
            h2 = 0;
         }
         if (kind != Fall.TALL && half >= 3.5F && pick > 0.65F) {
            kind = Fall.SPLIT;
         }
         // the line from a little above the lip to a little past the run's end
         int from = a, to = b;
         while (from > 0 && s[a] - s[from] < 16.0F) {
            from--;
         }
         while (to < n - 1 && s[to] - s[b] < 16.0F) {
            to++;
         }
         float[] xs = new float[to - from + 1], zs = new float[to - from + 1], ws = new float[to - from + 1], hw = new float[to - from + 1];
         for (int k = from; k <= to; k++) {
            xs[k - from] = line[4 * k];
            zs[k - from] = line[4 * k + 1];
            ws[k - from] = line[4 * k + 2];
            hw[k - from] = line[4 * k + 3];
         }
         out.add(new Fall(this.seed + lipX * 31 + lipZ, xs, zs, ws, hw, top, bottom, h1, h2, half + 6.0F, kind, lipX, lipZ));
      }
   }

   private boolean bridged(boolean[] steep, float[] s, int b) {
      for (int k = b + 1; k < steep.length && s[k] - s[b] <= 10.0F; k++) {
         if (steep[k]) {
            return true;
         }
      }
      return false;
   }
}
