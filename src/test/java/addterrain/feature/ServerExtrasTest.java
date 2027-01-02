package addterrain.feature;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import addterrain.settings.TerrainExtras;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The running world's settings, for hooks that have no registry of their own; none (all off) when no world runs. */
class ServerExtrasTest {
    @AfterEach
    void closed() {
        ServerExtras.clear();
    }

    @Test
    void offWithoutAWorld() {
        for (Feature f : Feature.values()) {
            assertFalse(ServerExtras.on(f));
        }
    }

    @Test
    void theWorldsFeaturesWhileItRuns() {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.COAST_LAND_IS_LAND, true);
        ServerExtras.set(new TerrainExtras(on));
        assertTrue(ServerExtras.on(Feature.COAST_LAND_IS_LAND));
        assertTrue(CoastLandIsLand.on());
        assertFalse(ServerExtras.on(Feature.VILLAGE_FIT));
        ServerExtras.clear();
        assertFalse(ServerExtras.on(Feature.COAST_LAND_IS_LAND));
        assertFalse(CoastLandIsLand.on());
    }
}
