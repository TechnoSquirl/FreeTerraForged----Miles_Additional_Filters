package addterrain.arches;

/**
 * One headland of a cliffed coast, grown out of the land there. The coastline is pushed out to sea in a bulge (farthest along its
 * middle, flaring back into the coast on both sides), and what stands on it is the coast's own land: its raw height a little way in
 * from the shore, stretched outward, so its top runs on from the plateau behind with the same rises and hollows and there is no seam.
 * Its sides are cliffs in level ledges. FreeTerraForged's erosion, surface and beds and our filters then work on it as on any land.
 *
 * <p>What the sea did to it comes in the order it does: a cave, an opening right through its neck (one or two), a fallen arch (the gap
 * awash, its rock lying in it), stacks: pieces of the same land left standing off its tip and off the cliffs beside it.
 *
 * <p>Its frame: u out to sea from the raw shore (0), v along the coast. Heights are blocks over the sea.
 */
public final class Headland {
   /** What the sea has made of it: a bare point, a cave, an arch, a fallen arch, stacks, a stump. */
   public enum Kind {
      POINT, CAVE, ARCH, BROKEN, STACK, STUMP
   }

   /** FreeTerraForged's land before our big pass, blocks over the sea. */
   public interface Raw {
      float at(double x, double z);
   }

   /**
    * An opening across the headland at u along it: straight sides from the sill to the spring, then a rounded roof to the apex; lean:
    * how far along u it moves for each block along v. side 0: through; -1 or 1: a cave worn in from that side as far as depth (a share
    * of the half width there).
    */
   public record Opening(double u, double halfWidth, int sillY, int springY, int apexY, double lean, int side, double depth) {
   }

   /** A piece of the land left standing in the sea: its middle, half widths, turn, and its top as a share of the land's height. */
   public record Stack(double u, double v, double a, double b, double turn, double top, long seed) {
   }

   /** How far in from the cliff its root lies, whose climate and rock it has; and where the land it carries out to sea is read (u). */
   static final double INSIDE = 30.0, FROM = -3.0;
   /** Over how far behind the cliff's edge it goes over into the land, and how far to its sides it gives back land the sea cut (blocks). */
   static final double EDGE = 10.0, SIDES = 44.0;
   /** How far past its outline its foot reaches under the sea. */
   static final double FOOT = 14.0;
   /**
    * How much farther its foot runs on down as a slope where the sea is deep: off an isle that may stand in the deepest (world 69, 89774 -25
    * -1779: it was cut off 17 blocks deep, a wall of sixty blocks under it), and along the coast (world 70, 101002 -2260).
    */
   private static final int DOWN_ISLE = 62, DOWN_COAST = 72;
   final int down;

   /** How far past its tip it is made. */
   private static final double PAST = FOOT + 3.0;
   /** The shape of an opening: one side worn back less, its top leaning, its round pointed to squarish. */
   static final double OUTLINE = 0.16, ROOF_WEAR = 0.8, FLOOR_BUMPS = 0.8, RUBBLE = 4.0, FLARE = 0.12, FOOTED = 0.16;
   static final int PASSAGE = 2, FLOOR_DEEPEST = 4;
   /** How many blocks of rock stay over an opening at least, and how high over the sea its roof must stand to be one. */
   public static final int ROOF = 5, MIN_RISE = 6;

   public final Kind kind;
   /** Where to look at it from the sea (its opening, stack or tip), and how high it stands there. */
   public final int x, z, height;
   /** The top block of the sea. */
   public final int seaY;
   /** Land of the coast behind it, whose climate, terrain and beds it has, and that land's height. */
   public final int rootX, rootZ;
   public final float rootHeight;
   final double ox, oz, cos, sin, length, left, right, bend, fall, steep;
   final long seed;
   public final Opening[] openings;
   final Stack[] stacks;
   /** Where a fallen arch's gap lies along it (u from, to), or null. */
   final double[] gap;
   public final int minX, maxX, minZ, maxZ;
   final double spotU, spotV;
   private final Raw raw;
   /** The land behind the shore, read once every CELL blocks (u inland from the shore, v along it) as it is asked for. */
   private static final int CELL = 4;
   private final double gridU, gridV;
   private final int gridN;
   private final float[] grid;
   /** The raw land's height at its root. */
   public final double rootRaw;
   private final double lopsided, tilt, power, slant;
   /** Whether it is a lopsided arch. */
   public final boolean leaning;
   /** A dip along its top (its share of the height, where along it, how long), and how much its top leans to one side. */
   private final double dip, dipAt, dipWide, leans;
   /** How sharply the bulge ends at its two sides (higher: straighter sides, a blunter tip). */
   private final double sharpLeft, sharpRight;
   /** How its two sides spread into the coast. */
   private final Root rootLeft, rootRight;

   /**
    * How a side of it spreads into the coast: wide blocks more where it leaves it, less and less to none so many blocks out (over); power:
    * how hollow that runs. Some spread close to the coast only, some narrow all the way out.
    */
   public record Root(double wide, double over, double power) {
      static final Root NONE = new Root(0.0, 1.0, 1.0);

      double at(double u) {
         return u >= this.over ? 0.0 : this.wide * Math.pow(1.0 - Math.max(0.0, u) / this.over, this.power);
      }
   }

   /** The root of one side (-1, 1) of a headland of the coast so seeded, off land so high. two: it holds two openings (the inner one on the beach, close to the cliff). */
   static Root root(long seed, int side, double high, boolean two) {
      int n = side < 0 ? 200 : 210;
      double sort = ArchNoise.unit(seed, n, 0), a = ArchNoise.unit(seed, n + 1, 0), b = ArchNoise.unit(seed, n + 2, 0), size = Math.max(0.75, Math.min(1.25, high / 26.0));
      double power = 1.3 + 1.1 * ArchNoise.unit(seed, n + 3, 0);
      if (two) {
         return new Root(10.0 + 24.0 * a, 12.0 + 10.0 * b, power);
      }
      return sort < 0.34 ? new Root(size * (6.0 + 8.0 * a), 9.0 + 8.0 * b, power) : sort < 0.64 ? new Root(size * (15.0 + 17.0 * a), size * (20.0 + 14.0 * b), power)
         : new Root(size * (38.0 + 26.0 * a), size * (36.0 + 24.0 * b), power);
   }
   /** How far out (u) a beach lies along its sides: past the inner of two openings, where that one stands on the beach; 0: none. */
   final double strand;
   private volatile Object root;
   private final addterrain.stack.Isle isle;

   /**
    * How far its openings move out along it for each block up, as their beds dip: most stand upright, some lean, a few are a slanting fin
    * with its foot in the sea.
    */
   public static double slant(long seed, boolean isle) {
      double a = ArchNoise.unit(seed, 47, 0), b = ArchNoise.unit(seed, 48, 0);
      return a < 0.44 ? 0.0 : a < 0.66 || !isle ? (b - 0.5) * 0.4 : 0.45 + 0.4 * b;
   }

   /** Whether one so seeded on an isle, if it is an arch, is a lopsided one: one skewed hole, narrowing upward. None are along the coasts of the land. */
   public static boolean leans(long seed, boolean isle) {
      return slant(seed, isle) >= 0.45;
   }

   /** The isle it belongs to, or null along the coast of the land. */
   @org.jetbrains.annotations.Nullable
   public addterrain.stack.Isle isle() {
      return this.isle;
   }

   /** How far along it its openings move for each block up. */
   double slant() {
      return this.slant;
   }

   public Object rootCell() {
      return this.root;
   }

   public void rootCell(Object root) {
      this.root = root;
   }

   Headland(Kind kind, int seaY, Raw raw, double ox, double oz, double angle, float rootHeight, double length, double left, double right, double bend,
            double fall, double steep, long seed, Opening[] openings, Stack[] stacks, double[] gap, double spotU, double spotV) {
      this(kind, seaY, raw, ox, oz, angle, rootHeight, length, left, right, bend, fall, steep, seed, openings, stacks, gap, spotU, spotV, null);
   }

   /** One off an isle: its land is as high as raw says, and behind its root it leaves the isle as it is. */
   public Headland(Kind kind, int seaY, Raw raw, double ox, double oz, double angle, float rootHeight, double length, double left, double right, double bend,
            double fall, double steep, long seed, Opening[] openings, Stack[] stacks, double[] gap, double spotU, double spotV, addterrain.stack.Isle isle) {
      this.isle = isle;
      this.down = isle != null ? DOWN_ISLE : DOWN_COAST;
      this.kind = kind;
      this.seaY = seaY;
      this.raw = raw;
      this.ox = ox;
      this.oz = oz;
      this.cos = Math.cos(angle);
      this.sin = Math.sin(angle);
      this.rootHeight = rootHeight;
      this.length = length;
      this.left = left;
      this.right = right;
      this.bend = bend;
      this.fall = fall;
      this.seed = seed;
      this.openings = openings;
      this.stacks = stacks;
      this.gap = gap;
      this.spotU = spotU;
      this.spotV = spotV;
      java.util.Random own = new java.util.Random(seed * 0x9E3779B97F4A7C15L + 77L);
      this.steep = steep;
      // (a neck that holds an opening runs out straighter; a bare one flares broadly out of the coast)
      this.sharpLeft = this.necked() ? 2.9 + 2.3 * ArchNoise.unit(seed, 41, 0) : 1.8 + 1.7 * ArchNoise.unit(seed, 41, 0);
      this.sharpRight = isle != null ? this.sharpLeft : this.necked() ? 2.9 + 2.3 * ArchNoise.unit(seed, 49, 0) : 1.8 + 1.7 * ArchNoise.unit(seed, 49, 0);
      boolean two = openings.length == 2;
      this.rootLeft = isle != null ? Root.NONE : root(seed, -1, rootHeight, two);
      this.rootRight = isle != null ? Root.NONE : root(seed, 1, rootHeight, two);
      this.lopsided = (own.nextBoolean() ? 1 : -1) * (0.12 + 0.25 * own.nextDouble());
      this.tilt = 0.1 + 0.3 * own.nextDouble();
      this.leaning = kind == Kind.ARCH && openings.length == 1 && leans(seed, isle != null);
      double round = own.nextDouble();
      this.power = this.leaning ? 1.15 + 0.35 * round : 1.7 + 0.9 * round;
      this.slant = slant(seed, isle != null);
      double beach = 0.0;
      for (Opening o : openings) {
         if (kind == Kind.ARCH && o.sillY >= seaY) {
            beach = o.u + o.halfWidth + 3.0;
         }
      }
      this.strand = beach;
      this.dip = this.necked() || ArchNoise.unit(seed, 42, 0) > 0.45 ? 0.0 : (0.18 + 0.27 * ArchNoise.unit(seed, 43, 0)) * (1.0 - 1.4 * Math.abs(ArchNoise.unit(seed, 46, 0) - 0.5));
      // (not both a deep dip and a top leaning far over)
      this.dipAt = 0.35 + 0.25 * ArchNoise.unit(seed, 44, 0);
      // (its sides no steeper than a slope one walks down)
      this.dipWide = Math.max(0.12 + 0.1 * ArchNoise.unit(seed, 45, 0), 0.8 * this.dip * rootHeight / length);
      this.leans = (ArchNoise.unit(seed, 46, 0) - 0.5) * (this.necked() ? 0.3 : 0.7);
      int[] r = this.place(-INSIDE, 0.0), s = this.place(spotU, spotV);
      this.rootX = r[0];
      this.rootZ = r[1];
      this.x = s[0];
      this.z = s[1];
      double ends = Math.min(length, 3.0);
      double u1 = length + PAST + 1.0, v0 = Math.min(-this.width(ends, -1) - 0.5 * left - 16.0 - Math.abs(bend) * length, -this.halfWidth(6.0, -1) - SIDES - 12.0);
      double v1 = Math.max(this.width(ends, 1) + 0.5 * right + 16.0 + Math.abs(bend) * length, this.halfWidth(6.0, 1) + SIDES + 12.0);
      for (Stack k : stacks) {
         double m = Math.max(k.a, k.b) + FOOT + 1.0;
         u1 = Math.max(u1, k.u + m);
         v0 = Math.min(v0, k.v - m);
         v1 = Math.max(v1, k.v + m);
      }
      this.gridU = -this.back() - 2 * CELL;
      this.gridV = v0 - 2 * CELL;
      this.gridN = (int) Math.ceil((v1 - v0) / CELL) + 5;
      this.grid = new float[this.gridN * ((int) Math.ceil(-this.gridU / CELL) + 3)];
      java.util.Arrays.fill(this.grid, Float.NaN);
      this.rootRaw = this.land(-INSIDE, 0.0);
      int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
      for (double u : new double[] {-this.back(), u1}) {
         for (double v : new double[] {v0, v1}) {
            int[] p = this.place(u, v);
            x0 = Math.min(x0, p[0]);
            x1 = Math.max(x1, p[0]);
            z0 = Math.min(z0, p[1]);
            z1 = Math.max(z1, p[1]);
         }
      }
      this.minX = x0;
      this.maxX = x1;
      this.minZ = z0;
      this.maxZ = z1;
      this.height = (int) Math.max(1, Math.round(this.height(this.x, this.z)));
   }

   private boolean necked() {
      return this.kind == Kind.ARCH || this.kind == Kind.BROKEN || this.kind == Kind.CAVE;
   }

   /** How far inland of the shore it still shapes the land. */
   double back() {
      return 2.0 * INSIDE + this.length;
   }

   // ------------------------------------------------------------------------------------------------------------------ its frame

   double u(double x, double z) {
      return (x - this.ox) * this.cos + (z - this.oz) * this.sin;
   }

   double v(double x, double z) {
      return -(x - this.ox) * this.sin + (z - this.oz) * this.cos;
   }

   /** The block at (u, v). */
   public int[] place(double u, double v) {
      return new int[] {(int) Math.round(this.ox + u * this.cos - v * this.sin), (int) Math.round(this.oz + u * this.sin + v * this.cos)};
   }

   /** Its middle line at u: it bends a little toward its tip. */
   double spine(double u) {
      return u <= 0.0 ? 0.0 : this.bend * u * u / this.length;
   }

   /** The block at (u, v), v from its middle line. */
   public int[] at(double u, double v) {
      return this.place(u, v + this.spine(u));
   }

   /** A place on the water off one side (1 or -1) of its opening or stack. */
   public int[] lookFrom(int side, double dist) {
      return this.place(this.spotU, this.spotV + side * (this.halfWidth(this.spotU, side) + dist));
   }

   public boolean touches(int x0, int z0, int x1, int z1) {
      int d = this.down;
      return this.maxX + d >= x0 && this.minX - d <= x1 && this.maxZ + d >= z0 && this.minZ - d <= z1;
   }

   /** How far behind the shore a place lies (0 out past it). */
   public float inland(double x, double z) {
      return (float) Math.max(0.0, -this.u(x, z));
   }

   public boolean behindRoot(double x, double z) {
      return this.u(x, z) < 0.0;
   }

   /** How much of the land at a place carries it (0 to 1): round its root, a little way in. There nothing is worn out of the coast, or it would stand alone. */
   double held(double x, double z) {
      double u = this.u(x, z), v = Math.abs(this.v(x, z));
      if (u <= -this.back() || u >= this.length) {
         return 0.0;
      }
      double w = this.halfWidth(6.0, this.v(x, z) < 0.0 ? -1 : 1);
      return ArchNoise.smoothstep(w + 24.0, w + 7.0, v) * ArchNoise.smoothstep(-this.back(), -0.6 * this.back(), u);
   }

   /** How far the shore is pushed out at v from its middle line. */
   double out(double v) {
      float[] t = v < 0.0 ? this.outLeft : this.outRight;
      if (t == null) {
         t = this.outline(v < 0.0 ? -1 : 1);
         if (v < 0.0) {
            this.outLeft = t;
         } else {
            this.outRight = t;
         }
      }
      double a = Math.abs(v);
      int i = (int) a;
      if (i >= t.length - 1) {
         double share = (t.length - 1) / a;
         return t[t.length - 1] * share * share;
      }
      return t[i] + (t[i + 1] - t[i]) * (a - i);
   }

   /** For every block aside of the middle line how far out the shore is pushed there on a side: width() the other way round. */
   private volatile float[] outLeft, outRight;

   private float[] outline(int side) {
      double w = side < 0 ? this.left : this.right, sharp = side < 0 ? this.sharpLeft : this.sharpRight;
      Root root = side < 0 ? this.rootLeft : this.rootRight;
      int n = 480;
      double most = Math.pow(2.0 * this.length, 1.0 / sharp), v = 0.0, u = this.length;
      float[] out = new float[(int) Math.ceil(w * most + root.at(0.5)) + 1];
      int at = 1;
      out[0] = (float) this.length;
      for (int k = 1; k <= n && at < out.length; k++) {
         double b = most * k / n, uk = this.length / (1.0 + Math.pow(b, sharp)), vk = w * b + root.at(uk);
         for (; at < out.length && at <= vk; at++) {
            out[at] = (float) (u + (uk - u) * (at - v) / Math.max(1.0E-6, vk - v));
         }
         v = vk;
         u = uk;
      }
      for (; at < out.length; at++) {
         out[at] = (float) u;
      }
      return out;
   }

   private double width(double u, int side) {
      return (side < 0 ? this.left : this.right) * Math.pow(Math.max(0.0, this.length / u - 1.0), 1.0 / (side < 0 ? this.sharpLeft : this.sharpRight)) + (side < 0 ? this.rootLeft : this.rootRight).at(u);
   }

   /** Its half width at the water at u, on one side. */
   double halfWidth(double u, int side) {
      return u >= this.length ? 3.0 : this.width(Math.max(4.0, u), side);
   }

   double thick(double u) {
      return this.halfWidth(u, -1) + this.halfWidth(u, 1);
   }

   // ------------------------------------------------------------------------------------------------------------------ the land

   /** How much of a place is the headland's: whole on it, running out where it flares into the coast. */
   private double much(double out, double u) {
      // (behind the cliff's edge over a longer way: a slumped face there runs up to it as a slope)
      // (and on a long one no farther out than its sides spread, or the fading took that away: world 66, 93505 -1068)
      double far = ArchNoise.smoothstep(0.0, -10.0, u), side = this.isle != null ? 0.45 * this.length : Math.min(0.45 * this.length, 15.0);
      double most = Math.max(13.0, side + (0.95 * this.length - side) * far);
      return ArchNoise.smoothstep(3.0, most, out);
   }

   /** A place's way along the coast from the middle line, as the outline has it: wandering, and fanning out inland. */
   private double along(double u, double v0, double x, double z) {
      double w = this.wander(x, z);
      Root root = v0 < 0.0 ? this.rootLeft : this.rootRight;
      // (more where a side spreads out into the coast, or it ran there as if drawn)
      w *= 1.0 + 0.7 * ArchNoise.smoothstep(0.0, 24.0, root.wide) * ArchNoise.smoothstep(root.over, 0.4 * root.over, u) * ArchNoise.smoothstep(0.0, 8.0, Math.abs(v0));
      double v = v0 - this.spine(u) + w;
      return u < 0.0 ? v / (1.0 - u / 40.0) : v;
   }

   /** The shore's wandering: bays and spurs along its sides, no side smooth. */
   private double wander(double x, double z) {
      return (this.necked() ? 5.0 : 7.5) * ArchNoise.noise(this.seed + 1, x / 32.0, z / 32.0, 0.2) + 1.8 * ArchNoise.noise(this.seed + 2, x / 11.0, z / 11.0, 0.6);
   }

   /** How far the land at a place is the headland's own (0 to 1): the filters may wear it only a little there. */
   public double hold(double x, double z) {
      double u = this.u(x, z), v0 = this.v(x, z);
      for (Stack k : this.stacks) {
         if (Math.hypot(u - k.u, v0 - k.v) < Math.max(k.a, k.b) + 2.0) {
            return 1.0;
         }
      }
      if (u <= -this.back() || u >= this.length + 12.0) {
         return 0.0;
      }
      double out = this.out(this.along(u, v0, x, z));
      return out < u ? 0.0 : this.much(out, u) * (u >= 0.0 ? 1.0 : ArchNoise.smoothstep(-(45.0 + 0.3 * this.length), -4.0, u));
   }

   /** The raw land at (u, v) behind the shore. */
   double land(double u, double v) {
      double fu = Math.max(0.0, Math.min(this.grid.length / this.gridN - 1.001, (u - this.gridU) / CELL));
      double fv = Math.max(0.0, Math.min(this.gridN - 1.001, (v - this.gridV) / CELL));
      int i = (int) fu, j = (int) fv;
      fu -= i;
      fv -= j;
      return (this.cell(i, j) * (1.0 - fv) + this.cell(i, j + 1) * fv) * (1.0 - fu) + (this.cell(i + 1, j) * (1.0 - fv) + this.cell(i + 1, j + 1) * fv) * fu;
   }

   private float cell(int i, int j) {
      float h = this.grid[i * this.gridN + j];
      if (Float.isNaN(h)) {
         double u = this.gridU + i * CELL, v = this.gridV + j * CELL;
         // the same whichever thread reads it first
         h = this.raw.at(this.ox + u * this.cos - v * this.sin, this.oz + u * this.sin + v * this.cos);
         this.grid[i * this.gridN + j] = h;
      }
      return h;
   }

   /**
    * Its top at a place: behind the cliff the land as it was; from there out the height the land has at the cliff's edge carried on,
    * falling slowly, more to one side, and on some a dip where a part of its middle has gone. Never over the land it leaves.
    */
   private double top(double u, double v) {
      if (u <= FROM) {
         return this.land(u, v);
      }
      double t = Math.min(1.2, (u - FROM) / (this.length - FROM)), base = Math.min(this.land(FROM, v), 1.25 * this.rootHeight);
      double share = 1.0 - this.fall * (0.35 * t + 0.65 * t * t);
      double d = (t - this.dipAt) / this.dipWide;
      share *= 1.0 - this.dip * Math.exp(-d * d);
      double side = Math.max(-1.0, Math.min(1.0, (v - this.spine(u)) / Math.max(6.0, 0.5 * (this.left + this.right))));
      share *= 1.0 - Math.abs(this.leans) * ArchNoise.smoothstep(0.0, 0.35, t) * (0.5 + 0.5 * side * Math.signum(this.leans));
      double worn = 1.6 * (1.0 + ArchNoise.noise(this.seed + 5, u / 19.0, v / 19.0, 0.5)) + 0.12 * this.rootHeight * Math.max(0.0, ArchNoise.noise(this.seed + 6, u / 27.0, v / 33.0, 0.2));
      return base * share - worn * ArchNoise.smoothstep(0.0, 12.0, u - FROM);
   }

   /**
    * How far rain and falling rock have cut the face back at the place of the outline straight out from here (blocks): the same all
    * the way down the face, so gullies run down it; a few great ones that notch its brow, many small ones between.
    */
   static double GULLIES = 1.0;

   private double gully(double pu, double pv, double t) {
      double great = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(this.seed + 7, pu / 32.0, pv / 32.0, 0.4)) / 0.3);
      double small = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(this.seed + 8, pu / 15.0, pv / 15.0, 0.7)) / 0.4);
      // (never so deep that those of both sides meet and notch its top)
      double half = Math.min(this.left, this.right), most = Math.min(Math.min(0.22 * half, 6.5), 0.2 * t);
      return GULLIES * (most * great * great * (3.0 - 2.0 * great) + Math.min(Math.min(2.4, 0.08 * half), 0.06 * t) * small);
   }

   /** Whether a place lies in or right before one of its openings. */
   boolean mouthAt(double x, double z) {
      double u = this.u(x, z), v = this.v(x, z) - this.spine(u);
      for (Opening o : this.openings) {
         if (Math.abs(u - o.u) < 1.3 * o.halfWidth + 3.0 && Math.abs(v) < this.halfWidth(Math.max(1.0, u), v < 0.0 ? -1 : 1) + 7.0) {
            return true;
         }
      }
      return false;
   }

   /** How much a place along it lies before an opening (0 to 1): no fallen rock blocks its mouths. */
   private double mouth(double u) {
      double most = 0.0;
      for (Opening o : this.openings) {
         most = Math.max(most, ArchNoise.smoothstep(o.halfWidth + 9.0, o.halfWidth + 1.0, Math.abs(u - o.u)));
      }
      return most;
   }

   /** The rock that has come down a face, lying along its foot in heaps, awash or just out of the water. */
   private double apron(double s, double x, double z) {
      if (s < -FOOT || s > 4.0) {
         return Double.NEGATIVE_INFINITY;
      }
      double heap = Math.max(0.0, ArchNoise.noise(this.seed + 12, x / 14.0, z / 14.0, 0.3) + 0.1);
      return -2.2 + 4.8 * heap - 0.7 * Math.abs(s + 0.5) - (this.isle != null ? 0.12 : 0.3) * Math.pow(Math.max(0.0, -5.0 - s), 2.0) + 0.7 * ArchNoise.noise(this.seed + 13, x / 3.5, z / 3.5, 0.5);
   }

   /** How deep its foot lies e blocks out from its rock where it runs out shortest (blocks over the sea). */
   private static double sunk(double e) {
      return e < 5.0 ? -0.8 - 0.5 * e : -3.3 - 1.15 * (e - 5.0);
   }

   /**
    * Its foot under the sea e blocks out from its rock (that standing at mx, mz), over a floor at to: never a ring of one breadth (the user,
    * world 70, 101015 -1579). What falls off it lies short and steep on the side the sea comes from and runs far out smooth behind it, more
    * off one than off another, with channels worn down it and banks. Far out only over a shallow floor: into the deep it goes down steeper.
    */
   private double foot(double e, double to, double x, double z, double mx, double mz, long own) {
      if (e <= 0.0 || to < -200.0) {
         return sunk(Math.max(0.0, e));
      }
      double dx = x - mx, dz = z - mz, far = Math.max(1.0, Math.hypot(dx, dz)), way = 6.2832 * ArchNoise.unit(own, 71, 0), lee = (dx * Math.cos(way) + dz * Math.sin(way)) / far;
      double runs = 1.5 * ArchNoise.unit(own, 72, 0) - 0.55 + 0.55 * lee + 0.9 * ArchNoise.noise(this.seed + 41, x / 62.0, z / 62.0, 0.4) + 0.35 * ArchNoise.noise(this.seed + 42, x / 23.0, z / 23.0, 0.8);
      // (shorter only little by little the deeper the floor: where that falls away steeply the foot broke off; and down to it before it ends)
      double deep = ArchNoise.smoothstep(-4.0, -20.0, to), ends = 1.0 - deep * (1.0 - ArchNoise.smoothstep(74.0, 12.0, e));
      double longer = 1.0 + 4.6 * ArchNoise.smoothstep(-0.25, 1.1, runs) * ArchNoise.smoothstep(-85.0, -5.0, to) * ends;
      double much = ArchNoise.smoothstep(2.0, 16.0, e) * ArchNoise.smoothstep(86.0, 60.0, e), channel = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(this.seed + 43, x / 33.0, z / 33.0, 0.7)) / 0.24);
      double worn = much * (2.2 * ArchNoise.noise(this.seed + 44, x / 30.0, z / 30.0, 0.2) + 1.1 * ArchNoise.noise(this.seed + 45, x / 10.0, z / 10.0, 0.6) - 2.0 * channel * channel * (3.0 - 2.0 * channel));
      return Math.min(-0.8, sunk(e / longer) + worn);
   }

   /** The face at s blocks in from the outline under a top t: steep, in level ledges, its brow rounded; past the outline a shelf. */
   private double face(double s, double t, double steep, double brow, double x, double z) {
      if (s <= 0.0) {
         return sunk(-s);
      }
      // beds of uneven thickness, hard ones standing out as ledges here and hardly showing there
      double q = s * steep, band = 7.0 + 2.0 * ArchNoise.noise(this.seed + 4, x / 90.0, z / 90.0, 0.5);
      double f = q / band + 0.7 * ArchNoise.noise(this.seed + 9, q / 13.0, 0.5, 0.5), w = Math.floor(f);
      double ledged = 0.34 + 0.3 * ArchNoise.noise(this.seed + 10, x / 21.0, z / 21.0, 0.1);
      q += ledged * band * (w + ArchNoise.smoothstep(0.3, 1.0, f - w) - f);
      return smoothMin(Math.max(0.3, q), t, Math.min(brow, 0.3 * t + 1.0));
   }

   /** The land it makes at a place (blocks over the sea), Double.NEGATIVE_INFINITY where it makes none. */
   public double height(double x, double z) {
      return this.height(x, z, Double.NEGATIVE_INFINITY);
   }

   /** For the tests: its height over a floor, and a place in its own frame. */
   public double raised(double x, double z, double floor) {
      return Math.max(floor, this.height(x, z, floor));
   }

   public String where(double x, double z) {
      double u = this.u(x, z), v = this.v(x, z);
      return String.format("u %.1f v %.1f of %.0f long, out %.1f, halves %.1f %.1f", u, v, this.length, this.out(this.along(u, v, x, z)), this.halfWidth(Math.max(4.0, u), -1), this.halfWidth(Math.max(4.0, u), 1));
   }

   /** The same, its sides running out into the land there (to) where that is known. */
   double height(double x, double z, double to) {
      if (this.minX < this.maxX && (x < this.minX - this.down || x > this.maxX + this.down || z < this.minZ - this.down || z > this.maxZ + this.down)) {
         return Double.NEGATIVE_INFINITY;
      }
      double u = this.u(x, z), v0 = this.v(x, z);
      double best = Double.NEGATIVE_INFINITY;
      double foot = FOOT + this.down;
      boolean sea = to > -200.0;
      if (u > -this.back() && u < this.length + PAST + this.down) {
         double v = this.along(u, v0, x, z), out = this.out(v), in = out - u;
         double e = 1.5, slope = (this.out(v + e) - this.out(v - e)) / (2 * e), s = in / Math.sqrt(1.0 + slope * slope);
         double h = Double.NEGATIVE_INFINITY;
         if (this.isle != null) {
            // no coast beside it: its foot runs out all round it, by how far a place lies from its rock
            double aside = Math.abs(v) - (u >= this.length ? 0.0 : this.halfWidth(Math.max(4.0, u), v < 0.0 ? -1 : 1));
            double off = Math.hypot(Math.max(0.0, aside), Math.max(0.0, Math.max(-u, u - this.length)));
            // (its tip is blunt: the nearest of its rock may lie behind)
            for (double d = 1.0; d < 8.0 && u > this.length - d; d += 2.0) {
               off = Math.min(off, Math.hypot(Math.max(0.0, Math.abs(v) - this.halfWidth(Math.max(4.0, this.length - d), v < 0.0 ? -1 : 1)), u - this.length + d));
            }
            s = aside > 0.0 || u > this.length ? -off : s;
         } else if (u > 0.0) {
            // how far past its flank a place lies, straight out from it; where the outline runs along the coast that is along the coast, so that
            // its foot runs out and is not cut off (world 62, 97301 -1726), nor a row of stones lies all along the old edge (world 66, 92477 -1306)
            double aside = Math.abs(v) - this.halfWidth(Math.max(4.0, u), v < 0.0 ? -1 : 1);
            if (aside > 0.0) {
               double away = Math.max(0.0, -in), straight = away * aside / Math.max(1.0E-6, Math.hypot(away, aside));
               s = -straight - (aside - straight) * ArchNoise.smoothstep(14.0, 3.0, out);
            }
            if (u > this.length - 6.0) {
               // (round its blunt tip, not square)
               double off = Double.MAX_VALUE;
               for (double d = 1.0; d < 8.0; d += 2.0) {
                  off = Math.min(off, Math.hypot(Math.max(0.0, Math.abs(v) - this.halfWidth(Math.max(4.0, this.length - d), v < 0.0 ? -1 : 1)), Math.max(0.0, u - this.length + d)));
               }
               s = off > 0.0 && s < 0.0 ? s + (-off - s) * ArchNoise.smoothstep(this.length - 6.0, this.length + 6.0, u) : s;
            }
         }
         // (past its tip it lies at least so far out)
         s = Math.min(s, Math.max(-foot, this.length + 2.5 - u));
         if (s > -foot && (out > 3.0 || u > 0.0 || this.isle != null) && u > -EDGE) {
            double t = this.top(u, v0), much = this.much(out, u);
            // the place of the outline straight out from here: its gullies, and how steep the face is there (sheer here, slumped there)
            double l = Math.sqrt(1.0 + slope * slope), far = Math.max(0.0, Math.min(s, 30.0)), pu = u + far / l, pv = v0 - far * slope / l;
            double worn = s - this.gully(pu, pv, Math.max(1.0, t)) * ArchNoise.smoothstep(-14.0, 0.0, s), slump = 1.05 + 0.45 * ArchNoise.noise(this.seed + 3, pu / 36.0, pv / 36.0, 0.7);
            h = worn <= 0.0 && sea ? this.foot(-worn, to, x, z, this.x, this.z, this.seed) : this.face(worn, Math.max(1.0, t), Math.max(1.1, this.steep * slump), 6.0 + 5.0 * slump, x, z);
            if (u > 0.0 || this.isle != null) {
               h = Math.max(h, this.apron(worn, x, z) - 5.0 * this.mouth(u));
            }
            // where it flares into the coast it fades out into the land there
            double low = this.isle != null ? Math.min(h, -1.0) : Double.NEGATIVE_INFINITY;
            // (its foot too, or a row of posts stood along there: world 69, 95177 60 211)
            // (under the water it lies all round it, once clear of the coast)
            double lies = h > 0.0 ? much : Math.max(much, ArchNoise.smoothstep(0.0, 16.0, u));
            h = sea && h > to && (h > 0.0 || this.isle == null) ? to + (h - to) * lies : h <= 0.0 ? h : h * much;
            // (never lower than its own foot, or a wall stood where that begins)
            h = Math.max(h, low);
            if (this.gap != null && u > this.gap[0] - 12.0 && u < this.gap[1] + 12.0) {
               h = Math.min(h, this.rubble(u, x, z));
            }
         }
         if (u < 0.0 && this.isle != null) {
            h = to + (Math.max(h, to) - to) * ArchNoise.smoothstep(-EDGE, 0.0, u);
         } else if (u < 0.0 && to > -30.0) {
            // behind the cliff's edge it only gives back what the sea cut there, running out to its sides and inland as a slope
            double gone = Math.max(0.0, this.land(u, v0) - to), past = Math.abs(v0 + this.wander(x, z)) - this.halfWidth(6.0, v0 < 0.0 ? -1 : 1);
            double back = to + gone * ArchNoise.smoothstep(Math.min(SIDES, Math.max(14.0, 2.0 * gone)), 0.0, past) * ArchNoise.smoothstep(-this.back(), 32.0 - this.back(), u);
            h = back + (Math.max(h, to) - back) * ArchNoise.smoothstep(-EDGE, 0.0, u);
         }
         best = h;
      }
      best = Math.max(best, this.beachAt(x, z));
      for (Stack k : this.stacks) {
         double du = u - k.u, dv = v0 - k.v, c = Math.cos(k.turn), n = Math.sin(k.turn), p = du * c + dv * n, q = -du * n + dv * c;
         double r = Math.hypot(p / k.a, q / k.b), size = Math.min(k.a, k.b), about = Math.max(1.0E-6, r);
         if (Math.hypot(p, q) > Math.max(k.a, k.b) + foot) {
            continue;
         }
         // no round tower: its outline lobed, clefts down its sides, a lower shoulder on one side, some sides sheer and some stepped
         double ca = p / k.a / about, sa = q / k.b / about;
         r /= 0.97 + 0.15 * ArchNoise.noise(k.seed + 1, 1.3 * ca, 1.3 * sa, 0.5) + 0.05 * ArchNoise.noise(k.seed + 2, 3.1 * ca, 3.1 * sa, 0.5);
         double cleft = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(k.seed + 3, 1.7 * ca, 1.7 * sa, 0.2)) / 0.22);
         double s = (r > 1.0 ? -Math.hypot(p, q) * (1.0 - 1.0 / r) : (1.0 - r) * size) + 1.3 * ArchNoise.noise(this.seed + 31, x / 7.0, z / 7.0, 0.4) - Math.min(3.0, 0.2 * size) * cleft;
         double t = Math.max(1.5, k.top * Math.max(0.8 * this.rootHeight, smoothMin(this.land(FROM, k.v + 0.5 * dv), this.rootHeight, 4.0)));
         double way = 6.2832 * ArchNoise.unit(k.seed, 4, 0), low = Math.max(0.0, 0.75 * ArchNoise.unit(k.seed, 5, 0) - 0.25);
         t *= 1.0 - low * ArchNoise.smoothstep(-0.1, 0.35, (p * Math.cos(way) + q * Math.sin(way)) / size);
         t += Math.min(1.8, 0.08 * t) * ArchNoise.noise(this.seed + 32, x / 5.0, z / 5.0, 0.6);
         double sheer = 1.1 + 0.6 * ArchNoise.noise(k.seed + 6, 1.1 * ca, 1.1 * sa, 0.8);
         double rock = s <= 0.0 && sea ? this.foot(-s, to, x, z, this.ox + k.u * this.cos - k.v * this.sin, this.oz + k.u * this.sin + k.v * this.cos, k.seed)
            : this.face(s, Math.max(1.5, t), Math.max(5.0, 5.4 * t / size) * sheer, Math.min(3.0, 0.2 * size), x, z);
         best = Math.max(best, Math.max(rock, this.apron(s, x, z)));
      }
      if (sea && best < -1.0 && to < -1.0 && best > to - 3.0) {
         // it goes over into the floor with no crease
         double m = Math.max(best, to), t = Math.max(0.0, 1.0 - Math.abs(best - to) / 3.0);
         best = m + 0.75 * t * t * ArchNoise.smoothstep(-1.0, -4.0, m);
      }
      return best;
   }

   /** The beach at its foot at a place, Double.NEGATIVE_INFINITY where there is none. */
   double beachAt(double x, double z) {
      double u = this.strand <= 0.0 ? 0.0 : this.u(x, z);
      return this.strand > 0.0 && u > -this.back() ? this.beach(u, this.v(x, z), x, z) : Double.NEGATIVE_INFINITY;
   }

   /**
    * The beach along its sides under its inner opening: running down into the sea to both sides, toward its tip and in behind its root (it
    * ended there along a straight line, and water stood along that in the sand), its edge winding in and out.
    */
   private double beach(double u, double v0, double x, double z) {
      double past = Math.abs(v0 - this.spine(u)) - this.halfWidth(Math.max(6.0, Math.min(u, 0.9 * this.length)), v0 < this.spine(u) ? -1 : 1);
      past += ArchNoise.smoothstep(2.0, 12.0, past) * (7.0 * ArchNoise.noise(this.seed + 37, x / 29.0, z / 29.0, 0.3) + 2.5 * ArchNoise.noise(this.seed + 38, x / 9.0, z / 9.0, 0.6));
      double in = Math.max(0.0, -u - 2.0), h = 2.3 - 0.07 * in - 0.004 * in * in - 0.13 * Math.max(0.0, past) - 0.004 * past * Math.max(0.0, past) - 0.16 * Math.max(0.0, u - this.strand) - 0.008 * Math.pow(Math.max(0.0, u - this.strand), 2.0)
         + 0.5 * ArchNoise.noise(this.seed + 33, x / 16.0, z / 16.0, 0.3);
      // (on down to the floor however deep it lies: it broke off fourteen down)
      return h < -75.0 ? Double.NEGATIVE_INFINITY : h;
   }

   /** Whether sand lies at a place along its side. */
   public boolean strand(double x, double z) {
      double u = this.strand <= 0.0 ? 0.0 : this.u(x, z);
      return this.strand > 0.0 && u > -this.back() && u < this.length && this.beach(u, this.v(x, z), x, z) > -2.5;
   }

   /**
    * How much the sea beside it keeps clear of a beach (0 to 1), so there is water in and before its openings. Only there, and its edge
    * winding: cleared all along it beaches ended along straight lines.
    */
   double clear(double x, double z) {
      double u = this.u(x, z), v = this.v(x, z) - this.spine(u);
      if (this.openings.length == 0 && this.gap == null || u < 0.0 || u > this.length + 20.0) {
         return 0.0;
      }
      double past = Math.abs(v) - this.halfWidth(Math.min(u, 0.9 * this.length), v < 0.0 ? -1 : 1);
      if (past > 36.0) {
         return 0.0;
      }
      double a = 7.0 * ArchNoise.noise(this.seed + 35, x / 17.0, z / 17.0, 0.3) + 2.0 * ArchNoise.noise(this.seed + 36, x / 6.0, z / 6.0, 0.6), near = 0.0;
      if (this.gap != null) {
         near = ArchNoise.smoothstep(18.0, 4.0, Math.abs(u - 0.5 * (this.gap[0] + this.gap[1])) - 0.5 * (this.gap[1] - this.gap[0]) + a);
      }
      for (Opening o : this.openings) {
         if (o.sillY < this.seaY) {
            near = Math.max(near, ArchNoise.smoothstep(18.0, 4.0, Math.abs(u - o.u) - o.halfWidth + Math.max(-4.0, a)));
         }
      }
      return near * ArchNoise.smoothstep(this.strand, this.strand + 6.0, u) * ArchNoise.smoothstep(30.0, 16.0, past + a);
   }

   /** How near a place lies to its own land (1 on it, 0 from 14 blocks off): there the cliff's foot is not worn back. */
   double beside(double x, double z) {
      double u = this.u(x, z), v0 = this.v(x, z);
      if (u < -this.back() || u > this.length + 14.0) {
         return 0.0;
      }
      double past = Math.abs(this.along(u, v0, x, z)) - this.halfWidth(Math.max(6.0, Math.min(u, 0.9 * this.length)), v0 < this.spine(u) ? -1 : 1);
      return ArchNoise.smoothstep(26.0, 3.0, past);
   }

   /** The bottom of a fallen arch's gap: the sea floor with the fallen rock heaped on it, some of it out of the water. */
   private double rubble(double u, double x, double z) {
      double past = Math.max(this.gap[0] - u, u - this.gap[1]);
      double heap = 11.0 * Math.max(0.0, ArchNoise.noise(this.seed + 21, x / 5.5, z / 5.5, 0.3)) + 2.0 * Math.max(0.0, ArchNoise.noise(this.seed + 22, x / 2.8, z / 2.8, 0.8));
      return -3.0 + heap + 6.5 * Math.max(0.0, past + 1.5 * ArchNoise.noise(this.seed + 23, x / 6.0, z / 6.0, 0.1));
   }

   // --------------------------------------------------------------------------------------------------------------- the carving

   /**
    * Its openings fitted to the finished land: the highest each may reach, so ROOF blocks of rock stay over every part of it, and the
    * level of the sand or sea floor before each of its two mouths (five places across), which its own floor runs in from.
    */
   public record Fit(int[] caps, double[][][] before, ArchFill.Ground ground) {
   }

   private static final int ACROSS = 5;

   public Fit fit(ArchFill.Ground ground) {
      int n = this.openings.length;
      int[] caps = new int[n];
      double[][][] before = new double[n][2][ACROSS];
      for (int k = 0; k < n; k++) {
         Opening o = this.openings[k];
         caps[k] = this.apexUnder(o.u, o.halfWidth, o.sillY, (o.springY - o.sillY) / (double) Math.max(1, o.apexY - o.sillY), o.lean, k % 2 == 0 ? this.slant : -this.slant, o.apexY, ground);
         for (int side = 0; side < 2; side++) {
            for (int i = 0; i < ACROSS; i++) {
               before[k][side][i] = this.before(o, side == 0 ? -1 : 1, 2.0 * i / (ACROSS - 1) - 1.0, ground);
            }
         }
         if (o.side != 0) {
            // a cave: its floor runs in from its one mouth
            before[k][o.side > 0 ? 0 : 1] = before[k][o.side > 0 ? 1 : 0];
         }
      }
      return new Fit(caps, before, ground);
   }

   /** The top of the sand or the sea floor just outside an opening on one side, e across it. */
   private double before(Opening o, int side, double e, ArchFill.Ground ground) {
      double w = this.halfWidth(o.u, side);
      for (double d = Math.max(2.0, w - 7.0); d < w + 16.0; d += 1.5) {
         double u = Math.max(2.0, o.u + e * o.halfWidth + o.lean * side * d);
         int[] p = this.at(u, side * d);
         if (ground.top(p[0], p[1]) <= this.seaY + 3) {
            double sum = 0.0;
            for (int q = 1; q <= 3; q++) {
               p = this.at(u, side * (d + 1.5 * q));
               sum += Math.min(this.seaY + 3, ground.top(p[0], p[1]));
            }
            return Math.max(o.sillY - FLOOR_DEEPEST, sum / 3.0);
         }
      }
      return o.sillY >= this.seaY ? this.seaY + 1.0 : o.sillY - 1.0;
   }

   /** The apex an opening at u may have at most: its round's height at every place across it stays ROOF blocks under the land there. */
   int apexUnder(double u, double half, int sill, double spring, double lean, ArchFill.Ground ground) {
      return this.apexUnder(u, half, sill, spring, lean, 0.0, sill, ground);
   }

   /** The same for one that slants: its round lies farther along by slant for each block up, as high as it would stand (apex). */
   public int apexUnder(double u, double half, int sill, double spring, double lean, double slant, int apex, ArchFill.Ground ground) {
      double most = Integer.MAX_VALUE / 2;
      for (double e = -0.9; e <= 0.91; e += 0.15) {
         double g = spring + (1.0 - spring) * Math.sqrt(1.0 - e * e);
         int top = Integer.MIN_VALUE;
         for (double v = -4.0; v <= 4.0; v += 2.0) {
            int[] p = this.at(u + e * half + lean * v + slant * g * (apex - sill), v);
            top = Math.max(top, ground.top(p[0], p[1]));
         }
         most = Math.min(most, sill + (top - ROOF - sill) / g);
      }
      return (int) Math.floor(most);
   }

   /** Whether a block lies in one of its openings, fitted to the land. */
   public boolean inOpening(int bx, int y, int bz, Fit fit) {
      for (int k = 0; k < this.openings.length; k++) {
         if (this.inOpening(this.openings[k], k, bx, y, bz, fit)) {
            return true;
         }
      }
      return false;
   }

   private boolean inOpening(Opening o, int k, int bx, int y, int bz, Fit fit) {
      int cap = fit.caps[k];
      if (y < o.sillY - FLOOR_DEEPEST || y > Math.min(o.apexY, cap) + 2) {
         return false;
      }
      int apexY = o.apexY, spring = o.springY;
      if (cap < apexY) {
         if (cap < this.seaY + MIN_RISE) {
            return false;
         }
         apexY = cap;
         spring = o.sillY + (int) Math.round((apexY - o.sillY) * (o.springY - o.sillY) / (double) Math.max(1, o.apexY - o.sillY));
      }
      double u = this.u(bx, bz), v = this.v(bx, bz) - this.spine(u);
      if (u < 1.0 || Math.abs(u - o.u) > 2.5 * o.halfWidth + 20.0) {
         return false;
      }
      double w = this.halfWidth(u, v < 0.0 ? -1 : 1) + 8.0;
      if (Math.abs(v) > w) {
         return false;
      }
      double way = k % 2 == 0 ? 1.0 : -1.0, du = u - o.u - o.lean * v - way * this.slant * (y - o.sillY);
      double hw = o.halfWidth * (Math.signum(du) == Math.signum(this.lopsided) ? 1.0 - Math.abs(this.lopsided) : 1.0);
      // its sides worn round: running in at the foot, a little wider at its mouths, uneven in long swells
      hw *= 1.0 + OUTLINE * ArchNoise.noise(this.seed + 10 + 50 * k, y / 6.5, v / 9.0, 0.3);
      hw *= (1.0 + FLARE * v * v / (w * w)) * (1.0 - FOOTED * (1.0 - ArchNoise.smoothstep(o.sillY - 1.0, Math.max(o.sillY + 3.0, spring), y)));
      if (o.side != 0) {
         double in = o.side > 0 ? w - v : w + v, reach = 8.0 + o.depth * w;
         hw *= Math.sqrt(Math.max(0.0, 1.0 - Math.max(0.0, in - 0.5 * reach) / (0.5 * reach)));
      }
      if (Math.abs(du) >= hw || y < this.seaY + 8 && y < this.floorY(o, k, bx, bz, du / hw, v / w, w, fit)) {
         return false;
      }
      if (y <= spring) {
         return true;
      }
      double apex = apexY + ROOF_WEAR * ArchNoise.noise(this.seed + 20 + 50 * k, u / 10.0, v / 8.0, 0.9), g = (y - spring) / Math.max(1.0, apex - spring);
      double e = (du + Math.signum(this.lopsided) * this.tilt * hw * Math.min(1.0, g)) / hw;
      return Math.pow(Math.abs(e), this.power) + Math.pow(Math.max(0.0, g), this.power) < 1.0;
   }

   /**
    * The floor of an opening at a block (its lowest open one), e across it and way from one mouth to the other: the sand or the sea
    * floor before it running in under it with no edge, rising in rubble at the feet of its sides.
    */
   private int floorY(Opening o, int k, int bx, int bz, double e, double way, double w, Fit fit) {
      double at = Math.max(0.0, Math.min(ACROSS - 1.001, (e + 1.0) * 0.5 * (ACROSS - 1)));
      int i = (int) at;
      double[] a = fit.before[k][0], b = fit.before[k][1];
      double t = ArchNoise.smoothstep(-0.9, 0.9, way), one = a[i] + (a[i + 1] - a[i]) * (at - i), other = b[i] + (b[i + 1] - b[i]) * (at - i);
      double feet = ArchNoise.smoothstep(0.55, 1.0, Math.abs(e)), f = one + (other - one) * t + 1.0 + FLOOR_BUMPS * ArchNoise.noise(this.seed + 60, bx / 7.0, bz / 7.0, 0.4) + 0.75 * RUBBLE * feet;
      // (over sand that lies dry it stays dry: dug a block into it, it was a ditch of water under the arch's edges, world 67, 103345 62 18386)
      double level = one + (other - one) * t;
      f = o.sillY >= this.seaY || level > this.seaY - 0.25 ? Math.max(f, this.seaY + 1.0) : Math.min(f, Math.max(this.seaY - PASSAGE, level) + 2.0 * feet);
      int top = fit.ground.top(bx, bz);
      if (top <= this.seaY + 3 && top + 1 > f) {
         // before it the floor runs out into the sand and the sea floor as they lie, no edge round it
         double off = Math.abs(way) * w;
         f += (top + 1 - f) * Math.max(ArchNoise.smoothstep(w - 6.0, w, off), ArchNoise.smoothstep(0.6, 1.0, Math.abs(e)) * ArchNoise.smoothstep(w - 10.0, w - 6.0, off));
      }
      if (top >= this.seaY && top <= this.seaY + 1 && level > this.seaY - 0.7) {
         f = Math.max(f, top + 1.0);
      }
      return (int) Math.round(Math.max(f, o.sillY - FLOOR_DEEPEST));
   }

   /** The lower of a and b, rounded over r where they meet (never higher than either). */
   static double smoothMin(double a, double b, double r) {
      double t = Math.max(0.0, Math.min(1.0, 0.5 + 0.5 * (b - a) / r));
      return b + (a - b) * t - r * t * (1.0 - t);
   }

   @Override
   public String toString() {
      StringBuilder s = new StringBuilder(this.kind.name().toLowerCase(java.util.Locale.ROOT) + " at " + this.x + " " + this.z + ", land " + Math.round(this.rootHeight)
         + " high, out " + Math.round(this.length) + ", " + Math.round(this.thick(0.6 * this.length)) + " thick");
      for (Opening o : this.openings) {
         s.append(", opening ").append(o.apexY - this.seaY).append(" high ").append(Math.round(2 * o.halfWidth)).append(" wide");
      }
      return s.append(this.stacks.length > 0 ? ", " + this.stacks.length + " stacks" : "").toString();
   }
}
