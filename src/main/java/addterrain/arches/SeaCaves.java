package addterrain.arches;

import addterrain.stack.CoastCliffs;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where a world's cliff coasts have sea caves: planned square by square from the seed and the cliffs, in the sheer tall faces only and
 * clear of the headlands; some squares have one, most none.
 */
public final class SeaCaves {
   public static final int GRID = 144;
   /** How far a cave reaches from the square it was drawn for. */
   static final int REACH = 120;
   static final double CHANCE = 0.8;
   /** How far apart two mouths are at least. */
   static final double APART = 70.0;
   private static final SeaCave[] NONE = new SeaCave[0];

   /** The land (blocks over the sea) as the cliffs left it. */
   public interface Land {
      float at(double x, double z);
   }

   /** What else takes a place. */
   public interface Taken {
      boolean at(double x, double z);
   }

   private final long seed;
   private final int seaY;
   /** The world's sliders: how many there are, and how big (1: as they come). */
   private final double many, size;
   /** How far apart two mouths are at least here (nearer where many are wanted), and how far a cave here reaches from its square. */
   private final double apart;
   private final int reach;
   private final CoastCliffs cliffs;
   private final ArchFill.Sea sea;
   private final Land land;
   private final Taken taken;
   private final ConcurrentHashMap<Long, SeaCave[]> squares = new ConcurrentHashMap<>(), drawn = new ConcurrentHashMap<>();

   public SeaCaves(long seed, int seaY, CoastCliffs cliffs, ArchFill.Sea sea, Land land, Taken taken) {
      this(seed, seaY, cliffs, sea, land, taken, 1.0, 1.0);
   }

   /** With the world's sliders: how many there are (1: as they come, 0: none) and how big they are (1: as they come). */
   public SeaCaves(long seed, int seaY, CoastCliffs cliffs, ArchFill.Sea sea, Land land, Taken taken, double many, double size) {
      this.seed = seed ^ 0x5EACA7EL;
      this.seaY = seaY;
      this.cliffs = cliffs;
      this.sea = sea;
      this.land = land;
      this.taken = taken;
      this.many = many;
      this.size = size;
      this.apart = many > 1.0 ? APART - 12.0 * (many - 1.0) : APART;
      this.reach = size > 1.0 ? REACH + 24 : REACH;
   }

   public void clear() {
      this.squares.clear();
      this.drawn.clear();
   }

   /** Those that reach into a box of blocks. */
   public SeaCave[] near(int x0, int z0, int x1, int z1) {
      List<SeaCave> found = null;
      for (int gz = Math.floorDiv(z0 - this.reach, GRID); gz <= Math.floorDiv(z1 + this.reach, GRID); gz++) {
         for (int gx = Math.floorDiv(x0 - this.reach, GRID); gx <= Math.floorDiv(x1 + this.reach, GRID); gx++) {
            for (SeaCave c : this.square(gx, gz)) {
               if (c.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(c);
               }
            }
         }
      }
      return found == null ? NONE : found.toArray(NONE);
   }

   public SeaCave[] square(int gx, int gz) {
      long key = addterrain.stack.Keys.of(gx, gz);
      SeaCave[] made = this.squares.get(key);
      if (made != null) {
         return made;
      }
      made = this.drawn(gx, gz);
      long mine = ArchNoise.hash(this.seed, gx, gz);
      for (int k = 0; k < 9 && made.length > 0; k++) {
         int ox = gx + k % 3 - 1, oz = gz + k / 3 - 1;
         if (k != 4 && ArchNoise.hash(this.seed, ox, oz) < mine) {
            // of two too near the square drawn first keeps its own
            made = this.clear(made, this.drawn(ox, oz));
         }
      }
      if (this.squares.size() > 1 << 16) {
         this.squares.clear();
      }
      SeaCave[] was = this.squares.putIfAbsent(key, made);
      return was != null ? was : made;
   }

   /** Those of some that lie far enough from all of others. */
   private SeaCave[] clear(SeaCave[] some, SeaCave[] others) {
      List<SeaCave> left = new ArrayList<>(some.length);
      for (SeaCave c : some) {
         boolean clear = true;
         for (SeaCave o : others) {
            clear &= Math.hypot(o.ox - c.ox, o.oz - c.oz) >= this.apart;
         }
         if (clear) {
            left.add(c);
         }
      }
      return left.size() == some.length ? some : left.toArray(NONE);
   }

   /** The caves drawn for a square on its own, if any: one, or where the slider asks for more than every square can give up to three, the others in lower and less sheer faces too. */
   private SeaCave[] drawn(int gx, int gz) {
      long key = addterrain.stack.Keys.of(gx, gz);
      SeaCave[] made = this.drawn.get(key);
      if (made != null) {
         return made;
      }
      made = NONE;
      long s = ArchNoise.hash(this.seed, gx, gz);
      for (int k = 0; k < CHANCE * this.many; k++) {
         made = with(made, this.plan(k == 0 ? s : ArchNoise.hash(s, 900 + k, 11), CHANCE * this.many - k, k > 0 ? Faces.MORE : Faces.TALL, gx, gz, made));
      }
      // and low wide ones, in low cliffs too
      made = with(made, this.plan(ArchNoise.hash(s, 950, 11), LOWS * this.many, Faces.LOW, gx, gz, made));
      if (this.drawn.size() > 1 << 16) {
         this.drawn.clear();
      }
      SeaCave[] was = this.drawn.putIfAbsent(key, made);
      return was != null ? was : made;
   }

   private static SeaCave[] with(SeaCave[] some, SeaCave c) {
      if (c == null) {
         return some;
      }
      SeaCave[] all = java.util.Arrays.copyOf(some, some.length + 1);
      all[some.length] = c;
      return all;
   }

   /** The chance of a square's low wide cave. */
   private static final double LOWS = 0.4;

   /** Which faces a cave is looked for in: how sheer and how high they must be, and how high the land right behind. */
   private enum Faces {
      TALL(0.55, 17.0, 15.0), MORE(0.35, 14.0, 13.0), LOW(0.3, CoastCliffs.LEAST, 11.0);

      final double sheer, high, land;

      Faces(double sheer, double high, double land) {
         this.sheer = sheer;
         this.high = high;
         this.land = land;
      }
   }

   private static double pick(long r, int n, double from, double to) {
      return from + (to - from) * ArchNoise.unit(r, n, 0);
   }

   private SeaCave plan(long s, double chance, Faces faces, int gx, int gz, SeaCave[] before) {
      if (ArchNoise.unit(s, 1, 0) >= chance) {
         return null;
      }
      int n = 6, step = GRID / n;
      List<long[]> places = new ArrayList<>();
      for (int k = 0; k < n * n; k++) {
         int x = gx * GRID + k % n * step + step / 2, z = gz * GRID + k / n * step + step / 2;
         places.add(new long[] {ArchNoise.hash(s, x, z), x, z});
      }
      places.sort((p, q) -> Long.compare(p[0], q[0]));
      for (long[] place : places) {
         double x = place[1], z = place[2];
         CoastCliffs.Place p = this.sea.at(x, z);
         if (p == null || Math.abs(p.edge()) > 28.0 || p.sheer() < faces.sheer || p.high() < faces.high) {
            continue;
         }
         // to the cliff's edge, and the way in from it
         double dx = 0.0, dz = 0.0;
         boolean there = false;
         for (int k = 0; k < 6 && p != null; k++) {
            CoastCliffs.Place e = this.sea.at(x + 5.0, z), w = this.sea.at(x - 5.0, z), o = this.sea.at(x, z + 5.0), q = this.sea.at(x, z - 5.0);
            if (e == null || w == null || o == null || q == null) {
               break;
            }
            double ax = w.edge() - e.edge(), az = q.edge() - o.edge(), l = Math.hypot(ax, az);
            if (l < 4.0) {
               break;
            }
            dx = ax / l;
            dz = az / l;
            if (Math.abs(p.edge()) < 1.0) {
               there = true;
               break;
            }
            x += dx * p.edge();
            z += dz * p.edge();
            p = this.sea.at(x, z);
         }
         if (!there) {
            continue;
         }
         SeaCave made = this.cave(ArchNoise.hash(s, 7, (int) place[0]), x, z, dx, dz, faces);
         if (made != null && this.clear(new SeaCave[] {made}, before).length > 0) {
            return made;
         }
      }
      return null;
   }

   private SeaCave cave(long r, double x, double z, double dx, double dz, Faces faces) {
      double low = Double.MAX_VALUE;
      for (double u = 8.0; u <= 20.0; u += 4.0) {
         low = Math.min(low, this.land.at(x + dx * u, z + dz * u));
      }
      if (low < faces.land) {
         return null;
      }
      double sort = ArchNoise.unit(r, 1, 0), most = Math.min(low, 60.0);
      SeaCave.Kind kind = faces == Faces.LOW ? SeaCave.Kind.LOW : sort < 0.14 ? SeaCave.Kind.CRACK : sort < 0.24 ? SeaCave.Kind.VAULT : sort < 0.35 ? SeaCave.Kind.SLOT : sort < 0.49 ? SeaCave.Kind.JAGGED
         : sort < 0.56 ? SeaCave.Kind.NOOK : sort < 0.79 ? SeaCave.Kind.HALL : sort < 0.89 ? SeaCave.Kind.LONG : SeaCave.Kind.SLIT;
      double tall = switch (kind) {
         case CRACK -> most * pick(r, 2, 0.4, 0.7);
         case VAULT -> most * pick(r, 2, 0.28, 0.45);
         case SLOT -> pick(r, 2, 3.2, 6.5);
         case JAGGED -> most * pick(r, 2, 0.3, 0.6);
         case NOOK -> pick(r, 2, 3.0, 5.8);
         case HALL -> most * pick(r, 2, 0.5, 0.72);
         case LONG -> Math.min(16.0, most * pick(r, 2, 0.2, 0.4));
         // (some stay as low as they begin, some open into a room)
         case SLIT -> ArchNoise.unit(r, 6, 0) < 0.4 ? pick(r, 2, 2.0, 3.5) : pick(r, 2, 6.0, 12.0);
         // (about three high over the water and ten wide: the user, world 69)
         case LOW -> pick(r, 2, 3.4, 5.4);
      };
      tall = Math.min(low - 7.0, tall);
      double half = switch (kind) {
         case CRACK -> tall * pick(r, 3, 0.13, 0.22);
         case VAULT -> tall * pick(r, 3, 0.4, 0.75);
         case SLOT -> pick(r, 3, 8.0, 15.0);
         case JAGGED -> tall * pick(r, 3, 0.35, 0.8);
         case NOOK -> pick(r, 3, 2.2, 5.0);
         case HALL -> tall * pick(r, 3, 0.45, 0.65);
         case LONG -> tall * pick(r, 3, 0.35, 0.55);
         case SLIT -> pick(r, 3, 3.5, 9.0);
         case LOW -> pick(r, 3, 4.6, 8.0);
      };
      half = Math.max(1.8, Math.min(kind == SeaCave.Kind.HALL ? 19.0 : 15.0, half));
      double depth = switch (kind) {
         case NOOK -> pick(r, 4, 6.0, 12.0);
         case SLOT -> pick(r, 4, 10.0, 26.0);
         case LONG -> pick(r, 4, 38.0, 58.0);
         case SLIT -> pick(r, 4, 12.0, 34.0);
         case LOW -> pick(r, 4, 9.0, 24.0);
         default -> Math.min(56.0, Math.max(10.0, 2.2 * half + pick(r, 4, 0.5, 1.6) * tall));
      };
      // the slider: where one so big finds no room in its cliff one only broader and deeper is tried, then smaller ones, down to what it would be without
      for (double by = this.size; by > 1.0; by = by > 1.3 ? 0.5 * (1.0 + by) : 1.0) {
         double wide = sized(by, half, (kind == SeaCave.Kind.HALL ? 19.0 : 15.0) * Math.sqrt(by), 1.8), far = sized(by, depth, 58.0, 6.0);
         if (!this.faces(x, z, dx, dz, wide)) {
            continue;
         }
         SeaCave made = this.cave(kind, r, x, z, dx, dz, sized(by, tall, Math.min(low - 7.0, 0.78 * most), 3.0), wide, far, 0.3);
         made = made != null ? made : this.cave(kind, r, x, z, dx, dz, tall, wide, far, 0.0);
         if (made != null) {
            return made;
         }
      }
      double by = Math.min(1.0, this.size);
      return this.cave(kind, r, x, z, dx, dz, sized(by, tall, tall, 4.0), sized(by, half, half, 1.8), sized(by, depth, depth, 6.0), 0.0);
   }

   /** Whether the cliff runs straight enough before a mouth so wide: no land stands out beside its middle, that it would cut away. */
   private boolean faces(double x, double z, double dx, double dz, double half) {
      for (int k = -4; k <= 4; k++) {
         double v = 0.25 * k * half;
         for (double u = -11.0; u <= 1.0; u += 4.0) {
            CoastCliffs.Place p = this.sea.at(x + u * dx - v * dz, z + u * dz + v * dx);
            if (p == null || p.edge() < -7.5) {
               return false;
            }
         }
      }
      return true;
   }

   /** A size so many times as great: no bigger than most and no smaller than least, unless it was. */
   private static double sized(double by, double v, double most, double least) {
      return by > 1.0 ? Math.max(v, Math.min(most, by * v)) : by < 1.0 ? Math.min(v, Math.max(least, by * v)) : v;
   }

   /** One of a kind and size at a cliff's edge (x, z), if there is room for it, the land over it higher than it must be by this share of its height (spare). */
   private SeaCave cave(SeaCave.Kind kind, long r, double x, double z, double dx, double dz, double tall, double half, double depth, double spare) {
      // open before it, no headland's land there
      for (double u = 4.0; u <= 28.0; u += 6.0) {
         if (this.land.at(x - dx * u, z - dz * u) > 5.0F || this.taken.at(x - dx * u, z - dz * u)) {
            return null;
         }
      }
      if (this.taken.at(x + dx * 10.0, z + dz * 10.0)) {
         return null;
      }
      CoastCliffs.Place out = this.sea.at(x - dx * 5.0, z - dz * 5.0);
      if (out == null) {
         return null;
      }
      double floor = Math.max(-3.5, Math.min(3.0, this.cliffs.floor(out, x - dx * 5.0, z - dz * 5.0)));
      if (kind == SeaCave.Kind.SLIT || kind == SeaCave.Kind.LOW) {
         // (at the water's own level at the lowest: farther down nobody would see it)
         floor = Math.max(-1.0, floor);
      }
      // the way it was meant to run, else turned the other way or less: wherever the land over it stays high enough
      SeaCave.Way way = way(r, depth, half);
      for (int k = 0; k < 6; k++) {
         double turn = k == 0 ? 1.0 : k == 1 ? -1.0 : k == 2 ? 0.5 : k == 3 ? -0.5 : 0.0, rise = k < 2 ? 1.0 : k < 4 ? 0.5 : k == 4 ? Math.min(1.0, -way.climb()) : 0.0;
         SeaCave made = new SeaCave(kind, r, this.seaY, x, z, dx, dz, depth, half, tall, floor,
            k == 5 ? SeaCave.Way.STRAIGHT : new SeaCave.Way(turn * way.bend(), way.from(), turn * way.wind(), way.climb() < 0.0 ? way.climb() : Math.max(0.0, rise) * way.climb(), way.sag()));
         if (this.covered(made, spare)) {
            return made;
         }
      }
      return null;
   }

   /** How a cave would run in: some nearly straight, most of the longer ones turning or winding, some climbing or sinking. */
   private static SeaCave.Way way(long r, double depth, double half) {
      double side = ArchNoise.unit(r, 30, 0) < 0.5 ? -1.0 : 1.0;
      if (depth < 14.0) {
         return new SeaCave.Way(side * pick(r, 5, 0.0, 0.3) * depth, 0.0, 0.0, 0.0, 0.0);
      }
      double bend = pick(r, 5, 0.0, 0.25) * depth, from = 0.0, wind = 0.0;
      if (ArchNoise.unit(r, 31, 0) < 0.68) {
         // (never tighter than it is wide)
         from = pick(r, 32, 0.1, 0.35);
         bend = Math.min(pick(r, 5, 0.4, 0.9) * depth, Math.pow(depth * (1.0 - from), 2.0) / (2.3 * half));
      }
      if (depth > 20.0 && ArchNoise.unit(r, 33, 0) < 0.45) {
         wind = pick(r, 34, 0.5, 1.0) * Math.min(0.14 * depth, depth * depth / (50.0 * half)) * (ArchNoise.unit(r, 35, 0) < 0.5 ? -1.0 : 1.0);
      }
      // (the sea wears them at its own level: none climbs far, world 67, 101798 66 21603)
      double up = ArchNoise.unit(r, 36, 0), climb = up < 0.3 ? Math.min(4.0, pick(r, 37, 0.07, 0.14) * depth) : up < 0.44 ? -pick(r, 37, 2.0, 3.6) : 0.0;
      return new SeaCave.Way(side * bend, from, wind, climb, depth > 20.0 && climb >= 0.0 ? pick(r, 38, -1.6, 1.2) : 0.0);
   }

   /** Whether the land over a cave stays high enough the whole way in, and no headland takes its place. */
   private boolean covered(SeaCave c, double spare) {
      for (double u = 6.0; u <= c.depth + 6.0; u += 4.0) {
         double t = Math.min(1.0, u / c.depth), over = c.floor + c.lift(t) + (1.0 + spare) * c.high(t) + 6.0;
         for (int side = -1; side <= 1; side++) {
            int[] p = c.at(Math.min(u, c.depth), side * 0.95 * c.side(t));
            if (this.land.at(p[0], p[1]) < over || side == 0 && u > 8.0 && this.taken.at(p[0], p[1])) {
               return false;
            }
         }
      }
      return true;
   }
}
