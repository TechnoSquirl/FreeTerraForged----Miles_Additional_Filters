package addterrain.biomes;

import java.util.concurrent.atomic.AtomicLong;

import addterrain.AdditionalTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * No water under the ground of a bank. Streams Reflowing lays its banks (packed mud, dirt) over a layer of water at the sea's level, which
 * stays as a sheet of water a block or three under the grass, open to the river at its edge: pockets in every bank. Once no feature can write
 * into a chunk any more (the light step: every neighbour has placed its features), water with soil, mud, clay, sand or gravel lying on it,
 * within 10 blocks of the surface, becomes that ground. Deeper water (caves, underground lakes) and water under ice, roots or plants stay.
 * Called by mixin.biomes.OurBiomes_ChunkLightMixin, in worlds with our biomes on.
 */
public final class BankPockets {
   private static final int DEPTH = 10;
   private static final AtomicLong FILLED = new AtomicLong(), CHUNKS = new AtomicLong();

   private BankPockets() {
   }

   public static void fill(ChunkAccess chunk) {
      int minY = chunk.getMinBuildHeight();
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), up = new BlockPos.MutableBlockPos();
      int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
      int n = 0;
      for (int dx = 0; dx < 16; dx++) {
         for (int dz = 0; dz < 16; dz++) {
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, dx, dz);
            BlockState above = chunk.getBlockState(up.set(x0 + dx, top, z0 + dz));
            for (int y = top - 1; y >= Math.max(minY, top - DEPTH); y--) {
               BlockState here = chunk.getBlockState(at.set(x0 + dx, y, z0 + dz));
               if (here.is(Blocks.WATER) && ground(above)) {
                  BlockState fillWith = above.is(BlockTags.DIRT) && !above.is(Blocks.MUD) && !above.is(Blocks.DIRT) ? Blocks.DIRT.defaultBlockState() : above;
                  chunk.setBlockState(at, fillWith, false);
                  here = fillWith;
                  n++;
               }
               above = here;
            }
         }
      }
      if (n > 0) {
         FILLED.addAndGet(n);
      }
      long c = CHUNKS.incrementAndGet();
      if (c % 5000 == 0) {
         AdditionalTerrain.LOG.info("Additional Terrain: bank pockets: {} water blocks under ground filled in {} chunks", FILLED.get(), c);
      }
   }

   private static boolean ground(BlockState s) {
      return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Blocks.PACKED_MUD) || s.is(Blocks.MUD) || s.is(Blocks.CLAY) || s.is(Blocks.GRAVEL)
         || s.is(Blocks.COARSE_DIRT);
   }
}
