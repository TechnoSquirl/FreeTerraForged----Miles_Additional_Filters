package addterrain.biomes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ColumnBiomesTest {
    private static final int LOW = -16, TOP = 239;

    /** Every cell of a chunk, in the order it is filled: as worked out, or not the same. */
    private static int fill(ColumnBiomes<String> c, java.util.function.Function<int[], String> real, int ground) {
        AtomicInteger asked = new AtomicInteger();
        for (int y0 = LOW; y0 <= TOP; y0 += 4) {
            for (int x = 0; x < 4; x++) {
                for (int y = y0; y < y0 + 4; y++) {
                    for (int z = 0; z < 4; z++) {
                        int qx = 40 + x, qz = -80 + z, clear = ground + x;
                        String got = c.at(qx, y, qz, () -> clear, q -> {
                            asked.incrementAndGet();
                            return real.apply(new int[] {qx, q, qz});
                        });
                        assertEquals(real.apply(new int[] {qx, y, qz}), got, qx + " " + y + " " + qz);
                    }
                }
            }
        }
        return asked.get();
    }

    @Test
    @DisplayName("Over the ground a column's biome is worked out twice, under it in every cell, and all are as worked out one by one")
    void skyOnce() {
        ColumnBiomes<String> c = new ColumnBiomes<>(TOP);
        int asked = fill(c, p -> p[1] < 30 + (p[0] & 3) ? "cave" + (p[1] * 7 & 3) : ("land" + (p[0] + p[2])).intern(), 30);
        int under = 0;
        for (int x = 0; x < 4; x++) {
            under += 4 * (30 + x - LOW);
        }
        assertEquals(under + 32, asked);
        assertEquals(16 * (TOP - LOW + 1) - asked + 16, c.kept());
    }

    @Test
    @DisplayName("Where the sky has another biome than the ground every cell is asked")
    void otherAbove() {
        int asked = fill(new ColumnBiomes<>(TOP), p -> p[1] > 100 ? "high" : "low", 30);
        assertTrue(asked >= 16 * (TOP - LOW + 1), "asked " + asked);
    }
}
