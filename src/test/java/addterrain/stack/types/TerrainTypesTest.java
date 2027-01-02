package addterrain.stack.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.settings.TerrainPack;
import addterrain.stack.FilterSettings;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The terrain types made from our presets, their codec, and the stack settings made from them. */
class TerrainTypesTest {
    @Test
    @DisplayName("A new world starts with every preset as a type, all on, Base the likeliest, the point-like ones last")
    void defaults() {
        FilterSettings s = TerrainPack.defaults();
        TerrainTypes t = s.types;
        assertNotNull(t);
        assertEquals("Base", t.list.get(0).name);
        assertEquals(List.of("Base", "Realms", "Fantasy"), t.list.subList(0, 3).stream().map(x -> x.name).toList());
        assertEquals(3 + 36 + 4, t.list.size(), "Base, Realms, Fantasy, 36 real places and 4 point-like types");
        assertTrue(t.list.stream().allMatch(x -> x.on));
        TerrainType alps = t.get("Swiss Alps");
        assertEquals(List.of("cold_wet"), List.copyOf(alps.climates));
        assertEquals(List.of("mountains"), List.copyOf(alps.grounds));
        assertEquals(TerrainType.CLIMATES, List.copyOf(t.get("Base").climates));
        assertEquals(TerrainType.GROUNDS, List.copyOf(t.get("Realms").grounds));
        assertTrue(t.get("Base").rarity > alps.rarity);
        assertTrue(t.get("Volcanoes").point && t.get("Glaciers").point && t.get("Islands").point && t.get("Cliff coasts").point);
        assertEquals(List.of("cold_dry", "cold_wet"), List.copyOf(t.get("Glaciers").climates));
    }

    @Test
    @DisplayName("Types round-trip through the world's settings, on/off, rarity, sprinkle, climates and ground kept")
    void codec() {
        FilterSettings s = TerrainPack.defaults();
        s.types.get("Realms").on = false;
        s.types.get("Zion").rarity = 7.5F;
        s.types.get("Fantasy").sprinkle = 0.4F;
        s.types.get("Base").climates.remove("hot_dry");
        s.types.get("Base").grounds.remove("lowlands");
        JsonElement json = FilterSettings.CODEC.encodeStart(JsonOps.INSTANCE, s).getOrThrow();
        FilterSettings back = FilterSettings.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(s.types.list.size(), back.types.list.size());
        for (int i = 0; i < s.types.list.size(); i++) {
            TerrainType a = s.types.list.get(i), b = back.types.list.get(i);
            assertEquals(a.name, b.name);
            assertEquals(a.on, b.on);
            assertEquals(a.rarity, b.rarity);
            assertEquals(a.sprinkle, b.sprinkle);
            assertEquals(a.climates, b.climates);
            assertEquals(a.grounds, b.grounds);
            assertEquals(a.point, b.point);
        }
        assertFalse(back.types.get("Realms").on);
        assertEquals(7.5F, back.types.get("Zion").rarity);
        assertEquals(FilterSettings.CODEC.encodeStart(JsonOps.INSTANCE, back).getOrThrow(), json, "the same again");
        // settings saved before there were types read as none: they act as they were made
        FilterSettings old = FilterSettings.CODEC.parse(JsonOps.INSTANCE, FilterSettings.CODEC.encodeStart(JsonOps.INSTANCE, FilterSettings.makeDefault()).getOrThrow()).getOrThrow();
        assertNull(old.types);
    }

    @Test
    @DisplayName("The stack gets a slot per type and climate: Base with the climate's own filters, a real place with its land and light filters of its own")
    void typeStack() {
        FilterSettings s = TerrainPack.defaults();
        TypeStack ts = TypeStack.of(s, s.types);
        int coldWet = 2, alps = s.types.indexOf("Swiss Alps"), base = s.types.indexOf("Base"), realms = s.types.indexOf("Realms");
        int alpsSlot = ts.slotFor(coldWet, alps), baseSlot = ts.slotFor(coldWet, base);
        assertTrue(alpsSlot > 0 && baseSlot > 0 && alpsSlot != baseSlot);
        assertEquals("swiss_alps", ts.land(1, alps, Placement.MOUNTAINS));
        assertEquals("made_realms_cold_wet", ts.land(1, realms, Placement.MOUNTAINS));
        assertEquals("made_realms_cold_wet_low", ts.land(1, realms, Placement.LOWLANDS));
        assertNull(ts.land(1, base, Placement.MOUNTAINS));
        String alpsName = FilterSettings.presetGroup("cold_wet", alpsSlot), baseName = FilterSettings.presetGroup("cold_wet", baseSlot);
        assertEquals(java.util.Set.of(alpsName + "@mountains/rocky_sharp", alpsName + "@mountains/ridged"), java.util.Set.copyOf(ts.settings.stack.keySet().stream()
            .filter(k -> k.startsWith(alpsName + "/") || k.startsWith(alpsName + "@")).toList()), "the Alps have their own filters, none of the climate's");
        assertTrue(ts.settings.stack.containsKey(baseName + "/noise_ridged"), "Base has the climate's own filters");
        assertTrue(ts.settings.stack.containsKey(baseName + "@mountains/inflate"), "and its mountains preset");
        assertTrue(ts.settings.stack.keySet().stream().noneMatch(k -> k.startsWith("cold_wet/") || k.startsWith("cold_wet@")), "slot 0 (no type) has none");
        // Base, Realms and Fantasy have the same filters: one slot, run once; every real place another
        assertEquals(baseSlot, ts.slotFor(coldWet, realms));
        assertTrue(alpsSlot != ts.slotFor(coldWet, s.types.indexOf("Norway fjords")));
        // where its area runs on into another climate, a real place keeps its own filters (Base's never act on it)
        for (int g = 1; g <= 6; g++) {
            for (TerrainType t : s.types.list) {
                int slot = ts.slotFor(g, s.types.indexOf(t.name));
                if (TerrainTypes.real(land(s, t))) {
                    String name = FilterSettings.presetGroup(addterrain.stack.filter.TerrainStack.GROUPS[g], slot);
                    var own = addterrain.stack.PlaceFilters.of(land(s, t), t.climates.iterator().next()).keySet();
                    var has = ts.settings.stack.keySet().stream().filter(k -> k.startsWith(name + "@mountains/")).map(k -> k.substring(k.indexOf('/') + 1)).collect(java.util.stream.Collectors.toSet());
                    assertEquals(own, has, t.name + " in climate " + g);
                }
            }
        }
        // switched off: no slot of its own
        s.types.get("Swiss Alps").on = false;
        TypeStack off = TypeStack.of(s, s.types);
        assertEquals(off.slotFor(coldWet, base), off.slotFor(coldWet, alps));
        assertEquals(-1, off.typeOf(coldWet, 99));
    }

    private static String land(FilterSettings s, TerrainType t) {
        return t.climates.stream().flatMap(c -> s.picks(c, "mountains").stream()).filter(p -> p.name.equals(t.name)).map(p -> p.land).findFirst().orElse("");
    }

    @Test
    @DisplayName("Real places without filters (worlds made before they had any) act as they always did")
    void oldWorldsStayAsTheyWere() {
        FilterSettings s = TerrainPack.defaults();
        s.picks.values().forEach(l -> l.forEach(p -> {
            if (TerrainTypes.real(p.land)) {
                p.filters.clear();
            }
        }));
        TypeStack ts = TypeStack.of(s, s.types);
        int alps = s.types.indexOf("Swiss Alps"), base = s.types.indexOf("Base");
        assertEquals(3, ts.settings.presetCount("cold_wet"), "none, Base's filters, a real place's (none)");
        assertEquals(ts.slotFor(2, alps), ts.slotFor(2, s.types.indexOf("Norway fjords")));
        assertEquals(ts.slotFor(3, base), ts.slotFor(3, alps));
    }
}
