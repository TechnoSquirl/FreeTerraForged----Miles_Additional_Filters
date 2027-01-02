package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.stack.addon.LandAddon;
import addterrain.stack.addon.LandAddons;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Presets;
import etcodehome.freeterraforged.registries.FTFRegistries;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.filter.CliffRelaxation;
import etcodehome.freeterraforged.world.worldgen.cell.filter.Erosion;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;
import etcodehome.freeterraforged.world.worldgen.cell.filter.TerrainFilters;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The fine pass on FreeTerraForged's own land: a world without our settings is plain, one with W23's is shaped away from water. */
class StackFiltersTest {
    private static GeneratorContext ctx;
    private static FilterSettings w23;
    /** A tile of land with water in it and land far from water (found below). */
    private static int tileX, tileZ;

    @BeforeAll
    static void world() throws Exception {
        SharedConstants.tryDetectVersion();
        // NeoForge's game asks FML for the mods' feature flags as it starts: outside the game there are none
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        Bootstrap.bootStrap();
        Preset preset = Presets.makeFTFDefault();
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).freeze();
        HolderGetter<Noise> noises = preset.buildPreviewLookups(registries).lookupOrThrow(FTFRegistries.NOISE);
        Terrain.server(null);
        Terrain.preview(null);
        ctx = new GeneratorContext(preset, noises, 42L);
        w23 = FilterSettings.CODEC.parse(JsonOps.INSTANCE, FilterSettingsCodecTest.w23()).getOrThrow();
        // a tile near the spawn with both: some water, and land well away from it
        Cell c = new Cell();
        int best = -1;
        for (int tz = -4; tz <= 4; tz++) {
            for (int tx = -4; tx <= 4; tx++) {
                int wet = 0, high = 0;
                for (int z = 0; z < 256; z += 16) {
                    for (int x = 0; x < 256; x += 16) {
                        ctx.heightmap.apply(c.reset(), tx * 256 + x, tz * 256 + z, false);
                        if (FineTiles.water(c, ctx.levels)) {
                            wet++;
                        } else if (c.height > ctx.levels.water + 30 * ctx.levels.unit) {
                            high++;
                        }
                    }
                }
                int score = Math.min(wet, 40) * Math.min(high, 60);
                if (score > best) {
                    best = score;
                    tileX = tx;
                    tileZ = tz;
                }
            }
        }
        assertTrue(best > 0, "no tile with water and high land near the spawn");
    }

    /** The world the tests work on (FreeTerraForged's default preset, seed 42, no settings of ours). */
    static GeneratorContext context() {
        return ctx;
    }

    @AfterAll
    static void close() {
        Terrain.server(null);
        ctx.close();
    }

    /** A grid of n by n blocks from (x0, z0), the border included, of the raw land. */
    private static final class Grid implements FilterGrid {
        final int x0, z0, size, border;
        final Cell[] cells;

        Grid(int x0, int z0, int size, int border) {
            this.x0 = x0;
            this.z0 = z0;
            this.size = size;
            this.border = border;
            int n = size + 2 * border;
            this.cells = new Cell[n * n];
            for (int z = 0; z < n; z++) {
                for (int x = 0; x < n; x++) {
                    Cell raw = ctx.rawChunkCache.getRawChunk((x0 + x) >> 4, (z0 + z) >> 4)[((z0 + z) & 15) * 16 + ((x0 + x) & 15)];
                    Cell c = new Cell();
                    c.copyFrom(raw);
                    this.cells[z * n + x] = c;
                }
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
            return this.size;
        }

        @Override
        public int getBorder() {
            return this.border;
        }

        @Override
        public int getTotalSize() {
            return this.size + 2 * this.border;
        }

        @Override
        public Cell[] getBacking() {
            return this.cells;
        }

        @Override
        public Cell getCellRaw(int x, int z) {
            int n = this.getTotalSize();
            return x < 0 || z < 0 || x >= n || z >= n ? Cell.empty() : this.cells[z * n + x];
        }
    }

    private static void sameCells(Cell[] a, Cell[] b) throws IllegalAccessException {
        for (Field f : Cell.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            for (int i = 0; i < a.length; i++) {
                assertEquals(f.get(a[i]), f.get(b[i]), "Cell." + f.getName() + " at " + i);
            }
        }
    }

    @Test
    @DisplayName("Without settings the world keeps FreeTerraForged's own filters")
    void noSettingsPlain() {
        Terrain.server(null);
        Terrain.attach(ctx);
        assertSame(TerrainFilters.class, ctx.filters.getClass());
        assertNull(Terrain.tiles(ctx));
        // settings that are switched off are none
        FilterSettings off = w23.copy();
        off.enabled = false;
        Terrain.server(off);
        Terrain.attach(ctx);
        assertSame(TerrainFilters.class, ctx.filters.getClass());
        Terrain.server(null);
    }

    @Test
    @DisplayName("Our steps 4 to 6 are FreeTerraForged's, field for field")
    void afterIsFtfs() throws Exception {
        int x0 = tileX * 256 + 40, z0 = tileZ * 256 + 40;
        Grid plain = new Grid(x0, z0, 48, 12), ours = new Grid(x0, z0, 48, 12);
        new TerrainFilters(ctx).apply(plain);
        CliffRelaxation.factory(ctx, 1).apply(0).apply(ours, x0, z0, 1);
        Erosion.factory(ctx).apply(0).apply(ours, x0, z0, 1);
        CliffRelaxation.factory(ctx, 2).apply(0).apply(ours, x0, z0, 1);
        new StackFilters(ctx, w23).after(ours);
        sameCells(plain.cells, ours.cells);
    }

    /** The stack's and FreeTerraForged's own heights over the tile's middle, and how far each place is from water. */
    private static float[][] compare(FilterSettings settings) {
        int x0 = tileX * 256 + 16, z0 = tileZ * 256 + 16, size = 224, n = size;
        Grid plain = new Grid(x0, z0, size, 0), ours = new Grid(x0, z0, size, 0);
        new TerrainFilters(ctx).apply(plain);
        StackFilters stack = new StackFilters(ctx, settings);
        stack.apply(ours);
        // the raw land's water, with 24 blocks round
        int m = n + 48;
        boolean[] wet = new boolean[m * m];
        for (int z = 0; z < m; z++) {
            for (int x = 0; x < m; x++) {
                int wx = x0 - 24 + x, wz = z0 - 24 + z;
                wet[z * m + x] = FineTiles.water(ctx.rawChunkCache.getRawChunk(wx >> 4, wz >> 4)[(wz & 15) * 16 + (wx & 15)], ctx.levels);
            }
        }
        float[] d = FineTiles.toWater(wet, m, 100.0F);
        float[][] out = new float[3][n * n];
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                int i = z * n + x;
                out[0][i] = ours.cells[i].height / ctx.levels.unit;
                out[1][i] = plain.cells[i].height / ctx.levels.unit;
                out[2][i] = d[(z + 24) * m + x + 24];
            }
        }
        stack.fineTiles().clear();
        return out;
    }

    @Test
    @DisplayName("With W23's settings: FreeTerraForged's land at the water, the stack's from 20 blocks off")
    void w23ShapesAwayFromWater() {
        float[][] r = compare(w23);
        double atWater = 0.0, away = 0.0, worst = 0.0, band = 0.0, mid = 0.0;
        int nWater = 0, nAway = 0, nBand = 0, nMid = 0;
        for (int i = 0; i < r[0].length; i++) {
            float diff = Math.abs(r[0][i] - r[1][i]);
            if (r[2][i] == 0.0F) {
                atWater += diff;
                worst = Math.max(worst, diff);
                nWater++;
            } else if (r[2][i] <= 4.0F) {
                band += diff;
                nBand++;
            } else if (r[2][i] >= 5.0F && r[2][i] <= 10.0F) {
                mid += diff;
                nMid++;
            } else if (r[2][i] >= FineTiles.FADE) {
                away += diff;
                nAway++;
            }
        }
        assertTrue(nWater > 100 && nAway > 100, "water " + nWater + ", away " + nAway);
        System.out.printf("tile %d %d: mean change at water %.3f blocks (worst %.2f), up to 4 blocks off it %.3f, 5 to 10 off %.3f, away from water %.2f blocks%n",
            tileX, tileZ, atWater / nWater, worst, band / nBand, mid / nMid, away / nAway);
        // (measured: 0.03 and 0.65 blocks; without the fade 0.88 and 2.17)
        assertTrue(band / nBand < 0.1, "the first four blocks off the water keep FreeTerraForged's land: " + band / nBand);
        assertTrue(mid / nMid < 1.2, "five to ten blocks off it the stack comes in by half at most: " + mid / nMid);
        assertTrue(atWater / nWater < 0.1, "at the water the land is FreeTerraForged's: " + atWater / nWater);
        assertTrue(worst <= 1.0, "at the water no place is more than a block off FreeTerraForged's: " + worst);
        assertTrue(away / nAway > 0.5, "away from water the stack shapes the land: " + away / nAway);
    }

    @Test
    @DisplayName("A land add-on shapes the tiles after the stack, faded like it; its marks can be read back")
    void landAddon() {
        float lift = 8.0F;
        float[][] without = compare(w23);
        LandAddon raise = land -> tile -> {
            float[] mark = tile.addon();
            Cell[] cells = tile.getBacking();
            for (int i = 0; i < cells.length; i++) {
                cells[i].height += lift * land.unit();
                mark[i] = 1.0F;
            }
        };
        LandAddons.register(raise);
        try {
            int x0 = tileX * 256 + 16, z0 = tileZ * 256 + 16;
            StackFilters stack = new StackFilters(ctx, w23);
            Grid g = new Grid(x0, z0, 224, 0);
            stack.apply(g);
            assertEquals(1.0F, stack.fineTiles().addonAt(x0 + 5, z0 + 5));
            assertTrue(Float.isNaN(stack.fineTiles().addonAt(x0 + 5000, z0)), "a tile not built has no marks");
            for (int i = 0; i < g.cells.length; i++) {
                float d = without[2][i], got = g.cells[i].height / ctx.levels.unit - without[0][i];
                // (land awash is not calmed, lifted out of the water it is: there it may differ by what the calm takes)
                float over = (g.cells[i].height - ctx.levels.water) / ctx.levels.unit - lift;
                assertEquals(lift * FineTiles.fade(Math.min(d, FineTiles.FADE + 2.0F)), got, over < 3.5F ? 1.0F : 0.02F, "at " + i + ", " + d + " from water, " + over + " over the sea");
            }
            stack.fineTiles().clear();
        } finally {
            LandAddons.clearForTests();
        }
    }

    @Test
    @DisplayName("With W23's settings the world's filters are ours, and its tiles go when it closes")
    void attachAndDetach() {
        Terrain.server(w23);
        try {
            Terrain.attach(ctx);
            assertTrue(ctx.filters instanceof StackFilters);
            FineTiles tiles = Terrain.tiles(ctx);
            assertNotNull(tiles);
            tiles.prepare(tileX * 256, tileZ * 256, 0);
            Cell raw = new Cell();
            ctx.lookup.applyCell(raw, tileX * 256 + 100, tileZ * 256 + 100, false, false);
            Cell finished = new Cell();
            finished.copyFrom(raw);
            tiles.finish(finished, tileX * 256 + 100, tileZ * 256 + 100);
            assertEquals(raw.height, finished.preErosionHeight);
            Terrain.detach(ctx);
            Cell after = new Cell();
            after.copyFrom(raw);
            tiles.finish(after, tileX * 256 + 100, tileZ * 256 + 100);
            assertEquals(raw.height, after.height, "a closed world's tiles are gone: nothing is finished");
        } finally {
            Terrain.server(null);
            ctx.filters = new TerrainFilters(ctx);
        }
    }
}
