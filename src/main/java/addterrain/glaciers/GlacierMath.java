package addterrain.glaciers;

import java.util.Arrays;

/** Noise, smoothing and the priority flood the glaciers are worked out with (ported from the fork's GlacierMath and GlacierGrids). */
public final class GlacierMath {
   private GlacierMath() {
   }

   public static float clamp01(float v) {
      return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
   }

   public static float lerp(float a, float b, float t) {
      return a + (b - a) * t;
   }

   public static float smooth(float v) {
      v = clamp01(v);
      return v * v * (3.0F - 2.0F * v);
   }

   /** 0..1 from the integers and a seed. */
   public static float hash(int x, int z, int seed) {
      int h = x * 374761393 + z * 668265263 + seed * 1274126177;
      h = (h ^ (h >>> 13)) * 1274126177;
      h ^= h >>> 16;
      return (h & 0xFFFFFF) / (float) 0x1000000;
   }

   public static float hash3(int x, int y, int z, int seed) {
      return hash(x + y * 7919, z - y * 4993, seed);
   }

   /** Smooth value noise, 0..1. */
   public static float noise(float x, float z, int seed) {
      int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
      float fx = smooth(x - ix), fz = smooth(z - iz);
      float a = hash(ix, iz, seed), b = hash(ix + 1, iz, seed), c = hash(ix, iz + 1, seed), d = hash(ix + 1, iz + 1, seed);
      return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
   }

   /** Noise in flat facets: values at the corners of triangles, straight between; its contours are straight lines with sharp bends (jagged cracks). */
   public static float facet(float x, float z, int seed) {
      float skew = (x + z) * 0.36602540F;
      float u = x + skew, v = z + skew;
      int iu = (int) Math.floor(u), iv = (int) Math.floor(v);
      float fu = u - iu, fv = v - iv;
      float a = hash(iu, iv, seed), c = hash(iu + 1, iv + 1, seed);
      if (fu > fv) {
         float b = hash(iu + 1, iv, seed);
         return a + (b - a) * fu + (c - b) * fv;
      }
      float b = hash(iu, iv + 1, seed);
      return a + (b - a) * fv + (c - b) * fu;
   }

   /** Smooth value noise in three dimensions, 0..1 (layers of the plane noise, blended up and down). */
   public static float noise3(float x, float y, float z, int seed) {
      int iy = (int) Math.floor(y);
      float fy = smooth(y - iy);
      return noise(x, z, seed + iy * 6143) * (1.0F - fy) + noise(x, z, seed + (iy + 1) * 6143) * fy;
   }

   /** The broken blocks of an ice fall: {how far (cells) from the nearest crack between two blocks, the block's own number 0..1}. */
   public static void blocks(float x, float z, int seed, float[] out) {
      int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
      float first = 9.0F, second = 9.0F;
      for (int dz = -1; dz <= 1; dz++) {
         for (int dx = -1; dx <= 1; dx++) {
            float px = ix + dx + 0.1F + 0.8F * hash(ix + dx, iz + dz, seed) - x, pz = iz + dz + 0.1F + 0.8F * hash(ix + dx, iz + dz, seed + 1) - z;
            float d = (float) Math.sqrt(px * px + pz * pz);
            if (d < first) {
               second = first;
               first = d;
               out[1] = hash(ix + dx, iz + dz, seed + 2);
            } else if (d < second) {
               second = d;
            }
         }
      }
      out[0] = (second - first) * 0.5F;
   }

   /** A cubic B-spline over the cells round a point (in cells): smooth, and never past the cells' own values. */
   public static float smoothSample(float[] a, int w, int h, float x, float z) {
      x = Math.max(1.0F, Math.min(w - 2.001F, x));
      z = Math.max(1.0F, Math.min(h - 2.001F, z));
      int ix = Math.min(w - 3, (int) x), iz = Math.min(h - 3, (int) z);
      float fx = x - ix, fz = z - iz, sum = 0.0F;
      float x0 = (1.0F - fx) * (1.0F - fx) * (1.0F - fx) / 6.0F, x3 = fx * fx * fx / 6.0F;
      float x1 = (3.0F * fx * fx * fx - 6.0F * fx * fx + 4.0F) / 6.0F, x2 = 1.0F - x0 - x1 - x3;
      for (int k = 0; k < 4; k++) {
         float wz = k == 0 ? (1.0F - fz) * (1.0F - fz) * (1.0F - fz) / 6.0F
            : k == 1 ? (3.0F * fz * fz * fz - 6.0F * fz * fz + 4.0F) / 6.0F
            : k == 2 ? (-3.0F * fz * fz * fz + 3.0F * fz * fz + 3.0F * fz + 1.0F) / 6.0F : fz * fz * fz / 6.0F;
         int r = (iz - 1 + k) * w + ix - 1;
         sum += wz * (a[r] * x0 + a[r + 1] * x1 + a[r + 2] * x2 + a[r + 3] * x3);
      }
      return sum;
   }

   public static float[] kernel(float sigma) {
      int r = Math.max(1, Math.round(sigma * 3.0F));
      float[] k = new float[2 * r + 1];
      float sum = 0.0F;
      for (int i = -r; i <= r; i++) {
         k[i + r] = (float) Math.exp(-0.5F * i * i / (sigma * sigma));
         sum += k[i + r];
      }
      for (int i = 0; i < k.length; i++) {
         k[i] /= sum;
      }
      return k;
   }

   /** Smooths values along a line (ends held). */
   public static float[] along(float[] v, float sigma) {
      float[] k = kernel(sigma);
      int r = k.length / 2;
      float[] out = new float[v.length];
      for (int x = 0; x < v.length; x++) {
         float s = 0.0F;
         for (int i = -r; i <= r; i++) {
            s += k[i + r] * v[Math.max(0, Math.min(v.length - 1, x + i))];
         }
         out[x] = s;
      }
      return out;
   }

   /**
    * Priority flood on a w by h grid: from the water (and, if edges, the grid's edges) inwards, lowest first. land is raised to
    * fill every hollow (a little rise per step, so every cell has a way down); next[i] is the cell water goes on to (-1 at water and
    * at the edges); order lists the cells from the lowest up. Cells never reached (no water anywhere and no edges) keep next -1.
    */
   public static void flood(float[] land, boolean[] water, int w, int h, boolean edges, int[] next, int[] order) {
      int size = w * h;
      int[] heap = new int[size + 1];
      int[] count = {0};
      boolean[] seen = new boolean[size];
      Arrays.fill(next, -1);
      Arrays.fill(order, -1);
      for (int i = 0; i < size; i++) {
         int x = i % w, z = i / w;
         if (water[i] || edges && (x == 0 || z == 0 || x == w - 1 || z == h - 1)) {
            seen[i] = true;
            push(heap, count, land, i);
         }
      }
      int k = 0;
      while (count[0] > 0) {
         int i = pop(heap, count, land);
         order[k++] = i;
         int x = i % w, z = i / w;
         for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
               int nx = x + dx, nz = z + dz;
               if (nx < 0 || nz < 0 || nx >= w || nz >= h) {
                  continue;
               }
               int j = nz * w + nx;
               if (!seen[j]) {
                  seen[j] = true;
                  land[j] = Math.max(land[j], land[i] + 1.0E-3F);
                  next[j] = i;
                  push(heap, count, land, j);
               }
            }
         }
      }
   }

   private static void push(int[] heap, int[] count, float[] v, int i) {
      int k = ++count[0];
      while (k > 1 && v[heap[k >> 1]] > v[i]) {
         heap[k] = heap[k >> 1];
         k >>= 1;
      }
      heap[k] = i;
   }

   private static int pop(int[] heap, int[] count, float[] v) {
      int out = heap[1];
      int last = heap[count[0]--];
      int n = count[0];
      int k = 1;
      while (2 * k <= n) {
         int c = 2 * k;
         if (c < n && v[heap[c + 1]] < v[heap[c]]) {
            c++;
         }
         if (v[heap[c]] >= v[last]) {
            break;
         }
         heap[k] = heap[c];
         k = c;
      }
      heap[k] = last;
      return out;
   }

   /** A line through points (x, z), smoothed by corner cutting (Chaikin) and then given a point every `step` blocks; ends kept. */
   public static float[][] smoothLine(float[] xs, float[] zs, int cuts, float step) {
      float[] x = xs, z = zs;
      for (int c = 0; c < cuts && x.length > 2; c++) {
         int n = x.length;
         float[] nx = new float[2 * (n - 1)], nz = new float[2 * (n - 1)];
         for (int i = 0; i < n - 1; i++) {
            nx[2 * i] = 0.75F * x[i] + 0.25F * x[i + 1];
            nz[2 * i] = 0.75F * z[i] + 0.25F * z[i + 1];
            nx[2 * i + 1] = 0.25F * x[i] + 0.75F * x[i + 1];
            nz[2 * i + 1] = 0.25F * z[i] + 0.75F * z[i + 1];
         }
         nx[0] = x[0];
         nz[0] = z[0];
         nx[nx.length - 1] = x[n - 1];
         nz[nz.length - 1] = z[n - 1];
         x = nx;
         z = nz;
      }
      // resample by length
      int n = x.length;
      float total = 0.0F;
      float[] at = new float[n];
      for (int i = 1; i < n; i++) {
         total += (float) Math.hypot(x[i] - x[i - 1], z[i] - z[i - 1]);
         at[i] = total;
      }
      int m = Math.max(2, (int) Math.ceil(total / step) + 1);
      float[] ox = new float[m], oz = new float[m];
      int j = 0;
      for (int k = 0; k < m; k++) {
         float s = Math.min(total, k * total / (m - 1));
         while (j < n - 2 && at[j + 1] < s) {
            j++;
         }
         float seg = at[j + 1] - at[j], t = seg <= 0.0F ? 0.0F : (s - at[j]) / seg;
         ox[k] = lerp(x[j], x[j + 1], t);
         oz[k] = lerp(z[j], z[j + 1], t);
      }
      return new float[][] {ox, oz};
   }
}
