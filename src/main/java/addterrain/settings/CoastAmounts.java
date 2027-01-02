package addterrain.settings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * A world's coast sliders: how far its control points wander from place to place (0: as FreeTerraForged's sliders stand, 1: most), and how
 * many, how big and how worn the coast's parts are (1: as they come; 0: none, where there can be none). A world whose pack says nothing of one
 * has it as it comes, and its control points still.
 */
public record CoastAmounts(float wobble, float cliffs, float cliffHeight, float cliffErosion, float rockLayers, float overhangLeast, float overhangMost, float headlandLength, float arches, float doubleArches,
                           float stacks, float islands, float rocks, float seaCaves, float caveSize, float beachWidth, float seaSlope, float sandBars, float cliffFalls, float seaLedges, float seaHollows, float corals, float seaPlants) {
    /** What a world has whose pack says nothing. */
    public static final CoastAmounts PLAIN = make(Slider::plain);
    /** What a new world starts with. */
    public static final CoastAmounts NEW = Slider.VARIATION.with(PLAIN, 0.5F);

    public static final Codec<CoastAmounts> CODEC = Codec.unboundedMap(Codec.STRING, Codec.FLOAT).xmap(CoastAmounts::read, CoastAmounts::written);

    /** From a file's keys: one it does not name as it comes, one not known left out. */
    private static CoastAmounts read(Map<String, Float> by) {
        return make(s -> by.getOrDefault(s.key(), s.plain()));
    }

    /** The keys of those not as they come. */
    private static Map<String, Float> written(CoastAmounts a) {
        Map<String, Float> by = new LinkedHashMap<>();
        for (Slider s : Slider.values()) {
            if (s.of(a) != s.plain()) {
                by.put(s.key(), s.of(a));
            }
        }
        return by;
    }

    public CoastAmounts {
        wobble = clamp(wobble, Slider.VARIATION);
        cliffs = clamp(cliffs, Slider.CLIFFS);
        cliffHeight = clamp(cliffHeight, Slider.CLIFF_HEIGHT);
        cliffErosion = clamp(cliffErosion, Slider.CLIFF_EROSION);
        rockLayers = clamp(rockLayers, Slider.ROCK_LAYERS);
        overhangLeast = clamp(overhangLeast, Slider.OVERHANG_LEAST);
        overhangMost = clamp(overhangMost, Slider.OVERHANG_MOST);
        headlandLength = clamp(headlandLength, Slider.HEADLAND_LENGTH);
        arches = clamp(arches, Slider.ARCHES);
        doubleArches = clamp(doubleArches, Slider.DOUBLE_ARCHES);
        stacks = clamp(stacks, Slider.SEA_STACKS);
        islands = clamp(islands, Slider.ISLANDS);
        rocks = clamp(rocks, Slider.SHORE_ROCKS);
        seaCaves = clamp(seaCaves, Slider.SEA_CAVES);
        caveSize = clamp(caveSize, Slider.CAVE_SIZE);
        beachWidth = clamp(beachWidth, Slider.BEACH_WIDTH);
        seaSlope = clamp(seaSlope, Slider.SEA_SLOPE);
        sandBars = clamp(sandBars, Slider.SAND_BARS);
        cliffFalls = clamp(cliffFalls, Slider.CLIFF_FALLS);
        seaLedges = clamp(seaLedges, Slider.SEA_LEDGES);
        seaHollows = clamp(seaHollows, Slider.SEA_HOLLOWS);
        corals = clamp(corals, Slider.CORALS);
        seaPlants = clamp(seaPlants, Slider.SEA_PLANTS);
    }

    /** Those the first sliders set, the rest as they come. */
    public CoastAmounts(float wobble, float cliffs, float arches, float stacks, float islands, float rocks) {
        this(wobble, cliffs, 1.0F, 1.0F, 1.0F, 0.0F, 8.0F, 1.0F, arches, 1.0F, stacks, islands, rocks, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static float clamp(float v, Slider s) {
        return Float.isNaN(v) ? 0.0F : Math.max(0.0F, Math.min(s.most, v));
    }

    /** One with each slider as the function says. */
    private static CoastAmounts make(ToDoubleFunction<Slider> of) {
        float[] v = new float[Slider.values().length];
        for (Slider s : Slider.values()) {
            v[s.ordinal()] = (float) of.applyAsDouble(s);
        }
        return new CoastAmounts(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], v[13], v[14], v[15], v[16], v[17], v[18], v[19], v[20], v[21], v[22]);
    }

    /** What the land is made with: no slider under its least (a file may say anything). */
    public CoastAmounts inRange() {
        return make(s -> Math.max(s.least, s.of(this)));
    }

    /** The menu's headings, the sliders under each in their own order. */
    public enum Group {
        OVERALL, CLIFFS, ROCKS, CAVES, BEACHES, WATER, UNDERWATER
    }

    /** One slider: its key, its place in the menu, its range, and how it is read and set. In the record's own order. */
    public enum Slider {
        VARIATION(Group.OVERALL, 0.0F, 1.0F, CoastAmounts::wobble),
        CLIFFS(Group.CLIFFS, 0.0F, 3.0F, CoastAmounts::cliffs),
        CLIFF_HEIGHT(Group.CLIFFS, 0.5F, 2.0F, CoastAmounts::cliffHeight),
        CLIFF_EROSION(Group.CLIFFS, 0.0F, 2.0F, CoastAmounts::cliffErosion),
        ROCK_LAYERS(Group.CLIFFS, 0.0F, 2.0F, CoastAmounts::rockLayers),
        OVERHANG_LEAST(Group.CLIFFS, 0.0F, 15.0F, CoastAmounts::overhangLeast),
        OVERHANG_MOST(Group.CLIFFS, 0.0F, 20.0F, CoastAmounts::overhangMost),
        HEADLAND_LENGTH(Group.ROCKS, 0.5F, 2.0F, CoastAmounts::headlandLength),
        ARCHES(Group.ROCKS, 0.0F, 3.0F, CoastAmounts::arches),
        DOUBLE_ARCHES(Group.ROCKS, 0.0F, 5.0F, CoastAmounts::doubleArches),
        SEA_STACKS(Group.ROCKS, 0.0F, 2.0F, CoastAmounts::stacks),
        ISLANDS(Group.ROCKS, 0.0F, 2.0F, CoastAmounts::islands),
        SHORE_ROCKS(Group.ROCKS, 0.0F, 2.0F, CoastAmounts::rocks),
        SEA_CAVES(Group.CAVES, 0.0F, 3.0F, CoastAmounts::seaCaves),
        CAVE_SIZE(Group.CAVES, 0.5F, 2.0F, CoastAmounts::caveSize),
        BEACH_WIDTH(Group.BEACHES, 0.5F, 2.0F, CoastAmounts::beachWidth),
        SEA_SLOPE(Group.BEACHES, 0.5F, 2.0F, CoastAmounts::seaSlope),
        SAND_BARS(Group.BEACHES, 0.0F, 2.0F, CoastAmounts::sandBars),
        CLIFF_FALLS(Group.WATER, 0.0F, 3.0F, CoastAmounts::cliffFalls),
        SEA_LEDGES(Group.UNDERWATER, 0.0F, 2.0F, CoastAmounts::seaLedges),
        SEA_HOLLOWS(Group.UNDERWATER, 0.0F, 3.0F, CoastAmounts::seaHollows),
        CORALS(Group.UNDERWATER, 0.0F, 3.0F, CoastAmounts::corals),
        SEA_PLANTS(Group.UNDERWATER, 0.0F, 3.0F, CoastAmounts::seaPlants);

        private final Group group;
        private final float least, most;
        private final Function<CoastAmounts, Float> of;

        Slider(Group group, float least, float most, Function<CoastAmounts, Float> of) {
            this.group = group;
            this.least = least;
            this.most = most;
            this.of = of;
        }

        public String key() {
            return this.name().toLowerCase(java.util.Locale.ROOT);
        }

        /** As it comes: 1, but for those in blocks and the variation. */
        public float plain() {
            return this == VARIATION || this == OVERHANG_LEAST ? 0.0F : this == OVERHANG_MOST ? 8.0F : 1.0F;
        }

        public Group group() {
            return this.group;
        }

        public float least() {
            return this.least;
        }

        public float most() {
            return this.most;
        }

        public float of(CoastAmounts a) {
            return this.of.apply(a);
        }

        public CoastAmounts with(CoastAmounts a, float v) {
            return make(s -> s == this ? v : s.of(a));
        }
    }

    // ------------------------------------------------------------------------------------------- kept beside FreeTerraForged's presets

    /** The file the sliders chosen with one of FreeTerraForged's presets are kept in. */
    private static Path file(Path folder, String preset) {
        return folder.resolve(preset.replaceAll("[^A-Za-z0-9._ -]", "_") + ".json");
    }

    /** Keeps them for a preset, for the next world made with it. */
    public void keep(Path folder, String preset) throws IOException {
        Files.createDirectories(folder);
        Files.writeString(file(folder, preset), new GsonBuilder().setPrettyPrinting().create().toJson(CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow()));
    }

    /** Those kept for a preset; none where there are none, or they can't be read. */
    public static Optional<CoastAmounts> kept(Path folder, String preset) {
        try {
            Path f = file(folder, preset);
            return Files.isRegularFile(f) ? CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(f))).result() : Optional.empty();
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }
}
