package addterrain.arches;

import addterrain.Feature;
import addterrain.feature.ServerExtras;
import addterrain.stack.BigPass;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;

/**
 * A world's sea arches: the headlands its big pass leaves along its cliff coasts (Headlands), with what the sea has worn out of
 * them (ArchFill). A world has them where the feature is on and its land goes through the big pass (where its cliff coasts are).
 */
public final class SeaArches {
   /** One headland at most in every square of GRID blocks. */
   public static final int GRID = Headlands.GRID;

   private SeaArches() {
   }

   /** Whether a world has the sea arches: its settings have them on (and they were not switched off for the session). */
   public static boolean on(GeneratorContext context) {
      return context != null && context.preset != null && context.levels != null && ServerExtras.on(Feature.SEA_ARCHES);
   }

   /** The headlands of a world (of one dimension's generator context), or null where it has none. */
   public static Headlands of(GeneratorContext context) {
      if (!on(context)) {
         return null;
      }
      BigPass big = BigPass.of(context);
      return big == null ? null : big.headlands();
   }
}
