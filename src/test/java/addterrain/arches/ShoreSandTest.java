package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Red sand by the sea (the user, world 63, 97521 134 313: red squares on a yellow beach). */
class ShoreSandTest {
   private static double plain(double inland, int height) {
      int n = 0;
      for (int k = 0; k < 4000; k++) {
         n += ShoreSand.plain(9L, k, 31 * k, inland, height) ? 1 : 0;
      }
      return n / 4000.0;
   }

   @Test
   @DisplayName("On a beach it is the beach's own colour, farther in it comes in grain by grain")
   void fades() {
      assertTrue(plain(5, 1) == 1.0 && plain(-20, -4) == 1.0 && plain(55, 4) == 1.0, "red on the beach");
      double half = plain(80, 4);
      assertTrue(half > 0.2 && half < 0.8, "no slow change: " + half);
      assertTrue(plain(70, 4) > half && half > plain(90, 4), "not steadily");
      assertTrue(plain(110, 4) == 0.0, "changed far inland");
   }

   @Test
   @DisplayName("No beach is red, in badlands neither (world 66, 92114 135 -1658): sand, gravel where it is cold")
   void neverRed() {
      net.minecraft.SharedConstants.tryDetectVersion();
      if (net.neoforged.fml.loading.LoadingModList.get() == null) {
         net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
      }
      net.minecraft.server.Bootstrap.bootStrap();
      org.junit.jupiter.api.Assertions.assertSame(net.minecraft.world.level.block.Blocks.SAND, ShoreSand.beach(2.0F).getBlock());
      org.junit.jupiter.api.Assertions.assertSame(net.minecraft.world.level.block.Blocks.GRAVEL, ShoreSand.beach(0.0F).getBlock());
   }

   @Test
   @DisplayName("High land by the sea keeps its own")
   void high() {
      assertTrue(plain(10, 30) == 0.0);
      assertFalse(plain(10, 14) == 1.0);
   }
}
