package addterrain.stack;

/**
 * A place's two whole numbers as one, to keep things by in a hash map: every place its own key, and places near one another far apart
 * in the map. Packed side by side, x and z of a whole diagonal of places fell into the same slot; Java keeps such a slot as a tree
 * that every reader counts itself in and out of, so sixteen cores read the land no faster than four.
 */
public final class Keys {
   private static final long A = 0xFF51AFD7ED558CCDL, B = 0xC4CEB9FE1A85EC53L, A_BACK = 0x4F74430C22A54005L, B_BACK = 0x9CB4B2F8129337DBL;

   private Keys() {
   }

   public static long of(int x, int z) {
      return mix((long) x << 32 ^ z & 0xFFFFFFFFL);
   }

   /** The key of two numbers already packed side by side. */
   static long mix(long k) {
      k = (k ^ k >>> 33) * A;
      k = (k ^ k >>> 33) * B;
      return k ^ k >>> 33;
   }

   private static long back(long k) {
      k = (k ^ k >>> 33) * B_BACK;
      k = (k ^ k >>> 33) * A_BACK;
      return k ^ k >>> 33;
   }

   public static int x(long key) {
      return (int) (back(key) >> 32);
   }

   public static int z(long key) {
      return (int) back(key);
   }
}
