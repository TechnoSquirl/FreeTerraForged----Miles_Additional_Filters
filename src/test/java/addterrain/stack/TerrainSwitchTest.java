package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.settings.TerrainPack;
import org.junit.jupiter.api.Test;

/** The big switch for our terrain: off, its types and filters do nothing, and our coasts are made all the same where they are on. */
class TerrainSwitchTest {
    @Test
    void coastsStandAlone() {
        FilterSettings s = TerrainPack.defaults();
        assertSame(s, Terrain.acting(s, true));
        assertSame(s, Terrain.acting(s, false));
        s.enabled = false;
        assertNull(Terrain.acting(s, false));
        FilterSettings coast = Terrain.acting(s, true);
        assertTrue(coast.enabled && coast.runOrder().isEmpty() && coast.picks.isEmpty());
        assertTrue(coast.typesOrDefault().list.isEmpty());
        assertFalse(coast.extras.gullies);
        // a world made without our mod stays as it is
        assertNull(Terrain.acting(null, true));
    }
}
