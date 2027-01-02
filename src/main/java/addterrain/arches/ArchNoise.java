package addterrain.arches;

/** Small seeded gradient noise and hashes for the sea arches: the same everywhere for a seed, about -1 to 1. */
public final class ArchNoise {
   private static final double[] GX = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0};
   private static final double[] GY = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1};
   private static final double[] GZ = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1};

   private ArchNoise() {
   }

   static long mix(long h) {
      h ^= h >>> 33;
      h *= 0xff51afd7ed558ccdL;
      h ^= h >>> 33;
      h *= 0xc4ceb9fe1a85ec53L;
      h ^= h >>> 33;
      return h;
   }

   public static long hash(long seed, long a, long b) {
      return mix(seed ^ mix(a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL + 0x165667B19E3779F9L));
   }

   /** A number from 0 to 1 for a seed and a place. */
   public static double unit(long seed, long a, long b) {
      return (hash(seed, a, b) >>> 11) * 0x1.0p-53;
   }

   private static double grad(long seed, int i, int j, int k, double x, double y, double z) {
      long h = mix(seed ^ (i * 0x632BE59BD9B4E019L) ^ (j * 0x8CB92BA72F3D8DD7L) ^ (k * 0x9E3779B97F4A7C15L));
      int g = (int) ((h >>> 40) % 12);
      return GX[g] * x + GY[g] * y + GZ[g] * z;
   }

   private static double fade(double t) {
      return t * t * t * (t * (t * 6 - 15) + 10);
   }

   public static double noise(long seed, double x, double y, double z) {
      int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
      double fx = x - i, fy = y - j, fz = z - k;
      double u = fade(fx), v = fade(fy), w = fade(fz);
      double x00 = lerp(u, grad(seed, i, j, k, fx, fy, fz), grad(seed, i + 1, j, k, fx - 1, fy, fz));
      double x10 = lerp(u, grad(seed, i, j + 1, k, fx, fy - 1, fz), grad(seed, i + 1, j + 1, k, fx - 1, fy - 1, fz));
      double x01 = lerp(u, grad(seed, i, j, k + 1, fx, fy, fz - 1), grad(seed, i + 1, j, k + 1, fx - 1, fy, fz - 1));
      double x11 = lerp(u, grad(seed, i, j + 1, k + 1, fx, fy - 1, fz - 1), grad(seed, i + 1, j + 1, k + 1, fx - 1, fy - 1, fz - 1));
      double n = lerp(w, lerp(v, x00, x10), lerp(v, x01, x11));
      return Math.max(-1.0, Math.min(1.0, n * 1.1));
   }

   static double lerp(double t, double a, double b) {
      return a + t * (b - a);
   }

   public static double smoothstep(double e0, double e1, double x) {
      double t = Math.max(0.0, Math.min(1.0, (x - e0) / (e1 - e0)));
      return t * t * (3 - 2 * t);
   }
}
