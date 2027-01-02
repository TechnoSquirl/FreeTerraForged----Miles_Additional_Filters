package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.stack.Isle;
import addterrain.stack.IslesTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The arches of the islands: here the lopsided ones are, and none of them leaves loose rock or a closed hole. */
class IsleArchesTest {
   @Test
   @DisplayName("Islands have arches, lopsided ones among them: open through, rock over the hole, both legs in the sea")
   void archesOnIsles() {
      int arches = 0, leaning = 0, shut = 0, thin = 0, legless = 0, great = 0;
      for (Isle i : IslesTest.some(1000)) {
         Headland h = i.arch;
         if (h == null) {
            continue;
         }
         arches++;
         great += 2 * h.openings[0].halfWidth() > 40.0 ? 1 : 0;
         leaning += h.leaning ? 1 : 0;
         ArchFill.Ground ground = (x, z) -> h.seaY + (int) Math.round(Math.max(-20.0, Math.max(i.height(x, z), h.height(x, z, i.height(x, z)))));
         Headland.Fit fit = h.fit(ground);
         Headland.Opening o = h.openings[0];
         boolean through = true;
         for (double v = -h.halfWidth(o.u(), -1) - 5; v <= h.halfWidth(o.u(), 1) + 5; v += 1.0) {
            double up = 4.0;
            int[] p = h.at(o.u() + o.lean() * v + h.slant() * (h.seaY + up - o.sillY()), v);
            int y = (int) (h.seaY + up);
            through &= y > ground.top(p[0], p[1]) || h.inOpening(p[0], y, p[1], fit);
         }
         shut += through ? 0 : 1;
         int y = h.seaY + 4, roof = 0;
         int[] mid = h.at(o.u() + h.slant() * (0.7 * (o.apexY() - o.sillY())), 0);
         for (int k = h.seaY + 1; k <= ground.top(mid[0], mid[1]); k++) {
            roof = h.inOpening(mid[0], k, mid[1], fit) ? 0 : roof + 1;
         }
         thin += roof >= 3 ? 0 : 1;
         int[] outer = h.at(o.u() + o.halfWidth() + 0.45 * (h.length - o.u() - o.halfWidth()), 0);
         legless += ground.top(outer[0], outer[1]) >= h.seaY + 2 && !h.inOpening(outer[0], h.seaY + 2, outer[1], fit) ? 0 : 1;
      }
      System.out.printf("isle arches: %d, lopsided %d, shut %d, thin roofs %d, no outer leg %d%n", arches, leaning, shut, thin, legless);
      System.out.printf("great isle arches: %d%n", great);
      assertTrue(great >= 3 && great * 5 <= arches, great + " great ones of " + arches);
      assertTrue(arches >= 20 && leaning * 5 >= arches, arches + " arches, " + leaning + " lopsided");
      assertTrue(shut == 0 && thin * 20 <= arches && legless == 0, "shut " + shut + ", thin " + thin + ", legless " + legless);
   }

   @Test
   @DisplayName("In a deep sea an arch's foot goes on down as a slope, no wall under it (world 69, 89774 -25 -1779: sixty blocks sheer)")
   void footInDeepSea() {
      int walls = 0, n = 0;
      double most = 0.0;
      for (Isle i : IslesTest.some(1000)) {
         Headland h = i.arch;
         if (h == null) {
            continue;
         }
         for (double turn = -1.2; turn <= 1.2; turn += 0.3) {
            double before = Double.NaN;
            for (double r = 0.0; r < 110.0; r++) {
               int[] p = h.place(h.length + r * Math.cos(turn), r * Math.sin(turn));
               double own = i.height(p[0], p[1]), at = Math.max(-82.0, Math.max(own, h.height(p[0], p[1], own)));
               if (!Double.isNaN(before) && at < -6.0 && before < -6.0) {
                  n++;
                  walls += Math.abs(at - before) > 6.0 ? 1 : 0;
                  most = Math.max(most, Math.abs(at - before));
               }
               before = at;
            }
         }
      }
      System.out.printf("isle arches in the deep: %d walls of %d steps, the greatest %.1f%n", walls, n, most);
      assertTrue(n > 1000 && walls == 0, walls + " walls of " + n + ", the greatest " + most);
   }
}
