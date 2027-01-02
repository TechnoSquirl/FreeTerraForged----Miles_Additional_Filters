package addterrain.stack.types;

import addterrain.stack.FilterSettings;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The terrain types of a world, in the order the page lists them. Made from the presets (FilterSettings.picks: every preset of a
 * climate and ground is a type, the same name across climates one type), with the point-like types after them.
 */
public final class TerrainTypes {
    public static final Codec<TerrainTypes> CODEC = TerrainType.CODEC.listOf().xmap(TerrainTypes::new, t -> t.list);
    /** The point-like types: only sprinkled in (their land comes with their features, phase 3). */
    public static final List<String> POINTS = List.of("Volcanoes", "Glaciers", "Islands", "Cliff coasts");

    public final List<TerrainType> list = new ArrayList<>();

    public TerrainTypes(List<TerrainType> types) {
        types.forEach(t -> this.list.add(t.copy()));
    }

    public TerrainTypes copy() {
        return new TerrainTypes(this.list);
    }

    public int indexOf(String name) {
        for (int i = 0; i < this.list.size(); i++) {
            if (this.list.get(i).name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    public TerrainType get(String name) {
        int i = this.indexOf(name);
        return i < 0 ? null : this.list.get(i);
    }

    /** Whether a preset of this name has a real place's land (not one made for a world of ours, "made_..."). */
    static boolean real(String land) {
        return land != null && !land.isEmpty() && !land.startsWith("made_");
    }

    /**
     * The types of a world's presets, with the starting values a new world gets: every one on; Base, which keeps the terrain's own
     * land, four times as likely as each other; a little of every one sprinkled into areas others won; the point-like types last.
     */
    public static TerrainTypes fromPicks(FilterSettings settings) {
        Map<String, Set<String>> climates = new LinkedHashMap<>();
        Map<String, Set<String>> grounds = new LinkedHashMap<>();
        Map<String, Boolean> realLand = new LinkedHashMap<>();
        settings.picks.forEach((where, picks) -> {
            String group = where.contains("@") ? where.substring(0, where.indexOf('@')) : where;
            String zone = where.contains("@") ? where.substring(where.indexOf('@') + 1) : "everywhere";
            if (!TerrainType.CLIMATES.contains(group) || !TerrainType.GROUNDS.contains(zone)) {
                return;
            }
            for (FilterSettings.Pick pick : picks) {
                climates.computeIfAbsent(pick.name, k -> new LinkedHashSet<>()).add(group);
                grounds.computeIfAbsent(pick.name, k -> new LinkedHashSet<>()).add(zone);
                realLand.merge(pick.name, real(pick.land), Boolean::logicalOr);
            }
        });
        List<TerrainType> out = new ArrayList<>();
        climates.forEach((name, in) -> {
            boolean base = name.equals("Base");
            out.add(new TerrainType(name, true, base ? 4.0F : 1.0F, base ? 0.0F : realLand.get(name) ? 0.03F : 0.05F,
                ordered(in, TerrainType.CLIMATES), ordered(grounds.get(name), TerrainType.GROUNDS), false));
        });
        for (String point : POINTS) {
            List<String> where = point.equals("Glaciers") ? List.of("cold_dry", "cold_wet") : TerrainType.CLIMATES;
            out.add(new TerrainType(point, true, 0.0F, 0.08F, where, TerrainType.GROUNDS, true));
        }
        return new TerrainTypes(out);
    }

    private static List<String> ordered(Set<String> in, List<String> order) {
        return order.stream().filter(in::contains).toList();
    }
}
