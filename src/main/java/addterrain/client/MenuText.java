package addterrain.client;

import addterrain.AdditionalTerrain;
import addterrain.Feature;

/** The language keys of our menu's words (the words themselves are in assets/additional_terrain/lang). */
public final class MenuText {
    private static final String T = AdditionalTerrain.MOD_ID + ".terrain.";
    public static final String AREAS = T + "areas";
    public static final String POINTS = T + "points";
    public static final String NONE = T + "none";
    public static final String TYPE_TIP = T + "type.tip";
    public static final String POINT_TIP = T + "point.tip";
    public static final String RARITY = T + "rarity";
    public static final String RARITY_TIP = T + "rarity.tip";
    public static final String RARITY_POINT_TIP = T + "rarity.point_tip";
    public static final String SPRINKLE = T + "sprinkle";
    public static final String SPRINKLE_TIP = T + "sprinkle.tip";
    public static final String EDIT = T + "edit";
    public static final String BACK = T + "back";
    public static final String POINT_FILTERS = T + "point.filters";
    public static final String NO_CLIMATE = T + "no_climate";
    public static final String NOT_HERE = AdditionalTerrain.MOD_ID + ".feature.not_here";

    public static final String COASTS = AdditionalTerrain.MOD_ID + ".coast.title";
    /** The big switches at the top: our terrain, coasts, biomes (their tips: with ".tip"). */
    public static final String BIG = AdditionalTerrain.MOD_ID + ".switch.title";
    public static final String ENABLED = AdditionalTerrain.MOD_ID + ".switch.on";
    public static final String DISABLED = AdditionalTerrain.MOD_ID + ".switch.off";
    public static final String BIG_TERRAIN = AdditionalTerrain.MOD_ID + ".switch.terrain";
    public static final String BIG_COASTS = AdditionalTerrain.MOD_ID + ".switch.coasts";
    public static final String BIG_BIOMES = AdditionalTerrain.MOD_ID + ".switch.biomes";
    public static final String SWITCHES_ABOUT = AdditionalTerrain.MOD_ID + ".feature.about";
    public static final String SWITCHES = AdditionalTerrain.MOD_ID + ".feature.title";

    private MenuText() {
    }

    public static String pageKey(String id) {
        return AdditionalTerrain.MOD_ID + ".menu." + id;
    }

    public static String labelKey(Feature f) {
        return AdditionalTerrain.MOD_ID + ".feature." + f.key();
    }

    /** A coast slider's label (its tip: with ".tip"). */
    public static String sliderKey(addterrain.settings.CoastAmounts.Slider s) {
        return AdditionalTerrain.MOD_ID + ".coast." + s.key();
    }

    /** The heading over a group of coast sliders. */
    public static String groupKey(addterrain.settings.CoastAmounts.Group g) {
        return g == addterrain.settings.CoastAmounts.Group.OVERALL ? COASTS : AdditionalTerrain.MOD_ID + ".coast.group." + g.name().toLowerCase(java.util.Locale.ROOT);
    }

    /** What a group of coast sliders is about, in a line under its heading. */
    public static String aboutKey(addterrain.settings.CoastAmounts.Group g) {
        return g == addterrain.settings.CoastAmounts.Group.OVERALL ? AdditionalTerrain.MOD_ID + ".coast.about" : groupKey(g) + ".about";
    }

    public static String tipKey(Feature f) {
        return labelKey(f) + ".tip";
    }
}
