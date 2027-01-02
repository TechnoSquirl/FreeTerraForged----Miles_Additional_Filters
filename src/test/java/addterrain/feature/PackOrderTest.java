package addterrain.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** On a dedicated server FTF's preset pack goes last, as the create-world screen puts it, the others keeping their order. */
class PackOrderTest {
    private static final String PRESET = "file/freeterraforged-preset.zip";

    @Test
    void presetPackLast() {
        assertEquals(List.of("vanilla", "mod:still_life", "file/additional-terrain.zip", PRESET),
            PackOrder.presetLast(List.of("vanilla", PRESET, "mod:still_life", "file/additional-terrain.zip"), PRESET));
    }

    @Test
    void withoutThePresetPackNothingMoves() {
        List<String> packs = List.of("vanilla", "mod:still_life");
        assertEquals(packs, PackOrder.presetLast(packs, PRESET));
    }

    /** A new world that gets our defaults has no pack of ours yet when its packs are picked: the preset must go last all the same. */
    @Test
    void newWorldGettingTheDefaultsWantsThePresetLast() {
        List<String> picked = List.of("vanilla", PRESET, "mod:still_life", "mod:still_life_naturalized");
        assertTrue(PackOrder.wantedByDefaults(picked, true, true, true));
        // not a new world, defaults not given here (a dedicated server), or PACK_ORDER off in the defaults: the order is left
        assertFalse(PackOrder.wantedByDefaults(picked, false, true, true));
        assertFalse(PackOrder.wantedByDefaults(picked, true, false, true));
        assertFalse(PackOrder.wantedByDefaults(picked, true, true, false));
        // a world with our pack decides by the pack's own switch (wanted), and one without FTF's preset has nothing to move
        assertFalse(PackOrder.wantedByDefaults(List.of("vanilla", PRESET, "file/additional-terrain.zip"), true, true, true));
        assertFalse(PackOrder.wantedByDefaults(List.of("vanilla", "mod:still_life"), true, true, true));
    }
}
