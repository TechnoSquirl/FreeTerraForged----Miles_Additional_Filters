package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The big pass's curves: they only ever lower the land, and the land after them still rises with the land before. */
class SinkTest {
    @Test
    @DisplayName("Every shipped curve lowers or leaves the land, never raises it, at every height")
    void lowersOnly() {
        Map<String, float[]> curves = Sink.shipped();
        assertFalse(curves.isEmpty());
        for (Map.Entry<String, float[]> e : curves.entrySet()) {
            for (float h = 0.0F; h < 400.0F; h += 1.0F) {
                assertTrue(Sink.at(e.getValue(), h) <= 0.0F, e.getKey() + " raises land at " + h);
                assertTrue(h + 1 + Sink.at(e.getValue(), h + 1) >= h + Sink.at(e.getValue(), h), e.getKey() + " folds the land over at " + h);
            }
        }
    }

    @Test
    @DisplayName("A curve that would raise land is held at 0 there")
    void clamped() {
        float[] c = new float[Sink.POINTS];
        for (int i = 0; i < c.length; i++) {
            c[i] = i % 2 == 0 ? 5.0F : -3.0F;
        }
        float[] m = Sink.monotone(c);
        assertEquals(0.0F, m[0]);
        for (float v : m) {
            assertTrue(v <= 0.0F);
        }
    }
}
