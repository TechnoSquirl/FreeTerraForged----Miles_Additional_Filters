package addterrain.biomes.karst;

import java.util.ArrayDeque;

import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap.Types;

import etcodehome.freeterraforged.tags.FTFBlockTags;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;

/**
 * The life of karst country, after Guilin's and Ha Long's: tower tops and ledges under dense low scrub, the sheer faces left
 * bare, bamboo along the towers' feet, and once in a while a thin fall of water down a face. All of it is grown by the game:
 * Still Life's own bushes and the game's own bamboo, nothing from schematics. Its trees come with the karst biomes.
 */
public final class KarstFlora {


   /**
    * The real ground of a column (the first block of terrain from the top), read block by block: past air, water,
    * leaves, logs, plants, vines and the like. The world-gen heightmaps cannot be trusted here: by the late pass a
    * stream another mod cut through the ground may have left them standing at the old surface, and trees and water put
    * there floated. They are only taken as the place to start looking from (never below the true surface).
    */
   static int ground(ChunkAccess chunk, int x, int z) {
      int min = chunk.getMinBuildHeight();
      MutableBlockPos at = new MutableBlockPos(chunk.getPos().getMinBlockX() + x, 0, chunk.getPos().getMinBlockZ() + z);
      for (int y = chunk.getHeight(Types.WORLD_SURFACE_WG, x, z) + 1; y > min; y--) {
         at.setY(y);
         BlockState s = chunk.getBlockState(at);
         if (s.isAir() || !s.getFluidState().isEmpty() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.canBeReplaced()
            || s.is(Blocks.VINE) || s.is(Blocks.BAMBOO) || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.HANGING_ROOTS) || s.is(Blocks.COCOA)
            || s.is(Blocks.LIGHT) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS)) {
            continue;
         }
         return y;
      }
      return min;
   }

   /** Plant matter: what the clearing below follows (wood, leaves, vines, bamboo, roots, small plants). */
   private static boolean plant(BlockState s) {
      if (s.isAir() || s.is(Blocks.LILY_PAD) || s.is(Blocks.SEAGRASS) || s.is(Blocks.TALL_SEAGRASS) || s.is(Blocks.KELP) || s.is(Blocks.KELP_PLANT)) {
         return false;
      }
      return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(Blocks.VINE) || s.is(Blocks.BAMBOO) || s.is(Blocks.COCOA)
         || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.HANGING_ROOTS) || s.is(Blocks.CAVE_VINES) || s.is(Blocks.CAVE_VINES_PLANT)
         || s.is(Blocks.GLOW_LICHEN) || s.is(Blocks.WEEPING_VINES) || s.is(Blocks.WEEPING_VINES_PLANT) || s.is(Blocks.TWISTING_VINES)
         || s.is(Blocks.TWISTING_VINES_PLANT) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.SPORE_BLOSSOM)
         || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.SMALL_DRIPLEAF) || isShelf(s)
         || (s.canBeReplaced() && s.getFluidState().isEmpty() && !s.is(Blocks.SNOW) && !s.is(Blocks.LIGHT));
   }

   private static boolean isShelf(BlockState s) {
      return s.getBlock() instanceof HorizontalDirectionalBlock
         && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().equals("shelf_mushroom");
   }

   /** Ground plants can hold to: solid, not plant matter, not fluid. */
   private static boolean holds(BlockState s) {
      return !s.isAir() && s.getFluidState().isEmpty() && !plant(s) && !s.is(Blocks.LIGHT);
   }

   /**
    * Nothing floats: the last thing done to a chunk. Plant matter touching ground (or rock, by any face) is held, and so
    * is all plant matter joined to it, through wood, leaves and vines; whatever is joined to no ground at all (a crown
    * left in the air where its trunk was cut away, leaves where the rock under them went) is cleared. It looks 12
    * blocks into the chunks round about, so a tree standing next door is not taken for floating, but clears only this
    * chunk. Plant matter at the edge of what it looks at counts as held.
    */
   public static void unsupported(WorldGenLevel level, ChunkAccess chunk) {
      // the whole 3 x 3 chunks this chunk's decoration may write to: Streams Reflowing cuts its streams across chunk
      // borders while decorating a neighbour, after this chunk's own finish has run, and strands what stood there
      final int m = 16, n = 16 + 2 * m;
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
      for (int cz = -1; cz <= 1; cz++) {
         for (int cx = -1; cx <= 1; cx++) {
            ChunkAccess c = level.getChunk(chunk.getPos().x + cx, chunk.getPos().z + cz);
            for (int z = 0; z < 16; z += 3) {
               for (int x = 0; x < 16; x += 3) {
                  lo = Math.min(lo, ground(c, x, z));
                  hi = Math.max(hi, c.getHeight(Types.WORLD_SURFACE_WG, x, z));
               }
            }
         }
      }
      lo = Math.max(level.getMinBuildHeight() + 1, lo - 2);
      hi = Math.min(level.getMaxBuildHeight() - 2, hi + 48);
      int h = hi - lo + 1;
      if (h <= 0) {
         return;
      }
      byte[] kind = new byte[n * n * h]; // 0 nothing, 1 plant, 2 ground
      MutableBlockPos at = new MutableBlockPos();
      // (read section by section, each kind of block looked at once: block by block through the level it was over a third of all the
      // work of decorating a chunk of karst)
      boolean anyPlant = false;
      it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap<BlockState> kinds = new it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap<>();
      kinds.defaultReturnValue((byte) -1);
      for (int cz = -1; cz <= 1; cz++) {
         for (int cx = -1; cx <= 1; cx++) {
            ChunkAccess c = level.getChunk(chunk.getPos().x + cx, chunk.getPos().z + cz);
            for (int sy = lo >> 4; sy <= hi >> 4; sy++) {
               net.minecraft.world.level.chunk.LevelChunkSection section = c.getSection(c.getSectionIndexFromSectionY(sy));
               if (section.hasOnlyAir()) {
                  continue;
               }
               BlockState last = null;
               byte is = 0;
               for (int y = Math.max(lo, sy << 4); y <= Math.min(hi, (sy << 4) + 15); y++) {
                  for (int z = 0; z < 16; z++) {
                     int i = ((y - lo) * n + (cz + 1) * 16 + z) * n + (cx + 1) * 16;
                     for (int x = 0; x < 16; x++, i++) {
                        BlockState s = section.getBlockState(x, y & 15, z);
                        if (s != last) {
                           last = s;
                           is = kinds.getByte(s);
                           if (is < 0) {
                              is = (byte) (plant(s) ? 1 : holds(s) ? 2 : 0);
                              kinds.put(s, is);
                           }
                        }
                        kind[i] = is;
                        anyPlant |= is == 1;
                     }
                  }
               }
            }
         }
      }
      if (!anyPlant) {
         return;
      }
      boolean[] held = new boolean[kind.length];
      ArrayDeque<Integer> queue = new ArrayDeque<>();
      int[] dx = {1, -1, 0, 0, 0, 0}, dy = {0, 0, 1, -1, 0, 0}, dz = {0, 0, 0, 0, 1, -1};
      for (int y = 0; y < h; y++) {
         for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
               int i = (y * n + z) * n + x;
               if (kind[i] != 1) {
                  continue;
               }
               boolean seed = x == 0 || z == 0 || x == n - 1 || z == n - 1 || y == 0 || y == h - 1;
               for (int d = 0; d < 6 && !seed; d++) {
                  int xx = x + dx[d], yy = y + dy[d], zz = z + dz[d];
                  seed = xx >= 0 && zz >= 0 && yy >= 0 && xx < n && zz < n && yy < h && kind[(yy * n + zz) * n + xx] == 2;
               }
               if (seed) {
                  held[i] = true;
                  queue.add(i);
               }
            }
         }
      }
      while (!queue.isEmpty()) {
         int i = queue.poll();
         int x = i % n, z = (i / n) % n, y = i / (n * n);
         for (int d = 0; d < 6; d++) {
            int xx = x + dx[d], yy = y + dy[d], zz = z + dz[d];
            if (xx < 0 || zz < 0 || yy < 0 || xx >= n || zz >= n || yy >= h) {
               continue;
            }
            int j = (yy * n + zz) * n + xx;
            if (kind[j] == 1 && !held[j]) {
               held[j] = true;
               queue.add(j);
            }
         }
      }
      for (int y = 0; y < h; y++) {
         for (int z = 1; z < n - 1; z++) {
            for (int x = 1; x < n - 1; x++) {
               int i = (y * n + z) * n + x;
               if (kind[i] == 1 && !held[i]) {
                  at.set(bx - m + x, lo + y, bz - m + z);
                  level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
               }
            }
         }
      }
   }

   private static int hash(int x, int z, int salt) {
      int h = x * 0x27d4eb2d ^ z * 0x165667b1 ^ salt * 0x5bd1e995;
      h ^= h >>> 15;
      h *= 0x2c1b3c6d;
      h ^= h >>> 12;
      h *= 0x297a2d39;
      return h ^ h >>> 15;
   }

   private static float h01(int x, int z, int salt) {
      return (hash(x, z, salt) >>> 8) / 16777216.0F;
   }


   private static float vnoise(float x, float z, int salt) {
      int ix = (int)Math.floor(x), iz = (int)Math.floor(z);
      float fx = x - ix, fz = z - iz;
      fx = fx * fx * (3.0F - 2.0F * fx);
      fz = fz * fz * (3.0F - 2.0F * fz);
      float a = h01(ix, iz, salt), b = h01(ix + 1, iz, salt), c = h01(ix, iz + 1, salt), d = h01(ix + 1, iz + 1, salt);
      return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
   }

   /** Two-pass chamfer distance (1 straight, 1.41 diagonal) to the cells marked, capped at 30. */
   private static float[] distance(boolean[] mark, int n) {
      float[] d = new float[n * n];
      for (int i = 0; i < n * n; i++) {
         d[i] = mark[i] ? 0.0F : 30.0F;
      }
      for (int z = 0; z < n; z++) {
         for (int x = 0; x < n; x++) {
            int i = z * n + x;
            if (x > 0) d[i] = Math.min(d[i], d[i - 1] + 1.0F);
            if (z > 0) d[i] = Math.min(d[i], d[i - n] + 1.0F);
            if (x > 0 && z > 0) d[i] = Math.min(d[i], d[i - n - 1] + 1.41F);
            if (x < n - 1 && z > 0) d[i] = Math.min(d[i], d[i - n + 1] + 1.41F);
         }
      }
      for (int z = n - 1; z >= 0; z--) {
         for (int x = n - 1; x >= 0; x--) {
            int i = z * n + x;
            if (x < n - 1) d[i] = Math.min(d[i], d[i + 1] + 1.0F);
            if (z < n - 1) d[i] = Math.min(d[i], d[i + n] + 1.0F);
            if (x < n - 1 && z < n - 1) d[i] = Math.min(d[i], d[i + n + 1] + 1.41F);
            if (x > 0 && z < n - 1) d[i] = Math.min(d[i], d[i + n - 1] + 1.41F);
         }
      }
      return d;
   }

   /**
    * Where a tower stands in the sea: its foot dissolved back into a deep curved undercut (deepest at the water, the
    * wall above leaning out over it, closing up 8 to 24 blocks higher), along some stretches of shore and not others;
    * and rocks, boulders and small stacks scattered in the shallows round it, some awash, some standing clear, the
    * nearest touching the wall. All from the tile's heights, so it runs on unbroken across chunk edges.
    */
   public static void sea(ChunkAccess chunk, GeneratorContext ctx, int sea) {
      ChunkPos cp = chunk.getPos();
      int bx = cp.getMinBlockX(), bz = cp.getMinBlockZ();
      final int m = 22, n = 16 + 2 * m;
      Levels levels = ctx.levels;
      Cell[][] readers = new Cell[25][];
      float[][] marks = new float[25][];
      boolean[] water = new boolean[n * n], tower = new boolean[n * n], river = new boolean[n * n];
      int[] h = new int[n * n];
      boolean anyTower = false, anyWater = false;
      for (int gz = 0; gz < n; gz++) {
         for (int gx = 0; gx < n; gx++) {
            int wx = bx - m + gx, wz = bz - m + gz;
            int ci = ((wz >> 4) - cp.z + 2) * 5 + ((wx >> 4) - cp.x + 2);
            if (readers[ci] == null) {
               readers[ci] = ctx.filteredChunkCache.getFilteredChunk(wx >> 4, wz >> 4);
               marks[ci] = KarstPasses.marks(ctx, wx >> 4, wz >> 4);
            }
            Cell c = readers[ci][(wz & 15) * 16 + (wx & 15)];
            int i = gz * n + gx, hh = levels.scale(c.height);
            h[i] = hh;
            tower[i] = marks[ci] != null && marks[ci][(wz & 15) * 16 + (wx & 15)] >= 0.8F && hh >= sea;
            // (a river's bed lies as low, but it is no sea: its banks were dug away, and the ground hung over the hole)
            river[i] = (c.terrain.isRiver() || c.terrain.isLake()) && c.riverWaterLevel > 0.0F && hh < levels.scale(c.riverWaterLevel);
            water[i] = !tower[i] && !river[i] && hh < sea - 1;
            anyTower |= tower[i];
            anyWater |= water[i];
         }
      }
      if (!anyTower || !anyWater) {
         return;
      }
      float[] toWater = distance(water, n), toTower = distance(tower, n), toRiver = distance(river, n);
      MutableBlockPos at = new MutableBlockPos();
      long stackSeed = (int)ctx.seed.root() * 31 + 977;
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int gi = (z + m) * n + x + m;
            // the tower and its foot skirt (the low apron round it, which would otherwise seal the cut off)
            if (water[gi] || toWater[gi] > 10.0F || toRiver[gi] <= 14.0F || !(tower[gi] || toTower[gi] <= 6.0F)) {
               continue;
            }
            int wx = bx + x, wz = bz + z;
            float s = vnoise(wx / 26.0F, wz / 26.0F, 31);
            if (s < 0.38F) {
               continue;
            }
            float t = Math.min(1.0F, (s - 0.38F) / 0.5F);
            float depth = 2.0F + 7.0F * t, height = 8.0F + 16.0F * t;
            // a thin tower keeps a solid core: the cut never goes deeper than its core allows
            int win = (int)depth + 4;
            float core = 0.0F;
            for (int dz = -win; dz <= win; dz++) {
               for (int dx = -win; dx <= win; dx++) {
                  int j = (z + m + dz) * n + x + m + dx;
                  if (tower[j]) {
                     core = Math.max(core, toWater[j]);
                  }
               }
            }
            depth = Math.min(depth, core - 4.0F);
            float d = toWater[gi];
            if (d > depth) {
               continue;
            }
            float frac = d / (depth + 0.5F);
            int floorY = chunk.getHeight(Types.OCEAN_FLOOR_WG, x, z);
            int top = sea - 1 + Math.round(height * (float)Math.pow(1.0F - frac, 0.6F)) + (int)(h01(wx, wz, 32) * 2.99F) - 1;
            if (floorY - top < 8) {
               // too low to keep a roof: the skirt in front of the overhang goes, so its mouth opens to the sea
               if (floorY > sea + 16) {
                  top = floorY - 8;
               } else {
                  top = floorY;
               }
            }
            for (int y = sea - 4; y <= top; y++) {
               at.set(wx, y, wz);
               if (!chunk.getBlockState(at).isAir()) {
                  chunk.setBlockState(at, y <= sea - 1 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), false);
               }
            }
         }
      }
      final int grid = 8;
      for (int gz = Math.floorDiv(bz - 6, grid); gz <= Math.floorDiv(bz + 21, grid); gz++) {
         for (int gx = Math.floorDiv(bx - 6, grid); gx <= Math.floorDiv(bx + 21, grid); gx++) {
            if (h01(gx, gz, 41) > 0.42F) {
               continue;
            }
            int rcx = gx * grid + (int)(h01(gx, gz, 42) * (grid - 0.01F)), rcz = gz * grid + (int)(h01(gx, gz, 43) * (grid - 0.01F));
            int lx = rcx - bx + m, lz = rcz - bz + m;
            if (lx < 0 || lz < 0 || lx >= n || lz >= n) {
               continue;
            }
            int ci = lz * n + lx;
            // in the shallows near a tower: the nearer, the likelier
            if (!water[ci] || toTower[ci] > 14.0F || sea - h[ci] > 14 || h01(gx, gz, 44) * 14.0F < toTower[ci] - 2.0F) {
               continue;
            }
            float u = h01(gx, gz, 45);
            float radius = 0.8F + 2.6F * u * u;
            float rise = -2.0F + 13.0F * (float)Math.pow(h01(gx, gz, 46), 1.4F) * (radius < 1.6F ? 1.0F : 0.7F);
            int r = (int)Math.ceil(radius);
            for (int dz = -r; dz <= r; dz++) {
               for (int dx = -r; dx <= r; dx++) {
                  int wx = rcx + dx, wz = rcz + dz;
                  if (wx < bx || wz < bz || wx > bx + 15 || wz > bz + 15) {
                     continue;
                  }
                  float dd = (float)Math.sqrt(dx * dx + dz * dz) / (radius + 0.3F);
                  if (dd > 1.0F) {
                     continue;
                  }
                  int colTop = sea - 1 + Math.round(rise * (1.0F - (float)Math.pow(dd, 1.6F))) + (h01(wx, wz, 47) < 0.3F ? -1 : 0);
                  int floor = chunk.getHeight(Types.OCEAN_FLOOR_WG, wx - bx, wz - bz);
                  for (int y = floor + 1; y <= colTop; y++) {
                     at.set(wx, y, wz);
                     BlockState here = chunk.getBlockState(at);
                     if (here.isAir() || !here.getFluidState().isEmpty()) {
                        BlockState rock = KarstAddon.limestone(wx, wz, Math.floorDiv(y, 3), stackSeed);
                        if (y == colTop && y >= sea && h01(wx, wz, 48) < 0.55F) {
                           rock = Blocks.MOSS_BLOCK.defaultBlockState();
                        }
                        chunk.setBlockState(at, rock, false);
                     }
                  }
               }
            }
         }
      }
   }

   public static void place(WorldGenLevel level, ChunkAccess chunk, GeneratorContext ctx, int sea) {
      ChunkPos cp = chunk.getPos();
      int bx = cp.getMinBlockX(), bz = cp.getMinBlockZ();
      float[] karst = KarstPasses.marks(ctx, cp.x, cp.z);
      if (karst == null) {
         return;
      }
      int[] top = new int[256];
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            top[z * 16 + x] = ground(chunk, x, z);
         }
      }
      pocket(chunk, karst, top, bx, bz, sea);
      fall(level, chunk, karst, top, bx, bz, sea);
      flora(level, chunk, karst, top, bx, bz, sea);
      clearings(chunk, karst, top, bx, bz, sea);
      looseVines(chunk, karst, sea);
   }

   /**
    * Vines left hanging on nothing (where a cut or a fall took the rock behind them) come down: a vine stays only on
    * a side it still has rock against, or hanging from a vine above it on that side. Over karst only, sea level up.
    */
   private static void looseVines(ChunkAccess chunk, float[] karst, int sea) {
      MutableBlockPos at = new MutableBlockPos(), side = new MutableBlockPos();
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      Direction[] sides = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            boolean near = false;
            for (int dz = -2; dz <= 2 && !near; dz++) {
               for (int dx = -2; dx <= 2 && !near; dx++) {
                  int nx = x + dx, nz = z + dz;
                  near = nx >= 0 && nz >= 0 && nx < 16 && nz < 16 && karst[nz * 16 + nx] >= 0.8F;
               }
            }
            if (!near) {
               continue;
            }
            int topY = chunk.getHeight(Types.WORLD_SURFACE_WG, x, z);
            for (int y = topY; y >= sea - 2; y--) {
               at.set(bx + x, y, bz + z);
               BlockState v = chunk.getBlockState(at);
               if (!v.is(Blocks.VINE)) {
                  continue;
               }
               BlockState up = chunk.getBlockState(at.above());
               BlockState kept = v;
               boolean any = false;
               for (Direction d : sides) {
                  var prop = VineBlock.getPropertyForFace(d);
                  if (!v.getValue(prop)) {
                     continue;
                  }
                  int sx = x + d.getStepX(), sz = z + d.getStepZ();
                  boolean held;
                  if (sx < 0 || sz < 0 || sx > 15 || sz > 15) {
                     held = true;
                  } else {
                     side.set(bx + sx, y, bz + sz);
                     held = chunk.getBlockState(side).isSolid() || (up.is(Blocks.VINE) && up.getValue(prop));
                  }
                  if (held) {
                     any = true;
                  } else {
                     kept = kept.setValue(prop, false);
                  }
               }
               boolean roof = v.getValue(VineBlock.UP) && up.isSolid();
               chunk.setBlockState(at, any || roof ? kept : Blocks.AIR.defaultBlockState(), false);
            }
         }
      }
   }

   private static void flora(WorldGenLevel level, ChunkAccess chunk, float[] karst, int[] top, int bx, int bz, int sea) {
      MutableBlockPos at = new MutableBlockPos();
      // water at the surface (streams, lakes, the sea), for the shore plants
      boolean[] wet = new boolean[256];
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            at.set(bx + x, top[z * 16 + x] + 1, bz + z);
            wet[z * 16 + x] = !chunk.getFluidState(at).isEmpty();
         }
      }
      for (int pass = 0; pass < 3; pass++)
      for (int cz = 0; cz < 4; cz++) {
         for (int cx = 0; cx < 4; cx++) {
            int gx = (bx >> 2) + cx + pass * 100003, gz = (bz >> 2) + cz - pass * 70001;
            int lx = cx * 4 + (int)(h01(gx, gz, 1) * 3.99F), lz = cz * 4 + (int)(h01(gx, gz, 2) * 3.99F);
            int i = lz * 16 + lx, y = top[i];
            float k = karst[i];
            if (k < 0.05F || wet[i]) {
               continue;
            }
            at.set(bx + lx, y, bz + lz);
            BlockState ground = chunk.getBlockState(at);
            at.setY(y + 1);
            BlockState above = chunk.getBlockState(at);
            if (!above.isAir() && !(above.canBeReplaced() && above.getFluidState().isEmpty())) {
               continue;
            }
            boolean soil = ground.is(BlockTags.DIRT);
            boolean rock = rock(ground);
            if (!soil && !rock) {
               continue;
            }
            int slope = 0;
            for (int d = 0; d < 4; d++) {
               int nx = lx + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = lz + (d == 2 ? 1 : d == 3 ? -1 : 0);
               if (nx >= 0 && nz >= 0 && nx < 16 && nz < 16) {
                  slope = Math.max(slope, Math.abs(top[nz * 16 + nx] - y));
               }
            }
            boolean tower = k >= 0.8F;
            // tower ground, or the high limestone hills; valley floors run up to 40 blocks above the sea here
            boolean high = tower || y >= sea + 40;
            float r = h01(gx, gz, 3), pick = h01(gx, gz, 4);
            // up on the towers and their ledges azaleas and some other bushes, at the foot of a tower bamboo
            if (high) {
               if (r < (slope <= 3 ? 0.95F : slope <= 8 ? 0.7F : 0.0F) && h01(gx, gz, 977) >= FEWER_BUSHES) {
                  String[] kind = pick < 0.3F || pick >= 0.4F && pick < 0.5F ? AZALEAS : SHRUBS;
                  grow(level, kind[Math.floorMod(hash(gx, gz, 5), kind.length)], bx + lx, y + 1, bz + lz, gx, gz);
               }
            } else if (slope <= 3 && soil && r < 0.55F && pick < 0.5F && nearTowerFoot(karst, top, lx, lz, y)) {
               bamboo(level, chunk, lx, lz, bx, bz, gx, gz);
            }
         }
      }
   }


   /**
    * Clearings in the undergrowth: on level karst floor (off the towers, out of the water) patches eight to fifteen
    * blocks across where the ground lies bare: mud by the water and packed mud away from it, coarse and rooted dirt,
    * and worn path. Grass, ferns, flowers and low leaf bushes on them are cleared; trees and anything tall are left.
    */
   private static void clearings(ChunkAccess chunk, float[] karst, int[] top, int bx, int bz, int sea) {
      MutableBlockPos at = new MutableBlockPos();
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int i = z * 16 + x, y = top[i], wx = bx + x, wz = bz + z;
            if (karst[i] < 0.05F || karst[i] >= 0.8F || y <= sea) {
               continue;
            }
            float patch = vnoise(wx / 9.0F, wz / 9.0F, 81) * 0.75F + vnoise(wx / 3.0F, wz / 3.0F, 83) * 0.25F;
            if (patch < 0.66F) {
               continue;
            }
            // level ground only
            int slope = 0;
            for (int d = 0; d < 4; d++) {
               int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
               if (nx >= 0 && nz >= 0 && nx < 16 && nz < 16) {
                  slope = Math.max(slope, Math.abs(top[nz * 16 + nx] - y));
               }
            }
            if (slope > 1) {
               continue;
            }
            at.set(wx, y, wz);
            if (!chunk.getBlockState(at).is(BlockTags.DIRT)) {
               continue;
            }
            // nothing tall standing here: a trunk within three blocks up means a tree, left alone
            boolean tree = false;
            for (int k = 1; k <= 3 && !tree; k++) {
               at.setY(y + k);
               tree = chunk.getBlockState(at).is(BlockTags.LOGS);
            }
            if (tree) {
               continue;
            }
            boolean nearWater = false;
            for (int dz = -3; dz <= 3 && !nearWater; dz++) {
               for (int dx = -3; dx <= 3 && !nearWater; dx++) {
                  int nx = x + dx, nz = z + dz;
                  if (nx >= 0 && nz >= 0 && nx < 16 && nz < 16) {
                     at.set(bx + nx, top[nz * 16 + nx] + 1, bz + nz);
                     nearWater = !chunk.getFluidState(at).isEmpty();
                  }
               }
            }
            float m = vnoise(wx / 3.5F, wz / 3.5F, 82);
            BlockState ground = m < 0.3F ? (nearWater ? Blocks.MUD : Blocks.PACKED_MUD).defaultBlockState()
               : m < 0.55F ? Blocks.COARSE_DIRT.defaultBlockState()
               : m < 0.75F ? Blocks.ROOTED_DIRT.defaultBlockState()
               : Blocks.DIRT_PATH.defaultBlockState();
            // clear the low growth over it
            for (int k = 1; k <= 3; k++) {
               at.set(wx, y + k, wz);
               BlockState s = chunk.getBlockState(at);
               if (s.isAir()) {
                  break;
               }
               if ((s.canBeReplaced() && s.getFluidState().isEmpty()) || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS)) {
                  chunk.setBlockState(at, Blocks.AIR.defaultBlockState(), false);
               } else {
                  break;
               }
            }
            at.set(wx, y, wz);
            chunk.setBlockState(at, ground, false);
         }
      }
   }

   private static boolean nearTowerFoot(float[] karst, int[] top, int lx, int lz, int y) {
      for (int dz = -3; dz <= 3; dz++) {
         for (int dx = -3; dx <= 3; dx++) {
            int nx = lx + dx, nz = lz + dz;
            if (nx >= 0 && nz >= 0 && nx < 16 && nz < 16) {
               int j = nz * 16 + nx;
               if (karst[j] >= 0.8F && top[j] >= y + 6) {
                  return true;
               }
            }
         }
      }
      return false;
   }

   private static final String BUSHES = "still_life:cf_foliage/bushes/";
   private static final String[] AZALEAS = {BUSHES + "azalea_bush", BUSHES + "blooming_azalea_bush", BUSHES + "blooming_azalea_bush_small", BUSHES + "azalea_bush"};
   private static final String[] SHRUBS = {BUSHES + "oak_bush", BUSHES + "oak_bush", BUSHES + "oak_bush_big", BUSHES + "oleander"};

   /** Lets the game grow one thing at x, y, z: on solid ground and in open air only, so that nothing floats or is buried. */
   private static void grow(WorldGenLevel level, String id, int x, int y, int z, int gx, int gz) {
      BlockPos at = new BlockPos(x, y, z), foot = at.below();
      if (!level.getBlockState(foot).isFaceSturdy(level, foot, Direction.UP) || !level.getBlockState(at.above()).isAir()) {
         return;
      }
      level.registryAccess().registry(Registries.CONFIGURED_FEATURE)
         .flatMap(all -> all.getOptional(ResourceLocation.parse(id)))
         .ifPresent(feature -> feature.place(level, level.getLevel().getChunkSource().getGenerator(), RandomSource.create(hash(gx, gz, 8)), at));
   }

   /** A clump of the game's own bamboo: half a dozen canes or so about a spot, each on soil of its own. */
   private static void bamboo(WorldGenLevel level, ChunkAccess chunk, int lx, int lz, int bx, int bz, int gx, int gz) {
      int canes = 4 + (int)(h01(gx, gz, 21) * 6.99F);
      for (int c = 0; c < canes; c++) {
         int x = lx + Math.round((h01(gx * 13 + c, gz, 22) - 0.5F) * 6.0F), z = lz + Math.round((h01(gx, gz * 13 + c, 23) - 0.5F) * 6.0F);
         if (x < 0 || z < 0 || x > 15 || z > 15) {
            continue;
         }
         int y = ground(chunk, x, z);
         if (chunk.getBlockState(new BlockPos(bx + x, y, bz + z)).is(BlockTags.DIRT)) {
            grow(level, "minecraft:bamboo_no_podzol", bx + x, y + 1, bz + z, gx * 31 + c, gz);
         }
      }
   }

   /**
    * A pocket of water on a tower's top, as rain gathers in the dissolved hollows of real karst summits: on a level
    * patch of the top, a pool one or two blocks deep and up to five across, only where the ground all round stands at
    * least as high as the water, so it holds. About one tower chunk in three has one.
    */
   private static void pocket(ChunkAccess chunk, float[] karst, int[] top, int bx, int bz, int sea) {
      if (h01(bx >> 4, bz >> 4, 31) > 0.33F) {
         return;
      }
      int r = 1 + (int)(h01(bx >> 4, bz >> 4, 32) * 1.99F);
      int best = -1, bestY = Integer.MIN_VALUE;
      for (int z = r + 1; z < 15 - r; z++) {
         for (int x = r + 1; x < 15 - r; x++) {
            int i = z * 16 + x, y = top[i];
            if (karst[i] < 0.8F || y < sea + 15 || y <= bestY) {
               continue;
            }
            boolean ok = true;
            for (int dz = -r - 1; dz <= r + 1 && ok; dz++) {
               for (int dx = -r - 1; dx <= r + 1 && ok; dx++) {
                  int j = (z + dz) * 16 + x + dx, d2 = dx * dx + dz * dz;
                  if (d2 <= r * r) {
                     ok = Math.abs(top[j] - y) <= 1 && karst[j] >= 0.8F;
                  } else if (d2 <= (r + 1) * (r + 1)) {
                     ok = top[j] >= y;
                  }
               }
            }
            if (ok) {
               best = i;
               bestY = y;
            }
         }
      }
      if (best < 0) {
         return;
      }
      MutableBlockPos at = new MutableBlockPos();
      int cx = best % 16, cz = best / 16;
      for (int dz = -r; dz <= r; dz++) {
         for (int dx = -r; dx <= r; dx++) {
            if (dx * dx + dz * dz > r * r) {
               continue;
            }
            int x = cx + dx, z = cz + dz, y = top[z * 16 + x];
            for (int yy = y + 3; yy > bestY; yy--) {
               at.set(bx + x, yy, bz + z);
               chunk.setBlockState(at, Blocks.AIR.defaultBlockState(), false);
            }
            int deep = dx == 0 && dz == 0 && r > 1 ? 2 : 1;
            for (int yy = bestY; yy > bestY - deep; yy--) {
               at.set(bx + x, yy, bz + z);
               chunk.setBlockState(at, Blocks.WATER.defaultBlockState(), false);
            }
            at.set(bx + x, bestY - deep, bz + z);
            if (chunk.getBlockState(at).is(BlockTags.DIRT)) {
               chunk.setBlockState(at, Blocks.MUD.defaultBlockState(), false);
            }
            top[z * 16 + x] = bestY - deep;
         }
      }
   }

   /** The share of chunks where a spring is looked for, and how far (blocks) its water falls at least. */
   private static final float SPRINGS = 0.22F;
   private static final int FALLS = 8;

   /**
    * Now and then a thin fall of water from a spring high in a tower's face, straight down into a pool at its foot that holds it. (Poured out
    * on the open ground it ran down over everything round the tower.) Where there is no room for the pool there is no fall.
    */
   private static void fall(WorldGenLevel level, ChunkAccess chunk, float[] karst, int[] top, int bx, int bz, int sea) {
      if (h01((bx >> 4) * 3, bz >> 4, 21) > SPRINGS) {
         return;
      }
      int best = -1, bestDir = 0;
      float bestPick = -1.0F;
      for (int z = 3; z < 13; z++) {
         for (int x = 3; x < 13; x++) {
            int i = z * 16 + x;
            if (karst[i] < 0.8F || top[i] < sea + 12) {
               continue;
            }
            for (int d = 0; d < 4; d++) {
               int ox = d == 0 ? 1 : d == 1 ? -1 : 0, oz = d == 2 ? 1 : d == 3 ? -1 : 0, j = i + oz * 16 + ox;
               float pick = h01(bx + x, bz + z, 23 + d);
               if (top[j] <= top[i] - FALLS && top[j] > sea + 1 && pick > bestPick && pool(top, x + 2 * ox, z + 2 * oz, x + ox, z + oz) > Integer.MIN_VALUE) {
                  bestPick = pick;
                  best = i;
                  bestDir = d;
               }
            }
         }
      }
      if (best < 0) {
         return;
      }
      int x = best % 16, z = best / 16, ox = bestDir == 0 ? 1 : bestDir == 1 ? -1 : 0, oz = bestDir == 2 ? 1 : bestDir == 3 ? -1 : 0;
      int lx = x + ox, lz = z + oz, cx = x + 2 * ox, cz = z + 2 * oz, water = pool(top, cx, cz, lx, lz);
      int y = top[best] - 1 - (int)(h01(bx, bz, 22) * 2.99F);
      MutableBlockPos at = new MutableBlockPos();
      // the spring lies in the rock, open to one side only, and the way down is free
      for (int d = 0; d < 5; d++) {
         int sx = d == 0 ? 1 : d == 1 ? -1 : 0, sz = d == 2 ? 1 : d == 3 ? -1 : 0;
         if ((sx != ox || sz != oz) && !chunk.getBlockState(at.set(bx + x + sx, d == 4 ? y - 1 : y, bz + z + sz)).isSolid()) {
            return;
         }
      }
      // nor does it dig into a river or lake that is there
      for (int dz = -3; dz <= 3; dz++) {
         for (int dx = -3; dx <= 3; dx++) {
            int i = (cz + dz) * 16 + cx + dx;
            if (karst[i] < 0.8F && !chunk.getFluidState(at.set(bx + cx + dx, top[i] + 1, bz + cz + dz)).isEmpty()) {
               return;
            }
         }
      }
      for (int yy = y; yy > top[lz * 16 + lx]; yy--) {
         if (chunk.getBlockState(at.set(bx + lx, yy, bz + lz)).isSolid()) {
            return;
         }
      }
      for (int dz = -2; dz <= 2; dz++) {
         for (int dx = -2; dx <= 2; dx++) {
            int px = cx + dx, pz = cz + dz;
            if (!inPool(px, pz, cx, cz, lx, lz)) {
               continue;
            }
            int deep = dx == 0 && dz == 0 ? 2 : 1;
            for (int yy = top[pz * 16 + px] + 2; yy > water - 1 - deep; yy--) {
               at.set(bx + px, yy, bz + pz);
               chunk.setBlockState(at, yy <= water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), false);
            }
            if (!chunk.getBlockState(at.set(bx + px, water - 1 - deep, bz + pz)).isSolid()) {
               chunk.setBlockState(at, Blocks.STONE.defaultBlockState(), false);
            }
            top[pz * 16 + px] = water - 1 - deep;
         }
      }
      chunk.setBlockState(at.set(bx + x, y, bz + z), Blocks.WATER.defaultBlockState(), false);
      for (int yy = y; yy > water; yy--) {
         chunk.setBlockState(at.set(bx + lx, yy, bz + lz), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, yy == y ? 1 : 8), false);
      }
   }

   private static boolean inPool(int x, int z, int cx, int cz, int lx, int lz) {
      return (x - cx) * (x - cx) + (z - cz) * (z - cz) <= 2 || x == lx && z == lz;
   }

   /** The height of the water in a pool round a place: as high as the lowest ground round it; MIN_VALUE where that does not hold it. */
   private static int pool(int[] top, int cx, int cz, int lx, int lz) {
      if (cx < 3 || cz < 3 || cx > 12 || cz > 12) {
         return Integer.MIN_VALUE;
      }
      int rim = Integer.MAX_VALUE, in = Integer.MIN_VALUE;
      for (int dz = -3; dz <= 3; dz++) {
         for (int dx = -3; dx <= 3; dx++) {
            int x = cx + dx, z = cz + dz, y = top[z * 16 + x];
            if (inPool(x, z, cx, cz, lx, lz)) {
               in = Math.max(in, y);
            } else if (inPool(x + 1, z, cx, cz, lx, lz) || inPool(x - 1, z, cx, cz, lx, lz) || inPool(x, z + 1, cx, cz, lx, lz) || inPool(x, z - 1, cx, cz, lx, lz)) {
               rim = Math.min(rim, y);
            }
         }
      }
      // (dug no deeper than three blocks into the ground)
      return in - rim > 3 || rim == Integer.MIN_VALUE ? Integer.MIN_VALUE : rim;
   }

   /**
    * Rock, for the flora's purposes: the mod's rock tag, the base stones, and calcite (FTF's own rock tag holds only
    * stone, granite, andesite and diorite, and karst limestone has calcite and deepslate beds in it).
    */
   /** The share of the karst flora's bushes and azaleas left out. */
   static final float FEWER_BUSHES = 0.75F;

   static boolean rock(BlockState s) {
      return s.is(FTFBlockTags.ROCK) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.CALCITE);
   }
}
