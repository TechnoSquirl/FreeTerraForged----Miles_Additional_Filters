package addterrain.biomes.karst;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.biomes.KarstHook;
import addterrain.biomes.OurBiomeTable;
import addterrain.stack.addon.LandAddon;
import addterrain.stack.addon.LandAddons;
import addterrain.stack.filter.Filterable;
import addterrain.stack.filter.Size;
import addterrain.stack.filter.TerrainStack;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.TerrainType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tower karst in hot, wet lowlands (it was left out when the mod came to stand alone: "karst biomes are not loading"). */
class KarstTest {
   private static final float UNIT = 1.0F / 320.0F, SEA = 63.0F;
   private static final int N = 256;

   @AfterEach
   void back() {
      KarstAddon.forTests(null);
      LandAddons.clearForTests();
      KarstHook.install(null);
   }

   /** One climate everywhere, on land 12 blocks over the sea. */
   private static TerrainStack.ClimateSource climate(float hot, float wet) {
      return (x, z, reach, out) -> {
         out[0] = hot;
         out[1] = wet;
         out[2] = 1.0F;
         out[TerrainStack.BIOME_T] = hot;
         out[19] = 12.0F;
         return 1;
      };
   }

   private static final class Square implements Filterable {
      private final Cell[] cells = new Cell[N * N];
      private final float[] mark = new float[N * N];
      private final int x0;

      Square(int x0) {
         this.x0 = x0;
         for (int i = 0; i < this.cells.length; i++) {
            this.cells[i] = new Cell();
            this.cells[i].height = (SEA + 12.0F) * UNIT;
            this.cells[i].riverMask = 1.0F;
            this.cells[i].terrain = TerrainType.FLATS;
         }
      }

      @Override public int getBlockX() { return this.x0; }
      @Override public int getBlockZ() { return 0; }
      @Override public Size getBlockSize() { return Size.of(N, 0); }
      @Override public Cell[] getBacking() { return this.cells; }
      @Override public float[] addon() { return this.mark; }
   }

   /** The columns raised ten blocks or more over 8 squares, and the greatest rise. */
   private static double[] towers(float hot, float wet) {
      LandAddon.World karst = LandAddons.open(new LandAddon.Land(1234, climate(hot, wet), null, UNIT, SEA)).get(0);
      double raised = 0, most = 0;
      for (int k = 0; k < 8; k++) {
         Square s = new Square(k * 1024);
         karst.shape(s);
         for (int i = 0; i < s.cells.length; i++) {
            double up = s.cells[i].height / UNIT - SEA - 12.0F;
            most = Math.max(most, up);
            if (up >= 10.5) {
               raised++;
               assertTrue(s.mark[i] >= Karst.TOWER_MARK, "a tower not marked as one: " + s.mark[i]);
            }
         }
      }
      return new double[] {raised, most};
   }

   @Test
   @DisplayName("Registered, limestone towers stand in hot, wet lowlands, and nowhere cold or dry")
   void towersStand() {
      KarstAddon.register();
      KarstAddon.forTests(() -> true);
      double[] hot = towers(1.0F, 1.0F);
      System.out.printf("karst: %.0f columns of towers, the tallest %.0f%n", hot[0], hot[1]);
      assertTrue(hot[0] > 8000, "columns of towers " + hot[0]);
      assertTrue(hot[1] > 50, "tallest " + hot[1]);
      assertEquals(0.0, towers(0.3F, 1.0F)[1], 1.0E-3);
      assertEquals(0.0, towers(1.0F, 0.2F)[1], 1.0E-3);
   }

   @Test
   @DisplayName("A world without our biomes has none")
   void offWithOurBiomes() {
      KarstAddon.register();
      KarstAddon.forTests(() -> false);
      assertEquals(0.0, towers(1.0F, 1.0F)[1], 1.0E-3);
   }

   @Test
   @DisplayName("Its two biomes join the world's (their files are not published: local/still_life)")
   void biomesJoin() {
      KarstAddon.register();
      assertNotNull(KarstHook.land());
      for (String id : KarstHook.land().biomes()) {
         assertTrue(OurBiomeTable.ids().contains(id), id);
      }
   }
}
