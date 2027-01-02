package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the carving leaves: no rock without support round the blocks it changed. */
class ArchFillTest {
   private static final int SEA_LEVEL = 63;

   private static long key(int x, int y, int z) {
      return ((long) x & 0x3FFFFFL) << 42 | ((long) z & 0x3FFFFFL) << 20 | (y & 0xFFFFF);
   }

   @Test
   @DisplayName("Once the chunks round it are carved, nothing small is left floating in a chunk or on its edge; what holds on stays")
   void edgesSwept() {
      java.util.Set<Long> rock = new java.util.HashSet<>();
      ArchFill.Blocks blocks = new ArchFill.Blocks() {
         public boolean solid(int x, int y, int z) {
            return y <= 40 || rock.contains(key(x, y, z));
         }

         public void fill(int x, int y, int z) {
            rock.add(key(x, y, z));
         }

         public void open(int x, int y, int z, boolean underSea) {
            rock.remove(key(x, y, z));
         }
      };
      // one block alone on the edge, three across it, a ledge on a wall standing past it, and a bit in the middle
      blocks.fill(0, 72, 4);
      for (int x = 14; x <= 16; x++) {
         blocks.fill(x, 80, 9);
      }
      blocks.fill(15, 70, 2);
      blocks.fill(8, 75, 8);
      for (int y = 41; y <= 90; y++) {
         blocks.fill(16, y, 2);
      }
      assertEquals(5, ArchFill.sweep(0, 0, SEA_LEVEL, blocks, (x, z) -> 90));
      assertFalse(blocks.solid(0, 72, 4));
      assertFalse(blocks.solid(16, 80, 9), "its part past the edge goes with it");
      assertTrue(blocks.solid(15, 70, 2), "the ledge stays");
   }

   @Test
   @DisplayName("A thin post between a sea cave and an overhang's hollow goes, the thick land over it stays: no shaft up through it (109385 -4349)")
   void noShaftOverAPost() {
      // land up to y 92, opened by the sea to y 70 but for a post two blocks thick
      java.util.Set<Long> open = new java.util.HashSet<>();
      ArchFill.Opened opened = (x, y, z) -> y >= 60 && y <= 70 && !(x >= 7 && x <= 8 && z >= 7 && z <= 8);
      ArchFill.Blocks blocks = new ArchFill.Blocks() {
         public boolean solid(int x, int y, int z) {
            return y <= 92 && !opened.at(x, y, z) && !open.contains(key(x, y, z));
         }

         public void fill(int x, int y, int z) {
         }

         public void open(int x, int y, int z, boolean underSea) {
            open.add(key(x, y, z));
         }
      };
      ArchFill.coast(0, 0, -64, 319, SEA_LEVEL, blocks, (x, z) -> x < 0 ? 62 : 92 - 20 * (x == 1 && z == 1 ? 1 : 0), opened);
      assertFalse(blocks.solid(7, 66, 7), "the post");
      for (int y = 74; y <= 92; y++) {
         assertTrue(blocks.solid(7, y, 7) && blocks.solid(8, y, 8), "a shaft over the post at " + y);
      }
   }

   @Test
   @DisplayName("Rock left with no support round the changed blocks is taken away; rock that holds on stays")
   void noLooseRock() {
      // a world of air over sea water at the sea's level with a floor at y 40; a bit of rock of two blocks floats at y 60 next to a
      // block an opening took away, a pillar stands on the floor next to another, and a roof spans across the chunk's edge
      java.util.Map<Long, Character> b = new java.util.HashMap<>();
      ArchFill.Blocks blocks = new ArchFill.Blocks() {
         char at(int x, int y, int z) {
            Character c = b.get(key(x, y, z));
            return c != null ? c : y <= 40 ? 'S' : y < SEA_LEVEL ? 'W' : '.';
         }

         public boolean solid(int x, int y, int z) {
            return this.at(x, y, z) == 'S';
         }

         public void fill(int x, int y, int z) {
            b.put(key(x, y, z), 'S');
         }

         public void open(int x, int y, int z, boolean underSea) {
            b.put(key(x, y, z), underSea ? 'W' : '.');
         }
      };
      blocks.fill(5, 60, 5);
      blocks.fill(5, 61, 5);
      for (int y = 41; y <= 70; y++) {
         blocks.fill(10, y, 10);
      }
      for (int x = 0; x <= 15; x++) {
         blocks.fill(x, 80, 3);
      }
      List<long[]> changed = new ArrayList<>(List.of(new long[] {6, 60, 5}, new long[] {11, 70, 10}, new long[] {7, 79, 3}));
      int removed = ArchFill.loose(changed, 0, 0, -64, 319, SEA_LEVEL, blocks);
      assertEquals(2, removed, "the two blocks floating at y 60");
      assertFalse(blocks.solid(5, 60, 5));
      assertFalse(blocks.solid(5, 61, 5));
      assertTrue(blocks.solid(10, 70, 10), "the pillar on the floor stays");
      assertTrue(blocks.solid(7, 80, 3), "the roof reaching over the chunk's edge stays");
      // a bit at the chunk's edge with nothing beyond it (the ground there is low) is taken away too; with ground beyond, it stays
      blocks.fill(0, 64, 8);
      blocks.fill(0, 65, 8);
      assertEquals(0, ArchFill.loose(List.of(new long[] {1, 64, 8}), 0, 0, -64, 319, SEA_LEVEL, blocks, new Headland[0], (x, z) -> 70));
      assertTrue(blocks.solid(0, 64, 8), "held by the ground across the edge");
      assertEquals(2, ArchFill.loose(List.of(new long[] {1, 64, 8}), 0, 0, -64, 319, SEA_LEVEL, blocks, new Headland[0], (x, z) -> 40));
      assertFalse(blocks.solid(0, 64, 8), "nothing across the edge holds it");
   }

   /** A world of blocks given by a ground height per column: rock up to it, water to the sea's level; changes kept aside. */
   private static final class Columns implements ArchFill.Blocks, ArchFill.Ground {
      final java.util.function.IntBinaryOperator ground;
      final java.util.Map<Long, Boolean> changed = new java.util.HashMap<>();
      final java.util.Set<Long> extra = new java.util.HashSet<>();

      Columns(java.util.function.IntBinaryOperator ground) {
         this.ground = ground;
      }

      @Override
      public int top(int x, int z) {
         return this.ground.applyAsInt(x, z);
      }

      @Override
      public boolean solid(int x, int y, int z) {
         Boolean c = this.changed.get(key(x, y, z));
         return c != null ? c : y <= this.top(x, z) || this.extra.contains(key(x, y, z));
      }

      @Override
      public void fill(int x, int y, int z) {
         this.changed.put(key(x, y, z), true);
      }

      @Override
      public void open(int x, int y, int z, boolean underSea) {
         this.changed.put(key(x, y, z), false);
      }
   }

   private static final int SEA_Y = SEA_LEVEL - 1;

   @Test
   @DisplayName("No wave wear on the coast: a cliff by open sea keeps its face whole at the water and over it")
   void noWaveWear() {
      Columns open = new Columns((x, z) -> x < 0 ? 100 : 50);
      ArchFill.coast(0, 0, -64, 319, SEA_LEVEL, open, open);
      ArchFill.coast(-16, 0, -64, 319, SEA_LEVEL, open, open);
      for (int z = 0; z < 16; z++) {
         for (int y = SEA_Y - 2; y <= 99; y++) {
            assertTrue(open.solid(-1, y, z) && open.solid(-2, y, z), "the face worn at " + y + " " + z);
         }
      }
   }

   @Test
   @DisplayName("A thin pillar or wall inside a cave under the land is no wall of the coast: it stays, and the land over it (world 51, 98100 -2341)")
   void cavesUnderLandLeftAlone() {
      // land up to y 75; a flooded cavern from y 50 to 60 in it, a pillar 3 thick and a wall 2 thick standing in it
      Columns w = new Columns((x, z) -> 75);
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            boolean pillar = x >= 4 && x <= 6 && z >= 6 && z <= 8, wall = x == 11 || x == 12;
            for (int y = 50; y <= 60 && !pillar && !wall; y++) {
               w.open(x, y, z, true);
            }
         }
      }
      ArchFill.coast(0, 0, -64, 319, SEA_LEVEL, w, w);
      for (int y = 50; y <= 75; y++) {
         assertTrue(w.solid(5, y, 7), "the pillar or the land over it taken at " + y);
         assertTrue(w.solid(11, y, 7), "the wall or the land over it taken at " + y);
      }
   }

   @Test
   @DisplayName("The shell of a cliff before a cave stays: only what stands thin in the open is taken")
   void shellBeforeACaveKept() {
      // the sea floor at y 50 west of x = 6, land up to y 75 from there; a cave behind the first two blocks of the cliff
      Columns w = new Columns((x, z) -> x < 6 ? 50 : 75);
      for (int z = 0; z < 16; z++) {
         for (int x = 8; x < 14; x++) {
            for (int y = 55; y <= 64; y++) {
               w.open(x, y, z, y < SEA_LEVEL);
            }
         }
      }
      ArchFill.coast(0, 0, -64, 319, SEA_LEVEL, w, w);
      for (int y = 55; y <= 75; y++) {
         assertTrue(w.solid(6, y, 7), "the cliff's face taken at " + y);
      }
   }

   @Test
   @DisplayName("No wall or post under 4 thick within 12 of the sea's level: thin ones taken away, thick ones and the land kept")
   void noThinWalls() {
      // the sea floor at y 50; a cliff west of x = 0; a wall 2 thick at x 8-9 up to y 70; a post at (4, 4) up to y 74; a wall 5 thick
      // at x 11-15 up to y 70
      Columns w = new Columns((x, z) -> x < 0 ? 100 : (x == 8 || x == 9) ? 70 : (x == 4 && z == 4) ? 74 : x >= 11 ? 70 : 50);
      ArchFill.coast(0, 0, -64, 319, SEA_LEVEL, w, (x, z) -> x < 0 ? 100 : x > 15 ? 70 : w.top(x, z));
      for (int z = 0; z < 16; z++) {
         for (int y = SEA_Y - 10; y <= SEA_Y + 8; y++) {
            assertFalse(w.solid(8, y, z) || w.solid(9, y, z), "the thin wall left at " + y + " " + z);
            assertTrue(w.solid(14, y, z), "the thick wall taken at " + y + " " + z);
         }
         assertTrue(w.solid(-1, SEA_Y + 5, z), "the cliff taken at " + z);
      }
      for (int y = SEA_Y - 10; y <= 74; y++) {
         assertFalse(w.solid(4, y, 4), "the post left at " + y);
      }
      assertTrue(w.solid(8, 50, 3), "the sea floor taken");
      // a thick rock standing in the sea keeps its corners (a short run across a corner is no thin wall)
      Columns rock = new Columns((x, z) -> x >= 3 && x <= 12 && z >= 3 && z <= 12 ? 74 : 50);
      ArchFill.coast(0, 0, -64, 319, SEA_LEVEL, rock, rock);
      for (int y = SEA_Y - 10; y <= 74; y++) {
         assertTrue(rock.solid(3, y, 3) && rock.solid(12, y, 12) && rock.solid(3, y, 12) && rock.solid(12, y, 3), "a corner of the rock taken at " + y);
      }
      // along any coast, a cliff patch or not
      Columns plain = new Columns((x, z) -> x < 0 ? 100 : (x == 4 && z == 4) ? 74 : 50);
      ArchFill.coast(0, 0, -64, 319, SEA_LEVEL, plain, plain);
      assertFalse(plain.solid(4, SEA_Y + 4, 4), "a post left off the cliff patches");
      assertTrue(plain.solid(-1, SEA_Y + 1, 5), "a coast off the patches worn");
   }

   @Test
   @DisplayName("No single stone is left hanging on the roof of what was carved (world 59, 97746 78 -3795); what stands on rock or is held by more stays")
   void noNubs() {
      java.util.Set<Long> rock = new java.util.HashSet<>();
      for (int x = 0; x < 16; x++) {
         for (int z = 0; z < 16; z++) {
            for (int y = 80; y < 84; y++) {
               rock.add(net.minecraft.core.BlockPos.asLong(x, y, z));
            }
         }
      }
      long nub = net.minecraft.core.BlockPos.asLong(5, 79, 5), stands = net.minecraft.core.BlockPos.asLong(9, 70, 9);
      rock.add(nub);
      rock.add(stands);
      rock.add(net.minecraft.core.BlockPos.asLong(9, 69, 9));
      ArchFill.Blocks b = new ArchFill.Blocks() {
         @Override
         public boolean solid(int x, int y, int z) {
            return rock.contains(net.minecraft.core.BlockPos.asLong(x, y, z));
         }

         @Override
         public void fill(int x, int y, int z) {
         }

         @Override
         public void open(int x, int y, int z, boolean underSea) {
            rock.remove(net.minecraft.core.BlockPos.asLong(x, y, z));
         }
      };
      java.util.List<long[]> changed = new java.util.ArrayList<>(java.util.List.of(new long[] {5, 78, 5}, new long[] {6, 79, 5}, new long[] {9, 71, 9}));
      ArchFill.nubs(changed, 0, 0, 63, b, (x, z) -> 83, (x, y, z) -> false);
      org.junit.jupiter.api.Assertions.assertFalse(rock.contains(nub), "a stone left hanging");
      org.junit.jupiter.api.Assertions.assertTrue(rock.contains(stands), "one standing on rock gone");
      org.junit.jupiter.api.Assertions.assertEquals(16 * 16 * 4 + 2, rock.size(), "the roof itself worn");
   }
}
