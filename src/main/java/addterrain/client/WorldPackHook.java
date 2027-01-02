package addterrain.client;

import addterrain.AdditionalTerrain;
import addterrain.settings.TerrainExtras;
import addterrain.settings.TerrainPack;
import addterrain.stack.Terrain;
import addterrain.settings.WorldSettings;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.packs.repository.PackRepository;

/**
 * The world's own settings pack and FTF's customizer. When the customizer opens, the Additional Features page starts from the pack
 * already staged for the world (a Re-Create copies the old world's packs there), else (a new world) with the phase-1 fixes on. When the customizer's Done
 * stages FTF's preset pack ({@code freeterraforged-preset.zip}) for the world, ours is written beside it and selected with it, so the
 * game copies both into the new world.
 */
public final class WorldPackHook {
    /** The page's state for each open customizer (FTF makes a new screen each time it opens). */
    private static final Map<Object, FeaturesModel> MODELS = Collections.synchronizedMap(new WeakHashMap<>());
    /** The Additional Terrain page's state for each open customizer. */
    private static final Map<Object, TerrainModel> TERRAIN = Collections.synchronizedMap(new WeakHashMap<>());

    private WorldPackHook() {
    }

    /**
     * The customizer opened; staging is the world-creation screen's pack folder (null while it has none), recreate whether it
     * re-creates a world. A new world starts with the phase-1 fixes on (FeaturesModel.start).
     */
    public static void open(Object screen, Path staging, boolean recreate) {
        try {
            FeaturesModel model = FeaturesModel.start(WorldSettings.findPackIn(staging).orElse(null), recreate);
            MODELS.put(screen, model);
            follow(model);
            addterrain.feature.ServerExtras.preview(model.coast());
        } catch (Throwable t) {
            // left unread: the pack is read again when the customizer stages the world
            AdditionalTerrain.LOG.warn("Additional Terrain: could not read the settings staged for this world: {}", t.toString());
        }
        try {
            TerrainModel terrain = TerrainModel.start(TerrainPack.readIn(staging).orElse(null), recreate);
            TERRAIN.put(screen, terrain);
            preview(terrain);
        } catch (Throwable t) {
            // left unread: the pack is read again when the customizer stages the world
            AdditionalTerrain.LOG.warn("Additional Terrain: could not read the settings staged for this world: {}", t.toString());
        }
    }

    private static Path kept() {
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("additional_terrain").resolve("presets");
    }

    /** The preset of FreeTerraForged's chosen now, or null. */
    private static String preset() {
        var entry = etcodehome.freeterraforged.data.worldgen.preset.PresetManager.PM.cachedPreset;
        return entry == null ? null : entry.getRawName();
    }

    /** The coast sliders follow the preset chosen (those kept with it). */
    static void follow(FeaturesModel model) {
        try {
            if (model.preset(kept(), preset())) {
                addterrain.feature.ServerExtras.preview(model.coast());
            }
        } catch (Throwable t) {
            MenuLog.once("the coast sliders kept with a preset", t);
        }
    }

    /** The Additional Features page's state for this customizer. */
    public static FeaturesModel model(Object screen) {
        return MODELS.computeIfAbsent(screen, s -> new FeaturesModel(TerrainExtras.none()));
    }

    /** The Additional Terrain page's state for this customizer (none read: a world with none, as a Re-Create without them). */
    public static TerrainModel terrain(Object screen) {
        return TERRAIN.computeIfAbsent(screen, s -> new TerrainModel(null));
    }

    /** FTF's previews are made with the page's terrain from now on. */
    public static void preview(TerrainModel model) {
        try {
            Terrain.preview(model == null ? null : model.settings());
        } catch (Throwable t) {
            MenuLog.once("the previews' terrain", t);
        }
    }

    /** FTF is about to stage its preset pack in this folder: ours goes beside it. */
    public static void write(Object screen, Path staging) {
        try {
            FeaturesModel model = MODELS.get(screen);
            if (model != null) {
                follow(model);
                try {
                    model.keep(kept(), preset());
                } catch (Throwable t) {
                    AdditionalTerrain.LOG.warn("Additional Terrain: could not keep the coast sliders with the preset: {}", t.toString());
                }
            }
            TerrainExtras extras = model != null ? model.extras() : WorldSettings.readPackIn(staging);
            WorldSettings.writePackInto(staging, extras);
            TerrainModel terrain = TERRAIN.get(screen);
            if (terrain != null && terrain.settings() != null) {
                TerrainPack.writeInto(staging, terrain.settings());
                AdditionalTerrain.LOG.info("Additional Terrain: staged this world's terrain ({} of {} terrain types on)",
                    terrain.types().stream().filter(t -> t.on).count(), terrain.types().size());
            }
            AdditionalTerrain.LOG.info("Additional Terrain: staged this world's settings ({} of {} features on)", extras.features().size(),
                addterrain.Feature.values().length);
        } catch (Throwable t) {
            AdditionalTerrain.LOG.warn("Additional Terrain: could not stage this world's settings (the world gets none, plain FTF): {}",
                t.toString());
        }
    }

    /** A new world whose FTF pack is staged without the customizer: our defaults beside it, unless a pack of ours is staged there. */
    public static void defaultsIfNone(Path staging) {
        try {
            if (WorldSettings.findPackIn(staging).isPresent()) {
                return;
            }
            WorldSettings.writePackInto(staging, FeaturesModel.start(null, false).extras());
            addterrain.stack.FilterSettings terrain = TerrainPack.defaults();
            if (terrain != null) {
                TerrainPack.writeInto(staging, terrain);
            }
            AdditionalTerrain.LOG.info("Additional Terrain: staged our defaults for this new world (its customizer was not opened)");
        } catch (Throwable t) {
            AdditionalTerrain.LOG.warn("Additional Terrain: could not stage our defaults for this world: {}", t.toString());
        }
    }

    /** FTF selected its packs for the world: ours is selected too (last), once the game has found it. */
    public static void select(PackRepository repository) {
        try {
            List<String> now = new ArrayList<>(repository.getSelectedIds());
            List<String> with = WorldSettings.withOurPack(now, repository.isAvailable(WorldSettings.PACK_ID));
            if (!with.equals(now)) {
                repository.setSelected(with);
            }
        } catch (Throwable t) {
            AdditionalTerrain.LOG.warn("Additional Terrain: could not select this world's settings pack: {}", t.toString());
        }
    }
}
