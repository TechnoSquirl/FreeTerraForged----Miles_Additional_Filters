package addterrain.arches;

import addterrain.stack.BigPass;
import addterrain.stack.SeaFloor;
import addterrain.stack.SeaHollows;
import addterrain.stack.SeaLife;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * The sea's floor off our coasts, once a chunk's surface is built: bare rock where it breaks off in ledges, boulders, corals, kelp and sea
 * grass (SeaLife), and small caves in the feet of cliffs and islands (SeaHollows). A chunk's own blocks only.
 */
final class SeaBed {
   private static final Block[] CORAL = {Blocks.TUBE_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK, Blocks.BUBBLE_CORAL_BLOCK, Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK};
   private static final Block[] PLANTS = {Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL, Blocks.BUBBLE_CORAL, Blocks.FIRE_CORAL, Blocks.HORN_CORAL};
   private static final Block[] FANS = {Blocks.TUBE_CORAL_FAN, Blocks.BRAIN_CORAL_FAN, Blocks.BUBBLE_CORAL_FAN, Blocks.FIRE_CORAL_FAN, Blocks.HORN_CORAL_FAN};
   private static final long SEED = 0x5EABEDL;

   private final ChunkAccess chunk;
   private final BigPass big;
   private final SeaFloor floor;
   private final SeaLife life;
   private final SeaHollows.Hollow[] caves;
   private final ArchFill.Ground ground;
   private final int seaLevel, x0, z0;
   private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

   SeaBed(ChunkAccess chunk, BigPass big, ArchFill.Ground ground, int seaLevel) {
      this.chunk = chunk;
      this.big = big;
      this.floor = big.seaFloor();
      this.life = big.seaLife();
      this.ground = ground;
      this.seaLevel = seaLevel;
      this.x0 = chunk.getPos().getMinBlockX();
      this.z0 = chunk.getPos().getMinBlockZ();
      this.caves = big.seaHollows().near(this.x0, this.z0, this.x0 + 15, this.z0 + 15);
   }

   private BlockState get(int x, int y, int z) {
      return this.chunk.getBlockState(this.at.set(x, y, z));
   }

   private void set(int x, int y, int z, BlockState state) {
      this.chunk.setBlockState(this.at.set(x, y, z), state, false);
   }

   private static boolean water(BlockState s) {
      return s.is(Blocks.WATER) && s.getFluidState().isSource();
   }

   /** How many blocks it set: rock, boulders, corals, plants, and those dug out of hollows. */
   int[] run() {
      int[] set = new int[5];
      for (int i = 0; i < 256; i++) {
         int x = this.x0 + (i & 15), z = this.z0 + (i >> 4);
         // (the caves first: nothing grows over a way in)
         int dug = this.hollow(x, z);
         set[4] += dug;
         float d = this.big.shore().distance(x, z);
         int top = this.chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15);
         if (dug == 0 && top < this.seaLevel - 1 && d >= -SeaFloor.FAR && water(this.get(x, top + 1, z)) && water(this.get(x, this.seaLevel - 1, z))) {
            this.bed(x, z, top, d, set);
         }
      }
      return set;
   }

   private void bed(int x, int z, int top, float d, int[] set) {
      int depth = this.seaLevel - 1 - top;
      double rugged = this.floor.rugged(x, z), crest = this.floor.crest(d, x, z) * this.floor.reefs(x, z);
      int drop = SeaRock.drop(this.ground, x, z, top);
      if (depth > 0 && this.floor.sand(x, z, depth, drop, this.big.mountain(x, z))) {
         set[0] += this.sand(x, top, z) ? 1 : 0;
      } else if (rugged > 0.1 && depth > 2) {
         // the rock lies bare where it is steep, and here and there on the level; between, sand has gathered
         double bare = rugged * (0.16 * drop - 0.12) + 0.5 * ArchNoise.noise(SEED, x / 19.0, z / 19.0, 0.2) + 0.25 * ArchNoise.noise(SEED + 1, x / 5.0, z / 5.0, 0.7);
         if (bare > 0.24 + 0.14 * ArchNoise.unit(SEED + 2, x, z)) {
            set[0] += ArchHooks.bareRock(this.chunk, this.at, x, top, z) ? 1 : 0;
         }
         int stone = this.life.boulder(x, z, depth);
         if (stone > 0) {
            BlockState rock = ArchHooks.hostRock(this.chunk, x, top, z, 0);
            for (int k = 1; k <= stone; k++) {
               this.set(x, top + k, z, rock);
               set[1]++;
            }
            top += stone;
            depth -= stone;
         }
      }
      int coral = Math.max(this.life.coral(x, z, depth), this.life.reef(x, z, depth, crest));
      if (coral > 0) {
         int kind = this.life.kind(x, z);
         for (int k = 1; k <= coral; k++) {
            this.set(x, top + k, z, CORAL[kind].defaultBlockState());
            set[2]++;
         }
         double m = ArchNoise.unit(SEED + 3, x, z);
         if (depth - coral > 1 && m < 0.55) {
            int other = (int) (5.0 * ArchNoise.unit(SEED + 4, x, z));
            this.set(x, top + coral + 1, z, m < 0.06 ? Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 1 + (int) (3.0 * ArchNoise.unit(SEED + 5, x, z))).setValue(BlockStateProperties.WATERLOGGED, true)
               : (m < 0.3 ? PLANTS : FANS)[other].defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
         }
         return;
      }
      BlockState on = this.get(x, top, z);
      if (!on.isFaceSturdy(this.chunk, this.at.set(x, top, z), net.minecraft.core.Direction.UP) || on.is(Blocks.MAGMA_BLOCK)) {
         return;
      }
      int kelp = this.life.kelp(x, z, depth);
      if (kelp > 0) {
         for (int k = 1; k < kelp; k++) {
            this.set(x, top + k, z, Blocks.KELP_PLANT.defaultBlockState());
         }
         this.set(x, top + kelp, z, Blocks.KELP.defaultBlockState().setValue(KelpBlock.AGE, 20 + (int) (5.0 * ArchNoise.unit(SEED + 6, x, z))));
         set[3]++;
      } else if (this.life.grass(x, z, depth)) {
         if (depth > 3 && ArchNoise.unit(SEED + 7, x, z) < 0.25) {
            this.set(x, top + 1, z, Blocks.TALL_SEAGRASS.defaultBlockState());
            this.set(x, top + 2, z, Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
         } else {
            this.set(x, top + 1, z, Blocks.SEAGRASS.defaultBlockState());
         }
         set[3]++;
      }
   }

   /** Sand over the rock of the floor, two blocks of it, where rock lies under that. */
   private boolean sand(int x, int top, int z) {
      if (!ArchHooks.rock(this.get(x, top, z)) && !this.get(x, top, z).is(Blocks.MOSSY_COBBLESTONE) && !this.get(x, top, z).is(Blocks.COBBLESTONE) || open(this.get(x, top - 1, z)) || open(this.get(x, top - 2, z))) {
         return false;
      }
      this.set(x, top, z, Blocks.SAND.defaultBlockState());
      this.set(x, top - 1, z, Blocks.SAND.defaultBlockState());
      return true;
   }

   private static boolean open(BlockState s) {
      return s.isAir() || !s.getFluidState().isEmpty();
   }

   /** The small caves under the sea in a column of land or floor. */
   private int hollow(int x, int z) {
      if (this.caves.length == 0) {
         return 0;
      }
      // (the ground as it stands now, with what this has laid on it)
      int top = this.chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15), n = 0;
      boolean was = false;
      for (int y = Math.max(this.seaLevel - 42, this.chunk.getMinBuildHeight() + 8); y <= Math.min(top, this.seaLevel - 3) + 1; y++) {
         boolean dug = false;
         for (SeaHollows.Hollow h : this.caves) {
            dug |= h.digs(x, y - this.seaLevel + 1, z, top - this.seaLevel + 1);
         }
         BlockState s = this.get(x, y, z);
         if (dug && !s.isAir() && !s.hasBlockEntity() && !s.is(Blocks.BEDROCK)) {
            this.set(x, y, z, Blocks.WATER.defaultBlockState());
            n++;
            if (!was && ArchHooks.rock(this.get(x, y - 1, z)) && ArchNoise.noise(SEED + 8, x / 6.0, z / 6.0, 0.4) > -0.1) {
               this.set(x, y - 1, z, Blocks.SAND.defaultBlockState());
            } else if (!was && ArchNoise.unit(SEED + 9, x, z) < 0.07) {
               // (a little light in them)
               this.set(x, y, z, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 2 + (int) (3.0 * ArchNoise.unit(SEED + 10, x, z))).setValue(BlockStateProperties.WATERLOGGED, true));
            }
         } else if (was && s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) {
            // (sand over one would fall in)
            this.set(x, y, z, ArchHooks.hostRock(this.chunk, x, y, z, 0));
         }
         was = dug;
      }
      return n;
   }
}
