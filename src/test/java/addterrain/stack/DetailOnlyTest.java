package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The fine pass keeps only the detail of the filters' change: the change at large is the big pass's. */
class DetailOnlyTest {
    private static Cell[] cells(int n, java.util.function.IntBinaryOperator change, float[] was) {
        Cell[] c = new Cell[n * n];
        for (int i = 0; i < c.length; i++) {
            c[i] = new Cell();
            was[i] = 100.0F + (i % n) * 0.1F;
            c[i].height = was[i] + change.applyAsInt(i % n, i / n) / 10.0F;
        }
        return c;
    }

    @Test
    @DisplayName("A change the same everywhere (lowering the land at large) is taken out whole")
    void evenChangeGoes() {
        int n = 96;
        float[] was = new float[n * n];
        Cell[] c = cells(n, (x, z) -> -120, was);
        FineTiles.detailOnly(c, was, n, Sink.SIGMA);
        for (int i = 0; i < c.length; i++) {
            assertEquals(was[i], c[i].height, 1.0E-3F);
        }
    }

    @Test
    @DisplayName("A change of single blocks (a crack, a spike) is kept nearly whole, and a slow slope of change goes")
    void detailStays() {
        int n = 128;
        float[] was = new float[n * n];
        Cell[] c = cells(n, (x, z) -> (x == 64 && z == 64 ? -50 : 0) + x * 2, was);
        FineTiles.detailOnly(c, was, n, Sink.SIGMA);
        float crack = c[64 * n + 64].height - was[64 * n + 64];
        assertTrue(crack < -4.9F && crack > -5.1F, "the crack keeps its depth: " + crack);
        // the slope of change (0.2 a block) goes inside, where the smoothing sees whole round
        for (int z = 40; z < 90; z++) {
            for (int x = 40; x < 90; x++) {
                if (Math.abs(x - 64) + Math.abs(z - 64) > 6) {
                    assertEquals(was[z * n + x], c[z * n + x].height, 0.02F, "at " + x + " " + z);
                }
            }
        }
    }

    @Test
    @DisplayName("A lift of the land at large is left out, a lowering at large and single-block detail stay")
    void noRaiseAtLarge() {
        int n = 96;
        float[] was = new float[n * n];
        Cell[] up = cells(n, (x, z) -> 80 + (x == 48 && z == 48 ? 30 : 0), was);
        FineTiles.noRaiseAtLarge(up, was, n, Sink.SIGMA);
        assertEquals(was[10 * n + 10], up[10 * n + 10].height, 1.0E-3F, "an even lift goes");
        assertTrue(up[48 * n + 48].height - was[48 * n + 48] > 2.9F, "the bump stays");
        float[] was2 = new float[n * n];
        Cell[] down = cells(n, (x, z) -> -80, was2);
        FineTiles.noRaiseAtLarge(down, was2, n, Sink.SIGMA);
        assertEquals(was2[10 * n + 10] - 8.0F, down[10 * n + 10].height, 1.0E-3F, "an even lowering stays");
    }
}
