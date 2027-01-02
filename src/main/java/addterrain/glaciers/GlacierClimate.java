package addterrain.glaciers;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

import etcodehome.freeterraforged.world.worldgen.GeneratorContext;

/**
 * The cold the glaciers go by. With the Still Life bridge installed its biomes follow the bridge's own (latitude) climate, so the
 * bridge's sea-level temperature and its measure of how tall this world's mountains are give the line; without it, FreeTerraForged's
 * own temperature. The line is the fork's ice line: above all that grows (woods and grassland reach some 300 blocks over the sea in
 * mountains of full height), lower only in arctic cold, where it comes down to the snow line. So glaciers never lie beside forest.
 * (The bridge's own snow-cap line reads the finished land at every point: far too slow to ask over a whole square.)
 */
public final class GlacierClimate {
   private static final MethodHandle TEMPERATURE = handle("seaLevelTemperature", MethodType.methodType(float.class, int.class, int.class), int.class, int.class);
   private static final MethodHandle SCALE = handle("verticalScale", MethodType.methodType(double.class));
   private static final MethodHandle CONTEXT = handle("lastContext", MethodType.methodType(GeneratorContext.class));

   private static final MethodHandle WORLD = handle("world", MethodType.methodType(Object.class, long.class, Object.class, GeneratorContext.class), long.class, Object.class, GeneratorContext.class);
   private static final MethodHandle WARMTH = warmth();
   private static final MethodHandle ENABLED = handle("stilllife.ftfbridge.BridgeConfig", "enabled", MethodType.methodType(boolean.class));

   private GlacierClimate() {
   }

   /** quartTemperature(World, int, int), whose first type is the bridge's own. */
   private static MethodHandle warmth() {
      try {
         Class<?> world = Class.forName("stilllife.ftfbridge.StillLifeClimateBridge$World", false, GlacierClimate.class.getClassLoader());
         return handle("quartTemperature", MethodType.methodType(double.class, Object.class, int.class, int.class), world, int.class, int.class);
      } catch (Throwable t) {
         return null;
      }
   }

   private static MethodHandle handle(String name, MethodType type, Class<?>... args) {
      return handle("stilllife.ftfbridge.StillLifeClimateBridge", name, type, args);
   }

   private static MethodHandle handle(String of, String name, MethodType type, Class<?>... args) {
      try {
         Method m = Class.forName(of, false, GlacierClimate.class.getClassLoader()).getDeclaredMethod(name, args);
         m.setAccessible(true);
         return MethodHandles.lookup().unreflect(m).asType(type);
      } catch (Throwable t) {
         return null;
      }
   }

   static boolean bridged() {
      return TEMPERATURE != null;
   }

   /** Whether the bridge speaks of this world (not of the one before, and not before it knows any). */
   private static boolean ours(GeneratorContext context) {
      if (CONTEXT == null) {
         return true;
      }
      try {
         GeneratorContext of = (GeneratorContext) CONTEXT.invokeExact();
         return of != null && (of == context || of.seed.root() == context.seed.root());
      } catch (Throwable t) {
         return false;
      }
   }

   /** What the bridge knows of a world's warmth at sea level (-1 to 1). */
   interface Bridge {
      /** Whether it speaks of this world already. */
      boolean knows(GeneratorContext context);

      float known(int x, int z);

      /** The same before anyone has asked it about the world: it gets to know it (it measures the land, once, a second or two). NaN: it will not. */
      float early(GeneratorContext context, int x, int z);
   }

   private static final Bridge BRIDGE = TEMPERATURE == null ? null : new Bridge() {
      @Override
      public boolean knows(GeneratorContext context) {
         return ours(context);
      }

      @Override
      public float known(int x, int z) {
         try {
            return (float) TEMPERATURE.invokeExact(x, z);
         } catch (Throwable t) {
            return Float.NaN;
         }
      }

      @Override
      public float early(GeneratorContext context, int x, int z) {
         if (WORLD == null || WARMTH == null || ENABLED == null) {
            return Float.NaN;
         }
         try {
            if (!(boolean) ENABLED.invokeExact()) {
               return Float.NaN;
            }
            Object world = (Object) WORLD.invokeExact((long) context.seed.root(), (Object) context.preset, context);
            return world == null ? Float.NaN : (float) (double) WARMTH.invokeExact(world, x >> 2, z >> 2);
         } catch (Throwable t) {
            return Float.NaN;
         }
      }
   };

   /**
    * The bridge's temperature at sea level (-1 to 1), NaN without one. A world's first glaciers are looked for as it opens, before any biome
    * has been: by FreeTerraForged's own climate meanwhile, they lay for good in what turned out to be savanna (world 68, 96278 -3792).
    */
   public static float bridgeTemperature(GeneratorContext context, int x, int z) {
      return temperature(BRIDGE, context, x, z);
   }

   static float temperature(Bridge bridge, GeneratorContext context, int x, int z) {
      if (bridge == null) {
         return Float.NaN;
      }
      float t = bridge.knows(context) ? bridge.known(x, z) : bridge.early(context, x, z);
      return Float.isNaN(t) ? Float.NaN : Math.max(-1.0F, Math.min(1.0F, t));
   }

   /** From this warmth at sea level on (-1 to 1) no mountain bears a glacier, however high: none over savanna, desert or warm woods. */
   private static final float TOO_WARM = -0.05F;

   public static boolean tooWarm(float temperature) {
      return temperature > TOO_WARM;
   }

   /** How tall this world's mountains are against Still Life's (the bridge measures it); 1 without the bridge. */
   static float tall(GeneratorContext context) {
      if (SCALE == null || !ours(context)) {
         return 1.0F;
      }
      try {
         return Math.max(0.2F, Math.min(1.5F, (float) (double) SCALE.invokeExact()));
      } catch (Throwable t) {
         return 1.0F;
      }
   }

   /** The ice line (block y) for a sea-level temperature (-1 to 1), the sea's top and the mountains' scale. */
   static float line(float temperature, int sea, float tall) {
      float snow = sea + (187.0F + (temperature + 0.45F) / 1.45F * 400.0F) * tall;
      float high = Math.max(sea + 300.0F * tall, snow + 60.0F * tall);
      return GlacierMath.lerp(high, snow, arctic(temperature));
   }

   /** How arctic a sea-level temperature is: 0 above -0.68, 1 from -0.80 down. */
   static float arctic(float temperature) {
      return GlacierMath.smooth((-0.68F - temperature) / 0.12F);
   }
}
