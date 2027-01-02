package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Water under the sea's level with land all round it is a lake, not the sea (world 60, 116092 -2547: "temperate deep ocean" in the middle of a continent). */
class InlandWaterTest {
   private int read;

   /** A coast along x = 3000, the sea beyond; a lake 900 across at (0, 0); a bay joined to the sea by a strait 120 wide. */
   private float land(double x, double z) {
      this.read++;
      if (x > 3000.0 || Math.hypot(x, z) < 450.0 || Math.hypot(x - 1900.0, z - 2000.0) < 350.0 || x > 1900.0 && Math.abs(z - 2000.0) < 60.0) {
         return -30.0F;
      }
      return 12.0F;
   }

   @Test
   @DisplayName("A hollow with land all round is inland water, the sea and a bay joined to it are not")
   void lakesAreNoSea() {
      InlandWater water = new InlandWater(this::land, null);
      assertTrue(water.at(0.0, 0.0));
      assertTrue(water.at(440.0, 10.0), "to its very edge");
      assertFalse(water.at(3400.0, 500.0), "the sea");
      assertFalse(water.at(3003.0, 500.0), "the sea's edge");
      assertFalse(water.at(1900.0, 2000.0), "a bay");
      assertFalse(water.at(2500.0, 2000.0), "its strait");
   }

   @Test
   @DisplayName("A lake's floor slopes from its shore, no wall at it, and is no deeper than the hollow; its islets have no arches")
   void lakeFloor() {
      float before = BigPass.lakeFloor(-47.0F, 0.0, 0.0);
      assertTrue(before > -1.5F && before < 0.0F, "at the shore " + before);
      for (int d = 1; d < 400; d++) {
         float h = BigPass.lakeFloor(-47.0F, d, 0.0);
         assertTrue(h <= before && before - h < 1.3F, d + " out: " + before + " to " + h);
         before = h;
      }
      assertTrue(before < -15.0F && before > -35.0F, "in the middle " + before);
      assertEquals(-3.0F, BigPass.lakeFloor(-3.0F, 200.0, 0.0), 0.01F);
      Shore shore = new Shore((x, z) -> Math.hypot(x, z) < 900.0 ? -30.0F : 12.0F, (x, z) -> 0.0);
      int isles = 0;
      for (long seed = 0; seed < 40; seed++) {
         Isles lakes = Isles.ofLakes(seed, 62, (x, z) -> Math.hypot(x, z) < 900.0 ? -30.0F : 12.0F, shore);
         for (int k = 0; k < 9; k++) {
            for (Isle i : lakes.square(k % 3 - 1, k / 3 - 1)) {
               isles++;
               assertTrue(i.arch == null && i.kind != Isle.Kind.PEAK && i.kind != Isle.Kind.GREAT, "" + i);
            }
         }
      }
      assertTrue(isles > 20, "islets " + isles);
   }

   @Test
   @DisplayName("The same whoever asks first, and the sea is not looked through again for every place")
   void theSameWhoeverAsks() {
      InlandWater a = new InlandWater(this::land, null), b = new InlandWater(this::land, null);
      for (int k = 0; k < 4000; k++) {
         double x = -700 + 97 * k % 4600, z = -700 + 61 * k % 3500;
         if (this.land(x, z) <= 0.0F) {
            a.at(x, z);
         }
      }
      for (int k = 3999; k >= 0; k--) {
         double x = -700 + 97 * k % 4600, z = -700 + 61 * k % 3500;
         if (this.land(x, z) <= 0.0F) {
            assertEquals(a.at(x, z), b.at(x, z), x + " " + z);
         }
      }
      this.read = 0;
      InlandWater c = new InlandWater(this::land, null);
      c.at(3400.0, 500.0);
      int first = this.read;
      for (int k = 0; k < 200; k++) {
         c.at(3400.0 + k, 500.0);
      }
      assertTrue(this.read <= first + 200, first + " then " + this.read);
      assertTrue(first < 4 * InlandWater.MOST, "read " + first);
   }

   /** The sea beyond x = 1000; a lake (radius 200) up to 20 blocks from it, and a second one joined to it by a winding channel 24 wide. */
   private static float shores(double x, double z) {
      boolean channel = x > 500.0 && x < 1010.0 && Math.abs(z - 2000.0 - 40.0 * Math.sin(x / 40.0)) < 12.0 * Math.hypot(1.0, Math.cos(x / 40.0));
      return x > 1000.0 || Math.hypot(x - 780.0, z) < 200.0 || Math.hypot(x - 400.0, z - 2000.0) < 200.0 || channel ? -20.0F : 8.0F;
   }

   @Test
   @DisplayName("One water is one thing to its edges: a lake close by the sea is lake all over, and one joined to the sea by a narrow channel is sea (world 60, 115800 97 and 116864 825)")
   void noLineThroughAWater() {
      InlandWater water = new InlandWater(InlandWaterTest::shores, null);
      int wrong = 0;
      for (int z = -200; z <= 2200; z += 3) {
         for (int x = 180; x < 1100; x += 3) {
            if (shores(x, z) <= 0.0F) {
               boolean lake = Math.hypot(x - 780.0, z) < 200.0;
               wrong += water.at(x, z) == lake ? 0 : 1;
            }
         }
      }
      assertEquals(0, wrong);
   }

   @Test
   @DisplayName("Land falls gently to a lake: no wall on its shore, high land kept from some way off, never raised (world 67, 108212 10754)")
   void banks() {
      int steep = 0, places = 0;
      double high = 0.0;
      for (int z = 0; z < 3000; z += 7) {
         float before = LakeBanks.apply(70.0F, 0.0, 0.0, z);
         assertTrue(before < 2.5F, "a wall at the water: " + before);
         for (int x = 1; x < 200; x++) {
            float h = LakeBanks.apply(70.0F, x, x, z);
            places++;
            steep += h - before > 2.0F && x < 60 ? 1 : 0;
            assertTrue(h <= 70.0F && LakeBanks.apply(0.8F, x, x, z) <= 0.8F && LakeBanks.apply(0.8F, x, x, z) > 0.5F);
            high += x == 30 ? h : 0.0;
            before = h;
         }
         assertTrue(LakeBanks.apply(70.0F, LakeBanks.FAR, 200.0, z) == 70.0F);
      }
      high /= 3000 / 7 + 1;
      System.out.printf("BANKS %d of %d steps steep, %.1f high thirty blocks off%n", steep, places, high);
      assertTrue(steep * 200 < places, steep + " steep");
      assertTrue(high > 8.0 && high < 24.0, "thirty blocks off " + high);
   }

   @Test
   @DisplayName("Where the slope from a lake meets the high land it is rounded, no step and no bumps (World 67, lake at 108212 10754)")
   void banksMeetTheLand() {
      int steps = 0, n = 0;
      for (int z = 0; z < 3000; z += 7) {
         for (int x = 2; x < 170; x++) {
            float a = LakeBanks.apply(45.0F, x - 1, x - 1, z), b = LakeBanks.apply(45.0F, x, x, z);
            n++;
            steps += Math.abs(b - a) > 1.7F || a - b > 0.6F ? 1 : 0;
         }
      }
      System.out.println("BANKS meet: " + steps + " steps of " + n);
      assertTrue(steps * 500 < n, steps + " steps of " + n);
   }
}
