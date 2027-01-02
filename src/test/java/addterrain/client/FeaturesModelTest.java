package addterrain.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import addterrain.settings.CoastAmounts;
import addterrain.settings.TerrainExtras;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Additional Features page: one yes/no per feature; later-phase features can't be ticked yet. */
class FeaturesModelTest {
    @Test
    void phaseThreeNotTickable() {
        FeaturesModel model = new FeaturesModel(TerrainExtras.none());
        assertFalse(model.available(Feature.CLIFFS));
        model.toggle(Feature.CLIFFS);
        assertFalse(model.extras().on(Feature.CLIFFS));
    }

    @Test
    void toggleRoundTrip() {
        FeaturesModel model = new FeaturesModel(TerrainExtras.none());
        assertTrue(model.available(Feature.VILLAGE_FIT));
        model.toggle(Feature.VILLAGE_FIT);
        assertTrue(model.extras().on(Feature.VILLAGE_FIT));
        model.toggle(Feature.VILLAGE_FIT);
        assertFalse(model.extras().on(Feature.VILLAGE_FIT));
    }

    @Test
    void recreateKeepsSettings() {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.DEEP_MONUMENTS, true);
        TerrainExtras world = new TerrainExtras(on);
        assertEquals(world, new FeaturesModel(world).extras());
    }

    @Test
    void newWorldStartsWithThePhaseOneFixesOn() {
        TerrainExtras start = FeaturesModel.start(null, false).extras();
        for (Feature f : Feature.values()) {
            assertEquals(FeaturesModel.AVAILABLE.contains(f), start.on(f), f.key());
        }
        assertEquals(FeaturesModel.AVAILABLE.size(), start.features().size());
    }

    @Test
    void reCreateOfAWorldWithoutOurPackStaysOff() {
        assertEquals(TerrainExtras.none(), FeaturesModel.start(null, true).extras());
    }

    @Test
    void reCreateAndASecondOpeningKeepWhatIsStaged() {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.PACK_ORDER, true);
        TerrainExtras staged = new TerrainExtras(on);
        assertEquals(staged, FeaturesModel.start(staged, true).extras());
        assertEquals(staged, FeaturesModel.start(staged, false).extras());
        assertEquals(TerrainExtras.none(), FeaturesModel.start(TerrainExtras.none(), false).extras());
    }

    @Test
    void coastSliders(@TempDir Path folder) throws Exception {
        // a new world starts with some variation, a Re-Create with what the old world had
        assertEquals(CoastAmounts.NEW, FeaturesModel.start(null, false).coast());
        assertEquals(CoastAmounts.PLAIN, FeaturesModel.start(null, true).coast());
        FeaturesModel model = FeaturesModel.start(null, false);
        assertFalse(model.preset(folder, "mine"));
        model.coast(CoastAmounts.Slider.ARCHES, 2.5F);
        assertEquals(2.5F, model.extras().coast().arches());
        // the page opened again with the same preset: as set
        assertFalse(model.preset(folder, "mine"));
        assertEquals(2.5F, model.coast().arches());
        model.keep(folder, "mine");
        // the next world: taken over with the preset, not with another
        FeaturesModel next = FeaturesModel.start(null, false);
        assertFalse(next.preset(folder, "other"));
        assertEquals(CoastAmounts.NEW, next.coast());
        assertTrue(next.preset(folder, "mine"));
        assertEquals(2.5F, next.coast().arches());
        // a Re-Create keeps the old world's, and leaves the preset's alone
        FeaturesModel again = FeaturesModel.start(new TerrainExtras(Map.of(), CoastAmounts.PLAIN), true);
        assertFalse(again.preset(folder, "mine"));
        assertEquals(CoastAmounts.PLAIN, again.coast());
        again.keep(folder, "mine");
        assertEquals(2.5F, CoastAmounts.kept(folder, "mine").orElseThrow().arches());
    }
}
