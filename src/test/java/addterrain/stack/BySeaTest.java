package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BySeaTest {
    /** World 49's coast at 112552 -3976: a cliff up to 33, then a plateau rising inland. */
    static float coast(int x) {
        return x <= 0 ? -10.0F : x < 20 ? 1.65F * x : 33.0F + 0.34F * (x - 20);
    }

    @Test
    @DisplayName("No rib along the shore: a filter that sinks a coast's plateau by 40 leaves land that never falls away behind its edge")
    void noRib() {
        int n = 320;
        float[] d = BySea.distance((x, z) -> coast(x), 0, 0, n);
        float edge = 0, worst = 0;
        for (int x = 1; x < 200; x++) {
            float was = coast(x), sunk = Math.min(was, 6.0F), h = was - BySea.kept(was - sunk, d[x]);
            // as the fine pass lays it: none of the filters at the water, whole from FADE on
            h = was + (h - was) * FineTiles.fade(x);
            edge = Math.max(edge, h);
            worst = Math.max(worst, edge - h);
        }
        System.out.printf("behind the shore the land falls %.1f at most (before: 13 and more)%n", worst);
        assertTrue(worst < 3.0F, "falls " + worst + " behind the edge");
    }

    @Test
    @DisplayName("No bank along a river: land the filters sink by 15 falls away behind it gently, no steeper than one in two")
    void noBank() {
        float before = 0, worst = 0;
        for (int x = 1; x < 80; x++) {
            float low = BySea.byWater(15.0F, x) * FineTiles.fade(x);
            worst = Math.max(worst, low - before);
            before = low;
        }
        assertEquals(15.0F, before, 0.0F);
        assertTrue(worst < 0.5F, "falls " + worst + " a block behind the bank");
    }

    @Test
    @DisplayName("Small gullies by the sea stay, and far inland the filters are whole")
    void detailAndInland() {
        assertTrue(BySea.kept(2.0F, 5.0F) > 1.5F);
        assertEquals(40.0F, BySea.kept(40.0F, BySea.TO), 0.0F);
        assertEquals(-BySea.kept(3.0F, 10.0F), BySea.kept(-3.0F, 10.0F), 0.0F);
        assertNull(BySea.distance((x, z) -> 20.0F, 0, 0, 320));
    }
}
