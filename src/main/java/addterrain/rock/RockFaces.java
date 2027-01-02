package addterrain.rock;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The beds and veins on the bare rock of steep land: only blocks of the land's own rock that lie open to the air or the water on a slope or
 * a wall are changed, each to one of its own kin; never soil, ore, what has grown, or what other parts of the world have laid down.
 */
public final class RockFaces {
   /** From this much lower ground beside it on a column is steep (blocks). */
   private static final int STEEP = 1;

   /** The land round a chunk. */
   public interface Land {
      /** The highest solid block of a column. */
      int top(int x, int z);

      BlockState at(int x, int y, int z);

      void set(int x, int y, int z, BlockState state);

      /** Whether the land at a column may hang over (its whole side is looked at then, not its top alone). */
      boolean hangs(int x, int z);

      /** What of a little wooded islet stands at a column: 0 nothing, 1 its walls, 2 the rocks at its foot. */
      int islet(int x, int z);

      /** The chalk a column is made of, or null. */
      default Chalk chalk(int x, int z) {
         return null;
      }
   }

   /** White chalk, marl, flint. */
   private static final BlockState[] CHALK = {Blocks.CALCITE.defaultBlockState(), Blocks.DIORITE.defaultBlockState(), Blocks.TUFF.defaultBlockState()};

   /** Each rock's own kin: lighter bed, darker bed, thin marked bed, vein. */
   private static Map<Block, BlockState[]> kin;

   private static synchronized Map<Block, BlockState[]> kin() {
      if (kin == null) {
         Map<Block, BlockState[]> k = new IdentityHashMap<>();
         put(k, Blocks.STONE, Blocks.ANDESITE, Blocks.TUFF, Blocks.DEEPSLATE, Blocks.DIORITE);
         put(k, Blocks.ANDESITE, Blocks.STONE, Blocks.TUFF, Blocks.DEEPSLATE, Blocks.DIORITE);
         put(k, Blocks.TUFF, Blocks.ANDESITE, Blocks.DEEPSLATE, Blocks.STONE, Blocks.DIORITE);
         put(k, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.BLACKSTONE, Blocks.ANDESITE, Blocks.DIORITE);
         put(k, Blocks.DIORITE, Blocks.CALCITE, Blocks.ANDESITE, Blocks.STONE, Blocks.TUFF);
         put(k, Blocks.GRANITE, Blocks.DIORITE, Blocks.DRIPSTONE_BLOCK, Blocks.TUFF, Blocks.DIORITE);
         kin = k;
      }
      return kin;
   }

   private static void put(Map<Block, BlockState[]> k, Block own, Block light, Block dark, Block mark, Block vein) {
      k.put(own, new BlockState[] {null, light.defaultBlockState(), dark.defaultBlockState(), mark.defaultBlockState(), vein.defaultBlockState()});
   }

   private RockFaces() {
   }

   /** Lays them in a chunk; how many blocks. */
   public static int lay(RockBeds beds, Land land, int x0, int z0, int least) {
      // the tops, three blocks past the chunk
      final int pad = 3, n = 16 + 2 * pad;
      int[] top = new int[n * n];
      for (int i = 0; i < top.length; i++) {
         top[i] = land.top(x0 - pad + i % n, z0 - pad + i / n);
      }
      Map<Block, BlockState[]> kin = kin();
      int laid = 0;
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int k = (z + pad) * n + x + pad, own = top[k], wx = x0 + x, wz = z0 + z;
            int low = Math.min(Math.min(top[k - 1], top[k + 1]), Math.min(top[k - n], top[k + n]));
            int islet = land.islet(wx, wz);
            if (islet != 0) {
               laid += islet(beds, land, wx, own, low, wz, least, islet);
               continue;
            }
            Chalk chalk = land.chalk(wx, wz);
            // (chalk is white wherever it lies bare: level, and in the notch at its foot too)
            boolean hangs = chalk != null || land.hangs(wx, wz);
            if (own - low < STEEP && !hangs) {
               continue;
            }
            // (the next chunk may dig the notch on its side only later)
            boolean edge = chalk != null && (x == 0 || x == 15 || z == 0 || z == 15);
            double hollow = Double.NaN;
            int from = hangs ? least : Math.max(least, Math.min(own, low + 1));
            for (int y = own; y >= from; y--) {
               BlockState state = land.at(wx, y, wz);
               BlockState[] to = kin.get(state.getBlock());
               if (to == null || hangs && y <= low && !(edge || open(land, wx, y, wz))) {
                  continue;
               }
               if (hollow != hollow) {
                  hollow = hollow(top, k, n);
               }
               BlockState bed = chalk != null ? CHALK[chalk.at(beds, wx, y, wz, hollow).ordinal()] : to[beds.at(wx, y, wz, hollow).ordinal()];
               if (bed != null) {
                  land.set(wx, y, wz, bed);
                  laid++;
               }
            }
         }
      }
      return laid;
   }

   /** A little islet's rock: its walls overgrown, with soil showing here and there; the rocks round its foot dark and wet. */
   private static int islet(RockBeds beds, Land land, int x, int own, int low, int z, int least, int part) {
      int laid = 0;
      for (int y = own; y >= Math.max(least, Math.min(own, low + 1)); y--) {
         BlockState is = land.at(x, y, z);
         if (!kin().containsKey(is.getBlock()) && !(part == 2 && is.is(net.minecraft.tags.BlockTags.DIRT))) {
            continue;
         }
         double n = beds.grown(x, y, z);
         Block to = part == 1 ? n > 0.26 ? Blocks.MOSSY_COBBLESTONE : n > 0.12 ? Blocks.TUFF : n > -0.1 ? Blocks.STONE : n > -0.2 ? Blocks.COBBLESTONE : n > -0.34 ? Blocks.MOSS_BLOCK : Blocks.ANDESITE
            : n > 0.22 ? Blocks.SMOOTH_BASALT : n > 0.02 ? Blocks.DEEPSLATE : n > -0.16 ? Blocks.TUFF : n > -0.28 ? Blocks.BLACKSTONE : Blocks.MOSSY_COBBLESTONE;
         land.set(x, y, z, to.defaultBlockState());
         laid++;
      }
      return laid;
   }

   /** Whether a block is one of the rocks the beds are laid in. */
   static boolean ofOurKin(BlockState state) {
      return kin().containsKey(state.getBlock());
   }

   /** The grey of a place in beds of plain stone (beds: null where the world has none), for rock that has to match the cliff over it. */
   public static BlockState grey(@org.jetbrains.annotations.Nullable RockBeds beds, int x, int y, int z) {
      BlockState bed = beds == null ? null : kin().get(Blocks.STONE)[beds.at(x, y, z, 0.0).ordinal()];
      return bed == null ? Blocks.STONE.defaultBlockState() : bed;
   }

   /** The chalk, marl or flint of a place on a plain face. */
   static BlockState chalk(RockBeds beds, Chalk chalk, int x, int y, int z) {
      return CHALK[chalk.at(beds, x, y, z, 0.0).ordinal()];
   }

   private static boolean open(Land land, int x, int y, int z) {
      return bare(land.at(x - 1, y, z)) || bare(land.at(x + 1, y, z)) || bare(land.at(x, y, z - 1)) || bare(land.at(x, y, z + 1)) || bare(land.at(x, y - 1, z))
         || bare(land.at(x, y + 1, z));
   }

   private static boolean bare(BlockState state) {
      return !state.blocksMotion();
   }

   /** How much the face draws back at a place against those beside it, along the slope (blocks, over 0 in a gully). */
   static double hollow(int[] top, int k, int n) {
      double gx = top[k + 2] - top[k - 2], gz = top[k + 2 * n] - top[k - 2 * n], len = Math.hypot(gx, gz);
      if (len < 1.0) {
         return 0.0;
      }
      int dx = (int) Math.round(-3.0 * gz / len), dz = (int) Math.round(3.0 * gx / len);
      return 0.5 * (top[k + dx + dz * n] + top[k - dx - dz * n]) - top[k];
   }
}
