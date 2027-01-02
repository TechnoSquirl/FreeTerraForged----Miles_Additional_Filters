package addterrain.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import addterrain.stack.FilterSettings;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The terrain stack's settings in our world pack, beside the features, and their import from a world made with our fork. */
class TerrainPackTest {
    private static JsonObject w23() throws Exception {
        try (InputStream in = TerrainPackTest.class.getResourceAsStream("/addterrain/stack/w23_filters.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject json(FilterSettings s) {
        return FilterSettings.CODEC.encodeStart(JsonOps.INSTANCE, s).getOrThrow().getAsJsonObject();
    }

    private static TerrainExtras villages() {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.VILLAGE_FIT, true);
        return new TerrainExtras(on);
    }

    @Test
    void noPackNoTerrain(@TempDir Path staging) throws Exception {
        assertTrue(TerrainPack.readIn(staging).isEmpty());
        assertTrue(TerrainPack.readIn(null).isEmpty());
        WorldSettings.writePackInto(staging, villages());
        assertTrue(TerrainPack.readIn(staging).isEmpty(), "a pack with features only has no terrain stack");
    }

    @Test
    void writtenAndReadBack(@TempDir Path staging) throws Exception {
        FilterSettings w23 = FilterSettings.CODEC.parse(JsonOps.INSTANCE, w23()).getOrThrow();
        TerrainPack.writeInto(staging, w23);
        assertEquals(json(w23), json(TerrainPack.readIn(staging).orElseThrow()));
        assertEquals(TerrainExtras.none(), WorldSettings.readPackIn(staging), "a pack with the stack only has no features");
    }

    @Test
    void featuresAndTerrainKeepEachOther(@TempDir Path staging) throws Exception {
        FilterSettings w23 = FilterSettings.CODEC.parse(JsonOps.INSTANCE, w23()).getOrThrow();
        WorldSettings.writePackInto(staging, villages());
        TerrainPack.writeInto(staging, w23);
        assertEquals(villages(), WorldSettings.readPackIn(staging));
        // the Features page's Done writes the features again: the stack stays
        WorldSettings.writePackInto(staging, TerrainExtras.none());
        assertEquals(json(w23), json(TerrainPack.readIn(staging).orElseThrow()));
        assertEquals(TerrainExtras.none(), WorldSettings.readPackIn(staging));
    }

    @Test
    void importedFromForkPresetPack(@TempDir Path dir) throws Exception {
        // a world made with our fork: its filters inside FTF's preset, in FTF's preset pack
        JsonObject preset = new JsonObject();
        preset.add("world", new JsonObject());
        preset.add("filters", w23());
        Path zip = dir.resolve("freeterraforged-preset.zip");
        try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("data/freeterraforged/worldgen/world_preset/freeterraforged.json"));
            z.write("{}".getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            z.putNextEntry(new ZipEntry("data/freeterraforged/freeterraforged/worldgen/preset/preset.json"));
            z.write(preset.toString().getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        FilterSettings imported = TerrainPack.importFrom(zip).orElseThrow();
        assertEquals(json(FilterSettings.CODEC.parse(JsonOps.INSTANCE, w23()).getOrThrow()), json(imported));
        // the same from the preset file itself
        Path file = dir.resolve("W23.json");
        Files.writeString(file, preset.toString());
        assertEquals(json(imported), json(TerrainPack.importFrom(file).orElseThrow()));
        // a plain FTF preset has none
        Files.writeString(file, "{\"world\":{}}");
        assertFalse(TerrainPack.importFrom(file).isPresent());
    }
}
