package addterrain.arches;

import addterrain.AdditionalTerrain;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Every place the sea arches reach into FreeTerraForged's chunks (called from the SeaArches_* mixins, each through Guard). The
 * headlands themselves are land the big pass made; here only what the sea has worn out of them is carved, and their rock beds laid
 * level from the cliff. With the feature off, or in a chunk no headland reaches, each of these leaves things exactly as they were.
 */
public final class ArchHooks {
   private static final AtomicInteger TOLD = new AtomicInteger();

   private static final AtomicInteger SHUT = new AtomicInteger(), UNDERCUT = new AtomicInteger(), SAND = new AtomicInteger(), BARED = new AtomicInteger(), ROCKS = new AtomicInteger(), SWEPT = new AtomicInteger();
   /** How far from the sea caves are kept from coming out of the land (blocks). */
   static final float SHUT_TO = 150.0F;

   private ArchHooks() {
   }

   /** The blocks of a chunk caves are kept out of (ArchFill.sealed), or null where the sea is far. */
   private static int[][] sealed(GeneratorContext context, ChunkAccess chunk) {
      addterrain.stack.BigPass big = addterrain.stack.BigPass.of(context);
      addterrain.stack.Shore shore = big == null ? null : big.shore();
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      if (shore == null || Math.abs(shore.distance(x0 + 8, z0 + 8)) > SHUT_TO && !isle(big, x0, z0)) {
         // (nor out of the rocks of the dry country)
         return rocks(context, chunk).length > 0 ? ArchFill.sealed(x0, z0, ground(context)) : null;
      }
      if (big.seaCaves() != null) {
         // nor into the caves the sea has worn: its water would stand in the air there (world 59, 104835 64 -732)
         SeaCave[] caves = big.seaCaves().near(x0 - SeaCave.SHELL, z0 - SeaCave.SHELL, x0 + 15 + SeaCave.SHELL, z0 + 15 + SeaCave.SHELL);
         return ArchFill.round(ArchFill.sealed(x0, z0, ground(context)), caves, x0, z0);
      }
      return ArchFill.sealed(x0, z0, ground(context));
   }

   /** Whether an island off the coast reaches into a chunk. */
   private static boolean isle(addterrain.stack.BigPass big, int x0, int z0) {
      return big.isles() != null && big.isles().near(x0, z0, x0 + 15, z0 + 15).length > 0;
   }

   /** Before the game's carvers dig their tunnels and ravines: near the sea the blocks kept whole are marked as dug already. */
   public static void keepCarversOut(GeneratorContext context, ChunkAccess chunk, net.minecraft.world.level.levelgen.GenerationStep.Carving step) {
      if (!(chunk instanceof net.minecraft.world.level.chunk.ProtoChunk proto)) {
         return;
      }
      int[][] sealed = sealed(context, chunk);
      if (sealed == null) {
         return;
      }
      net.minecraft.world.level.chunk.CarvingMask mask = proto.getOrCreateCarvingMask(step);
      for (int i = 0; i < 256; i++) {
         if (sealed[1][i] >= chunk.getMaxBuildHeight()) {
            // its land is not known
            continue;
         }
         int to = Math.min(sealed[1][i] + 2, chunk.getMaxBuildHeight() - 1);
         for (int y = Math.max(chunk.getMinBuildHeight(), sealed[0][i]); y <= to; y++) {
            mask.set(i & 15, y, i >> 4);
         }
      }
   }

   /** The arches and stacks of the dry country that reach into a chunk. */
   static addterrain.rocks.DesertRock[] rocks(GeneratorContext context, ChunkAccess chunk) {
      addterrain.rocks.DesertRocks rocks = addterrain.rocks.DesertRocks.of(context);
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      return rocks == null ? new addterrain.rocks.DesertRock[0] : rocks.near(x0, z0, x0 + 15, z0 + 15);
   }

   /** The headlands that reach into a chunk, none where the world has none. */
   static Headland[] near(GeneratorContext context, ChunkAccess chunk) {
      Headlands arches = SeaArches.of(context);
      if (arches == null) {
         return new Headland[0];
      }
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      return arches.near(x0, z0, x0 + 15, z0 + 15);
   }

   /** The finished land's top block in a column (FreeTerraForged's filtered cells), for judging blocks across a chunk's edge. */
   static ArchFill.Ground ground(GeneratorContext context) {
      return (x, z) -> {
         Cell[] cells = context.filteredChunkCache == null ? null : context.filteredChunkCache.getFilteredChunk(x >> 4, z >> 4);
         if (cells == null || cells.length < 256) {
            // not known on this thread: taken as rock
            return 4096;
         }
         return context.levels.scale(cells[((z & 15) << 4) | (x & 15)].height) - 1;
      };
   }

   /**
    * Once a chunk's surface is built: the openings carved out of the headlands, and thin walls and posts along the
    * coast (sea water under the sea's level). Any air left under the sea's level is taken as rock (land some fill has
    * yet to fill), so an opening there gets its water and nothing takes it for open water.
    */
   public static void fill(GeneratorContext context, ChunkAccess chunk, BlockState rock, BlockState water, int seaLevel) {
      find(context);
      Headland[] near = near(context, chunk);
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      addterrain.stack.CoastCliffs cliffs = big == null ? null : big.cliffCoasts();
      addterrain.rocks.DesertRock[] rocks = rocks(context, chunk);
      if (near.length == 0 && cliffs == null && rocks.length == 0) {
         return;
      }
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      BlockState air = Blocks.AIR.defaultBlockState();
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      ArchFill.Blocks blocks = new ArchFill.Blocks() {
         @Override
         public boolean solid(int x, int y, int z) {
            // air under the sea's level is land not filled yet: the fast fills leave some of it to be filled after this (only its air,
            // never the water), so an opening there is given its water now and nothing takes it for open water
            BlockState state = chunk.getBlockState(at.set(x, y, z));
            return (!state.isAir() || y < seaLevel) && state.getFluidState().isEmpty();
         }

         @Override
         public boolean rock(int x, int y, int z) {
            BlockState state = chunk.getBlockState(at.set(x, y, z));
            return !state.isAir() && state.getFluidState().isEmpty();
         }

         private void set(int x, int y, int z, BlockState state) {
            chunk.setBlockState(at.set(x, y, z), state, false);
         }

         @Override
         public void fill(int x, int y, int z) {
            this.set(x, y, z, rock);
         }

         @Override
         public void open(int x, int y, int z, boolean underSea) {
            this.set(x, y, z, underSea ? water : air);
         }
      };
      ArchFill.Ground ground = ground(context);
      // (rock: before the surface, whose soil and beds are then laid on what was filled)
      int[][] sealed = rock == null ? null : sealed(context, chunk);
      int shut = sealed == null ? 0 : ArchFill.seal(sealed, x0, z0, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight() - 1, blocks);
      if (shut > 0 && SHUT.getAndIncrement() < 6) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: {} blocks of caves shut that would have come out through a cliff by the sea", chunk.getPos(), shut);
      }
      int[] dry = addterrain.rocks.DesertRocks.carve(rocks, x0, z0, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight() - 1, seaLevel, blocks, ground);
      if (dry[0] > 0 && ROCKS.getAndIncrement() < 8) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: {} blocks worn from {}, {} loose", chunk.getPos(), dry[0], rocks[0], dry[1]);
      }
      int[] n = near.length == 0 ? new int[2] : ArchFill.carve(near, x0, z0, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight() - 1, seaLevel, blocks, ground);
      SeaCave[] caves = big == null || big.seaCaves() == null ? new SeaCave[0] : big.seaCaves().near(x0, z0, x0 + 15, z0 + 15);
      int[] u = cliffs == null ? new int[2] : ArchFill.undercut(cliffs, big::cliffAt, near, caves, x0, z0, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight() - 1, seaLevel, blocks, ground);
      if (u[0] > 0 && UNDERCUT.getAndIncrement() < 6) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: {} blocks worn out from under an overhanging cliff, {} loose", chunk.getPos(), u[0], u[1]);
      }
      ArchFill.Opened opened = ArchFill.opened(cliffs, big::cliffAt, near, caves, chunk.getMaxBuildHeight() - 1, seaLevel, ground);
      int[] c = cliffs == null ? new int[3] : ArchFill.coast(x0, z0, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight() - 1, seaLevel, blocks, ground, opened);
      if (rock == null && cliffs != null) {
         ArchFill.Soil soil = new ArchFill.Soil() {
            @Override
            public boolean soil(int x, int y, int z) {
               return ArchHooks.soil(chunk.getBlockState(at.set(x, y, z)));
            }

            @Override
            public void bare(int x, int y, int z) {
               // (what lies under it past what the sea has opened is another: world 59, 97746 78 -3795)
               BlockState state = hostRock(chunk, x, y, z, 0);
               chunk.setBlockState(at.set(x, y, z), state, false);
            }
         };
         int bared = ArchFill.bare(big::cliffAt, x0, z0, seaLevel, blocks, soil, ground, opened) + (near.length == 0 ? 0 : ArchFill.bareHeads(near, x0, z0, seaLevel, blocks, soil, ground));
         if (bared > 0 && BARED.getAndIncrement() < 4) {
            AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: {} blocks of soil on a cliff's face made rock", chunk.getPos(), bared);
         }
      }
      if (n[0] + n[1] + c[0] + c[1] + c[2] > 0 && TOLD.getAndIncrement() < 12) {
         AdditionalTerrain.LOG.info("Additional Terrain: sea arches and cliffs in chunk {}: {} blocks worn from headlands, {} loose; cliff coast {} worn, {} thin, {} loose",
            chunk.getPos(), n[0], n[1], c[0], c[1], c[2]);
      }
   }

   /** Before a chunk is planted, the chunks round it carved: small bits of the coast's rock left in the air go. */
   public static void sweep(GeneratorContext context, net.minecraft.world.level.WorldGenLevel level, ChunkAccess chunk, int seaLevel) {
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      if (big == null || big.shore() == null) {
         return;
      }
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      if (Math.abs(big.shore().distance(x0 + 8, z0 + 8)) > SHUT_TO + 60 && !isle(big, x0, z0)) {
         return;
      }
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      int swept = ArchFill.sweep(x0, z0, seaLevel, new ArchFill.Blocks() {
         @Override
         public boolean solid(int x, int y, int z) {
            BlockState state = level.getBlockState(at.set(x, y, z));
            return !state.isAir() && state.getFluidState().isEmpty();
         }

         @Override
         public boolean keeps(int x, int y, int z) {
            BlockState state = level.getBlockState(at.set(x, y, z));
            return state.is(net.minecraft.tags.BlockTags.LEAVES) || state.is(net.minecraft.tags.BlockTags.LOGS) || state.hasBlockEntity();
         }

         @Override
         public void fill(int x, int y, int z) {
         }

         @Override
         public void open(int x, int y, int z, boolean underSea) {
            level.setBlock(at.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
         }
      }, ground(context));
      if (swept > 0 && SWEPT.getAndIncrement() < 6) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: {} blocks left in the air taken away", chunk.getPos(), swept);
      }
   }

   /** Once a chunk's surface is built: the beaches under the cliffs get their sand (gravel where it is cold). */
   public static void sand(GeneratorContext context, ChunkAccess chunk, int seaLevel) {
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      addterrain.stack.CoastCliffs cliffs = big == null ? null : big.cliffCoasts();
      if (cliffs == null) {
         return;
      }
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), laid = 0;
      Headland[] near = near(context, chunk);
      ArchFill.Ground ground = ground(context);
      // (the beach under what hangs over it, a little past the chunk's edges too)
      SeaCave[] caves = big.seaCaves() == null ? new SeaCave[0] : big.seaCaves().near(x0 - 8, z0 - 8, x0 + 23, z0 + 23);
      ArchFill.Ground beach = BeachSand.shore(ground, ArchFill.floors(cliffs, big::cliffAt, SeaArches.of(context).near(x0 - 8, z0 - 8, x0 + 23, z0 + 23), caves, chunk.getMaxBuildHeight() - 1, seaLevel - 1, ground));
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      BeachSand lies = null;
      ShoreBlend blend = new ShoreBlend(0L, x0, z0, ground, (x, z, y) -> big.ledgeAt(x, z, y - seaLevel + 1));
      for (int z = z0; z < z0 + 16; z++) {
         for (int x = x0; x < x0 + 16; x++) {
            plainSand(big, chunk, at, x, z, seaLevel);
            addterrain.stack.CoastCliffs.Place p = big.cliffAt(x, z);
            int floor, land = ground.top(x, z);
            boolean ledge = land < 4000 && !blend.none() && big.ledgeAt(x, z, land - seaLevel + 1);
            // (rock and sand mixed where the one goes over into the other, low on the shore)
            if (land < 4000 && !blend.none() && (ledge || land <= seaLevel + 1) && (ledge && land > seaLevel + 2 || blend.rock(x, z))) {
               bareRock(chunk, at, x, land, z);
               continue;
            }
            if (p != null && cliffs.sandy(p, x, z)) {
               floor = seaLevel - 1 + (int) Math.round(cliffs.floor(p, x, z));
            } else {
               int top = ground.top(x, z);
               if (top > seaLevel + 13 || top < seaLevel - 7 || !ledge && !big.sandAt(x, z, top - seaLevel + 1, near)) {
                  continue;
               }
               floor = top;
            }
            lies = lies == null ? new BeachSand(x0, z0, beach) : lies;
            int y = floor + 4;
            if (open(chunk.getBlockState(at.set(x, y, z)))) {
               while (y > floor - 5 && open(chunk.getBlockState(at.set(x, y, z)))) {
                  y--;
               }
               if (y > floor - 5 && lies.rock(x, z, floor)) {
                  bareRock(chunk, at, x, y, z);
               } else if (y > floor - 5) {
                  for (int k = lies.slumped(x, z); k > 0; k--, y--) {
                     chunk.setBlockState(at.set(x, y, z), y < seaLevel ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), false);
                  }
                  var biome = chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2);
                  BlockState sand = ShoreSand.beach(biome.value().getBaseTemperature());
                  for (int k = 0; k < 4 && !open(chunk.getBlockState(at.set(x, y - k, z))); k++) {
                     // (nothing hangs in the air: rock lies under the lowest of it)
                     if (!open(chunk.getBlockState(at.set(x, y - k - 1, z)))) {
                        chunk.setBlockState(at.set(x, y - k, z), sand, false);
                        laid++;
                     }
                  }
               }
            }
         }
      }
      if (laid > 0 && SAND.getAndIncrement() < 4) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: a beach under a cliff, {} blocks of sand", chunk.getPos(), laid);
      }
   }

   /** Red sand by the sea lies there as plain sand (ShoreSand). */
   private static void plainSand(addterrain.stack.BigPass big, ChunkAccess chunk, BlockPos.MutableBlockPos at, int x, int z, int seaLevel) {
      int y = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15);
      if (!chunk.getBlockState(at.set(x, y, z)).is(Blocks.RED_SAND)
         || !ShoreSand.plain(0L, x, z, big.shore().distance(x, z), y - seaLevel + 1)) {
         return;
      }
      for (int k = 0; k < 12 && chunk.getBlockState(at.set(x, y - k, z)).is(Blocks.RED_SAND); k++) {
         chunk.setBlockState(at, Blocks.SAND.defaultBlockState(), false);
      }
   }

   /** The rock that stands for a block by a cliff (HostRock): the land's own beds, no ore, nothing that has grown or lain down on it. */
   static BlockState hostRock(ChunkAccess chunk, int x, int y, int z, int up) {
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      return HostRock.at((qx, qy, qz) -> chunk.getBlockState(at.set(qx, qy, qz)), ArchHooks::bed, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ(), x, y, z, up,
         Blocks.STONE.defaultBlockState());
   }

   private static final java.util.concurrent.ConcurrentHashMap<net.minecraft.world.level.block.Block, Boolean> BEDS_OF = new java.util.concurrent.ConcurrentHashMap<>();

   /** Whether a block is the land's own rock. */
   public static boolean rock(BlockState state) {
      return bed(state);
   }

   private static boolean bed(BlockState state) {
      return !open(state) && !soil(state) && BEDS_OF.computeIfAbsent(state.getBlock(), b -> {
         String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath();
         return !name.endsWith("_ore") && !name.contains("coral") && !name.contains("cobble") && !name.contains("moss") && b.defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE);
      });
   }

   /** The rock a shore of other mods' making gets at a place of our coasts: the cliff's own; null elsewhere. */
   @org.jetbrains.annotations.Nullable
   public static BlockState shoreRock(GeneratorContext context, ChunkAccess chunk, int x, int y, int z) {
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      if (big == null || big.shore() == null || Math.abs(big.shore().distance(x, z)) > 80.0F && !big.standsInSea(x, z) || big.rocky(x, z) < 0.3 && !big.standsInSea(x, z)) {
         return null;
      }
      BlockState own = hostRock(chunk, x, y, z, 2), chalk = addterrain.rock.RockHooks.chalkFor(big, x, y, z, own);
      return chalk == null ? own : chalk;
   }

   /** The soil on top of a column made the rock that lies under it. */
   static boolean bareRock(ChunkAccess chunk, BlockPos.MutableBlockPos at, int x, int y, int z) {
      // (the surface may lie a block over what the land was reckoned at: that block of sand stayed on the shelves)
      for (int k = 0; k < 2 && soil(chunk.getBlockState(at.set(x, y + 1, z))); k++) {
         y++;
      }
      if (!soil(chunk.getBlockState(at.set(x, y, z)))) {
         return false;
      }
      BlockPos.MutableBlockPos look = new BlockPos.MutableBlockPos();
      BlockState rock = HostRock.under((qx, qy, qz) -> chunk.getBlockState(look.set(qx, qy, qz)), ArchHooks::bed, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ(), x, y, z,
         Blocks.STONE.defaultBlockState());
      for (int k = 0; k < 5 && soil(chunk.getBlockState(at.set(x, y - k, z))); k++) {
         chunk.setBlockState(at.set(x, y - k, z), rock, false);
      }
      return true;
   }

   private static final java.util.concurrent.ConcurrentHashMap<net.minecraft.world.level.block.Block, Boolean> SOILS = new java.util.concurrent.ConcurrentHashMap<>();

   private static final AtomicInteger DRESSED = new AtomicInteger();

   /** After the sand: the foot of the cliffs dressed (ShoreDress). */
   public static void dress(GeneratorContext context, ChunkAccess chunk, int seaLevel) {
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      addterrain.stack.CoastCliffs cliffs = big == null ? null : big.cliffCoasts();
      if (cliffs == null) {
         return;
      }
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      float d = big.shore().distance(x0 + 8, z0 + 8);
      boolean isle = isle(big, x0, z0);
      if (d < 40.0F && d > -addterrain.stack.SeaFloor.FAR - 16.0F || isle) {
         int[] bed = new SeaBed(chunk, big, ground(context), seaLevel).run();
         if (bed[0] + bed[1] + bed[2] + bed[3] + bed[4] > 0 && BEDS_LAID.getAndIncrement() < 8) {
            AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: the sea's floor: {} places of bare rock, {} blocks of boulders, {} of coral, {} plants, {} of caves", chunk.getPos(), bed[0], bed[1], bed[2], bed[3], bed[4]);
         }
      }
      if ((d > 85.0F || d < -75.0F) && !isle) {
         return;
      }
      SeaCave[] caves = big.seaCaves() == null ? new SeaCave[0] : big.seaCaves().near(x0, z0, x0 + 15, z0 + 15);
      seaRocks(big, context, chunk, seaLevel);
      int[] n = new ShoreDress(chunk, big, cliffs, near(context, chunk), caves, ground(context), seaLevel).run();
      if (n[0] + n[1] + n[2] + n[3] > 0 && DRESSED.getAndIncrement() < 6) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: the shore's foot: {} blocks of beach, {} of rocks, {} wet, {} of pools", chunk.getPos(), n[0], n[1], n[2], n[3]);
      }
   }

   /** The rocks and islands we raised out of the sea: bare but for what SeaRock leaves on them. */
   private static void seaRocks(addterrain.stack.BigPass big, GeneratorContext context, ChunkAccess chunk, int seaLevel) {
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      Headland[] near = null;
      ArchFill.Ground ground = null;
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      for (int i = 0; i < 256; i++) {
         int x = x0 + (i & 15), z = z0 + (i >> 4);
         int top = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15);
         if (top < seaLevel || !big.raisedFromSea(x, z)) {
            continue;
         }
         BlockState on = chunk.getBlockState(at.set(x, top, z));
         if (!soil(on)) {
            continue;
         }
         near = near == null ? near(context, chunk) : near;
         ground = ground == null ? ground(context) : ground;
         if (big.sandAt(x, z, top - seaLevel + 1, near)) {
            continue;
         }
         switch (SeaRock.on(top - seaLevel + 1, SeaRock.drop(ground, x, z, ground.top(x, z)), grassy(on), big.broadIsle(x, z))) {
            case ROCK -> bareRock(chunk, at, x, top, z);
            case SAND -> {
               for (int k = 0; k < 4 && soil(chunk.getBlockState(at.set(x, top - k, z))); k++) {
                  chunk.setBlockState(at, Blocks.SAND.defaultBlockState(), false);
               }
            }
            case KEEP -> {
            }
         }
      }
   }

   /** How far past a planted chunk its patches are looked for (blocks). */
   private static final int SPILL = 8;

   /**
    * Once a chunk is planted: the mud, earth, red sand and moss its biome has laid in patches on the bare rock of the coast, and on the
    * beaches, go again. Some blocks past its edges too, as far as its patches reach into the chunks beside it.
    */
   public static void tidy(GeneratorContext context, net.minecraft.world.level.WorldGenLevel level, ChunkAccess chunk, int seaLevel) {
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      if (big == null || big.shore() == null) {
         return;
      }
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      if (Math.abs(big.shore().distance(x0 + 8, z0 + 8)) > 60.0F && !isle(big, x0, z0)) {
         return;
      }
      ArchFill.Ground ground = ground(context);
      Headland[] near = null;
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      int cleaned = 0;
      for (int z = z0 - SPILL; z < z0 + 16 + SPILL; z++) {
         for (int x = x0 - SPILL; x < x0 + 16 + SPILL; x++) {
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
            if (top < seaLevel - 2 || top > seaLevel + 90 || !SeaRock.muddy(name(level.getBlockState(at.set(x, top, z))))) {
               continue;
            }
            int over = top - seaLevel + 1;
            near = near == null ? near(context, chunk) : near;
            SeaRock.Cover lay;
            if (over <= 5 && big.sandAt(x, z, over, near)) {
               lay = SeaRock.Cover.SAND;
            } else if (big.raisedFromSea(x, z)) {
               lay = SeaRock.on(Math.max(1, over), SeaRock.drop(ground, x, z, ground.top(x, z)), false, big.broadIsle(x, z));
            } else if (over <= ShoreFeet.HIGH && (big.ledgeAt(x, z, over) || ShoreFeet.at(level, at.set(x, top, z)))) {
               lay = big.ledgeAt(x, z, over) ? SeaRock.Cover.ROCK : SeaRock.Cover.SAND;
            } else if (big.strip(x, z, over) > 0) {
               // (a rim of mud ran between the rocks and the beach: world 68, 95616 -2008)
               lay = big.strip(x, z, over) == 2 || level.getBlockState(at.set(x, top - 1, z)).is(Blocks.SAND) ? SeaRock.Cover.SAND : SeaRock.Cover.ROCK;
            } else {
               continue;
            }
            cleaned += lay(level, x, top, z, lay) ? 1 : 0;
         }
      }
      if (cleaned > 0 && TIDIED.getAndIncrement() < 4) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {}: {} spots of mud and earth off the coast's rock and sand", chunk.getPos(), cleaned);
      }
   }

   private static final AtomicInteger BEDS_LAID = new AtomicInteger();
   private static final AtomicInteger TIDIED = new AtomicInteger();

   private static String name(BlockState state) {
      return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
   }

   /** Lays rock or sand in place of the mud at the top of a column; what grew on it goes, but for trees. */
   private static boolean lay(net.minecraft.world.level.WorldGenLevel level, int x, int top, int z, SeaRock.Cover with) {
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), look = new BlockPos.MutableBlockPos();
      BlockState over = level.getBlockState(at.set(x, top + 1, z));
      if (over.is(net.minecraft.tags.BlockTags.LOGS) || with == SeaRock.Cover.KEEP) {
         return false;
      }
      BlockState rock = with == SeaRock.Cover.SAND ? Blocks.SAND.defaultBlockState()
         : HostRock.under((qx, qy, qz) -> level.getBlockState(look.set(qx, qy, qz)), ArchHooks::bed, x & ~15, z & ~15, x, top, z, Blocks.STONE.defaultBlockState());
      if (with == SeaRock.Cover.ROCK && !over.isAir() && over.getFluidState().isEmpty()) {
         level.setBlock(at.set(x, top + 1, z), Blocks.AIR.defaultBlockState(), 2);
         if (!level.getBlockState(at.set(x, top + 2, z)).isAir() && level.getBlockState(at).canBeReplaced()) {
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
         }
      }
      for (int k = 0; k < 4 && SeaRock.muddy(name(level.getBlockState(at.set(x, top - k, z)))); k++) {
         level.setBlock(at, rock, 2);
      }
      return true;
   }

   private static boolean grassy(BlockState state) {
      return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)
         || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("grass");
   }

   /** Whether a block is the bare rock of one of those: a biome's patches of mud and moss end at it. */
   public static boolean seaRock(net.minecraft.world.level.WorldGenLevel level, BlockPos at) {
      if (at.getY() < level.getSeaLevel() || !((Object) level.getLevel().getChunkSource().randomState() instanceof etcodehome.freeterraforged.world.worldgen.FTFRandomState ftf)) {
         return false;
      }
      GeneratorContext context = ftf.generatorContext();
      addterrain.stack.BigPass big = context == null || SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      return big != null && big.raisedFromSea(at.getX(), at.getZ());
   }

   /** Whether a place is open to the coast: near the shore and not far under the sea. */
   public static boolean bySea(net.minecraft.world.level.WorldGenLevel level, BlockPos at) {
      if (at.getY() < level.getSeaLevel() - 14 || !((Object) level.getLevel().getChunkSource().randomState() instanceof etcodehome.freeterraforged.world.worldgen.FTFRandomState ftf)) {
         return false;
      }
      GeneratorContext context = ftf.generatorContext();
      addterrain.stack.BigPass big = context == null || SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      return big != null && big.shore() != null && (Math.abs(big.shore().distance(at.getX(), at.getZ())) < 100.0F || big.standsInSea(at.getX(), at.getZ()));
   }

   /** Whether a block is soil: earth, sand, gravel, clay and other mods' kinds of them. */
   static boolean soil(BlockState state) {
      return SOILS.computeIfAbsent(state.getBlock(), b -> {
         BlockState s = b.defaultBlockState();
         if (s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(net.minecraft.tags.BlockTags.SAND)) {
            return true;
         }
         String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath();
         return !name.contains("brick") && !name.contains("stone") && (name.contains("gravel") || name.contains("clay") || name.contains("kaolin") || name.contains("soil")
            || name.contains("mud") || name.contains("dirt") || name.contains("silt"));
      });
   }

   private static boolean open(BlockState state) {
      return state.isAir() || !state.getFluidState().isEmpty();
   }

   private static final String FIND = System.getProperty("additional_terrain.archFind");
   private static final AtomicInteger FILLS = new AtomicInteger();

   /**
    * For finding places to look at (test servers only): with -Dadditional_terrain.archFind=x:z:squares, once the world has filled
    * some chunks, every headland in the squares round (x, z) is logged, with a place on the water to look at it from. Nothing else
    * is changed.
    */
   private static void find(GeneratorContext context) {
      if (FIND == null || FILLS.incrementAndGet() != 64) {
         return;
      }
      Headlands arches = SeaArches.of(context);
      if (arches == null) {
         return;
      }
      String[] p = FIND.split(":");
      int cx = Integer.parseInt(p[0]), cz = Integer.parseInt(p[1]), r = Integer.parseInt(p[2]);
      int gx0 = Math.floorDiv(cx, SeaArches.GRID), gz0 = Math.floorDiv(cz, SeaArches.GRID), groups = 0;
      java.util.Map<Headland.Kind, Integer> kinds = new java.util.EnumMap<>(Headland.Kind.class);
      for (int gz = gz0 - r; gz <= gz0 + r; gz++) {
         for (int gx = gx0 - r; gx <= gx0 + r; gx++) {
            for (Headland h : arches.square(gx, gz)) {
               groups++;
               kinds.merge(h.kind, 1, Integer::sum);
               int[] a = h.lookFrom(1, 34.0), b = h.lookFrom(-1, 34.0);
               AdditionalTerrain.LOG.info("Additional Terrain: sea arches found: {}; look from {} {} or {} {}", h, a[0], a[1], b[0], b[1]);
            }
         }
      }
      AdditionalTerrain.LOG.info("Additional Terrain: sea arches found {} headlands {} in {} squares round {} {}; turned down: {}", groups, kinds,
         (2 * r + 1) * (2 * r + 1), cx, cz, Headlands.WHY);
   }

   /** The chunk whose surface is being built on this thread, and per column the height its rock beds are laid from (0: its own). */
   private record Beds(ChunkAccess chunk, int[] top) {
   }

   private static final ThreadLocal<Beds> BEDS = new ThreadLocal<>();

   /**
    * Before a chunk's surface: over a headland out past its root its beds are laid as on the cliff it leaves (the land's height at
    * its root), so they run level from the cliff out into it instead of following its falling top.
    */
   public static void bedsStart(GeneratorContext context, ChunkAccess chunk) {
      int[] top = addterrain.rocks.DesertRocks.bedTops(rocks(context, chunk), bedTops(near(context, chunk), chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ()),
         chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());
      top = shoreBeds(context, chunk, top);
      if (top != null) {
         BEDS.set(new Beds(chunk, top));
      }
   }

   /** The same for the low rock of the shores, tide pools and ledges: it is worn out of the land behind it and has that land's beds. */
   private static int[] shoreBeds(GeneratorContext context, ChunkAccess chunk, int[] top) {
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      if (big == null || big.shore() == null) {
         return top;
      }
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), water = SeaArches.of(context).seaY() + 1;
      if (Math.abs(big.shore().distance(x0 + 8, z0 + 8)) > 110.0F) {
         return top;
      }
      ArchFill.Ground ground = ground(context);
      for (int i = 0; i < 256; i++) {
         int x = x0 + (i & 15), z = z0 + (i >> 4), from = big.bedsFrom(x, z, ground.top(x, z) - water + 1);
         if (from > 0) {
            top = top == null ? new int[256] : top;
            top[i] = Math.max(top[i], water + from);
         }
      }
      return top;
   }

   public static void bedsEnd() {
      BEDS.remove();
   }

   /** Per column of a chunk, the height its beds are laid from over a headland (0 elsewhere), or null where none stands. */
   static int[] bedTops(Headland[] near, int x0, int z0) {
      int[] top = null;
      for (Headland h : near) {
         int from = h.seaY + 1 + Math.round(h.rootHeight);
         for (int z = Math.max(z0, h.minZ); z <= Math.min(z0 + 15, h.maxZ); z++) {
            for (int x = Math.max(x0, h.minX); x <= Math.min(x0 + 15, h.maxX); x++) {
               if (h.behindRoot(x, z) || h.height(x, z) < 1.0) {
                  continue;
               }
               if (top == null) {
                  top = new int[256];
               }
               int i = (z - z0) * 16 + (x - x0);
               top[i] = Math.max(top[i], from);
            }
         }
      }
      return top;
   }

   /** The height FreeTerraForged lays a column's beds from (StrataRule): over a headland, the cliff's it leaves, if higher. */
   public static int bedHeight(ChunkAccess chunk, int localX, int localZ, int height) {
      Beds beds = BEDS.get();
      if (beds == null || beds.chunk() != chunk) {
         return height;
      }
      return Math.max(height, beds.top()[((localZ & 15) << 4) | (localX & 15)]);
   }
}
