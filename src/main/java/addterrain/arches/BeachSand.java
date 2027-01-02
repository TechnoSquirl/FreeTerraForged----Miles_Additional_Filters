package addterrain.arches;

/**
 * How sand lies on a beach, block by block: it slumps, so that it goes down a block at a time, and only the foot of a wall behind it and
 * the brink of a real drop are bare rock (not every small step: those made lines of stone along the beaches, world 59, 108837 -393).
 */
final class BeachSand {
   /** How far round a chunk the land is looked at; steps higher than MOST are no beach's. */
   private static final int SLUMPS = 4, PAD = SLUMPS + 2, N = 16 + 2 * PAD, MOST = 3;
   /** From this drop on a brink is bare rock (blocks). */
   static final int BRINK = 4;

   private final int[] top = new int[N * N], low;

   BeachSand(int x0, int z0, ArchFill.Ground ground) {
      for (int k = 0; k < this.top.length; k++) {
         this.top[k] = ground.top(x0 - PAD + k % N, z0 - PAD + k / N);
      }
      this.low = this.top.clone();
      for (int pass = 0; pass < SLUMPS; pass++) {
         int[] from = this.low.clone();
         for (int z = 1; z < N - 1; z++) {
            for (int x = 1; x < N - 1; x++) {
               int k = z * N + x, least = least(from, k);
               if (this.top[k] - least(this.top, k) <= MOST && from[k] > least + 1 && from[k] - least <= MOST) {
                  this.low[k] = least + 1;
               }
            }
         }
      }
      // a single block or a ridge one block wide standing up out of it is blown flat: what stays is part of a square of two by two
      // (beside a wall too, which holds none of it up)
      int[] from = this.low.clone();
      for (int z = 1; z < N - 1; z++) {
         for (int x = 1; x < N - 1; x++) {
            int k = z * N + x, beside = Integer.MIN_VALUE;
            for (int c = 0; c < 4; c++) {
               int dx = (c & 1) == 0 ? 1 : -1, dz = c < 2 ? N : -N, a = from[k + dx], b = from[k + dz], d = from[k + dx + dz];
               beside = Math.max(a, Math.max(b, d)) >= from[k] + MOST ? beside : Math.max(beside, Math.min(a, Math.min(b, d)));
            }
            if (beside < from[k] && beside >= from[k] - MOST) {
               this.low[k] = beside;
            }
         }
      }
   }

   /** The land as the beach lies on it: under an overhang the floor there, not the cliff's top over it. */
   static ArchFill.Ground shore(ArchFill.Ground ground, ShoreRocks.Floor floor) {
      return (x, z) -> {
         int f = floor.at(x, z);
         return f == Integer.MIN_VALUE ? ground.top(x, z) : f;
      };
   }

   private static int least(int[] v, int k) {
      return Math.min(Math.min(v[k - 1], v[k + 1]), Math.min(v[k - N], v[k + N]));
   }

   private static int at(int x, int z) {
      return ((z & 15) + PAD) * N + (x & 15) + PAD;
   }

   /** How many blocks the sand in a column of the chunk has slumped. */
   int slumped(int x, int z) {
      return this.top[at(x, z)] - this.low[at(x, z)];
   }

   /** Whether a column is bare rock: the first step of a wall behind the beach (floor: where its sand should lie), or the brink of a drop. */
   boolean rock(int x, int z, int floor) {
      int k = at(x, z), own = this.top[k], most = own;
      for (int q : new int[] {k - 1, k + 1, k - N, k + N}) {
         // (land not known on this thread stands at 4096)
         most = this.top[q] >= 4096 ? most : Math.max(most, this.top[q]);
      }
      return own > floor + 1 && most >= own + 3 || own - least(this.top, k) >= BRINK;
   }
}
