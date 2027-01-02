package addterrain;

import java.util.Locale;

/**
 * The mod's features, each a plain yes/no in the world's settings, and the terrain stack (TERRAIN), which is not a yes/no of the
 * Features page: its terrain types on the Additional Terrain page drive it. Every hook names its feature, so Guard can switch it off.
 */
public enum Feature {
    ZONES, VILLAGE_FIT, STRONGHOLDS_IN_BACKGROUND, DEEP_MONUMENTS, PACK_ORDER, COAST_LAND_IS_LAND, OUR_BIOMES, CLIFFS, SEA_ARCHES, GLACIERS, WATERFALLS, ICEBERGS, TERRAIN;

    /**
     * Whether FreeTerraForged makes it itself now (1.0.0090: waterfalls and valley glaciers), so ours stays off whatever a world's pack
     * says, never making a second set. Our other kinds of glacier will be features of their own.
     */
    public boolean handedToFtf() {
        return this == WATERFALLS || this == GLACIERS;
    }

    /** Whether the Additional Features page shows it as a yes/no. */
    public boolean toggle() {
        return this != TERRAIN;
    }

    /** The features the Additional Features page shows, in order. */
    public static java.util.List<Feature> toggles() {
        return java.util.Arrays.stream(values()).filter(Feature::toggle).toList();
    }

    /** The name in the settings file: lower case. */
    public String key() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /** The feature of a mixin class named after it ("VillageFit_JigsawMixin" -> VILLAGE_FIT), or null. */
    public static Feature ofMixin(String mixinClass) {
        String simple = mixinClass.substring(mixinClass.lastIndexOf('.') + 1);
        int cut = simple.indexOf('_');
        if (cut <= 0) {
            return null;
        }
        String camel = simple.substring(0, cut);
        String snake = camel.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT);
        for (Feature f : values()) {
            if (f.name().equals(snake)) {
                return f;
            }
        }
        return null;
    }
}
