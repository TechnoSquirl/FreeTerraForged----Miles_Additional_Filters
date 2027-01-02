package addterrain.rocks;

import addterrain.AdditionalTerrain;
import addterrain.arches.ArchNoise;
import addterrain.biomes.OurBiomes;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import java.lang.invoke.MethodHandle;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.Nullable;

/**
 * Mesa country on land. The Still Life bridge gives whole provinces of its painted country rock of terracotta in coloured beds, but by its
 * climate nearly all of them lie under the sea. In worlds with our biomes some of the desert provinces are painted country too: the bridge
 * then lays their rock and ground as it does in its own, their deserts become Still Life's painted ones, and DesertRocks stand there.
 */
public final class Mesas {
   /** About how far apart (blocks) the stretches of mesa country among the deserts lie. */
   private static final double STRETCH = 3400.0;
   private static final MethodHandle ID, X, Z, CONTEXT;

   static {
      MethodHandle i = null, x = null, z = null, c = null;
      try {
         i = RedRock.find("Provinces$Province", "id").asType(java.lang.invoke.MethodType.methodType(int.class, Object.class));
         x = RedRock.find("Provinces$Province", "siteX").asType(java.lang.invoke.MethodType.methodType(float.class, Object.class));
         z = RedRock.find("Provinces$Province", "siteZ").asType(java.lang.invoke.MethodType.methodType(float.class, Object.class));
         c = RedRock.find("StillLifeClimateBridge", "lastContext");
      } catch (Throwable t) {
         // (no bridge, or an older one)
         c = null;
      }
      ID = i;
      X = x;
      Z = z;
      CONTEXT = c;
   }

   /** The provinces of the world worked on last, settled once each. */
   private record Known(WeakReference<GeneratorContext> of, Map<Integer, Boolean> provinces) {
   }

   private static volatile Known known = new Known(new WeakReference<>(null), Map.of());
   private static volatile boolean failed;

   private Mesas() {
   }

   /** Whether a province the bridge does not hold for painted country is one all the same (its own Provinces.Province). */
   public static boolean province(Object province) {
      if (CONTEXT == null || failed || !OurBiomes.worldOn() || RedRock.BRIDGE.known() != RedRock.KNOWN) {
         return false;
      }
      try {
         GeneratorContext context = (GeneratorContext) CONTEXT.invoke();
         DesertRocks rocks = DesertRocks.of(context);
         if (rocks == null) {
            return false;
         }
         Known k = known;
         if (k.of.get() != context) {
            known = k = new Known(new WeakReference<>(context), new ConcurrentHashMap<>());
         }
         int id = (int) ID.invokeExact(province);
         Boolean is = k.provinces.get(id);
         if (is == null) {
            float x = (float) X.invokeExact(province), z = (float) Z.invokeExact(province);
            is = chosen(rocks.seed, x, z) && rocks.desert(Math.round(x), Math.round(z));
            k.provinces.put(id, is);
         }
         return is;
      } catch (Throwable t) {
         failed = true;
         AdditionalTerrain.LOG.warn("Additional Terrain: no mesa country of our own, the Still Life bridge is not as expected", t);
         return false;
      }
   }

   /** Whether mesas stand round a place where it is desert. */
   static boolean chosen(long seed, double x, double z) {
      return ArchNoise.noise(seed + 41, x / STRETCH, z / STRETCH, 0.5) > 0.0;
   }

   /** Whether a place (blocks) of the world being played lies in painted country. */
   public static boolean at(int x, int z) {
      return RedRock.BRIDGE.known() == RedRock.KNOWN && RedRock.BRIDGE.at(x, z);
   }

   /** The painted desert a biome becomes in mesa country, or null where it stays. */
   @Nullable
   public static String painted(String biome) {
      return switch (biome) {
         case "still_life:arid_desert", "still_life:blooming_desert" -> "still_life:painted_arid_desert";
         case "still_life:semiarid_desert", "still_life:wooded_semiarid_desert", "still_life:xeric_shrubland", "still_life_wythers:sunstone_garden" -> "still_life:painted_xeric_shrubland";
         default -> null;
      };
   }
}
