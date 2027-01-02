package addterrain.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The side menu's entries, in order: FreeTerraForged's own pages in our order (as our fork had them), then "Additional Terrain" and
 * "Additional Features". No game classes here, so the order can be tested.
 */
public final class MenuOrder<T> {
    public static final String PRESETS = "presets";
    public static final String TERRAIN = "additional_terrain";
    public static final String FEATURES = "additional_features";

    /**
     * One of FTF's pages: our id, his class (simple name, in his presetconfig package), the key of his page title, and our own short
     * label's key where we use one (null: his title without " Settings").
     */
    public record FtfPage(String id, String className, String titleKey, String labelKey) {
    }

    public static final List<FtfPage> FTF_PAGES = List.of(
        new FtfPage(PRESETS, "PresetListPage", "freeterraforged.gui.selectPreset.title", MenuText.pageKey(PRESETS)),
        new FtfPage("world", "WorldSettingsPage", "freeterraforged.gui.worldSettings.title", null),
        new FtfPage("surface", "SurfaceSettingsPage", "freeterraforged.gui.surfaceSettings.title", null),
        new FtfPage("underground", "UndergroundSettingsPage", "freeterraforged.gui.undergroundSettings.title", null),
        new FtfPage("climate", "ClimateSettingsPage", "freeterraforged.gui.climateSettings.title", null),
        new FtfPage("terrain", "TerrainSettingsPage", "freeterraforged.gui.terrainSettings.title", null),
        new FtfPage("river", "RiverSettingsPage", "freeterraforged.gui.riverSettings.title", null),
        new FtfPage("island", "IslandSettingsPage", "freeterraforged.gui.islandSettings.title", null),
        new FtfPage("filters", "ErosionFilterSettingsPage", "freeterraforged.gui.filterSettings.title", MenuText.pageKey("filters")),
        new FtfPage("miscellaneous", "MiscellaneousPage", "freeterraforged.gui.miscellaneousSettings.title", null),
        new FtfPage("validation", "PresetValidationPage", "freeterraforged.gui.validation.title", MenuText.pageKey("validation")));

    private final Map<String, T> pages = new LinkedHashMap<>();

    /** Adds an entry at the end, or replaces the page of an entry already there (it keeps its place). */
    public synchronized void register(String id, T page) {
        this.pages.put(id, page);
    }

    public synchronized T page(String id) {
        return this.pages.get(id);
    }

    /** The entries shown. In a Re-Create of a world FTF opens on its World page and never goes back to the preset list; nor do we. */
    public synchronized List<String> ids(boolean recreate) {
        List<String> out = new ArrayList<>(this.pages.keySet());
        if (recreate) {
            out.remove(PRESETS);
        }
        return out;
    }

    /** The entry before (step -1) or after (step 1) the given one in the menu, for a page's << and >>. */
    public synchronized Optional<String> neighbour(String id, int step, boolean recreate) {
        List<String> ids = this.ids(recreate);
        int at = ids.indexOf(id);
        if (at < 0 || at + step < 0 || at + step >= ids.size()) {
            return Optional.empty();
        }
        return Optional.of(ids.get(at + step));
    }

    /** "World Settings" becomes "World", as in our fork's menu. */
    public static String shortLabel(String title) {
        String cut = " Settings";
        return title.endsWith(cut) ? title.substring(0, title.length() - cut.length()) : title;
    }
}
