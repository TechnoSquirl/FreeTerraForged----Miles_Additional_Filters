package addterrain.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A world made without the customizer: a new one gets our defaults, a Re-Create without a pack stays off, a staged pack is kept. */
class NewWorldDefaultsTest {
    @Test
    @DisplayName("New world: defaults; Re-Create without a pack: off; a staged pack: kept; an old world without a pack: off")
    void decide() {
        assertEquals(NewWorldDefaults.Start.DEFAULTS, NewWorldDefaults.decide(false, false, true));
        assertEquals(NewWorldDefaults.Start.OFF, NewWorldDefaults.decide(false, true, true));
        assertEquals(NewWorldDefaults.Start.KEEP, NewWorldDefaults.decide(true, false, true));
        assertEquals(NewWorldDefaults.Start.KEEP, NewWorldDefaults.decide(true, true, true));
        assertEquals(NewWorldDefaults.Start.OFF, NewWorldDefaults.decide(false, false, false));
    }

    @Test
    @DisplayName("A new world's defaults are written into its datapacks and act this session; a Re-Create of a world without our pack gets them too")
    void serverStarting(@TempDir Path world) throws Exception {
        Path datapacks = world.resolve("datapacks");
        NewWorldDefaults.creating(true);
        NewWorldDefaults.serverStarting(false, true, world, datapacks);
        assertTrue(NewWorldDefaults.sessionExtras().on(Feature.VILLAGE_FIT));
        assertTrue(NewWorldDefaults.sessionTerrain().types != null && NewWorldDefaults.sessionTerrain().enabled);
        assertTrue(WorldSettings.findPackIn(datapacks).orElseThrow().on(Feature.PACK_ORDER));
        assertTrue(TerrainPack.readIn(datapacks).isPresent());
        NewWorldDefaults.serverStopped();
        // Re-Create of a world without a pack (how the user remakes a seed): our defaults all the same
        Path again = Files.createDirectories(world.resolve("again"));
        NewWorldDefaults.creating(false);
        NewWorldDefaults.serverStarting(false, true, again, again.resolve("datapacks"));
        assertTrue(NewWorldDefaults.sessionExtras().on(Feature.SEA_ARCHES));
        assertTrue(Files.exists(again.resolve("datapacks").resolve(WorldSettings.PACK)));
        NewWorldDefaults.serverStopped();
        // an old world (it has chunks) opened after a new one was begun and left: untouched
        Path old = Files.createDirectories(world.resolve("old").resolve("region"));
        Files.writeString(old.resolve("r.0.0.mca"), "x");
        NewWorldDefaults.creating(true);
        NewWorldDefaults.serverStarting(false, true, old.getParent(), old.getParent().resolve("datapacks"));
        assertEquals(null, NewWorldDefaults.sessionTerrain());
        // not FreeTerraForged's world type: untouched
        Path vanilla = Files.createDirectories(world.resolve("vanilla"));
        NewWorldDefaults.creating(true);
        NewWorldDefaults.serverStarting(false, false, vanilla, vanilla.resolve("datapacks"));
        assertEquals(null, NewWorldDefaults.sessionExtras());
    }
}
