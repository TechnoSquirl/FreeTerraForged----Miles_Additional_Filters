package addterrain.stack;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Things worked out about places, by their keys (Keys), so many of them at most: once full, the older half goes but for what has been
 * asked for since. For any number of threads; what two of them work out at once is the same anyway.
 */
final class Store<V> {
   private final int half;
   private volatile ConcurrentHashMap<Long, V> young = new ConcurrentHashMap<>(), old = new ConcurrentHashMap<>();

   /** Up to twice as many as half. */
   Store(int half) {
      this.half = half;
   }

   V get(long key) {
      V v = this.young.get(key);
      if (v == null) {
         v = this.old.get(key);
         if (v != null) {
            this.put(key, v);
         }
      }
      return v;
   }

   void put(long key, V value) {
      ConcurrentHashMap<Long, V> to = this.young;
      to.put(key, value);
      if (to.mappingCount() > this.half) {
         synchronized (this) {
            if (this.young == to) {
               this.old = to;
               this.young = new ConcurrentHashMap<>();
            }
         }
      }
   }

   int size() {
      return this.young.size() + this.old.size();
   }

   synchronized void clear() {
      this.young = new ConcurrentHashMap<>();
      this.old = new ConcurrentHashMap<>();
   }
}
