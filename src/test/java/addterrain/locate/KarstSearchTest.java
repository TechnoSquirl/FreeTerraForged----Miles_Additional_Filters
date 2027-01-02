package addterrain.locate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** /at karst: a tower is found as x, height, z. */
class KarstSearchTest {
   @org.junit.jupiter.api.BeforeAll
   static void registries() {
      net.minecraft.SharedConstants.tryDetectVersion();
      if (net.neoforged.fml.loading.LoadingModList.get() == null) {
         net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
      }
      net.minecraft.server.Bootstrap.bootStrap();
   }

   @Test
   @DisplayName("It leads over the tower's own place, and the next search is told where that was")
   void leadsToTheTower() {
      List<int[]> told = new ArrayList<>();
      Set<Long> seen = new HashSet<>();
      LocateCommand.Search<?> search = LocateCommand.karst((x, z, given) -> {
         told.clear();
         told.addAll(given);
         return new int[] {111133, 171, -3500};
      }, 62, seen);
      String text = search.run(111133, 500, 0L).text().getString();
      assertTrue(text.contains("4,000 blocks away"), text);
      assertTrue(text.contains("111133") && text.contains("-3500"), text);
      search.run(111133, 500, 0L);
      assertEquals(1, told.size());
      // (as Karst.nearest reads them)
      assertEquals(111133, told.get(0)[0]);
      assertEquals(-3500, told.get(0)[2]);
   }
}
