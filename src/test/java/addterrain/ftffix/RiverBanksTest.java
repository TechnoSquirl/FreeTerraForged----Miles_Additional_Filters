package addterrain.ftffix;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The dry strip beside a river is the land's, not the river's: Still Life has no ground for its river biomes out of the water, and bare rock was left (world 60, 114400 -3233). */
class RiverBanksTest {
    /** A river along z: its biome from x 0 to 15, forest to the left, swamp to the right. */
    private static String at(int x, int z) {
        return x < 0 ? "forest" : x < 16 ? "river" : "swamp";
    }

    @Test
    @DisplayName("A dry column in the river's biome takes the ground of the nearest land")
    void bankIsTheLands() {
        assertEquals("forest", RiverBanks.land(RiverBanksTest::at, "river"::equals, 2, 40));
        assertEquals("swamp", RiverBanks.land(RiverBanksTest::at, "river"::equals, 12, 40));
        assertEquals("swamp", RiverBanks.land(RiverBanksTest::at, "river"::equals, 40, 40), "land stays as it is");
    }

    @Test
    @DisplayName("Where there is no other biome near it stays the river's")
    void noOtherNear() {
        assertEquals("river", RiverBanks.land((x, z) -> "river", "river"::equals, 2, 40));
    }

   /** A river 20 wide along z with its water at 78; the land beside it rises by rise blocks a block, from first blocks over the water. */
   private static RiverBanks.Tops river(double rise, int first) {
      return new RiverBanks.Tops() {
         @Override
         public boolean wet(int x, int z) {
            return Math.abs(x) <= 10;
         }

         @Override
         public int top(int x, int z) {
            return this.wet(x, z) ? 78 : 78 + first + (int) (rise * (Math.abs(x) - 11));
         }
      };
   }

   private static boolean low(RiverBanks.Tops land, int x) {
      return RiverBanks.low(land, x, 0, land.top(x, 0));
   }

   @org.junit.jupiter.api.Test
   @org.junit.jupiter.api.DisplayName("A low bank is no cliff: it keeps its soil, the walls of a gorge and land away from water do not count as one (world 60, 114400 -3233)")
   void lowBanks() {
      for (int x = 11; x <= 17; x++) {
         org.junit.jupiter.api.Assertions.assertTrue(low(river(0.0, 1), x), "flat bank " + x);
         org.junit.jupiter.api.Assertions.assertTrue(low(river(0.5, 1), x), "sloping bank " + x);
         org.junit.jupiter.api.Assertions.assertTrue(low(river(0.0, 3), x), "bank three high " + x);
         org.junit.jupiter.api.Assertions.assertFalse(low(river(2.5, 2), x), "gorge wall " + x);
         org.junit.jupiter.api.Assertions.assertFalse(low(river(0.0, 9), x), "cliff nine high " + x);
      }
      org.junit.jupiter.api.Assertions.assertFalse(low(river(0.0, 1), 30), "far from it");
   }

   @org.junit.jupiter.api.Test
   @org.junit.jupiter.api.DisplayName("The shallow edge of the water is no cliff either, the deep bed is left to others")
   void shallowEdge() {
      org.junit.jupiter.api.Assertions.assertTrue(RiverBanks.edge(river(0.0, 1), 9, 0, 76));
      org.junit.jupiter.api.Assertions.assertFalse(RiverBanks.edge(river(0.0, 1), 0, 0, 66));
      org.junit.jupiter.api.Assertions.assertTrue(RiverBanks.edge(river(0.0, 1), 12, 0, 79));
      org.junit.jupiter.api.Assertions.assertFalse(RiverBanks.edge(river(2.5, 2), 14, 0, 88));
   }
}
