package addterrain.feature;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.settings.TerrainExtras;
import addterrain.settings.WorldSettings;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * PACK_ORDER: on a dedicated server the preset's data pack is chosen before the game finds the mods' own packs, so they were put
 * above it. Still Life and other mods ship their own minecraft:overworld noise settings, which then won over the preset's: the chunks
 * got a plain vanilla height (land at sea level) while FTF's cells were right. The create-world screen puts the preset's pack last;
 * this does the same when a server picks its packs, keeping the others in their order. The world's registries are not loaded yet
 * then, so the switch is read straight from the world's own settings pack.
 */
public final class PackOrder {
    /** FTF's generated preset pack (FTFWorldPresets.GENERATED_PRESET_PACK_ID). */
    public static final String FTF_PRESET_PACK = "file/freeterraforged-preset.zip";

    private PackOrder() {
    }

    /** The packs with FTF's preset pack last, the others in their order; the same packs when it isn't among them. */
    public static List<String> presetLast(Collection<String> selected, String preset) {
        List<String> ordered = new ArrayList<>(selected.size());
        boolean found = false;
        for (String id : selected) {
            if (id.equals(preset)) {
                found = true;
            } else {
                ordered.add(id);
            }
        }
        if (found) {
            ordered.add(preset);
        }
        return ordered;
    }

    /**
     * Whether a new world (initMode: no level.dat yet) whose settings pack is not there yet still wants the preset last: it gets our
     * defaults as the server is about to start (NewWorldDefaults), PACK_ORDER among them, but the packs are picked before that, and
     * {@link #wanted} finds no pack to read the switch from. Without this Still Life's minecraft:overworld noise settings won over the
     * preset's in such a world (the router of a plain world 576 tall from y -64): the blocks followed another land than FTF's cells.
     */
    public static boolean wantedByDefaults(Collection<String> selected, boolean initMode, boolean defaultsApply, boolean defaultsOn) {
        return initMode && defaultsApply && defaultsOn && selected.contains(FTF_PRESET_PACK) && !selected.contains(WorldSettings.PACK_ID);
    }

    /** Whether the world's own settings pack, selected among these, has PACK_ORDER on. */
    public static boolean wanted(PackRepository repository, Collection<String> selected) {
        if (!selected.contains(WorldSettings.PACK_ID) || !selected.contains(FTF_PRESET_PACK)) {
            return false;
        }
        Pack pack = repository.getPack(WorldSettings.PACK_ID);
        if (pack == null) {
            return false;
        }
        try (PackResources resources = pack.open()) {
            IoSupplier<InputStream> entry = resources.getResource(PackType.SERVER_DATA,
                ResourceLocation.fromNamespaceAndPath(AdditionalTerrain.MOD_ID, WorldSettings.ENTRY_PATH));
            if (entry == null) {
                return false;
            }
            try (InputStreamReader in = new InputStreamReader(entry.get(), StandardCharsets.UTF_8)) {
                TerrainExtras extras = WorldSettings.parse(in);
                return extras.on(Feature.PACK_ORDER);
            }
        } catch (Exception e) {
            AdditionalTerrain.LOG.warn("Additional Terrain: could not read this world's settings pack for the pack order: {}", e.toString());
            return false;
        }
    }
}
