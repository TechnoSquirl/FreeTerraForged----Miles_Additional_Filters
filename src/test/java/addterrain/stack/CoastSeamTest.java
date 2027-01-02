package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The step FreeTerraForged's coast measure makes where the shallows begin (world 65, 100950 1674: a wall seven blocks high under water). */
class CoastSeamTest {
   /** FreeTerraForged's own (UpliftContinentGenerator.getCoastalDistanceValue), cliff and bay its noises' values there. */
   private static float ftf(float d, float shallow, float inland, float cliff, float bay) {
      if (d > shallow && d < inland) {
         float alpha = d / inland;
         d = d * cliff + (d - d * cliff) * alpha;
         if (d < shallow) {
            d = shallow * bay;
         }
      }
      return d;
   }

   @Test
   @DisplayName("The measure rises without a step from the deep sea to the inland, however the noises stand")
   void noStep() {
      for (float[] p : new float[][] {{0.3565F, 1.0F}, {0.4691F, 1.0F}, {0.0718F, 0.465F}}) {
         for (float cliff : new float[] {0.0F, 0.3F, 0.7F, 0.9F, 1.0F}) {
            for (float bay : new float[] {0.8F, 0.9F, 1.0F}) {
               float step = p[0] / 2000.0F, before = Float.NaN, most = 0.0F;
               for (float d = 0.5F * p[0]; d < p[1]; d += step) {
                  float v = CoastSeam.at(d, ftf(d, p[0], p[1], cliff, bay), p[0], p[1], cliff);
                  most = Float.isNaN(before) ? 0.0F : Math.max(most, Math.abs(v - before));
                  before = v;
               }
               assertTrue(most < 4.0F * step, "shallows from " + p[0] + ", cliff " + cliff + ", bay " + bay + ": a step of " + most / step + " times the way");
            }
         }
      }
   }

   @Test
   @DisplayName("Out in the deep, on land and in the middle of a bay it stays FreeTerraForged's")
   void elsewhere() {
      assertEquals(0.2F, CoastSeam.at(0.2F, 0.2F, 0.3565F, 1.0F, 0.4F));
      assertEquals(0.8F, CoastSeam.at(0.9F, 0.8F, 0.3565F, 1.0F, 0.4F));
      float bay = ftf(0.43F, 0.3565F, 1.0F, 0.0F, 0.9F);
      assertEquals(bay, CoastSeam.at(0.43F, bay, 0.3565F, 1.0F, 0.0F), 1.0E-6F);
   }
}
