package addterrain.client;

import addterrain.settings.TerrainPack;
import addterrain.stack.FilterSettings;
import addterrain.stack.Looks;
import addterrain.stack.types.TerrainType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * The Additional Terrain page's state for one customizer: the world's terrain settings (FilterSettings with its terrain types), or
 * none (the world stays plain FreeTerraForged). The editing the pages do lives here, so it can be tested without a screen.
 */
public final class TerrainModel {
    @Nullable
    private FilterSettings settings;

    public TerrainModel(@Nullable FilterSettings settings) {
        this.settings = settings;
        if (settings != null && settings.types == null) {
            settings.types = settings.typesOrDefault();
        }
    }

    /**
     * Where the page starts: the settings staged for the world (a Re-Create copies the old world's pack; a second opening finds the one
     * Done staged); else, for a Re-Create, none (the old world had none); else, for a new world, our presets as types, all on.
     */
    public static TerrainModel start(@Nullable FilterSettings staged, boolean recreate) {
        if (staged != null) {
            addterrain.stack.PlaceFilters.fill(staged);
            return new TerrainModel(staged);
        }
        return new TerrainModel(recreate ? null : TerrainPack.defaults());
    }

    @Nullable
    public FilterSettings settings() {
        return this.settings;
    }

    /** Whether our terrain shapes the world (the big switch). */
    public boolean on() {
        return this.settings != null && this.settings.enabled;
    }

    /** The big switch: off, everything chosen is kept and does nothing; on in a world that had none, it starts from our presets. */
    public void on(boolean on) {
        if (on && this.settings == null) {
            this.settings = TerrainPack.defaults();
        }
        if (this.settings != null) {
            this.settings.enabled = on;
        }
    }

    public List<TerrainType> types() {
        return this.settings == null ? List.of() : this.settings.types.list;
    }

    @Nullable
    public TerrainType type(String name) {
        return this.settings == null ? null : this.settings.types.get(name);
    }

    static boolean real(String land) {
        return land != null && !land.isEmpty() && !land.startsWith("made_");
    }

    /** The type's own preset (Pick) for a climate (TerrainType.CLIMATES) and ground ("everywhere", "mountains", ...), or null. */
    @Nullable
    public FilterSettings.Pick pick(String type, String climate, String zone) {
        if (this.settings == null) {
            return null;
        }
        for (FilterSettings.Pick p : this.settings.picks(climate, zone)) {
            if (p.name.equals(type)) {
                return p;
            }
        }
        return null;
    }

    /** The real place's land a type has anywhere (its mountains, else its lowlands), or "". */
    private String realLand(String type) {
        if (this.settings == null) {
            return "";
        }
        for (String zone : List.of("mountains", "lowlands")) {
            for (String climate : TerrainType.CLIMATES) {
                FilterSettings.Pick p = this.pick(type, climate, zone);
                if (p != null && real(p.land)) {
                    return p.land;
                }
            }
        }
        return "";
    }

    /**
     * The filters of a type for a climate and ground, to edit: its own preset there, made if it has none, starting from what acts there
     * now (the climate's own filters, unless the type has a real place's land, whose land comes alone). Being edited, it acts
     * (Pick.on), in place of the climate's own filters for that type.
     */
    public Map<String, FilterSettings.StackEntry> filters(String type, String climate, String zone) {
        FilterSettings.Pick p = this.pick(type, climate, zone);
        if (p == null) {
            boolean real = !this.realLand(type).isEmpty();
            Map<String, FilterSettings.StackEntry> start = new LinkedHashMap<>();
            if (!real) {
                String head = FilterSettings.ground(climate, zone) + "/";
                this.settings.stack.forEach((key, e) -> {
                    if (key.startsWith(head)) {
                        start.put(key.substring(head.length()), e);
                    }
                });
            }
            p = new FilterSettings.Pick(type, true, "", start);
            this.settings.picks.computeIfAbsent(FilterSettings.ground(climate, zone), k -> new ArrayList<>()).add(p);
        }
        p.on = true;
        return p.filters;
    }

    /** The presets to load for a climate and ground: those made for it first, then those for any climate, then those of the other climates. */
    public static List<List<Looks.Entry>> looks(String climate, String zone) {
        List<Looks.Entry> here = new ArrayList<>(), any = new ArrayList<>(), others = new ArrayList<>();
        for (Looks.Entry e : Looks.all()) {
            if (e.filters().isEmpty()) {
                continue;
            }
            boolean ground = e.zone().isEmpty() || e.zone().equals(zone);
            if (e.climate().equals(climate) && ground) {
                here.add(e);
            } else if (e.climate().isEmpty() && ground) {
                any.add(e);
            } else {
                others.add(e);
            }
        }
        return List.of(here, any, others);
    }

    /** What the last preset loaded took the place of: where, and its filters. */
    private String undoWhere = "";
    private final Map<String, FilterSettings.StackEntry> undo = new LinkedHashMap<>();

    /** Loads a preset's filters into a type for a climate and ground, in place of those there (undoLoad brings them back). */
    public void load(String type, String climate, String zone, Map<String, FilterSettings.StackEntry> look) {
        Map<String, FilterSettings.StackEntry> now = this.filters(type, climate, zone);
        this.undo.clear();
        this.undo.putAll(now);
        this.undoWhere = type + "|" + climate + "|" + zone;
        now.clear();
        look.forEach((kind, e) -> {
            FilterSettings.StackEntry mine = e.copy();
            mine.where = zone;
            now.put(kind, mine);
        });
    }

    public boolean canUndo(String type, String climate, String zone) {
        return this.undoWhere.equals(type + "|" + climate + "|" + zone);
    }

    public void undoLoad(String type, String climate, String zone) {
        if (this.canUndo(type, climate, zone)) {
            Map<String, FilterSettings.StackEntry> now = this.filters(type, climate, zone);
            now.clear();
            now.putAll(this.undo);
            this.undoWhere = "";
        }
    }

    /** Saves a type's filters for a climate and ground as a preset under its name (written over if there is one); what it is called. */
    public String save(String type, String climate, String zone) throws java.io.IOException {
        Map<String, FilterSettings.StackEntry> on = new LinkedHashMap<>();
        this.filters(type, climate, zone).forEach((kind, e) -> {
            if (e.strength > 0.0F) {
                on.put(kind, e);
            }
        });
        return Looks.save(type, climate, zone, climate + " " + zone, "", on).name();
    }

    /**
     * Lets a type stand in a climate or not. Standing in one it needs a preset there for each of its grounds: made where missing, with
     * the real place's land it has elsewhere (a made-up land is of one climate only, so there it keeps the terrain's own).
     */
    public void climate(String name, String climate, boolean on) {
        TerrainType t = this.type(name);
        if (t == null) {
            return;
        }
        if (!on) {
            t.climates.remove(climate);
            return;
        }
        List<String> keep = new ArrayList<>(TerrainType.CLIMATES.stream().filter(c -> c.equals(climate) || t.climates.contains(c)).toList());
        t.climates.clear();
        t.climates.addAll(keep);
        for (String ground : t.grounds) {
            this.ensure(name, climate, ground);
        }
    }

    /** Lets a type win areas of a ground (mountains, lowlands) or not; a ground it takes gets a preset in each of its climates. */
    public void ground(String name, String ground, boolean on) {
        TerrainType t = this.type(name);
        if (t == null) {
            return;
        }
        if (!on) {
            t.grounds.remove(ground);
            return;
        }
        List<String> keep = new ArrayList<>(TerrainType.GROUNDS.stream().filter(g -> g.equals(ground) || t.grounds.contains(g)).toList());
        t.grounds.clear();
        t.grounds.addAll(keep);
        for (String climate : t.climates) {
            this.ensure(name, climate, ground);
        }
    }

    private void ensure(String name, String climate, String ground) {
        if (this.settings == null || this.type(name).point || this.pick(name, climate, ground) != null) {
            return;
        }
        String land = this.realLand(name);
        Map<String, FilterSettings.StackEntry> from = new LinkedHashMap<>();
        if (!land.isEmpty()) {
            // a real place's filters (if any) go with its land
            for (String c : TerrainType.CLIMATES) {
                FilterSettings.Pick other = this.pick(name, c, "mountains");
                if (other != null && other.land.equals(land)) {
                    from.putAll(other.filters);
                    break;
                }
            }
        }
        this.settings.picks.computeIfAbsent(FilterSettings.ground(climate, ground), k -> new ArrayList<>()).add(new FilterSettings.Pick(name, true, land, from));
    }
}
