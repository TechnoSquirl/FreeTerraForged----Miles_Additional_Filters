package addterrain.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A monument (23 tall, three of water over it) is only built where the sea is deep enough to hold it. */
class OceanMonumentSeaLevelTest {
    private static final int SEA = 63;

    @Test
    void refusesWaterShallowerThanItsLimit() {
        // its floor must lie at least 26 under the sea; it may be sunk 8 into the sea floor for that
        assertTrue(OceanMonumentSeaLevel.deepEnough(SEA - 26 + 8, SEA));
        assertFalse(OceanMonumentSeaLevel.deepEnough(SEA - 26 + 9, SEA));
        assertFalse(OceanMonumentSeaLevel.deepEnough(SEA - 5, SEA));
        assertTrue(OceanMonumentSeaLevel.deepEnough(SEA - 40, SEA));
    }

    @Test
    void floorNeverHigherThanTheWaterAllows() {
        assertEquals(SEA - 26, OceanMonumentSeaLevel.floor(SEA - 20, SEA));
        assertEquals(SEA - 40, OceanMonumentSeaLevel.floor(SEA - 40, SEA));
    }
}
