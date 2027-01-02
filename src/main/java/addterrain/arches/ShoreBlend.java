package addterrain.arches;

/**
 * How the bare rock of a shore goes over into the sand beside it: the sand runs up over its edge in tongues and lies in its hollows, and
 * rock shows through the sand before it, fewer and fewer blocks of it over some ten blocks to either side. Worked out for a chunk from
 * places on a grid that is the same for all chunks.
 */
final class ShoreBlend {
   /** How far the one reaches into the other (blocks), and the grid the edge is read on. */
   static final int REACH = 12;
   private static final int STEP = 4, PAD = REACH / STEP, N = 16 / STEP + 1 + 2 * PAD;

   /** Whether bare rock lies at a place whose top block is y. */
   interface Bare {
      boolean at(int x, int z, int y);
   }

   private final long seed;
   private final int x0, z0;
   private final ArchFill.Ground ground;
   private final Bare bare;
   private final boolean[] is = new boolean[N * N];
   private final boolean none, all;

   ShoreBlend(long seed, int x0, int z0, ArchFill.Ground ground, Bare bare) {
      this.seed = seed ^ 0xB1E4DL;
      this.x0 = x0;
      this.z0 = z0;
      this.ground = ground;
      this.bare = bare;
      int n = 0;
      for (int k = 0; k < N * N; k++) {
         int x = x0 + (k % N - PAD) * STEP, z = z0 + (k / N - PAD) * STEP;
         n += (this.is[k] = bare.at(x, z, this.top(x, z))) ? 1 : 0;
      }
      this.none = n == 0;
      this.all = n == N * N;
   }

   /** The top block at a place; of land not known on this thread that of the chunk's own nearest. */
   private int top(int x, int z) {
      int y = this.ground.top(x, z);
      return y < 4000 ? y : this.ground.top(Math.max(this.x0, Math.min(this.x0 + 15, x)), Math.max(this.z0, Math.min(this.z0 + 15, z)));
   }

   /** Whether no bare rock lies in or near the chunk. */
   boolean none() {
      return this.none;
   }

   /** How much of the shore round a place is bare rock (0 to 1). */
   private double share(int x, int z) {
      if (this.none || this.all) {
         return this.none ? 0.0 : 1.0;
      }
      double sum = 0.0, most = 0.0;
      for (int j = 0; j < N; j++) {
         double dz = this.z0 + (j - PAD) * STEP - z;
         if (Math.abs(dz) >= REACH) {
            continue;
         }
         for (int i = 0; i < N; i++) {
            double dx = this.x0 + (i - PAD) * STEP - x, w = 1.0 - (dx * dx + dz * dz) / (REACH * REACH);
            if (w > 0.0) {
               most += w;
               sum += this.is[j * N + i] ? w : 0.0;
            }
         }
      }
      return sum / most;
   }

   /** Whether a column of the chunk is bare rock. */
   boolean rock(int x, int z) {
      double share = this.share(x, z);
      if (share <= 0.0 || share >= 1.0) {
         return share >= 1.0;
      }
      // what stands up out of it is bare
      int y = this.top(x, z);
      if (this.bare.at(x, z, y) && y - Math.min(Math.min(this.top(x - 1, z), this.top(x + 1, z)), Math.min(this.top(x, z - 1), this.top(x, z + 1))) >= 2) {
         return true;
      }
      if (this.bare.at(x, z, y) && y - Math.min(Math.min(this.top(x - 4, z), this.top(x + 4, z)), Math.min(this.top(x, z - 4), this.top(x, z + 4))) >= 3) {
         return true;
      }
      double speck = ArchNoise.unit(this.seed, x, z) - ArchNoise.unit(this.seed + 1, x, z);
      double at = share + 0.62 * ArchNoise.noise(this.seed + 2, x / 9.0, z / 9.0, 0.3) + 0.36 * ArchNoise.noise(this.seed + 3, x / 3.5, z / 3.5, 0.6) + 0.26 * speck;
      // (nowhere a lone block of the one far in the other)
      return at > 0.5 && share > 0.04 || share > 0.96;
   }
}
