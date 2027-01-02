package addterrain.stack;

import addterrain.stack.filter.FilterPresets;
import addterrain.stack.filter.TerrainStack;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The filters each real place's terrain type starts with, fitted to what its rock does: beds and walls for the canyon and table lands,
 * crests and broken edges for young high ranges, worn round backs for old ones. Light, since its land is measured land already.
 */
public final class PlaceFilters {
    private static final Map<String, String> PLACES = new HashMap<>();

    static {
        String[] all = {
            "altai rocky_sharp 0.3 ridged 0.25", "khangai washed_off 0.35 smooth_ridges 0.3", "steppe washed_off 0.3 smooth 0.25", "pamir rocky_sharp 0.4 angle_break 0.25",
            "ladakh strata 0.3 rocky_sharp 0.3", "brooks rocky_layers 0.3 ridged 0.25",
            "swiss_alps rocky_sharp 0.35 ridged 0.25", "southern_alps ridged 0.35 rocky_sharp 0.3", "alaska_range rocky_sharp 0.35 angle_break 0.25",
            "fjords cliffs 0.35 smooth_ridges 0.3", "paine cliffs 0.4 strata 0.3", "iceland rocky_layers 0.35 ledges 0.3",
            "grand_canyon terrace_irregular 0.35 rocky_layers 0.35", "monument_valley cliffs 0.4 terrace_irregular 0.3", "zion cliffs 0.4 strata 0.3", "cappadocia ridged 0.3 chipped 0.25",
            "loess terrace_steep 0.3 washed_off 0.3", "nevada rocky_wide 0.3 washed_off 0.25",
            "smokies smooth_ridges 0.35 washed_off 0.3", "zhangjiajie cliffs 0.4 rocky_hard 0.3", "scotland rocky_wide 0.3 smooth 0.25", "blue_mountains ledges 0.35 cliffs 0.3",
            "japan_alps ridged 0.3 rocky_sharp 0.25", "cascades rocky_sharp 0.35 angle_break 0.2",
            "macdonnell strata 0.35 rocky_layers 0.3", "kata_tjuta inflate 0.35 smooth 0.3", "bungle strata 0.35 inflate 0.3", "hoggar rocky_sharp 0.35 chipped 0.25",
            "wadi_rum cliffs 0.4 rocky_wide 0.25", "fish_river terrace_irregular 0.35 rocky_layers 0.3",
            "papua_volcanoes ridged 0.3 smooth 0.2", "gran_sabana cliffs 0.4 rocky_plateaus 0.25", "kauai ridged 0.35 angle_break 0.2", "roraima cliffs 0.4 ledges 0.3",
            "new_guinea ridged 0.3 smooth_ridges 0.25", "ghats rocky_layers 0.3 smooth_ridges 0.25"
        };
        for (String line : all) {
            int cut = line.indexOf(' ');
            PLACES.put(line.substring(0, cut), line.substring(cut + 1));
        }
    }

    private PlaceFilters() {
    }

    /** The filters a place starts with in a climate, none where it is not known. */
    public static Map<String, FilterSettings.StackEntry> of(String place, String climate) {
        Map<String, FilterSettings.StackEntry> out = new LinkedHashMap<>();
        String line = PLACES.get(place);
        if (line == null) {
            return out;
        }
        String[] words = line.split(" ");
        for (int i = 0; i < words.length; i += 2) {
            TerrainStack.Kind kind = TerrainStack.Kind.valueOf(words[i].toUpperCase(java.util.Locale.ROOT));
            FilterSettings.StackEntry e = new FilterSettings.StackEntry(0.0F, 0.5F, 0.5F, "mountains");
            e.level = 1;
            FilterPresets.defaults(kind, e, climate, "mountains");
            e.strength = Float.parseFloat(words[i + 1]);
            out.put(kind.id(), e);
        }
        return out;
    }

    /**
     * Gives every real place's preset that has none yet its filters (one whose filters were all switched off keeps them listed at
     * nothing, so it is left alone). Returns how many got them.
     */
    public static int fill(FilterSettings settings) {
        int n = 0;
        for (Map.Entry<String, List<FilterSettings.Pick>> ground : settings.picks.entrySet()) {
            int cut = ground.getKey().indexOf('@');
            String climate = cut < 0 ? ground.getKey() : ground.getKey().substring(0, cut);
            for (FilterSettings.Pick p : ground.getValue()) {
                if (p.filters.isEmpty() && !p.land.isEmpty() && !p.land.startsWith("made_")) {
                    p.filters.putAll(of(p.land, climate));
                    n += p.filters.isEmpty() ? 0 : 1;
                }
            }
        }
        return n;
    }
}
