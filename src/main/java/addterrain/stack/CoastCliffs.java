package addterrain.stack;

import addterrain.arches.ArchNoise;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cliff coasts, in the big pass (before rivers, so the rivers, FreeTerraForged's erosion and the coast all see them): along patches of
 * coast a few hundred blocks long, the sea has cut the shore back into the higher land.
 *
 * <p>From every place of the raw shore the sea has cut as far in as the land it meets there stands high enough to hold a cliff (its
 * reach). What lies within a shore place's reach of it is cut, the rest is left as it was; so every cut runs in from the shore
 * itself, and no pit can lie in the land behind (world 51, 98130 -2380). Where that ends is the cliff's edge: edge() says how
 * far out in front of it a place lies (blocks, under 0 behind it, in the land).
 *
 * <p>Down from the edge the face is sheer here and slumped there. Where it is sheer and tall it hangs over: its foot is worn back under
 * the brow (hollow(), carved with the arches at the blocks' stage). At the foot lies a beach, or water and fallen rock; then the
 * shallow platform the cliff was cut back over. Land is only lowered, never raised.
 */
public final class CoastCliffs {
   private final long seed;
   /** What rain wears out of the faces (laid on them by BigPass). */
   final Wear wear;

   /** The tallest cliff the sea cuts (blocks over it), and the lowest. */
   public static final double TALLEST = 70.0, LEAST = 12.0;
   /** How far in from the raw shore the sea may have cut at most (blocks). */
   static final int REACH = 88;
   /** How far behind its edge a slumped face still lowers the land (blocks). */
   static final double FACE = 56.0;
   /** Land so high within REACH of the shore makes a cliff coast wherever it is (blocks). */
   public static final double GREAT = 60.0;
   /** The platform before the foot: how far under the water (blocks). */
   static final double PLATFORM = 2.8;
   /** How far the foot of an overhanging cliff is worn back under its brow for every block it stands, and at most (blocks). */
   static final double UNDER = 0.32, UNDER_MOST = 15.0;
   private double hangsLeast = 0.0, hangsMost = 8.0;
   /** The grid the cut is worked out on (blocks), its tiles, and how far past a tile the shores that reach it are looked for. */
   private static final int STEP = 8, SIDE = 16, PAD = 1, N = SIDE + 1 + 2 * PAD, FAR = REACH / STEP + 2, KEPT = 4096;

   /** The raw land (FreeTerraForged's before the big pass): height over the sea at a place, blocks. */
   public interface Raw extends addterrain.stack.Shore.Land {
      float at(double x, double z);

      /** Whether it is always the same land for this coast (the world's), whoever asks. */
      default boolean same() {
         return false;
      }
   }

   /** A place of the raw shore: how far in from it the sea has cut, and how high the land it met there stands. */
   private record Shore(float x, float z, float reach, float high) {
   }

   /** On a tile's grid: how far in front of the cliff's edge, the reach of the shore that cut it, and that cliff's height. */
   private record Tile(float[] edge, float[] reach, float[] high) {
   }

   private static final class Cut {
      final Store<float[]> heights = new Store<>(4 * KEPT);
      final Store<Shore[]> shores = new Store<>(4 * KEPT);
      final Store<Tile> tiles = new Store<>(4 * KEPT);
   }

   private final java.util.Map<Object, Cut> cuts = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
   private final Cut world = new Cut();
   private Coastline line;
   /** The world's sliders: no cliff coasts at all, and how much more of the coast is cliff (0: as it comes); the others for 1 as it comes. */
   private final boolean none;
   private final double more, height, beach, slope;
   /** How far the edge wanders (1: as it comes), and how much the face stands in ledges. */
   private final double wanders, ledges;

   /** With the world's slider: how many coasts are cliffs (1: as they come, 0: none). */
   public CoastCliffs(long seed, double amount) {
      this(seed, amount, 1.0, 1.0, 1.0, 1.0);
   }

   /** With the world's sliders: also how high cliffs stand, how worn they are, how broad the beaches before them and how steep the sea floor off those (1: as they come). */
   public CoastCliffs(long seed, double amount, double height, double erosion, double beach, double slope) {
      this.seed = seed ^ 0xC11FF5L;
      this.none = !(amount > 0.0);
      this.more = amount > 1.0 ? 0.17 * (amount - 1.0) : 0.7 * (amount - 1.0);
      this.height = height;
      this.wanders = erosion <= 1.0 ? erosion : 1.0 + 0.35 * (erosion - 1.0);
      this.ledges = 0.4 * Math.min(1.0, erosion);
      this.beach = beach;
      this.slope = slope;
      this.wear = new Wear(this.seed, erosion);
   }

   public CoastCliffs(long seed) {
      this(seed, 1.0);
   }

   /** How deep the hollow under an overhanging cliff is: under the lowest and under the highest of them (blocks). */
   public CoastCliffs overhangs(double least, double most) {
      this.hangsMost = Math.max(least, most);
      this.hangsLeast = least;
      return this;
   }

   /** With a quick look whether a shore can lie near (else the land is read everywhere). */
   public CoastCliffs near(Coastline line) {
      this.line = line;
      return this;
   }

   public void clear() {
      this.world.heights.clear();
      this.world.shores.clear();
      this.world.tiles.clear();
   }

   private Cut cut(Raw raw) {
      return raw.same() ? this.world : this.cuts.computeIfAbsent(raw, k -> new Cut());
   }

   // ---------------------------------------------------------------------------------------------------- what a coast is like

   /** How strongly a place lies in a cliff patch (0: a beach coast), from noise a few hundred blocks across with ragged edges. */
   public double patch(double x, double z) {
      double n = ArchNoise.noise(this.seed, x / 420.0, z / 420.0, 0.3) + 0.35 * ArchNoise.noise(this.seed + 1, x / 90.0, z / 90.0, 0.7);
      return this.none ? 0.0 : ArchNoise.smoothstep(0.1, 0.35, n + this.more);
   }

   /** How high the land must stand for the sea to stop at it here (blocks over the sea): 12 to 26, along a few grand stretches up to TALLEST. */
   public double stands(double x, double z) {
      double base = 12.0 + 14.0 * (0.5 + 0.5 * ArchNoise.noise(this.seed + 2, x / 260.0, z / 260.0, 0.1));
      return this.height * (base + (TALLEST - base) * this.grand(x, z));
   }

   /** How grand a cliff coast is at a place (0 to 1): great cliffs stand along few stretches, some hundred blocks long. */
   public double grand(double x, double z) {
      return ArchNoise.smoothstep(0.32, 0.7, ArchNoise.noise(this.seed + 5, x / 360.0, z / 360.0, 0.6));
   }

   /** How sheer the face is at a place (0 slumped, 1 a wall). */
   double sheer(double x, double z) {
      return ArchNoise.smoothstep(-0.42, 0.02, ArchNoise.noise(this.seed + 21, x / 130.0, z / 130.0, 0.2) + 0.3 * ArchNoise.noise(this.seed + 22, x / 37.0, z / 37.0, 0.7));
   }

   /** How far the face round a place is worn down to a slope, taken broadly (0 to 1): how much lies at its foot, which the sea spreads along it. */
   private double worn(double x, double z) {
      return ArchNoise.smoothstep(0.02, -0.26, ArchNoise.noise(this.seed + 21, x / 130.0, z / 130.0, 0.2) + 0.12 * ArchNoise.noise(this.seed + 22, x / 37.0, z / 37.0, 0.7));
   }

   /** How much of a beach lies at the foot at a place (0 none: water and fallen rock, 1). */
   public double beachy(double x, double z) {
      return ArchNoise.smoothstep(-0.28, 0.02, ArchNoise.noise(this.seed + 20, x / 150.0, z / 150.0, 0.4));
   }

   /** How far the foot of a cliff so high is worn back under its brow at a place (blocks; 0: it does not hang over). */
   private double under(double x, double z, double high) {
      double tall = ArchNoise.smoothstep(14.0, 24.0, high);
      return tall <= 0.0 ? 0.0 : tall * this.hung(x, z) * (this.hangsLeast + (this.hangsMost - this.hangsLeast) * Math.min(1.0, UNDER * high / UNDER_MOST));
   }

   /** The grid how far cliffs hang over is smoothed on (blocks), and over how many of its points to each side. */
   private static final int HUNG = 12, HUNG_FAR = 2;
   private final ConcurrentHashMap<Long, Float> hung = new ConcurrentHashMap<>();

   /** How much cliffs hang over at a place (0 to 1), smoothed along the shore: an overhang begins and ends over some 40 blocks. */
   private double hung(double x, double z) {
      double gx = x / HUNG, gz = z / HUNG;
      int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz);
      double fx = ArchNoise.smoothstep(0.0, 1.0, gx - ix), fz = ArchNoise.smoothstep(0.0, 1.0, gz - iz);
      double a = this.hungAt(ix, iz) * (1.0 - fx) + this.hungAt(ix + 1, iz) * fx, b = this.hungAt(ix, iz + 1) * (1.0 - fx) + this.hungAt(ix + 1, iz + 1) * fx;
      return ArchNoise.smoothstep(0.1, 0.95, a * (1.0 - fz) + b * fz);
   }

   private float hungAt(int ix, int iz) {
      long key = key(ix, iz);
      Float made = this.hung.get(key);
      if (made != null) {
         return made;
      }
      double sum = 0.0, all = 0.0;
      for (int j = -HUNG_FAR; j <= HUNG_FAR; j++) {
         for (int i = -HUNG_FAR; i <= HUNG_FAR; i++) {
            double x = (ix + i) * (double) HUNG, z = (iz + j) * (double) HUNG, w = (HUNG_FAR + 1 - Math.abs(i)) * (HUNG_FAR + 1 - Math.abs(j));
            sum += w * ArchNoise.smoothstep(0.6, 0.9, this.sheer(x, z)) * ArchNoise.smoothstep(-0.4, -0.15, ArchNoise.noise(this.seed + 23, x / 80.0, z / 80.0, 0.5));
            all += w;
         }
      }
      float h = (float) (sum / all);
      if (this.hung.size() > 1 << 16) {
         this.hung.clear();
      }
      this.hung.put(key, h);
      return h;
   }

   /**
    * How the edge wanders (blocks): spurs and bays, and gullies worn back into it. It changes by less than a block for each block
    * along, so what it cuts still opens to the shore (nor much more where the slider wears them more).
    */
   private double wander(double x, double z) {
      double g = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(this.seed + 26, x / 40.0, z / 40.0, 0.6)) / 0.35);
      return this.wanders * (5.0 * ArchNoise.noise(this.seed + 24, x / 48.0, z / 48.0, 0.3) + 1.6 * ArchNoise.noise(this.seed + 25, x / 13.0, z / 13.0, 0.8) + 3.0 * g * g - 0.5);
   }

   // ---------------------------------------------------------------------------------------------------------- where it is cut

   private static long key(int x, int z) {
      return Keys.of(x, z);
   }

   /** The raw land on the grid points of a tile. */
   private static float[] heights(Cut cut, Raw raw, int tx, int tz) {
      long key = key(tx, tz);
      float[] h = cut.heights.get(key);
      if (h == null) {
         h = raw.grid(tx * SIDE, tz * SIDE, SIDE, STEP);
         cut.heights.put(key, h);
      }
      return h;
   }

   /** The raw land on the grid points of a square of n points from (x0, z0). */
   private static float[] square(Cut cut, Raw raw, int x0, int z0, int n) {
      float[] h = new float[n * n];
      for (int tz = Math.floorDiv(z0, SIDE); tz <= Math.floorDiv(z0 + n - 1, SIDE); tz++) {
         for (int tx = Math.floorDiv(x0, SIDE); tx <= Math.floorDiv(x0 + n - 1, SIDE); tx++) {
            float[] t = heights(cut, raw, tx, tz);
            for (int z = Math.max(z0, tz * SIDE); z < Math.min(z0 + n, (tz + 1) * SIDE); z++) {
               int from = Math.max(x0, tx * SIDE), to = Math.min(x0 + n, (tx + 1) * SIDE);
               System.arraycopy(t, (z - tz * SIDE) * SIDE + from - tx * SIDE, h, (z - z0) * n + from - x0, to - from);
            }
         }
      }
      return h;
   }

   /** The grid points within REACH of one, the nearest first: dx, dz. */
   private static final int[][] ROUND = java.util.stream.IntStream.range(0, (2 * FAR + 1) * (2 * FAR + 1))
      .mapToObj(i -> new int[] {i % (2 * FAR + 1) - FAR, i / (2 * FAR + 1) - FAR}).filter(p -> Math.hypot(p[0], p[1]) * STEP <= REACH + STEP)
      .sorted(java.util.Comparator.<int[]>comparingInt(p -> p[0] * p[0] + p[1] * p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[1])).toArray(int[][]::new);

   /** The places of the raw shore on the grid's lines in a tile that the sea has cut in from. */
   private Shore[] shores(Cut cut, Raw raw, int tx, int tz) {
      long key = key(tx, tz);
      Shore[] made = cut.shores.get(key);
      if (made != null) {
         return made;
      }
      if (this.none(tx, tz, tx + 1, tz + 1, STEP)) {
         return NO_SHORES;
      }
      float[] own = heights(cut, raw, tx, tz);
      boolean dry = false, wet = false;
      for (float h : own) {
         dry |= h > 0.0F;
         wet |= h <= 0.0F;
      }
      java.util.ArrayList<Shore> found = new java.util.ArrayList<>();
      int n = SIDE + 1 + 2 * FAR, x0 = tx * SIDE - FAR, z0 = tz * SIDE - FAR;
      float[] h = null;
      if (!dry || !wet) {
         // (its last row and column cross into the next tiles)
         float[] a = heights(cut, raw, tx + 1, tz), b = heights(cut, raw, tx, tz + 1);
         for (int k = 0; k < SIDE; k++) {
            dry |= a[k * SIDE] > 0.0F || b[k] > 0.0F;
            wet |= a[k * SIDE] <= 0.0F || b[k] <= 0.0F;
         }
      }
      if (dry && wet) {
         h = square(cut, raw, x0, z0, n);
         for (int j = FAR; j < FAR + SIDE; j++) {
            for (int i = FAR; i < FAR + SIDE; i++) {
               float a = h[j * n + i];
               for (int q = 0; q < 2; q++) {
                  float b = q == 0 ? h[j * n + i + 1] : h[(j + 1) * n + i];
                  if (a > 0.0F == b > 0.0F) {
                     continue;
                  }
                  float t = a / (a - b);
                  Shore s = this.shore(h, n, x0, z0, i, j, (x0 + i + (q == 0 ? t : 0)) * STEP, (z0 + j + (q == 0 ? 0 : t)) * STEP);
                  if (s != null) {
                     found.add(s);
                  }
               }
            }
         }
      }
      made = found.isEmpty() ? NO_SHORES : found.toArray(new Shore[0]);
      cut.shores.put(key, made);
      return made;
   }

   /** How far in from the raw shore at (x, z), by the grid point (i, j) of h, the sea has cut; null where it has not. */
   private Shore shore(float[] h, int n, int x0, int z0, int i, int j, float x, float z) {
      double m = ArchNoise.smoothstep(0.1, 0.7, this.patch(x, z));
      float most = 0.0F;
      for (int[] p : ROUND) {
         most = Math.max(most, h[(j + p[1]) * n + i + p[0]]);
      }
      // where high country comes right down to the sea it is a cliff coast as well, patch or not
      // (along some stretches: along the others the mountain runs down into the sea as it is, a beach at its foot)
      double great = ArchNoise.smoothstep(GREAT, GREAT + 25.0, most) * ArchNoise.smoothstep(0.03, 0.23, ArchNoise.noise(this.seed + 6, x / 300.0, z / 300.0, 0.4));
      m = Math.max(m, great);
      if (m <= 0.0) {
         return null;
      }
      double high = Math.min(Math.max(this.stands(x, z), this.height * 24.0 * great), most - 3.0);
      // (lower cliffs by the slider stand where the others would: no more coasts of them)
      if (high < LEAST && (this.height >= 1.0 || Math.min(high / this.height, most - 3.0) < LEAST)) {
         // no cliff where the land behind is low: the coast there stays a beach
         return null;
      }
      double near = Double.MAX_VALUE;
      for (int[] p : ROUND) {
         double d = Math.hypot((x0 + i + p[0]) * STEP - x, (z0 + j + p[1]) * STEP - z);
         if (d - 1.5 * STEP > near) {
            break;
         }
         float g = h[(j + p[1]) * n + i + p[0]];
         if (g < high) {
            continue;
         }
         // it reached that height a little before that point of the grid
         int bi = i + p[0] - Integer.signum(p[0]), bj = j + p[1] - Integer.signum(p[1]);
         float before = h[bj * n + bi];
         double back = before < high ? STEP * Math.hypot(bi - i - p[0], bj - j - p[1]) * (g - high) / Math.max(1.0E-3, g - before) : 0.0;
         near = Math.min(near, Math.max(1.0, d - back));
      }
      if (near == Double.MAX_VALUE) {
         return null;
      }
      return new Shore(x, z, (float) (m * Math.min(REACH, near)), (float) high);
   }

   private static final Shore[] NO_SHORES = new Shore[0];

   /** Whether surely no shore lies from one tile to before another (and so many blocks on). */
   private boolean none(int tx0, int tz0, int tx1, int tz1, int on) {
      int size = SIDE * STEP;
      return this.line != null && this.line.side(tx0 * size, tz0 * size, tx1 * size + on, tz1 * size + on) != 0;
   }

   private Tile tile(Cut cut, Raw raw, int tx, int tz) {
      long key = key(tx, tz);
      Tile made = cut.tiles.get(key);
      if (made != null) {
         return made;
      }
      if (this.none(tx - 1, tz - 1, tx + 2, tz + 2, STEP)) {
         cut.tiles.put(key, NOTHING);
         return NOTHING;
      }
      java.util.ArrayList<Shore> near = new java.util.ArrayList<>();
      double bx0 = (tx * SIDE - PAD) * STEP, bz0 = (tz * SIDE - PAD) * STEP, across = (N - 1) * STEP;
      for (int b = -1; b <= 1; b++) {
         for (int a = -1; a <= 1; a++) {
            for (Shore s : this.shores(cut, raw, tx + a, tz + b)) {
               double dx = Math.max(0.0, Math.max(bx0 - s.x, s.x - bx0 - across)), dz = Math.max(0.0, Math.max(bz0 - s.z, s.z - bz0 - across));
               if (Math.hypot(dx, dz) < s.reach + FACE + 8.0) {
                  near.add(s);
               }
            }
         }
      }
      float[][] v = new float[3][N * N];
      java.util.Arrays.fill(v[0], (float) -(FACE + 24.0));
      for (int k = 0; k < N * N && !near.isEmpty(); k++) {
         double x = bx0 + k % N * STEP, z = bz0 + k / N * STEP;
         float best = v[0][k];
         for (Shore s : near) {
            float e = s.reach - (float) Math.hypot(x - s.x, z - s.z);
            if (e > best) {
               best = e;
               v[1][k] = s.reach;
               v[2][k] = s.high;
            }
         }
         v[0][k] = best;
      }
      // smoothed over its neighbours: the reach of single shore places leaves no scallops
      float[][] to = new float[3][(SIDE + 1) * (SIDE + 1)];
      for (int c = 0; c < 3; c++) {
         for (int j = 0; j <= SIDE; j++) {
            for (int i = 0; i <= SIDE; i++) {
               float sum = 0.0F;
               for (int q = 0; q < 9; q++) {
                  sum += v[c][(j + PAD + q / 3 - 1) * N + i + PAD + q % 3 - 1] * (2 - Math.abs(q % 3 - 1)) * (2 - Math.abs(q / 3 - 1));
               }
               to[c][j * (SIDE + 1) + i] = sum / 16.0F;
            }
         }
      }
      made = near.isEmpty() ? NOTHING : new Tile(to[0], to[1], to[2]);
      cut.tiles.put(key, made);
      return made;
   }

   private static final Tile NOTHING = new Tile(null, null, null);
   private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {null, 0L, null});

   /**
    * What the sea made of a place: how far in front of the cliff's edge it lies (under 0 behind it), how high the cliff stands there,
    * how far its foot is worn back, and how sheer its face is: these of the edge straight out from the place, so that no slumped
    * stretch lies behind a sheer one; where that edge lies (footX, footZ); and how far the sea cuts in there (reach: to nothing at a stretch's ends).
    */
   public record Place(double edge, double high, double under, double sheer, double worn, double footX, double footZ, double reach) {
   }

   /**
    * What the sea made of a place, or null where no cliff is near. The cut is read a few blocks aside, this way here and that way there:
    * its outline bends in bays and spurs, and being only bent it still opens to the shore.
    */
   public Place place(Raw raw, double x, double z) {
      return this.place(raw, x, z, 0.0);
   }

   /** The same for a place so many blocks out at sea from where the land once ended (off; 0: on that land): its cliff lies back past there. */
   public Place place(Raw raw, double x, double z, double off) {
      double[] here = this.read(raw, x, z);
      if (here == null) {
         return null;
      }
      double bent = ArchNoise.smoothstep(6.0, 26.0, here[1]);
      double[] at = bent <= 0.0 ? here : this.read(raw, x + bent * (BENT * ArchNoise.noise(this.seed + 27, x / 56.0, z / 56.0, 0.15) + 1.5 * ArchNoise.noise(this.seed + 28, x / 19.0, z / 19.0, 0.45)),
         z + bent * (BENT * ArchNoise.noise(this.seed + 27, x / 56.0, z / 56.0, 40.65) + 1.5 * ArchNoise.noise(this.seed + 28, x / 19.0, z / 19.0, 40.35)));
      if (at == null) {
         return null;
      }
      // its wandering less where the cut is only begun (at a patch's ends)
      double e = at[0] + this.wander(x, z) * ArchNoise.smoothstep(3.0, 18.0, at[1]);
      double fx = x, fz = z;
      if (e < 48.0 && e > -FACE - 8.0) {
         double[] a = this.read(raw, x + 6.0, z), b = this.read(raw, x - 6.0, z), c = this.read(raw, x, z + 6.0), d = this.read(raw, x, z - 6.0);
         if (a != null && b != null && c != null && d != null) {
            double gx = a[0] - b[0], gz = c[0] - d[0], len = Math.hypot(gx, gz);
            if (len > 1.0E-3) {
               // (out at sea the cut is the deeper the nearer the old shore)
               double to = off > 0.0 ? -e - 2.0 * off : e;
               fx -= to * gx / len;
               fz -= to * gz / len;
            }
         }
      }
      return new Place(e, at[2], this.under(fx, fz, at[2]) * ArchNoise.smoothstep(6.0, 18.0, at[1]), this.sheer(fx, fz), this.worn(fx, fz), fx, fz, Math.min(here[1], at[1]));
   }

   /** How far the outline is bent aside at most (blocks, before the noise's own share). */
   private static final double BENT = 9.0;

   /** The grid's own at a place: how far in front of the edge, the reach, the cliff's height; null where no cliff is near. */
   private double[] read(Raw raw, double x, double z) {
      double gx = x / STEP, gz = z / STEP;
      int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz), tx = Math.floorDiv(ix, SIDE), tz = Math.floorDiv(iz, SIDE);
      Cut cut = this.cut(raw);
      Object[] l = this.last.get();
      long key = key(tx, tz);
      Tile t;
      if (l[0] == cut && (long) l[1] == key) {
         t = (Tile) l[2];
      } else {
         t = this.tile(cut, raw, tx, tz);
         l[0] = cut;
         l[1] = key;
         l[2] = t;
      }
      if (t == NOTHING) {
         return null;
      }
      double fx = gx - ix, fz = gz - iz;
      int i = (iz - tz * SIDE) * (SIDE + 1) + ix - tx * SIDE;
      double reach = read(t.reach, i, fx, fz);
      if (reach <= 0.5) {
         return null;
      }
      return new double[] {read(t.edge, i, fx, fz), reach, read(t.high, i, fx, fz)};
   }

   private static double read(float[] v, int i, double fx, double fz) {
      return (v[i] * (1 - fx) + v[i + 1] * fx) * (1 - fz) + (v[i + SIDE + 1] * (1 - fx) + v[i + SIDE + 2] * fx) * fz;
   }

   // ----------------------------------------------------------------------------------------------------------------- the land

   /**
    * The floor before a cliff (blocks over the sea): from where its foot is worn back to, a beach running down into the water, or
    * water and fallen rock; then the platform a little under the water.
    */
   public double floor(Place p, double x, double z) {
      double beachy = this.beach(p, x, z), out = p.edge + p.under + 6.0 * ArchNoise.noise(this.seed + 18, x / 30.0, z / 30.0, 0.7) + 1.8 * ArchNoise.noise(this.seed + 19, x / 11.0, z / 11.0, 0.2);
      double wide = this.wide(x, z);
      // (broad under a slope: all that was worn off it lies there)
      wide += 8.0 * worn(p);
      // (the flatter the beach, the less its bumps: they would make its waterline jump to and fro)
      // (and a narrow strip lies low: as high as a broad one it would be a bank of sand against the wall)
      double sand = 3.4 * Math.min(1.0, wide / 13.0) * (1.0 - out / wide) + 0.5 * Math.min(1.0, 14.0 / wide) * ArchNoise.noise(this.seed + 15, x / 17.0, z / 17.0, 0.4);
      // steeper where the waves run up it: nowhere does it lie flat at the water's level, where every bump would be land or water
      // (but never by two blocks at once)
      sand += 0.5 * Math.tanh(sand / 0.35);
      // rock that has come down, lying in heaps along the foot
      double rock = -1.6 + 6.5 * Math.max(0.0, ArchNoise.noise(this.seed + 16, x / 12.0, z / 12.0, 0.3) - 0.12) - 0.22 * Math.max(0.0, out - 2.0);
      double at = rock + (sand - rock) * beachy, deep = -PLATFORM + 0.9 * ArchNoise.noise(this.seed + 4, x / 34.0, z / 34.0, 0.9);
      return Math.min(4.0, smoothMax(at, deep, 1.5));
   }

   /**
    * How far the cliff before a place is worn down to a slope, less and less far out: there the nearest cliff is another one from one
    * block to the next, and the floor would drop in a step along the line between them.
    */
   private static double worn(Place p) {
      return p.worn * ArchNoise.smoothstep(32.0, 12.0, p.edge);
   }

   /** How far a beach before a cliff runs out (blocks): along some stretches hardly any, along others broad and gentle. */
   double wide(double x, double z) {
      double stretch = Math.max(-1.0, Math.min(1.0, 1.9 * ArchNoise.noise(this.seed + 40, x / 130.0, z / 130.0, 0.6)));
      return this.beach * 14.0 * Math.pow(3.0, stretch) * (1.0 + 0.3 * ArchNoise.noise(this.seed + 14, x / 70.0, z / 70.0, 0.2));
   }

   /**
    * What the sea floor (h, blocks over the sea) is before a beach, so many blocks out from where the land once ended (off): the beach goes
    * on under the water at its own slope and on down from there, ever steeper but never a wall, until it meets the floor. (How far in front
    * of its cliff a place lies shrinks again past the old shore: read as it is, the beach rose toward the sea there and broke off in a wall:
    * world 59, 109343 -317.) -99 where no beach lies.
    */
   public double shallows(Raw raw, double off, double h, double x, double z) {
      double s = Math.max(0.0, off), down = this.slope * (0.06 * s + 0.0045 * s * s);
      if (h >= -0.5 - down) {
         return -99.0;
      }
      Place p = this.place(raw, x, z, Math.max(0.5, s));
      if (p == null) {
         return -99.0;
      }
      // (and running out where the stretch of cliffs ends: it stopped there along a line, eleven blocks sheer: world 70, 104523 -920)
      double much = this.beach(p, x, z) * ArchNoise.smoothstep(-FACE + 4.0, -FACE + 30.0, p.edge) * Ledges.shallow(h) * ArchNoise.smoothstep(0.5, 14.0, p.reach);
      double sand = Math.min(-0.5, this.floor(new Place(p.edge + 2.0 * s, p.high, p.under, p.sheer, p.worn, p.footX, p.footZ, p.reach), x, z)) - down;
      return much <= 0.0 || sand <= h ? -99.0 : h + (sand - h) * much;
   }

   /** Whether a beach lies at a place (its floor sand). */
   public boolean sandy(Place p, double x, double z) {
      return p.edge > -p.under - 4.0 && this.beach(p, x, z) > 0.45 + 0.1 * ArchNoise.noise(this.seed + 17, x / 6.0, z / 6.0, 0.1);
   }

   /** How much of a beach lies before a cliff at a place: under a face worn down to a slope always, of what came off it. */
   double beach(Place p, double x, double z) {
      return Math.max(this.beachy(x, z), worn(p));
   }

   private static double smoothMax(double a, double b, double r) {
      double t = Math.max(0.0, Math.min(1.0, 0.5 + 0.5 * (a - b) / r));
      return b + (a - b) * t + r * t * (1.0 - t);
   }

   /**
    * The land's height at a place after the sea has cut the coast back (blocks over the sea), given its height h there and the raw
    * land; the same where no cliff is cut. Never raised.
    */
   public float apply(float h, Raw raw, double x, double z) {
      if (h <= -PLATFORM - 1.5F) {
         return h;
      }
      Place p = this.place(raw, x, z);
      if (p == null || p.edge <= -FACE) {
         return h;
      }
      double floor = this.floor(p, x, z);
      if (p.edge >= 0.0) {
         return (float) Math.min(h, floor);
      }
      double in = -p.edge, sheer = p.sheer;
      // the face in uneven ledges; where it hangs over a wall
      double steep = Math.max(1.0, h / 30.0) + 0.9 * sheer + 9.0 * sheer * sheer * sheer + 40.0 * ArchNoise.smoothstep(1.5, 7.0, p.under);
      // (sheer as high as the sea has cut it; what still stands higher farther in leans back)
      double wall = Math.max(LEAST * Math.min(1.0, this.height), 1.1 * p.high), q = Math.min(in * steep, wall) + Math.max(0.0, in - wall / steep) * (1.0 + h / 80.0);
      double band = 7.0 + 2.5 * ArchNoise.noise(this.seed + 10, x / 70.0, z / 70.0, 0.5), f = q / band + 0.6 * ArchNoise.noise(this.seed + 11, x / 60.0, z / 60.0, 0.8);
      q += this.ledges * ArchNoise.smoothstep(30.0, 10.0, in) * band * (Math.floor(f) + ArchNoise.smoothstep(0.25, 1.0, f - Math.floor(f)) - f);
      double face = Math.min(h, floor + Math.max(0.0, q));
      // farther in it runs up into the land there, however high that stands
      return (float) (face + (h - face) * ArchNoise.smoothstep(0.35 * FACE, FACE, in));
   }

   /** Whether a block y over the sea is worn out from under an overhanging cliff whose brow stands so high, its foot worn back so far. */
   public boolean hollow(double under, double in, double x, double y, double z, double brow) {
      double t = (brow - y) / Math.max(6.0, brow - 2.0);
      if (under < 0.8 || t <= 0.0) {
         return false;
      }
      // worn back ever more toward its foot, uneven where harder beds stand out
      double back = under * (0.7 * t + 0.3 * t * t) + t * Math.min(1.0, under / 6.0) * (1.1 * ArchNoise.noise(this.seed + 30, x / 13.0, y / 7.0, z / 13.0) + 0.5 * ArchNoise.noise(this.seed + 31, x / 4.0, y / 4.0, z / 4.0));
      return in < back;
   }
}
