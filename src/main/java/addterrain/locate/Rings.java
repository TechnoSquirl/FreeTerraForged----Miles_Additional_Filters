package addterrain.locate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * The nearest thing to a place, looked for in rings of squares round it: the square it stands in first, then each ring of squares
 * round that, nearest square first within a ring. It stops as soon as no square further out can hold anything nearer than the best
 * found, past a set radius (nothing within it), when told to stop, or at a deadline. Pure: no world, so it can be tested.
 */
public final class Rings {
   private Rings() {
   }

   /** The things of one square of the grid (planned when first asked). */
   public interface Squares<T> {
      List<T> of(int gx, int gz);
   }

   /** Where a thing is: {x, z}. */
   public interface Where<T> {
      int[] at(T thing);
   }

   public enum Outcome {
      /** The nearest within the radius. */
      FOUND,
      /** Nothing within the radius. */
      NONE_WITHIN,
      /** The deadline came first (found may still hold the best so far, not surely the nearest). */
      TIMED_OUT,
      /** Told to stop (the server stopping). */
      STOPPED
   }

   public record Result<T>(Outcome outcome, T found, int x, int z, double distance, int squares) {
   }

   /** A search that passes over what it is given to skip. */
   public interface Skipping<T> {
      Result<T> run(Predicate<T> skip);
   }

   /** The nearest that also fits, looked at one by one from the nearest (fits may be dear: it is asked for the found ones only). */
   public static <T> Result<T> fitting(Skipping<T> search, Predicate<T> fits) {
      java.util.Set<T> off = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
      while (true) {
         Result<T> r = search.run(off::contains);
         if (r.found() == null || fits.test(r.found())) {
            return r;
         }
         if (r.outcome() != Outcome.FOUND) {
            return new Result<>(r.outcome(), null, 0, 0, 0.0, r.squares());
         }
         off.add(r.found());
      }
   }

   /** The squares of ring r round square (cx, cz) (r = 0: that square alone), the one whose nearest point is nearest (x, z) first. */
   public static List<int[]> ring(int cx, int cz, int r, int x, int z, int grid) {
      List<int[]> out = new ArrayList<>(r == 0 ? 1 : 8 * r);
      for (int dz = -r; dz <= r; dz++) {
         for (int dx = -r; dx <= r; dx++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) == r) {
               out.add(new int[] {cx + dx, cz + dz});
            }
         }
      }
      out.sort(Comparator.comparingDouble((int[] s) -> nearest(s[0], s[1], x, z, grid)).thenComparingInt(s -> s[1]).thenComparingInt(s -> s[0]));
      return out;
   }

   /** How far (blocks) a square's nearest point lies from (x, z). */
   static double nearest(int gx, int gz, int x, int z, int grid) {
      double ox = Math.max(0, Math.max(gx * (long) grid - x, x - (gx * (long) grid + grid - 1)));
      double oz = Math.max(0, Math.max(gz * (long) grid - z, z - (gz * (long) grid + grid - 1)));
      return Math.hypot(ox, oz);
   }

   /**
    * The nearest thing to (x, z) within radius blocks, from squares of grid blocks whose things may lie up to slack blocks outside
    * their square, passing over those skip says. stop and the deadline (on clock, in its units) are asked before every square.
    */
   public static <T> Result<T> nearest(int x, int z, int grid, int slack, int radius, Squares<T> squares, Where<T> where, Predicate<T> skip,
                                       BooleanSupplier stop, LongSupplier clock, long deadline) {
      int cx = Math.floorDiv(x, grid), cz = Math.floorDiv(z, grid);
      T best = null;
      int bx = 0, bz = 0, looked = 0;
      double far = Double.MAX_VALUE;
      for (int r = 0; ; r++) {
         // every square of ring r lies at least (r - 1) squares off: none further out can hold anything nearer
         double inner = Math.max(0, (r - 1) * (double) grid - slack);
         if (best != null && inner >= far) {
            return new Result<>(Outcome.FOUND, best, bx, bz, far, looked);
         }
         if (inner > radius) {
            return best != null ? new Result<>(Outcome.FOUND, best, bx, bz, far, looked) : new Result<>(Outcome.NONE_WITHIN, null, 0, 0, 0.0, looked);
         }
         for (int[] sq : ring(cx, cz, r, x, z, grid)) {
            if (nearest(sq[0], sq[1], x, z, grid) - slack > Math.min(radius, far)) {
               continue;
            }
            if (stop.getAsBoolean()) {
               return new Result<>(Outcome.STOPPED, best, bx, bz, far, looked);
            }
            if (clock.getAsLong() > deadline) {
               return new Result<>(Outcome.TIMED_OUT, best, bx, bz, far, looked);
            }
            looked++;
            for (T t : squares.of(sq[0], sq[1])) {
               if (skip.test(t)) {
                  continue;
               }
               int[] at = where.at(t);
               double d = Math.hypot(at[0] - x, at[1] - z);
               if (d <= radius && d < far) {
                  far = d;
                  best = t;
                  bx = at[0];
                  bz = at[1];
               }
            }
         }
      }
   }
}
