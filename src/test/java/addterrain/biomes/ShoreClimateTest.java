package addterrain.biomes;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The dry edge of the sea gets the biome of the land beside it (world 68, 96640 -4210: a strip of arctic desert along a savanna). */
class ShoreClimateTest {
    private static final Climate.TargetPoint RAW = new Climate.TargetPoint(-9130, 3532, -1940, 8243, 0, -571);

    /** Land from z -4208 on (south), sea north of it. */
    private static Climate.TargetPoint sampled(int qx, int qz) {
        return new Climate.TargetPoint(3564, 1623, 2750, -4706, 2216, -602);
    }

    @Test
    @DisplayName("the nearest cell of land round a dry block of shore")
    void nearest() {
        assertArrayEquals(new int[] {96640 >> 2, -4208 >> 2}, ShoreClimate.land(96641, -4209, (x, z) -> z >= -4208));
        assertArrayEquals(new int[] {96640 >> 2, -4212 >> 2}, ShoreClimate.land(96641, -4211, (x, z) -> true));
        assertNull(ShoreClimate.land(96641, -4209, (x, z) -> false));
    }

    @Test
    @DisplayName("its climate as every other biome is chosen by, at the ground")
    void climate() {
        Climate.TargetPoint t = ShoreClimate.of(RAW, 96641, -4209, (x, z) -> z >= -4208, ShoreClimateTest::sampled);
        assertEquals(new Climate.TargetPoint(3564, 1623, 2750, -4706, 0, -602), t);
    }

    @Test
    @DisplayName("a rock in the sea without a cell of land near it: that climate's warmth and wetness, the shore's own rest")
    void alone() {
        Climate.TargetPoint t = ShoreClimate.of(RAW, 96641, -4209, (x, z) -> false, ShoreClimateTest::sampled);
        assertEquals(new Climate.TargetPoint(3564, 1623, -1940, -4706, 0, -602), t);
        assertNull(ShoreClimate.of(null, 0, 0, (x, z) -> true, ShoreClimateTest::sampled));
        assertSame(RAW, ShoreClimate.of(RAW, 0, 0, (x, z) -> true, null));
    }
}
