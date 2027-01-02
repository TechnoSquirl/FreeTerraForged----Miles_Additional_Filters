package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * The way low coasts go down into the sea. FreeTerraForged ends its low land a block or two over the water and begins the sea floor six
 * blocks under it, straight down (world 53, 109182 -4201). Here the shore slopes: the last blocks of the land run down to the water and
 * the sea floor goes on from there, gently off sand and steeper off rock, until it meets the floor that was there.
 *
 * <p>Read from the raw land alone, on a grid of STEP blocks kept by tiles: the same whoever asks first. Shores the cliff coasts have cut
 * back are left to them (their beach lies farther in). Never land out of sea: the floor only comes up under the water.
 */
public final class Beaches {
   static final int STEP = 4, SIDE = 16, FAR = 64;
   private static final int KEPT = 4096;
   /** The highest sea floor off the shore (blocks under the sea's level). */
   static final double LEAST_DEEP = 0.35;
   /** Land as high stands as it is (blocks). */
   private static final float HIGHEST = 13.0F;

   /** What the sea cuts at a shore place: how far in front of the cliff's edge it lies (0 or below: not cut). */
   interface Cut {
      double at(double x, double z);
   }

   /** On a tile's grid: the distance from the shore (blocks, FAR at most) and how much of a low, uncut shore the nearest is. */
   private record Tile(float[] distance, float[] low) {
   }

   private static final Tile NOTHING = new Tile(null, null);
   private final long seed;
   private final Shore.Land land;
   private final Shore shore;
   private final Cut cut;
   private final Dunes dunes;
   private final double width, slope;
   /** How far from the shore it reaches: FAR, farther where the sliders make beaches broader or the sea floor gentler. */
   private final int far, pad, n;
   private final Store<float[]> heights = new Store<>(8 * KEPT);
   private final Store<Tile> tiles = new Store<>(4 * KEPT);
   private Coastline line;
   private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, NOTHING});

   Beaches(long seed, Shore.Land land, Shore shore, Cut cut) {
      this(seed, land, shore, cut, 1.0, 1.0);
   }

   /** With the world's sliders (1: as they come): how broad beaches are, and how steeply the sea floor falls off the shore. */
   Beaches(long seed, Shore.Land land, Shore shore, Cut cut, double width, double slope) {
      this.width = width;
      this.slope = slope;
      this.far = STEP * (int) Math.ceil(FAR / STEP * Math.max(1.0, Math.max(width, 1.0 / slope)));
      this.pad = this.far / STEP + 1;
      this.n = SIDE + 1 + 2 * this.pad;
      this.seed = seed ^ 0xBEAC4L;
      this.land = land;
      this.shore = shore;
      this.cut = cut;
      this.dunes = new Dunes(this.seed, this::broad);
   }

   /** With a quick look whether a shore can lie near (else the land is read everywhere). */
   Beaches near(Coastline line) {
      this.line = line;
      return this;
   }

   void clear() {
      this.heights.clear();
      this.tiles.clear();
   }

   /** How sandy a coast is at a place (0 rock, 1 sand): stretches some hundred blocks long, more of them sand. */
   public double sandy(double x, double z) {
      return ArchNoise.smoothstep(-0.3, 0.05, ArchNoise.noise(this.seed + 1, x / 210.0, z / 210.0, 0.3) + 0.3 * ArchNoise.noise(this.seed + 2, x / 47.0, z / 47.0, 0.6));
   }

   /** How far in from the water a broad beach runs at a place (blocks; 0: none), along some sandy stretches some hundred blocks long. */
   public double broad(double x, double z) {
      // (by the broad lie of the sand alone: a small sandy patch made a round plate of beach cut into the land, world 67, 102122 19321)
      double much = ArchNoise.smoothstep(-0.06, 0.22, ArchNoise.noise(this.seed + 7, x / 300.0, z / 300.0, 0.5)) * ArchNoise.smoothstep(-0.28, 0.06, ArchNoise.noise(this.seed + 1, x / 210.0, z / 210.0, 0.3));
      return much <= 0.0 ? 0.0 : this.width * much * (40.0 + 22.0 * ArchNoise.noise(this.seed + 8, x / 110.0, z / 110.0, 0.2));
   }

   /** The highest a broad beach stands so far in (d, blocks): nearly flat, then up into the land. */
   private double strand(double d, double wide, double x, double z) {
      return 0.5 + 0.055 * d + this.strandHeaps(d, x, z) + 0.4 * Math.max(0.0, d - wide);
   }

   /** How far the sand of a beach swells so far in: hardly to be seen. (Heaps a block or three high all over it were no dunes: world 67, 102539 17680.) */
   double strandHeaps(double d, double x, double z) {
      return ArchNoise.smoothstep(10.0, 30.0, d) * Math.max(0.0, 0.8 * ArchNoise.noise(this.seed + 9, x / 46.0, z / 46.0, 0.3));
   }

   /** How deep the floor lies so far off the shore (blocks), given how sandy the coast is. */
   private double deep(double d, double sandy, double x, double z) {
      double broad = Math.min(1.0, this.broad(x, z) / 30.0), slope = this.slope * (0.34 - 0.21 * sandy) * (1.0 - 0.45 * broad) * (1.0 + 0.3 * ArchNoise.noise(this.seed + 3, x / 33.0, z / 33.0, 0.2));
      return LEAST_DEEP + slope * d + this.slope * (0.004 - 0.0015 * broad) * d * d + (0.35 + 0.5 * (1.0 - sandy)) * ArchNoise.noise(this.seed + 4, x / 13.0, z / 13.0, 0.7) * ArchNoise.smoothstep(2.0, 12.0, d);
   }

   /** The land's height (blocks over the sea) with its shore sloping into the water, given it (h) and the raw land there (raw). */
   public float apply(float h, float raw, double x, double z) {
      if (h > HIGHEST || h < -52.0F || raw > 0.0F && h <= 0.0F) {
         return h;
      }
      double[] at = this.read(x, z);
      if (at == null) {
         return h;
      }
      // (to nothing before it is so far from the shore that no tile is made: round a speck the shore leaves out it ended at a tile's edge)
      double last = this.far + 2 * Shore.STEP, d = at[0], much = at[1] * ArchNoise.smoothstep(this.far, this.far - 20.0, d) * ArchNoise.smoothstep(last, last - 24.0, Math.abs(this.shore.distance(x, z)));
      if (much <= 0.0) {
         return h;
      }
      double sandy = this.sandy(x, z);
      if (raw > 0.0F) {
         // the land's last blocks run down to the water
         double most = 0.55 + (0.36 - 0.2 * sandy) * d, wide = this.broad(x, z) * ArchNoise.smoothstep(0.7, 0.95, at[1]);
         if (h > most) {
            h = (float) (h + (most - h) * much * ArchNoise.smoothstep(6.0, 2.5, h));
         }
         // along a broad beach it has laid the low land flat
         double flat = wide < 8.0 ? h : this.strand(d, wide, x, z);
         h = h <= flat ? h : (float) (h + (flat - h) * much * ArchNoise.smoothstep(8.0, 20.0, wide) * ArchNoise.smoothstep(HIGHEST, HIGHEST - 5.0, h));
         // and the wind has heaped its sand up behind it (not against land that stands up)
         double dune = this.dunes.height(d, x, z) * ArchNoise.smoothstep(0.7, 0.95, at[1]);
         return dune <= 0.0 ? h : (float) (h + dune * ArchNoise.smoothstep(6.5, 4.0, h));
      }
      // (to nothing over a longer way than rock: where the land falls off steeply the beach broke off: world 70, 104818 -882)
      much *= ArchNoise.smoothstep(-52.0, -8.0, h);
      double to = smoothMax(h, -this.deep(d, sandy, x, z), 2.0);
      return (float) Math.max(h, Math.min(-LEAST_DEEP, h + (to - h) * much));
   }

   /** How high dunes are heaped up at a place (blocks, 0 where there are none). */
   public double dune(double x, double z) {
      double[] at = this.read(x, z);
      return at == null ? 0.0 : this.dunes.height(at[0], x, z) * ArchNoise.smoothstep(0.7, 0.95, at[1]);
   }

   /** The height of the sand at a place (blocks over the sea) where a sandy shore lies there; NaN where none does. */
   public double sand(double x, double z, float height) {
      if (height > 17.0F || height < -4.5F) {
         return Double.NaN;
      }
      double[] at = this.read(x, z);
      if (at != null && height > 1.0F) {
         // in the dunes: as they are overgrown
         if (this.dunes.height(at[0], x, z) * ArchNoise.smoothstep(0.7, 0.95, at[1]) > 0.7) {
            return this.dunes.bare(at[0], x, z, this.speck(x, z)) ? height : Double.NaN;
         }
      }
      // (a broad beach is sand all along, small rocky patches of the coast's fine grain or not)
      if (height > 7.0F || at == null || at[1] < 0.5 || Math.max(this.sandy(x, z), ArchNoise.smoothstep(10.0, 24.0, this.broad(x, z))) < 0.45 + 0.2 * ArchNoise.noise(this.seed + 5, x / 6.0, z / 6.0, 0.1) + 0.08 * this.speck(x, z)) {
         return Double.NaN;
      }
      // (at 0 lies dry land level with the water)
      if (height < 0.0F) {
         return at[0] <= 40.0 ? height : Double.NaN;
      }
      double wide = this.width * (6.0 + 4.5 * ArchNoise.noise(this.seed + 6, x / 24.0, z / 24.0, 0.4)), broad = this.broad(x, z) * ArchNoise.smoothstep(0.7, 0.95, at[1]);
      // grown over from behind: in tongues and bays, its edge speckled, patches of sand behind it and of green before it
      double lobes = ArchNoise.noise(this.seed + 11, x / 27.0, z / 27.0, 0.4), rough = ArchNoise.noise(this.seed + 12, x / 7.0, z / 7.0, 0.6), patches = ArchNoise.noise(this.seed + 13, x / 5.0, z / 5.0, 0.2);
      double narrow = wide * (1.0 + 0.4 * lobes) + 1.5 * rough + 1.5 * this.speck(x, z) - at[0];
      double past = broad * (1.0 + 0.42 * lobes) + 5.0 * rough + 3.4 * this.speck(x, z) - at[0];
      past += past > -14.0 && past < 12.0 ? 26.0 * Math.copySign(Math.max(0.0, Math.abs(patches) - 0.14), patches) : 0.0;
      return narrow >= 0.0 && height <= 2.2 + 1.5 * rough + 0.7 * this.speck(x, z) || broad > 8.0 && past >= 0.0 ? height : Double.NaN;
   }

   /** A column's own chance, -1 to 1, most often near 0. */
   private double speck(double x, double z) {
      long a = (long) Math.floor(x), b = (long) Math.floor(z);
      return ArchNoise.unit(this.seed + 14, a, b) - ArchNoise.unit(this.seed + 15, a, b);
   }

   private static double smoothMax(double a, double b, double r) {
      double t = Math.max(0.0, Math.min(1.0, 0.5 + 0.5 * (a - b) / r));
      return b + (a - b) * t + r * t * (1.0 - t);
   }

   // ---------------------------------------------------------------------------------------------------------------- the field

   private static long key(int x, int z) {
      return Keys.of(x, z);
   }

   /** The distance from the shore and how much of a low shore it is, or null where none is near. */
   private double[] read(double x, double z) {
      double gx = x / STEP, gz = z / STEP;
      int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz), tx = Math.floorDiv(ix, SIDE), tz = Math.floorDiv(iz, SIDE);
      long key = key(tx, tz);
      Object[] l = this.last.get();
      Tile t;
      if ((long) l[0] == key) {
         t = (Tile) l[1];
      } else {
         t = this.tiles.get(key);
         if (t == null) {
            t = this.make(tx, tz);
            this.tiles.put(key, t);
         }
         l[0] = key;
         l[1] = t;
      }
      if (t == NOTHING) {
         return null;
      }
      double fx = gx - ix, fz = gz - iz;
      int i = (iz - tz * SIDE) * (SIDE + 1) + ix - tx * SIDE;
      return new double[] {read(t.distance, i, fx, fz), read(t.low, i, fx, fz)};
   }

   private static double read(float[] v, int i, double fx, double fz) {
      return (v[i] * (1 - fx) + v[i + 1] * fx) * (1 - fz) + (v[i + SIDE + 1] * (1 - fx) + v[i + SIDE + 2] * fx) * fz;
   }

   private float[] heights(int tx, int tz) {
      long key = key(tx, tz);
      float[] h = this.heights.get(key);
      if (h == null) {
         h = this.land.grid(tx * SIDE, tz * SIDE, SIDE, STEP);
         this.heights.put(key, h);
      }
      return h;
   }

   private Tile make(int tx, int tz) {
      int size = SIDE * STEP, pad = this.pad * STEP, N = this.n;
      if (this.line != null && this.line.side(tx * size - pad, tz * size - pad, (tx + 1) * size + pad, (tz + 1) * size + pad) != 0) {
         return NOTHING;
      }
      double half = 0.5 * SIDE * STEP, mx = tx * SIDE * STEP + half, mz = tz * SIDE * STEP + half;
      if (Math.abs(this.shore.distance(mx, mz)) > this.far + 1.5 * half + 2 * Shore.STEP) {
         return NOTHING;
      }
      int x0 = tx * SIDE - this.pad, z0 = tz * SIDE - this.pad;
      float[] h = new float[N * N], block = null;
      int bx = 0, bz = 0;
      for (int j = 0; j < N; j++) {
         for (int i = 0; i < N; i++) {
            int qx = Math.floorDiv(x0 + i, SIDE), qz = Math.floorDiv(z0 + j, SIDE);
            if (block == null || qx != bx || qz != bz) {
               block = this.heights(qx, qz);
               bx = qx;
               bz = qz;
            }
            h[j * N + i] = block[(z0 + j - qz * SIDE) * SIDE + x0 + i - qx * SIDE];
         }
      }
      // the shore's places on the grid's lines, and how low and uncut the coast is at each
      java.util.ArrayList<double[]> shores = new java.util.ArrayList<>();
      for (int j = 0; j < N; j++) {
         for (int i = 0; i < N; i++) {
            float a = h[j * N + i];
            for (int q = 0; q < 2; q++) {
               if ((q == 0 ? i : j) + 1 >= N) {
                  continue;
               }
               float b = q == 0 ? h[j * N + i + 1] : h[(j + 1) * N + i];
               if (a > 0.0F == b > 0.0F) {
                  continue;
               }
               // (the raw shore is a step: found between the two by halving, not from their heights)
               double lo = 0.0, hi = 1.0;
               for (int k = 0; k < 2; k++) {
                  double m = 0.5 * (lo + hi);
                  boolean dry = this.land.at((x0 + i + (q == 0 ? m : 0.0)) * STEP, (z0 + j + (q == 0 ? 0.0 : m)) * STEP) > 0.0F;
                  if (dry == a > 0.0F) {
                     lo = m;
                  } else {
                     hi = m;
                  }
               }
               double t = 0.5 * (lo + hi), sx = (x0 + i + (q == 0 ? t : 0.0)) * STEP, sz = (z0 + j + (q == 0 ? 0.0 : t)) * STEP;
               float high = 0.0F;
               for (int d = -6; d <= 6; d += 2) {
                  for (int e = -6; e <= 6; e += 2) {
                     high = Math.max(high, h[Math.max(0, Math.min(N - 1, j + d)) * N + Math.max(0, Math.min(N - 1, i + e))]);
                  }
               }
               double low = (1.0 - 0.6 * ArchNoise.smoothstep(9.0, 22.0, high)) * ArchNoise.smoothstep(6.0, 0.0, this.cut.at(sx, sz));
               shores.add(new double[] {sx, sz, low});
            }
         }
      }
      if (shores.isEmpty()) {
         return NOTHING;
      }
      float[] distance = new float[(SIDE + 1) * (SIDE + 1)], low = new float[distance.length];
      for (int k = 0; k < distance.length; k++) {
         double x = (tx * SIDE + k % (SIDE + 1)) * (double) STEP, z = (tz * SIDE + k / (SIDE + 1)) * (double) STEP, best = Double.MAX_VALUE, sum = 0.0, all = 0.0;
         for (double[] s : shores) {
            best = Math.min(best, (s[0] - x) * (s[0] - x) + (s[1] - z) * (s[1] - z));
         }
         best = Math.sqrt(best);
         // of the shores about as near: no seam between two kinds of coast
         for (double[] s : shores) {
            double w = 1.0 - (Math.hypot(s[0] - x, s[1] - z) - best) / 14.0;
            if (w > 0.0) {
               sum += w * w * s[2];
               all += w * w;
            }
         }
         distance[k] = (float) Math.min(this.far, best);
         low[k] = (float) (sum / all);
      }
      return new Tile(distance, low);
   }
}
