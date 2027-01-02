package addterrain.stack;

import addterrain.Feature;
import addterrain.guard.Guard;
import etcodehome.freeterraforged.data.worldgen.preset.settings.WorldSettings;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.filter.BeachDetect;
import etcodehome.freeterraforged.world.worldgen.cell.filter.CliffRelaxation;
import etcodehome.freeterraforged.world.worldgen.cell.filter.Erosion;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;
import etcodehome.freeterraforged.world.worldgen.cell.filter.Steepness;
import etcodehome.freeterraforged.world.worldgen.cell.filter.TerrainFilters;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler;

/**
 * FreeTerraForged's filters with our fine pass in them: a grid of single blocks takes its land from our tiles (FineTiles, which run
 * FreeTerraForged's own cliff relaxation and erosion, steps 1 to 3, ahead of the stack), then FreeTerraForged's steps 4 to 6 as it
 * runs them (beach detection, steepness, submerged inland and continentalness). Zoomed-out preview grids, and any grid where our
 * tiles fail, get FreeTerraForged's own filters alone. Swapped into GeneratorContext.filters (Terrain.attach).
 */
public class StackFilters extends TerrainFilters {
    private final FineTiles tiles;
    private final GeneratorContext context;
    private final BeachDetect beachDetect;
    private final Steepness steepness;
    private final Levels levels;
    private final WorldSettings.ControlPoints controlPoints;

    public StackFilters(GeneratorContext context, FilterSettings settings) {
        this(context, settings, null);
    }

    /** big: the world's big pass, whose types and ranges the fine pass shares (null: settings act as they were made). */
    public StackFilters(GeneratorContext context, FilterSettings settings, BigPass big) {
        super(context);
        this.context = context;
        this.beachDetect = BeachDetect.make(context);
        this.steepness = Steepness.make(1, 10.0F, context.levels);
        this.levels = context.levels;
        this.controlPoints = this.beachDetect.transition();
        this.tiles = new FineTiles(context, settings, big, CliffRelaxation.factory(context, 1).apply(0), Erosion.factory(context).apply(0),
            CliffRelaxation.factory(context, 2).apply(0));
    }

    public FineTiles fineTiles() {
        return this.tiles;
    }

    @Override
    public void apply(FilterGrid grid) {
        if (grid.getCellSpacing() != 1.0F || !Guard.enabled(Feature.TERRAIN)) {
            super.apply(grid);
            return;
        }
        if (Thread.currentThread().getName().startsWith("additional-terrain-strongholds") && !this.tiles.builtFor(grid)) {
            // the strongholds' ring search asks about biomes thousands of blocks off, one place after another: a tile of finished land
            // for each (seconds of work on the cores the world is made with) is never used. FreeTerraForged's own filters answer it,
            // on the land the big pass shaped; by the time anyone comes there that region has long left FTF's cache
            super.apply(grid);
            return;
        }
        long forgets = this.tiles.forgets();
        boolean ftfSquare = grid instanceof etcodehome.freeterraforged.world.worldgen.glacier.Tiles.Grid;
        etcodehome.freeterraforged.world.worldgen.glacier.WCell[] prepared = ftfSquare ? this.prepared(grid) : null;
        try {
            this.tiles.apply(grid);
            if (prepared != null) {
                this.keepPrepared(grid, prepared);
            }
        } catch (Throwable t) {
            // the grid is as it was given (FineTiles.apply changes nothing until every tile is there)
            Guard.switchOff(Feature.TERRAIN, "the terrain stack failed at " + grid.getBlockX() + " " + grid.getBlockZ() + ": " + t);
            super.apply(grid);
            return;
        }
        // FreeTerraForged's waterfalls and glaciers (1.0.0090), where its own filters lay them: after the erosion, before the beaches.
        // The squares it works them out in come through here too and stop at this point, so it plans them on our finished land
        if (grid instanceof etcodehome.freeterraforged.world.worldgen.glacier.Tiles.Grid) {
            return;
        }
        this.tiles().lay(grid);
        // FTF may have finished a glacier while this grid waited for it (lay waits): the tiles copied before lacked its lake and river
        if (this.tiles.forgets() != forgets) {
            this.tiles.apply(grid);
            this.tiles().lay(grid);
        }
        addterrain.ftffix.NoFins.apply(grid, this.levels);
        this.after(grid);
    }

    /**
     * The cells of one of FreeTerraForged's glacier and waterfall squares as it hands them to the filters: it has already carved its
     * glaciers' lakes and meltwater rivers into them and filled the beds of the rivers the ice took the place of (Glaciers.drain).
     */
    private etcodehome.freeterraforged.world.worldgen.glacier.WCell[] prepared(FilterGrid grid) {
        Cell[] cells = grid.getBacking();
        etcodehome.freeterraforged.world.worldgen.glacier.WCell[] out = new etcodehome.freeterraforged.world.worldgen.glacier.WCell[cells.length];
        for (int i = 0; i < cells.length; i++) {
            out[i] = new etcodehome.freeterraforged.world.worldgen.glacier.WCell();
            out[i].copyFrom(cells[i]);
        }
        return out;
    }

    /**
     * Our tile copied over a square erased what FreeTerraForged had carved into it there (the glaciers' lakes and rivers came out small
     * or not at all): every cell it changed from its raw land is put back, moved by as much as our filters moved the land there, so its
     * lakes and rivers lie in our land. Its own passes after (holdBanks, noStrayWater, noBumps) then even them out as they do its own.
     */
    void keepPrepared(FilterGrid grid, etcodehome.freeterraforged.world.worldgen.glacier.WCell[] prepared) {
        Cell[] cells = grid.getBacking();
        int n = grid.getTotalSize(), x0 = grid.getBlockX(), z0 = grid.getBlockZ();
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                int i = z * n + x, wx = x0 + x, wz = z0 + z;
                Cell raw = this.context.rawChunkCache.getRawChunk(wx >> 4, wz >> 4)[(wz & 15) << 4 | wx & 15];
                etcodehome.freeterraforged.world.worldgen.glacier.WCell p = prepared[i];
                // the land without its rivers, which its waterfalls' valley walls go by, moved as our filters moved the land (else the walls
                // were cut to FTF's land: a slot where ours stands higher, wide open where it is lower)
                if (cells[i] instanceof etcodehome.freeterraforged.world.worldgen.glacier.WCell w) {
                    w.uncarved = p.uncarved + (cells[i].height - raw.height);
                }
                if (p.height == raw.height && p.riverWaterLevel == raw.riverWaterLevel && p.terrain == raw.terrain && p.riverMask == raw.riverMask) {
                    continue;
                }
                Cell c = cells[i];
                float moved = c.height - raw.height;
                c.copyFrom(p);
                c.height = p.height + moved;
                if (p.riverWaterLevel > 0.0F) {
                    c.riverWaterLevel = p.riverWaterLevel + moved;
                }
            }
        }
    }

    /** FreeTerraForged's steps 4 to 6 (TerrainFilters.apply after its erosion), as it runs them. */
    void after(FilterGrid grid) {
        int seedX = grid.getBlockX();
        int seedZ = grid.getBlockZ();
        this.beachDetect.apply(grid, seedX, seedZ, 1);
        this.steepness.apply(grid, seedX, seedZ, 1);
        int total = grid.getTotalSize();
        for (int z = 0; z < total; z++) {
            for (int x = 0; x < total; x++) {
                Cell cell = grid.getCellRaw(x, z);
                CellSampler.classifySubmergedInland(cell, this.levels, this.controlPoints);
                cell.continentalness = CellSampler.computeContinentalness(cell, this.levels, this.controlPoints);
            }
        }
    }
}
