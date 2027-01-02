package addterrain.arches;

import addterrain.stack.BigPass;
import addterrain.stack.CoastCliffs;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * What lies at the foot of the cliffs, once a chunk's surface is built and carved: sand run up into the caves of sandy shores, no soil
 * left on the beaches (so no tree stands there), rounded rocks of the cliff's own stone, and where the sea wets the rock moss, mossy
 * cobbles, dead coral and sea pickles, and tide pools on the floors. A chunk's own blocks only.
 */
final class ShoreDress {
   private static final Block[] CORAL = {Blocks.DEAD_TUBE_CORAL_BLOCK, Blocks.DEAD_BRAIN_CORAL_BLOCK, Blocks.DEAD_BUBBLE_CORAL_BLOCK, Blocks.DEAD_FIRE_CORAL_BLOCK, Blocks.DEAD_HORN_CORAL_BLOCK};
   private static final Block[] FANS = {Blocks.DEAD_TUBE_CORAL_FAN, Blocks.DEAD_BRAIN_CORAL_FAN, Blocks.DEAD_BUBBLE_CORAL, Blocks.DEAD_FIRE_CORAL_FAN, Blocks.DEAD_HORN_CORAL};
   private static final long SEED = 0x5D2E55L;

   private final ChunkAccess chunk;
   private final BigPass big;
   private final CoastCliffs cliffs;
   private final Headland[] near;
   private final SeaCave[] caves;
   private final ArchFill.Ground ground;
   private final int seaY, x0, z0;
   private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
   private final ShoreRocks.Floor floor;
   private final boolean cold, warm, dry;

   ShoreDress(ChunkAccess chunk, BigPass big, CoastCliffs cliffs, Headland[] near, SeaCave[] caves, ArchFill.Ground ground, int seaLevel) {
      this.chunk = chunk;
      this.big = big;
      this.cliffs = cliffs;
      this.near = near;
      this.caves = caves;
      this.ground = ground;
      this.seaY = seaLevel - 1;
      this.x0 = chunk.getPos().getMinBlockX();
      this.z0 = chunk.getPos().getMinBlockZ();
      this.floor = ArchFill.floors(cliffs, big::cliffAt, near, caves, chunk.getMaxBuildHeight() - 1, this.seaY, ground);
      var biome = chunk.getNoiseBiome(this.x0 + 8 >> 2, seaLevel >> 2, this.z0 + 8 >> 2);
      this.cold = biome.value().getBaseTemperature() < 0.15F;
      // (no moss where it never rains: beside red sand it looked like mud)
      this.dry = !biome.value().hasPrecipitation();
      this.warm = biome.value().getBaseTemperature() >= 0.5F;
   }

   private BlockState get(int x, int y, int z) {
      return this.chunk.getBlockState(this.at.set(x, y, z));
   }

   private void set(int x, int y, int z, BlockState state) {
      this.chunk.setBlockState(this.at.set(x, y, z), state, false);
   }

   private static boolean open(BlockState s) {
      return s.isAir() || !s.getFluidState().isEmpty();
   }

   /** Returns how many blocks it set: sand and rock on beaches, rocks, wet rock and pools. */
   int[] run() {
      int[] set = new int[4];
      int[] top = new int[256];
      double[] rocky = new double[256];
      for (int i = 0; i < 256; i++) {
         int x = this.x0 + (i & 15), z = this.z0 + (i >> 4);
         rocky[i] = this.big.rocky(x, z);
         top[i] = this.top(x, z);
         if (top[i] != Integer.MIN_VALUE) {
            set[0] += this.beach(x, z, top[i]);
         }
      }
      List<ShoreRocks.Rock> rocks = this.big.shoreRocks().near(this.x0, this.z0, this.x0 + 15, this.z0 + 15, this.big::rocksAt, this.floor, this.seaY);
      for (ShoreRocks.Rock r : rocks) {
         if (r.a() > this.room(r.x(), r.z())) {
            continue;
         }
         // (of one rock all through)
         BlockState rock = null;
         for (int z = Math.max(this.z0, r.z() - ShoreRocks.REACH); z <= Math.min(this.z0 + 15, r.z() + ShoreRocks.REACH); z++) {
            for (int x = Math.max(this.x0, r.x() - ShoreRocks.REACH); x <= Math.min(this.x0 + 15, r.x() + ShoreRocks.REACH); x++) {
               for (int y = r.floor() - 3; y <= r.floor() + r.high() + 2; y++) {
                  if (!r.at(x, y, z)) {
                     continue;
                  }
                  BlockState was = this.get(x, y, z);
                  if (open(was) || ArchHooks.soil(was)) {
                     rock = rock == null ? this.rock(Math.max(this.x0, Math.min(this.x0 + 15, r.x())), r.floor(), Math.max(this.z0, Math.min(this.z0 + 15, r.z()))) : rock;
                     this.set(x, y, z, this.wet(rock, x, y, z));
                     set[1]++;
                  }
               }
            }
         }
      }
      for (int i = 0; i < 256; i++) {
         if (top[i] != Integer.MIN_VALUE) {
            this.likeTheCliff(this.x0 + (i & 15), this.z0 + (i >> 4), top[i]);
         }
      }
      for (int i = 0; i < 256; i++) {
         if (rocky[i] > 0.35) {
            set[2] += this.foot(this.x0 + (i & 15), this.z0 + (i >> 4));
         }
      }
      for (int i = 0; i < 256; i++) {
         if (rocky[i] > 0.35 && (i & 15) > 0 && (i & 15) < 15 && i >> 4 > 0 && i >> 4 < 15 && top[i] != Integer.MIN_VALUE) {
            set[3] += this.pool(this.x0 + (i & 15), this.z0 + (i >> 4), top[i]);
         }
      }
      for (int i = 0; i < 256; i++) {
         if (rocky[i] > 0.35 && top[i] != Integer.MIN_VALUE) {
            this.grown(this.x0 + (i & 15), this.z0 + (i >> 4), top[i]);
            this.dried(this.x0 + (i & 15), this.z0 + (i >> 4), top[i]);
         }
      }
      return set;
   }

   /**
    * The low rock of a shore, tide pools and ledges, where it is black basalt: some mods lay rock by biome, and a beach's was black under
    * a grey cliff, a line between two stones along the shore (the user, world 70, 100988 -2600: "should use the local stone color"). It is
    * worn out of that cliff, so it gets the cliffs' greys.
    */
   private void likeTheCliff(int x, int z, int top) {
      if (this.big.bedsFrom(x, z, top - this.seaY) <= 0) {
         return;
      }
      for (int y = top; y > top - 30; y--) {
         BlockState is = this.get(x, y, z);
         if (is.is(Blocks.SMOOTH_BASALT) || is.is(Blocks.BASALT) || is.is(Blocks.BLACKSTONE)) {
            this.set(x, y, z, addterrain.rock.RockFaces.grey(this.big.rockBeds(), x, y, z));
         } else if (y < top - 3) {
            return;
         }
      }
   }

   /** The top block of the shore's floor in a column as it stands (under what hangs over it), or Integer.MIN_VALUE. */
   private int top(int x, int z) {
      int f = this.floor.at(x, z);
      if (f == Integer.MIN_VALUE) {
         return f;
      }
      for (int y = f + 3; y >= f - 4; y--) {
         if (!open(this.get(x, y, z)) && open(this.get(x, y + 1, z))) {
            return y;
         }
      }
      return Integer.MIN_VALUE;
   }

   /** The broadest rock (half) that may lie at a place: none blocks an arch or a cave. */
   private double room(int x, int z) {
      double most = 99.0;
      for (SeaCave c : this.caves) {
         if (c.in(x, this.seaY + 2, z, this.ground)) {
            most = Math.min(most, 0.35 * c.half);
         }
      }
      for (Headland h : this.near) {
         most = h.mouthAt(x, z) ? Math.min(most, 1.9) : most;
      }
      return most;
   }

   /** The rock at a place: that of the face beside it, else what lies under it. */
   private BlockState rock(int x, int y, int z) {
      return ArchHooks.hostRock(this.chunk, x, y, z, 4);
   }

   /** Rock where the sea wets it: grown over with moss, dead coral under the water. */
   private BlockState wet(BlockState rock, int x, int y, int z) {
      if (y > this.seaY + 4) {
         return rock;
      }
      double n = ArchNoise.noise(SEED, x / 3.1, y / 2.6, z / 3.1), m = ArchNoise.unit(SEED + y, x, z);
      if (n > 0.2 && m < 0.75) {
         if (y <= this.seaY - 2 && !this.cold && ArchNoise.noise(SEED + 1, x / 9.0, y / 9.0, z / 9.0) > 0.0) {
            return this.coral(x, z).defaultBlockState();
         }
         if (this.dry) {
            return rock;
         }
         return y > this.seaY && n > 0.42 && !this.cold ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.MOSSY_COBBLESTONE.defaultBlockState();
      }
      return rock;
   }

   private Block coral(int x, int z) {
      return CORAL[(int) (5.0 * ArchNoise.unit(SEED + 2, Math.floorDiv(x, 5), Math.floorDiv(z, 5)))];
   }

   /** The beach in a column: sand run in under what hangs over it, and no soil left lying on it. */
   private int beach(int x, int z, int top) {
      boolean under = this.ground.top(x, z) > this.seaY + 5;
      BlockState was = this.get(x, top, z);
      double sandy = this.cliffs.beachy(x, z);
      boolean sand = sandy > 0.45 + 0.2 * ArchNoise.noise(SEED + 3, x / 5.0, z / 5.0, 0.1);
      if (!under) {
         if (!ShoreFeet.foot(this.big, this.near, x, z, false) || !this.soft(was)) {
            return 0;
         }
      } else {
         for (Headland h : this.near) {
            sand |= h.strand(x, z);
         }
         if (!sand && !this.soft(was) || top > this.seaY + 5) {
            return 0;
         }
      }
      BlockState rock = sand ? null : this.rock(x, top, z), lay = !sand ? null : this.cold ? Blocks.GRAVEL.defaultBlockState() : Blocks.SAND.defaultBlockState();
      int n = 0;
      for (int k = 0; k < (sand ? 3 : 5); k++) {
         if (open(this.get(x, top - k, z)) || open(this.get(x, top - k - 1, z))) {
            break;
         }
         if (sand || this.soft(this.get(x, top - k, z))) {
            this.set(x, top - k, z, sand ? lay : rock);
            n++;
         }
      }
      return n;
   }

   /** Soil something can root in: no sand, no gravel. */
   private boolean soft(BlockState s) {
      return ArchHooks.soil(s) && !s.is(net.minecraft.tags.BlockTags.SAND) && !s.is(Blocks.GRAVEL);
   }

   /** The wet foot of the walls in a column, and the rock of its floor. */
   private int foot(int x, int z) {
      int n = 0;
      for (int y = this.seaY - 5; y <= this.seaY + 3; y++) {
         BlockState s = this.get(x, y, z);
         if (open(s) || ArchHooks.soil(s) || s.hasBlockEntity() || !s.isCollisionShapeFullBlock(this.chunk, this.at)) {
            continue;
         }
         boolean bare = open(this.get(x, y + 1, z));
         for (int k = 0; k < 4 && !bare; k++) {
            int qx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), qz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
            bare = qx >> 4 == this.x0 >> 4 && qz >> 4 == this.z0 >> 4 && open(this.get(qx, y, qz));
         }
         if (bare) {
            BlockState to = this.wet(s, x, y, z);
            if (to != s) {
               this.set(x, y, z, to);
               n++;
            }
         }
      }
      return n;
   }

   /** A tide pool: water left standing in a hollow of a rocky floor, held all round (sand holds no water: there it was a square pit, world 59, 108880 -1480). */
   private int pool(int x, int z, int top) {
      if (top <= this.seaY || top > this.seaY + 3 || !this.get(x, top + 1, z).isAir() || ArchNoise.noise(SEED + 6, x / 4.6, z / 4.6, 0.3) < 0.3) {
         return 0;
      }
      if (open(this.get(x, top - 1, z)) || ArchHooks.soil(this.get(x, top, z)) || ArchHooks.soil(this.get(x, top - 1, z))) {
         return 0;
      }
      for (int k = 0; k < 4; k++) {
         BlockState s = this.get(x + (k == 0 ? 1 : k == 1 ? -1 : 0), top, z + (k == 2 ? 1 : k == 3 ? -1 : 0));
         if (s.isAir() || open(s) && !s.getFluidState().isSource() || ArchHooks.soil(s)) {
            return 0;
         }
      }
      BlockState rock = this.rock(x, top - 1, z);
      this.set(x, top, z, Blocks.WATER.defaultBlockState());
      this.set(x, top - 1, z, this.cold || ArchNoise.unit(SEED + 8, x, z) < 0.5 ? this.wet(rock, x, top - 1, z) : ArchNoise.unit(SEED + 9, x, z) < 0.5 ? this.coral(x, z).defaultBlockState() : Blocks.MOSSY_COBBLESTONE.defaultBlockState());
      return 1;
   }

   /** Dead coral dried out on the rock between the tide pools, in small clumps near the water (the user, world 70). */
   private void dried(int x, int z, int top) {
      addterrain.stack.TidePools pools = this.big.tidePools();
      if (this.cold || pools == null || top < this.seaY || !pools.rockAt(x, z, top - this.seaY)) {
         return;
      }
      int y = top;
      while (y < top + 8 && !open(this.get(x, y + 1, z))) {
         y++;
      }
      BlockState on = this.get(x, y, z);
      if (y <= this.seaY || y > this.seaY + 6 || !this.get(x, y + 1, z).isAir() || !on.isCollisionShapeFullBlock(this.chunk, this.at.set(x, y, z))) {
         return;
      }
      double n = ArchNoise.noise(SEED + 14, x / 4.2, z / 4.2, 0.4), m = ArchNoise.unit(SEED + 15, x, z);
      if (n > 0.36 && m < 0.5) {
         this.set(x, y, z, this.coral(x, z).defaultBlockState());
      } else if (n > 0.24 && m > 0.82) {
         this.set(x, y + 1, z, FANS[(int) (5.0 * ArchNoise.unit(SEED + 16, x, z))].defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false));
      }
   }

   /** What grows on the wet rock of a column: sea pickles and dead coral under the water, a little moss over it. */
   private void grown(int x, int z, int top) {
      int y = Math.min(top + 8, this.chunk.getMaxBuildHeight() - 2);
      while (y > top - 3 && open(this.get(x, y, z))) {
         y--;
      }
      BlockState on = this.get(x, y, z), over = this.get(x, y + 1, z);
      if (this.cold || open(on) || ArchHooks.soil(on) || !on.isCollisionShapeFullBlock(this.chunk, this.at.set(x, y, z))) {
         return;
      }
      double m = ArchNoise.unit(SEED + 10, x, z);
      if (over.getFluidState().isSource() && y >= this.seaY - 7) {
         // (sea pickles in the sea only, not in the pools over it)
         addterrain.stack.TidePools pools = this.big.tidePools();
         if (pools != null && y >= this.seaY - 4 && pools.pool(x, z)) {
            // a tide pool is full of life: anemones and weed (sea pickles, coral fans, sea grass), on a floor of broken shell and stone
            if (m < 0.16) {
               this.set(x, y + 1, z, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 1 + (int) (4.0 * ArchNoise.unit(SEED + 11, x, z))).setValue(BlockStateProperties.WATERLOGGED, true));
            } else if (m < 0.3) {
               this.set(x, y + 1, z, Blocks.SEAGRASS.defaultBlockState());
            } else if (m > 0.78) {
               this.set(x, y + 1, z, FANS[(int) (5.0 * ArchNoise.unit(SEED + 12, x, z))].defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
            }
         } else if (this.warm && m < 0.05 && y < this.seaY) {
            this.set(x, y + 1, z, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 1 + (int) (4.0 * ArchNoise.unit(SEED + 11, x, z)))
               .setValue(BlockStateProperties.WATERLOGGED, true));
         } else if (m > 0.86) {
            this.set(x, y + 1, z, FANS[(int) (5.0 * ArchNoise.unit(SEED + 12, x, z))].defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
         }
      } else if (over.isAir() && y <= this.seaY + 4 && m < 0.2 && (on.is(Blocks.MOSSY_COBBLESTONE) || on.is(Blocks.MOSS_BLOCK))) {
         this.set(x, y + 1, z, Blocks.MOSS_CARPET.defaultBlockState());
      }
   }
}
