package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What a world's stack settings say, or leave out (ported from the fork's FilterSettingsCodecTest, without rivers and glaciers). */
class FilterSettingsCodecTest {
    private static JsonObject write(FilterSettings settings) {
        return FilterSettings.CODEC.encodeStart(JsonOps.INSTANCE, settings).getOrThrow().getAsJsonObject();
    }

    private static FilterSettings read(JsonObject json) {
        return FilterSettings.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    /** W23's "filters" block, as the fork kept it inside FreeTerraForged's preset. */
    static JsonObject w23() throws Exception {
        try (InputStream in = FilterSettingsCodecTest.class.getResourceAsStream("/addterrain/stack/w23_filters.json")) {
            assertNotNull(in, "w23_filters.json");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void assertExtras(boolean on, FilterSettings.Extras extras) {
        assertEquals(on, extras.landFixes);
        assertEquals(on, extras.gullies);
        assertEquals(on, extras.rockBeds);
        assertEquals(on, extras.biomes);
    }

    @Test
    @DisplayName("Nothing said: nothing acts, and no stack is needed")
    void nothingSaid() {
        FilterSettings settings = read(new JsonObject());
        assertFalse(settings.enabled);
        assertExtras(false, settings.acting().extras);
        assertTrue(settings.runOrder().isEmpty());
        assertFalse(FineTiles.needed(settings));
    }

    @Test
    @DisplayName("A filters block of another mod's older format switches nothing on")
    void foreignFiltersBlock() {
        JsonObject foreign = new JsonObject();
        foreign.add("erosion", new JsonObject());
        foreign.add("smoothing", new JsonObject());
        assertFalse(read(foreign).enabled);
        assertExtras(false, read(foreign).acting().extras);
    }

    @Test
    @DisplayName("A stack saved before the extras could be switched keeps them all, but no cliff coasts")
    void stackWithoutExtras() throws Exception {
        JsonObject json = w23();
        json.remove("extras");
        json.remove("enabled");
        FilterSettings settings = read(json);
        assertTrue(settings.enabled);
        assertExtras(true, settings.extras);
        assertFalse(settings.extras.cliffs);
    }

    @Test
    @DisplayName("Switched off, nothing acts, and what was set is kept")
    void switchedOff() throws Exception {
        FilterSettings settings = read(w23());
        settings.land.put("cold_dry", "pamir");
        settings.enabled = false;
        FilterSettings acting = read(write(settings)).acting();
        assertFalse(acting.extras.gullies || acting.extras.rockBeds || acting.extras.biomes || acting.extras.landFixes || acting.extras.cliffs);
        assertTrue(acting.land.isEmpty());
        assertTrue(acting.runOrder().isEmpty());
        assertFalse(FineTiles.needed(settings));

        FilterSettings kept = read(write(settings));
        kept.enable();
        assertExtras(true, kept.acting().extras);
        assertEquals("pamir", kept.acting().land.get("cold_dry"));
        assertTrue(FineTiles.needed(kept));
    }

    @Test
    @DisplayName("Every extra is kept when the settings are saved and read, and when they are copied")
    void extrasRoundTrip() {
        for (int only = 0; only < 5; only++) {
            FilterSettings settings = new FilterSettings();
            settings.extras = new FilterSettings.Extras(only == 0, only == 1, only == 2, only == 3, only == 4);
            for (FilterSettings.Extras kept : new FilterSettings.Extras[] {read(write(settings)).extras, settings.copy().extras}) {
                assertEquals(only == 0, kept.landFixes);
                assertEquals(only == 1, kept.gullies);
                assertEquals(only == 2, kept.rockBeds);
                assertEquals(only == 3, kept.biomes);
                assertEquals(only == 4, kept.cliffs);
            }
        }
    }

    @Test
    @DisplayName("Extras saved before there were cliff coasts stay without them")
    void cliffsMissingStaysOff() throws Exception {
        JsonObject json = w23();
        JsonObject extras = json.getAsJsonObject("extras");
        extras.remove("cliffs");
        extras.addProperty("landFixes", true);
        FilterSettings.Extras kept = read(json).extras;
        assertTrue(kept.landFixes);
        assertFalse(kept.cliffs);
    }

    @Test
    @DisplayName("New settings have cliff coasts, and so does the one switch where nothing was set")
    void freshDefaultsHaveCliffs() {
        assertTrue(new FilterSettings().extras.cliffs);
        FilterSettings nothing = new FilterSettings();
        nothing.extras = new FilterSettings.Extras(false);
        nothing.enable();
        assertTrue(nothing.extras.cliffs);
    }

    @Test
    @DisplayName("Switched off, there are no cliff coasts")
    void actingOffHasNoCliffs() {
        FilterSettings settings = new FilterSettings();
        settings.extras.cliffs = true;
        settings.enabled = false;
        assertFalse(settings.acting().extras.cliffs);
    }

    @Test
    @DisplayName("W23's filters, imported as the fork kept them: the same stack, order and presets; its rivers and glaciers left behind")
    void w23Imports() throws Exception {
        JsonObject json = w23();
        FilterSettings settings = read(json);
        assertTrue(settings.enabled);
        assertTrue(settings.split);
        assertEquals(json.getAsJsonObject("stack").size(), settings.stack.size());
        assertEquals(json.getAsJsonArray("order").size(), settings.order.size());
        int picks = json.getAsJsonObject("picks").entrySet().stream().mapToInt(e -> e.getValue().getAsJsonArray().size()).sum();
        assertEquals(picks, settings.picks.values().stream().mapToInt(List::size).sum());
        assertFalse(settings.runOrder().isEmpty());
        assertTrue(FineTiles.needed(settings));
        JsonObject again = write(settings);
        assertFalse(again.has("glaciers"));
        assertFalse(again.getAsJsonObject("extras").has("rivers"));
        // and what is written reads back the same
        assertEquals(again, write(read(again)));
    }
}
