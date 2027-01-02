package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The fine pass fades out toward water: none of it at the water's edge, all of it from FADE blocks off. */
class FadeTest {
    @Test
    @DisplayName("Nothing at the water, everything from 20 blocks off, rising smoothly between")
    void fadeShape() {
        assertEquals(20.0F, FineTiles.FADE);
        assertEquals(0.0F, FineTiles.fade(0.0F));
        assertEquals(0.0F, FineTiles.fade(1.0F));
        assertEquals(1.0F, FineTiles.fade(20.0F));
        assertEquals(1.0F, FineTiles.fade(100.0F));
        float last = 0.0F;
        for (float d = 0.0F; d <= 22.0F; d += 0.25F) {
            float f = FineTiles.fade(d);
            assertTrue(f >= last, "rises at " + d);
            // never a step of more than a twentieth over a quarter block
            assertTrue(f - last <= 0.05F, "smooth at " + d);
            last = f;
        }
        assertTrue(FineTiles.fade(10.0F) > 0.3F && FineTiles.fade(10.0F) < 0.7F);
    }

    @Test
    @DisplayName("The distance to water is the chamfer distance, the same in every window that sees far enough")
    void distances() {
        int n = 64;
        boolean[] wet = new boolean[n * n];
        // a river along z at x = 30, and a lake round (50, 50)
        for (int z = 0; z < n; z++) {
            wet[z * n + 30] = true;
        }
        for (int z = 47; z <= 53; z++) {
            for (int x = 47; x <= 53; x++) {
                wet[z * n + x] = true;
            }
        }
        float[] d = FineTiles.toWater(wet, n, 100.0F);
        assertEquals(0.0F, d[10 * n + 30]);
        assertEquals(12.0F, d[10 * n + 18], 1.0E-4F);
        assertEquals(3.0F, d[50 * n + 56], 1.0E-4F);
        assertEquals(3.0F * 1.4142F, d[44 * n + 44], 1.0E-3F);
        // a window cut from the middle, with 22 blocks round the places compared: the same distances there
        int m = 56, o = 4;
        boolean[] part = new boolean[m * m];
        for (int z = 0; z < m; z++) {
            for (int x = 0; x < m; x++) {
                part[z * m + x] = wet[(z + o) * n + x + o];
            }
        }
        float[] e = FineTiles.toWater(part, m, FineTiles.FADE + 2.0F);
        for (int z = 22; z < m - 22; z++) {
            for (int x = 22; x < m - 22; x++) {
                float whole = Math.min(FineTiles.FADE + 2.0F, d[(z + o) * n + x + o]);
                assertEquals(FineTiles.fade(whole), FineTiles.fade(e[z * m + x]), 1.0E-5F, "at " + x + " " + z);
            }
        }
    }

    @Test
    @DisplayName("Fading leaves the water and its edge exactly as FreeTerraForged's filters made them, and the land away from it as the stack did")
    void fadeToward() {
        Cell[] cells = new Cell[3];
        float[] ftf = {10.0F, 20.0F, 30.0F}, ero = {0.1F, 0.2F, 0.3F}, sed = {0.0F, 0.5F, 1.0F};
        for (int i = 0; i < 3; i++) {
            cells[i] = new Cell();
            cells[i].height = ftf[i] + 8.0F;
            cells[i].heightErosion = ero[i] + 1.0F;
            cells[i].sediment = sed[i] - 1.0F;
        }
        FineTiles.fadeToward(cells, new float[] {0.0F, 0.5F, 1.0F}, ftf, ero, sed);
        assertEquals(10.0F, cells[0].height);
        assertEquals(0.1F, cells[0].heightErosion);
        assertEquals(0.0F, cells[0].sediment);
        assertEquals(24.0F, cells[1].height, 1.0E-5F);
        assertEquals(0.7F, cells[1].heightErosion, 1.0E-5F);
        assertEquals(0.0F, cells[1].sediment, 1.0E-5F);
        assertEquals(38.0F, cells[2].height);
    }
}
