package addterrain.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import addterrain.settings.TerrainExtras;
import addterrain.settings.TerrainPack;
import addterrain.settings.WorldSettings;
import addterrain.stack.FilterSettings;
import addterrain.stack.types.TypeStack;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Additional Terrain page's state: where it starts, what Done stages, and the edits its pages make. */
class TerrainModelTest {
    @Test
    void newWorldStartsWithOurTypes() {
        TerrainModel m = TerrainModel.start(null, false);
        assertNotNull(m.settings());
        assertEquals("Base", m.types().get(0).name);
        assertTrue(m.types().stream().allMatch(t -> t.on));
    }

    @Test
    void everyTypeHasFiltersToEdit() {
        TerrainModel m = TerrainModel.start(null, false);
        int real = 0;
        for (var t : m.types()) {
            if (t.point || t.name.equals("Base") || t.name.equals("Realms") || t.name.equals("Fantasy")) {
                continue;
            }
            real++;
            for (String climate : t.climates) {
                for (String ground : t.grounds) {
                    FilterSettings.Pick p = m.pick(t.name, climate, ground);
                    assertTrue(p != null && p.filters.values().stream().filter(e -> e.strength > 0.0F).count() >= 2, t.name + " has no filters in " + climate + " " + ground);
                }
            }
        }
        assertEquals(36, real);
    }

    @Test
    void presetsAreOfferedLoadedAndUndone() {
        TerrainModel m = TerrainModel.start(null, false);
        for (String climate : addterrain.stack.types.TerrainType.CLIMATES) {
            for (String zone : java.util.List.of("mountains", "lowlands")) {
                var looks = TerrainModel.looks(climate, zone);
                assertFalse(looks.get(0).isEmpty(), "no preset for " + climate + " " + zone);
                var before = java.util.List.copyOf(m.filters("Base", climate, zone).keySet());
                m.load("Base", climate, zone, looks.get(0).get(0).filters());
                assertEquals(looks.get(0).get(0).filters().keySet(), m.filters("Base", climate, zone).keySet());
                assertTrue(m.canUndo("Base", climate, zone));
                m.undoLoad("Base", climate, zone);
                assertEquals(before, java.util.List.copyOf(m.filters("Base", climate, zone).keySet()));
            }
        }
    }

    @Test
    void recreateWithoutTerrainStaysPlain() {
        TerrainModel m = TerrainModel.start(null, true);
        assertNull(m.settings());
        assertTrue(m.types().isEmpty());
        m.on(true);
        assertNotNull(m.settings());
    }

    @Test
    void stagedSettingsWinAndGetTypes(@TempDir Path staging) throws Exception {
        FilterSettings old = TerrainPack.defaults();
        old.types = null;
        TerrainPack.writeInto(staging, old);
        TerrainModel m = TerrainModel.start(TerrainPack.readIn(staging).orElse(null), true);
        assertNotNull(m.settings().types, "settings from before there were types get the presets' types");
        assertEquals(old.types == null ? 43 : 0, m.types().size());
    }

    @Test
    void doneStagesTypesBesideFeatures(@TempDir Path staging) throws Exception {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.VILLAGE_FIT, true);
        TerrainModel m = TerrainModel.start(null, false);
        m.type("Realms").on = false;
        m.type("Zion").rarity = 6.0F;
        m.type("Fantasy").sprinkle = 0.5F;
        // as WorldPackHook.write does it
        WorldSettings.writePackInto(staging, new TerrainExtras(on));
        TerrainPack.writeInto(staging, m.settings());
        TerrainModel back = TerrainModel.start(TerrainPack.readIn(staging).orElse(null), true);
        assertFalse(back.type("Realms").on);
        assertEquals(6.0F, back.type("Zion").rarity);
        assertEquals(0.5F, back.type("Fantasy").sprinkle);
        assertTrue(WorldSettings.readPackIn(staging).on(Feature.VILLAGE_FIT), "the features stay beside the terrain");
        // and the other way round
        WorldSettings.writePackInto(staging, TerrainExtras.none());
        assertFalse(TerrainPack.readIn(staging).orElseThrow().types.get("Realms").on);
    }

    @Test
    void editingATypesFiltersActs() {
        TerrainModel m = TerrainModel.start(null, false);
        // Base's own preset for cold, wet ground everywhere is off: the climate's own filters act; edited, it is Base's own
        assertFalse(m.pick("Base", "cold_wet", "everywhere").on);
        Map<String, FilterSettings.StackEntry> f = m.filters("Base", "cold_wet", "everywhere");
        assertTrue(m.pick("Base", "cold_wet", "everywhere").on);
        assertTrue(f.containsKey("noise_ridged"));
        f.get("noise_ridged").strength = 1.5F;
        TypeStack ts = TypeStack.of(m.settings(), m.settings().types);
        int slot = ts.slotFor(2, m.settings().types.indexOf("Base"));
        assertEquals(1.5F, ts.settings.stack.get(FilterSettings.presetGroup("cold_wet", slot) + "/noise_ridged").strength);
        // a real place has no preset for steep ground: made empty (its land comes alone)
        assertNull(m.pick("Swiss Alps", "cold_wet", "steep"));
        assertTrue(m.filters("Swiss Alps", "cold_wet", "steep").isEmpty());
    }

    @Test
    void climatesAndGrounds() {
        TerrainModel m = TerrainModel.start(null, false);
        m.climate("Swiss Alps", "temperate_wet", true);
        assertTrue(m.type("Swiss Alps").climates.contains("temperate_wet"));
        assertEquals("swiss_alps", m.pick("Swiss Alps", "temperate_wet", "mountains").land, "its real land goes with it");
        TypeStack ts = TypeStack.of(m.settings(), m.settings().types);
        int alps = m.settings().types.indexOf("Swiss Alps"), base = m.settings().types.indexOf("Base");
        assertTrue(ts.slotFor(4, alps) != ts.slotFor(4, base), "it has a slot of its own there now");
        m.ground("Swiss Alps", "lowlands", true);
        assertNotNull(m.pick("Swiss Alps", "cold_wet", "lowlands"));
        assertEquals(java.util.List.of("mountains", "lowlands"), java.util.List.copyOf(m.type("Swiss Alps").grounds));
        m.climate("Swiss Alps", "cold_wet", false);
        assertFalse(m.type("Swiss Alps").climates.contains("cold_wet"));
    }

    @Test
    void theBigSwitchKeepsWhatWasChosen() {
        TerrainModel m = TerrainModel.start(null, false);
        assertTrue(m.on());
        m.types().get(0).rarity = 3.0F;
        m.on(false);
        assertFalse(m.on());
        assertNotNull(m.settings());
        assertFalse(addterrain.stack.FineTiles.needed(m.settings()));
        m.on(true);
        assertTrue(m.on());
        assertEquals(3.0F, m.types().get(0).rarity);
        // a world that had none starts from our presets
        TerrainModel none = TerrainModel.start(null, true);
        assertFalse(none.on());
        none.on(false);
        assertNull(none.settings());
        none.on(true);
        assertTrue(none.on());
        assertEquals("Base", none.types().get(0).name);
    }
}
