package addterrain.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import addterrain.Feature;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The Additional Features page's words: one label and one tip per feature, as the user's table has them. */
class FeatureTextTest {
    private static final Map<Feature, String[]> TABLE = Map.ofEntries(
        Map.entry(Feature.VILLAGE_FIT, new String[] {"Villages fit the land", "Villages sit on the ground: no floating houses, none on top of each other."}),
        Map.entry(Feature.STRONGHOLDS_IN_BACKGROUND, new String[] {"Strongholds found in the background", "The world doesn't stall while strongholds are placed."}),
        Map.entry(Feature.DEEP_MONUMENTS, new String[] {"Monuments in deep water", "Ocean monuments only where the sea is deep."}),
        Map.entry(Feature.PACK_ORDER, new String[] {"Server pack order", "Datapacks load in the same order on a dedicated server as in single player."}),
        Map.entry(Feature.COAST_LAND_IS_LAND, new String[] {"High coast is land", "Land high above the sea by the coast gets land biomes, never ocean (no shipwrecks on hills)."}));

    private static JsonObject lang() throws Exception {
        try (InputStream in = FeatureTextTest.class.getResourceAsStream("/assets/additional_terrain/lang/en_us.json")) {
            assertNotNull(in, "en_us.json");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyFeatureHasItsLabelAndTip() throws Exception {
        JsonObject lang = lang();
        assertEquals(TABLE.keySet(), java.util.Set.copyOf(FeaturesModel.listed()));
        for (Feature f : FeaturesModel.listed()) {
            String[] want = TABLE.get(f);
            assertEquals(want[0], lang.get(MenuText.labelKey(f)).getAsString(), f.name());
            assertEquals(want[1], lang.get(MenuText.tipKey(f)).getAsString(), f.name());
        }
    }

    @Test
    void nothingSpeaksOfWhatIsStillToCome() throws Exception {
        for (var e : lang().entrySet()) {
            String words = e.getValue().getAsString().toLowerCase(java.util.Locale.ROOT);
            org.junit.jupiter.api.Assertions.assertFalse(words.contains("phase 3") || words.contains("needs sea arches"), e.getKey());
        }
    }

    @Test
    void bigSwitchesAndHeadings() throws Exception {
        JsonObject lang = lang();
        for (String key : new String[] {MenuText.BIG_TERRAIN, MenuText.BIG_COASTS, MenuText.BIG_BIOMES}) {
            assertNotNull(lang.get(key), key);
            assertNotNull(lang.get(key + ".tip"), key);
        }
        for (String key : new String[] {MenuText.BIG, MenuText.ENABLED, MenuText.DISABLED, MenuText.SWITCHES_ABOUT}) {
            assertNotNull(lang.get(key), key);
        }
        for (addterrain.settings.CoastAmounts.Group g : addterrain.settings.CoastAmounts.Group.values()) {
            assertNotNull(lang.get(MenuText.groupKey(g)), g.name());
            assertNotNull(lang.get(MenuText.aboutKey(g)), g.name());
            // a heading's line has to fit the column
            org.junit.jupiter.api.Assertions.assertTrue(lang.get(MenuText.aboutKey(g)).getAsString().length() <= 75, g.name());
        }
    }

    @Test
    void pageNames() throws Exception {
        JsonObject lang = lang();
        assertEquals("Additional Terrain", lang.get(MenuText.pageKey(MenuOrder.TERRAIN)).getAsString());
        assertEquals("Additional Features", lang.get(MenuText.pageKey(MenuOrder.FEATURES)).getAsString());
        for (addterrain.settings.CoastAmounts.Slider slider : addterrain.settings.CoastAmounts.Slider.values()) {
            assertNotNull(lang.get(MenuText.sliderKey(slider)), slider.key());
            assertNotNull(lang.get(MenuText.sliderKey(slider) + ".tip"), slider.key());
        }
        for (String key : new String[] {MenuText.COASTS, MenuText.SWITCHES, MenuText.AREAS, MenuText.POINTS, MenuText.NONE, MenuText.TYPE_TIP, MenuText.POINT_TIP,
            MenuText.RARITY, MenuText.RARITY_TIP, MenuText.RARITY_POINT_TIP, MenuText.SPRINKLE, MenuText.SPRINKLE_TIP, MenuText.EDIT,
            MenuText.BACK, MenuText.POINT_FILTERS, MenuText.NO_CLIMATE}) {
            assertNotNull(lang.get(key), key);
        }
        assertEquals("Areas: whole mountain ranges, and lowland regions a few km across.", lang.get(MenuText.AREAS).getAsString());
    }
}
