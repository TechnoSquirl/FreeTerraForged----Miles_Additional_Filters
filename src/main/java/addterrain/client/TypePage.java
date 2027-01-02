package addterrain.client;

import addterrain.stack.FilterSettings;
import addterrain.stack.Looks;
import addterrain.stack.filter.FilterParams;
import addterrain.stack.filter.FilterPresets;
import addterrain.stack.filter.TerrainStack;
import addterrain.stack.types.TerrainType;
import etcodehome.freeterraforged.client.gui.screen.page.LinkedPageScreen.Page;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetConfigScreen;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetEditorPage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * One terrain type, opened from the Additional Terrain page: on/off, rarity and sprinkle, the climates it stands in, the grounds it
 * wins (mountains, lowlands), and its filters for each of its climates and kinds of ground. The filter editor is our fork's (its
 * Terrain Filters page) without its lab preview, tools and saved looks: FTF's own previews beside it show the land.
 */
public final class TypePage extends PresetEditorPage {
    private static final String[] GROUND_IDS = {"mountains", "lowlands"};
    private static final String[] GROUND_NAMES = {"Mountains", "Lowlands"};
    private static final String[] CATEGORY_TABS = {"Active", "Design", "Effect", "Noise", "Arid", "Terrace", "Drift", "Erosion", "Erosion+", "Sediment"};
    private static final String[][] CATEGORY_KINDS = {{}, {"General", "Design"}, {"Effect"}, {"Noise"}, {"Arid"}, {"Terrace"}, {"Drift"}, {"Basic Erosion"}, {"Advanced Erosion"}, {"Sediment"}};
    private static final String[] CATEGORY_TIPS = {
        "Every filter switched on here, in the order they run. Switch one off for now.",
        "General shapes: raise, lower, curve, smooth or flatten the land.",
        "Bends the land: swirls, distortion, blocks and other effects.",
        "Adds noise of many kinds: bumps, ridges, billows, cells.",
        "Dry country: dunes, canyons, rocks, wind.",
        "Steps and layers: terraces, ledges, plateaus, cliffs.",
        "Wind and drift: streaks, snow and sand blown along the ground.",
        "Simple water erosion: flows, gullies, worn ridges. Quick.",
        "Erosion by running water worked out drop by drop: the most natural, and the slowest.",
        "What water and slopes leave behind: scree, mud, filled valley floors."
    };
    private static final String[] ZONE_TIPS = {
        "All ground of this climate, high and low.", "High ground: from about 90 to 170 blocks above the sea on.", "Low ground: below about 60 to 130 blocks above the sea.",
        "Only where the ground is steep: cliffs and valley sides.", "Only where the ground is level: plains, plateaus, valley floors."
    };
    private static int climateTab;
    private static int zoneTab = 1;
    private static int category;
    private static String opened = "";
    private static final Map<String, Float> REMEMBERED = new HashMap<>();

    private final String name;

    public TypePage(PresetConfigScreen screen, String name) {
        super(screen);
        this.name = name;
    }

    PresetConfigScreen screen() {
        return this.screen;
    }

    @Override
    public Component title() {
        return Component.translatable(MenuText.pageKey(MenuOrder.TERRAIN)).append(": " + this.name);
    }

    @Override
    public void init() {
        double scroll = this.left != null ? this.left.getScrollAmount() : 0.0;
        super.init();
        try {
            this.build();
            this.left.setScrollAmount(scroll);
        } catch (Throwable t) {
            MenuLog.once("a terrain type's page", t);
        }
    }

    /** Builds the page again (what is listed depends on what was clicked), keeping where the list was scrolled to. */
    private void rebuild() {
        this.screen.setPage(this);
    }

    private void changed() {
        TerrainPage.changed(this, WorldPackHook.terrain(this.screen));
    }

    private void build() {
        TerrainModel model = WorldPackHook.terrain(this.screen);
        TerrainType type = model.type(this.name);
        this.left.addWidget(Button.builder(Component.translatable(MenuText.BACK), b -> this.screen.setPage(new TerrainPage(this.screen))).build());
        if (type == null) {
            return;
        }
        this.left.addWidget(TerrainPage.row(this, model, type, false));
        this.left.addWidget(new LabWidgets.Header("Climates", "(where it may stand)", "It takes part in the roll only for areas of these climates."));
        for (int g = 1; g < TerrainStack.GROUPS.length; g++) {
            String climate = TerrainStack.GROUPS[g];
            this.left.addWidget(CycleButton.booleanBuilder(CommonComponents.GUI_YES, CommonComponents.GUI_NO)
                .withInitialValue(type.climates.contains(climate))
                .create(0, 0, 200, 20, Component.literal(TerrainStack.GROUP_NAMES[g]), (b, value) -> {
                    model.climate(this.name, climate, value);
                    this.changed();
                    this.rebuild();
                }));
        }
        this.left.addWidget(new LabWidgets.Header("Ground", "(the areas it may win)", "Mountains: whole ranges. Lowlands: regions a few kilometres across."));
        for (int z = 0; z < GROUND_IDS.length; z++) {
            String ground = GROUND_IDS[z];
            this.left.addWidget(CycleButton.booleanBuilder(CommonComponents.GUI_YES, CommonComponents.GUI_NO)
                .withInitialValue(type.grounds.contains(ground))
                .create(0, 0, 200, 20, Component.literal(GROUND_NAMES[z]), (b, value) -> {
                    model.ground(this.name, ground, value);
                    this.changed();
                    this.rebuild();
                }));
        }
        if (type.point) {
            this.left.addWidget(Widgets.label(Component.translatable(MenuText.POINT_FILTERS)));
            return;
        }
        List<String> climates = new ArrayList<>(type.climates);
        if (climates.isEmpty()) {
            this.left.addWidget(Widgets.label(Component.translatable(MenuText.NO_CLIMATE)));
            return;
        }
        climateTab = Math.max(0, Math.min(climates.size() - 1, climateTab));
        zoneTab = Math.max(0, Math.min(TerrainStack.ZONES.length - 1, zoneTab));
        category = Math.max(0, Math.min(CATEGORY_TABS.length - 1, category));
        String climate = climates.get(climateTab);
        String zone = TerrainStack.ZONES[zoneTab];
        String[] climateLabels = climates.stream().map(c -> TerrainStack.GROUP_NAMES[TerrainType.CLIMATES.indexOf(c) + 1]).toArray(String[]::new);
        this.left.addWidget(new LabWidgets.Header("Filters", "(of " + this.name + ")", "The filters this type shapes its land with, for each of its climates and kinds of ground."));
        this.grid(climateLabels, null, climateTab, null, i -> {
            climateTab = i;
            opened = "";
            this.rebuild();
        });
        String[] zoneLabels = new String[TerrainStack.ZONES.length];
        for (int z = 0; z < zoneLabels.length; z++) {
            FilterSettings.Pick p = model.pick(this.name, climate, TerrainStack.ZONES[z]);
            long n = p == null ? 0 : p.filters.values().stream().filter(e -> e.strength > 0.0F).count();
            zoneLabels[z] = TerrainStack.ZONE_NAMES[z] + (n > 0 ? " " + n : "");
        }
        this.grid(zoneLabels, null, zoneTab, ZONE_TIPS, i -> {
            zoneTab = i;
            opened = "";
            this.rebuild();
        });
        FilterSettings.Pick pick = model.pick(this.name, climate, zone);
        if (pick != null && !pick.land.isEmpty()) {
            this.left.addWidget(Widgets.label(Component.literal("Land: " + pick.land.replace('_', ' '))));
        }
        this.presets(model, climate, zone);
        this.grid(CATEGORY_TABS, null, category, CATEGORY_TIPS, i -> {
            category = i;
            opened = "";
            this.rebuild();
        });
        // the type's own preset here, made from what acts here now if it has none (TerrainModel.filters)
        this.filterRows(model.filters(this.name, climate, zone), climate, zone);
    }

    private static boolean presetsOpen;
    private static boolean otherPresets;
    /** What the last preset button did, and where (type, climate and ground): said there only. */
    private static String said = "";
    private static String saidAt = "";

    /** The ready-made and saved presets for this climate and ground: a click loads one's filters here. */
    private void presets(TerrainModel model, String climate, String zone) {
        List<List<Looks.Entry>> looks = TerrainModel.looks(climate, zone);
        List<Looks.Entry> here = new ArrayList<>(looks.get(0));
        here.addAll(looks.get(1));
        List<String> labels = new ArrayList<>(List.of((presetsOpen ? "\u25B2  " : "\u25BC  ") + "Presets (" + here.size() + ")", "Save as preset"));
        boolean undo = model.canUndo(this.name, climate, zone);
        if (undo) {
            labels.add("Undo load");
        }
        this.grid(labels.toArray(String[]::new), null, presetsOpen ? 0 : -1, new String[] {"Premade filters for this ground in this climate, and those you saved. Click one to load it here.",
            "Keeps the filters set here as a preset of this climate and ground, called " + this.name + ".", "Brings back the filters that were here before."}, i -> {
            said = "";
            saidAt = this.name + "|" + climate + "|" + zone;
            if (i == 0) {
                presetsOpen = !presetsOpen;
            } else if (i == 1) {
                try {
                    said = "Saved as " + model.save(this.name, climate, zone);
                } catch (java.io.IOException | RuntimeException e) {
                    said = "Could not save it: " + e.getMessage();
                }
            } else {
                model.undoLoad(this.name, climate, zone);
                this.changed();
            }
            this.rebuild();
        });
        if (!said.isEmpty() && saidAt.equals(this.name + "|" + climate + "|" + zone)) {
            this.left.addWidget(Widgets.label(Component.literal(said)));
        }
        if (!presetsOpen) {
            return;
        }
        this.lookRows(model, here, climate, zone, false);
        List<Looks.Entry> others = looks.get(2);
        this.grid(new String[] {(otherPresets ? "\u25B2  " : "\u25BC  ") + others.size() + " presets from other climates and grounds"}, null, otherPresets ? 0 : -1, null, i -> {
            otherPresets = !otherPresets;
            this.rebuild();
        });
        if (otherPresets) {
            this.lookRows(model, others, climate, zone, true);
        }
    }

    private void lookRows(TerrainModel model, List<Looks.Entry> looks, String climate, String zone, boolean from) {
        for (int at = 0; at < looks.size(); at += 2) {
            List<Looks.Entry> two = looks.subList(at, Math.min(looks.size(), at + 2));
            String[] names = new String[2], tips = new String[2];
            Arrays.fill(names, "");
            for (int i = 0; i < two.size(); i++) {
                Looks.Entry e = two.get(i);
                int c = TerrainType.CLIMATES.indexOf(e.climate());
                names[i] = e.name() + (from ? " (" + (c < 0 ? "any" : TerrainStack.GROUP_NAMES[c + 1]) + (e.zone().isEmpty() ? "" : ", " + e.zone()) + ")" : "");
                tips[i] = e.filters().size() + (e.filters().size() == 1 ? " filter: " : " filters: ") + String.join(", ", e.filters().keySet()).replace('_', ' ') + ". Click to load it here.";
            }
            this.left.addWidget(new LabWidgets.TabGrid(names, null, 1, -1, i -> {
                model.load(this.name, climate, zone, two.get(i).filters());
                category = 0;
                opened = "";
                said = "Loaded " + two.get(i).name();
                saidAt = this.name + "|" + climate + "|" + zone;
                this.changed();
                this.rebuild();
            }).tips(tips));
        }
    }

    private void grid(String[] labels, boolean[] dots, int selected, String[] tips, IntConsumer pick) {
        int per = Math.min(5, labels.length);
        for (int start = 0; start < labels.length; start += per) {
            int from = start;
            String[] row = Arrays.copyOfRange(labels, start, Math.min(labels.length, start + per));
            String[] rowTips = tips == null ? new String[row.length] : Arrays.copyOfRange(tips, start, Math.min(tips.length, start + per));
            int sel = selected >= start && selected < start + per ? selected - start : -1;
            this.left.addWidget(new LabWidgets.TabGrid(row, dots == null ? null : Arrays.copyOfRange(dots, start, start + row.length), 1, sel, i -> pick.accept(from + i)).tips(rowTips));
        }
    }

    private static boolean inCategory(TerrainStack.Kind kind, int cat) {
        for (String c : CATEGORY_KINDS[cat]) {
            if (c.equals(kind.category)) {
                return true;
            }
        }
        return false;
    }

    private static float shown(TerrainStack.Kind kind, int slot, float stored) {
        float[] r = FilterParams.shown(kind, slot);
        return r[0] + Math.max(0.0F, Math.min(1.0F, stored)) * (r[1] - r[0]);
    }

    private static float stored(TerrainStack.Kind kind, int slot, float shown) {
        float[] r = FilterParams.shown(kind, slot);
        return Math.max(0.0F, Math.min(1.0F, (shown - r[0]) / (r[1] - r[0])));
    }

    private static final String SLIDER = "gui.slider.additional_terrain.stack.";

    private void filterRows(Map<String, FilterSettings.StackEntry> filters, String climate, String zone) {
        int shown = 0;
        for (TerrainStack.Kind kind : TerrainStack.Kind.values()) {
            FilterSettings.StackEntry existing = filters.get(kind.id());
            boolean isOn = existing != null && existing.strength > 0.0F;
            if (category == 0 ? !isOn : !inCategory(kind, category)) {
                continue;
            }
            FilterSettings.StackEntry entry = filters.computeIfAbsent(kind.id(), k -> new FilterSettings.StackEntry(0.0F, 0.5F, 0.5F, zone));
            boolean on = entry.strength > 0.0F;
            boolean paused = category == 0 && entry.off;
            shown++;
            String id = climate + "@" + zone + "/" + kind.id();
            boolean open = id.equals(opened);
            String scales = "";
            for (int lv = FilterSettings.StackEntry.LEVELS - 1; lv >= 0; lv--) {
                if (entry.step(lv) > 0.0F) {
                    scales += (scales.isEmpty() ? "" : "+") + TerrainStack.CELL[lv] + "x";
                }
            }
            String summary = paused ? "#" + shown + "  off" : on ? (category == 0 ? "#" + shown + "  " : "") + (entry.invert ? "-" : "") + Math.round(entry.strength * 100.0F) + "%" + (category == 0 ? "" : "  " + scales) : "";
            String rowName = category == 0 ? kind.label + " - " + kind.category : kind.label;
            this.left.addWidget(new LabWidgets.FilterRow(rowName, summary, on && !paused, open, category == 0 ? () -> {
                entry.off = !entry.off;
                this.changed();
                this.rebuild();
            } : () -> {
                if (entry.strength > 0.0F) {
                    REMEMBERED.put(id, entry.strength);
                    entry.strength = 0.0F;
                } else {
                    if (!REMEMBERED.containsKey(id)) {
                        entry.level = 1;
                        FilterPresets.defaults(kind, entry, climate, zone);
                    }
                    entry.strength = REMEMBERED.containsKey(id) ? REMEMBERED.get(id) : (entry.strength > 0.0F ? entry.strength : 0.5F);
                    entry.off = false;
                    opened = id;
                }
                this.changed();
                this.rebuild();
            }, () -> {
                opened = id.equals(opened) ? "" : id;
                this.rebuild();
            }));
            if (open) {
                this.settings(kind, entry);
            }
        }
        if (shown == 0) {
            this.left.addWidget(Widgets.label(Component.literal(category == 0 ? "No filters are on here yet." : "None of these filters here.")));
            this.left.addWidget(Widgets.label(LabWidgets.text("Pick a category above and tick a filter.")));
        }
    }

    private void slider(float value, float min, float max, String key, java.util.function.Consumer<Float> set) {
        this.left.addWidget(Widgets.slider(value, min, max, key, (slider, v) -> {
            set.accept((float)slider.scaleValue(v));
            this.changed();
            return v;
        }));
    }

    /** A filter's own settings, opened under its row (as on our fork's page). */
    private void settings(TerrainStack.Kind kind, FilterSettings.StackEntry entry) {
        Map<String, Map<String, Float>> presets = FilterPresets.presets(kind);
        if (!presets.isEmpty()) {
            String[] names = presets.keySet().toArray(String[]::new);
            this.left.addWidget(Widgets.label(LabWidgets.text("Presets")));
            this.grid(names, null, -1, null, i -> {
                FilterPresets.apply(presets.get(names[i]), entry);
                this.changed();
                this.rebuild();
            });
        }
        this.left.addWidget(Widgets.label(LabWidgets.text("Level step strengths")));
        for (int lv = FilterSettings.StackEntry.LEVELS - 1; lv >= 0; lv--) {
            int level = lv;
            this.slider(entry.step(lv) * 100.0F, 0.0F, 100.0F, SLIDER + "step" + lv, v -> entry.step(level, v / 100.0F));
        }
        this.left.addWidget(Widgets.label(LabWidgets.text("Base settings")));
        this.slider(entry.strength, 0.0F, 3.0F, SLIDER + "strength", v -> entry.strength = v);
        this.grid(TerrainStack.COMBINE_NAMES, null, entry.combine, null, i -> {
            entry.combine = i;
            this.changed();
            this.rebuild();
        });
        this.grid(new String[] {entry.vary ? "[x] Vary by region" : "[  ] Vary by region", entry.invert ? "[x] Invert" : "[  ] Invert"}, null, -1, null, i -> {
            if (i == 0) {
                entry.vary = !entry.vary;
            } else {
                entry.invert = !entry.invert;
            }
            this.changed();
            this.rebuild();
        });
        this.left.addWidget(Widgets.label(Component.literal(kind.label + " settings")));
        if (!FilterParams.ownSettings(kind)) {
            this.slider(shown(kind, 0, entry.size), FilterParams.shown(kind, 0)[0], FilterParams.shown(kind, 0)[1], SLIDER + kind.id() + ".size", v -> entry.size = stored(kind, 0, v));
            this.slider(shown(kind, 1, entry.shape), FilterParams.shown(kind, 1)[0], FilterParams.shown(kind, 1)[1], SLIDER + kind.id() + ".shape", v -> entry.shape = stored(kind, 1, v));
            int extras = FilterParams.extras(kind);
            if (extras >= 1) {
                this.slider(shown(kind, 2, entry.a), FilterParams.shown(kind, 2)[0], FilterParams.shown(kind, 2)[1], SLIDER + kind.id() + ".a", v -> entry.a = stored(kind, 2, v));
            }
            if (extras >= 2) {
                this.slider(shown(kind, 3, entry.b), FilterParams.shown(kind, 3)[0], FilterParams.shown(kind, 3)[1], SLIDER + kind.id() + ".b", v -> entry.b = stored(kind, 3, v));
            }
        }
        for (FilterParams.Param param : FilterParams.params(kind)) {
            if (param.options() != null) {
                this.left.addWidget(Widgets.label(Component.literal(param.label())));
                this.grid(param.options(), null, Math.round(FilterParams.value(kind, entry, param)), null, i -> {
                    entry.params.put(param.id(), (float)i);
                    this.changed();
                    this.rebuild();
                });
                continue;
            }
            this.slider(FilterParams.value(kind, entry, param), param.min(), param.max(), SLIDER + "p." + (param.lang() != null ? param.lang() : param.id()),
                v -> entry.params.put(param.id(), v));
        }
        this.left.addWidget(Widgets.label(LabWidgets.text("Mask: where it acts")));
        this.grid(new String[] {"Everywhere", "Patches", "Billows", "Veins", "Cells"}, null, entry.place, null, i -> {
            entry.place = i;
            this.changed();
            this.rebuild();
        });
        if (entry.place > 0) {
            this.slider(entry.placeSize, 0.0F, 1.0F, SLIDER + "place_size", v -> entry.placeSize = v);
            this.slider(entry.cover, 0.0F, 1.0F, SLIDER + "cover", v -> entry.cover = v);
            this.slider(entry.fade, 0.0F, 1.0F, SLIDER + "fade", v -> entry.fade = v);
        }
        this.slider(entry.bleed, 0.0F, 1.0F, SLIDER + "bleed", v -> entry.bleed = v);
        this.left.addWidget(Widgets.label(LabWidgets.text(entry.effects.isEmpty() ? "Mask effects: none yet" : "Mask effects, applied top to bottom")));
        for (int fx = 0; fx < entry.effects.size(); fx++) {
            int at = fx;
            FilterSettings.StackEntry.Effect effect = entry.effects.get(fx);
            int which = Arrays.asList(TerrainStack.EFFECT_IDS).indexOf(effect.type);
            String label = which < 0 ? effect.type : TerrainStack.EFFECT_NAMES[which];
            this.grid(new String[] {(fx + 1) + ". " + label, "\u25B2", "\u25BC", "Remove"}, null, 0, null, i -> {
                if (i == 3) {
                    entry.effects.remove(at);
                } else if (i == 1 && at > 0) {
                    Collections.swap(entry.effects, at, at - 1);
                } else if (i == 2 && at < entry.effects.size() - 1) {
                    Collections.swap(entry.effects, at, at + 1);
                }
                this.changed();
                this.rebuild();
            });
            int settings = TerrainStack.effectSettings(effect.type);
            if (settings >= 1) {
                this.slider(effect.a * 100.0F, 0.0F, 100.0F, SLIDER + "fx." + effect.type + ".a", v -> effect.a = v / 100.0F);
            }
            if (settings >= 2) {
                this.slider(effect.b * 100.0F, 0.0F, 100.0F, SLIDER + "fx." + effect.type + ".b", v -> effect.b = v / 100.0F);
            }
        }
        this.left.addWidget(Widgets.label(LabWidgets.text("Add a mask effect:")));
        this.grid(TerrainStack.EFFECT_NAMES, null, -1, null, i -> {
            String type = TerrainStack.EFFECT_IDS[i];
            entry.effects.add(new FilterSettings.StackEntry.Effect(type, type.equals("clamp") ? 0.25F : 0.5F, type.equals("clamp") ? 0.75F : 0.5F));
            this.changed();
            this.rebuild();
        });
    }

    @Override
    public Optional<Page> previous() {
        return MenuLayout.neighbour(this.screen, MenuOrder.TERRAIN, -1);
    }

    @Override
    public Optional<Page> next() {
        return MenuLayout.neighbour(this.screen, MenuOrder.TERRAIN, 1);
    }
}
