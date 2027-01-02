package addterrain.rock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Beds are laid on bare faces alone. */
class RockFacesTest {
   @BeforeAll
   static void blocks() {
      SharedConstants.tryDetectVersion();
      if (net.neoforged.fml.loading.LoadingModList.get() == null) {
         net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
      }
      Bootstrap.bootStrap();
   }

   /** Level soil at 100 for x below 8, a wall down to 70 there, an ore in it, a hollow under it at 80 to 84 up to x = 5. */
   private static BlockState block(int x, int y, int z) {
      if (x >= 5 && x < 8 && y >= 80 && y <= 84) {
         return Blocks.AIR.defaultBlockState();
      }
      int top = x < 8 ? 100 : 70;
      return (y > top ? Blocks.AIR : y > top - 2 ? Blocks.DIRT : x == 7 && y == 90 ? Blocks.COAL_ORE : Blocks.STONE).defaultBlockState();
   }

   private static boolean edge(long k) {
      int x = net.minecraft.core.BlockPos.getX(k), z = net.minecraft.core.BlockPos.getZ(k);
      return x == 0 || x == 15 || z == 0 || z == 15;
   }

   private Map<Long, BlockState> laid(boolean hangs) {
      return this.laid(hangs, 0);
   }

   private Map<Long, BlockState> laid(boolean hangs, int islet) {
      Map<Long, BlockState> set = new HashMap<>();
      RockFaces.lay(new RockBeds(3L), new RockFaces.Land() {
         @Override
         public int top(int x, int z) {
            return x < 8 ? 100 : 70;
         }

         @Override
         public BlockState at(int x, int y, int z) {
            return block(x, y, z);
         }

         @Override
         public void set(int x, int y, int z, BlockState state) {
            set.put(net.minecraft.core.BlockPos.asLong(x, y, z), state);
         }

         @Override
         public int islet(int x, int z) {
            return islet;
         }

         @Override
         public boolean hangs(int x, int z) {
            return hangs;
         }
      }, 0, 0, 60);
      return set;
   }

   @Test
   @DisplayName("Only the wall's own rock is changed: no soil, no ore, nothing behind it, nothing under level ground")
   void facesAlone() {
      Map<Long, BlockState> set = this.laid(false);
      assertTrue(set.size() > 80, "laid " + set.size());
      set.keySet().forEach(k -> {
         int x = net.minecraft.core.BlockPos.getX(k), y = net.minecraft.core.BlockPos.getY(k), z = net.minecraft.core.BlockPos.getZ(k);
         assertEquals(Blocks.STONE.defaultBlockState(), block(x, y, z));
         assertTrue(x == 7 && y > 70, "at " + x + " " + y);
      });
      assertTrue(set.values().stream().distinct().count() >= 3);
   }

   @Test
   @DisplayName("A little islet's walls are overgrown, the rocks at its foot dark")
   void islets() {
      Map<Long, BlockState> wall = this.laid(false, 1), foot = this.laid(false, 2);
      assertTrue(wall.containsValue(Blocks.MOSSY_COBBLESTONE.defaultBlockState()) && wall.containsValue(Blocks.STONE.defaultBlockState()) && !wall.containsValue(Blocks.BLACKSTONE.defaultBlockState()));
      assertTrue(foot.containsValue(Blocks.SMOOTH_BASALT.defaultBlockState()) && foot.containsValue(Blocks.TUFF.defaultBlockState()) && !foot.containsValue(Blocks.STONE.defaultBlockState()));
   }

   @Test
   @DisplayName("Where the land hangs over, the back and the roof of the hollow too")
   void underneath() {
      Map<Long, BlockState> set = this.laid(true);
      assertTrue(set.keySet().stream().anyMatch(k -> net.minecraft.core.BlockPos.getX(k) == 4), "not the back");
      assertTrue(set.keySet().stream().anyMatch(k -> net.minecraft.core.BlockPos.getY(k) == 85 && net.minecraft.core.BlockPos.getX(k) < 7), "not the roof");
      assertTrue(set.keySet().stream().allMatch(k -> net.minecraft.core.BlockPos.getX(k) >= 4 && net.minecraft.core.BlockPos.getX(k) <= 7), "inside the rock");
   }

   @Test
   @DisplayName("In chalk country the bare rock is white, its level tops too; no soil, no ore")
   void chalk() {
      Map<Long, BlockState> set = new HashMap<>();
      RockFaces.lay(new RockBeds(3L), new RockFaces.Land() {
         @Override
         public int top(int x, int z) {
            return x < 8 ? 100 : 70;
         }

         @Override
         public BlockState at(int x, int y, int z) {
            // (the foot of the wall bare rock)
            return x >= 8 && y <= 70 ? Blocks.STONE.defaultBlockState() : block(x, y, z);
         }

         @Override
         public void set(int x, int y, int z, BlockState state) {
            set.put(net.minecraft.core.BlockPos.asLong(x, y, z), state);
         }

         @Override
         public int islet(int x, int z) {
            return 0;
         }

         @Override
         public boolean hangs(int x, int z) {
            return false;
         }

         @Override
         public Chalk chalk(int x, int z) {
            return new Chalk(77L, (a, b) -> 0.0F);
         }
      }, 0, 0, 60);
      int white = 0, level = 0, all = 0;
      for (var e : set.entrySet()) {
         int x = net.minecraft.core.BlockPos.getX(e.getKey()), y = net.minecraft.core.BlockPos.getY(e.getKey());
         // (the hollow in the wall is white inside too)
         if (edge(e.getKey())) {
            continue;
         }
         assertTrue(x == 7 && y > 70 && y <= 98 && y != 90 || x >= 8 && y == 70 || x >= 4 && x < 8 && y >= 79 && y <= 85, x + " " + y);
         all++;
         white += e.getValue().is(Blocks.CALCITE) ? 1 : 0;
         level += x >= 8 ? 1 : 0;
      }
      assertTrue(white > 0.7 * all, white + " white of " + all);
      assertTrue(level > 80, "level " + level);
   }

   @Test
   @DisplayName("Chalk is white in the notch the sea has cut at its foot too, where the land is not counted as hanging over (88 foot blocks grey at 89283 66 -4669, world 66)")
   void chalkNotch() {
      Map<Long, BlockState> set = new HashMap<>();
      RockFaces.lay(new RockBeds(3L), new RockFaces.Land() {
         @Override
         public int top(int x, int z) {
            return x < 8 ? 100 : 62;
         }

         @Override
         public BlockState at(int x, int y, int z) {
            boolean rock = x < 8 ? y <= 100 && !(x >= 5 && y > 62 && y < 68) : y <= 62;
            return (rock ? Blocks.STONE : Blocks.AIR).defaultBlockState();
         }

         @Override
         public void set(int x, int y, int z, BlockState state) {
            set.put(net.minecraft.core.BlockPos.asLong(x, y, z), state);
         }

         @Override
         public int islet(int x, int z) {
            return 0;
         }

         @Override
         public boolean hangs(int x, int z) {
            return false;
         }

         @Override
         public Chalk chalk(int x, int z) {
            return new Chalk(77L, (a, b) -> 0.0F);
         }
      }, 0, 0, 55);
      int grey = 0;
      for (int z = 2; z < 14; z++) {
         for (int y = 63; y < 68; y++) {
            grey += set.containsKey(net.minecraft.core.BlockPos.asLong(4, y, z)) ? 0 : 1;
         }
      }
      assertEquals(0, grey, "grey blocks at the back of the notch");
      assertTrue(set.keySet().stream().allMatch(k -> net.minecraft.core.BlockPos.getX(k) >= 4 || net.minecraft.core.BlockPos.getY(k) == 100 || edge(k)), "inside the rock");
      // (the next chunk may dig its own notch only after this one is laid)
      for (int y = 63; y < 68; y++) {
         assertTrue(set.containsKey(net.minecraft.core.BlockPos.asLong(3, y, 0)) && set.containsKey(net.minecraft.core.BlockPos.asLong(3, y, 15)), "grey at the chunk's edge " + y);
      }
   }

   @Test
   @DisplayName("no bed of rock, nor an islet's wall, is mud or earth (the user, world 68: \"looks muddy\")")
   void noMud() {
      for (int islet = 0; islet < 3; islet++) {
         for (BlockState s : this.laid(true, islet).values()) {
            org.junit.jupiter.api.Assertions.assertFalse(s.is(Blocks.PACKED_MUD) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.DIRT), s.toString());
         }
      }
   }

   @Test
   @DisplayName("Rock that has to match a grey cliff is grey, in beds, in a world without beds plain stone (the user, world 70: black basalt pools under a grey cliff)")
   void greys() {
      RockBeds beds = new RockBeds(3L);
      Map<net.minecraft.world.level.block.Block, Integer> seen = new HashMap<>();
      for (int y = -10; y < 90; y++) {
         for (int x = 0; x < 200; x += 7) {
            BlockState s = RockFaces.grey(beds, x, y, 3 * x);
            assertTrue(s.is(Blocks.STONE) || s.is(Blocks.ANDESITE) || s.is(Blocks.TUFF) || s.is(Blocks.DEEPSLATE) || s.is(Blocks.DIORITE), s.toString());
            seen.merge(s.getBlock(), 1, Integer::sum);
         }
      }
      assertTrue(seen.size() >= 3 && seen.containsKey(Blocks.STONE), seen.toString());
      assertTrue(RockFaces.grey(null, 1, 2, 3).is(Blocks.STONE));
   }
}
