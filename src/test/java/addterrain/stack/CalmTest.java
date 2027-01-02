package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Gentle ground has no lone blocks and scratches (the desert of world 56, 104658 5530); cliffs, steep slopes and all that is larger stay as they are. */
class CalmTest {
   private static final int N = 128;
   private static final float UNIT = 1.0F / 320.0F, SEA = 63.0F * UNIT;

   private interface Land {
      double at(int x, int z);
   }

   private static double[] after(Land land) {
      Cell[] cells = new Cell[N * N];
      for (int i = 0; i < cells.length; i++) {
         cells[i] = new Cell();
         cells[i].height = SEA + (float) land.at(i % N, i / N) * UNIT;
      }
      FineTiles.calm(cells, N, UNIT, SEA);
      double[] out = new double[N * N];
      for (int i = 0; i < out.length; i++) {
         out[i] = (cells[i].height - SEA) / UNIT;
      }
      return out;
   }

   private static double[] before(Land land) {
      double[] out = new double[N * N];
      for (int i = 0; i < out.length; i++) {
         out[i] = land.at(i % N, i / N);
      }
      return out;
   }

   /** Columns that stand over or lie under three of their four neighbours, in whole blocks. */
   private static int lone(double[] h) {
      int lone = 0;
      for (int z = 8; z < N - 8; z++) {
         for (int x = 8; x < N - 8; x++) {
            int i = z * N + x, up = 0, down = 0;
            for (int j : new int[] {i - 1, i + 1, i - N, i + N}) {
               up += Math.floor(h[j]) > Math.floor(h[i]) ? 1 : 0;
               down += Math.floor(h[j]) < Math.floor(h[i]) ? 1 : 0;
            }
            lone += up > 2 || down > 2 ? 1 : 0;
         }
      }
      return lone;
   }

   private static double noise(int x, int z) {
      return addterrain.arches.ArchNoise.unit(5L, x, z) - 0.5;
   }

   @Test
   @DisplayName("Scratches of half a block on gentle ground are gone")
   void gentle() {
      Land land = (x, z) -> 20.0 + 0.08 * x + 2.0 * Math.sin(z / 25.0) + 0.9 * noise(x, z);
      int was = lone(before(land)), now = lone(after(land));
      System.out.println("calm: lone columns " + was + " to " + now);
      assertTrue(was > 500, "the land has none to begin with: " + was);
      assertTrue(now * 12 < was, was + " lone columns, still " + now);
   }

   @Test
   @DisplayName("A cliff, a steep slope, a boulder and the sea floor stay as they are")
   void kept() {
      Land land = (x, z) -> z < 40 ? (x < 64 ? 10.0 : 24.0) : z < 80 ? 5.0 + 1.1 * x + 0.8 * noise(x, z) : z < 100 ? (Math.hypot(x - 64, z - 90) < 3.0 ? 14.0 : 10.0) : -6.0 + 0.8 * noise(x, z);
      double[] was = before(land), now = after(land);
      for (int z = 8; z < N - 8; z++) {
         for (int x = 8; x < N - 8; x++) {
            if (Math.abs(z - 40) > 6 && Math.abs(z - 80) > 6 && Math.abs(z - 100) > 6) {
               assertEquals(was[z * N + x], now[z * N + x], 0.3, "at " + x + " " + z);
            }
         }
      }
   }
}
