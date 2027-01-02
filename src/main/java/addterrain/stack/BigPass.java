package addterrain.stack;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.arches.Headland;
import addterrain.arches.Headlands;
import addterrain.guard.Guard;
import addterrain.stack.filter.TerrainStack;
import addterrain.stack.types.Placement;
import addterrain.stack.types.TerrainTypes;
import addterrain.stack.types.TypeStack;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.CellPopulator;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.ContinentalHydrology;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.Nullable;

/**
 * The big pass: FreeTerraForged's terrain populator (the land and sea blend, islands, before volcanoes) wrapped in Heightmap.make, so
 * that everything that reads the land before rivers, his river planning included (Heightmap.sampleHydrologyTerrain), reads it with our
 * large-scale shape in it. Point by point and cheap: a place takes the land of its terrain type's real place (RealLand), then the
 * lowering its presets' filters give land of that height at large (Sink curves), blended by FreeTerraForged's climate and the types'
 * placement exactly as the fine pass blends the filters. It never asks for rivers, never builds a tile, and reads the land it starts
 * from through FreeTerraForged's own Heightmap with itself switched off on that thread (raw), so it never reads itself.
 */
public final class BigPass implements CellPopulator {
    private static final ThreadLocal<int[]> RAW = ThreadLocal.withInitial(() -> new int[1]);
    /** On this thread the land is being worked out without the headlands (at a headland's root, for its height there). */
    private static final ThreadLocal<int[]> NO_HEADLANDS = ThreadLocal.withInitial(() -> new int[1]);
    /** On this thread the land is only being surveyed (its heights at large): its coasts are left out. */
    /** Over 0 while the land is asked for as it was before rain wore at the coast. */
    private static final ThreadLocal<int[]> NO_WEAR = ThreadLocal.withInitial(() -> new int[1]);
    private static final ThreadLocal<int[]> NO_COASTS = ThreadLocal.withInitial(() -> new int[1]);
    private static final ThreadLocal<Headland[]> RAISED = ThreadLocal.withInitial(() -> new Headland[1]);
    /** Blocks between the points the blend of curves is worked out at, and points a patch of them has across. */
    static final int NODE = 32;
    static final int NODES = 8;
    /** How far (blocks) a cell's type counts round its middle, as TerrainStack.SLOT_BLEND. */
    static final float BLEND = 160.0F;

    /** The country (blocks above the sea) below which the big pass leaves the land alone, and from which it shapes it wholly. */
    static final float LOW = 100.0F, HIGH = 150.0F;

    private static float smooth(float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        return t * t * (3.0F - 2.0F * t);
    }

    /** Tests only: the big pass without real places' land, or without the curves. */
    static volatile boolean REAL_OFF, SINK_OFF;
    private final CellPopulator inner;
    private final float frequency;
    private final Levels levels;
    private final int seed;
    private final TerrainTypes types;
    private final TypeStack typed;
    private final MountainRanges ranges;
    private final Placement placement;
    @Nullable
    private final RealLand real;
    /** The curve of each slot of each group (index group + slot * GROUPS.length), null where its filters change nothing at large. */
    private final float[][] curves;
    private final ConcurrentHashMap<Long, Node[]> patches = new ConcurrentHashMap<>();
    private volatile Heightmap heightmap;
    /** FreeTerraForged's volcanoes, laid over the land after this pass, where our coast is made after them; null where there are none. */
    private volatile etcodehome.freeterraforged.world.worldgen.cell.terrain.meta.MetaRegionLayer volcanoes;
    private volatile boolean failed;
    /** Cliff coasts (cut where the world has the sea arches). */
    private volatile CoastCliffs cliffsMade;
    private volatile boolean cliffsAsked;
    /** The headlands of the cliff coasts (the sea arches). */
    private volatile Headlands headlandsMade;
    /** How far places lie from the shore, for the shallows under the cliff coasts and the caves kept out of them. */
    private volatile Shore shoreMade;
    /** A quick look whether a shore can lie near a place. */
    private volatile Coastline line;
    /** How low coasts slope into the sea, and the sand the sea has built up off them (spits, tombolos, barrier islands). */
    private volatile Beaches beachesMade;
    private volatile SandBars barsMade;
    private volatile Shoals shoalsMade;
    private volatile addterrain.arches.SeaCaves cavesMade;

    /** What a headland's root holds for the land it raises: the land's height there, its coast measure, terrain and erosion. */
    private record Root(float land, float controlPoint, etcodehome.freeterraforged.world.worldgen.cell.terrain.Terrain terrain, float erosion) {
    }

    private record Node(int[] curve, float[] weight) {
    }

    /** The beds in this world's bare rock; null where its settings have them off. */
    @Nullable
    private volatile addterrain.rock.RockBeds rockBeds;

    @Nullable
    public addterrain.rock.RockBeds rockBeds() {
        return this.rockBeds;
    }

    BigPass(FilterSettings settings, CellPopulator inner, float frequency, Levels levels, int seed) {
        this.inner = inner;
        this.frequency = frequency == 0.0F ? 1.0F : frequency;
        this.levels = levels;
        this.seed = seed;
        this.types = settings.typesOrDefault();
        this.rockBeds = settings.extras.rockBeds ? new addterrain.rock.RockBeds(seed) : null;
        this.typed = TypeStack.of(settings, this.types);
        this.ranges = new MountainRanges(new MountainRanges.Probe() {
            @Override
            public float above(float x, float z) {
                return BigPass.this.rawAbove(x, z);
            }

            @Override
            public void above(float[] xs, float[] zs, int n, float[] out, int at) {
                BigPass.this.rawAbove(xs, zs, n, out, at);
            }
        }, settings.split);
        this.placement = new Placement(this.types, seed, new Placement.Land() {
            @Override
            public boolean high(int cellX, int cellZ) {
                return !BigPass.this.ranges.low(cellX, cellZ);
            }

            @Override
            public long range(int cellX, int cellZ) {
                return BigPass.this.ranges.range(cellX, cellZ);
            }

            @Override
            public float[] middle(long range) {
                return BigPass.this.ranges.like(range);
            }

            @Override
            public int climate(int x, int z) {
                return BigPass.this.climateIndex(x, z);
            }
        });
        boolean anyLand = false;
        for (int c = 0; c < 6 && !anyLand; c++) {
            for (int t = 0; t < this.types.list.size() && !anyLand; t++) {
                anyLand = this.typed.land(c, t, 0) != null || this.typed.land(c, t, 1) != null;
            }
        }
        this.real = !anyLand ? null : new RealLand(this.ranges, (cx, cz) -> {
            int type = this.placement.at(cx, cz);
            return type < 0 ? null : this.typed.land(this.placement.climate(cx, cz), type, this.placement.ground(cx, cz));
        }, cell -> ContinentalHydrology.getComplexWaterHeight(cell.waterTable, cell.upliftVerticalScale, cell.continentSizeModifier, levels),
            seed, levels.unit, levels.water);
        this.curves = curves(this.typed, this.types);
    }

    /** Every slot's curve: the shipped one of its type and climate, Base's for a type that has its filters but none of its own. */
    private static float[][] curves(TypeStack typed, TerrainTypes types) {
        String[] groups = TerrainStack.GROUPS;
        Map<String, float[]> shipped = Sink.shipped();
        float[][] out = new float[groups.length * FilterSettings.PRESETS][];
        for (int g = 1; g < groups.length; g++) {
            int count = typed.settings.presetCount(groups[g]);
            for (int s = 0; s < count; s++) {
                String prefix = FilterSettings.presetGroup(groups[g], s);
                boolean filters = typed.settings.stack.entrySet().stream().anyMatch(e -> (e.getKey().startsWith(prefix + "/") || e.getKey().startsWith(prefix + "@")) && e.getValue().strength > 0.0F && !e.getValue().off);
                if (!filters) {
                    continue;
                }
                int type = typed.typeOf(g, s);
                if (typed.real(type)) {
                    continue;
                }
                String name = type >= 0 ? types.list.get(type).name : "own";
                float[] c = shipped.get(groups[g] + "/" + name);
                out[g + s * groups.length] = c != null ? c : shipped.get(groups[g] + "/Base");
            }
        }
        return out;
    }

    /** A world's big pass, if it has one. */
    @Nullable
    public static BigPass of(@Nullable GeneratorContext context) {
        return context != null && context.heightmap != null && context.heightmap.terrain() instanceof BigPass big ? big : null;
    }

    /** The heightmap made with it: from now on it shapes the land (before, nothing can ask it anyway). */
    public void bind(Heightmap heightmap) {
        this.volcanoes = CoastAfterVolcano.wrap(heightmap.metaRegions(), this::coastAfter) ? heightmap.metaRegions() : null;
        this.heightmap = heightmap;
    }

    /** The coast at a place FreeTerraForged's volcano has just been laid on (it is made after it there, not before). */
    private void coastAfter(Cell cell, float x, float z) {
        if (RAW.get()[0] == 0 && this.heightmap != null && !this.failed) {
            try {
                float was = (cell.height - this.levels.water) / this.levels.unit;
                this.coastOf(cell, was, was, x, z);
            } catch (Throwable t) {
                this.fail(x, z, t);
            }
        }
    }

    private void fail(float x, float z, Throwable t) {
        this.failed = true;
        Guard.switchOff(Feature.TERRAIN, "the big pass failed at " + x + " " + z + ": " + t);
    }

    /** The world's coast sliders. */
    private addterrain.settings.CoastAmounts amounts = addterrain.settings.CoastAmounts.PLAIN;

    /** The world's coast sliders. */
    public addterrain.settings.CoastAmounts amounts() {
        return this.amounts;
    }

    /** How strongly beds show in bare rock in this world (1: as they come, 0: not at all). */
    public float rockLayers() {
        return this.amounts.rockLayers();
    }

    /** The world's control points: the big pass may cut cliff coasts (where the world has the sea arches). */
    public void coast(float shallow, float coast) {
        addterrain.settings.CoastAmounts amounts = addterrain.feature.ServerExtras.coast().inRange();
        this.amounts = amounts;
        if (this.rockBeds != null) {
            this.rockBeds = new addterrain.rock.RockBeds(this.seed, amounts.rockLayers());
        }
        Coastline line = new Coastline((x, z) -> {
            Cell cell = new Cell();
            this.heightmap.continent().apply(cell, (float) x, (float) z);
            return cell.controlPoint;
        }, (x, z) -> this.rawAbove((float) x, (float) z), shallow, coast);
        this.line = line;
        this.beachMeasure = coast;
        this.inland = new InlandWater((x, z) -> this.rawAbove((float) x, (float) z), line);
        this.lakeShore = new Shore((x, z) -> {
            float h = line.read(this.rawAbove((float) x, (float) z), x, z);
            return h > 0.0F || this.inland.at(x, z) ? h : 0.5F;
        }, (x, z) -> 0.0).near(line);
        this.lakeIsles = Isles.ofLakes(this.seed, this.levels.waterY, (x, z) -> this.rawAbove((float) x, (float) z), this.lakeShore);
        this.cliffsMade = new CoastCliffs(this.seed, amounts.cliffs(), amounts.cliffHeight(), amounts.cliffErosion(), amounts.beachWidth(), amounts.seaSlope()).overhangs(amounts.overhangLeast(), amounts.overhangMost()).near(line);
        Headlands headlands = new Headlands(this.seed, this.cliffsMade, new Headlands.Ground() {
            @Override
            public Headlands.Sample at(double x, double z) {
                Cell cell = new Cell();
                BigPass.this.raw(cell, (float) x, (float) z);
                return new Headlands.Sample(BigPass.this.sea((cell.height - BigPass.this.levels.water) / BigPass.this.levels.unit, x, z), cell.controlPoint);
            }

            @Override
            public float temperature(double x, double z) {
                return 2.0F * BigPass.this.climate((float) x, (float) z)[0] - 1.0F;
            }
        }, this.levels.waterY).near(line).amounts(amounts.arches(), amounts.stacks(), amounts.doubleArches(), amounts.headlandLength());
        headlands.rootLand(h -> this.root(h).land());
        this.headlandsMade = headlands;
        Shore shore = new Shore(this.rawLand, this.cliffsMade::patch).smooth().near(line);
        CoastCliffs cut = this.cliffsMade;
        this.beachesMade = new Beaches(this.seed, this.rawLand, shore, (x, z) -> {
            CoastCliffs.Place p = cut.place(this.rawLand, x, z);
            return p == null ? 0.0 : p.edge();
        }, amounts.beachWidth(), amounts.seaSlope()).near(line);
        this.barsMade = new SandBars(this.seed, this::rawAbove, shore, (x, z) -> {
            CoastCliffs.Place p = cut.place(this.rawLand, x, z);
            return p != null && p.edge() > -10.0 || headlands.reaches(x, z);
        }, SandBars.CHANCE * amounts.sandBars()).near(line);
        SandBars bars = this.barsMade;
        this.shoalsMade = new Shoals(this.seed, shore, amounts.sandBars());
        Isles isles = new Isles(this.seed, headlands.seaY(), this::rawAbove, shore, (x, z) -> headlands.reaches(x, z) || bars.around(x, z).length > 0, amounts.stacks(), amounts.islands());
        this.islesMade = isles;
        headlands.others(isles::arches);
        this.ledgesMade = new Ledges(this.seed);
        this.cavesMade = new addterrain.arches.SeaCaves(this.seed, headlands.seaY(), cut, (x, z) -> cut.place(this.rawLand, x, z),
            this::shaped, headlands::reaches, amounts.seaCaves(), amounts.caveSize());
        this.shoreMade = shore;
        // the coast as the sea has cut it, and how high the land stands behind it
        this.coastNow = new Shore((x, z) -> {
            float h = this.rawLand.at(x, z);
            return h <= 0.0F ? h : Math.min(h, cut.apply(h, this.rawLand, x, z));
        }, (x, z) -> 1.0, 13.0, 46.0, 3.0F).smooth().near(line);
        // (the climate changes over hundreds of blocks: read once for each square of 32)
        Store<Float> sea = new Store<>(8192);
        this.floorMade = new SeaFloor(this.seed, amounts.seaLedges(), (x, z) -> {
            int cx = (int) Math.floor(x) >> 5, cz = (int) Math.floor(z) >> 5;
            long key = Keys.of(cx, cz);
            Float w = sea.get(key);
            if (w == null) {
                w = this.warmth(cx * 32 + 16, cz * 32 + 16);
                sea.put(key, w);
            }
            return w;
        }, (x, z) -> shore.cliff(x, z) + 2.6 * this.rocksNear.at(x, z));
        this.lifeMade = new SeaLife(this.seed, this.floorMade, amounts.corals(), amounts.seaPlants());
        this.hollowsMade = new SeaHollows(this.seed, amounts.seaHollows(), this::finished, (x, z) -> {
            float d = this.shoreMade.distance(x, z);
            return d > -SeaFloor.FAR + 30.0F && d < 0.0F ? this.floorMade.rugged(x, z) : 0.0;
        });
        this.mouthsMade = new RiverMouths(this::finished, (x, z) -> Math.abs(shore.distance(x, z)) < 90.0F && !this.inlandWater(x, z), this.seed + 611);
        // (the climate changes over hundreds of blocks: read once for each chunk)
        Store<Float> warm = new Store<>(4096);
        this.chalkMade = new addterrain.rock.Chalk(this.seed, (x, z) -> {
            int cx = (int) Math.floor(x) >> 4, cz = (int) Math.floor(z) >> 4;
            long key = Keys.of(cx, cz);
            Float w = warm.get(key);
            if (w == null) {
                w = 2.0F * this.climate(cx * 16 + 8, cz * 16 + 8)[0] - 1.0F;
                warm.put(key, w);
            }
            return w;
        });
        this.poolsMade = new TidePools(this.seed, (x, z) -> {
            int[] off = NO_POOLS.get();
            off[0]++;
            try {
                return this.shaped(x, z);
            } finally {
                off[0]--;
            }
        }, shore::distance, this::sandyAt, (x, z) -> headlands.reaches(x, z) || isles.around(x, z).length > 0 || bars.around(x, z).length > 0);
    }

    private volatile addterrain.rock.Chalk chalkMade;
    private volatile RiverMouths mouthsMade;
    private volatile SeaFloor floorMade;
    private volatile Shore coastNow;

    /** How far in from the coast as it stands now a place lies (blocks; below 0 out at sea). */
    public float fromCoast(double x, double z) {
        return this.coastNow.distance(x, z);
    }

    /** How high the land at the coast nearest to a place stands (0 low, 1 mountains). */
    public float mountain(double x, double z) {
        return this.coastNow.cliff(x, z);
    }

    /**
     * The sea's floor (to, blocks over the sea) as the sea has made it, before anything stands on it: islands, rocks, bars and headlands
     * then rise out of it on slopes of their own.
     */
    private float seabed(float to, float x, float z) {
        if (to > 1.5F || NO_HEADLANDS.get()[0] != 0 || FOR_RIVERS.get()[0] != 0) {
            return to;
        }
        float d = this.coastNow.distance(x, z);
        if (d >= 0.0F || d <= -SeaFloor.FAR) {
            return to;
        }
        float high = this.coastNow.cliff(x, z);
        double deeper = high <= 0.0F ? 0.0 : this.floorMade.deeper(d, high, Math.max(this.cliffsMade.beachy(x, z), this.beachesMade.sandy(x, z)) * (1.0 - 0.5 * high), x, z)
            * Math.min(1.6, this.amounts.seaSlope()) * addterrain.arches.ArchNoise.smoothstep(1.5, 0.0, to);
        return (float) this.floorMade.apply(to - deeper, d, x, z);
    }
    private volatile SeaLife lifeMade;
    private volatile SeaHollows hollowsMade;
    private volatile GeneratorContext world;

    /** The world this pass is in, whose biomes' climate the sea's life goes by. */
    void world(GeneratorContext world) {
        this.world = world;
    }

    /** The sea's floor off our coasts, what grows on it, and the caves under the water, where the world has the sea arches. */
    public SeaFloor seaFloor() {
        return this.floorMade;
    }

    public SeaLife seaLife() {
        return this.lifeMade;
    }

    public SeaHollows seaHollows() {
        return this.hollowsMade;
    }

    /** How near our rocks, headlands and islands stand to a place. */
    private final Nearness rocksNear = new Nearness((x, z) -> {
        for (Isle i : this.islesMade.around(x, z)) {
            if (i.height(x, z) > 0.3) {
                return true;
            }
        }
        return this.headlandsMade.reaches(x, z) && this.headlandsMade.shape(-30.0F, x, z, new Headland[1]) > 0.3F;
    });

    /** How warm the sea is at a place (-1 to 1): by the climate the biomes go by. */
    private float warmth(int x, int z) {
        GeneratorContext world = this.world;
        float t = world == null ? Float.NaN : addterrain.glaciers.GlacierClimate.bridgeTemperature(world, x, z);
        return Float.isNaN(t) ? 2.0F * this.climate(x, z)[0] - 1.0F : t;
    }

    /** The land as it stands at a place with all of the coast's forms, whatever the one who asks leaves out just now (blocks over the sea). */
    private double finished(double x, double z) {
        int[][] off = {NO_COASTS.get(), FOR_RIVERS.get(), NO_HEADLANDS.get(), NO_WEAR.get()};
        int[] was = new int[off.length];
        for (int i = 0; i < off.length; i++) {
            was[i] = off[i][0];
            off[i][0] = 0;
        }
        try {
            Cell cell = new Cell();
            this.heightmap.applyTerrain(cell, (float) x, (float) z);
            return (cell.height - this.levels.water) / this.levels.unit;
        } finally {
            for (int i = 0; i < off.length; i++) {
                off[i][0] = was[i];
            }
        }
    }

    float seabedForTests(float to, float x, float z) {
        return this.seabed(to, x, z);
    }

    Shore coastNowForTests() {
        return this.coastNow;
    }

    RiverMouths.Land finishedForTests() {
        return this::finished;
    }

    /** Once the rivers are in a place's land: the ways they have out to the sea through our beaches and bars (RiverMouths). */
    public void riverMouths(Cell cell, float x, float z, etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph graph) {
        if (this.mouthTouches(cell, x, z)) {
            this.worn(cell, this.mouthsMade.most(graph, this.levels.water, this.levels.unit, x, z));
        }
    }

    /** The same for a meltwater river, whose line is given. */
    public void riverMouth(Cell cell, float x, float z, Object river, float[] xs, float[] zs, double half) {
        if (this.mouthTouches(cell, x, z)) {
            this.worn(cell, this.mouthsMade.most(river, xs, zs, half, x, z));
        }
    }

    private boolean mouthTouches(Cell cell, float x, float z) {
        float h = (cell.height - this.levels.water) / this.levels.unit;
        return h > -4.3F && h < 30.0F && this.cliffs() != null && NO_COASTS.get()[0] == 0 && FOR_RIVERS.get()[0] == 0 && Math.abs(this.shoreMade.distance(x, z)) < 330.0F;
    }

    private void worn(Cell cell, double most) {
        float h = (cell.height - this.levels.water) / this.levels.unit;
        if (most >= h) {
            return;
        }
        cell.height = this.levels.water + (float) most * this.levels.unit;
        if (most < 0.0 && h > 0.0F) {
            cell.terrain = etcodehome.freeterraforged.world.worldgen.cell.terrain.TerrainType.RIVER;
            cell.erosionMask = true;
            cell.riverMask = 0.0F;
            cell.riverWaterLevel = this.levels.water;
        }
    }

    /** Which coasts are chalk, where the world has the sea arches. */
    @Nullable
    public addterrain.rock.Chalk chalk() {
        return this.cliffs() == null ? null : this.chalkMade;
    }

    /** Set while the tide pools are planned: the land is read without them. */
    private static final ThreadLocal<int[]> NO_POOLS = ThreadLocal.withInitial(() -> new int[1]);
    private volatile TidePools poolsMade;

    /** The rock platforms with tide pools, where the world has the sea arches. */
    @Nullable
    public TidePools tidePools() {
        return this.cliffs() == null ? null : this.poolsMade;
    }

    /** How sandy the shore at a place is, the beaches under cliffs counted in (0 rock, 1 sand). */
    private double sandyAt(double x, double z) {
        CoastCliffs.Place p = this.cliffsMade.place(this.rawLand, x, z);
        return p == null ? this.beachesMade.sandy(x, z) : Math.max(this.beachesMade.sandy(x, z), this.cliffsMade.beach(p, x, z));
    }

    /**
     * A headland's root as this pass leaves it without the headlands: the land's height there (no headland stands higher), and the
     * coast measure, terrain and erosion the land it raises takes, so FreeTerraForged makes it as it makes the cliff (its biome,
     * surface and beds), not as the sea floor it was.
     */
    private Root root(Headland h) {
        Object known = h.rootCell();
        if (known instanceof Root root) {
            return root;
        }
        Cell cell = new Cell();
        if (h.isle() != null) {
            // (an isle's arch is made as its isle is)
            Root of = this.root(h.isle());
            Root made = new Root((float) h.rootRaw, of.controlPoint(), of.terrain(), of.erosion());
            h.rootCell(made);
            return made;
        }
        int[] off = NO_HEADLANDS.get(), whole = NO_WEAR.get();
        off[0]++;
        whole[0]++;
        try {
            this.heightmap.applyTerrain(cell, h.rootX, h.rootZ);
        } finally {
            off[0]--;
            whole[0]--;
        }
        Root root = new Root((float) Math.min(h.rootRaw, (cell.height - this.levels.water) / this.levels.unit), cell.controlPoint, cell.terrain, cell.erosion);
        h.rootCell(root);
        return root;
    }

    /** What the land of an isle is made as: the coast's it lies off. */
    private Root root(Isle i) {
        if (i.rootCell() instanceof Root root) {
            return root;
        }
        Cell land = new Cell();
        this.raw(land, i.rootX, i.rootZ);
        Root root = new Root((land.height - this.levels.water) / this.levels.unit, land.controlPoint, land.terrain, land.erosion);
        i.rootCell(root);
        return root;
    }

    private volatile Isles islesMade;
    private volatile Ledges ledgesMade;

    /** The islands off the coasts, where the world has the sea arches. */
    @Nullable
    public Isles isles() {
        return this.cliffs() == null ? null : this.islesMade;
    }

    /** What a little wooded islet is made of at a place (Isle.rocky), 0 where none stands. */
    public int isletAt(double x, double z) {
        if (this.cliffs() == null) {
            return 0;
        }
        for (Isle i : this.islesMade.around(x, z)) {
            int r = i.rocky(x, z);
            if (r != 0) {
                return r;
            }
        }
        return 0;
    }

    /** Whether land this pass made stands at a place in the sea: a headland, an isle. */
    public boolean standsInSea(double x, double z) {
        if (this.cliffs() == null) {
            return false;
        }
        for (Isle i : this.islesMade.around(x, z)) {
            if (x >= i.minX && x <= i.maxX && z >= i.minZ && z <= i.maxZ) {
                return true;
            }
        }
        return this.headlandsMade.reaches(x, z);
    }

    /** Whether the land at a place is ours, raised where the raw land is sea: an island, a stack, a headland. */
    public boolean raisedFromSea(int x, int z) {
        if (this.cliffs() == null) {
            return false;
        }
        // (an island may stand on what was low land the sea has cut away: world 68, 97083 -2681)
        for (Isle i : this.islesMade.around(x, z)) {
            if (i.height(x, z) > 0.3) {
                return true;
            }
        }
        // (a stack may stand there too: world 68, 97083 -2681)
        return this.headlandsMade.reaches(x, z) && Math.min(this.rawAbove((double) x, (double) z), this.cliffsMade.apply(this.rawAbove((float) x, (float) z), this.rawLand, x, z)) <= 0.3F
            && this.headlandsMade.shape(-30.0F, x, z, new Headland[1]) > 0.3F;
    }

    /** What the low shore at a place is strewn with: 2 sand, 1 rock, 0 where it is no shore. */
    public int strip(int x, int z, int over) {
        if (this.cliffs() == null || over > 7 || Math.abs(this.shoreMade.distance(x, z)) > 16.0F) {
            return 0;
        }
        return this.rocky(x, z) > 0.45 && this.beachesMade.sandy(x, z) < 0.5 ? 1 : 2;
    }

    /** Whether a place lies in the middle of a broad island. */
    public boolean broadIsle(int x, int z) {
        if (this.cliffs() == null) {
            return false;
        }
        for (Isle i : this.islesMade.around(x, z)) {
            if (i.broad(x, z)) {
                return true;
            }
        }
        return false;
    }

    /** The rock of a rocky shore at a place whose floor lies at to (blocks over the sea), or to where none stands higher. */
    float ledges(float to, float x, float z) {
        if (to > 2.5F) {
            return to;
        }
        double much = this.ledgesMade.much(x, z);
        if (much < 0.02) {
            return to;
        }
        double d = this.shoreMade.distance(x, z);
        if (d < -Ledges.FAR || d > 90.0) {
            return to;
        }
        CoastCliffs.Place p = this.cliffsMade.place(this.rawLand, x, z);
        double out = -d, sandy = this.beachesMade.sandy(x, z);
        if (p != null) {
            // (less and less toward the end of the stretch of cliffs, as its beach)
            double near = addterrain.arches.ArchNoise.smoothstep(-CoastCliffs.FACE + 4.0, -CoastCliffs.FACE + 30.0, p.edge()) * addterrain.arches.ArchNoise.smoothstep(0.5, 26.0, p.reach());
            out += near * Math.max(0.0, p.edge() + Math.abs(d));
            sandy += (this.cliffsMade.beach(p, x, z) - sandy) * near;
        }
        much *= addterrain.arches.ArchNoise.smoothstep(0.75, 0.35, sandy);
        if (out < 1.0 || much < 0.02) {
            return to;
        }
        double rock = this.ledgesMade.height(x, z, out) - 5.0 * (1.0 - much);
        // (from the land's foot on, no step there; nor where a stretch of them begins)
        return Ledges.on(to, rock, addterrain.arches.ArchNoise.smoothstep(1.0, 9.0, out) * addterrain.arches.ArchNoise.smoothstep(0.02, 0.4, much));
    }

    /** Whether the ground at a place is the bare rock of a rocky shore (height: over the sea). */
    public boolean ledgeAt(int x, int z, int height) {
        if (height <= 9 && height > -12 && this.cliffs() != null && this.poolsMade.rock(x, z) > height - 1.5) {
            return true;
        }
        return height <= 6 && height > -9 && this.cliffs() != null && this.ledges(height - 1.6F, x, z) > height - 1.5F && this.ledges(height - 4.0F, x, z) > height - 1.5F;
    }

    /**
     * How high the land stands that the low rock of a shore is worn out of (blocks over the sea; 0 where there is none): its beds run on
     * level into it. By its own height the rock had another stone than the cliff over it, white before a grey one (the user, world 70,
     * 101340 -1123).
     */
    public int bedsFrom(int x, int z, int height) {
        if (this.cliffs() == null || height > 9 || height < -11 || Math.abs(this.shoreMade.distance(x, z)) > 120.0F) {
            return 0;
        }
        double behind = this.poolsMade.landBehind(x, z, height);
        if (behind <= 0.0 && this.ledgeAt(x, z, height)) {
            CoastCliffs.Place p = this.cliffsMade.place(this.rawLand, x, z);
            behind = p == null || p.edge() < -p.under() ? 0.0 : p.high();
        }
        return (int) Math.round(behind);
    }

    /** The cliff coasts, where the world has the sea arches (they come with them). */
    @Nullable
    public CoastCliffs cliffCoasts() {
        return this.cliffs();
    }

    /** How far places lie from the shore, where the world has the sea arches. */
    @Nullable
    public Shore shore() {
        return this.cliffs() == null ? null : this.shoreMade;
    }

    /** How low coasts slope into the sea, where the world has the sea arches. */
    @Nullable
    public Beaches beaches() {
        return this.cliffs() == null ? null : this.beachesMade;
    }

    /** The sea caves of the cliff coasts, where the world has the sea arches. */
    @Nullable
    public addterrain.arches.SeaCaves seaCaves() {
        return this.cliffs() == null ? null : this.cavesMade;
    }

    /** Whether the ground at a place is sand the sea laid: a sandy low shore, a bar off it, a headland's own beach (height: over the sea). */
    public boolean sandAt(int x, int z, int height, addterrain.arches.Headland[] near) {
        if (this.cliffs() == null) {
            return false;
        }
        for (addterrain.arches.Headland h : near) {
            if (height <= 5 && h.strand(x, z)) {
                return true;
            }
        }
        for (Isle i : this.islesMade.around(x, z)) {
            if (i.sand(x, z, height)) {
                return true;
            }
        }
        for (SandBar b : this.barsMade.around(x, z)) {
            double s = b.sand(x, z);
            if (s > -5.0 && s >= b.rock(x, z) && height <= s + 1.5) {
                // (the middle of a broad bar has grown over)
                return s < 2.1 + 0.5 * addterrain.arches.ArchNoise.noise(this.seed + 71, x / 7.0, z / 7.0, 0.3);
            }
        }
        double shoal = height > 5 ? -99.0 : this.shoalsMade.sand(x, z);
        if (shoal > -7.0 && height <= shoal + 1.5 && shoal > height - 2.0 && this.rawAbove((double) x, (double) z) <= 0.0F) {
            return shoal < 2.3 + 0.5 * addterrain.arches.ArchNoise.noise(this.seed + 71, x / 7.0, z / 7.0, 0.3);
        }
        if (height < 0 && height > -9 && Math.abs(this.shoreMade.distance(x, z)) < 90.0F && this.shoreMade.cliff(x, z) > 0.5F
            && this.cliffsMade.shallows(this.rawLand, -this.shoreMade.distance(x, z), -14.0, x, z) > height - 1.5) {
            return true;
        }
        return !Double.isNaN(this.beachesMade.sand(x, z, height));
    }

    /** The rocks along the rocky shores. */
    private volatile addterrain.arches.ShoreRocks rocksMade;

    public addterrain.arches.ShoreRocks shoreRocks() {
        addterrain.arches.ShoreRocks made = this.rocksMade;
        if (made == null) {
            this.rocksMade = made = new addterrain.arches.ShoreRocks(this.seed);
        }
        return made;
    }

    /** How many rocks lie at a place (ShoreRocks.many). */
    public double rocksAt(double x, double z) {
        if (this.cliffs() == null) {
            return 0.0;
        }
        double d = this.shoreMade.distance(x, z);
        if (d < -60.0) {
            return 0.0;
        }
        CoastCliffs.Place p = this.cliffsMade.place(this.rawLand, x, z);
        if (d > 70.0 && p == null) {
            return 0.0;
        }
        double out = p == null ? 99.0 : p.edge() + p.under(), foot = addterrain.arches.ArchNoise.smoothstep(14.0, 6.0, out) * addterrain.arches.ArchNoise.smoothstep(-3.0, 0.0, out);
        double sandy = p == null ? this.beachesMade.sandy(x, z) : Math.max(this.beachesMade.sandy(x, z), this.cliffsMade.beach(p, x, z));
        return addterrain.arches.ShoreRocks.many(d, sandy, this.shoreMade.cliff(x, z), foot, this.amounts.rocks());
    }

    /** How wet and rocky a shore is at a place (0 to 1): most at the foot of cliffs and round headlands, some on rocky low shores, little by sand. */
    public double rocky(double x, double z) {
        if (this.cliffs() == null) {
            return 0.0;
        }
        double d = this.shoreMade.distance(x, z);
        if (d > 70.0 || d < -60.0) {
            return 0.0;
        }
        double off = addterrain.arches.ArchNoise.smoothstep(-60.0, -18.0, d), sandy = this.beachesMade.sandy(x, z);
        double low = off * addterrain.arches.ArchNoise.smoothstep(14.0, 4.0, d) * (0.1 + 0.45 * (1.0 - sandy));
        return Math.max(low, off * this.shoreMade.cliff(x, z));
    }

    /** Where sand stands out of the water off a coast (the highest in a square of SandBars.GRID blocks), or null: for the one who looks for it. */
    @Nullable
    public int[] sandIn(int gx, int gz) {
        int[] best = null;
        double high = 0.8;
        for (int z = gz * SandBars.GRID + 8; z < (gz + 1) * SandBars.GRID; z += 16) {
            for (int x = gx * SandBars.GRID + 8; x < (gx + 1) * SandBars.GRID; x += 16) {
                double h = this.shoalsMade.sand(x, z);
                if (h > high && this.rawAbove((double) x, (double) z) <= -2.0F) {
                    high = h;
                    best = new int[] {x, z};
                }
            }
        }
        return best;
    }

    /** The squares the dunes and the chalk are looked for in (blocks). */
    public static final int LOOK = 192;

    /** The highest dune in a square of LOOK blocks, or null: for the one who looks for it. */
    @Nullable
    public int[] dunesIn(int gx, int gz) {
        return this.highest(gx, gz, 12, 3.0, (x, z) -> {
            float d = this.shoreMade.distance(x, z);
            return d < Dunes.FROM || d > Dunes.TO || this.rawAbove(x, z) > 7.0F ? 0.0 : this.beachesMade.dune(x, z);
        });
    }

    /** A place on a chalk cliff in a square of LOOK blocks, or null. */
    @Nullable
    public int[] chalkIn(int gx, int gz) {
        return this.highest(gx, gz, 24, 0.9, (x, z) -> {
            float d = this.shoreMade.distance(x, z);
            return d < 0.0F || d > 40.0F || this.chalkMade.much(x, z) < 0.9 || this.rawAbove(x, z) < 12.0F ? 0.0 : this.shoreMade.cliff(x, z);
        });
    }

    private interface Worth {
        double at(double x, double z);
    }

    @Nullable
    private int[] highest(int gx, int gz, int step, double least, Worth worth) {
        int[] best = null;
        for (int z = gz * LOOK + step / 2; z < (gz + 1) * LOOK; z += step) {
            for (int x = gx * LOOK + step / 2; x < (gx + 1) * LOOK; x += step) {
                double w = worth.at(x, z);
                if (w > least) {
                    least = w;
                    best = new int[] {x, z};
                }
            }
        }
        return best;
    }

    /** The sand heaped up off sandy coasts, where the world has the sea arches. */
    @Nullable
    public Shoals shoals() {
        return this.cliffs() == null ? null : this.shoalsMade;
    }

    /** The tombolos, where the world has the sea arches. */
    @Nullable
    public SandBars sandBars() {
        return this.cliffs() == null ? null : this.barsMade;
    }

    /** The headlands of the cliff coasts, where the world has the sea arches. */
    @Nullable
    public Headlands headlands() {
        return this.cliffs() == null ? null : this.headlandsMade;
    }

    /** The cliff coasts where the world has the sea arches on (asked each time: the world's features may be set after its heightmap). */
    @Nullable
    private CoastCliffs cliffs() {
        CoastCliffs made = this.cliffsMade;
        if (made == null || !addterrain.feature.ServerExtras.on(Feature.SEA_ARCHES) || NO_COASTS.get()[0] != 0) {
            return null;
        }
        if (!this.cliffsAsked) {
            this.cliffsAsked = true;
            AdditionalTerrain.LOG.info("Additional Terrain: the big pass cuts cliff coasts in patches along the sea");
        }
        return made;
    }

    /**
     * Runs a survey of the land at large on this thread without the coasts: a few hundred thousand places kilometres apart, whose heights
     * a cut shore or an arch does not change, but at each of which it would have to be looked for.
     */
    public static <T> T withoutCoasts(java.util.function.Supplier<T> survey) {
        int[] off = NO_COASTS.get();
        off[0]++;
        try {
            return survey.get();
        } finally {
            off[0]--;
        }
    }

    private static final ThreadLocal<int[]> FOR_RIVERS = ThreadLocal.withInitial(() -> new int[1]);

    /**
     * Reads the land on this thread as the rivers are fitted to it: the land as it will stand, cliffs, banks and beaches, without what the
     * sea has of ours (its floor, bars, islets, rocks, pools) and without headlands, where no river runs. Each of those had its squares of
     * coast worked out for every river mouth of a region.
     */
    public static <T> T forRivers(java.util.function.Supplier<T> read) {
        int[] on = FOR_RIVERS.get();
        on[0]++;
        try {
            return read.get();
        } finally {
            on[0]--;
        }
    }

    public TypeStack typed() {
        return this.typed;
    }

    public MountainRanges ranges() {
        return this.ranges;
    }

    public Placement placement() {
        return this.placement;
    }

    /** The stack's preset slot of a climate group on a cell: that of the type placed there. */
    public int slot(int cellX, int cellZ, int group) {
        return this.typed.slotFor(group, this.placement.at(cellX, cellZ));
    }

    public void clear() {
        this.patches.clear();
        this.ranges.clear();
        this.placement.clear();
        if (this.real != null) {
            this.real.clear();
        }
        Headlands headlands = this.headlandsMade;
        if (headlands != null) {
            headlands.clear();
            this.shoreMade.clear();
            this.line.clear();
            this.cliffsMade.clear();
            this.beachesMade.clear();
            this.barsMade.clear();
            this.islesMade.clear();
            this.inland.clear();
            this.lakeShore.clear();
            this.lakeIsles.clear();
            this.cavesMade.clear();
            this.poolsMade.clear();
        }
    }

    // ------------------------------------------------------------------------------------------------------------- the raw land

    /** FreeTerraForged's land before rivers, as it is without this pass, into a cell (Heightmap.applyTerrain with it switched off). */
    public void raw(Cell cell, float x, float z) {
        int[] raw = RAW.get();
        raw[0]++;
        try {
            this.heightmap.applyTerrain(cell, x, z);
        } finally {
            raw[0]--;
        }
    }

    CoastCliffs.Raw rawLandForTests() {
        return this.rawLand;
    }

    /** What the sea made of a place of this world's coast, or null where no cliff is near. */
    @Nullable
    public CoastCliffs.Place cliffAt(double x, double z) {
        CoastCliffs cliffs = this.cliffs();
        if (cliffs == null) {
            return null;
        }
        float d = this.shoreMade.distance(x, z);
        return cliffs.place(this.rawLand, x, z, d < -6.0F ? -d : 0.0);
    }

    /** The raw land as the cliff coasts read it: always this world's, so their samples are kept. */
    private final CoastCliffs.Raw rawLand = new CoastCliffs.Raw() {
        @Override
        public float at(double x, double z) {
            return BigPass.this.rawAbove(x, z);
        }

        @Override
        public float[] grid(int x0, int z0, int side, int step) {
            float[] h = new float[side * side], xs = new float[side], zs = new float[side];
            for (int j = 0; j < side; j++) {
                for (int i = 0; i < side; i++) {
                    xs[i] = (float) ((x0 + i) * (double) step);
                    zs[i] = (float) ((z0 + j) * (double) step);
                }
                BigPass.this.rawAbove(xs, zs, side, h, j * side);
                for (int i = 0; i < side; i++) {
                    h[j * side + i] = BigPass.this.sea(h[j * side + i], (x0 + i) * (double) step, (z0 + j) * (double) step);
                }
            }
            return h;
        }

        @Override
        public boolean same() {
            return true;
        }
    };

    /** The land as the big pass leaves it at a place, without headlands and bars (blocks over the sea). */
    private float shaped(double x, double z) {
        int[] off = NO_HEADLANDS.get();
        off[0]++;
        try {
            Cell cell = new Cell();
            this.heightmap.applyTerrain(cell, (float) x, (float) z);
            return (cell.height - this.levels.water) / this.levels.unit;
        } finally {
            off[0]--;
        }
    }

    /** The raw land as the coast's parts read it. */
    float rawAbove(double x, double z) {
        return this.sea(this.rawAbove((float) x, (float) z), x, z);
    }

    /** The raw land's height with a hollow inland read as land: a lake has no sea's coast. */
    private float sea(float h, double x, double z) {
        float read = this.line.read(h, x, z);
        return read <= 0.0F && this.inland.at(x, z) ? 0.5F : read;
    }

    /** Which hollows are lakes, how far places in them lie from their shore, and the few rocks and islets they have. */
    /** The coast measure dry sand off a coast has: the beach's. */
    private volatile float beachMeasure;
    private volatile InlandWater inland;
    private volatile Shore lakeShore;
    private volatile Isles lakeIsles;

    /** Whether the water at a wet place of the raw land is a lake's, not the sea's. */
    public boolean inlandWater(double x, double z) {
        InlandWater inland = this.inland;
        return inland != null && inland.at(x, z);
    }

    /**
     * A lake in a hollow FreeTerraForged made an inland ocean of (was: its floor): none of the coast's forms, its floor sloping from the
     * shore and a lake's depth, its water, biome and shore a lake's. Only its floor comes up, under the water.
     */
    private void lake(Cell cell, float was, float x, float z) {
        double off = Math.max(0.0, -this.lakeShore.distance(x, z));
        float to = lakeFloor(was, off, 0.6 * addterrain.arches.ArchNoise.noise(this.seed + 131, x / 24.0, z / 24.0, 0.4));
        cell.terrain = etcodehome.freeterraforged.world.worldgen.cell.terrain.TerrainType.LAKE;
        cell.riverWaterLevel = this.levels.water;
        cell.height = this.levels.water + to * this.levels.unit;
        if (this.isles(this.lakeIsles, cell, to, x, z) > 0.0F) {
            cell.riverWaterLevel = 0.0F;
        }
    }

    /** A lake's floor (blocks over its water) so far from its shore, where the hollow's lies at was: never under that, never out of the water. */
    static float lakeFloor(float was, double off, double rough) {
        double deep = -was > 9.0 ? 9.0 + 0.45 * (-was - 9.0) : -was;
        double slope = 0.8 + 0.17 * off + 0.0035 * off * off + rough * Math.min(1.0, off / 8.0);
        return (float) Math.max(was, -Math.max(0.5, Math.min(deep, slope)));
    }

    private float rawAbove(float x, float z) {
        Cell cell = new Cell();
        this.raw(cell, x, z);
        return (cell.height - this.levels.water) / this.levels.unit;
    }

    private static final ThreadLocal<Cell[]> ROW = ThreadLocal.withInitial(() -> new Cell[0]);

    /** The raw land at n places at once (blocks over the sea, into out from at on): FreeTerraForged works a row out faster than its places one by one. */
    private void rawAbove(float[] xs, float[] zs, int n, float[] out, int at) {
        Cell[] row = ROW.get();
        if (row.length < n) {
            row = new Cell[n];
            for (int i = 0; i < n; i++) {
                row[i] = new Cell();
            }
            ROW.set(row);
        }
        for (int i = 0; i < n; i++) {
            row[i].reset();
        }
        int[] raw = RAW.get();
        raw[0]++;
        try {
            this.heightmap.applyTerrainBatch(row, xs, zs, n);
        } finally {
            raw[0]--;
        }
        for (int i = 0; i < n; i++) {
            out[at + i] = (row[i].height - this.levels.water) / this.levels.unit;
        }
    }

    /** FreeTerraForged's temperature and moisture (0 to 1) and the raw land's height above the sea (blocks) at a block. */
    public float[] climate(float x, float z) {
        Cell cell = new Cell();
        int[] raw = RAW.get();
        raw[0]++;
        try {
            this.heightmap.applyTerrain(cell, x, z);
            this.heightmap.applyClimate(cell, x, z, true);
        } finally {
            raw[0]--;
        }
        return new float[] {0.5F + 0.5F * cell.temperature, 0.5F + 0.5F * cell.moisture, (cell.height - this.levels.water) / this.levels.unit};
    }

    /** The climate (index into TerrainType.CLIMATES) at a block, as an area is judged by. */
    int climateIndex(int x, int z) {
        float[] c = this.climate(x, z);
        return 2 * (c[0] < 0.36F ? 0 : c[0] < 0.62F ? 1 : 2) + (c[1] < 0.5F ? 0 : 1);
    }

    // ---------------------------------------------------------------------------------------------------------------- the pass

    @Override
    public void apply(Cell cell, float x, float z) {
        this.inner.apply(cell, x, z);
        if (RAW.get()[0] == 0 && this.heightmap != null && !this.failed) {
            this.shape(cell, x / this.frequency, z / this.frequency);
        }
    }

    @Override
    public void applyBatch(Cell[] cells, float[] xs, float[] zs, int count) {
        this.inner.applyBatch(cells, xs, zs, count);
        if (RAW.get()[0] == 0 && this.heightmap != null && !this.failed) {
            for (int i = 0; i < count; i++) {
                this.shape(cells[i], xs[i] / this.frequency, zs[i] / this.frequency);
            }
        }
    }

    private void shape(Cell cell, float x, float z) {
        try {
            float sea = this.levels.water, unit = this.levels.unit;
            float was = (cell.height - sea) / unit;
            if (!(was > 0.5F)) {
                this.coast(cell, was, was, x, z);
                return;
            }
            // a real place's land is the land itself, as in our fork (the filters then work on it), its peaks no higher than the land
            float h = was, country = this.country(x, z);
            if (this.real != null && !REAL_OFF) {
                // only as the country rises over LOW (in full from HIGH): FreeTerraForged's lakes on lowlands, plateaus and low ranges stay
                // as he plans them (the user: the lake wins over a real place's land beside it)
                float much = smooth((country - LOW) / (HIGH - LOW));
                if (much > 0.0F) {
                    this.real.apply(cell, x, z);
                    h = Math.min(was, was + much * ((cell.height - sea) / unit - was));
                }
            }
            // the filters' lowering at large: the fine pass takes it back out of the stack's change, so that this plus the fine pass
            // is the type's whole filter stack away from water, while the rivers are planned on the lowered land
            float to = SINK_OFF ? h : h + this.sinkAt(x, z, country);
            // land stays land: the floor rises gently with the land that was there (as the fine pass's)
            if (h > 1.0F) {
                to = Math.max(to, 1.0F + 0.14F * (h - 1.0F));
            } else {
                to = h;
            }
            // the user's rule: land is never raised, a real place's peaks included (they stand no higher than the land they lie on)
            to = Math.min(to, was);
            cell.height = sea + to * unit;
            this.coast(cell, to, was, x, z);
        } catch (Throwable t) {
            this.fail(x, z, t);
        }
    }

    /** The coast at a place, now, or where a volcano is yet to be laid on it once that is done. */
    private void coast(Cell cell, float to, float was, float x, float z) {
        var volcanoes = this.volcanoes;
        if (volcanoes == null || !volcanoes.hasInfluence(x, z)) {
            this.coastOf(cell, to, was, x, z);
        }
    }

    /** The sand of a beach before a cliff at a place in the sea (blocks over the sea), -99 where there is none. */
    double shallows(float h, float x, float z) {
        return h > -0.5F ? -99.0 : this.cliffsMade.shallows(this.rawLand, -this.shoreMade.distance(x, z), h, x, z);
    }

    /** The coast at a place whose land stands at to (was: before this pass; both blocks over the sea). */
    private void coastOf(Cell cell, float to, float was, float x, float z) {
        CoastCliffs coastCliffs = this.cliffs();
        boolean rivers = FOR_RIVERS.get()[0] != 0;
        if (rivers && !(was > 0.5F)) {
            return;
        }
        if (coastCliffs != null) {
            if (was <= 0.0F && this.line.read(was, x, z) <= 0.0F && this.inland.at(x, z)) {
                this.lake(cell, was, x, z);
                return;
            }
            if (was > 1.0F) {
                // (round a lake by the sea the land falls to its water)
                to = LakeBanks.apply(to, this.lakeShore.distance(x, z), x, z);
            }
            if (!(was > 0.5F)) {
                // the sea: the cliff coasts' cut carries on into its shallows (no rim of the old shore left), and headlands stand in it
                to = Math.min(was, coastCliffs.apply(was, this.rawLand, x, z));
                to = this.shoreMade.shelf(to, x, z, this.seed, this.amounts.seaSlope());
                to = this.beachesMade.apply(to, was, x, z);
                // a broad beach under a cliff goes on as a gentle slope under the water
                to = (float) Math.max(to, this.shallows(to, x, z));
                to = this.seabed(this.ledges(to, x, z), x, z);
                cell.height = this.levels.water + to * this.levels.unit;
                to = this.bars(cell, to, x, z);
                to = this.isles(this.islesMade, cell, to, x, z);
            } else {
                // cliff coasts: the sea has cut the shore back into the higher land, in patches along the coast
                to = Math.min(to, coastCliffs.apply(to, this.rawLand, x, z));
                if (to < 0.0F) {
                    // land the sea has cut away: its floor there is the platform under the cliffs
                    to = Math.min(was, this.shoreMade.shelf(to, x, z, this.seed, this.amounts.seaSlope()));
                }
                if (to < was) {
                    to = Math.min(was, this.ledges(to, x, z));
                }
                to = this.worn(coastCliffs, to, x, z);
                // a low coast runs down into the water
                to = this.beachesMade.apply(to, was, x, z);
                to = this.seabed(to, x, z);
                cell.height = this.levels.water + to * this.levels.unit;
            }
        }
        if (rivers) {
            return;
        }
        if (coastCliffs != null && NO_POOLS.get()[0] == 0) {
            float pools = this.poolsMade.apply(to, x, z);
            if (pools != to) {
                to = pools;
                cell.height = this.levels.water + to * this.levels.unit;
            }
        }
        // the headlands of the cliff coasts (the sea arches): the one land raised, out into the sea from the cliff, never higher
        this.headlands(cell, to, x, z);
    }

    /** How far in from the shore rain wears at steep land (blocks). */
    private static final float WORN = 110.0F;

    /** The land of a steep coast with the gullies and ledges rain has worn out of it (Wear), before a cliff the sea has cut as on a slope that was there. */
    private float worn(CoastCliffs cliffs, float to, float x, float z) {
        if (to < 4.0F || NO_WEAR.get()[0] != 0) {
            return to;
        }
        float d = this.shoreMade.distance(x, z);
        if (d <= 0.0F || d > WORN + CoastCliffs.REACH) {
            return to;
        }
        CoastCliffs.Place p = cliffs.place(this.rawLand, x, z);
        double cut = p == null ? 0.0 : addterrain.arches.ArchNoise.smoothstep(-CoastCliffs.FACE, -0.7 * CoastCliffs.FACE, p.edge()), slope = d >= WORN ? 0.0 : (1.0 - cut) * addterrain.arches.ArchNoise.smoothstep(WORN, WORN - 30.0F, d);
        if (cut <= 0.0 && slope <= 0.0 || p != null && p.edge() >= 0.0) {
            return to;
        }
        double free = 1.0 - this.headlandsMade.held(x, z);
        if (free <= 0.0) {
            return to;
        }
        double h = to;
        if (cut > 0.0) {
            h = cliffs.wear.apply(h, Math.max(0.5, cliffs.floor(p, x, z)), -p.edge(), p.footX(), p.footZ(), x, z,
                // (a brow that hangs over stays in one piece)
                cut * free * (1.0 - 0.5 * addterrain.arches.ArchNoise.smoothstep(2.0, 9.0, p.under())));
        }
        if (slope > 0.0) {
            double e = Shore.STEP, gx = this.shoreMade.distance(x + e, z) - this.shoreMade.distance(x - e, z), gz = this.shoreMade.distance(x, z + e) - this.shoreMade.distance(x, z - e), len = Math.hypot(gx, gz);
            // (not where the shores of two sides are as near)
            slope *= addterrain.arches.ArchNoise.smoothstep(1.0, 1.6, len / e);
            if (slope > 0.0) {
                // (only most of the way to the foot: behind a bay the ways there run together, and a gully would be pinched into a slot)
                double way = 0.62 * d / len;
                h = cliffs.wear.apply(h, 1.0, d, x - way * gx, z - way * gz, x, z, slope * free);
            }
        }
        return (float) Math.min(to, h);
    }

    /** The sand the sea has built up at a place, and a tombolo's islet: land out of the sea, made as the coast it lies off. */
    private float bars(Cell cell, float to, float x, float z) {
        if (NO_HEADLANDS.get()[0] != 0) {
            // (a headland's root is asked for while headlands are planned, and the bars keep clear of those)
            return to;
        }
        SandBar by = null;
        float after = to;
        for (SandBar b : this.barsMade.around(x, z)) {
            double h = this.barsMade.height(b, x, z);
            if (h > after) {
                after = (float) h;
                by = b;
            }
        }
        float shoal = (float) this.shoalsMade.sand(x, z);
        if (shoal > after) {
            cell.height = this.levels.water + shoal * this.levels.unit;
            if (shoal > 0.0F) {
                // dry sand is land of the coast: its beach
                cell.controlPoint = this.beachMeasure;
                cell.terrain = etcodehome.freeterraforged.world.worldgen.cell.terrain.TerrainType.BEACH;
            }
            return shoal;
        }
        if (by == null) {
            return to;
        }
        cell.height = this.levels.water + after * this.levels.unit;
        if (after > 0.0F) {
            Root root = by.rootCell() instanceof Root r ? r : null;
            if (root == null) {
                Cell land = new Cell();
                this.raw(land, by.rootX, by.rootZ);
                root = new Root((land.height - this.levels.water) / this.levels.unit, land.controlPoint, land.terrain, land.erosion);
                by.rootCell(root);
            }
            cell.controlPoint = root.controlPoint();
            if (root.terrain() != null) {
                cell.terrain = root.terrain();
            }
            cell.erosion = root.erosion();
        }
        return after;
    }

    /** The islands off the coast at a place: their land where it stands higher, made as the coast's they lie off. */
    private float isles(Isles isles, Cell cell, float to, float x, float z) {
        if (NO_HEADLANDS.get()[0] != 0) {
            return to;
        }
        Isle by = null;
        float after = to;
        for (Isle i : isles.around(x, z)) {
            double h = i.height(x, z);
            if (h > after) {
                after = (float) h;
                by = i;
            }
        }
        if (by == null) {
            return to;
        }
        cell.height = this.levels.water + after * this.levels.unit;
        if (after > 0.0F) {
            Root root = this.root(by);
            cell.controlPoint = root.controlPoint();
            if (root.terrain() != null) {
                cell.terrain = root.terrain();
            }
            cell.erosion = root.erosion();
        }
        return after;
    }

    /** The headlands at a place: their own land where it stands higher (and made as the cliff's). */
    private void headlands(Cell cell, float to, float x, float z) {
        CoastCliffs coastCliffs = this.cliffs();
        Headlands headlands = this.headlandsMade;
        if (coastCliffs == null || headlands == null || NO_HEADLANDS.get()[0] != 0) {
            return;
        }
        Headland[] by = RAISED.get();
        float after = headlands.shape(to, x, z, by);
        if (after == to) {
            return;
        }
        cell.height = this.levels.water + after * this.levels.unit;
        if (by[0] != null && after > 0.0F) {
            Root root = this.root(by[0]);
            cell.controlPoint = root.controlPoint();
            if (root.terrain() != null) {
                cell.terrain = root.terrain();
            }
            cell.erosion = root.erosion();
        }
    }

    /**
     * How far the big pass lowers the land at large at a place (blocks, 0 or below): its type's curve read at the height the country
     * stands at round here (so every hollow keeps its depth), on the high country only (FreeTerraForged's lakes on lowlands and
     * plateaus are left as he plans them). The fine pass subtracts the same from the stack's change.
     */
    public float sinkAt(float x, float z) {
        return this.sinkAt(x, z, this.country(x, z));
    }

    private float sinkAt(float x, float z, float country) {
        float much = smooth((country - LOW) / (HIGH - LOW));
        return much <= 0.0F ? 0.0F : much * this.sink(x, z, country);
    }

    /**
     * How high the country stands round a place (blocks above the sea, before this pass): the terrain's own land on the ranges' cells of
     * 64 blocks, smoothed by a B-spline over the 4 by 4 cells round it, so it changes slowly from place to place.
     */
    float country(float x, float z) {
        float gx = x / MountainRanges.CELL - 0.5F, gz = z / MountainRanges.CELL - 0.5F;
        int ix = (int)Math.floor(gx), iz = (int)Math.floor(gz);
        float fx = gx - ix, fz = gz - iz, sum = 0.0F;
        Round round = this.round.get();
        int cleared = this.ranges.cleared;
        if (round.ix != ix || round.iz != iz || round.cleared != cleared) {
            for (int k = 0; k < 16; k++) {
                round.above[k] = Math.max(0.0F, this.ranges.above(ix + (k & 3) - 1, iz + (k >> 2) - 1));
            }
            round.ix = ix;
            round.iz = iz;
            round.cleared = cleared;
        }
        float w0 = bspline(-1 - fx), w1 = bspline(-fx), w2 = bspline(1 - fx), w3 = bspline(2 - fx);
        float[] above = round.above;
        for (int j = 0; j < 4; j++) {
            float wz = bspline(j - 1 - fz);
            sum += wz * w0 * above[4 * j];
            sum += wz * w1 * above[4 * j + 1];
            sum += wz * w2 * above[4 * j + 2];
            sum += wz * w3 * above[4 * j + 3];
        }
        return sum;
    }

    /** The heights of the 4 by 4 cells round the last place this thread asked about: the next one mostly lies among the same. */
    private static final class Round {
        int ix = Integer.MIN_VALUE, iz, cleared;
        final float[] above = new float[16];
    }

    private final ThreadLocal<Round> round = ThreadLocal.withInitial(Round::new);

    private static float bspline(float d) {
        d = Math.abs(d);
        return d < 1.0F ? (4.0F - 6.0F * d * d + 3.0F * d * d * d) / 6.0F : d < 2.0F ? (2.0F - d) * (2.0F - d) * (2.0F - d) / 6.0F : 0.0F;
    }

    /** How much the land at large is lowered (below 0) where the country stands h blocks above the sea. */
    float sink(float x, float z, float h) {
        float gx = x / NODE, gz = z / NODE;
        int ix = (int)Math.floor(gx), iz = (int)Math.floor(gz);
        float fx = gx - ix, fz = gz - iz, sum = 0.0F;
        for (int k = 0; k < 4; k++) {
            float w = ((k & 1) == 0 ? 1.0F - fx : fx) * ((k >> 1) == 0 ? 1.0F - fz : fz);
            if (w <= 0.0F) {
                continue;
            }
            Node n = this.node(ix + (k & 1), iz + (k >> 1));
            for (int j = 0; j < n.curve.length; j++) {
                sum += w * n.weight[j] * Sink.at(this.curves[n.curve[j]], h);
            }
        }
        return sum;
    }

    private Node node(int nx, int nz) {
        int px = Math.floorDiv(nx, NODES), pz = Math.floorDiv(nz, NODES);
        long key = Keys.of(px, pz);
        Node[] patch = this.patches.get(key);
        if (patch == null) {
            patch = new Node[NODES * NODES];
            for (int j = 0; j < NODES; j++) {
                for (int i = 0; i < NODES; i++) {
                    patch[j * NODES + i] = this.weigh((px * NODES + i) * NODE, (pz * NODES + j) * NODE);
                }
            }
            if (this.patches.size() > 1 << 16) {
                this.patches.clear();
            }
            Node[] was = this.patches.putIfAbsent(key, patch);
            if (was != null) {
                patch = was;
            }
        }
        return patch[Math.floorMod(nz, NODES) * NODES + Math.floorMod(nx, NODES)];
    }

    private static float step(float v, float a, float b) {
        float t = Math.max(0.0F, Math.min(1.0F, (v - a) / (b - a)));
        return t * t * (3.0F - 2.0F * t);
    }

    /** The share of each curve at a point: the climates' shares there, each split among the types of the cells round it. */
    private Node weigh(int x, int z) {
        float[] c = this.climate(x, z);
        float cold = 1.0F - step(c[0], 0.25F, 0.42F), hot = step(c[0], 0.58F, 0.75F), temperate = Math.max(0.0F, 1.0F - cold - hot);
        float dry = 1.0F - step(c[1], 0.38F, 0.62F), wet = 1.0F - dry;
        float[] groupShare = {0.0F, cold * dry, cold * wet, temperate * dry, temperate * wet, hot * dry, hot * wet};
        int groups = TerrainStack.GROUPS.length;
        float[] share = new float[this.curves.length];
        int cell = MountainRanges.CELL, round = (int)Math.ceil(BLEND / cell);
        int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
        int[] typeAt = new int[(2 * round + 1) * (2 * round + 1)];
        float[] near = new float[typeAt.length];
        float all = 0.0F;
        for (int j = -round; j <= round; j++) {
            for (int i = -round; i <= round; i++) {
                float dx = (cx + i + 0.5F) * cell - x, dz = (cz + j + 0.5F) * cell - z;
                float d = 1.0F - (dx * dx + dz * dz) / (BLEND * BLEND);
                int o = (j + round) * (2 * round + 1) + i + round;
                if (d > 0.0F) {
                    near[o] = d * d;
                    all += d * d;
                    typeAt[o] = this.placement.at(cx + i, cz + j);
                }
            }
        }
        for (int g = 1; g < groups; g++) {
            if (groupShare[g] < 1.0E-3F) {
                continue;
            }
            for (int o = 0; o < near.length; o++) {
                if (near[o] > 0.0F) {
                    share[g + this.typed.slotFor(g, typeAt[o]) * groups] += groupShare[g] * near[o] / all;
                }
            }
        }
        int n = 0;
        for (int k = 0; k < share.length; k++) {
            if (share[k] > 1.0E-4F && this.curves[k] != null) {
                n++;
            }
        }
        int[] curve = new int[n];
        float[] weight = new float[n];
        n = 0;
        for (int k = 0; k < share.length; k++) {
            if (share[k] > 1.0E-4F && this.curves[k] != null) {
                curve[n] = k;
                weight[n++] = share[k];
            }
        }
        return new Node(curve, weight);
    }

    /** Says in the log what the world's types are. */
    void logTypes() {
        long on = this.types.list.stream().filter(t -> t.on).count();
        AdditionalTerrain.LOG.info("Additional Terrain: the big pass shapes this world's land before rivers ({} of {} terrain types on{})", on,
            this.types.list.size(), this.real != null ? ", real places' land among them" : "");
    }
}
