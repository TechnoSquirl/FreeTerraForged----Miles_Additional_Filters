package addterrain.settings;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.stack.FilterSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.jetbrains.annotations.Nullable;

/**
 * A new world made without opening FreeTerraForged's customizer gets no pack of ours staged, and so would generate as plain FTF. Out of
 * the box it gets our defaults instead: the features a new world starts with (as the Features page starts them) and the terrain types.
 * The create-world screen says whether a world is being made fresh or re-created (Menu_CreateWorldScreenMixin); as the server is about to
 * start a fresh world without our pack, the defaults act for this session and are written into the world's datapacks folder, which the
 * game loads by itself from then on (a world's own packs are added automatically). A Re-Create of a world that had no pack stays off.
 */
public final class NewWorldDefaults {
    /** How a world starts: with the pack it has, with our defaults, or without any (plain FTF). */
    public enum Start { KEEP, DEFAULTS, OFF }

    private static volatile boolean recreatePending;
    private static volatile TerrainExtras sessionExtras;
    private static volatile FilterSettings sessionTerrain;

    private NewWorldDefaults() {
    }

    /** The decision: a pack staged is kept; a Re-Create, or a world that is not new, stays off; a new world gets the defaults. */
    public static Start decide(boolean staged, boolean recreate, boolean fresh) {
        if (staged) {
            return Start.KEEP;
        }
        return recreate || !fresh ? Start.OFF : Start.DEFAULTS;
    }

    /** The create-world screen opened: for a new world (true) or a Re-Create (false). */
    public static void creating(boolean fresh) {
        recreatePending = !fresh;
    }

    /**
     * Whether a new world without our pack gets the defaults here (as serverStarting decides it: on a game client always, on a dedicated
     * server only with -Dadditional_terrain.defaultsOnServer=true).
     */
    public static boolean defaultsApplyHere() {
        net.neoforged.api.distmarker.Dist dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        return Boolean.getBoolean("additional_terrain.defaultsOnServer") || dist == null || dist.isClient();
    }

    /** The features of the defaults: those a new world starts with on the Features page. */
    public static TerrainExtras defaultExtras() {
        return addterrain.client.FeaturesModel.start(null, false).extras();
    }

    /** Whether a world folder holds no chunks yet. */
    static boolean fresh(Path worldFolder) {
        Path region = worldFolder.resolve("region");
        if (!Files.isDirectory(region)) {
            return true;
        }
        try (Stream<Path> files = Files.list(region)) {
            return files.noneMatch(p -> p.getFileName().toString().endsWith(".mca"));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * As a server is about to start a world: where the screen made it fresh, it is FreeTerraForged's and no pack of ours came with it,
     * our defaults act for this session and are written into its datapacks folder. Whether a pack came with it: staged.
     */
    public static void serverStarting(boolean staged, boolean ftfWorld, Path worldFolder, Path datapacks) {
        // only a Re-Create the screen told us of stays off: a new world on a game client gets the defaults even if the screen's hook
        // never ran (it was once refused in game); a dedicated server's new world stays plain, as its operator chose no pack
        net.neoforged.api.distmarker.Dist dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        boolean onServerToo = Boolean.getBoolean("additional_terrain.defaultsOnServer");
        // a Re-Create of a world without our pack gets the defaults too (the user remakes seeds that way); only a dedicated server's
        // new world stays plain, as its operator chose no pack
        boolean recreate = !onServerToo && dist != null && !dist.isClient();
        recreatePending = false;
        sessionExtras = null;
        sessionTerrain = null;
        boolean isFresh = fresh(worldFolder);
        AdditionalTerrain.LOG.info("Additional Terrain: new-world check: our pack staged {}, FTF world {}, re-create {}, no chunks yet {}", staged, ftfWorld,
            recreate, isFresh);
        if (!ftfWorld || decide(staged, recreate, isFresh) != Start.DEFAULTS) {
            return;
        }
        TerrainExtras extras = defaultExtras();
        FilterSettings terrain = TerrainPack.defaults();
        sessionExtras = extras;
        sessionTerrain = terrain;
        try {
            WorldSettings.writePackInto(datapacks, extras);
            TerrainPack.writeInto(datapacks, terrain);
            AdditionalTerrain.LOG.info("Additional Terrain: a new world made without the customizer gets our defaults (features {}, the terrain types), written into its datapacks",
                extras.features().keySet().stream().map(Feature::key).sorted().toList());
        } catch (IOException e) {
            AdditionalTerrain.LOG.warn("Additional Terrain: could not write the defaults into the new world's datapacks (they act for this session only): {}", e.toString());
        }
    }

    public static void serverStopped() {
        sessionExtras = null;
        sessionTerrain = null;
    }

    /** The features the running world got as defaults (no pack of its own yet), or null. */
    @Nullable
    public static TerrainExtras sessionExtras() {
        return sessionExtras;
    }

    /** The terrain the running world got as defaults, or null. */
    @Nullable
    public static FilterSettings sessionTerrain() {
        return sessionTerrain;
    }
}
