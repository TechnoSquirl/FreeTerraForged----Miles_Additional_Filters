package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What is kept of the land: full, it was wiped whole, and planning a big continent's rivers worked the same coast out six times over. */
class StoreTest {
    @Test
    void whatIsAskedForAgainStaysThoughItRunsFull() {
        Store<Integer> store = new Store<>(100);
        for (int i = 0; i < 5000; i++) {
            store.put(Keys.of(i, 0), i);
            for (int k = 0; k <= Math.min(i, 9); k++) {
                assertEquals(k, store.get(Keys.of(k, 0)), "asked for all the time, after " + i);
            }
            assertTrue(store.size() <= 202, "it holds " + store.size());
        }
        assertNull(store.get(Keys.of(500, 0)), "long not asked for");
        assertNotNull(store.get(Keys.of(4999, 0)));
        store.clear();
        assertEquals(0, store.size());
        assertNull(store.get(Keys.of(4999, 0)));
    }
}
