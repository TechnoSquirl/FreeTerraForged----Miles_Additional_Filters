package addterrain.stack;

import addterrain.arches.ArchNoise;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Low shelves of rock the sea has worn at the foot of rocky shores, a block or two out of the water, ragged and cut by channels the surf
 * runs in, with pools where the tide stands: hollows drawn out along the joints of the rock, no two alike. The pools reach under the
 * sea's level and are closed all round, so the sea's own water fills them and none can run out. Planned square by square along shallow
 * rocky coasts.
 */
public final class TidePools {
   public static final int GRID = 96;
   /** How far a platform reaches from its middle (blocks). */
   static final int REACH = 42;
   private static final double CHANCE = 0.6;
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

   /** One platform: its middle, the way inland (cos, sin), half its length along the shore and its breadth, the way its joints run, how many blocks of pool it has. */
   public record Platform(int x, int z, double cos, double sin, double length, double breadth, long seed, double joint, int water) {
      private double along(double px, double pz) {
         return -(px - this.x) * this.sin + (pz - this.z) * this.cos;
      }

      private double across(double px, double pz) {
         return (px - this.x) * this.cos + (pz - this.z) * this.sin;
      }

      /** How far inside its edge a place lies (about blocks; below 0 outside): a bent oval, cut by channels from the sea's side. */
      private double inside(double px, double pz) {
         double a = this.along(px, pz) + 9.0 * ArchNoise.noise(this.seed + 1, px / 14.0, pz / 14.0, 0.3) + 4.0 * ArchNoise.noise(this.seed + 2, px / 5.0, pz / 5.0, 0.6);
         double b = this.across(px, pz) + 9.0 * ArchNoise.noise(this.seed + 6, px / 14.0, pz / 14.0, 0.7) + 4.0 * ArchNoise.noise(this.seed + 7, px / 5.0, pz / 5.0, 0.2);
         double in = (1.0 - Math.hypot(a / this.length, b / this.breadth)) * this.breadth;
         if (in <= -4.0) {
            return in;
         }
         double channel = (Math.abs(ArchNoise.noise(this.seed + 8, px / 13.0, pz / 13.0, 0.5)) - 0.035) * 14.0 + Math.max(0.0, b + 0.1 * this.breadth);
         return Math.min(in, channel);
      }

      /** Its rock's height at a place, pools left out. */
      double rock(double px, double pz) {
         double in = this.inside(px, pz);
         if (in <= -9.0) {
            return Double.NEGATIVE_INFINITY;
         }
         double top = Math.max(0.8, Math.min(2.5, 1.35 + 1.1 * ArchNoise.noise(this.seed + 3, px / 8.0, pz / 8.0, 0.4) + 0.5 * ArchNoise.noise(this.seed + 9, px / 3.0, pz / 3.0, 0.4)));
         return in >= 0.0 ? top : top + in * (1.3 + 0.7 * ArchNoise.noise(this.seed + 4, px / 5.0, pz / 5.0, 0.2));
      }

      /** How deep the floor of a pool lies at a place (blocks over the sea), NaN where none is. */
      private double floor(double px, double pz) {
         // (drawn out along the joints)
         double c = Math.cos(this.joint), s = Math.sin(this.joint), u = (px * c + pz * s) / 11.0, v = (pz * c - px * s) / 5.5;
         double low = ArchNoise.noise(this.seed + 5, u, v, 0.8) + 0.45 * ArchNoise.noise(this.seed + 10, 2.3 * u, 2.3 * v, 0.1) - 0.15;
         if (low <= 0.0) {
            return Double.NaN;
         }
         double in = this.inside(px, pz);
         low -= 0.12 * Math.max(0.0, 4.5 - in);
         return low <= 0.0 || in < 2.3 ? Double.NaN : -0.8 - Math.min(2.4, 7.0 * low);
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
         double length = 16.0 + 12.0 * ArchNoise.unit(own, k, 2), breadth = 11.0 + 6.0 * ArchNoise.unit(own, k, 3), mid = at - 0.55 * breadth;
         int mx = (int) Math.round(x + mid * dx), mz = (int) Math.round(z + mid * dz);
         if (Math.floorDiv(mx, GRID) != gx || Math.floorDiv(mz, GRID) != gz || this.sandy.at(mx, mz) > 0.4 || !this.fits(mx, mz, dx, dz, length, breadth)) {
            continue;
         }
         if (this.sandy.at(mx - 1.3 * length * dz, mz + 1.3 * length * dx) > 0.7 || this.sandy.at(mx + 1.3 * length * dz, mz - 1.3 * length * dx) > 0.7) {
            continue;
         }
         Platform p = new Platform(mx, mz, dx, dz, length, breadth, own, Math.PI * ArchNoise.unit(own, k, 4), 0);
         int water = 0;
         for (int j = -REACH; j <= REACH; j++) {
            for (int i = -REACH; i <= REACH; i++) {
               water += p.holds(mx + i, mz + j) ? 1 : 0;
            }
         }
         if (water < 15) {
            continue;
         }
         return new Platform(mx, mz, dx, dz, length, breadth, own, p.joint, water);
      }
      return null;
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
      if (h > 3.0F || h < -14.0F) {
         return h;
      }
      Platform p = this.around(x, z);
      if (p == null) {
         return h;
      }
      double rock = p.rock(x, z), floor = h <= 2.4F ? p.floor(x, z) : Double.NaN;
      return (float) (Double.isNaN(floor) ? Math.max(h, rock) : floor);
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
}
