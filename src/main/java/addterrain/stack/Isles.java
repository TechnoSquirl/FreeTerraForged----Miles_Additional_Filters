package addterrain.stack;

import addterrain.arches.ArchNoise;
import addterrain.arches.Headland;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where a world's seas have islands off their coasts, small ones more often than great ones: planned square by square of GRID blocks from the
 * seed and the raw land alone, as the sand bars are, one in some squares, clear of those, of the headlands and of the land.
 */
public final class Isles {
   public static final int GRID = 720;
   /** The farthest one reaches from its square (blocks). */
   static final int REACH = 400;
   static final double CHANCE = 0.5;
   /** How deep the sea may be that one stands in. */
   static final double DEEPEST = 92.0;
   /** How high its land must stand for a great arch, and how often there is one then. */
   static final double GREAT_FROM = 26.0, GREAT_SHARE = 0.45;
   private static final Isle[] NONE = new Isle[0];
   private static final Headland[] NO_ARCH = new Headland[0];

   private final long seed;
   private final double chance;
   /** The world's sliders: how many sea rocks, and how many islands. */
   private double stacks = 1.0, islands = 1.0;
   /** In a lake: only low islets, rocks and skerries, smaller ones, and no arches. */
   private final boolean lake;
   private final int seaY;
   private final Shore.Land land;
   private final Shore shore;
   private final SandBars.Taken taken;
   private final ConcurrentHashMap<Long, Isle[]> squares = new ConcurrentHashMap<>();
   private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, NONE});

   Isles(long seed, int seaY, Shore.Land land, Shore shore, SandBars.Taken taken) {
      this(seed, seaY, land, shore, taken, CHANCE);
   }

   Isles(long seed, int seaY, Shore.Land land, Shore shore, SandBars.Taken taken, double chance) {
      this(seed, seaY, land, shore, taken, chance, false);
   }

   /** With the world's sliders: how many sea rocks (skerries, steep rocks) and how many islands (1: as they come). */
   Isles(long seed, int seaY, Shore.Land land, Shore shore, SandBars.Taken taken, double stacks, double islands) {
      this(seed, seaY, land, shore, taken, CHANCE);
      this.stacks = stacks;
      this.islands = islands;
   }

   /** The few of the lakes. */
   static Isles ofLakes(long seed, int seaY, Shore.Land land, Shore shore) {
      return new Isles(seed ^ 0x1A4E5L, seaY, land, shore, (x, z) -> false, 0.4, true);
   }

   private Isles(long seed, int seaY, Shore.Land land, Shore shore, SandBars.Taken taken, double chance, boolean lake) {
      this.lake = lake;
      this.seed = seed ^ 0x15135L;
      this.seaY = seaY;
      this.land = land;
      this.shore = shore;
      this.taken = taken;
      this.chance = chance;
   }

   void clear() {
      this.squares.clear();
   }

   /** Those that reach into a box of blocks. */
   public Isle[] near(int x0, int z0, int x1, int z1) {
      List<Isle> found = null;
      for (int gz = Math.floorDiv(z0 - REACH, GRID); gz <= Math.floorDiv(z1 + REACH, GRID); gz++) {
         for (int gx = Math.floorDiv(x0 - REACH, GRID); gx <= Math.floorDiv(x1 + REACH, GRID); gx++) {
            for (Isle i : this.square(gx, gz)) {
               if (i.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(i);
               }
            }
         }
      }
      return found == null ? NONE : found.toArray(NONE);
   }

   /** The arches on them that reach into a box of blocks. */
   public Headland[] arches(int x0, int z0, int x1, int z1) {
      List<Headland> found = null;
      // (an arch's foot may reach farther than the isle's own)
      for (int gz = Math.floorDiv(z0 - REACH, GRID); gz <= Math.floorDiv(z1 + REACH, GRID); gz++) {
         for (int gx = Math.floorDiv(x0 - REACH, GRID); gx <= Math.floorDiv(x1 + REACH, GRID); gx++) {
            for (Isle i : this.square(gx, gz)) {
               if (i.arch != null && i.arch.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(i.arch);
               }
            }
         }
      }
      return found == null ? NO_ARCH : found.toArray(NO_ARCH);
   }

   /** Those near a place, kept per thread for its cell of 64 blocks. */
   Isle[] around(double x, double z) {
      int cx = (int) Math.floor(x) >> 6, cz = (int) Math.floor(z) >> 6;
      long key = Keys.of(cx, cz);
      Object[] c = this.last.get();
      if ((long) c[0] != key) {
         c[1] = this.near(cx << 6, cz << 6, (cx << 6) + 63, (cz << 6) + 63);
         c[0] = key;
      }
      return (Isle[]) c[1];
   }

   /** The one of a square, if it has one (planned once, then kept). */
   public Isle[] square(int gx, int gz) {
      long key = Keys.of(gx, gz);
      Isle[] made = this.squares.get(key);
      if (made != null) {
         return made;
      }
      Isle i = this.plan(gx, gz), small = this.islet(gx, gz, i);
      made = i == null ? small == null ? NONE : new Isle[] {small} : small == null ? new Isle[] {i} : new Isle[] {i, small};
      if (this.squares.size() > 1 << 14) {
         this.squares.clear();
      }
      Isle[] was = this.squares.putIfAbsent(key, made);
      return was != null ? was : made;
   }

   /** Why squares and places were turned down, for the log. */
   static final ConcurrentHashMap<String, java.util.concurrent.atomic.LongAdder> WHY = new ConcurrentHashMap<>();

   private static void why(String reason) {
      WHY.computeIfAbsent(reason, k -> new java.util.concurrent.atomic.LongAdder()).increment();
   }

   private static double pick(long r, int n, double from, double to) {
      return from + (to - from) * ArchNoise.unit(r, n, 0);
   }

   private Isle plan(int gx, int gz) {
      long s = ArchNoise.hash(this.seed, gx, gz);
      double sort = ArchNoise.unit(s, 2, 0);
      Isle.Kind kind = this.lake ? sort < 0.4 ? Isle.Kind.SKERRY : sort < 0.6 ? Isle.Kind.ROCK : Isle.Kind.LOW : sort < 0.24 ? Isle.Kind.SKERRY : sort < 0.52 ? Isle.Kind.ROCK : sort < 0.76 ? Isle.Kind.PEAK : sort < 0.89 ? Isle.Kind.LOW : Isle.Kind.GREAT;
      if (ArchNoise.unit(s, 1, 0) >= this.chance * (kind == Isle.Kind.SKERRY || kind == Isle.Kind.ROCK ? this.stacks : this.islands)) {
         return null;
      }
      double a = switch (kind) {
         case SKERRY -> pick(s, 3, 26.0, 60.0);
         case ROCK -> pick(s, 3, 13.0, 27.0);
         case PEAK -> pick(s, 3, 32.0, 74.0);
         case LOW -> pick(s, 3, 40.0, 105.0) * (this.lake ? 0.5 : 1.0);
         case GREAT -> pick(s, 3, 100.0, 165.0);
         case ISLET -> throw new IllegalStateException();
      };
      double b = a * (kind == Isle.Kind.ROCK ? pick(s, 4, 0.7, 1.0) : pick(s, 4, 0.5, 0.9)), turn = Math.PI * ArchNoise.unit(s, 5, 0);
      double high = switch (kind) {
         case SKERRY -> 0.0;
         case ROCK -> pick(s, 6, 13.0, 27.0);
         case PEAK -> a * pick(s, 6, 0.5, 0.85);
         case LOW -> pick(s, 6, 5.0, 14.0);
         case GREAT -> pick(s, 6, 26.0, 58.0);
         case ISLET -> throw new IllegalStateException();
      };
      double room = 1.35 * a + 30.0;
      for (int k = 0; k < 12; k++) {
         long r = ArchNoise.hash(s, 40 + k, 3);
         double x = gx * GRID + pick(r, 1, Math.min(room, 0.45 * GRID), GRID - Math.min(room, 0.45 * GRID)), z = gz * GRID + pick(r, 2, Math.min(room, 0.45 * GRID), GRID - Math.min(room, 0.45 * GRID));
         float off = -this.shore.distance(x, z);
         // (off a coast: the open sea far out stays open)
         if (off < room + 24.0 || off > 300.0F) {
            why(off > 300.0F ? "far out" : off < 0.0F ? "on land" : "near the shore");
            continue;
         }
         if (!this.free(x, z, room)) {
            why("not free, off " + 50 * Math.round(off / 50.0F) + " depth " + 10 * Math.round(this.land.at(x, z) / 10.0F));
            continue;
         }
         double[] o = this.outward(x, z);
         double ox = o[0], oz = o[1];
         // its cliffs mostly look out to sea
         double way = Math.atan2(oz, ox) + pick(r, 3, -1.1, 1.1);
         int[] root = this.rootOf(x, z, off, o);
         if (root == null) {
            continue;
         }
         int rx = root[0], rz = root[1];
         Isle i = new Isle(kind, s, (int) Math.round(x), (int) Math.round(z), a, b, turn, high, way, this.rocks(s, kind, x, z, a, b, way), rx, rz);
         double arch = kind == Isle.Kind.ROCK ? 0.3 : kind == Isle.Kind.PEAK ? 0.25 : kind == Isle.Kind.GREAT ? 0.25 : 0.0;
         arch = this.lake ? 0.0 : arch;
         if (ArchNoise.unit(s, 7, 0) < arch) {
            i.arch = this.arch(s, i);
         }
         return i;
      }
      return null;
   }

   /** The way out to sea at a place (not of length 1: with that length third). */
   private double[] outward(double x, double z) {
      double e = 24.0, ox = this.shore.distance(x - e, z) - this.shore.distance(x + e, z), oz = this.shore.distance(x, z - e) - this.shore.distance(x, z + e);
      return new double[] {ox, oz, Math.max(1.0E-3, Math.hypot(ox, oz))};
   }

   /** Dry land of the coast a place lies so far off, straight in from it; null where none is found. */
   private int[] rootOf(double x, double z, float off, double[] o) {
      int rx = (int) Math.round(x - o[0] / o[2] * (off + 20.0)), rz = (int) Math.round(z - o[1] / o[2] * (off + 20.0));
      for (int q = 0; q < 8 && this.land.at(rx, rz) <= 0.5F; q++) {
         rx = (int) Math.round(rx - 12.0 * o[0] / o[2]);
         rz = (int) Math.round(rz - 12.0 * o[1] / o[2]);
      }
      return this.land.at(rx, rz) <= 0.5F ? null : new int[] {rx, rz};
   }

   /** How often a square of sea has a little wooded islet, whatever else is in it. */
   static final double ISLETS = 0.36;

   /** The little wooded one of a square, near a coast, clear of the other (beside), or null. */
   private Isle islet(int gx, int gz, Isle beside) {
      long s = ArchNoise.hash(this.seed ^ 0x6E07EL, gx, gz);
      if (ArchNoise.unit(s, 1, 0) >= ISLETS * (this.lake ? 0.4 : 1.0) * this.islands) {
         return null;
      }
      double a = pick(s, 3, 9.0, 18.0), b = a * pick(s, 4, 0.72, 1.0), room = 1.35 * a + 30.0;
      for (int k = 0; k < 12; k++) {
         long r = ArchNoise.hash(s, 40 + k, 3);
         double x = gx * GRID + pick(r, 1, room, GRID - room), z = gz * GRID + pick(r, 2, room, GRID - room);
         float off = -this.shore.distance(x, z);
         if (off < room + 6.0 || off > 170.0F || beside != null && Math.hypot(x - beside.x, z - beside.z) < 1.5 * Math.max(beside.a, beside.b) + room + 20.0 || !this.free(x, z, room)) {
            continue;
         }
         double[] o = this.outward(x, z);
         int[] root = this.rootOf(x, z, off, o);
         if (root == null) {
            continue;
         }
         double way = Math.atan2(o[1], o[0]) + pick(r, 3, -1.1, 1.1);
         return new Isle(Isle.Kind.ISLET, s, (int) Math.round(x), (int) Math.round(z), a, b, Math.PI * ArchNoise.unit(s, 5, 0), Math.min(pick(s, 6, 6.5, 13.0), 0.95 * b), way, this.rocks(s, Isle.Kind.ISLET, x, z, a, b, way), root[0], root[1]);
      }
      return null;
   }

   /** Open sea all round, no deeper than one can stand in, nothing else there. */
   private boolean free(double x, double z, double far) {
      for (int k = 0; k < 17; k++) {
         double d = k == 0 ? 0.0 : k < 9 ? far : 0.55 * far, t = k * Math.PI / 4.0, px = x + d * Math.cos(t), pz = z + d * Math.sin(t);
         float h = this.land.at(px, pz);
         if (h > -1.0F || h < -DEEPEST || this.taken.at(px, pz)) {
            return false;
         }
      }
      return true;
   }

   /** The small rocks by it: a skerry is nothing else, the others have a few off their cliffs. */
   private Isle.Rock[] rocks(long s, Isle.Kind kind, double x, double z, double a, double b, double way) {
      boolean skerry = kind == Isle.Kind.SKERRY;
      int n = skerry ? (int) pick(s, 8, 5.0, 14.0) : (int) pick(s, 8, 0.0, kind == Isle.Kind.LOW ? 2.0 : 5.5);
      List<Isle.Rock> out = new ArrayList<>();
      for (int k = 0; k < n; k++) {
         long r = ArchNoise.hash(s, 200 + k, 5);
         double size = ArchNoise.unit(r, 1, 0) < 0.6 ? pick(r, 2, 2.2, 5.0) : pick(r, 2, 5.0, 11.0);
         double t = skerry ? 2.0 * Math.PI * ArchNoise.unit(r, 3, 0) : way + pick(r, 3, -1.2, 1.2), d = skerry ? a * Math.sqrt(ArchNoise.unit(r, 4, 0)) : 1.2 * a + size + pick(r, 4, 4.0, 20.0);
         // (as broad as high at least: rocks, no posts)
         out.add(new Isle.Rock(x + d * Math.cos(t), z + (skerry ? 0.55 : 1.0) * d * Math.sin(t), size, Math.min(1.15 * size, pick(r, 5, 0.25, 1.15) * size + 0.6), r));
      }
      return out.toArray(new Isle.Rock[0]);
   }

   /** The arch at the end of a spur off its cliffs: a lopsided one as often as an upright one; null where it does not suit. */
   private Headland arch(long s, Isle i) {
      double cos = Math.cos(i.way), sin = Math.sin(i.way), out = 0.0;
      while (out < 2.0 * i.a && i.in(i.x + out * cos, i.z + out * sin) > 2.5) {
         out += 1.0;
      }
      double ox = i.x + out * cos, oz = i.z + out * sin, back = Math.min(9.0, 0.4 * out);
      float land = (float) i.height(ox - back * cos, oz - back * sin);
      // now and then a high one has worn through into one great arch, a broad leg out in the sea
      boolean great = land > GREAT_FROM && ArchNoise.unit(s, 12, 0) < GREAT_SHARE;
      float H = Math.min(great ? 52.0F : 34.0F, land);
      if (H < 12.0F) {
         return null;
      }
      Headland made = null;
      for (int k = 0; k < 6 && made == null; k++) {
         long own = ArchNoise.hash(s, 300 + k, 9);
         boolean leaning = Headland.leans(own, true), big = great && k < 4 && !leaning;
         if (great && k < 4 && leaning) {
            continue;
         }
         double slant = Headland.slant(own, true), w = big ? Math.max(9.0, pick(own, 1, 0.3, 0.42) * H) : Math.max(5.5, Math.min(11.0, 3.0 + pick(own, 1, 0.16, 0.26) * H)), share = big ? pick(own, 2, 0.62, 0.74) : pick(own, 2, 0.5, 0.72);
         double half = 0.5 * Math.max(7.0, share * H * (big ? pick(own, 3, 1.7, 2.4) : pick(own, 3, 0.8, 1.35)));
         for (int less = 0; less < 4 && made == null; less++, half *= big ? 0.93 : 0.82) {
            double at = 4.0 + half, length = at + half + 5.5 + (big ? 0.3 : 0.13) * H + Math.max(0.0, 0.7 * slant * share * H);
            double left = w * pick(own, 4, 0.85, 1.25), right = w * pick(own, 5, 0.85, 1.25), bend = pick(own, 6, -0.15, 0.15), fall = pick(own, 7, 0.0, 0.22), steep = Math.max(3.2, 1.5 * H / Math.min(left, right));
            float top = H;
            Headland.Raw raw = (x, z) -> top + 1.2F * (float) ArchNoise.noise(own, x / 17.0, z / 17.0, 0.3);
            Headland plain = new Headland(Headland.Kind.ARCH, this.seaY, raw, ox, oz, i.way, H, length, left, right, bend, fall, steep, own, new Headland.Opening[0], new Headland.Stack[0], null, 0.8 * length, 0.0, i);
            int sill = this.seaY - (int) Math.round(pick(own, 8, 1.5, 4.0));
            double low = leaning ? pick(own, 9, 0.08, 0.2) : pick(own, 9, 0.25, 0.5), lean = pick(own, 10, -0.2, 0.2);
            int[] mid = plain.at(at, 0.0);
            double over = plain.height(mid[0], mid[1]);
            int most = plain.apexUnder(at, half, sill, low, lean, slant, sill + (int) (share * over), (x, z) -> this.seaY + (int) Math.round(plain.height(x, z)));
            double rise = Math.min(share * over, most - this.seaY - 1.0);
            if (rise < Headland.MIN_RISE + 1.0 || rise < 0.5 * share * over) {
               continue;
            }
            // (its outer leg stands broad in the sea)
            int[] leg = plain.at(at + half + 0.45 * (length - at - half), 0.0);
            if (plain.height(leg[0], leg[1]) < 0.35 * H) {
               continue;
            }
            int apex = (int) Math.round(this.seaY + rise);
            Headland.Opening o = new Headland.Opening(at, half, sill, sill + (int) Math.round((apex - sill) * low), apex, lean, 0, 0.0);
            made = new Headland(Headland.Kind.ARCH, this.seaY, raw, ox, oz, i.way, H, length, left, right, bend, fall, steep, own, new Headland.Opening[] {o}, new Headland.Stack[0], null, at, 0.0, i);
         }
      }
      return made;
   }
}
