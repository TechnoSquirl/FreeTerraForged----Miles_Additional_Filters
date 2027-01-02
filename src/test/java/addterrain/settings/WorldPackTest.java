package addterrain.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The pack FTF's customizer stages beside its own preset pack, and its selection. */
class WorldPackTest {
    private static TerrainExtras villages() {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        on.put(Feature.VILLAGE_FIT, true);
        return new TerrainExtras(on);
    }

    @Test
    void writtenIntoTheStagingFolder(@TempDir Path staging) throws Exception {
        WorldSettings.writePackInto(staging, villages());
        assertTrue(Files.isRegularFile(staging.resolve(WorldSettings.PACK)));
        assertEquals(villages(), WorldSettings.readPackIn(staging));
    }

    @Test
    void recreateStartsFromTheWorldsPack(@TempDir Path staging) throws Exception {
        assertEquals(TerrainExtras.none(), WorldSettings.readPackIn(staging));
        assertEquals(TerrainExtras.none(), WorldSettings.readPackIn(null));
        WorldSettings.writePackInto(staging, villages());
        assertEquals(villages(), WorldSettings.readPackIn(staging));
    }

    @Test
    void selectedOnceAfterFtfsPack() {
        List<String> ftf = List.of("vanilla", "file/freeterraforged-preset.zip");
        assertEquals(List.of("vanilla", "file/freeterraforged-preset.zip", WorldSettings.PACK_ID), WorldSettings.withOurPack(ftf, true));
        List<String> twice = WorldSettings.withOurPack(WorldSettings.withOurPack(ftf, true), true);
        assertEquals(1, twice.stream().filter(WorldSettings.PACK_ID::equals).count());
        assertEquals(ftf, WorldSettings.withOurPack(ftf, false));
        assertEquals("file/" + WorldSettings.PACK, WorldSettings.PACK_ID);
    }
}
