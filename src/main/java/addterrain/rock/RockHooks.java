package addterrain.rock;

import addterrain.AdditionalTerrain;
import addterrain.stack.BigPass;
import addterrain.stack.Shore;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Puts RockFaces into the world, where its settings have rock beds on. */
public final class RockHooks {
   private static final AtomicInteger SAID = new AtomicInteger();

   private RockHooks() {
   }

   /** What a patch of rock other mods lay at a place becomes where the land is chalk; null elsewhere. */
   @org.jetbrains.annotations.Nullable
   public static BlockState chalkFor(WorldGenLevel level, BlockPos at, BlockState laid) {
      if (!RockFaces.ofOurKin(laid) || !((Object) level.getLevel().getChunkSource().randomState() instanceof FTFRandomState ftf)) {
         return null;
      }
      return chalkFor(BigPass.of(ftf.generatorContext()), at.getX(), at.getY(), at.getZ(), laid);
   }

   @org.jetbrains.annotations.Nullable
   public static BlockState chalkFor(@org.jetbrains.annotations.Nullable BigPass big, int x, int y, int z, BlockState laid) {
      if (!RockFaces.ofOurKin(laid)) {
         return null;
      }
      Shore shore = big == null || big.rockBeds() == null || big.chalk() == null ? null : big.shore();
      if (shore == null || big.chalk().much(x, z) <= 0.0) {
         return null;
      }
      float d = Math.abs(shore.distance(x, z));
      return d < 130.0F && big.chalk().is(x, z, addterrain.arches.ArchNoise.smoothstep(130.0, 90.0, d)) ? RockFaces.chalk(big.rockBeds(), big.chalk(), x, y, z) : null;
   }

   /** Whether the chunk this thread builds the surface of is to get its beds; null while it builds none. */
   private static final ThreadLocal<boolean[]> WAITING = new ThreadLocal<>();

   /** A chunk's surface begins: FreeTerraForged strips its steep ground meanwhile, but the coast is dug out only after that (surfaceEnds). */
   public static void surfaceBegins() {
      WAITING.set(new boolean[1]);
   }

   /** The coast of a chunk is dug and its sand laid: now the beds, where FreeTerraForged has stripped its ground. */
   public static void surfaceEnds(WorldGenLevel level, BlockPos origin) {
      boolean[] waits = WAITING.get();
      WAITING.remove();
      if (waits != null && waits[0]) {
         beds(level, origin);
      }
   }

   /** FreeTerraForged has stripped a chunk's steep ground: the beds, at once or when its surface is done. */
   public static void stripped(WorldGenLevel level, BlockPos origin) {
      boolean[] waits = WAITING.get();
      if (waits != null) {
         waits[0] = true;
      } else {
         beds(level, origin);
      }
   }

   private static void beds(WorldGenLevel level, BlockPos origin) {
      if (!((Object) level.getLevel().getChunkSource().randomState() instanceof FTFRandomState ftf)) {
         return;
      }
      BigPass big = BigPass.of(ftf.generatorContext());
      if (big == null || big.rockBeds() == null) {
         return;
      }
      int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15, sea = level.getSeaLevel();
      Shore shore = big.shore();
      // (under what hangs over by the sea too)
      boolean coast = shore != null && Math.abs(shore.distance(x0 + 8, z0 + 8)) < 190.0F;
      // (asked at the chunk's corners first: most coasts have none)
      boolean white = coast && big.chalk() != null && (big.chalk().much(x0, z0) > 0.0 || big.chalk().much(x0 + 15, z0) > 0.0 || big.chalk().much(x0, z0 + 15) > 0.0 || big.chalk().much(x0 + 15, z0 + 15) > 0.0);
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      int laid = RockFaces.lay(big.rockBeds(), new RockFaces.Land() {
         @Override
         public int top(int x, int z) {
            return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
         }

         @Override
         public BlockState at(int x, int y, int z) {
            return level.getBlockState(at.set(x, y, z));
         }

         @Override
         public void set(int x, int y, int z, BlockState state) {
            level.setBlock(at.set(x, y, z), state, 2);
         }

         @Override
         public int islet(int x, int z) {
            return coast ? big.isletAt(x, z) : 0;
         }

         @Override
         public Chalk chalk(int x, int z) {
            if (!white || !big.chalk().is(x, z, addterrain.arches.ArchNoise.smoothstep(130.0, 90.0, Math.abs(shore.distance(x, z))))) {
               return null;
            }
            return big.chalk();
         }

         @Override
         public boolean hangs(int x, int z) {
            return coast && (shore.cliff(x, z) > 0.1F && Math.abs(shore.distance(x, z)) < 110.0F || big.standsInSea(x, z));
         }
      }, x0, z0, coast ? sea - 8 : level.getMinBuildHeight() + 8);
      if (laid > 0 && SAID.getAndIncrement() < 3) {
         AdditionalTerrain.LOG.info("Additional Terrain: chunk {} {}: {} blocks of beds and veins in its bare rock", x0 >> 4, z0 >> 4, laid);
      }
   }
}
