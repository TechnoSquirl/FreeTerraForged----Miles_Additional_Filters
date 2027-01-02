package addterrain.stack;

import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.Nullable;

/**
 * Which water under the sea's level is no sea: FreeTerraForged cuts hollows far into its continents and makes each an ocean of its own.
 * A hollow with land all round it, no greater than MOST squares of STEP blocks, is inland water. Told for a whole water body at once,
 * from the raw land on a grid, so it is the same whoever asks first.
 */
public final class InlandWater {
   static final int STEP = 16;
   /** The greatest lake (squares of the grid: some 6 square kilometres). Greater ones are seas. */
   static final int MOST = 24000;
   private static final int KEPT = 1 << 20;
   private static final byte DRY = 1, LAKE = 2, SEA = 3;

   private final Shore.Land land;
   @Nullable
   private final Coastline line;
   private final ConcurrentHashMap<Long, Byte> known = new ConcurrentHashMap<>();

   /** line: a quick look where surely sea or land lies, so neither is read (null: all is read). */
   InlandWater(Shore.Land land, @Nullable Coastline line) {
      this.land = land;
      this.line = line;
   }

   void clear() {
      this.known.clear();
   }

   /** Whether the water at a wet place is inland water: as the grid's wet places round it are, those its own water reaches where they differ. */
   public boolean at(double x, double z) {
      int ix = (int) Math.floor(x / STEP), iz = (int) Math.floor(z / STEP);
      for (int far = 0; far <= 2; far++) {
         boolean lake = false, sea = false;
         for (int j = iz - far; j <= iz + 1 + far; j++) {
            for (int i = ix - far; i <= ix + 1 + far; i++) {
               byte s = this.state(i, j);
               lake |= s == LAKE;
               sea |= s == SEA;
            }
         }
         if (lake != sea) {
            return lake;
         }
         if (lake) {
            return !this.reachesSea(x, z, ix, iz);
         }
      }
      // a pool no wider than the grid
      return true;
   }

   /** Whether, of the grid's places near one where both a lake and the sea are near, the nearest that water joins to it is the sea's. */
   private boolean reachesSea(double x, double z, int ix, int iz) {
      byte is = 0;
      double best = Double.MAX_VALUE;
      for (int pass = 0; pass < 2 && is == 0; pass++) {
         for (int j = iz - 2; j <= iz + 3; j++) {
            for (int i = ix - 2; i <= ix + 3; i++) {
               byte s = this.state(i, j);
               double dx = i * (double) STEP - x, dz = j * (double) STEP - z, d = dx * dx + dz * dz;
               // (none joined to it straight: simply the nearest)
               if (s != DRY && d < best && (pass == 1 || this.joined(x, z, dx, dz, Math.sqrt(d)))) {
                  best = d;
                  is = s;
               }
            }
         }
      }
      return is == SEA;
   }

   private boolean joined(double x, double z, double dx, double dz, double d) {
      int n = (int) Math.ceil(d / 4.0);
      for (int k = 1; k < n; k++) {
         if (this.land.at(x + dx * k / n, z + dz * k / n) > 0.0F) {
            return false;
         }
      }
      return true;
   }

   private boolean wet(int i, int j) {
      double x = i * (double) STEP, z = j * (double) STEP;
      int side = this.line == null ? 0 : this.line.side(x, z, x, z);
      return side < 0 || side == 0 && this.land.at(x, z) <= 0.0F;
   }

   private byte state(int i, int j) {
      Byte s = this.known.get(Keys.of(i, j));
      return s != null ? s : this.find(i, j);
   }

   /** Looks through the water body a place of the grid lies in, and writes down what it is for all of it that was seen. */
   private byte find(int i, int j) {
      if (this.known.size() > KEPT) {
         this.known.clear();
      }
      if (!this.wet(i, j)) {
         this.known.put(Keys.of(i, j), DRY);
         return DRY;
      }
      it.unimi.dsi.fastutil.longs.LongOpenHashSet body = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
      ArrayDeque<int[]> next = new ArrayDeque<>();
      body.add(Keys.of(i, j));
      next.add(new int[] {i, j});
      byte is = LAKE;
      while (is == LAKE && !next.isEmpty()) {
         int[] p = next.poll();
         for (int q = 0; q < 4; q++) {
            int a = p[0] + (q == 0 ? 1 : q == 1 ? -1 : 0), b = p[1] + (q == 2 ? 1 : q == 3 ? -1 : 0);
            long key = Keys.of(a, b);
            if (body.contains(key)) {
               continue;
            }
            Byte s = this.known.get(key);
            if (s != null && s == SEA) {
               is = SEA;
               break;
            }
            if (s != null && s == DRY) {
               continue;
            }
            if (s == null && !this.wet(a, b)) {
               this.known.put(key, DRY);
               continue;
            }
            body.add(key);
            next.add(new int[] {a, b});
         }
         if (body.size() > MOST) {
            is = SEA;
         }
      }
      for (long key : body) {
         this.known.put(key, is);
      }
      return is;
   }
}
