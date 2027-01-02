package addterrain.client;

import addterrain.Feature;
import addterrain.settings.CoastAmounts;
import addterrain.settings.TerrainExtras;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** The Additional Features page's state: one yes/no per feature; features of later phases can't be ticked yet. */
public final class FeaturesModel {
    /** What can be switched on so far: phase 1's fixes, our biomes (Task 2.4), the sea arches (Task 2.5). Waterfalls and valley glaciers are FreeTerraForged's now (Feature.handedToFtf). */
    static final Set<Feature> AVAILABLE = EnumSet.of(Feature.VILLAGE_FIT, Feature.STRONGHOLDS_IN_BACKGROUND, Feature.DEEP_MONUMENTS,
        Feature.PACK_ORDER, Feature.COAST_LAND_IS_LAND, Feature.OUR_BIOMES, Feature.SEA_ARCHES);
    /** Those with a big switch of their own at the top of the page: our coasts, our biomes. */
    static final Set<Feature> BIG = EnumSet.of(Feature.SEA_ARCHES, Feature.OUR_BIOMES);

    /** The yes/no rows under the sliders, in order: what there is, but for the big switches. */
    public static java.util.List<Feature> listed() {
        return Feature.toggles().stream().filter(f -> AVAILABLE.contains(f) && !BIG.contains(f)).toList();
    }

    private final Map<Feature, Boolean> on = new EnumMap<>(Feature.class);

    private CoastAmounts coast;
    /** The preset of FreeTerraForged's the coast sliders were last taken from; whether they follow the one chosen (not in a Re-Create). */
    private String preset;
    private final boolean follows;

    public FeaturesModel(TerrainExtras start) {
        this(start, false);
    }

    private FeaturesModel(TerrainExtras start, boolean follows) {
        this.on.putAll(start.features());
        this.coast = start.coast();
        this.follows = follows;
    }

    /**
     * Where the page starts: from the settings staged for the world (a Re-Create copies the old world's pack there; a second opening
     * of the customizer finds the one Done staged); else, for a Re-Create, all off as the old world had them; else, for a new world,
     * with every phase-1 fix on (they were always on in our fork of FTF).
     */
    public static FeaturesModel start(TerrainExtras staged, boolean recreate) {
        if (staged != null) {
            return new FeaturesModel(staged, !recreate);
        }
        if (recreate) {
            return new FeaturesModel(TerrainExtras.none());
        }
        Map<Feature, Boolean> fixes = new EnumMap<>(Feature.class);
        AVAILABLE.forEach(f -> fixes.put(f, true));
        return new FeaturesModel(new TerrainExtras(fixes, CoastAmounts.NEW), true);
    }

    public CoastAmounts coast() {
        return this.coast;
    }

    public void coast(CoastAmounts.Slider slider, float value) {
        this.coast = slider.with(this.coast, value);
    }

    /** The preset of FreeTerraForged's now chosen: its kept coast sliders are taken over, when it is another than before. True when they changed. */
    public boolean preset(Path folder, String name) {
        if (!this.follows || name == null || name.equals(this.preset)) {
            return false;
        }
        this.preset = name;
        CoastAmounts kept = CoastAmounts.kept(folder, name).orElse(this.coast);
        boolean changed = !kept.equals(this.coast);
        this.coast = kept;
        return changed;
    }

    /** As the world is made with a preset: the sliders are kept with it. */
    public void keep(Path folder, String name) throws IOException {
        if (this.follows && name != null) {
            this.coast.keep(folder, name);
        }
    }

    public boolean available(Feature f) {
        return AVAILABLE.contains(f);
    }

    public void toggle(Feature f) {
        if (this.available(f)) {
            this.on.put(f, !this.on.getOrDefault(f, false));
        }
    }

    public TerrainExtras extras() {
        return new TerrainExtras(this.on, this.coast);
    }
}
