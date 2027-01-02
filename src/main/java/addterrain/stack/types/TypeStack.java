package addterrain.stack.types;

import addterrain.stack.FilterSettings;
import addterrain.stack.filter.TerrainStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.mojang.serialization.JsonOps;

/**
 * The filter stack's settings made from the terrain types: every climate gets one preset slot per type that may stand in it (slot 0
 * is none: no filters of that climate), filled with the type's presets for mountains and lowlands and, unless it has a real place's
 * land, the climate's own filters for everywhere, steep and flat ground. Which slot acts at a place is what the placement says there
 * (TerrainStack.Chooser), so the stack never draws presets of its own.
 */
public final class TypeStack {
    private static final String[] ZONES = {"everywhere", "mountains", "lowlands", "steep", "flat"};

    /** The settings the stack runs by. */
    public final FilterSettings settings;
    /** slot[group][type]: the slot a type has in a climate group (1 to 6, as TerrainStack.GROUPS), 0 where none. */
    private final int[][] slot;
    /** The type of each slot of a group, -1 for slot 0. */
    private final int[][] typeOf;
    /** land[group][type][ground]: the land a type has (RealLand place or ""), by ground (Placement.MOUNTAINS, LOWLANDS). */
    private final String[][][] land;
    private final int base;

    private TypeStack(FilterSettings settings, int[][] slot, int[][] typeOf, String[][][] land, int base) {
        this.settings = settings;
        this.slot = slot;
        this.typeOf = typeOf;
        this.land = land;
        this.base = base;
    }

    /** The slot of a group (1 to 6) a type stands in at a place; a type that has none there falls back to Base's, then to none. */
    public int slotFor(int group, int type) {
        if (group <= 0 || group >= this.slot.length) {
            return 0;
        }
        int s = type >= 0 && type < this.slot[group].length ? this.slot[group][type] : 0;
        if (s == 0 && this.base >= 0 && type >= 0) {
            s = this.slot[group][this.base];
        }
        return s;
    }

    /** The type (index) of a group's slot, or -1. */
    public int typeOf(int group, int slot) {
        return group > 0 && group < this.typeOf.length && slot > 0 && slot < this.typeOf[group].length ? this.typeOf[group][slot] : -1;
    }

    /** Whether a type's land is a real place's (its filters are light: they lower no land at large). */
    public boolean real(int type) {
        for (int g = 1; type >= 0 && g < this.land.length; g++) {
            String l = type < this.land[g].length ? this.land[g][type][Placement.MOUNTAINS] : null;
            if (l != null && TerrainTypes.real(l)) {
                return true;
            }
        }
        return false;
    }

    /** The land a type has in a climate (index into TerrainType.CLIMATES) on a ground, or null for the terrain's own. */
    public String land(int climate, int type, int ground) {
        if (climate < 0 || climate >= 6 || type < 0 || type >= this.land[climate + 1].length) {
            return null;
        }
        String l = this.land[climate + 1][type][ground];
        return l == null || l.isEmpty() ? null : l;
    }

    /** The stack's settings for a world with these types. */
    public static TypeStack of(FilterSettings source, TerrainTypes types) {
        FilterSettings out = source.copy();
        out.picks.clear();
        String[] groups = TerrainStack.GROUPS;
        int n = types.list.size();
        int[][] slot = new int[groups.length][n];
        int[][] typeOf = new int[groups.length][];
        String[][][] land = new String[groups.length][n][2];
        int base = types.indexOf("Base");
        for (int g = 1; g < groups.length; g++) {
            String group = groups[g];
            List<Integer> standing = new ArrayList<>();
            for (int t = 0; t < n; t++) {
                TerrainType type = types.list.get(t);
                if (type.on && !type.point && type.climates.contains(group) && has(source, group, type.name)) {
                    standing.add(t);
                }
            }
            typeOf[g] = new int[standing.size() + 1];
            Arrays.fill(typeOf[g], -1);
            if (standing.isEmpty()) {
                // no type here: the climate keeps its own filters (settings made before there were types, or none at all)
                continue;
            }
            // a real place's area runs on into other climates, and its filters with it: Base's were made for the terrain's own land
            Map<Integer, String> from = new LinkedHashMap<>();
            for (int t = 0; t < n; t++) {
                TerrainType type = types.list.get(t);
                if (type.on && !type.point && !standing.contains(t)) {
                    String home = home(source, type, g);
                    if (home != null) {
                        from.put(t, home);
                    }
                }
            }
            standing.addAll(from.keySet());
            typeOf[g] = new int[standing.size() + 1];
            Arrays.fill(typeOf[g], -1);
            // the climate's own filters, before they are cleared from slot 0
            Map<String, FilterSettings.StackEntry> own = new LinkedHashMap<>();
            source.stack.forEach((key, e) -> {
                if (key.startsWith(group + "/") || key.startsWith(group + "@")) {
                    own.put(key.substring(group.length()), e);
                }
            });
            for (int s = Math.max(out.presetCount(group), standing.size() + 1) - 1; s >= 0; s--) {
                out.clearPreset(group, s);
            }
            out.presetsOff.add(group);
            // types whose filters are the same here share one slot (Base, Realms and Fantasy differ only in their land, which the big
            // pass lays by type): a tile with all three runs those filters once, not three times
            Map<String, Integer> bySignature = new LinkedHashMap<>();
            int slots = 0;
            for (int t : standing) {
                TerrainType type = types.list.get(t);
                String home = from.getOrDefault(t, group);
                FilterSettings.Pick mountains = pick(source, home, "mountains", type.name), lowlands = pick(source, home, "lowlands", type.name);
                boolean real = mountains != null && TerrainTypes.real(mountains.land);
                if (home.equals(group)) {
                    land[g][t][Placement.MOUNTAINS] = mountains == null ? "" : mountains.land;
                    land[g][t][Placement.LOWLANDS] = lowlands == null ? "" : lowlands.land;
                }
                Map<String, FilterSettings.StackEntry> mine = new LinkedHashMap<>();
                for (String zone : ZONES) {
                    FilterSettings.Pick p = pick(source, home, zone, type.name);
                    boolean ownPick = p != null && (p.on || zone.equals("mountains") || zone.equals("lowlands"));
                    String head = zone.equals("everywhere") ? "/" : "@" + zone + "/";
                    if (ownPick) {
                        p.filters.forEach((kind, entry) -> {
                            FilterSettings.StackEntry e = entry.copy();
                            e.where = zone;
                            mine.put(head + kind, e);
                        });
                    } else if (!real) {
                        own.forEach((rest, entry) -> {
                            if (rest.startsWith(head)) {
                                mine.put(rest, entry.copy());
                            }
                        });
                    }
                }
                StringBuilder sig = new StringBuilder();
                mine.forEach((rest, e) -> sig.append(rest).append('=').append(FilterSettings.StackEntry.CODEC.encodeStart(JsonOps.INSTANCE, e).result().map(Object::toString).orElse("?")).append(';'));
                Integer shared = bySignature.get(sig.toString());
                if (shared != null) {
                    slot[g][t] = shared;
                    continue;
                }
                int k = ++slots;
                bySignature.put(sig.toString(), k);
                String name = FilterSettings.presetGroup(group, k);
                slot[g][t] = k;
                typeOf[g][k] = t;
                out.presetNames.put(name, type.name);
                mine.forEach((rest, e) -> out.stack.put(name + rest, e));
                for (String key : source.order) {
                    if (key.startsWith(group + "/") || key.startsWith(group + "@")) {
                        String key2 = name + key.substring(group.length());
                        if (out.stack.containsKey(key2)) {
                            out.order.add(key2);
                        }
                    }
                }
            }
            out.presetCount(group, slots + 1);
        }
        return new TypeStack(out, slot, typeOf, land, base);
    }

    /** The climate whose presets a real place takes along into another one (g): the nearest it has filters in, or null if it has none. */
    private static String home(FilterSettings source, TerrainType type, int g) {
        String best = null;
        int least = Integer.MAX_VALUE;
        for (int h = 1; h < TerrainStack.GROUPS.length; h++) {
            String group = TerrainStack.GROUPS[h];
            FilterSettings.Pick p = type.climates.contains(group) ? pick(source, group, "mountains", type.name) : null;
            int far = 2 * Math.abs((h - 1) / 2 - (g - 1) / 2) + ((h & 1) == (g & 1) ? 0 : 1);
            if (p != null && TerrainTypes.real(p.land) && !p.filters.isEmpty() && far < least) {
                best = group;
                least = far;
            }
        }
        return best;
    }

    private static boolean has(FilterSettings source, String group, String name) {
        return Arrays.stream(ZONES).anyMatch(zone -> pick(source, group, zone, name) != null);
    }

    private static FilterSettings.Pick pick(FilterSettings source, String group, String zone, String name) {
        for (FilterSettings.Pick p : source.picks(group, zone)) {
            if (p.name.equals(name)) {
                return p;
            }
        }
        return null;
    }
}
