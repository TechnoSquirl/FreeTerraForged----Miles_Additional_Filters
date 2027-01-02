package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The sea's floor gets rockier towards what stands in it; by boxes round each rock it broke off along a dead straight line (world 68, 97201 -2660). */
class NearnessTest {
    @Test
    @DisplayName("it falls off evenly all round, with no edge anywhere")
    void noEdges() {
        Nearness n = new Nearness((x, z) -> Math.hypot(x - 3, z + 5) < 18.0);
        assertTrue(n.at(3, -5) > 0.95);
        assertEquals(0.0, n.at(140, 0));
        for (int z = -130; z < 130; z++) {
            for (int x = -130; x < 130; x++) {
                assertTrue(Math.abs(n.at(x + 1, z) - n.at(x, z)) < 0.03 && Math.abs(n.at(x, z + 1) - n.at(x, z)) < 0.03, "an edge at " + x + " " + z);
            }
        }
        // as far to every side
        assertEquals(n.at(3 + 50, -5), n.at(3, -5 - 50), 0.12);
        assertEquals(n.at(3 + 36, -5 + 36), n.at(3 - 50, -5), 0.15);
    }
}
