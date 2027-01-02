package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Streams that fall into the sea off our cliffs (the user's wish, 2027-01-02). */
class CliffFallsTest {
    @Test
    @DisplayName("what FreeTerraForged lays its tall streams with is where it is called")
    void theWorksAreThere() {
        assertTrue(CliffFalls.works(), "TallFalls has changed");
    }

    @Test
    @DisplayName("cliffs are tried from the best on, none near one tried or near a river's fall, and more of them for more")
    void spread() {
        List<CliffFalls.Spot> all = new java.util.ArrayList<>();
        for (int i = 0; i < 400; i++) {
            all.add(new CliffFalls.Spot(i * 50.0F, 0.0F, 0.0F, 1.0F, 15 + i % 20));
        }
        List<CliffFalls.Spot> some = CliffFalls.spread(all, 3L, 1.0F), more = CliffFalls.spread(all, 3L, 2.0F);
        assertTrue(more.size() > some.size(), some.size() + " " + more.size());
        for (CliffFalls.Spot a : some) {
            for (CliffFalls.Spot b : some) {
                assertTrue(a == b || Math.hypot(a.x() - b.x(), a.z() - b.z()) >= 300.0);
            }
        }
        assertEquals(0, CliffFalls.spread(all, 3L, 0.0F).size(), "none where the slider is at 0");
    }
}
