package addterrain.stack.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TileBudgetTest {
   @Test
   @DisplayName("A world's tile gets all its filters however busy the computer is (cut short, it stood a step off its neighbours); only the editor's preview is cut short")
   void onlyThePreviewIsCutShort() {
      assertTrue(TerrainStack.budget() >= 300_000_000_000L, "a world's tile cut short after " + TerrainStack.budget() / 1_000_000_000L + " s");
      TerrainStack.PREVIEW_GROUP.set(0);
      try {
         assertEquals(TerrainStack.TILE_BUDGET, TerrainStack.budget());
      } finally {
         TerrainStack.PREVIEW_GROUP.remove();
      }
   }
}
