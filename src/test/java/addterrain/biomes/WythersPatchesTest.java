package addterrain.biomes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Where our lands and the Wythers counterparts take the place of Still Life's biomes (the old add-on's rules, unchanged). */
class WythersPatchesTest {
    private static boolean[] all() {
        boolean[] p = new boolean[WythersPatches.ids().size()];
        Arrays.fill(p, true);
        return p;
    }

    /** A smooth humidity over the map, -1 to 1, as FTF's changes over a few kilometres. */
    private static float moisture(int x, int z) {
        return (float) (0.6 * Math.sin(x / 2300.0) * Math.cos(z / 1700.0) + 0.3 * Math.sin((x + z) / 900.0));
    }

    private static Map<String, Integer> sample(WythersPatches p, String host, boolean withMoisture) {
        Map<String, Integer> n = new HashMap<>();
        boolean[] present = all();
        for (int x = 0; x < 40_000; x += 64) {
            for (int z = 0; z < 40_000; z += 64) {
                int k = p.pick(host, present, x >> 2, z >> 2, withMoisture ? moisture(x, z) : Float.NaN);
                n.merge(k < 0 ? "" : WythersPatches.ids().get(k), 1, Integer::sum);
            }
        }
        return n;
    }

    @Test
    void idsAreOurLandsFindsAndWythersCounterparts() {
        List<String> ids = WythersPatches.ids();
        assertTrue(ids.contains("still_life_wythers:poppy_downs"));
        assertTrue(ids.contains("still_life_wythers:glowcap_marsh"));
        assertTrue(ids.contains("wythers:sunflower_plains"));
        assertFalse(ids.contains("still_life_wythers:tower_karst"), "karst biomes come with the karst (Task 2.1)");
        assertFalse(ids.contains("still_life_wythers:gloomwood"), "mood biomes come with the zones (phase 3)");
        assertEquals(ids.size(), ids.stream().distinct().count());
        assertTrue(ids.stream().allMatch(id -> id.startsWith("wythers:") || id.startsWith("still_life_wythers:")));
    }

    @Test
    void otherBiomesAreKept() {
        WythersPatches p = new WythersPatches(977);
        boolean[] present = all();
        for (String id : List.of("still_life:beach", "minecraft:plains", "still_life:river", "wythers:plains", "still_life_wythers:poppy_downs")) {
            assertFalse(WythersPatches.host(id), id);
            for (int i = 0; i < 2000; i += 7) {
                assertEquals(-1, p.pick(id, present, i * 13, i * 29, 0.1F), id);
            }
        }
        assertTrue(WythersPatches.host("still_life:prairie"));
        assertTrue(WythersPatches.host("still_life:temperate_marsh"));
    }

    @Test
    void sameSeedSamePlaces() {
        WythersPatches a = new WythersPatches(12345), b = new WythersPatches(12345), c = new WythersPatches(999);
        boolean[] present = all();
        boolean differs = false;
        for (int i = 0; i < 5000; i++) {
            int x = i * 37 - 90_000, z = i * 53 + 4000;
            float m = moisture(x * 4, z * 4);
            assertEquals(a.pick("still_life:prairie", present, x, z, m), b.pick("still_life:prairie", present, x, z, m));
            differs |= a.pick("still_life:prairie", present, x, z, m) != c.pick("still_life:prairie", present, x, z, m);
        }
        assertTrue(differs, "another seed, other places");
    }

    @Test
    void prairieGetsOurLandsFindsAndWythersPlains() {
        Map<String, Integer> n = sample(new WythersPatches(31 * 4413 + 977), "still_life:prairie", true);
        int total = n.values().stream().mapToInt(Integer::intValue).sum();
        float kept = n.getOrDefault("", 0) / (float) total;
        assertTrue(kept > 0.3F && kept < 0.85F, "Still Life's own prairie keeps most of its places: " + n);
        assertTrue(n.getOrDefault("still_life_wythers:poppy_downs", 0) > 0, "our land of the prairie family: " + n);
        assertTrue(n.getOrDefault("wythers:plains", 0) + n.getOrDefault("wythers:sunflower_plains", 0) > 0, "Wythers' counterparts: " + n);
        assertTrue(n.keySet().stream().anyMatch(k -> List.of("still_life_wythers:amber_fields", "still_life_wythers:whispering_plains").contains(k)),
            "a find of the prairie: " + n);
        for (String k : n.keySet()) {
            assertTrue(k.isEmpty() || List.of("still_life_wythers:poppy_downs", "still_life_wythers:blossom_dell", "wythers:plains", "wythers:sunflower_plains",
                "still_life_wythers:amber_fields", "still_life_wythers:whispering_plains").contains(k), "only the prairie's own: " + k);
        }
    }

    @Test
    void withoutHumidityOurLandsLieInDiscs() {
        Map<String, Integer> n = sample(new WythersPatches(7), "still_life:prairie", false);
        assertTrue(n.getOrDefault("still_life_wythers:poppy_downs", 0) > 0, n.toString());
    }

    @Test
    void aBiomeTheWorldLacksIsNeverGiven() {
        WythersPatches p = new WythersPatches(977);
        boolean[] none = new boolean[WythersPatches.ids().size()];
        for (int i = 0; i < 20_000; i += 3) {
            assertEquals(-1, p.pick("still_life:prairie", none, i * 17, i * 11, moisture(i * 68, i * 44)));
        }
    }
}
