package addterrain.arches;

import addterrain.AdditionalTerrain;
import addterrain.stack.CoastCliffs;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.ToDoubleFunction;

/**
 * Where a world's cliff coasts have headlands, and the land the big pass leaves with them. Planned square by square of GRID blocks,
 * from the seed and the same raw land the cliff coasts are cut from (FreeTerraForged's land before the big pass, its coast measure,
 * the cliff patches' noise), point by point: never the finished land, never a tile, so the big pass (before rivers) can ask, and any
 * thread at any time gets the same.
 *
 * <p>A square may hold one, where its raw shore lies in a cliff patch: from the shore the sea has cut there the coast's own land is
 * carried on out to sea (Headland), and what the sea wears out of it is sized on the land it has.
 */
public final class Headlands {
   /** One headland at most in a square of GRID blocks. */
   public static final int GRID = 192;
   static final int STEP = 16, COARSE = 32;
   /** How many squares with a cliff coast in them get one (before the climate is asked). */
   static final double CHANCE = 0.6;
   /** FreeTerraForged's frozen seas lie below this temperature. */
   static final float FROZEN = -0.45F;
   /** The farthest any headland's land reaches from its square (blocks). */
   static final int REACH = 344;
   /**
    * The kinds' shares off a cliff high enough for an opening (NEED): arches, caves, fallen arches, bare points; the rest groups of
    * stacks. Off a lower one only stacks and stumps.
    */
   static final double SHARE_ARCH = 0.1, SHARE_CAVE = 0.09, SHARE_BROKEN = 0.06, SHARE_POINT = 0.13, NEED = 17.0;
   /** How many of the stacks off a headland are worn down to stumps. */
   static final double STUMPS = 0.28;
   /** How many arches have two openings (one or two stand in ten thousand blocks square), and how high their land must stand for it. */
   static final double DOUBLE = 0.18, DOUBLE_FROM = 17.0;
   /** The ways out to sea an arch is tried at, off the one drawn for it (it needs more room than a stack): the first that suits. */
   private static final double[] TURNS = {0.0, 0.3, -0.3, 0.6, -0.6};
   /** How many shapes an arch is tried in, until one has room, and both its openings where it is to have two. */
   private static final int TRIES = 32, TRIES_TWO = 26;
   /** How far over the sand the roof of an opening on the beach stands at least (blocks): less is a slit. */
   static final double OVER_SAND = 6.5;
   /** How many arches with one opening off high land have a great broad one. */
   static final double GREAT_ONES = 0.75;
   /** How much of the land's height over it an opening takes: small, middling and great ones, and their shares. */
   static final double[][] RISE = {{0.30, 0.42}, {0.45, 0.60}, {0.60, 0.74}};
   static final double[] RISE_SHARE = {0.15, 0.4, 0.45};
   /** How wide an opening is for its height (tall and narrow to low and wide), and the widest. */
   static final double WIDTH_MIN = 0.55, WIDTH_MAX = 1.5, OPENING_MOST = 54.0;
   /** How wide a cave in a side may be for its height: some are broad hollows under an overhang. How many bare points have one. */
   static final double HOLLOW = 2.4, HOLLOWED = 0.6;
   private static final Headland[] NONE = new Headland[0];
   /** Along the few grand stretches of a cliff coast: how many times as many are arches, how wide the greatest opening, how long the longest headland. */
   static final double GRAND_ARCH = 1.8, GRAND_MOST = 76.0, GRAND_LONG = 195.0, GRAND_HIGH = 36.0;

   /** Headlands that stand elsewhere than along the land's coast (the isles' arches). */
   public interface Others {
      Headland[] near(int x0, int z0, int x1, int z1);
   }

   private volatile Others others;

   /** Sets where else some stand. They are land like these, but nothing planned along the coast asks for them (they ask for it). */
   public void others(Others others) {
      this.others = others;
   }

   /** The raw land: FreeTerraForged's before the big pass, point by point. */
   public interface Ground {
      /** The land at a place: its height over the sea (blocks) and its cell's coast measure (controlPoint). */
      Sample at(double x, double z);

      /** The temperature at a place, -1 to 1. */
      float temperature(double x, double z);
   }

   public record Sample(float height, float controlPoint) {
   }

   private final long seed;
   private final double chance;
   /** The world's sliders: how many arches (whole and fallen in), and how many stacks, for one that comes by itself. */
   private double arches = 1.0, stacks = 1.0;
   /** The world's sliders: how often an arch has two openings, and how far headlands reach out, for 1 as they come. */
   private double doubles = 1.0, reach = 1.0;
   private final CoastCliffs cliffs;
   private final Ground ground;
   private final int seaY;
   private addterrain.stack.Coastline line;
   private final ConcurrentHashMap<Long, Headland[]> squares = new ConcurrentHashMap<>(), drawn = new ConcurrentHashMap<>();
   /** How far apart two headlands' roots stand at least (blocks): of two nearer, the square drawn first keeps its own. */
   static final double APART = 210.0;
   /** The land at a headland's root as the big pass leaves it without headlands (its crest is never higher); by default as planned. */
   volatile ToDoubleFunction<Headland> rootLand = h -> h.rootRaw;
   /** Per thread: the headlands reaching into the last 64-block cell asked about. */
   private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, NONE}), lastOwn = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, NONE});

   public Headlands(long seed, CoastCliffs cliffs, Ground ground, int seaY) {
      this(seed, cliffs, ground, seaY, CHANCE);
   }

   /** With another share of the squares drawn (tests: more headlands to look at). */
   Headlands(long seed, CoastCliffs cliffs, Ground ground, int seaY, double chance) {
      this.chance = chance;
      this.seed = seed ^ 0x4EAD1A4DL;
      this.cliffs = cliffs;
      this.ground = ground;
      this.seaY = seaY;
   }

   /** With the world's sliders (1: as they come, 0: none): arches whole and fallen in, and stacks. */
   public Headlands amounts(double arches, double stacks) {
      this.arches = arches;
      this.stacks = stacks;
      return this;
   }

   /** The same, and how often an arch has two openings (1: as it comes, 0: never) and how far headlands reach out (1: as they come). */
   public Headlands amounts(double arches, double stacks, double doubles, double reach) {
      this.doubles = doubles;
      this.reach = reach;
      return this.amounts(arches, stacks);
   }

   /** How many headlands there are with the sliders, for one that comes by itself. */
   private double many(double arch) {
      return (arch + SHARE_BROKEN) * this.arches + SHARE_CAVE + SHARE_POINT + (1.0 - arch - SHARE_BROKEN - SHARE_CAVE - SHARE_POINT) * this.stacks;
   }

   /** How many of them are arches off a high cliff, and how many of those have two openings where the land is high enough. */
   private double archShare = SHARE_ARCH, twoShare = DOUBLE;

   /** Tests only: other shares, to see many of a rare kind. */
   Headlands often(double arch, double two) {
      this.archShare = arch;
      this.twoShare = two;
      return this;
   }

   public int seaY() {
      return this.seaY;
   }

   /** Sets what the land at a headland's root is (the big pass: its own land there). */
   public void rootLand(ToDoubleFunction<Headland> land) {
      this.rootLand = land;
   }

   /** With a quick look whether a shore can lie near (else the land is read everywhere). */
   public Headlands near(addterrain.stack.Coastline line) {
      this.line = line;
      return this;
   }

   public void clear() {
      this.squares.clear();
      this.drawn.clear();
   }

   // ------------------------------------------------------------------------------------------------------------------ the land

   /**
    * The land with the headlands at a place (blocks over the sea), given the land there after the cliff cut (to): the headlands' own
    * land over it where higher. That land is the coast's own from a little way inland, so where the big pass left the land behind lower
    * than it was, theirs is lower by the same share. by[0] is set to the headland that raised it, or null.
    */
   public float shape(float to, double x, double z, Headland[] by) {
      by[0] = null;
      for (Headland h : this.around(x, z)) {
         double clear = to > -2.4F ? h.clear(x, z) : 0.0;
         if (clear > 0.0 && to < 5.0F) {
            to = (float) (to + (-2.4 - to) * clear);
         }
         double hh = h.height(x, z, to);
         if (hh > 0.0) {
            hh *= Math.max(0.0, Math.min(1.0, this.rootLand.applyAsDouble(h) / h.rootRaw));
         }
         if (hh > to) {
            to = (float) hh;
            by[0] = h;
         }
      }
      return to;
   }

   /** How much of the land at a place carries a headland (0 to 1, Headland.held). */
   public double held(double x, double z) {
      double most = 0.0;
      for (Headland h : this.around(x, z, true)) {
         most = Math.max(most, h.held(x, z));
      }
      return most;
   }

   /** Whether a headland of the land's coast reaches a place (its outline with its foot). */
   public boolean reaches(double x, double z) {
      for (Headland h : this.around(x, z, true)) {
         if (x >= h.minX && x <= h.maxX && z >= h.minZ && z <= h.maxZ) {
            return true;
         }
      }
      return false;
   }

   /** The headlands that reach into the 64-block cell holding a place (kept per thread, as places are asked row by row). */
   private Headland[] around(double x, double z) {
      return this.around(x, z, false);
   }

   private Headland[] around(double x, double z, boolean own) {
      int cx = (int) Math.floor(x) >> 6, cz = (int) Math.floor(z) >> 6;
      long key = addterrain.stack.Keys.of(cx, cz);
      Object[] c = (own ? this.lastOwn : this.last).get();
      if ((long) c[0] != key) {
         c[1] = own ? this.own(cx << 6, cz << 6, (cx << 6) + 63, (cz << 6) + 63) : this.near(cx << 6, cz << 6, (cx << 6) + 63, (cz << 6) + 63);
         c[0] = key;
      }
      return (Headland[]) c[1];
   }

   /** The headlands that reach into a box of blocks, the isles' arches among them. */
   public Headland[] near(int x0, int z0, int x1, int z1) {
      Headland[] own = this.own(x0, z0, x1, z1), more = this.others == null ? NONE : this.others.near(x0, z0, x1, z1);
      if (more.length == 0) {
         return own;
      }
      Headland[] all = java.util.Arrays.copyOf(own, own.length + more.length);
      System.arraycopy(more, 0, all, own.length, more.length);
      return all;
   }

   /** Those of the land's coast. */
   private Headland[] own(int x0, int z0, int x1, int z1) {
      List<Headland> found = null;
      for (int gz = Math.floorDiv(z0 - REACH, GRID); gz <= Math.floorDiv(z1 + REACH, GRID); gz++) {
         for (int gx = Math.floorDiv(x0 - REACH, GRID); gx <= Math.floorDiv(x1 + REACH, GRID); gx++) {
            for (Headland h : this.square(gx, gz)) {
               if (h.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(h);
               }
            }
         }
      }
      return found == null ? NONE : found.toArray(NONE);
   }

   /**
    * The headland of a square, if it has one (planned once, then kept): the one drawn for it, unless a square round it whose draw
    * comes first has one too near.
    */
   public Headland[] square(int gx, int gz) {
      long key = addterrain.stack.Keys.of(gx, gz);
      Headland[] made = this.squares.get(key);
      if (made != null) {
         return made;
      }
      made = this.drawn(gx, gz);
      if (made.length > 0) {
         long mine = ArchNoise.hash(this.seed, gx, gz);
         for (int dz = -1; dz <= 1 && made.length > 0; dz++) {
            for (int dx = -1; dx <= 1 && made.length > 0; dx++) {
               if (dx == 0 && dz == 0) {
                  continue;
               }
               for (Headland o : this.drawn(gx + dx, gz + dz)) {
                  if (Math.hypot(o.rootX - made[0].rootX, o.rootZ - made[0].rootZ) < APART && ArchNoise.hash(this.seed, gx + dx, gz + dz) < mine) {
                     made = why("near another");
                  }
               }
            }
         }
      }
      if (this.squares.size() > 1 << 16) {
         this.squares.clear();
      }
      Headland[] was = this.squares.putIfAbsent(key, made);
      return was != null ? was : made;
   }

   /** The headland drawn for a square on its own, if any (planned once, then kept). */
   private Headland[] drawn(int gx, int gz) {
      long key = addterrain.stack.Keys.of(gx, gz);
      Headland[] made = this.drawn.get(key);
      if (made != null) {
         return made;
      }
      made = this.plan(gx, gz);
      if (this.drawn.size() > 1 << 16) {
         this.drawn.clear();
      }
      Headland[] was = this.drawn.putIfAbsent(key, made);
      return was != null ? was : made;
   }

   // ---------------------------------------------------------------------------------------------------------------- planning

   /** Why squares were turned down, for the log (ArchHooks' finder). */
   static final ConcurrentHashMap<String, LongAdder> WHY = new ConcurrentHashMap<>();
   private static final AtomicInteger TOLD = new AtomicInteger();

   /** Why squares and places were turned down so far, for the log. */
   public static String turnedDown() {
      return new java.util.TreeMap<>(WHY).toString();
   }

   private static Headland[] why(String reason) {
      WHY.computeIfAbsent(reason, k -> new LongAdder()).increment();
      return NONE;
   }

   private static Headland whyNot(String reason) {
      why(reason);
      return null;
   }

   /** The raw land as the cliff coasts read it (the same land always, so their far samples are kept). */
   private final CoastCliffs.Raw rawLand = new CoastCliffs.Raw() {
      @Override
      public float at(double x, double z) {
         return Headlands.this.raw(x, z);
      }

      @Override
      public boolean same() {
         return true;
      }
   };

   private float raw(double x, double z) {
      return this.ground.at(x, z).height();
   }

   Headland[] plan(int gx, int gz) {
      long s = ArchNoise.hash(this.seed, gx, gz);
      if (ArchNoise.unit(s, 1, 0) >= this.chance * this.many(this.archShare)) {
         return why("square's chance");
      }
      // a coarse look first: most squares hold no coast at all
      int n = GRID / COARSE, x0 = gx * GRID, z0 = gz * GRID;
      if (this.line != null && this.line.side(x0, z0, x0 + GRID, z0 + GRID) != 0) {
         return why("no coast");
      }
      float[] corner = new float[(n + 1) * (n + 1)];
      for (int j = 0; j <= n; j++) {
         for (int i = 0; i <= n; i++) {
            corner[j * (n + 1) + i] = this.raw(x0 + i * COARSE, z0 + j * COARSE);
         }
      }
      List<long[]> places = new ArrayList<>();
      for (int j = 0; j < n; j++) {
         for (int i = 0; i < n; i++) {
            boolean dry = false, wet = false;
            for (int k = 0; k < 4; k++) {
               float h = corner[(j + (k >> 1)) * (n + 1) + i + (k & 1)];
               dry |= h > 0.0F;
               wet |= h <= 0.0F;
            }
            if (dry && wet) {
               for (int q = 0; q < 4; q++) {
                  int px = x0 + i * COARSE + STEP / 2 + (q & 1) * STEP, pz = z0 + j * COARSE + STEP / 2 + (q >> 1) * STEP;
                  places.add(new long[] {ArchNoise.hash(s, px, pz), px, pz});
               }
            }
         }
      }
      if (places.isEmpty()) {
         return why("no coast");
      }
      places.sort((p, q) -> Long.compare(p[0], q[0]));
      float warmth = Float.NaN;
      int tried = 0;
      for (long[] place : places) {
         if (tried >= 8) {
            break;
         }
         int px = (int) place[1], pz = (int) place[2];
         if (this.cliffs.patch(px, pz) < 0.55 && !this.high(px, pz)) {
            why("place: no cliff patch");
            continue;
         }
         tried++;
         float h = this.raw(px, pz);
         if (h > 6.0F || h < -12.0F) {
            why("place: off the shore");
            continue;
         }
         // the way to the land
         double gxr = this.raw(px + 12, pz) - this.raw(px - 12, pz), gzr = this.raw(px, pz + 12) - this.raw(px, pz - 12);
         double len = Math.hypot(gxr, gzr);
         if (len < 0.5) {
            why("place: flat");
            continue;
         }
         double nx = gxr / len, nz = gzr / len;
         // the raw shore along it
         double sx = px, sz = pz;
         boolean found = false;
         for (int k = 0; k < 24; k++) {
            float hk = this.raw(sx, sz);
            if (h > 0.0F ? hk <= 0.0F : hk > 0.0F) {
               found = true;
               break;
            }
            sx += (h > 0.0F ? -nx : nx) * 2.0;
            sz += (h > 0.0F ? -nz : nz) * 2.0;
         }
         if (!found) {
            why("place: no shore");
            continue;
         }
         if (Float.isNaN(warmth)) {
            warmth = this.ground.temperature(sx, sz);
            // fewer in cold seas, fewer still in frozen ones
            double chance = warmth < FROZEN ? 0.4 : warmth < -0.15F ? 0.75 : 1.0;
            if (ArchNoise.unit(s, 2, 0) >= chance) {
               return why("climate's chance");
            }
         }
         long r = ArchNoise.hash(s, 100 + tried, 7);
         // out to sea, at an angle to the coast as often as not
         double angle = Math.atan2(-nz, -nx) + (ArchNoise.unit(r, 5, 0) - 0.5) * 0.6;
         Headland made = this.headland(r, r, false, sx, sz, angle);
         if (ArchNoise.unit(r, 6, 0) * this.many(this.archShare) < this.archShare * this.arches) {
            boolean two = ArchNoise.unit(r, 14, 0) < this.twoShare * this.doubles;
            for (int k = 1; k < TRIES && (made == null || two && made.kind == Headland.Kind.ARCH && this.worth(made) < 3 && k < TRIES_TWO); k++) {
               Headland other = this.headland(r, ArchNoise.hash(r, 500 + k, 1), k >= TRIES_TWO, sx, sz, angle + TURNS[k % TURNS.length]);
               made = other != null && (made == null || this.worth(other) > this.worth(made)) ? other : made;
            }
         }
         if (made != null) {
            if (TOLD.getAndIncrement() < 12) {
               AdditionalTerrain.LOG.info("Additional Terrain: sea arches: {}", made);
            }
            return new Headland[] {made};
         }
      }
      return why("no place");
   }

   /** Whether high country comes down to the sea near a place: a cliff coast wherever it is. */
   private boolean high(double x, double z) {
      for (int k = 0; k < 8; k++) {
         if (this.raw(x + 60.0 * Math.cos(k * Math.PI / 4.0), z + 60.0 * Math.sin(k * Math.PI / 4.0)) > CoastCliffs.GREAT + 15.0) {
            return true;
         }
      }
      return false;
   }

   /** The land after the cliff coasts' cut. */
   private float cut(double x, double z) {
      Sample q = this.ground.at(x, z);
      return Math.min(q.height(), this.cliffs.apply(q.height(), this.rawLand, x, z));
   }

   private static double pick(long r, int n, double from, double to) {
      return from + (to - from) * ArchNoise.unit(r, n, 0);
   }

   /**
    * The headland off a raw shore at (sx, sz), running out at angle: from the shore the cliff coasts leave, its size from the land
    * behind; then what the sea has made of it, sized on the land it has. sort: what kind it is, r: its shape, one: no second opening. Null where the coast does not suit.
    */
   private Headland headland(long sort, long r, boolean one, double sx, double sz, double angle) {
      // (where the sea leaves no room for one so long a shorter one is tried, down to what it would be without the slider)
      Headland made = this.headland(sort, r, one, sx, sz, angle, this.reach);
      for (double by = this.reach; made == null && by > 1.0; ) {
         by = by > 1.3 ? 0.5 * (1.0 + by) : 1.0;
         made = this.headland(sort, r, one, sx, sz, angle, by);
      }
      return made;
   }

   /** The same, so many times as long. */
   private Headland headland(long sort, long r, boolean one, double sx, double sz, double angle, double by) {
      double cos = Math.cos(angle), sin = Math.sin(angle);
      double back = -1;
      for (int t = 0; t <= 110; t++) {
         CoastCliffs.Place p = this.cliffs.place(this.rawLand, sx - cos * t, sz - sin * t);
         if (p != null && p.edge() <= 0.0) {
            back = t;
            break;
         }
      }
      if (back < 1) {
         return whyNot("no cliff");
      }
      double ox = sx - cos * back, oz = sz - sin * back;
      // the land it is made of: as high as at the cliff's edge
      double top = Double.MAX_VALUE;
      for (int t = 0; t <= 9; t += 3) {
         top = Math.min(top, this.raw(ox + cos * (Headland.FROM - t), oz + sin * (Headland.FROM - t)));
      }
      for (int t = 10; t <= 70; t += 10) {
         if (this.raw(ox - cos * t, oz - sin * t) < Math.max(2.0, 0.6 * top)) {
            return whyNot("low behind");
         }
      }
      if (top < 11.0) {
         return whyNot("cliff low");
      }
      double H = Math.min(top, 75.0), roll = ArchNoise.unit(sort, 6, 0);
      // along a grand stretch the sea has had great walls to work on: more arches there, and far greater ones
      boolean grand = H > GRAND_HIGH && this.cliffs.grand(ox, oz) > 0.35;
      double usual = grand ? GRAND_ARCH * this.archShare : this.archShare, arches = usual * this.arches, broken = SHARE_BROKEN * this.arches, widest = grand ? GRAND_MOST : OPENING_MOST;
      roll *= H < NEED ? 1.0 : this.many(usual);
      if (H < NEED && roll >= this.stacks) {
         return whyNot("no stacks wanted");
      }
      Headland.Kind kind = H < NEED ? (roll < 0.7 * Math.min(1.0, this.stacks) ? Headland.Kind.STACK : Headland.Kind.STUMP)
         : roll < arches ? Headland.Kind.ARCH : roll < arches + SHARE_CAVE ? Headland.Kind.CAVE
         : roll < arches + SHARE_CAVE + broken ? Headland.Kind.BROKEN
         : roll < arches + SHARE_CAVE + broken + SHARE_POINT ? Headland.Kind.POINT : Headland.Kind.STACK;
      why("drawn: " + kind);
      long own = ArchNoise.hash(r, 9, 9);
      double fall = pick(r, 8, 0.05, 0.3), w = Math.max(8.0, Math.min(19.0, 4.0 + pick(r, 10, 0.17, 0.27) * H));
      boolean open = kind == Headland.Kind.ARCH || kind == Headland.Kind.CAVE || kind == Headland.Kind.BROKEN;
      if (!open) {
         // no opening to hold: anything from a narrow spur to a broad head
         w *= pick(r, 17, 0.9, 1.8);
         if (by < 1.0) {
            // (a shorter one is narrower too, or it would be no more than a bulge of the coast)
            w = Math.max(Math.min(7.0, w), (0.4 + 0.6 * by) * w);
         }
      }
      double left = w * pick(r, 11, 0.8, 1.25), right = w * pick(r, 12, 0.8, 1.25);
      // steep enough to stand as high as its land where it is narrow
      double steep = Math.max(pick(r, 13, 2.6, 4.6), Math.min(8.0, 1.5 * H / Math.min(left, right)));
      int n = kind == Headland.Kind.ARCH && !one && H > DOUBLE_FROM && ArchNoise.unit(sort, 14, 0) < (grand ? 0.5 : 1.0) * this.twoShare * this.doubles ? 2 : 1;
      // off a lower cliff two fit only where its top runs out level, over a broad outer leg
      boolean tight = n == 2 && H <= 21.0;
      if (tight) {
         fall = pick(r, 8, 0.0, 0.06);
      }
      double[] share = new double[n], wide = new double[n], at = new double[n];
      double length;
      if (open) {
         // laid out from the shore: a neck, the opening, a pillar and another opening, the outer leg
         double u = 5.0 + pick(r, 15, 0.1, 0.5) * w + 2.0;
         // (the sand lies deepest right at the cliff: of two the first stands out on the beach)
         u += n == 2 ? pick(r, 21, 0.0, 18.0) : 0.0;
         // (where its sides spread broadly into the coast, past the most of that)
         u = Math.max(u, 0.62 * Math.max(Headland.root(own, -1, H, n == 2).over(), Headland.root(own, 1, H, n == 2).over()));
         // of two one is low and wide, to paddle through, the other great
         int low = n < 2 ? -1 : ArchNoise.unit(r, 18, 0) < (tight ? 0.2 : 0.4) ? 0 : 1;
         for (int k = 0; k < n; k++) {
            double size = ArchNoise.unit(r, 20 + k, 0);
            double[] rise = RISE[size < RISE_SHARE[0] ? 0 : size < RISE_SHARE[0] + RISE_SHARE[1] ? 1 : 2];
            share[k] = pick(r, 30 + k, rise[0], rise[1]) * (kind == Headland.Kind.CAVE ? 0.7 : 1.0);
            wide[k] = Math.max(6.0, Math.min(OPENING_MOST, share[k] * H * pick(r, 40 + k, WIDTH_MIN, kind == Headland.Kind.CAVE ? HOLLOW : WIDTH_MAX))) / 2.0;
            if (n == 1 && kind == Headland.Kind.ARCH && H > 28.0 && ArchNoise.unit(r, 24, 0) < GREAT_ONES) {
               share[k] = pick(r, 30 + k, 0.62, 0.78);
               wide[k] = 0.5 * Math.min(widest, share[k] * H * pick(r, 40 + k, 1.15, 1.8));
            }
            if (low >= 0) {
               double rise0 = pick(r, 19, 7.4, H > 21.0 ? 10.0 : 8.2);
               share[k] = k == low ? rise0 / H : pick(r, 30 + k, H > 21.0 ? 0.62 : 0.68, 0.76);
               wide[k] = 0.5 * Math.min(OPENING_MOST, k == low ? rise0 * pick(r, 40 + k, 2.0, 3.0) : share[k] * H * pick(r, 40 + k, 0.8, 1.4));
            }
            if (by < 1.0) {
               // (a shorter one has narrower openings)
               wide[k] = Math.max(Math.min(4.5, wide[k]), (0.4 + 0.6 * by) * wide[k]);
            }
            at[k] = u + wide[k];
            u += 2.0 * wide[k] + (k < n - 1 ? 7.0 + 0.1 * H : 0.0);
         }
         // (one that slants outward needs its roof's room out there)
         double out = (n % 2 == 1 ? 1.0 : -1.0) * Headland.slant(own, false);
         length = u + 7.0 + Math.min(1.0, by) * (grand ? 0.24 : 0.14) * H + Math.min(1.0, by) * pick(r, 16, 0.0, 6.0) + (tight ? 4.0 : kind == Headland.Kind.BROKEN ? 6.0 : 0.0) + Math.max(0.0, 0.7 * out * share[n - 1] * H);
      } else {
         length = pick(r, 16, 0.7, 1.5) * H + 14.0;
         length = by < 1.0 ? Math.max(Math.min(22.0, length), by * length) : length;
      }
      if (by > 1.0) {
         // (none longer than they come at most; half of what is more lies before the opening: of two the inner stays by the cliff)
         double more = Math.max(0.0, Math.min(grand ? GRAND_LONG : 160.0, by * length) - length);
         length += more;
         at[0] += n == 1 ? 0.5 * more : 0.0;
      }
      if (length > (grand ? GRAND_LONG : 160.0)) {
         return whyNot("too long");
      }
      double bend = (ArchNoise.unit(r, 9, 0) - 0.5) * 0.3;
      Headland plain = new Headland(kind, this.seaY, this::raw, ox, oz, angle, (float) H, length, left, right, bend, fall, steep, own, new Headland.Opening[0],
         new Headland.Stack[0], null, 0.8 * length, 0.0);
      // open sea where it runs out, not too deep
      for (double u = 0.3 * length; u <= length + 14.0; u += 6.0) {
         for (int side = -1; side <= 1; side++) {
            double v = side == 0 ? 0.0 : side * (plain.halfWidth(Math.min(u, 0.95 * length), side) + 7.0);
            int[] p = plain.at(u, v);
            float d = this.cut(p[0], p[1]);
            // (a beach before the cliff beside it is no land beyond)
            if (d > (u < Math.max(30.0, 0.55 * length) ? 4.2F : -0.5F)) {
               return whyNot("land beyond");
            }
            if (d < -40.0F) {
               return whyNot("deep beyond");
            }
         }
      }
      if (this.rootLand.applyAsDouble(plain) < 0.55 * plain.rootRaw) {
         return whyNot("root lower");
      }
      double much = Math.min(1.0, this.rootLand.applyAsDouble(plain) / plain.rootRaw);
      List<Headland.Opening> openings = new ArrayList<>();
      double[] gap = null;
      // (a point runs out thin: its very tip may lie under water)
      double spotU = (kind == Headland.Kind.POINT ? 0.6 : 0.8) * length, spotV = plain.spine(spotU);
      if (open) {
         for (int k = 0; k < n; k++) {
            // on the land it truly has there
            int[] mid = plain.at(at[k], 0.0);
            double over = plain.height(mid[0], mid[1]) * much, low = pick(r, 60 + k, 0.3, 0.5), lean = pick(r, 70 + k, -0.25, 0.25);
            double sand = -1.0;
            int sill = this.seaY - (int) Math.round(pick(r, 50 + k, 2.0, 4.5));
            // of two mostly the inner stands on the beach, the outer in the water
            if (n == 2 && k == 0 && kind == Headland.Kind.ARCH && ArchNoise.unit(r, 88, 0) < 0.88) {
               double lies = this.sandBy(plain, at[k], wide[k]);
               if (lies > -0.5) {
                  sill = this.seaY;
                  sand = Math.max(0.0, lies);
               }
            }
            double aim = Math.max(share[k] * over, sand < 0.0 ? 0.0 : sand + OVER_SAND + pick(r, 22, 1.0, 4.0));
            double slant = (k % 2 == 0 ? 1.0 : -1.0) * Headland.slant(own, false);
            if (sand >= 0.0 && aim > 0.85 * over) {
               return whyNot("a slit over its beach");
            }
            int most = plain.apexUnder(at[k], wide[k], sill, low, lean, slant, sill + (int) aim, (x, z) -> this.seaY + (int) Math.round(plain.height(x, z) * much));
            double rise = Math.min(aim, most - this.seaY - 1.0);
            if (sand >= 0.0 && (int) Math.round(rise) < sand + OVER_SAND) {
               return whyNot("a slit over its beach");
            }
            // (a great one that leaves too little rock over it is made narrower, not left out: there are few enough of them)
            for (int less = 0; grand && less < 3 && wide[k] > 5.5 && (rise < Headland.MIN_RISE + 1.0 || rise < 0.5 * share[k] * over); less++) {
               wide[k] = Math.max(5.0, 0.8 * wide[k]);
               most = plain.apexUnder(at[k], wide[k], sill, low, lean, slant, sill + (int) (share[k] * over), (x, z) -> this.seaY + (int) Math.round(plain.height(x, z) * much));
               rise = Math.min(share[k] * over, most - this.seaY - 1.0);
            }
            if (rise < Headland.MIN_RISE + 1.0 || rise < 0.5 * share[k] * over) {
               if (k == 0) {
                  return whyNot("low over its opening");
               }
               why((tight ? "tight " : "") + "second opening left out: rise " + (int) rise + " of " + (int) (share[k] * over) + " under " + (int) over);
               continue;
            }
            int apex = (int) Math.round(this.seaY + rise), spring = sill + (int) Math.round((apex - sill) * low);
            openings.add(new Headland.Opening(at[k], wide[k], sill, spring, apex, lean,
               kind == Headland.Kind.CAVE ? (ArchNoise.unit(r, 80, 0) < 0.5 ? -1 : 1) : 0, pick(r, 81, 0.35, 0.95)));
         }
         if (openings.size() == 2) {
            // two only where the great one can stand well over the low one; else the greater alone
            Headland.Opening a = openings.get(0), b = openings.get(1), less = a.apexY() < b.apexY() ? a : b, more = less == a ? b : a;
            if (more.apexY() - this.seaY < 1.3 * (less.apexY() - this.seaY)) {
               openings.remove(less);
               why((tight ? "tight " : "") + "two alike: one left out");
            }
         }
         // seen from its greatest opening
         Headland.Opening great = openings.stream().max(java.util.Comparator.comparingInt(Headland.Opening::apexY)).get();
         spotU = great.u();
         spotV = plain.spine(spotU);
         if (kind == Headland.Kind.BROKEN) {
            gap = new double[] {at[0] - 0.75 * wide[0], at[0] + 0.75 * wide[0]};
            openings.clear();
         }
      }
      if (kind == Headland.Kind.POINT && ArchNoise.unit(r, 82, 0) < HOLLOWED) {
         // the sea has worn a hollow into one side, the rock hanging over it
         double u = pick(r, 83, 0.3, 0.6) * length, rise = pick(r, 84, 0.3, 0.55), half = Math.min(OPENING_MOST, rise * H * pick(r, 85, 1.0, HOLLOW)) / 2.0;
         int sill = this.seaY - 3, most = plain.apexUnder(u, half, sill, 0.35, 0.0, (x, z) -> this.seaY + (int) Math.round(plain.height(x, z) * much));
         int apex = Math.min(most, this.seaY + (int) Math.round(rise * H * much));
         if (apex >= this.seaY + Headland.MIN_RISE + 1) {
            openings.add(new Headland.Opening(u, half, sill, sill + (int) Math.round(0.35 * (apex - sill)), apex, 0.0,
               ArchNoise.unit(r, 86, 0) < 0.5 ? -1 : 1, pick(r, 87, 0.3, 0.6)));
         }
      }
      List<Headland.Stack> stacks = new ArrayList<>();
      int want = kind == Headland.Kind.STACK ? (H > 26.0 ? 3 : 2) + (int) (ArchNoise.unit(r, 90, 0) * (H > 26.0 ? 6.0 : 5.0)) : kind == Headland.Kind.STUMP ? 2
         : (int) (ArchNoise.unit(r, 90, 0) * (H > 26.0 ? 3.2 : 1.5));
      for (int k = 0; k < 40 && stacks.size() < want; k++) {
         long q = ArchNoise.hash(r, 1000 + k, 3);
         Headland.Stack c = this.stack(q, plain, kind == Headland.Kind.STUMP || ArchNoise.unit(q, 9, 0) < STUMPS, k < 6, H, much);
         if (c == null) {
            continue;
         }
         boolean clear = true;
         for (Headland.Stack o : stacks) {
            clear &= Math.hypot(o.u() - c.u(), o.v() - c.v()) > Math.max(o.a(), o.b()) + Math.max(c.a(), c.b()) + 9.0;
         }
         if (clear) {
            stacks.add(c);
         }
      }
      if (kind == Headland.Kind.STACK || kind == Headland.Kind.STUMP) {
         if (stacks.isEmpty()) {
            return whyNot("no room for stacks");
         }
         Headland.Stack great = stacks.stream().max(java.util.Comparator.comparingDouble(Headland.Stack::top)).get();
         spotU = great.u();
         spotV = great.v();
      }
      return new Headland(kind, this.seaY, this::raw, ox, oz, angle, (float) H, length, left, right, bend, fall, steep, own, openings.toArray(new Headland.Opening[0]),
         stacks.toArray(new Headland.Stack[0]), gap, spotU, spotV);
   }

   /** How welcome an arch is where two openings are wanted: one over the beach and one over the water (3), two (2), one (1). */
   private int worth(Headland h) {
      return h.openings.length < 2 ? 1 : h.openings[0].sillY() >= this.seaY ? 3 : 2;
   }

   /** How high the sand lies beside an opening, both sides of the headland (blocks over the sea). */
   private double sandBy(Headland h, double at, double wide) {
      double most = -99.0;
      for (int side = -1; side <= 1; side += 2) {
         for (double e = -0.8; e <= 0.81; e += 0.4) {
            double u = at + e * wide;
            int[] p = h.at(u, side * (h.halfWidth(u, side) + 3.0));
            most = Math.max(most, this.cut(p[0], p[1]));
         }
      }
      return most;
   }

   /** A stack in the open sea: off the headland's tip in its line (the first few), or off the cliffs beside it; null where there is no room. */
   private Headland.Stack stack(long q, Headland h, boolean stump, boolean tip, double H, double much) {
      // of every size, as off a real coast: needles, low worn ones, tall ones, great blocks with the cliff's own top on them
      double sort = ArchNoise.unit(q, 8, 0);
      double top = stump ? pick(q, 1, 2.0, 5.0) / H : Math.max(9.0 / H, sort < 0.14 ? pick(q, 1, 0.65, 1.0) : sort < 0.38 ? pick(q, 1, 0.2, 0.45)
         : sort < 0.78 ? pick(q, 1, 0.55, 1.0) : pick(q, 1, 0.65, 0.95)), tall = top * H * much;
      double a = stump ? pick(q, 2, 5.0, 9.0) : sort < 0.14 ? Math.max(4.8, 0.17 * tall) : sort < 0.38 ? pick(q, 2, 6.0, 11.0)
         : sort < 0.78 ? Math.max(8.0, Math.min(17.0, tall * pick(q, 2, 0.24, 0.42))) : pick(q, 2, 14.0, 24.0), b = a * pick(q, 3, sort < 0.14 ? 0.85 : 0.6, 1.0);
      double u, v;
      if (tip) {
         u = h.length + a + pick(q, 4, 6.0, 34.0);
         v = h.spine(h.length) + pick(q, 5, -16.0, 16.0);
      } else {
         u = a + pick(q, 4, 14.0, 75.0);
         v = (ArchNoise.unit(q, 6, 0) < 0.5 ? -1 : 1) * pick(q, 5, 30.0, 125.0);
         // (clear of its flank where that is broadest beside the stack, wander and all)
         if (u < h.length + a + 8.0 && Math.abs(v - h.spine(Math.min(u, h.length))) < h.halfWidth(u - a, v < 0 ? -1 : 1) + a + 11.0) {
            return null;
         }
      }
      for (int k = -1; k < 32; k++) {
         double m = k < 0 ? 0.0 : k % 2 == 0 ? a + 5.0 : a + 9.0, turn = k * Math.PI / 16.0;
         int[] p = h.place(u + m * Math.cos(turn), v + m * Math.sin(turn));
         float d = this.cut(p[0], p[1]);
         if (d > -0.8F || k < 0 && d < -30.0F) {
            return null;
         }
      }
      return new Headland.Stack(u, v, a, b, Math.PI * ArchNoise.unit(q, 7, 0), top, q);
   }
}
