package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

/** Places kept in hash maps: packed as they are, x and z of a whole diagonal fell into one slot, which every core then had to queue at. */
class KeysTest {
    @Test
    void placesNearOneAnotherSpreadOverTheSlots() {
        for (int[] at : new int[][] {{0, 0}, {-120, 130}, {100000, -100000}}) {
            int[] slots = new int[1 << 15];
            HashSet<Long> all = new HashSet<>();
            int most = 0;
            for (int x = -64; x < 64; x++) {
                for (int z = -64; z < 64; z++) {
                    long k = Keys.of(at[0] + x, at[1] + z);
                    all.add(k);
                    int h = Long.hashCode(k);
                    most = Math.max(most, ++slots[(h ^ h >>> 16) & slots.length - 1]);
                }
            }
            assertEquals(128 * 128, all.size(), "every place its own key");
            // (from eight on a slot becomes a tree, which its readers lock)
            assertTrue(most < 8, "at " + at[0] + " " + at[1] + " one slot holds " + most);
        }
    }

    @Test
    void theyLeadBackToTheirPlace() {
        for (int[] p : new int[][] {{0, 0}, {-1, 5}, {123456, -654321}, {Integer.MIN_VALUE, Integer.MAX_VALUE}}) {
            long k = Keys.of(p[0], p[1]);
            assertEquals(p[0], Keys.x(k));
            assertEquals(p[1], Keys.z(k));
        }
    }
}
