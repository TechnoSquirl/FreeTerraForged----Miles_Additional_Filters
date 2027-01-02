package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Over a headland FreeTerraForged's beds are laid from the cliff it leaves, not from its own falling top. */
class ArchBedsTest {
   @Test
   @DisplayName("Columns of a headland out past its root get the land's height at its root; all others are left alone")
   void bedsFromTheLand() {
      Headlands hl = HeadlandsTest.headlands(4413L, new HeadlandsTest.Coast(0.6F));
      List<Headland> found = HeadlandsTest.all(hl, -20000, 20000);
      assertTrue(!found.isEmpty(), "headlands on the test coast");
      Headland h = found.get(0);
      int x0 = h.x & ~15, z0 = h.z & ~15;
      int[] top = ArchHooks.bedTops(new Headland[] {h}, x0, z0);
      assertTrue(top != null, "the headland stands in the chunk");
      int from = h.seaY + 1 + Math.round(h.rootHeight);
      int on = 0, off = 0;
      for (int z = z0; z < z0 + 16; z++) {
         for (int x = x0; x < x0 + 16; x++) {
            int t = top[(z - z0) * 16 + x - x0];
            if (!h.behindRoot(x, z) && h.height(x, z) >= 1.0) {
               assertEquals(from, t, "laid from the root's height at " + x + " " + z);
               on++;
            } else {
               assertEquals(0, t, "off the headland, no change at " + x + " " + z);
               off++;
            }
         }
      }
      assertTrue(on > 0, "columns of the headland: " + on + " (" + off + " off it)");
      assertNull(ArchHooks.bedTops(new Headland[0], 0, 0));
      assertEquals(70, ArchHooks.bedHeight(null, 3, 3, 70), "no chunk being built: the column's own height");
   }
}
