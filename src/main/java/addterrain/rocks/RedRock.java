package addterrain.rocks;

import addterrain.AdditionalTerrain;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

/** Where the land's rock is that of mesas: terracotta in coloured beds. The Still Life bridge knows it, by whole provinces (its painted country). */
interface RedRock {
   /** Nothing knows it here; it is known of this world; it will be, but not yet. */
   int ABSENT = 0, KNOWN = 1, NOT_YET = 2;

   int known();

   boolean at(int x, int z);

   static Class<?> type(String name) throws ClassNotFoundException {
      return Class.forName("stilllife.ftfbridge." + name, false, RedRock.class.getClassLoader());
   }

   static MethodHandle find(String owner, String name, Class<?>... takes) throws ReflectiveOperationException {
      Method m = type(owner).getDeclaredMethod(name, takes);
      m.setAccessible(true);
      return MethodHandles.lookup().unreflect(m);
   }

   RedRock BRIDGE = new RedRock() {
      private final MethodHandle known, seed, province, painted;

      {
         MethodHandle k = null, s = null, p = null, a = null;
         try {
            k = find("StillLifeClimateBridge", "known");
            s = find("StillLifeClimateBridge", "lastSeed");
            p = find("Provinces", "at", long.class, int.class, int.class).asType(MethodType.methodType(Object.class, long.class, int.class, int.class));
            a = find("PaintedCountry", "at", p == null ? null : type("Provinces$Province"), long.class).asType(MethodType.methodType(boolean.class, Object.class, long.class));
         } catch (Throwable t) {
            // (no bridge, or an older one)
            a = null;
         }
         this.known = k;
         this.seed = s;
         this.province = p;
         this.painted = a;
      }

      @Override
      public int known() {
         if (this.painted == null) {
            return ABSENT;
         }
         try {
            return (boolean) this.known.invokeExact() ? KNOWN : NOT_YET;
         } catch (Throwable t) {
            return ABSENT;
         }
      }

      @Override
      public boolean at(int x, int z) {
         try {
            long s = (long) this.seed.invokeExact();
            return (boolean) this.painted.invokeExact((Object) this.province.invokeExact(s, x, z), s);
         } catch (Throwable t) {
            AdditionalTerrain.LOG.warn("Additional Terrain: the Still Life bridge does not say where mesa country is", t);
            return false;
         }
      }
   };
}
