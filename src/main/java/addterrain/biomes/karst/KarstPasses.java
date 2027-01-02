package addterrain.biomes.karst;

import java.util.Arrays;

import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap.Types;

import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import addterrain.stack.FineTiles;
import addterrain.stack.Terrain;
import org.jetbrains.annotations.Nullable;

/** The karst's own work on a chunk's blocks: early, the cuts into the rock; late, moss, vines, water, plants and bare faces. */
public final class KarstPasses {
   /** The karst country from which the rock is limestone and ledges stay green: wherever a tower can rise. */
   static final float ROCK = 0.05F;

   private KarstPasses() {
   }

   /** How far each column of a chunk is karst (Karst's marks), or null where the chunk has none. */
   @Nullable
   static float[] marks(GeneratorContext ctx, int chunkX, int chunkZ) {
      FineTiles tiles = KarstAddon.on() ? Terrain.tiles(ctx) : null;
      if (tiles == null) {
         return null;
      }
      int bx = chunkX << 4, bz = chunkZ << 4;
      tiles.prepare(bx, bz, 0);
      float[] out = null;
      for (int i = 0; i < 256; i++) {
         float m = tiles.addonAt(bx + (i & 15), bz + (i >> 4));
         if (m > 0.0F) {
            if (out == null) {
               out = new float[256];
            }
            out[i] = m;
         }
      }
      return out;
   }

   /**
    * Limestone wherever the land is karst, laid once a chunk's surface is: every rock block from the ground down to a little under the
    * sea, in beds (KarstAddon.limestone). Soil, sand, water and ores stay.
    */
   public static void rock(ChunkAccess chunk, GeneratorContext ctx, int sea) {
      ChunkPos cp = chunk.getPos();
      float[] mark = marks(ctx, cp.x, cp.z);
      if (mark == null) {
         return;
      }
      long stackSeed = (int)ctx.seed.root() * 31 + 977;
      int bx = cp.getMinBlockX(), bz = cp.getMinBlockZ();
      MutableBlockPos at = new MutableBlockPos();
      for (int i = 0; i < 256; i++) {
         if (mark[i] < ROCK) {
            continue;
         }
         int x = bx + (i & 15), z = bz + (i >> 4);
         for (int y = chunk.getHeight(Types.OCEAN_FLOOR_WG, i & 15, i >> 4); y >= sea - 24; y--) {
            BlockState s = chunk.getBlockState(at.set(x, y, z));
            if (KarstFlora.rock(s) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT)) {
               chunk.setBlockState(at, KarstAddon.limestone(x, z, Math.floorDiv(y, 3), stackSeed), false);
            }
         }
      }
   }

   public static void early(WorldGenLevel level, ChunkAccess chunk, GeneratorContext ctx) {
      ChunkPos cp = chunk.getPos();
      float[] mark = marks(ctx, cp.x, cp.z);
      if (mark == null) {
         return;
      }
      int[] notchTop = null;
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            if (mark[z * 16 + x] >= 0.8F) {
               if (notchTop == null) {
                  notchTop = new int[256];
                  Arrays.fill(notchTop, Integer.MIN_VALUE);
               }
               notchTop[z * 16 + x] = chunk.getHeight(Types.WORLD_SURFACE_WG, x, z);
            }
         }
      }
      if (notchTop != null) {
         int sea = level.getSeaLevel();
         KarstFlora.sea(chunk, ctx, sea);
         notches(chunk, notchTop, sea);
      }
   }

   /**
    * The karst finish, run once a chunk's decoration is otherwise done: moss and vines on the towers, then KarstFlora
    * (stream water, summit pockets, falls, trees, bushes, rocks, and the clearing away of any vine left hanging on
    * nothing). Nothing here can then be stranded by a later cut.
    */
   public static void late(WorldGenLevel level, ChunkAccess chunk, GeneratorContext ctx) {
      ChunkPos cp = chunk.getPos();
      float[] tc = marks(ctx, cp.x, cp.z);
      if (tc == null) {
         return;
      }
      int sea = level.getSeaLevel();
      int[] greenTop = null;
      boolean karstNear = false;
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            float cell = tc[z * 16 + x];
            karstNear |= cell >= 0.05F;
            if (cell < ROCK) {
               continue;
            }
            int surfaceY = KarstFlora.ground(chunk, x, z);
            if (cell >= 0.8F || surfaceY >= sea + 15) {
               if (greenTop == null) {
                  greenTop = new int[256];
                  Arrays.fill(greenTop, Integer.MIN_VALUE);
               }
               greenTop[z * 16 + x] = surfaceY;
            }
         }
      }
      if (greenTop != null) {
         overgrow(chunk, greenTop);
      }
      KarstFlora.place(level, chunk, ctx, sea);
      bareFaces(chunk, tc, sea);
      // and last of all, nothing left floating, whoever put it there: where there is karst here or next door (where
      // streams are cut through towers); elsewhere the ground is not cut from under what grows on it, and the pass
      // costs a great deal of reading
      for (int dz = -1; dz <= 1 && !karstNear; dz++) {
         for (int dx = -1; dx <= 1 && !karstNear; dx++) {
            if (dx == 0 && dz == 0) {
               continue;
            }
            float[] near = marks(ctx, cp.x + dx, cp.z + dz);
            if (near == null) {
               continue;
            }
            for (int k = 0; k < 16 && !karstNear; k += 5) {
               for (int j = 0; j < 16 && !karstNear; j += 5) {
                  karstNear = near[j * 16 + k] >= 0.05F;
               }
            }
         }
      }
      if (karstNear) {
         KarstFlora.unsupported(level, chunk);
      }
      mossPlants(chunk, tc);
      shelves(chunk, tc);
   }

   /** A block of another mod (or a backport) by its id, or null where the game has none. */
   static Block block(String id) {
      return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElse(null);
   }


   /**
    * Plants on bare moss: the moss is laid after the biome's own plants have been placed, so none of them ever stand on
    * it. Grass and ferns mostly, in drifts, with moss carpet, large ferns, bushes, red shrubs and firefly bushes among
    * them.
    */
   static void mossPlants(ChunkAccess chunk, float[] tc) {
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      MutableBlockPos at = new MutableBlockPos();
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            if (tc[z * 16 + x] < ROCK) {
               continue;
            }
            int wx = bx + x, wz = bz + z, y = KarstFlora.ground(chunk, x, z);
            if (!chunk.getBlockState(at.set(wx, y, wz)).is(Blocks.MOSS_BLOCK) || !chunk.getBlockState(at.set(wx, y + 1, wz)).isAir()) {
               continue;
            }
            float drift = smooth(wx * 2 + 400, wz * 2 - 90);
            if (cellHash(wx * 41 + 3, wz * 23 - 9) >= (0.2F + 0.6F * drift)) {
               continue;
            }
            float pick = cellHash(wx * 19 - 5, wz * 37 + 11);
            Block plant = pick < 0.40F ? Blocks.SHORT_GRASS : pick < 0.60F ? Blocks.FERN : pick < 0.68F ? Blocks.MOSS_CARPET
               : pick < 0.74F ? Blocks.LARGE_FERN : pick < 0.79F ? block("minecraft:bush") : pick < 0.84F ? block("minecraft:red_shrub") : pick < 0.90F ? Blocks.AZALEA
               : pick < 0.94F ? Blocks.FLOWERING_AZALEA : pick < 0.98F ? Blocks.NETHER_SPROUTS : block("minecraft:firefly_bush");
            if (plant == null) {
               plant = Blocks.FERN;
            }
            if (plant == Blocks.LARGE_FERN) {
               if (!chunk.getBlockState(at.set(wx, y + 2, wz)).isAir()) {
                  continue;
               }
               chunk.setBlockState(at, plant.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), false);
            }
            chunk.setBlockState(at.set(wx, y + 1, wz), plant.defaultBlockState(), false);
         }
      }
   }

   /** The chance, per trunk block 2 to 9 above the ground, of a shelf mushroom on it. */
   static final float SHELVES = 0.02F;

   /** Shelf mushrooms (the backported minecraft:shelf_mushroom), now and then, on the sides of trunks in karst. */
   static void shelves(ChunkAccess chunk, float[] tc) {
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      Block fungus = block("minecraft:shelf_mushroom");
      if (fungus == null || !fungus.defaultBlockState().hasProperty(HorizontalDirectionalBlock.FACING)) {
         return;
      }
      Direction[] sides = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
      MutableBlockPos at = new MutableBlockPos();
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            if (tc[z * 16 + x] < ROCK) {
               continue;
            }
            int ground = KarstFlora.ground(chunk, x, z);
            int wx = bx + x, wz = bz + z;
            for (int y = ground + 2; y <= ground + 9; y++) {
               at.set(wx, y, wz);
               if (!chunk.getBlockState(at).is(BlockTags.LOGS)) {
                  continue;
               }
               if (cellHash(wx * 31 + y * 7, wz * 17 - y * 13) >= SHELVES) {
                  continue;
               }
               int side = (int)(cellHash(wx * 5 - y, wz * 3 + y) * 3.999F);
               int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0), nz = z + (side == 2 ? 1 : side == 3 ? -1 : 0);
               if (nx < 0 || nz < 0 || nx > 15 || nz > 15) {
                  continue;
               }
               at.set(bx + nx, y, bz + nz);
               if (chunk.getBlockState(at).isAir()) {
                  // it faces away from the trunk it grows on; some full grown, some young
                  BlockState shelf = fungus.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, sides[side]);
                  if (shelf.hasProperty(BlockStateProperties.AGE_1)) {
                     shelf = shelf.setValue(BlockStateProperties.AGE_1, cellHash(wx + y, wz - y) < 0.6F ? 1 : 0);
                  }
                  chunk.setBlockState(at, shelf, false);
               }
               break;
            }
         }
      }
   }

   /**
    * Notches at the foot of karst towers, as Ha Long's and Guilin's have: where a wall meets the water the sea
    * dissolves its foot back (from just under the water), and where it meets the plain, the wet ground does (foot
    * caves). A tower column within a few blocks of open ground or water at least eight blocks below it is hollowed two
    * to five blocks up from that level, deepest at the wall's face, with the rock above left hanging; where a fin is
    * thin enough the notches from its two sides meet and leave an arch. Which columns are cut is decided from the
    * chunk as it stands before any is, and only inside the chunk.
    */
   private static void notches(ChunkAccess chunk, int[] towerTop, int seaLevel) {
      int water = seaLevel - 1;
      MutableBlockPos at = new MutableBlockPos();
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      // the solid ground of every column, as the chunk stands before any notch is cut (cutting one must not make the next)
      int[] floor = new int[256];
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            floor[z * 16 + x] = chunk.getHeight(Types.OCEAN_FLOOR_WG, x, z);
         }
      }
      int[] from = new int[256], to = new int[256];
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int i = z * 16 + x;
            from[i] = Integer.MAX_VALUE;
            if (towerTop[i] == Integer.MIN_VALUE) {
               continue;
            }
            // the nearest open ground beside the tower (not tower itself) at least eight blocks below this column
            int near = 99, floorY = Integer.MAX_VALUE;
            for (int dz = -4; dz <= 4; dz++) {
               for (int dx = -4; dx <= 4; dx++) {
                  int nx = x + dx, nz = z + dz;
                  if (nx < 0 || nz < 0 || nx > 15 || nz > 15) {
                     continue;
                  }
                  int j = nz * 16 + nx;
                  if (towerTop[j] != Integer.MIN_VALUE || floor[j] > floor[i] - 8) {
                     continue;
                  }
                  int d = Math.max(Math.abs(dx), Math.abs(dz));
                  if (d < near || (d == near && floor[j] < floorY)) {
                     near = d;
                     floorY = floor[j];
                  }
               }
            }
            // how far the notch reaches into the wall and how tall it is vary along the foot; where a fin is thin
            // enough, the notches from its two sides meet and it stands as an arch
            int depth = 1 + (int)(smooth((bx + x) * 2, (bz + z) * 2) * 3.99F);
            if (near > depth) {
               continue;
            }
            boolean wet = floorY < water;
            int bottom = wet ? water - 1 : floorY + 1;
            int top = (wet ? water : floorY) + 2 + (int)(smooth(bx + x + 311, bz + z - 177) * 3.99F) - (near - 1);
            // always a roof of rock over it
            top = Math.min(top, floor[i] - 4);
            if (top >= bottom) {
               from[i] = bottom;
               to[i] = top;
            }
         }
      }
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int i = z * 16 + x;
            for (int y = from[i]; y <= to[i]; y++) {
               at.set(bx + x, y, bz + z);
               if (!chunk.getBlockState(at).isAir()) {
                  chunk.setBlockState(at, y <= water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), false);
               }
            }
         }
      }
   }

   /**
    * Where the bare pattern lies below this, cliffs and tower walls are bare rock: 0.42 is about a
    * third of karst country (0.35 a fifth, 0.45 two fifths, 0 none; measured over 8,000 blocks square).
    */
   static final float BARE = 0.42F;

   /**
    * Bare faces: in broad patches (about a third of karst country, whole walls and towers at a time), the steep columns are
    * left sheer rock: leaves, vines, moss, the trees and plants on their ledges are taken off, and green ground on a
    * ledge goes back to the rock under it. Flat tops and valley floors keep their green, so a bare wall still rises from
    * forest. Run after everything that grows there (Still Life's trees, our flora), before the unanchored is cleared.
    */
   static void bareFaces(ChunkAccess chunk, float[] tc, int sea) {
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      boolean[] bare = new boolean[256];
      boolean any = false;
      for (int i = 0; i < 256; i++) {
         int wx = bx + (i & 15), wz = bz + (i >> 4);
         // a coarse pattern, smooth over about 90 blocks, so walls and towers are bare or green as a whole
         float p = 0.65F * smooth(wx / 6 + 911, wz / 6 - 377) + 0.35F * smooth(wx / 2 - 53, wz / 2 + 211);
         bare[i] = tc[i] >= ROCK && p < BARE;
         any |= bare[i];
      }
      if (!any) {
         return;
      }
      int[] top = new int[256];
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            top[z * 16 + x] = KarstFlora.ground(chunk, x, z);
         }
      }
      MutableBlockPos at = new MutableBlockPos();
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int i = z * 16 + x;
            if (!bare[i]) {
               continue;
            }
            // steep: the ground two blocks away on some side is 5 or more lower or higher (a wall, a ledge on a wall)
            int y = top[i], relief = 0;
            for (int d = 0; d < 4; d++) {
               int nx = x + (d == 0 ? 2 : d == 1 ? -2 : 0), nz = z + (d == 2 ? 2 : d == 3 ? -2 : 0);
               if (nx >= 0 && nz >= 0 && nx < 16 && nz < 16) {
                  relief = Math.max(relief, Math.abs(top[nz * 16 + nx] - y));
               }
            }
            if (relief < 5 || y < sea) {
               continue;
            }
            // the column above the ground: plants, leaves, vines, logs off
            int high = chunk.getHeight(Types.WORLD_SURFACE_WG, x, z);
            for (int yy = high; yy > y; yy--) {
               at.set(bx + x, yy, bz + z);
               BlockState s = chunk.getBlockState(at);
               if (s.isAir() || s.getFluidState().is(FluidTags.WATER)) {
                  continue;
               }
               if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.VINE)
                  || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.GLOW_LICHEN) || s.canBeReplaced() || s.is(BlockTags.FLOWERS)
                  || s.is(Blocks.BAMBOO) || s.is(Blocks.AZALEA) || s.is(Blocks.FLOWERING_AZALEA) || s.is(Blocks.SWEET_BERRY_BUSH)) {
                  chunk.setBlockState(at, Blocks.AIR.defaultBlockState(), false);
               }
            }
            // vines anywhere down the wall face of this column (they hang in the air beside lower ground)
            for (int yy = y; yy >= Math.max(sea, y - 120); yy--) {
               at.set(bx + x, yy, bz + z);
               BlockState s = chunk.getBlockState(at);
               if (s.is(Blocks.VINE) || s.is(Blocks.GLOW_LICHEN) || s.is(BlockTags.LEAVES)) {
                  chunk.setBlockState(at, Blocks.AIR.defaultBlockState(), false);
               }
            }
            // green ground on the ledge goes back to the rock beneath it
            at.set(bx + x, y, bz + z);
            BlockState g = chunk.getBlockState(at);
            if (g.is(Blocks.MOSS_BLOCK) || g.is(Blocks.GRASS_BLOCK) || g.is(Blocks.PODZOL) || g.is(Blocks.DIRT) || g.is(Blocks.COARSE_DIRT) || g.is(Blocks.ROOTED_DIRT)) {
               BlockState rock = null;
               for (int down = 1; down <= 6 && rock == null; down++) {
                  at.set(bx + x, y - down, bz + z);
                  BlockState b = chunk.getBlockState(at);
                  if (KarstFlora.rock(b)) {
                     rock = b;
                  }
               }
               at.set(bx + x, y, bz + z);
               chunk.setBlockState(at, rock != null ? rock : Blocks.STONE.defaultBlockState(), false);
            }
         }
      }
   }

   static void overgrow(ChunkAccess chunk, int[] towerTop) {
      MutableBlockPos at = new MutableBlockPos();
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      int[] top = new int[256];
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            top[z * 16 + x] = KarstFlora.ground(chunk, x, z);
         }
      }
      BlockState moss = Blocks.MOSS_BLOCK.defaultBlockState();
      BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
      BlockState bush = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
      BlockState azalea = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
      Direction[] sides = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int i = z * 16 + x;
            if (towerTop[i] == Integer.MIN_VALUE) {
               continue;
            }
            int wx = bx + x, wz = bz + z, y = top[i];
            at.set(wx, y, wz);
            BlockState here = chunk.getBlockState(at);
            float patch = smooth(wx * 3 + 101, wz * 3 - 57);
            float speck = cellHash(wx * 13 + 7, wz * 29 - 3);
            boolean green = false;
            if (here.is(Blocks.PACKED_MUD) || here.is(Blocks.COARSE_DIRT) || here.is(Blocks.SAND) || here.is(Blocks.RED_SAND) || here.is(Blocks.DIRT)) {
               chunk.setBlockState(at, patch < 0.45F ? moss : grass, false);
               green = true;
            } else if (KarstFlora.rock(here) && patch < 0.45F) {
               chunk.setBlockState(at, moss, false);
               green = true;
            } else if (here.is(Blocks.GRASS_BLOCK) || here.is(Blocks.MOSS_BLOCK)) {
               green = true;
            }
            // a bush on a ledge now and then
            if (green && speck < 0.04F) {
               at.set(wx, y + 1, wz);
               if (chunk.getBlockState(at).isAir()) {
                  chunk.setBlockState(at, speck < 0.017F ? azalea : bush, false);
               }
            }
            // vines down the walls beside this column, in strands
            for (Direction side : sides) {
               int nx = x + side.getStepX(), nz = z + side.getStepZ();
               if (nx < 0 || nz < 0 || nx > 15 || nz > 15 || top[nz * 16 + nx] > y - 3) {
                  continue;
               }
               float strand = cellHash(wx * 7 + side.ordinal() * 31, wz * 11 - side.ordinal() * 17);
               if (strand > 0.15F) {
                  continue;
               }
               int length = 3 + (int)(cellHash(wx + side.ordinal(), wz * 5) * 9.99F);
               BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(side.getOpposite()), true);
               int bottom = Math.max(top[nz * 16 + nx] + 1, y - length);
               for (int vy = y; vy >= bottom; vy--) {
                  at.set(bx + nx, vy, bz + nz);
                  if (!chunk.getBlockState(at).isAir()) {
                     break;
                  }
                  // only down rock that is there: under an overhang the strand ends at the lip
                  at.set(bx + x, vy, bz + z);
                  if (!chunk.getBlockState(at).isSolid()) {
                     break;
                  }
                  at.set(bx + nx, vy, bz + nz);
                  chunk.setBlockState(at, vine, false);
               }
            }
         }
      }
   }

   /** Smooth noise 0..1 over about 10 blocks, turned off the block grid. */
   private static float smooth(int bx, int bz) {
      float x = (bx * 0.8090F - bz * 0.5878F) / 10.0F;
      float z = (bx * 0.5878F + bz * 0.8090F) / 10.0F;
      int x0 = (int)Math.floor(x);
      int z0 = (int)Math.floor(z);
      float fx = x - x0;
      float fz = z - z0;
      fx = fx * fx * (3.0F - 2.0F * fx);
      fz = fz * fz * (3.0F - 2.0F * fz);
      float a = cellHash(x0, z0);
      float b = cellHash(x0 + 1, z0);
      float c = cellHash(x0, z0 + 1);
      float d = cellHash(x0 + 1, z0 + 1);
      return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
   }

   private static float cellHash(int x, int z) {
      long h = (long)x * 341873128712L + (long)z * 132897987541L + 9713L;
      h ^= h >>> 33;
      h *= -49064778989728563L;
      h ^= h >>> 33;
      return (float)(h >>> 40) / (float)(1L << 24);
   }
}
