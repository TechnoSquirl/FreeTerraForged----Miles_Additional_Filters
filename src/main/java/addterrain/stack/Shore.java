package addterrain.stack;


/**
 * How far a place lies from the shore (blocks: over 0 on land, under 0 at sea, FAR at most) and how much of a cliff coast the nearest
 * shore is (0 to 1). Worked out from the raw land alone on a grid of STEP blocks, kept by tiles of 256 blocks, read in between: the
 * same for whoever asks first. The shore's place between two points of the grid is read from their heights, so the distance runs evenly.
 */
public final class Shore {
   static final int STEP = 16, FAR = 320;
   private static final int SIDE = 16, PAD = FAR / STEP + 1, N = SIDE + 1 + 2 * PAD, KEPT = 4096;
   /** A tile's points with one more on every side. */
   private static final int WIDE = SIDE + 3;

   /** The raw land's height over the sea (blocks). */
   interface Land {
      float at(double x, double z);

      /** The land on a grid of side by side points step blocks apart, the first of them (x0, z0) steps from the middle of the world. */
      default float[] grid(int x0, int z0, int side, int step) {
         float[] h = new float[side * side];
         for (int i = 0; i < h.length; i++) {
            h[i] = this.at((x0 + i % side) * (double) step, (z0 + i / side) * (double) step);
         }
         return h;
      }
   }

   /** How much of a cliff coast a place of the shore is, by its noise alone. */
   interface Patch {
      double at(double x, double z);
   }

   private record Tile(float[] distance, float[] cliff) {
   }

   /** No shore within FAR. */
   private static final Tile INLAND = nowhere(FAR), OPEN_SEA = nowhere(-FAR);

   private static Tile nowhere(float distance) {
      float[] d = new float[WIDE * WIDE];
      java.util.Arrays.fill(d, distance);
      return new Tile(d, new float[d.length]);
   }

   private final Land land;
   private final Patch patch;
   private final Store<float[]> heights = new Store<>(2 * KEPT);
   private final Store<Tile> tiles = new Store<>(KEPT);
   private Coastline line;
   private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, null});

   Shore(Land land, Patch patch) {
      this(land, patch, 10.0, 18.0, Float.MAX_VALUE);
   }

   /**
    * With how high the land behind must stand for a cliff coast (none of it from, all of it to), and how high land counts for where between
    * two points of the grid the shore lies: a cliff stands just as near as a slope.
    */
   Shore(Land land, Patch patch, double from, double to, float counts) {
      this.land = land;
      this.patch = patch;
      this.from = from;
      this.to = to;
      this.counts = counts;
   }

   private final double from, to;
   private final float counts;

   private float counted(float h) {
      return Math.max(1.0E-3F, Math.min(this.counts, Math.abs(h)));
   }

   /** With a quick look whether a shore can lie near (else the land is read everywhere). */
   Shore near(Coastline line) {
      this.line = line;
      return this;
   }

   private boolean smooth;

   /** Read between the points of its grid without kinks along its lines. */
   Shore smooth() {
      this.smooth = true;
      return this;
   }

   void clear() {
      this.heights.clear();
      this.tiles.clear();
   }

   /** The distance from the shore at a place. */
   public float distance(double x, double z) {
      return this.read(x, z, true);
   }

   /** How much of a cliff coast the shore nearest to a place is. */
   public float cliff(double x, double z) {
      return this.read(x, z, false);
   }

   private float read(double x, double z, boolean distance) {
      double gx = x / STEP, gz = z / STEP;
      int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz), tx = Math.floorDiv(ix, SIDE), tz = Math.floorDiv(iz, SIDE);
      Tile t = this.tile(tx, tz);
      float[] v = distance ? t.distance : t.cliff;
      float fx = (float) (gx - ix), fz = (float) (gz - iz);
      int i = (iz - tz * SIDE + 1) * WIDE + ix - tx * SIDE + 1;
      if (this.smooth) {
         // (from the nine points round the nearest)
         i += (fx >= 0.5F ? 1 : 0) + (fz >= 0.5F ? WIDE : 0);
         fx -= fx >= 0.5F ? 1.0F : 0.0F;
         fz -= fz >= 0.5F ? 1.0F : 0.0F;
         return across(v, i - WIDE, fx) * 0.5F * (0.5F - fz) * (0.5F - fz) + across(v, i, fx) * (0.75F - fz * fz) + across(v, i + WIDE, fx) * 0.5F * (0.5F + fz) * (0.5F + fz);
      }
      return (v[i] * (1 - fx) + v[i + 1] * fx) * (1 - fz) + (v[i + WIDE] * (1 - fx) + v[i + WIDE + 1] * fx) * fz;
   }

   private static float across(float[] v, int i, float f) {
      return v[i - 1] * 0.5F * (0.5F - f) * (0.5F - f) + v[i] * (0.75F - f * f) + v[i + 1] * 0.5F * (0.5F + f) * (0.5F + f);
   }

   private static long key(int x, int z) {
      return Keys.of(x, z);
   }

   private Tile tile(int tx, int tz) {
      long key = key(tx, tz);
      Object[] l = this.last.get();
      if ((long) l[0] == key) {
         return (Tile) l[1];
      }
      Tile t = this.tiles.get(key);
      if (t == null) {
         t = this.make(tx, tz);
         this.tiles.put(key, t);
      }
      l[0] = key;
      l[1] = t;
      return t;
   }

   /** The raw land on the grid points of a tile. */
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
      int x0 = tx * SIDE - PAD, z0 = tz * SIDE - PAD;
      int side = this.line == null ? 0 : this.line.side(x0 * STEP, z0 * STEP, (x0 + N - 1) * STEP, (z0 + N - 1) * STEP);
      if (side != 0) {
         return side > 0 ? INLAND : OPEN_SEA;
      }
      float[] h = new float[N * N];
      float[] block = null;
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
      // the distance to the shore: from every point beside it, then on from neighbour to neighbour, with the shore it came from
      float most = FAR / (float) STEP;
      float[] d = new float[N * N];
      int[] from = new int[N * N];
      java.util.Arrays.fill(from, -1);
      java.util.Arrays.fill(d, most);
      for (int j = 0; j < N; j++) {
         for (int i = 0; i < N; i++) {
            int k = j * N + i;
            for (int q = 0; q < 9; q++) {
               int a = i + q % 3 - 1, b = j + q / 3 - 1;
               if (q == 4 || a < 0 || b < 0 || a >= N || b >= N) {
                  continue;
               }
               float o = h[b * N + a];
               if (o > 0.0F != h[k] > 0.0F) {
                  float way = (q & 1) == 0 ? 1.4142F : 1.0F, at = way * this.counted(h[k]) / (this.counted(h[k]) + this.counted(o));
                  if (at < d[k]) {
                     d[k] = at;
                     from[k] = k;
                  }
               }
            }
         }
      }
      for (int pass = 0; pass < 2; pass++) {
         for (int n = 0; n < N * N; n++) {
            int k = pass == 0 ? n : N * N - 1 - n, i = k % N, j = k / N;
            for (int q = pass == 0 ? 0 : 5; q < (pass == 0 ? 4 : 9); q++) {
               int a = i + q % 3 - 1, b = j + q / 3 - 1;
               if (a < 0 || b < 0 || a >= N || b >= N || h[b * N + a] > 0.0F != h[k] > 0.0F) {
                  continue;
               }
               float at = d[b * N + a] + ((q & 1) == 0 ? 1.4142F : 1.0F);
               if (at < d[k]) {
                  d[k] = at;
                  from[k] = from[b * N + a];
               }
            }
         }
      }
      // how much of a cliff coast: its shore's own noise, where the land behind it stands high
      java.util.HashMap<Integer, Float> strengths = new java.util.HashMap<>();
      float[] c = new float[N * N];
      for (int k = 0; k < c.length; k++) {
         c[k] = from[k] < 0 ? 0.0F : strengths.computeIfAbsent(from[k], s -> this.strength(h, s, x0, z0));
      }
      // (two shores as near may differ: smoothed over their border)
      for (int pass = 0; pass < 3; pass++) {
         float[] to = new float[c.length];
         for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
               float sum = 0.0F;
               for (int q = 0; q < 9; q++) {
                  int a = Math.max(0, Math.min(N - 1, i + q % 3 - 1)), b = Math.max(0, Math.min(N - 1, j + q / 3 - 1));
                  sum += c[b * N + a];
               }
               to[j * N + i] = sum / 9.0F;
            }
         }
         c = to;
      }
      float[] distance = new float[WIDE * WIDE], cliff = new float[distance.length];
      for (int j = -1; j <= SIDE + 1; j++) {
         for (int i = -1; i <= SIDE + 1; i++) {
            int k = (j + PAD) * N + i + PAD, o = (j + 1) * WIDE + i + 1;
            distance[o] = (h[k] > 0.0F ? 1.0F : -1.0F) * STEP * d[k];
            cliff[o] = c[k];
         }
      }
      return new Tile(distance, cliff);
   }

   private float strength(float[] h, int s, int x0, int z0) {
      int i = s % N, j = s / N;
      float high = 0.0F;
      for (int b = Math.max(0, j - 5); b <= Math.min(N - 1, j + 5); b++) {
         for (int a = Math.max(0, i - 5); a <= Math.min(N - 1, i + 5); a++) {
            high = Math.max(high, h[b * N + a]);
         }
      }
      double tall = addterrain.arches.ArchNoise.smoothstep(this.from, this.to, high);
      return tall <= 0.0 ? 0.0F : (float) (tall * this.patch.at((x0 + i) * (double) STEP, (z0 + j) * (double) STEP));
   }

   /**
    * The sea floor off a cliff coast (blocks over the sea), given the floor there: the sea is shallow under cliffs, a broad platform
    * they were cut back over, and falls away slowly to the deep; no longer from SHELF_TO blocks off. Never up out of the water.
    */
   static final double SHELF_FROM = 20.0, SHELF_TO = 240.0;

   float shelf(float floor, double x, double z, long seed) {
      return this.shelf(floor, x, z, seed, 1.0);
   }

   /** The same falling away so many times as steeply. */
   float shelf(float floor, double x, double z, long seed, double steep) {
      if (floor > -1.5F) {
         return floor;
      }
      float out = -this.distance(x, z);
      if (out >= SHELF_TO) {
         return floor;
      }
      float cliff = this.cliff(x, z);
      if (cliff <= 0.0F) {
         return floor;
      }
      out = Math.max(0.0F, out);
      double depth = 2.6 + 1.1 * addterrain.arches.ArchNoise.noise(seed + 91, x / 38.0, z / 38.0, 0.3) + 0.055 * steep * Math.max(0.0, out - SHELF_FROM)
         * (1.0 + 0.25 * addterrain.arches.ArchNoise.noise(seed + 92, x / 90.0, z / 90.0, 0.6));
      double away = addterrain.arches.ArchNoise.smoothstep(90.0, SHELF_TO, out);
      double to = -depth + (floor + depth) * away;
      return to <= floor ? floor : (float) (floor + (to - floor) * cliff);
   }
}
