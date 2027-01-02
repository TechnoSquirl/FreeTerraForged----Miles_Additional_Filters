package addterrain.stack;

import addterrain.arches.ArchNoise;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Low shelves of rock the sea has worn at the foot of rocky shores, a block or two out of the water, ragged and cut by channels the surf
 * runs in, with pools where the tide stands: hollows drawn out along the joints of the rock, no two alike. The pools reach under the
 * sea's level and are closed all round, so the sea's own water fills them and none can run out. On most a few jagged rocks are left
 * standing, or one bigger one. Planned square by square along shallow rocky coasts, under cliffs and steep land: that is what they are
 * worn out of; before flat land they are very rare.
 */
public final class TidePools {
   public static final int GRID = 96;
   /** How far a platform reaches from its middle (blocks). */
   static final int REACH = 90;
   private static final double CHANCE = 0.48, FLAT = 0.05;
   /** How far past its edge a platform runs out under the water (blocks). */
   private static final double FOOT = 36.0;
   /** The land (blocks over the sea) without the platforms. */
   interface Land {
      float at(double x, double z);
   }

   /** A measure of a place: how far in from the shore it lies, how sandy its shore is. */
   interface Measure {
      double at(double x, double z);
   }

   /** What else takes a place. */
   interface Taken {
      boolean at(double x, double z);
   }

   /** A rock left standing on one: its middle, half widths, turn and height over the platform. */
   public record Rock(int x, int z, double a, double b, double turn, double high, long seed) {
      /** How high it stands over the platform at a place (0 beside it): broken beds leaning to one side. */
      double over(double px, double pz) {
         double dx = px - this.x, dz = pz - this.z;
         if (Math.abs(dx) + Math.abs(dz) > 3.0 * this.a) {
            return 0.0;
         }
         double c = Math.cos(this.turn), s = Math.sin(this.turn), p = (dx * c + dz * s) / this.a, q = (dz * c - dx * s) / this.b, r = Math.hypot(p, q), about = Math.max(1.0E-6, r);
         r /= 1.0 + 0.34 * ArchNoise.noise(this.seed, 1.4 * p / about, 1.4 * q / about, 0.3) + 0.2 * ArchNoise.noise(this.seed + 1, px / 2.7, pz / 2.7, 0.5);
         if (r >= 1.0) {
            return 0.0;
         }
         double up = this.high * (1.0 - Math.pow(r, 2.4)) * (0.78 + 0.34 * p) + 2.2 * ArchNoise.noise(this.seed + 2, px / 2.5, pz / 2.5, 0.2) + 1.6 * ArchNoise.noise(this.seed + 3, p * this.a / 1.9, q * this.b / 7.0, 0.7);
         return Math.max(0.0, Math.min(this.high + 0.6, up));
      }
   }

   /** One platform: its middle, the way inland (cos, sin), half its length along the shore and its breadth, the way its joints run, how many blocks of pool it has, how high the land behind it stands, its rocks. */
   public record Platform(int x, int z, double cos, double sin, double length, double breadth, long seed, double joint, int water, double high, Rock[] rocks) {
      private double along(double px, double pz) {
         return -(px - this.x) * this.sin + (pz - this.z) * this.cos;
      }

      private double across(double px, double pz) {
         return (px - this.x) * this.cos + (pz - this.z) * this.sin;
      }

      /** How far inside its edge a place lies (about blocks; below 0 outside): a bent oval, cut by channels from the sea's side. */
      private double inside(double px, double pz) {
         double a = this.along(px, pz) + 9.0 * ArchNoise.noise(this.seed + 11, px / 31.0, pz / 31.0, 0.6), b = this.across(px, pz) + 9.0 * ArchNoise.noise(this.seed + 12, px / 31.0, pz / 31.0, 0.1);
         // (ragged at its edge, smoother and smoother out under the water)
         double ragged = ArchNoise.smoothstep(-28.0, 0.0, in(a / this.length, b / this.breadth, Math.hypot(a, b), this.breadth));
         a += ragged * (9.0 * ArchNoise.noise(this.seed + 1, px / 14.0, pz / 14.0, 0.3) + 4.0 * ArchNoise.noise(this.seed + 2, px / 5.0, pz / 5.0, 0.6));
         b += ragged * (9.0 * ArchNoise.noise(this.seed + 6, px / 14.0, pz / 14.0, 0.7) + 4.0 * ArchNoise.noise(this.seed + 7, px / 5.0, pz / 5.0, 0.2));
         double in = in(a / this.length, b / this.breadth, Math.hypot(a, b), this.breadth);
         if (in <= -4.0) {
            return in;
         }
         double channel = (Math.abs(ArchNoise.noise(this.seed + 8, px / 13.0, pz / 13.0, 0.5)) - 0.035) * 14.0 + Math.max(0.0, b + 0.1 * this.breadth);
         return Math.min(in, channel);
      }

      private static double in(double a, double b, double far, double breadth) {
         double r = Math.hypot(a, b);
         return r > 1.0 ? -far * (1.0 - 1.0 / r) : (1.0 - r) * breadth;
      }

      /** Its rock's height at a place, pools left out. */
      double rock(double px, double pz) {
         double in = this.inside(px, pz);
         if (in <= -FOOT) {
            return Double.NEGATIVE_INFINITY;
         }
         if (in < 0.0) {
            // (worn off far out and gently here, short and steep there)
            double steep = Math.max(0.25, 0.7 + 0.75 * ArchNoise.noise(this.seed + 4, px / 30.0, pz / 30.0, 0.2));
            double rough = Math.min(1.0, -in / 3.0) * 1.1 * ArchNoise.noise(this.seed + 13, px / 6.0, pz / 6.0, 0.2);
            return this.level(px, pz) * ArchNoise.smoothstep(-9.0, 0.0, in) + in * steep - 0.008 * in * in + rough;
         }
         return Math.min(8.4, this.level(px, pz) + this.stands(px, pz));
      }

      /** Its worn top: beds broken off along the joints, higher toward the land. */
      private double level(double px, double pz) {
         double c = Math.cos(this.joint), s = Math.sin(this.joint), u = px * c + pz * s, v = pz * c - px * s;
         double beds = Math.max(0.0, ArchNoise.noise(this.seed + 14, u / 12.0, v / 3.4, 0.4) - 0.08);
         double top = 1.4 + 0.5 * Math.max(-1.0, Math.min(1.0, this.across(px, pz) / this.breadth)) + 1.2 * ArchNoise.noise(this.seed + 3, px / 9.0, pz / 9.0, 0.4) + 0.9 * ArchNoise.noise(this.seed + 9, px / 3.0, pz / 3.0, 0.4) + 4.2 * beds;
         return Math.max(0.8, Math.min(4.2, top));
      }

      /** How high a rock stands on it at a place. */
      private double stands(double px, double pz) {
         double most = 0.0;
         for (Rock r : this.rocks) {
            most = Math.max(most, r.over(px, pz));
         }
         return most;
      }

      /** How deep the floor of a pool lies at a place (blocks over the sea), NaN where none is. */
      private double floor(double px, double pz) {
         // (drawn out along the joints)
         double c = Math.cos(this.joint), s = Math.sin(this.joint), u = (px * c + pz * s) / 23.0, v = (pz * c - px * s) / 12.5;
         double low = ArchNoise.noise(this.seed + 5, u, v, 0.8) + 0.36 * ArchNoise.noise(this.seed + 10, 2.6 * u, 2.6 * v, 0.1) - 0.1;
         if (low <= 0.0) {
            return Double.NaN;
         }
         double in = this.inside(px, pz);
         low -= 0.12 * Math.max(0.0, 4.5 - in);
         return low <= 0.0 || in < 2.3 || this.stands(px, pz) > 0.3 ? Double.NaN : -0.8 - Math.min(3.2, 8.0 * low);
      }

      /** Whether one of its own pools lies at a place. */
      boolean holds(double px, double pz) {
         return !Double.isNaN(this.floor(px, pz));
      }

      boolean in(double px, double pz) {
         return Math.abs(px - this.x) <= REACH && Math.abs(pz - this.z) <= REACH;
      }

      @Override
      public String toString() {
         return "tide pools at " + this.x + " " + this.z + ", " + this.water + " blocks of them";
      }
   }

   private static final Object NONE = new Object();
   private final long seed;
   private final Land land;
   private final Measure shore, sandy;
   private final Taken taken;
   private final ConcurrentHashMap<Long, Object> squares = new ConcurrentHashMap<>();

   TidePools(long seed, Land land, Measure shore, Measure sandy, Taken taken) {
      this.seed = seed ^ 0x71DE9L;
      this.land = land;
      this.shore = shore;
      this.sandy = sandy;
      this.taken = taken;
   }

   void clear() {
      this.squares.clear();
   }

   /** The platform planned in a square of GRID blocks, or null. */
   public Platform square(int gx, int gz) {
      long key = Keys.of(gx, gz);
      Object made = this.squares.get(key);
      if (made == null) {
         // (planned twice at worst, each time the same)
         Platform p = this.plan(gx, gz);
         made = p == null ? NONE : p;
         this.squares.put(key, made);
      }
      return made == NONE ? null : (Platform) made;
   }

   private Platform plan(int gx, int gz) {
      if (ArchNoise.unit(this.seed, gx, gz) > CHANCE) {
         return null;
      }
      long own = ArchNoise.hash(this.seed + 1, gx, gz);
      for (int k = 0; k < 4; k++) {
         // (its middle stays well inside the square: only the squares a place may lie near are ever looked at)
         double x = (gx + 0.2 + 0.6 * ArchNoise.unit(own, k, 0)) * GRID, z = (gz + 0.2 + 0.6 * ArchNoise.unit(own, k, 1)) * GRID;
         double d = this.shore.at(x, z);
         if (Math.abs(d) > 45.0) {
            continue;
         }
         double e = 6.0, dx = this.shore.at(x + e, z) - this.shore.at(x - e, z), dz = this.shore.at(x, z + e) - this.shore.at(x, z - e), len = Math.hypot(dx, dz);
         if (len < e || this.sandy.at(x, z) > 0.4) {
            continue;
         }
         dx /= len;
         dz /= len;
         // from the sea inland to where the land begins (the cliffs may have been cut back behind the old shore)
         double from = -d - 24.0, at = Double.NaN;
         boolean wet = false;
         for (double t = from; t <= -d + 60.0; t += 3.0) {
            float h = this.land.at(x + t * dx, z + t * dz);
            if (wet && h > 0.6F) {
               at = t;
               break;
            }
            wet |= h < -0.5F;
         }
         if (Double.isNaN(at)) {
            continue;
         }
         double high = this.behind(x + at * dx, z + at * dz, dx, dz);
         if (high < STEEP && ArchNoise.unit(own, 9, 0) > FLAT) {
            continue;
         }
         double length = 19.0 + 18.0 * ArchNoise.unit(own, k, 2), breadth = 13.0 + 10.0 * ArchNoise.unit(own, k, 3), mid = at - 0.55 * breadth;
         int mx = (int) Math.round(x + mid * dx), mz = (int) Math.round(z + mid * dz);
         if (Math.floorDiv(mx, GRID) != gx || Math.floorDiv(mz, GRID) != gz || this.sandy.at(mx, mz) > 0.4 || !this.fits(mx, mz, dx, dz, length, breadth)) {
            continue;
         }
         if (this.sandy.at(mx - 1.3 * length * dz, mz + 1.3 * length * dx) > 0.7 || this.sandy.at(mx + 1.3 * length * dz, mz - 1.3 * length * dx) > 0.7) {
            continue;
         }
         Platform bare = new Platform(mx, mz, dx, dz, length, breadth, own, Math.PI * ArchNoise.unit(own, k, 4), 0, high, NO_ROCKS);
         Platform p = new Platform(mx, mz, dx, dz, length, breadth, own, bare.joint, 0, high, rocks(bare));
         int water = 0;
         int most = (int) Math.ceil(length) + 14;
         for (int j = -most; j <= most; j++) {
            for (int i = -most; i <= most; i++) {
               water += p.holds(mx + i, mz + j) ? 1 : 0;
            }
         }
         if (water < 60) {
            continue;
         }
         return new Platform(mx, mz, dx, dz, length, breadth, own, p.joint, water, high, p.rocks);
      }
      return null;
   }

   private static final Rock[] NO_ROCKS = new Rock[0];
   /** How high land must stand close behind a shore for its platforms (blocks). */
   private static final double STEEP = 9.0;

   /** How high the land stands close behind a place on the shore (blocks): straight inland and to both sides of that. */
   private double behind(double x, double z, double dx, double dz) {
      double most = 0.0;
      for (int k = -1; k <= 1; k++) {
         double c = Math.cos(0.7 * k), s = Math.sin(0.7 * k), ex = dx * c - dz * s, ez = dx * s + dz * c;
         for (double t = 6.0; t <= 30.0; t += 6.0) {
            most = Math.max(most, this.land.at(x + t * ex, z + t * ez));
         }
      }
      return most;
   }

   /** One to three rocks on a platform, or a bigger one, on a few none: where its rock is whole, clear of each other. */
   private static Rock[] rocks(Platform p) {
      double draw = ArchNoise.unit(p.seed, 20, 0);
      if (draw < 0.1) {
         return NO_ROCKS;
      }
      boolean big = draw > 0.62;
      int want = big ? 1 : 1 + (int) (3.0 * ArchNoise.unit(p.seed, 21, 0)), n = 0;
      Rock[] made = new Rock[want];
      for (int k = 0; k < 40 && n < want; k++) {
         double a = (1.6 * ArchNoise.unit(p.seed, 30 + k, 1) - 0.8) * p.length, b = (1.4 * ArchNoise.unit(p.seed, 30 + k, 2) - 0.6) * p.breadth, r = ArchNoise.unit(p.seed, 30 + k, 3), t = ArchNoise.unit(p.seed, 30 + k, 4);
         int x = (int) Math.round(p.x - a * p.sin + b * p.cos), z = (int) Math.round(p.z + a * p.cos + b * p.sin);
         double wide = big ? 6.0 + 2.8 * r : 3.6 + 1.6 * r, high = big ? 4.6 + 2.0 * t : 2.4 + 1.7 * t;
         if (p.inside(x, z) < 0.45 * wide || k < 25 && p.holds(x, z)) {
            continue;
         }
         boolean clear = true;
         for (int i = 0; i < n; i++) {
            clear &= Math.hypot(x - made[i].x, z - made[i].z) > 2.2 * (wide + made[i].a);
         }
         if (clear) {
            made[n++] = new Rock(x, z, wide, wide * (0.74 + 0.2 * ArchNoise.unit(p.seed, 30 + k, 5)), 6.2832 * ArchNoise.unit(p.seed, 30 + k, 6), high, p.seed + 40 + k);
         }
      }
      return n == want ? made : java.util.Arrays.copyOf(made, n);
   }

   /** Whether a platform can lie there: shallow sea under it, no cliff over its middle, nothing else on it. */
   private boolean fits(int x, int z, double dx, double dz, double length, double breadth) {
      for (int i = -2; i <= 2; i++) {
         for (int j = -2; j <= 1; j++) {
            double a = 0.45 * i * length, b = 0.45 * j * breadth, px = x - a * dz + b * dx, pz = z + a * dx + b * dz;
            float h = this.land.at(px, pz);
            if (h < -6.5F || j <= 0 && Math.abs(i) < 2 && h > 2.5F || this.taken.at(px, pz)) {
               return false;
            }
         }
      }
      return true;
   }

   private Platform around(double x, double z) {
      int gx = Math.floorDiv((int) Math.floor(x), GRID), gz = Math.floorDiv((int) Math.floor(z), GRID);
      Platform best = null;
      double high = Double.NEGATIVE_INFINITY;
      for (int j = -1; j <= 1; j++) {
         for (int i = -1; i <= 1; i++) {
            // (the square's nearest edge)
            double ex = i == 0 ? 0.0 : i < 0 ? x - gx * GRID : (gx + 1) * GRID - x, ez = j == 0 ? 0.0 : j < 0 ? z - gz * GRID : (gz + 1) * GRID - z;
            if (ex > REACH || ez > REACH) {
               continue;
            }
            Platform p = this.square(gx + i, gz + j);
            if (p != null && p.in(x, z)) {
               double h = p.rock(x, z);
               if (h > high) {
                  high = h;
                  best = p;
               }
            }
         }
      }
      return best;
   }

   /** The land (h, blocks over the sea) with the platforms on it and the pools in them. */
   float apply(float h, double x, double z) {
      if (h > 3.0F || h < -24.0F) {
         return h;
      }
      Platform p = this.around(x, z);
      if (p == null) {
         return h;
      }
      double rock = p.rock(x, z), floor = h <= 2.4F ? p.floor(x, z) : Double.NaN;
      // (over a deep floor it runs out to nothing)
      return (float) (Double.isNaN(floor) ? rock <= h ? h : h + (rock - h) * ArchNoise.smoothstep(-24.0, -11.0, h) : floor);
   }

   /** Whether a place lies in a pool. */
   public boolean pool(double x, double z) {
      Platform p = this.around(x, z);
      return p != null && !Double.isNaN(p.floor(x, z));
   }

   /** The platform's rock at a place (blocks over the sea), Double.NEGATIVE_INFINITY where none is near. */
   double rock(double x, double z) {
      Platform p = this.around(x, z);
      return p == null ? Double.NEGATIVE_INFINITY : p.rock(x, z);
   }

   /** Whether the ground at a place so high (blocks over the sea) is the rock of a platform. */
   public boolean rockAt(double x, double z, double height) {
      double rock = this.rock(x, z);
      return rock > 0.0 && rock > height - 1.5;
   }

   /** How high the land stands behind the platform whose rock lies open at a place so high (blocks over the sea; its beds run on into it), 0 where none does. */
   double landBehind(double x, double z, double height) {
      Platform p = this.around(x, z);
      return p != null && p.rock(x, z) > height - 1.5 ? p.high : 0.0;
   }
}
