package addterrain.rocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Mesa country on land: the bridge's own lies almost all under the sea (World 56: none on land within 10,000 blocks). */
class MesasTest {
   @Test
   @DisplayName("A desert there becomes a painted one; no other land changes")
   void paintedDeserts() {
      assertEquals("still_life:painted_arid_desert", Mesas.painted("still_life:arid_desert"));
      assertEquals("still_life:painted_xeric_shrubland", Mesas.painted("still_life:semiarid_desert"));
      assertEquals("still_life:painted_xeric_shrubland", Mesas.painted("still_life_wythers:sunstone_garden"));
      for (String other : new String[] {"still_life:cold_desert", "still_life:arctic_desert", "still_life:desert_river", "still_life:desert_wetlands", "still_life:dry_temperate_beach",
         "still_life:painted_arid_desert", "minecraft:desert", "still_life:tropical_dry_forest"}) {
         assertNull(Mesas.painted(other), other);
      }
   }

   @Test
   @DisplayName("Some of the deserts, in stretches of several provinces, and each world its own")
   void stretches() {
      int n = 0, on = 0, alike = 0, same = 0;
      for (int z = 0; z < 100; z++) {
         for (int x = 0; x < 100; x++) {
            boolean here = Mesas.chosen(5L, x * 760.0, z * 760.0);
            n++;
            on += here ? 1 : 0;
            alike += here == Mesas.chosen(5L, x * 760.0 + 760.0, z * 760.0) ? 1 : 0;
            same += here == Mesas.chosen(6L, x * 760.0, z * 760.0) ? 1 : 0;
         }
      }
      System.out.println("mesas " + on + " of " + n + ", neighbours alike " + alike + ", other world " + same);
      assertTrue(on > 0.35 * n && on < 0.65 * n, on + " of " + n);
      assertTrue(alike > 0.66 * n, "in stretches: " + alike);
      assertTrue(same < 0.65 * n, "each world its own: " + same);
   }
}
