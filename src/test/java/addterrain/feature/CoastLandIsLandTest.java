package addterrain.feature;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Land the climate labelled coast that stands as high as a coastal mountain is land (no ocean biome, no shipwrecks on hills). */
class CoastLandIsLandTest {
    /** FTF's levels for a 256-high world with the sea at 63: heights are fractions of the world's height. */
    private static final float UNIT = 1.0F / 256.0F, WATER = 63.0F / 256.0F;

    private static float blocksOverWater(int blocks) {
        return WATER + blocks * UNIT;
    }

    @Test
    void coastFortyBlocksOverTheWaterIsLand() {
        assertTrue(CoastLandIsLand.isLand(true, blocksOverWater(40), WATER, UNIT));
    }

    @Test
    void coastThirtyBlocksOverTheWaterIsNot() {
        assertFalse(CoastLandIsLand.isLand(true, blocksOverWater(30), WATER, UNIT));
    }

    @Test
    void onlyCoastIsMoved() {
        assertFalse(CoastLandIsLand.isLand(false, blocksOverWater(40), WATER, UNIT));
    }

    @Test
    void whatFtfCallsLandStaysLand() {
        assertTrue(CoastLandIsLand.decide(true, false, blocksOverWater(0), WATER, UNIT));
        assertTrue(CoastLandIsLand.decide(false, true, blocksOverWater(40), WATER, UNIT));
        assertFalse(CoastLandIsLand.decide(false, true, blocksOverWater(30), WATER, UNIT));
        assertFalse(CoastLandIsLand.decide(false, false, blocksOverWater(40), WATER, UNIT));
    }
}
