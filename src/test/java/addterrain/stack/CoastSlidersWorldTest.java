package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import addterrain.arches.Headland;
import addterrain.arches.SeaCave;
import addterrain.feature.ServerExtras;
import addterrain.settings.CoastAmounts;
import addterrain.settings.CoastAmounts.Slider;
import addterrain.settings.TerrainExtras;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** A whole world made with each of the coast sliders: each of them gets to the land (or to who asks for it). */
class CoastSlidersWorldTest {
   /** What a world's coasts are: their heights and sand, the headlands, the caves. */
   private record Coasts(java.util.List<Float> heights, int sandy, java.util.List<String> headlands, java.util.List<String> caves, float layers) {
   }

   private static Coasts coasts(TerrainExtras extras, boolean land, boolean planned) {
      ServerExtras.set(extras);
      GeneratorContext ctx = BigPassTest.withBigPass(BigPassTest.defaults);
      try {
         BigPass big = BigPass.of(ctx);
         java.util.List<Float> heights = new java.util.ArrayList<>();
         java.util.List<String> heads = new java.util.ArrayList<>(), caves = new java.util.ArrayList<>();
         int cells = 0, sandy = 0;
         for (int k = 0; k < 6400 && land && cells < 50; k++) {
            int gx = k % 80 - 40, gz = k / 80 - 40;
            if (Math.abs(big.shore().distance(gx * 256 + 128, gz * 256 + 128)) > 150.0F) {
               continue;
            }
            cells++;
            for (int q = 0; q < 256; q++) {
               int x = gx * 256 + q % 16 * 16, z = gz * 256 + q / 16 * 16;
               Cell c = new Cell();
               ctx.heightmap.applyTerrain(c, x, z);
               float h = (c.height - ctx.levels.water) / ctx.levels.unit;
               heights.add(h);
               sandy += big.sandAt(x, z, Math.round(h), new Headland[0]) ? 1 : 0;
            }
         }
         for (int k = 0; k < 3600 && planned; k++) {
            for (SeaCave c : big.seaCaves().square(k % 60 - 30, k / 60 - 30)) {
               caves.add(c.toString());
            }
            for (Headland h : big.headlands().square(k % 60 - 30, k / 60 - 30)) {
               heads.add(h + " " + h.openings.length + " " + h.minX + " " + h.maxX);
            }
         }
         return new Coasts(heights, sandy, heads, caves, big.rockLayers());
      } finally {
         ServerExtras.clear();
         ctx.close();
      }
   }

   @Test
   @DisplayName("Each newer slider gets to the world's coasts, and with none set they are what they were")
   void eachReachesTheWorld() {
      BigPassTest.world();
      try {
         Coasts plain = coasts(new TerrainExtras(Map.of(Feature.SEA_ARCHES, true)), true, true);
         assertTrue(plain.caves.size() > 2 && plain.headlands.size() > 5 && plain.sandy > 100, plain.caves + " " + plain.headlands + " " + plain.sandy);
         CoastAmounts ones = CoastAmounts.PLAIN;
         for (Slider s : Slider.values()) {
            ones = s == Slider.VARIATION ? ones : s.with(ones, s.plain());
         }
         assertEquals(plain, coasts(new TerrainExtras(Map.of(Feature.SEA_ARCHES, true), ones), true, true), "each set as it comes");
         for (Slider s : new Slider[] {Slider.CLIFF_HEIGHT, Slider.CLIFF_EROSION, Slider.BEACH_WIDTH, Slider.SEA_SLOPE, Slider.SAND_BARS, Slider.SEA_CAVES, Slider.CAVE_SIZE, Slider.HEADLAND_LENGTH,
            Slider.DOUBLE_ARCHES, Slider.ROCK_LAYERS, Slider.OVERHANG_MOST}) {
            boolean planned = s.group() == CoastAmounts.Group.CAVES || s.group() == CoastAmounts.Group.ROCKS;
            Coasts most = coasts(new TerrainExtras(Map.of(Feature.SEA_ARCHES, true), s.with(CoastAmounts.PLAIN, s.most())), !planned, planned);
            System.out.printf("SLIDERWORLD %s: sandy %d %d, headlands %d %d, caves %d %d%n", s.key(), plain.sandy, most.sandy, plain.headlands.size(), most.headlands.size(), plain.caves.size(), most.caves.size());
            switch (s) {
               case SEA_CAVES -> assertTrue(most.caves.size() > plain.caves.size(), s.key());
               case CAVE_SIZE -> assertNotEquals(plain.caves, most.caves, s.key());
               case HEADLAND_LENGTH, DOUBLE_ARCHES -> assertNotEquals(plain.headlands, most.headlands, s.key());
               case ROCK_LAYERS -> assertTrue(plain.layers == 1.0F && most.layers == 2.0F, s.key());
               default -> assertNotEquals(plain.heights, most.heights, s.key());
            }
            if (s == Slider.BEACH_WIDTH || s == Slider.SAND_BARS) {
               assertTrue(plain.sandy < most.sandy, s.key());
            }
         }
      } finally {
         BigPassTest.close();
      }
   }
}
