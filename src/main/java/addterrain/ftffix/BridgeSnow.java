package addterrain.ftffix;

import addterrain.AdditionalTerrain;
import etcodehome.freeterraforged.world.worldgen.feature.DecorateSnowFeature;
import etcodehome.freeterraforged.world.worldgen.feature.ScreeFeature;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Lifeforged on FreeTerraForged 1.0.0096: FTF moved its snow decorator's work out of place() into decorateChunk(), so Lifeforged's hook on
 * the smooth setting read in place() found nothing and stopped the game while loading. The read is put back in place() (BridgeSnowRead), its answer handed on
 * to decorateChunk() as the setting; and Lifeforged's rule of which slopes are bare (its hook on snowErosion, quietly lost) is asked from
 * decorateChunk (BridgeSnow_DecorateSnowMixin). Neither jar is changed. Without Lifeforged everything stays as FreeTerraForged does it.
 */
public final class BridgeSnow {
   private static final MethodHandle EROSION = find();
   private static volatile boolean failed;

   private BridgeSnow() {
   }

   /** The same settings with this smooth. */
   public static DecorateSnowFeature.Config withSmooth(DecorateSnowFeature.Config config, boolean smooth) {
      return config.smooth() == smooth ? config
         : new DecorateSnowFeature.Config(config.erode(), smooth, config.erodeConfig(), config.coverPlants(), config.snowUnderLeaves());
   }

   /** Lifeforged's answer whether a slope is bare of snow; null: FreeTerraForged's own rule (no Lifeforged, or it is switched off). */
   public static Boolean erosion(ScreeFeature.Config config, float x, float z, float steepness) {
      if (EROSION == null || failed) {
         return null;
      }
      try {
         return (Boolean) EROSION.invokeExact(config, x, z, steepness);
      } catch (Throwable t) {
         failed = true;
         AdditionalTerrain.LOG.warn("Additional Terrain: Lifeforged's rule for snow on slopes failed, FreeTerraForged's is used: {}", t.toString());
         return null;
      }
   }

   private static MethodHandle find() {
      try {
         return MethodHandles.publicLookup().findStatic(Class.forName("stilllife.ftfbridge.BridgeHooks"), "snowLayerErosion",
            MethodType.methodType(Boolean.class, ScreeFeature.Config.class, float.class, float.class, float.class));
      } catch (ReflectiveOperationException | LinkageError absent) {
         return null;
      }
   }
}
