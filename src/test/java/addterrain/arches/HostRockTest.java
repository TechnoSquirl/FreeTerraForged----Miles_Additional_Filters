package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Which rock stands for soil or a fallen block by a cliff: the cliff's own. */
class HostRockTest {
   /** A granite face from x = 8 on, beds of travertine under the ground from y = 50 down, sand before it; ore at one place of the face. */
   private static char world(int x, int y, int z) {
      return x == 8 && y == 64 && z == 5 ? 'o' : x >= 8 && y > 50 ? 'g' : y > 50 && y <= 62 ? 's' : y <= 50 ? 't' : ' ';
   }

   private static char at(int x, int y, int z) {
      return HostRock.at(HostRockTest::world, c -> c == 'g' || c == 't', 0, 0, x, y, z, 0, 'x');
   }

   @Test
   @DisplayName("The rock beside it, no ore and not the beds far under it (world 62, 94118 67 2407)")
   void beside() {
      assertEquals('g', at(8, 66, 5));
      assertEquals('g', at(8, 64, 5));
      assertEquals('g', at(5, 64, 5));
      // no face near: what lies under it
      assertEquals('t', at(1, 62, 5));
      // nothing at all
      assertEquals('x', HostRock.at((x, y, z) -> ' ', c -> c == 'g', 0, 0, 3, 64, 3, 0, 'x').charValue());
   }

   @Test
   @DisplayName("A fallen block takes the rock of the face over its floor")
   void fallen() {
      assertEquals('g', HostRock.at(HostRockTest::world, c -> c == 'g' || c == 't', 0, 0, 3, 62, 5, 4, 'x').charValue());
   }

   @Test
   @org.junit.jupiter.api.DisplayName("A level shelf is of the rock right under it: no straight edge where a chunk ends, no stray block spreading over it (world 66, 88531 64 -1472)")
   void underAShelf() {
      // tuff to the west of a slanting line, calcite to the east of it, three blocks of sand over both, one stray block in the sand
      java.util.Map<Long, String> laid = new java.util.HashMap<>();
      HostRock.Blocks<String> land = (x, y, z) -> {
         String was = laid.get(((long) x << 32) + (z << 8) + y);
         return was != null ? was : y > 63 ? "air" : x == 20 && z == 20 && y == 63 ? "granite" : y > 60 ? "sand" : x + z / 2 < 30 ? "tuff" : "calcite";
      };
      for (int cz = 0; cz < 3; cz++) {
         for (int cx = 0; cx < 3; cx++) {
            for (int i = 0; i < 256; i++) {
               int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
               String rock = HostRock.under(land, r -> !r.equals("sand") && !r.equals("air"), cx * 16, cz * 16, x, 63, z, "stone");
               for (int y = 63; y > 60; y--) {
                  laid.put(((long) x << 32) + (z << 8) + y, rock);
               }
               org.junit.jupiter.api.Assertions.assertEquals(x + z / 2 < 30 ? "tuff" : "calcite", rock, x + " " + z);
            }
         }
      }
   }
}
