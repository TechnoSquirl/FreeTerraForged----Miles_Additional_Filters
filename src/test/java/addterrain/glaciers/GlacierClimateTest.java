package addterrain.glaciers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Which climate the glaciers go by (world 68: one was planned before the Still Life bridge knew the world, and lay in savanna). */
class GlacierClimateTest {
   /** A bridge that knows a world only once it has been asked to get to know it. */
   private static GlacierClimate.Bridge bridge(boolean knows, float warm) {
      return new GlacierClimate.Bridge() {
         @Override
         public boolean knows(GeneratorContext context) {
            return knows;
         }

         @Override
         public float known(int x, int z) {
            return warm;
         }

         @Override
         public float early(GeneratorContext context, int x, int z) {
            return warm;
         }
      };
   }

   @Test
   @DisplayName("before the bridge has been asked about a world its climate is worked out, not left unknown")
   void early() {
      assertEquals(0.36F, GlacierClimate.temperature(bridge(false, 0.36F), null, 96278, -3792), 1.0E-6F);
      assertEquals(0.36F, GlacierClimate.temperature(bridge(true, 0.36F), null, 96278, -3792), 1.0E-6F);
      assertTrue(Float.isNaN(GlacierClimate.temperature(null, null, 0, 0)), "without a bridge: FreeTerraForged's own");
   }

   @Test
   @DisplayName("no glacier in warm or dry hot country, however high the mountain; in cool and cold country as before")
   void warm() {
      assertTrue(GlacierClimate.tooWarm(0.36F), "savanna");
      assertTrue(GlacierClimate.tooWarm(0.1F), "warm temperate");
      assertFalse(GlacierClimate.tooWarm(-0.2F), "cool, high mountains");
      assertFalse(GlacierClimate.tooWarm(-0.7F), "arctic");
      assertFalse(GlacierClimate.tooWarm(Float.NaN), "not known");
   }
}
