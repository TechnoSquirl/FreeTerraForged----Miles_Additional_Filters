package addterrain.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The mod's own per-world settings: a world without them has every feature off. */
class TerrainExtrasTest {
    private static TerrainExtras decode(String json) {
        return TerrainExtras.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    void absentMeansOff() {
        TerrainExtras extras = decode("{}");
        for (Feature f : Feature.values()) {
            assertFalse(extras.on(f), f.name());
        }
        assertEquals(TerrainExtras.none(), extras);
    }

    @Test
    void handedToFreeTerraForgedStayOff() {
        // FreeTerraForged 1.0.0090 makes its own waterfalls and valley glaciers: ours stay off even where a world's pack says on
        TerrainExtras extras = decode("{\"features\":{\"waterfalls\":true,\"glaciers\":true,\"sea_arches\":true}}");
        assertFalse(extras.on(Feature.WATERFALLS));
        assertFalse(extras.on(Feature.GLACIERS));
        assertTrue(extras.on(Feature.SEA_ARCHES));
        assertTrue(Feature.WATERFALLS.handedToFtf() && Feature.GLACIERS.handedToFtf() && !Feature.SEA_ARCHES.handedToFtf());
    }

    @Test
    void unknownKeysIgnored() {
        TerrainExtras extras = decode("{\"features\":{\"village_fit\":true,\"bogus\":true}}");
        assertTrue(extras.on(Feature.VILLAGE_FIT));
        assertFalse(extras.on(Feature.DEEP_MONUMENTS));
    }

    @Test
    void roundTrip() {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.DEEP_MONUMENTS, true);
        on.put(Feature.PACK_ORDER, true);
        TerrainExtras extras = new TerrainExtras(on);
        JsonElement json = TerrainExtras.CODEC.encodeStart(JsonOps.INSTANCE, extras).getOrThrow();
        assertEquals(extras, TerrainExtras.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }

    @Test
    void packContainsEntry(@TempDir Path world) throws Exception {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.VILLAGE_FIT, true);
        TerrainExtras extras = new TerrainExtras(on);
        WorldSettings.writePack(world, extras);
        Path zip = world.resolve("datapacks").resolve("additional-terrain.zip");
        assertTrue(Files.isRegularFile(zip));
        assertEquals(extras, WorldSettings.readPack(zip));
    }

    @Test
    void coastSlidersKept(@TempDir Path folder) throws Exception {
        // a world made before the sliders: as its land was made, its control points still
        assertEquals(CoastAmounts.PLAIN, decode("{\"features\":{\"sea_arches\":true}}").coast());
        assertEquals(0.0F, CoastAmounts.PLAIN.wobble());
        TerrainExtras extras = new TerrainExtras(Map.of(Feature.SEA_ARCHES, true), new CoastAmounts(0.3F, 2.0F, 0.0F, 1.5F, 0.5F, 9.0F));
        assertEquals(2.0F, extras.coast().rocks());
        JsonElement json = TerrainExtras.CODEC.encodeStart(JsonOps.INSTANCE, extras).getOrThrow();
        assertEquals(extras, TerrainExtras.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        // each slider sets its own, and none else
        for (CoastAmounts.Slider s : CoastAmounts.Slider.values()) {
            CoastAmounts with = s.with(CoastAmounts.NEW, 0.25F);
            for (CoastAmounts.Slider o : CoastAmounts.Slider.values()) {
                assertEquals(o == s ? 0.25F : o.of(CoastAmounts.NEW), o.of(with), s + " " + o);
            }
        }
        // kept with a preset of FreeTerraForged's
        assertTrue(CoastAmounts.kept(folder, "my preset: 1").isEmpty());
        extras.coast().keep(folder, "my preset: 1");
        assertEquals(extras.coast(), CoastAmounts.kept(folder, "my preset: 1").orElseThrow());
        assertTrue(CoastAmounts.kept(folder, "another").isEmpty());
    }
}
