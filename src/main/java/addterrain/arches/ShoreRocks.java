package addterrain.arches;

import java.util.ArrayList;
import java.util.List;

/**
 * The rocks that lie along a rocky shore: rounded blocks come down from the cliffs, in clusters at their feet, in the shallows and on the
 * floors of caves and overhangs. Always broader than high (never a post). Planned on a grid from the seed alone, so every chunk makes its
 * own part of one that lies across its edge.
 */
public final class ShoreRocks {
   static final int CELL = 6;
   /** The farthest one reaches from its middle (blocks). */
   static final int REACH = 8;
   /** With the way it may roll. */
   private static final int WIDE = REACH + 10;

   /** How many rocks lie at a place: 0 none, 1 as many as anywhere. */
   public interface Many {
      double at(int x, int z);
   }

   /** The top block of the floor at a place, under what hangs over it; Integer.MIN_VALUE where there is none for rocks. */
   public interface Floor {
      int at(int x, int z);
   }

   /** One rock: its middle, the floor it lies on, its half widths, how high it stands over the floor, its turn. */
   public record Rock(int x, int z, int floor, double a, double b, double high, double turn, long seed) {
      /** Whether a block is part of it. */
      public boolean at(int bx, int y, int bz) {
         if (y > this.floor + this.high + 1.5 || y < this.floor - 3) {
            return false;
         }
         double dx = bx - this.x, dz = bz - this.z, c = Math.cos(this.turn), s = Math.sin(this.turn);
         // (its broadest a little over the floor, sunk into it)
         double p = (dx * c + dz * s) / this.a, q = (-dx * s + dz * c) / this.b, h = (y - this.floor - 0.15 * this.high) / (0.85 * this.high + 0.35);
         double r = Math.sqrt(p * p + q * q + h * h);
         return r < 1.0 + 0.22 * ArchNoise.noise(this.seed, 1.5 * p, 1.5 * h, 1.5 * q) + 0.08 * ArchNoise.noise(this.seed + 1, bx / 1.9, y / 1.9, bz / 1.9);
      }
   }

   /**
    * How many rocks lie at a place: d blocks in from the shore (under 0 in the water), sandy and cliff (0 to 1) as its coast is, foot how
    * near it lies to the foot of a cliff (0 to 1), amount the world's setting (1: as it comes).
    */
   public static double many(double d, double sandy, double cliff, double foot, double amount) {
      if (amount <= 0.0) {
         return 0.0;
      }
      double wall = foot * (0.4 + 0.45 * (1.0 - sandy));
      if (d > 70.0) {
         // (behind the old shore: at the foot of cliffs cut back into the land alone)
         return amount * wall;
      }
      double off = ArchNoise.smoothstep(-60.0, -18.0, d), low = ArchNoise.smoothstep(14.0, 4.0, d) * (0.02 + 0.1 * (1.0 - sandy)), by = cliff * (0.03 + 0.14 * (1.0 - sandy));
      return amount * off * Math.max(wall, Math.max(low, by));
   }

   private final long seed;

   public ShoreRocks(long seed) {
      this.seed = seed ^ 0x5709E5L;
   }

   /** In water no deeper than this (blocks) some of them stand out of it: this share, and so far at most. */
   static final int WADING = 5;
   static final double STANDING = 0.5, OVER = 3.0;

   /** How far round a place its floor runs on without a wall or a drop (blocks, at most the given). */
   private static int free(Floor floor, int x, int z, int on, int most) {
      int up = 0, down = 0;
      for (int k = 0; k < 8; k++) {
         int f = floor.at(x + (int) Math.round(3.0 * Math.cos(Math.PI * k / 4.0)), z + (int) Math.round(3.0 * Math.sin(Math.PI * k / 4.0)));
         up = f == Integer.MIN_VALUE ? up : Math.max(up, f - on);
         down = f == Integer.MIN_VALUE ? down : Math.max(down, on - f);
      }
      if (up >= 3 && down >= 3) {
         // on a face: nothing stays there
         return 0;
      }
      for (int r = 1; r <= most; r++) {
         int n = r < 3 ? 8 : 12;
         for (int k = 0; k < n; k++) {
            double t = 2.0 * Math.PI * k / n;
            int f = floor.at(x + (int) Math.round(r * Math.cos(t)), z + (int) Math.round(r * Math.sin(t)));
            if (f == Integer.MIN_VALUE || f > on + 0.6 + 0.85 * r || f < on - 1.6 - 0.9 * r) {
               return r - 1;
            }
         }
      }
      return most;
   }

   /** So far a rock rolls from where it has no room (blocks), and how often it stops to look. */
   private static final int ROLL = 2, ROLLS = 4;

   /** Where a rock rolls to from a place: down its floor, away from a wall. */
   private static int[] roll(Floor floor, int x, int z) {
      double dx = 0.0, dz = 0.0;
      for (int k = 0; k < 8; k++) {
         double t = Math.PI * k / 4.0, c = Math.cos(t), s = Math.sin(t);
         int f = floor.at(x + (int) Math.round(3.0 * c), z + (int) Math.round(3.0 * s)), on = floor.at(x, z);
         double up = f == Integer.MIN_VALUE ? 4.0 : Math.max(-4.0, Math.min(4.0, f - on));
         dx -= up * c;
         dz -= up * s;
      }
      double far = Math.hypot(dx, dz);
      return far < 1.0 ? null : new int[] {x + (int) Math.round(ROLL * dx / far), z + (int) Math.round(ROLL * dz / far)};
   }

   /** The rocks that reach into a box of blocks (seaY: the water's top block). */
   public List<Rock> near(int x0, int z0, int x1, int z1, Many many, Floor floor, int seaY) {
      List<Rock> out = new ArrayList<>();
      for (int gz = Math.floorDiv(z0 - WIDE, CELL); gz <= Math.floorDiv(z1 + WIDE, CELL); gz++) {
         for (int gx = Math.floorDiv(x0 - WIDE, CELL); gx <= Math.floorDiv(x1 + WIDE, CELL); gx++) {
            long s = ArchNoise.hash(this.seed, gx, gz);
            double chance = ArchNoise.unit(s, 1, 0);
            if (chance >= 0.62) {
               continue;
            }
            int x = gx * CELL + (int) (CELL * ArchNoise.unit(s, 2, 0)), z = gz * CELL + (int) (CELL * ArchNoise.unit(s, 3, 0));
            double much = many.at(x, z);
            // in clusters, with bare stretches between
            much *= Math.max(much > 0.35 ? 0.5 : 0.0, ArchNoise.smoothstep(-0.25, 0.4, ArchNoise.noise(this.seed + 5, x / 31.0, z / 31.0, 0.3)));
            if (chance >= 0.62 * much) {
               continue;
            }
            double size = ArchNoise.unit(s, 4, 0), more = ArchNoise.unit(s, 5, 0);
            // many small ones, few great ones
            double a = size < 0.58 ? 1.0 + 0.9 * more : size < 0.87 ? 1.9 + 1.4 * more : 3.2 + 2.2 * more * much;
            double b = a * (0.68 + 0.32 * ArchNoise.unit(s, 6, 0));
            if (x + WIDE < x0 || x - WIDE > x1 || z + WIDE < z0 || z - WIDE > z1) {
               continue;
            }
            int on = floor.at(x, z);
            if (on == Integer.MIN_VALUE) {
               continue;
            }
            // it has come to rest where it has room, rolled out from a wall
            for (int k = 0; k < ROLLS && free(floor, x, z, on, (int) Math.ceil(1.3 * a)) < 1.3 * a - 0.4; k++) {
               int[] to = roll(floor, x, z);
               int next = to == null ? Integer.MIN_VALUE : floor.at(to[0], to[1]);
               if (next == Integer.MIN_VALUE) {
                  break;
               }
               x = to[0];
               z = to[1];
               on = next;
            }
            if (x + REACH < x0 || x - REACH > x1 || z + REACH < z0 || z - REACH > z1) {
               continue;
            }
            double high = b * (0.5 + 0.5 * ArchNoise.unit(s, 7, 0));
            int deep = seaY - on;
            if (deep > 0 && deep <= WADING && ArchNoise.unit(s, 9, 0) < STANDING) {
               // its head out of the water, and broad enough to stand there as a rock
               high = Math.max(high, deep + 0.6 + (OVER - 0.6) * ArchNoise.unit(s, 10, 0) * ArchNoise.unit(s, 11, 0));
               b = Math.max(b, 0.62 * high);
               a = Math.min(6.2, Math.max(a, b * (1.0 + 0.3 * ArchNoise.unit(s, 6, 0))));
            }
            // it lies free on its floor, as great as it has room: none sticks in a wall or hangs on a slope
            double less = Math.min(1.0, (free(floor, x, z, on, (int) Math.ceil(1.3 * a)) + 0.4) / (1.3 * a));
            if (less * a < 1.0) {
               continue;
            }
            out.add(new Rock(x, z, on, less * a, less * b, less * high, Math.PI * ArchNoise.unit(s, 8, 0), s));
         }
      }
      return out;
   }
}
