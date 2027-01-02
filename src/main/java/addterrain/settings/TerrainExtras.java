package addterrain.settings;

import addterrain.Feature;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** A world's yes/no features and its coast sliders. Missing or unknown names are off, so a world made before the mod generates as plain FTF. */
public record TerrainExtras(Map<Feature, Boolean> features, CoastAmounts coast) {
    public static final Codec<TerrainExtras> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.unboundedMap(Codec.STRING, Codec.BOOL).optionalFieldOf("features", Map.of()).forGetter(TerrainExtras::byName),
        CoastAmounts.CODEC.optionalFieldOf("coast", CoastAmounts.PLAIN).forGetter(TerrainExtras::coast)
    ).apply(i, TerrainExtras::fromNames));

    public TerrainExtras {
        EnumMap<Feature, Boolean> on = new EnumMap<>(Feature.class);
        features.forEach((f, v) -> {
            if (Boolean.TRUE.equals(v)) {
                on.put(f, true);
            }
        });
        features = Collections.unmodifiableMap(on);
    }

    public TerrainExtras(Map<Feature, Boolean> features) {
        this(features, CoastAmounts.PLAIN);
    }

    public static TerrainExtras none() {
        return new TerrainExtras(Map.of());
    }

    public boolean on(Feature f) {
        return !f.handedToFtf() && this.features.getOrDefault(f, false);
    }

    private Map<String, Boolean> byName() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        this.features.forEach((f, v) -> out.put(f.key(), v));
        return out;
    }

    private static TerrainExtras fromNames(Map<String, Boolean> names, CoastAmounts coast) {
        Map<Feature, Boolean> on = new EnumMap<>(Feature.class);
        for (Feature f : Feature.values()) {
            if (Boolean.TRUE.equals(names.get(f.key()))) {
                on.put(f, true);
            }
        }
        return new TerrainExtras(on, coast);
    }
}
