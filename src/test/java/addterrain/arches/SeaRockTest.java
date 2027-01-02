package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What lies on the rocks and islands we raise out of the sea (world 68, 97079 -2734: red sand, dirt and mud in spots on every stack). */
class SeaRockTest {
    private static SeaRock.Cover on(int over, int drop, boolean grassy, boolean broad) {
        return SeaRock.on(over, drop, grassy, broad);
    }

    @Test
    @DisplayName("steep, low or narrow rock is bare, whatever the biome lays on it")
    void bare() {
        assertEquals(SeaRock.Cover.ROCK, on(12, 5, true, true), "a side");
        assertEquals(SeaRock.Cover.ROCK, on(3, 0, true, true), "washed over");
        assertEquals(SeaRock.Cover.ROCK, on(14, 1, false, false), "a stack's top in dry country");
    }

    @Test
    @DisplayName("mud, earth, red sand and moss are what is cleaned off; sand, rock, mud bricks and grass are not")
    void muddy() {
        for (String b : new String[]{"packed_mud", "mud", "dirt", "coarse_dirt", "rooted_dirt", "red_sand", "moss_block", "sandy_soil"}) {
            org.junit.jupiter.api.Assertions.assertTrue(SeaRock.muddy(b), b);
        }
        for (String b : new String[]{"sand", "stone", "mud_bricks", "packed_mud_brick_stairs", "grass_block", "mossy_cobblestone", "calcite"}) {
            org.junit.jupiter.api.Assertions.assertFalse(SeaRock.muddy(b), b);
        }
    }

    @Test
    @DisplayName("grass stays on level tops, and a broad dry island has sand, not red earth in spots")
    void covered() {
        assertEquals(SeaRock.Cover.KEEP, on(14, 1, true, false));
        assertEquals(SeaRock.Cover.SAND, on(9, 1, false, true));
        assertEquals(SeaRock.Cover.KEEP, on(0, 0, false, false), "under the sea it is left alone");
    }
}
