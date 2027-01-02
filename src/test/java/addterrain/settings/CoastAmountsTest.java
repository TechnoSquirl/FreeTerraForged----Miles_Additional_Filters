package addterrain.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.settings.CoastAmounts.Group;
import addterrain.settings.CoastAmounts.Slider;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The coast sliders as they are kept and as the menu shows them. */
class CoastAmountsTest {
    private static CoastAmounts read(String json) {
        return CoastAmounts.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    @DisplayName("A file from before the newer sliders has those as they come; its own stay")
    void oldFiles() {
        CoastAmounts old = read("{\"variation\":0.5,\"cliffs\":2.0,\"arches\":0.5,\"sea_stacks\":1.5,\"islands\":0.0,\"shore_rocks\":2.0}");
        assertEquals(new CoastAmounts(0.5F, 2.0F, 0.5F, 1.5F, 0.0F, 2.0F), old);
        for (Slider s : Slider.values()) {
            assertEquals(s.plain(), s.of(read("{}")), s.key());
            assertEquals(s == Slider.VARIATION || s == Slider.OVERHANG_LEAST ? 0.0F : s == Slider.OVERHANG_MOST ? 8.0F : 1.0F, s.of(CoastAmounts.PLAIN), s.key());
        }
        assertEquals(1.0F, old.seaCaves());
        assertEquals(0.5F, old.arches());
    }

    @Test
    @DisplayName("Every slider is kept under its own flat key")
    void flatKeys() {
        List<String> keys = List.of("variation", "cliffs", "cliff_height", "cliff_erosion", "rock_layers", "overhang_least", "overhang_most", "headland_length", "arches", "double_arches", "sea_stacks", "islands", "shore_rocks",
            "sea_caves", "cave_size", "beach_width", "sea_slope", "sand_bars", "cliff_falls", "sea_ledges", "sea_hollows", "corals", "sea_plants");
        assertEquals(keys, java.util.Arrays.stream(Slider.values()).map(Slider::key).toList());
        CoastAmounts a = CoastAmounts.PLAIN;
        for (Slider s : Slider.values()) {
            a = s.with(a, 0.5F + 0.03F * s.ordinal());
        }
        JsonObject json = CoastAmounts.CODEC.encodeStart(JsonOps.INSTANCE, a).getOrThrow().getAsJsonObject();
        for (Slider s : Slider.values()) {
            assertEquals(0.5F + 0.03F * s.ordinal(), json.get(s.key()).getAsFloat(), s.key());
        }
        assertEquals(a, CoastAmounts.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }

    @Test
    @DisplayName("What a file says wrongly is brought into the slider's range before land is made with it")
    void inRange() {
        CoastAmounts wild = CoastAmounts.PLAIN, none = CoastAmounts.PLAIN;
        for (Slider s : Slider.values()) {
            wild = s.with(wild, 99.0F);
            none = s.with(none, -5.0F);
        }
        for (Slider s : Slider.values()) {
            assertEquals(s.most(), s.of(wild.inRange()), s.key());
            assertEquals(s.least(), s.of(none.inRange()), s.key());
            assertTrue(s.least() <= 1.0F && s.most() >= 1.0F, s.key());
        }
        assertEquals(CoastAmounts.PLAIN, CoastAmounts.PLAIN.inRange());
    }

    @Test
    @DisplayName("In the menu the sliders stand in their groups, one after another")
    void grouped() {
        List<Group> seen = new ArrayList<>();
        for (Slider s : Slider.values()) {
            if (seen.isEmpty() || seen.get(seen.size() - 1) != s.group()) {
                seen.add(s.group());
            }
        }
        assertEquals(List.of(Group.values()), seen);
    }

    @Test
    @DisplayName("The menu has a heading for every group, and a tip of its own for every slider")
    void words() throws Exception {
        try (java.io.InputStream in = CoastAmountsTest.class.getResourceAsStream("/assets/additional_terrain/lang/en_us.json")) {
            JsonObject lang = JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            java.util.Set<String> tips = new java.util.HashSet<>(), names = new java.util.HashSet<>();
            for (Group g : Group.values()) {
                assertTrue(lang.has(addterrain.client.MenuText.groupKey(g)), g.name());
            }
            for (Slider s : Slider.values()) {
                assertTrue(names.add(lang.get(addterrain.client.MenuText.sliderKey(s)).getAsString()), s.key());
                assertTrue(tips.add(lang.get(addterrain.client.MenuText.sliderKey(s) + ".tip").getAsString()), s.key());
            }
        }
    }
}
