package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.stack.filter.TerrainStack;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Filters that act by the slope of the ground judge it from the ground at large, or bumpy land turns into speckle (world 50, 106293 -3706). */
class SpeckleTest {
    private static double rough(float[] h, int n) {
        double sum = 0;
        int k = 0;
        for (int z = 40; z < n - 40; z++) {
            for (int x = 40; x < n - 40; x++) {
                int i = z * n + x;
                sum += Math.abs(4 * h[i] - h[i - 1] - h[i + 1] - h[i - n] - h[i + n]) / 4;
                k++;
            }
        }
        return sum / k;
    }

    @ParameterizedTest
    @ValueSource(strings = {"terrace_steep", "rocky_cliffs", "rocky_layers"})
    @DisplayName("On bumpy sloping land a filter that acts by slope makes no speckle")
    void noSpeckle(String id) throws Exception {
        StackFiltersTest.world();
        var levels = StackFiltersTest.context().levels;
        String entry = "{\"size\":0.6,\"shape\":0.4,\"a\":0.39,\"b\":0.21,\"strength\":0.73}";
        FilterSettings settings = FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
            "{\"enabled\":true,\"extras\":{\"gullies\":false},\"stack\":{\"" + id + "\":" + entry + "},\"order\":[\"" + id + "\"]}")).getOrThrow();
        TerrainStack stack = new TerrainStack(settings, levels, 7);
        int n = FineTiles.TOTAL;
        Cell[] cells = new Cell[n * n];
        float[] was = new float[n * n], now = new float[n * n];
        java.util.Random r = new java.util.Random(5);
        for (int i = 0; i < cells.length; i++) {
            int x = i % n, z = i / n;
            was[i] = 12.0F + 0.42F * x + 4.0F * (float) Math.sin(z / 30.0) + 0.9F * (r.nextFloat() - 0.5F);
            cells[i] = new Cell();
            cells[i].height = levels.water + was[i] * levels.unit;
            cells[i].temperature = 0.5F;
            cells[i].moisture = 0.7F;
            cells[i].riverMask = 1.0F;
        }
        stack.apply(new FineTiles.Grid(0, 0, cells), null);
        double moved = 0;
        for (int i = 0; i < now.length; i++) {
            now[i] = (cells[i].height - levels.water) / levels.unit;
            moved += Math.abs(now[i] - was[i]) / now.length;
        }
        System.out.printf("SPECKLE %s: rough %.3f to %.3f, moved %.2f%n", id, rough(was, n), rough(now, n), moved);
        assertTrue(moved > 0.05, "the filter does nothing: " + moved);
        // (the rocky ones crinkle the ground on purpose, a little)
        assertTrue(rough(now, n) < (id.startsWith("rocky") ? 1.6 : 1.25) * rough(was, n), "rougher: " + rough(was, n) + " to " + rough(now, n));
    }
}
