package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.settings.TerrainPack;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Presets;
import etcodehome.freeterraforged.registries.FTFRegistries;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.CellPopulator;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;
import etcodehome.freeterraforged.world.worldgen.cell.filter.TerrainFilters;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import java.util.SplittableRandom;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The big pass on FreeTerraForged's land, with the types a new world starts with: what rivers are planned on is what the land is,
 * a world without our settings is untouched, and after the fine pass no river stands on a bank the filters left round it.
 */
class BigPassTest {
    private static Preset preset;
    private static HolderGetter<Noise> noises;
    private static GeneratorContext plain, ours;
    static FilterSettings defaults;

    @BeforeAll
    static void world() {
        SharedConstants.tryDetectVersion();
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        Bootstrap.bootStrap();
        preset = Presets.makeFTFDefault();
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).freeze();
        noises = preset.buildPreviewLookups(registries).lookupOrThrow(FTFRegistries.NOISE);
        defaults = TerrainPack.defaults();
        Terrain.serverStopped();
        Terrain.preview(null);
        plain = new GeneratorContext(preset, noises, 42L);
        ours = withBigPass(defaults);
    }

    /**
     * A world as the game makes it with these settings. Outside the game no mixin runs: the heightmap Heightmap.make built is made
     * again around the populator Terrain.wrap gives (what Terrain_HeightmapMixin does), the rivers bound to it, and the filters swapped
     * (Terrain_GeneratorContextMixin).
     */
    /** From now on worlds are made with this preset (the lab: a real world's). */
    static Preset preset() {
        return preset;
    }

    static void usePreset(Preset other) {
        preset = other;
        noises = preset.buildPreviewLookups(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).freeze()).lookupOrThrow(FTFRegistries.NOISE);
    }

    static GeneratorContext withBigPass(FilterSettings settings) {
        return withBigPass(settings, 42L);
    }

    static GeneratorContext withBigPass(FilterSettings settings, long seed) {
        Terrain.serverStopped();
        GeneratorContext ctx = new GeneratorContext(preset, noises, seed);
        Terrain.serverStarting(settings);
        Heightmap hm = ctx.heightmap;
        etcodehome.freeterraforged.world.worldgen.cell.continent.Continent continent = LabContinent.of(hm.continent(), ctx, LabCoast.amounts().wobble());
        if (continent != hm.continent()) {
            hm = new Heightmap(hm.terrain(), hm.region(), continent, hm.climate(), hm.levels(), hm.controlPoints(), hm.terrainFrequency(), hm.terrainCeiling(), hm.metaRegions());
        }
        CellPopulator wrapped = Terrain.wrap(ctx, hm.terrain(), hm.terrainFrequency(), hm.levels());
        Heightmap with = new Heightmap(wrapped, hm.region(), hm.continent(), hm.climate(), hm.levels(), hm.controlPoints(), hm.terrainFrequency(),
            hm.terrainCeiling(), hm.metaRegions());
        if (wrapped instanceof BigPass big) {
            big.bind(with);
        }
        hm.continent().bindHeightmap(with, preset.rivers(), ctx.seed.root());
        ctx.heightmap = with;
        ctx.rawChunkCache.clear();
        Terrain.attach(ctx);
        return ctx;
    }

    @AfterAll
    static void close() {
        Terrain.serverStopped();
        plain.close();
        ours.close();
    }

    @Test
    @DisplayName("Without our settings FreeTerraForged's terrain populator is its own; with them it is wrapped")
    void wrapsOnlyWithSettings() {
        assertNull(BigPass.of(plain));
        assertSame(TerrainFilters.class, plain.filters.getClass());
        assertNotNull(BigPass.of(ours));
        assertTrue(ours.filters instanceof StackFilters);
        Terrain.serverStarting(null);
        try {
            assertSame(plain.heightmap.terrain(), Terrain.wrap(plain, plain.heightmap.terrain(), 1.0F, plain.levels), "a world without settings: given back as it is");
            Terrain.preview(defaults);
            assertSame(plain.heightmap.terrain(), Terrain.wrap(plain, plain.heightmap.terrain(), 1.0F, plain.levels), "while a server runs the customizer's settings never count");
        } finally {
            Terrain.preview(null);
            Terrain.serverStarting(defaults);
        }
    }

    @Test
    @DisplayName("The land before the big pass is plain FreeTerraForged's; the land rivers are planned on is the land after it")
    void planningSeesTheLand() {
        BigPass big = BigPass.of(ours);
        SplittableRandom r = new SplittableRandom(7);
        int changed = 0, land = 0;
        double lowered = 0;
        float cp = preset.world().controlPoints.shallowOcean;
        for (int i = 0; i < 3000; i++) {
            float x = r.nextInt(-6000, 6000), z = r.nextInt(-6000, 6000);
            Cell p = new Cell(), raw = new Cell(), after = new Cell(), probe = new Cell();
            plain.heightmap.applyTerrain(p, x, z);
            big.raw(raw, x, z);
            assertEquals(p.height, raw.height, 0.0F, "the land before the pass at " + x + " " + z);
            ours.heightmap.applyTerrain(after, x, z);
            assertTrue(after.height <= p.height, "land is never raised, at " + x + " " + z + ": " + p.height + " -> " + after.height);
            if (!ours.heightmap.sampleHydrologyTerrain(probe, x, z, cp)) {
                assertEquals(after.height, probe.height, 1.0E-4F, "river planning reads the land after the pass at " + x + " " + z);
            }
            if (p.height > ours.levels.water + ours.levels.unit) {
                land++;
                if (Math.abs(after.height - p.height) > 0.5F * ours.levels.unit) {
                    changed++;
                }
                lowered += (after.height - p.height) / ours.levels.unit;
            } else {
                assertEquals(p.height, after.height, 0.0F, "the sea and the shore are left as they are at " + x + " " + z);
            }
        }
        System.out.printf("big pass: %d of %d land points changed by half a block or more, by %.2f blocks on average%n", changed, land, lowered / land);
        // only the high country is shaped (lowlands and plateaus keep FreeTerraForged's land and lakes)
        assertTrue(changed > land / 20, "the pass shapes the land: " + changed + " of " + land);
    }

    @Test
    @DisplayName("With the sea arches on, headlands run out into the sea from the cliff coasts: raised from the sea floor, made as the cliff's land, as high as the land behind")
    void headlands() {
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
        try {
            BigPass big = BigPass.of(ours);
            addterrain.arches.Headlands hl = big.headlands();
            assertNotNull(hl, "the big pass has headlands with the sea arches on");
            int found = 0;
            for (int gz = -40; gz <= 40 && found < 8; gz++) {
                for (int gx = -40; gx <= 40 && found < 8; gx++) {
                    for (addterrain.arches.Headland h : hl.square(gx, gz)) {
                        found++;
                        Cell rootCell = new Cell(), at = new Cell(), before = new Cell();
                        ours.heightmap.applyTerrain(rootCell, h.rootX, h.rootZ);
                        ours.heightmap.applyTerrain(at, h.x, h.z);
                        plain.heightmap.applyTerrain(before, h.x, h.z);
                        float root = (rootCell.height - ours.levels.water) / ours.levels.unit, here = (at.height - ours.levels.water) / ours.levels.unit;
                        float was = (before.height - ours.levels.water) / ours.levels.unit;
                        System.out.printf("headland %s: %.1f over the sea there (%.1f before), root %.1f%n", h, here, was, root);
                        Cell raw = new Cell();
                        big.raw(raw, h.x, h.z);
                        float cut = big.cliffCoasts().apply(was, (x, z) -> {
                            Cell c = new Cell();
                            big.raw(c, (float) x, (float) z);
                            return (c.height - ours.levels.water) / ours.levels.unit;
                        }, h.x, h.z);
                        // (or on the beach before the cliff)
                        assertTrue(cut < 4.2F, h + " stands where the sea was: " + cut);
                        if (h.kind != addterrain.arches.Headland.Kind.STUMP && h.kind != addterrain.arches.Headland.Kind.BROKEN) {
                            assertTrue(here > 4.0F, h + " stands over the sea: " + here + " at " + h.where(h.x, h.z) + ", land there " + h.height(h.x, h.z));
                            assertEquals(rootCell.controlPoint, at.controlPoint, 1.0E-6F, h + " is made as the cliff's land");
                        }
                        assertTrue(here <= 1.3F * h.rootHeight + 4.0F, h + " higher than its land: " + here + " against " + h.rootHeight);
                    }
                }
            }
            System.out.println("headlands turned down: " + addterrain.arches.Headlands.turnedDown());
            assertTrue(found > 0, "headlands round the middle of the world: " + found);
        } finally {
            addterrain.feature.ServerExtras.clear();
        }
    }

    @Test
    @DisplayName("By FreeTerraForged's volcanoes the coast lies where his volcano has it: no land where his world has sea, but for headlands, islands and bars")
    void volcanoCoasts() {
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
        try {
            BigPass big = BigPass.of(ours);
            var volcanoes = ours.heightmap.metaRegions().collectInstancesInBounds(-60000, -60000, 60000, 60000);
            int sea = 0, raised = 0, seen = 0;
            for (var v : volcanoes) {
                SplittableRandom r = new SplittableRandom(v.cellX * 31L + v.cellZ);
                int here = 0;
                for (int i = 0; i < 700; i++) {
                    float x = (float) Math.floor(v.centerX + (2 * r.nextDouble() - 1) * 0.75 * v.boundingRadius), z = (float) Math.floor(v.centerZ + (2 * r.nextDouble() - 1) * 0.75 * v.boundingRadius);
                    Cell was = new Cell();
                    plain.heightmap.applyTerrain(was, x, z);
                    float before = (was.height - ours.levels.water) / ours.levels.unit;
                    if (before > -4.0F || before < -60.0F || big.standsInSea(x, z) || big.sandBars().around(x, z).length > 0 || big.shoals().sand(x, z) > 0.0) {
                        continue;
                    }
                    Cell is = new Cell();
                    ours.heightmap.applyTerrain(is, x, z);
                    here++;
                    sea++;
                    if ((is.height - ours.levels.water) / ours.levels.unit > 1.0F) {
                        // (the rock of a rocky shore, low in its shallows, and that of tide pools are meant to be there)
                        int up = Math.round((is.height - ours.levels.water) / ours.levels.unit);
                        boolean ledge = big.ledgeAt((int) x, (int) z, up) || big.tidePools().rockAt(x, z, up);
                        raised += ledge ? 0 : 1;
                        System.out.printf("raised at %.0f %.0f: %.1f to %d, ledge %b, shore %.0f, arch %b%n", x, z, before, up, ledge, big.shore().distance(x, z), big.headlands().reaches(x, z));
                    }
                }
                if (here > 50 && ++seen >= 4) {
                    break;
                }
            }
            System.out.printf("volcano coasts: %d volcanoes, %d places in the sea, %d of them made land%n", seen, sea, raised);
            assertTrue(seen >= 3, "volcanoes by the sea: " + seen);
            assertEquals(0, raised, "places in the sea by volcanoes made land");
        } finally {
            addterrain.feature.ServerExtras.clear();
        }
    }

    @Test
    @DisplayName("The same land however it is come upon: a second world, points asked the other way round")
    void deterministic() {
        GeneratorContext again = withBigPass(defaults);
        try {
            float[] a = new float[400], b = new float[400];
            for (int i = 0; i < 400; i++) {
                Cell c = new Cell();
                ours.heightmap.applyTerrain(c, i * 37 - 7000, i * 53 - 9000);
                a[i] = c.height;
            }
            for (int i = 399; i >= 0; i--) {
                Cell c = new Cell();
                again.heightmap.applyTerrain(c, i * 37 - 7000, i * 53 - 9000);
                b[i] = c.height;
            }
            for (int i = 0; i < 400; i++) {
                assertEquals(a[i], b[i], 0.0F, "point " + i);
            }
        } finally {
            again.close();
        }
    }

    @Test
    @DisplayName("Planning stays quick: a point of land with the pass costs little more than without")
    void quick() {
        SplittableRandom r = new SplittableRandom(3);
        float[] xs = new float[200000], zs = new float[200000];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = r.nextInt(-4000, 4000);
            zs[i] = r.nextInt(-4000, 4000);
        }
        Cell c = new Cell();
        // first over the area (what is worked out once per area: ranges, regions, the blend of curves), then timed
        long w0 = System.nanoTime();
        for (int z = -4000; z < 4000; z += 32) {
            for (int x = -4000; x < 4000; x += 32) {
                ours.heightmap.applyTerrain(c.reset(), x, z);
            }
        }
        System.out.printf("what the big pass works out once for 8 by 8 km: %d ms%n", (System.nanoTime() - w0) / 1000000);
        long t0 = System.nanoTime();
        for (int i = 0; i < xs.length; i++) {
            plain.heightmap.applyTerrain(c.reset(), xs[i], zs[i]);
        }
        long t1 = System.nanoTime();
        for (int i = 0; i < xs.length; i++) {
            ours.heightmap.applyTerrain(c.reset(), xs[i], zs[i]);
        }
        long t2 = System.nanoTime();
        double without = (t1 - t0) / 1000.0 / xs.length, with = (t2 - t1) / 1000.0 / xs.length;
        System.out.printf("a point of land: %.2f us plain, %.2f us with the big pass%n", without, with);
        assertTrue(with < 4 * without + 2.0, "the big pass costs " + with + " us a point against " + without);
    }

    @Test
    @DisplayName("A region of FTF's (64 blocks and a chunk of border) at a tile's corner costs one tile; its border agrees with the neighbours' own land")
    void oneTileARegion() throws InterruptedException {
        FineTiles tiles = Terrain.tiles(ours);
        FineTiles.BUILD_AHEAD = false;
        FineTiles.quietForTests();
        tiles.forget();
        // a region in the corner of a tile on high land: its border reaches into three neighbouring tiles
        int tx = 3, tz = 5;
        Cell probe = new Cell();
        search:
        for (tz = -8; tz <= 8; tz++) {
            for (tx = -8; tx <= 8; tx++) {
                ours.heightmap.applyTerrain(probe.reset(), tx * 256, tz * 256);
                if (probe.height > ours.levels.water + 40 * ours.levels.unit) {
                    break search;
                }
            }
        }
        int x0 = tx * 256 - 16, z0 = tz * 256 - 16;
        Grid g = new Grid(ours, x0, z0, 96, 16);
        long before = FineTiles.BUILT.sum();
        ours.filters.apply(g);
        assertEquals(1, FineTiles.BUILT.sum() - before, "one tile built for the region");
        // the neighbours' own land where the border lies
        tiles.prepare(x0, z0, 0);
        double diff = 0;
        int count = 0;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                Cell c = new Cell();
                tiles.finish(c, x0 + x, z0 + z);
                diff += Math.abs(c.height - g.cells[z * 96 + x].height) / ours.levels.unit;
                count++;
            }
        }
        System.out.printf("a region's border from the next tile's margin: %.3f blocks off that tile's own land on average%n", diff / count);
        assertTrue(diff / count < 0.5, "border from the margin: " + diff / count);
        tiles.forget();
        FineTiles.BUILD_AHEAD = true;
    }

    /** A grid of n by n blocks of the raw land (rivers carved), as FilterGrid. */
    private static final class Grid implements FilterGrid {
        final int x0, z0, n, border;
        final Cell[] cells;

        Grid(GeneratorContext ctx, int x0, int z0, int n) {
            this(ctx, x0, z0, n, 0);
        }

        Grid(GeneratorContext ctx, int x0, int z0, int n, int border) {
            this.x0 = x0;
            this.z0 = z0;
            this.n = n;
            this.border = border;
            this.cells = new Cell[n * n];
            for (int i = 0; i < this.cells.length; i++) {
                int x = x0 + i % n, z = z0 + i / n;
                this.cells[i] = new Cell();
                this.cells[i].copyFrom(ctx.rawChunkCache.getRawChunk(x >> 4, z >> 4)[(z & 15) * 16 + (x & 15)]);
            }
        }

        @Override
        public int getBlockX() {
            return this.x0;
        }

        @Override
        public int getBlockZ() {
            return this.z0;
        }

        @Override
        public int getSize() {
            return this.n - 2 * this.border;
        }

        @Override
        public int getBorder() {
            return this.border;
        }

        @Override
        public int getTotalSize() {
            return this.n;
        }

        @Override
        public Cell[] getBacking() {
            return this.cells;
        }

        @Override
        public Cell getCellRaw(int x, int z) {
            return x < 0 || z < 0 || x >= this.n || z >= this.n ? Cell.empty() : this.cells[z * this.n + x];
        }
    }

    @Test
    @DisplayName("After the fine pass no river stands on a bank: the land by the water changes as the land behind it does, and no water spills")
    void noRiverOnABank() {
        double[] r = banks(ours);
        // the fine pass keeps the type's whole filter stack, less the big pass's curve: what of the stack's lowering the curve does not
        // carry stands as a bank of at most a block and a half on average (2.1's fine pass: 2.2)
        assertTrue(r[0] - r[1] < 1.5, "no bank of filters round the rivers: " + r[0] + " near, " + r[1] + " behind");
        assertTrue(r[1] - r[0] < 1.5, "no trench round the rivers: " + r[0] + " near, " + r[1] + " behind");
        assertTrue(r[2] <= r[3] + r[4] / 200, "no more water spilling over its banks than FreeTerraForged's own: " + r[2] + " against " + r[3]);
    }

    @Test
    @DisplayName("The same measure finds the banks Task 2.1's fine pass left (the stack's whole change after the rivers, faded at the water)")
    void banksBefore() {
        Terrain.serverStopped();
        GeneratorContext old = new GeneratorContext(preset, noises, 42L);
        FineTiles.DETAIL_ONLY = false;
        try {
            old.filters = new StackFilters(old, defaults);
            double[] r = banks(old);
            assertTrue(r[0] - r[1] > 2.0, "2.1 left the land by the water standing above the land behind it: " + r[0] + " near, " + r[1] + " behind");
        } finally {
            FineTiles.DETAIL_ONLY = true;
            old.close();
            Terrain.serverStarting(defaults);
        }
    }

    @Test
    @DisplayName("Away from water the big pass plus the fine pass is the type's whole filter stack, as our fork laid it after the rivers")
    void wholeStackAwayFromWater() {
        FilterSettings baseOnly = TerrainPack.defaults();
        baseOnly.types.list.forEach(t -> t.on = t.name.equals("Base"));
        baseOnly.picks.values().forEach(list -> list.forEach(p -> p.on = p.on && p.name.equals("Base")));
        GeneratorContext big = withBigPass(baseOnly);
        Terrain.serverStopped();
        GeneratorContext full = new GeneratorContext(preset, noises, 42L);
        Terrain.serverStarting(defaults);
        try {
            full.filters = new StackFilters(full, baseOnly);
            BigPass bp = BigPass.of(big);
            Cell c = new Cell();
            double sum = 0, abs = 0, lowered = 0;
            long n = 0, within = 0;
            int tiles = 0;
            for (int tz = -10; tz <= 10 && tiles < 3; tz++) {
                for (int tx = -10; tx <= 10 && tiles < 3; tx++) {
                    if (bp.sinkAt(tx * 256 + 128, tz * 256 + 128) > -1.0F) {
                        continue;
                    }
                    tiles++;
                    int x0 = tx * 256 + 16, z0 = tz * 256 + 16, m = 224;
                    Grid a = new Grid(big, x0, z0, m), b = new Grid(full, x0, z0, m);
                    big.filters.apply(a);
                    full.filters.apply(b);
                    int w = m + 80;
                    boolean[] wet = new boolean[w * w];
                    for (int i = 0; i < wet.length; i++) {
                        int x = x0 - 40 + i % w, z = z0 - 40 + i / w;
                        wet[i] = FineTiles.water(big.rawChunkCache.getRawChunk(x >> 4, z >> 4)[(z & 15) * 16 + (x & 15)], big.levels)
                            || FineTiles.water(full.rawChunkCache.getRawChunk(x >> 4, z >> 4)[(z & 15) * 16 + (x & 15)], full.levels);
                    }
                    float[] d = FineTiles.toWater(wet, w, 100.0F);
                    for (int z = 0; z < m; z++) {
                        for (int x = 0; x < m; x++) {
                            if (d[(z + 40) * w + x + 40] < 30.0F) {
                                continue;
                            }
                            float diff = (a.cells[z * m + x].height - b.cells[z * m + x].height) / big.levels.unit;
                            sum += diff;
                            abs += Math.abs(diff);
                            within += Math.abs(diff) <= 1.0F ? 1 : 0;
                            lowered += bp.sinkAt(x0 + x, z0 + z);
                            n++;
                        }
                    }
                }
            }
            assertTrue(tiles > 0 && n > 1000, "high tiles where the big pass lowers: " + tiles + ", columns " + n);
            System.out.printf("whole stack away from water: big + fine against the stack laid whole after the rivers, %d columns 30+ blocks off water "
                + "where the big pass lowers by %.2f blocks on average: mean difference %.2f, mean |difference| %.2f, %.0f%% within a block%n",
                n, lowered / n, sum / n, abs / n, 100.0 * within / n);
            assertTrue(Math.abs(sum / n) < 1.0, "the same land at large: " + sum / n);
        } finally {
            full.close();
            big.close();
        }
    }

    /** Mean change by the fine pass 1-20 and 20-60 blocks off water, water spilling with ours and with FTF's filters, water columns. */
    private static double[] banks(GeneratorContext ours) {
        // tiles with rivers and land well away from them
        Cell c = new Cell();
        int found = 0;
        double nearSum = 0, farSum = 0, worstStep = 0;
        long nearN = 0, farN = 0, leaksOurs = 0, leaksFtf = 0, waterN = 0;
        for (int tz = -10; tz <= 10 && found < 3; tz++) {
            for (int tx = -10; tx <= 10 && found < 3; tx++) {
                int rivers = 0, high = 0;
                for (int z = 0; z < 256; z += 8) {
                    for (int x = 0; x < 256; x += 8) {
                        ours.heightmap.apply(c.reset(), tx * 256 + x, tz * 256 + z, false);
                        if ((c.terrain.isRiver() || c.terrain.isLake()) && c.riverWaterLevel > ours.levels.water) {
                            rivers++;
                        } else if (c.height > ours.levels.water + 15 * ours.levels.unit) {
                            high++;
                        }
                    }
                }
                if (rivers < 6 || high < 150) {
                    continue;
                }
                found++;
                int x0 = tx * 256 + 16, z0 = tz * 256 + 16, n = 224, m = n + 96;
                Grid finished = new Grid(ours, x0, z0, n), ftf = new Grid(ours, x0, z0, n);
                ours.filters.apply(finished);
                new TerrainFilters(ours).apply(ftf);
                boolean[] wet = new boolean[m * m];
                for (int i = 0; i < wet.length; i++) {
                    int x = x0 - 48 + i % m, z = z0 - 48 + i / m;
                    wet[i] = FineTiles.water(ours.rawChunkCache.getRawChunk(x >> 4, z >> 4)[(z & 15) * 16 + (x & 15)], ours.levels);
                }
                float[] d = FineTiles.toWater(wet, m, 200.0F);
                float unit = ours.levels.unit;
                for (int z = 0; z < n; z++) {
                    for (int x = 0; x < n; x++) {
                        int i = z * n + x;
                        float off = d[(z + 48) * m + x + 48], change = (finished.cells[i].height - ftf.cells[i].height) / unit;
                        if (off >= 1.0F && off <= 20.0F) {
                            nearSum += change;
                            nearN++;
                        } else if (off >= 20.0F && off <= 60.0F) {
                            farSum += change;
                            farN++;
                        }
                        // water whose level stands above a dry neighbour's ground spills over it
                        Cell w = finished.cells[i];
                        if (x > 0 && z > 0 && x < n - 1 && z < n - 1 && (w.terrain.isRiver() || w.terrain.isLake()) && w.riverWaterLevel > ours.levels.water) {
                            waterN++;
                            for (int k = 0; k < 4; k++) {
                                int j = i + (k == 0 ? 1 : k == 1 ? -1 : k == 2 ? n : -n);
                                Cell b = finished.cells[j], bf = ftf.cells[j];
                                if (!(b.terrain.isRiver() || b.terrain.isLake()) && b.height < w.riverWaterLevel - 0.5F * unit) {
                                    leaksOurs++;
                                }
                                if (!(bf.terrain.isRiver() || bf.terrain.isLake()) && bf.height < ftf.cells[i].riverWaterLevel - 0.5F * unit) {
                                    leaksFtf++;
                                }
                            }
                        }
                        if (off >= 1.0F && off <= 30.0F && x > 0) {
                            float step = Math.abs((finished.cells[i].height - finished.cells[i - 1].height) - (ftf.cells[i].height - ftf.cells[i - 1].height)) / unit;
                            worstStep = Math.max(worstStep, step);
                        }
                    }
                }
                System.out.printf("tile %d %d: %d river samples%n", tx, tz, rivers);
            }
        }
        assertTrue(found > 0 && nearN > 1000 && farN > 1000, "tiles with rivers: " + found);
        double near = nearSum / nearN, far = farSum / farN;
        System.out.printf("fine pass: land 1-20 blocks off water changed by %.2f blocks on average, 20-60 off by %.2f (a bank would be the difference: %.2f); "
            + "water spilling over a bank: %d with ours, %d with FTF's filters alone, of %d water columns; steepest step added near water %.2f%n",
            near, far, near - far, leaksOurs, leaksFtf, waterN, worstStep);
        return new double[] {near, far, leaksOurs, leaksFtf, waterN};
    }
}
