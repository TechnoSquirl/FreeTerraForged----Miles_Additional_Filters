package addterrain.biomes;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** When the biome pack joins the game: with Still Life and Nature's Spirit, and never beside the old add-on. */
class OurBiomesTest {
    @Test
    void packNeedsStillLifeAndNaturesSpirit() {
        assertTrue(OurBiomes.packWanted(Set.of("mr_still_life", "natures_spirit", "freeterraforged")::contains));
        assertFalse(OurBiomes.packWanted(Set.of("natures_spirit")::contains));
        assertFalse(OurBiomes.packWanted(Set.of("mr_still_life")::contains));
    }

    @Test
    void stepsAsideForTheOldAddOn() {
        assertFalse(OurBiomes.packWanted(Set.of("mr_still_life", "natures_spirit", "still_life_wythers")::contains));
    }
}
