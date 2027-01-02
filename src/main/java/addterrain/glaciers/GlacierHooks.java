package addterrain.glaciers;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import addterrain.AdditionalTerrain;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Every place the glaciers reach into FreeTerraForged's chunks (called from the Glaciers_* mixins, each through Guard). With the
 * feature off, or in a chunk no glacier reaches, each of these leaves things exactly as they were.
 */
public final class GlacierHooks {
   private static final AtomicInteger TOLD = new AtomicInteger();
   private static final AtomicInteger FILLS = new AtomicInteger();
   private static final String FIND = System.getProperty("additional_terrain.glacierFind");
   private static final BlockState[] STATES = {
      Blocks.AIR.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState(),
      Blocks.BLUE_ICE.defaultBlockState(), Blocks.POWDER_SNOW.defaultBlockState(), Blocks.ICE.defaultBlockState()};

   private GlacierHooks() {
   }

   /** Whether a finished (or raw) cell is FreeTerraForged's own water: a river or lake with its water, or a wetland. */
   public static boolean his(Cell c) {
      return c.terrain != null && (c.terrain.isWetland() || (c.terrain.isRiver() || c.terrain.isLake()) && c.riverWaterLevel > 0.0F);
   }

   /** The top solid block of a filtered cell lies at levels.scale(height) or one under it (measured on the test server, see the first fills' log): taken one under, so water is never laid a block too high. */
   static int offset = Integer.getInteger("additional_terrain.groundOffset", -1);
   static int tileOffset = Integer.getInteger("additional_terrain.tileOffset", -1);
   static final boolean TILES_FOR_LAND = Boolean.getBoolean("additional_terrain.glacierTiles");

   /** The finished land of a world, read from FreeTerraForged's filtered cells (which hold our terrain stack's fine pass where it runs). */
   public static Finished finished(GeneratorContext context, int sea) {
      return new Finished() {
         private Cell cell(int x, int z) {
            Cell[] cells = context.filteredChunkCache.getFilteredChunk(x >> 4, z >> 4);
            return cells[((z & 15) << 4) | (x & 15)];
         }

         @Override
         public int ground(int x, int z) {
            // with our terrain stack the chunks are filled from its tiles (Terrain_CellSamplerCacheMixin), which FreeTerraForged's
            // filtered cells need not hold: read the tile (built here when not built yet; never asked on the server's thread)
            addterrain.stack.FineTiles tiles = TILES_FOR_LAND ? addterrain.stack.Terrain.tiles(context) : null;
            if (tiles != null) {
               return context.levels.scale(tiles.tile(x >> 8, z >> 8).height(x & 255, z & 255)) + tileOffset;
            }
            return context.levels.scale(this.cell(x, z).height) + offset;
         }

         @Override
         public int hisWater(int x, int z) {
            Cell c = this.cell(x, z);
            return his(c) ? Math.max(sea, context.levels.scale(c.riverWaterLevel)) : NONE;
         }

         @Override
         public int seaTop() {
            return sea;
         }
      };
   }

   static BlockState state(byte kind) {
      if (kind > GlacierFill.RUNNING) {
         // running (and falling) water: it flows, and does not freeze
         return Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, Math.min(8, kind - GlacierFill.RUNNING));
      }
      if (kind >= GlacierFill.LAYER) {
         return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, Math.min(8, kind - GlacierFill.LAYER));
      }
      return STATES[kind];
   }

   /**
    * After the noise filled a chunk (NoiseBasedChunkGenerator.doFill, past FreeTerraForged's and Worldgen Accelerator's fast fills):
    * the glaciers' columns, their lakes' and rivers' carving and water, put into the chunk's blocks. FreeTerraForged's own water
    * columns are never touched.
    */
   public static void fill(GeneratorContext context, ChunkAccess chunk) {
      Glaciers glaciers = Glaciers.of(context);
      if (glaciers == null) {
         return;
      }
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
      Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
      Cell[] cells = context.filteredChunkCache.getFilteredChunk(chunk.getPos().x, chunk.getPos().z);
      int n = FILLS.incrementAndGet();
      if (n <= 3) {
         measure(context, chunk, oceanFloor, cells);
      }
      if (FIND != null && n == 48) {
         find(glaciers);
      }
      List<Glacier> near = glaciers.near(x0 - 1, z0 - 1, x0 + 16, z0 + 16);
      if (near.isEmpty()) {
         return;
      }
      if (DEBUG && DEBUGGED.getAndIncrement() < 24) {
         debug(context, chunk, oceanFloor, cells);
      }
      Glacier.Column col = new Glacier.Column();
      float[] scratch = new float[4];
      int[] changed = {0};
      int minY = chunk.getMinBuildHeight(), maxY = chunk.getMaxBuildHeight() - 1;
      GlacierFill.Blocks blocks = (x, y, z, kind) -> {
         if (y < minY || y > maxY) {
            return;
         }
         BlockState state = state(kind);
         LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
         section.setBlockState(x & 15, y & 15, z & 15, state, false);
         oceanFloor.update(x & 15, y, z & 15, state);
         surface.update(x & 15, y, z & 15, state);
         if (kind == GlacierFill.WATER || kind > GlacierFill.RUNNING) {
            chunk.markPosForPostprocessing(new BlockPos(x, y, z));
         }
      };
      Glacier.Column[] cols = new Glacier.Column[256];
      int[] ground = new int[256];
      for (int lz = 0; lz < 16; lz++) {
         for (int lx = 0; lx < 16; lx++) {
            int i = (lz << 4) | lx;
            int x = x0 + lx, z = z0 + lz;
            int g = oceanFloor.getFirstAvailable(lx, lz) - 1;
            ground[i] = g;
            if (his(cells[i])) {
               continue;
            }
            Glacier.Column c = new Glacier.Column();
            c.reset(g);
            boolean any = false;
            for (Glacier gl : near) {
               any |= gl.column(glaciers.land, x, z, g, c, scratch);
            }
            if (any) {
               cols[i] = c;
            }
         }
      }
      int[] holding = ground.clone();
      for (int i = 0; i < 256; i++) {
         if (cols[i] == null && his(cells[i])) {
            holding[i] = Integer.MAX_VALUE;
         }
      }
      // across the chunk's sides: the neighbour's land as laid, sunk or raised as this column's own blocks are against it; held where
      // the neighbour is his water or our lake or river
      int[] edge = new int[256];
      java.util.Arrays.fill(edge, Integer.MAX_VALUE);
      Glacier.Column probe = new Glacier.Column();
      for (int i = 0; i < 256; i++) {
         Glacier.Column c = cols[i];
         int lx = i & 15, lz = i >> 4;
         if (c == null || c.water == Glacier.NONE || lx > 0 && lx < 15 && lz > 0 && lz < 15) {
            continue;
         }
         int x = x0 + lx, z = z0 + lz, shift = ground[i] - glaciers.land.ground(x, z);
         for (int d = 0; d < 4; d++) {
            int nx = lx + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = lz + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (nx >= 0 && nz >= 0 && nx <= 15 && nz <= 15) {
               continue;
            }
            int wx = x0 + nx, wz = z0 + nz;
            if (glaciers.land.hisWater(wx, wz) != Finished.NONE) {
               continue;
            }
            int est = glaciers.land.ground(wx, wz) + shift;
            probe.reset(est);
            boolean any = false;
            for (Glacier gl : near) {
               any |= gl.column(glaciers.land, wx, wz, est, probe, scratch);
            }
            if (any && (probe.water != Glacier.NONE || probe.ice != Glacier.NONE)) {
               continue;
            }
            edge[i] = Math.min(edge[i], any ? probe.ground : est);
         }
      }
      int held = holdWater(cols, holding, edge);
      for (int i = 0; i < 256; i++) {
         if (cols[i] != null) {
            changed[0] += GlacierFill.apply(cols[i], x0 + (i & 15), z0 + (i >> 4), ground[i], blocks);
         }
      }
      if (held > 0 && HELD.getAndIncrement() < 12) {
         AdditionalTerrain.LOG.info("Additional Terrain: glacier water lowered in {} columns of chunk {}: the land there lies lower than the finished land it was laid on", held, chunk.getPos());
      }
      if (changed[0] > 0 && TOLD.getAndIncrement() < 12) {
         AdditionalTerrain.LOG.info("Additional Terrain: glacier blocks in chunk {}: {}", chunk.getPos(), changed[0]);
      }
   }

   private static final AtomicInteger HELD = new AtomicInteger();

   /**
    * The chunk's blocks need not lie as the finished land the lake and river were laid on (other mods carve the land as it is filled):
    * water never stands above the ground beside it here. A column whose water a neighbour in the chunk would not hold (no water or ice
    * of ours there, and its ground lower) has its water lowered to that ground, until every one is held. Returns the columns lowered.
    */
   static int holdWater(Glacier.Column[] cols, int[] ground, int[] edge) {
      int lowered = 0;
      boolean[] did = new boolean[256];
      for (int pass = 0; pass < 24; pass++) {
         boolean change = false;
         for (int i = 0; i < 256; i++) {
            Glacier.Column c = cols[i];
            if (c == null || c.water == Glacier.NONE || c.ice != Glacier.NONE && c.iceFrom <= c.water + 1) {
               continue;
            }
            int lx = i & 15, lz = i >> 4, most = Math.min(c.water, edge[i]);
            for (int d = 0; d < 4; d++) {
               int nx = lx + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = lz + (d == 2 ? 1 : d == 3 ? -1 : 0);
               if (nx < 0 || nz < 0 || nx > 15 || nz > 15) {
                  continue;
               }
               int j = (nz << 4) | nx;
               Glacier.Column n = cols[j];
               if (n == null && ground[j] == Integer.MAX_VALUE) {
                  // FreeTerraForged's own water: it holds ours
                  continue;
               }
               if (n != null && n.ice != Glacier.NONE && n.iceFrom <= c.water) {
                  // ice beside it holds it
                  continue;
               }
               if (n != null && n.water != Glacier.NONE) {
                  // water beside it at a lower level: it would spill over
                  most = Math.min(most, Math.max(n.water, n.ground));
                  continue;
               }
               most = Math.min(most, n != null ? n.ground : ground[j]);
            }
            if (most < c.water) {
               c.water = most <= c.ground ? Glacier.NONE : most;
               change = true;
               if (!did[i]) {
                  did[i] = true;
                  lowered++;
               }
            }
         }
         if (!change) {
            break;
         }
      }
      return lowered;
   }

   private static final boolean DEBUG = Boolean.getBoolean("additional_terrain.glacierDebug");
   private static final AtomicInteger DEBUGGED = new AtomicInteger();

   /** -Dadditional_terrain.glacierDebug=true: which land a glacier chunk's blocks follow (the heightmap, the blocks, the cells, our tiles, the raw land). */
   private static void debug(GeneratorContext context, ChunkAccess chunk, Heightmap oceanFloor, Cell[] cells) {
      StringBuilder b = new StringBuilder();
      for (int k = 0; k < 4; k++) {
         int lx = (k & 1) * 8 + 3, lz = (k >> 1) * 8 + 3;
         int x = chunk.getPos().getMinBlockX() + lx, z = chunk.getPos().getMinBlockZ() + lz;
         int hm = oceanFloor.getFirstAvailable(lx, lz) - 1;
         int top = chunk.getMaxBuildHeight() - 1;
         while (top > chunk.getMinBuildHeight() && (chunk.getBlockState(new BlockPos(x, top, z)).isAir() || !chunk.getBlockState(new BlockPos(x, top, z)).getFluidState().isEmpty())) {
            top--;
         }
         int cell = context.levels.scale(cells[(lz << 4) | lx].height);
         String tile = "-";
         try {
            addterrain.stack.FineTiles tiles = addterrain.stack.Terrain.tiles(context);
            if (tiles != null) {
               tile = String.valueOf(context.levels.scale(tiles.tile(x >> 8, z >> 8).height(x & 255, z & 255)));
            }
         } catch (Throwable t) {
            tile = t.toString();
         }
         Cell raw = new Cell();
         context.heightmap.apply(raw, x, z, false);
         b.append(String.format(java.util.Locale.ROOT, " [%d %d: heightmap %d, blocks %d, cells %d, tile %s, raw %d]", x, z, hm, top, cell, tile, context.levels.scale(raw.height)));
      }
      AdditionalTerrain.LOG.info("Additional Terrain: glacier land in chunk {}:{}", chunk.getPos(), b);
   }

   /** The first chunks: how the top solid block stands against the filtered cell's height (sets OFFSET's sign). */
   private static void measure(GeneratorContext context, ChunkAccess chunk, Heightmap oceanFloor, Cell[] cells) {
      int[] hist = new int[9];
      for (int i = 0; i < 256; i++) {
         int g = oceanFloor.getFirstAvailable(i & 15, i >> 4) - 1;
         int d = g - context.levels.scale(cells[i].height);
         hist[Math.max(0, Math.min(8, d + 4))]++;
      }
      AdditionalTerrain.LOG.info("Additional Terrain: glaciers: top block minus cell height in chunk {} (-4..4): {}", chunk.getPos(), java.util.Arrays.toString(hist));
   }

   /** For finding places to look at (test servers only): -Dadditional_terrain.glacierFind=x:z:squares logs every glacier round (x, z). */
   private static void find(Glaciers glaciers) {
      String[] p = FIND.split(":");
      int cx = Integer.parseInt(p[0]), cz = Integer.parseInt(p[1]), r = Integer.parseInt(p[2]);
      int sx0 = Math.floorDiv(cx, GlacierPlanner.CORE), sz0 = Math.floorDiv(cz, GlacierPlanner.CORE), found = 0;
      long t0 = System.nanoTime();
      for (int sz = sz0 - r; sz <= sz0 + r; sz++) {
         for (int sx = sx0 - r; sx <= sx0 + r; sx++) {
            for (Glacier g : glaciers.square(sx, sz)) {
               g.laid(glaciers.land);
               found++;
               int[] v = g.view();
               AdditionalTerrain.LOG.info("Additional Terrain: glaciers found: {} (look from {} {}; ice middle {} {} y {})", g, v[0], v[1], v[2], v[3], v[4]);
            }
         }
      }
      AdditionalTerrain.LOG.info("Additional Terrain: glaciers found {} in {} squares round {} {} in {} ms; turned down: {}", found, (2 * r + 1) * (2 * r + 1), cx, cz,
         (System.nanoTime() - t0) / 1000000L, GlacierPlanner.whyText());
   }

   /** The height a column is given before its blocks are made (TerraForgedChunkGenerator.getBaseHeight): over the ice its top, in a carved place its new ground or water. */
   public static int baseHeight(GeneratorContext context, int x, int z, int height, boolean fluidCounts) {
      Glaciers glaciers = Glaciers.of(context);
      if (glaciers == null) {
         return height;
      }
      List<Glacier> near = glaciers.near(x, z, x, z, false);
      if (near.isEmpty()) {
         return height;
      }
      // (only glaciers already laid on the land: settling one reads the finished land, which must not be built on the server thread)
      near = near.stream().filter(Glacier::settled).toList();
      if (near.isEmpty()) {
         return height;
      }
      Cell[] cells = context.filteredChunkCache.getFilteredChunk(x >> 4, z >> 4);
      if (his(cells[((z & 15) << 4) | (x & 15)])) {
         return height;
      }
      // (the column's own height as FreeTerraForged gives it: reading the finished land could build a tile on the server's thread)
      int g = height - 1;
      Glacier.Column col = new Glacier.Column();
      col.reset(g);
      boolean any = false;
      float[] scratch = new float[4];
      for (Glacier gl : near) {
         any |= gl.column(glaciers.land, x, z, g, col, scratch);
      }
      if (!any) {
         return height;
      }
      int top = col.ground + 1;
      if (col.water != Glacier.NONE && fluidCounts) {
         top = Math.max(top, col.water + 1);
      }
      if (col.ice != Glacier.NONE) {
         top = Math.max(top, col.ice + 1);
      }
      return top;
   }
}
