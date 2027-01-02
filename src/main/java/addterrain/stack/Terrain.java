package addterrain.stack;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.guard.Guard;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.CellPopulator;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import org.jetbrains.annotations.Nullable;

/**
 * Where the terrain stack meets FreeTerraForged: which settings a world being made gets, and the swap of its filters. The server's
 * settings come from the world's own pack (set when the server is about to start, cleared when it stops); the Additional Terrain
 * page (Task 2.3) drives previews through {@link #preview}. Each world (each GeneratorContext) gets tiles of its own.
 */
public final class Terrain {
    private static volatile FilterSettings server;
    private static volatile FilterSettings preview;
    /** Whether a server runs: its world then has its own settings or none, never the customizer's. */
    private static volatile boolean running;

    private Terrain() {
    }

    /** The world's settings (from its pack), or null: it is then plain FreeTerraForged. */
    public static void server(@Nullable FilterSettings settings) {
        server = settings;
    }

    /** A server is about to start a world with these settings (null: none, plain FreeTerraForged). */
    public static void serverStarting(@Nullable FilterSettings settings) {
        server = settings;
        running = true;
    }

    /** The server stopped: the customizer's previews may have settings of their own again. */
    public static void serverStopped() {
        server = null;
        running = false;
    }

    /** The settings the customizer's previews are made with (the Terrain page's), or null for none. */
    public static void preview(@Nullable FilterSettings settings) {
        preview = settings;
    }

    /** The settings a context made now gets: the running server's, else the previews'. */
    @Nullable
    static FilterSettings current() {
        FilterSettings s = server;
        return s != null || running ? s : preview;
    }

    /**
     * What of a world's settings acts: all of them, or, where our terrain is switched off but our coasts are not, none of its types and
     * filters, only what the coasts are made with; null where nothing of ours does.
     */
    @Nullable
    static FilterSettings acting(@Nullable FilterSettings settings, boolean coasts) {
        if (settings == null || FineTiles.needed(settings)) {
            return settings;
        }
        if (!coasts) {
            return null;
        }
        FilterSettings own = new FilterSettings();
        own.enabled = true;
        own.extras = new FilterSettings.Extras(false, false, true, false, false);
        own.types = new addterrain.stack.types.TerrainTypes(java.util.List.of());
        return own;
    }

    @Nullable
    private static FilterSettings acting() {
        return acting(current(), addterrain.feature.ServerExtras.on(Feature.SEA_ARCHES));
    }

    /**
     * As Heightmap.make builds a world's heightmap: FreeTerraForged's terrain populator wrapped in our big pass, where the world's
     * settings shape anything; else given back as it is.
     */
    public static CellPopulator wrap(GeneratorContext context, CellPopulator terrain, float frequency, Levels levels) {
        return Guard.call(Feature.TERRAIN, () -> {
            FilterSettings settings = acting();
            if (settings == null || context == null || context.preset == null) {
                return terrain;
            }
            BigPass big = new BigPass(settings.acting(), terrain, frequency, levels, (int)context.seed.root());
            var cp = context.preset.world().controlPoints;
            big.coast(cp.shallowOcean, cp.coast);
            big.logTypes();
            return big;
        }, terrain);
    }

    /** At the end of GeneratorContext's constructor: our filters in place of FreeTerraForged's, where the world has a stack. */
    public static void attach(GeneratorContext context) {
        Guard.run(Feature.TERRAIN, () -> {
            FilterSettings settings = acting();
            if (settings == null || context.preset == null || context.rawChunkCache == null) {
                return;
            }
            if (BigPass.of(context) != null) {
                BigPass.of(context).world(context);
            }
            context.filters = new StackFilters(context, settings, BigPass.of(context));
            AdditionalTerrain.LOG.info("Additional Terrain: the terrain stack shapes this world ({} filters on)", settings.acting().runOrder().size());
        });
    }

    /** As GeneratorContext closes: its tiles go. */
    public static void detach(GeneratorContext context) {
        Guard.run(Feature.TERRAIN, () -> {
            FineTiles tiles = tiles(context);
            if (tiles != null) {
                tiles.clear();
            }
            BigPass big = BigPass.of(context);
            if (big != null) {
                big.clear();
            }
        });
    }

    /** A world's tiles, or null where it has no stack. */
    @Nullable
    public static FineTiles tiles(@Nullable GeneratorContext context) {
        return context != null && context.filters instanceof StackFilters stack ? stack.fineTiles() : null;
    }
}
