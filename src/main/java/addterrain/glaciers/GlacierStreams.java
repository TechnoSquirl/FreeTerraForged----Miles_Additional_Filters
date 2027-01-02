package addterrain.glaciers;

import static addterrain.glaciers.GlacierMath.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The water in and on a glacier (the fork's streams, shafts and second tunnel, on this mod's glaciers): a few streams run over the
 * ice below its snow line, thin, a rill a block wide that grows downstream, a quarter of glaciers none; each goes down into the ice
 * off to one side of the river inside and melts a winding tunnel down to it; a second tunnel joins the main one some way in from
 * the mouth. Worked out once, when the glacier is settled, on the land it was planned on.
 */
final class GlacierStreams {
   private GlacierStreams() {
   }

   /** A smaller tunnel that joins the main one some way in from the mouth, ending where the ice grows thin. */
   static void branch(Glacier g, Glacier.Laid l) {
      if (l.mouth < 30) {
         return;
      }
      int join = Math.max(2, l.mouth - 22 - (int) (10 * hash(3, 0, g.seed)));
      int far = Math.max(0, join - 6);
      double angle = Math.atan2(l.pz[far] - l.pz[join], l.px[far] - l.px[join]) + (hash(4, 0, g.seed) < 0.5F ? -0.75 : 0.75);
      int n = 30 + (int) (16 * hash(5, 0, g.seed));
      float[] bx = new float[n], bz = new float[n], bl = new float[n];
      float x = l.px[join], z = l.pz[join], level = l.level[join];
      int k = 0;
      for (; k < n; k++) {
         if (k > 2 && g.thickAt(x, z) < 8.0F) {
            // (it came out at the glacier's side)
            break;
         }
         bx[k] = x;
         bz[k] = z;
         bl[k] = level;
         double a = angle + (noise(k / 7.0F, 3.5F, g.seed + 21) - 0.5F) * 1.5;
         x += (float) Math.cos(a) * 4.0F;
         z += (float) Math.sin(a) * 4.0F;
         if (k % 4 == 3) {
            level += 1.0F;
         }
      }
      l.bx = Arrays.copyOf(bx, k);
      l.bz = Arrays.copyOf(bz, k);
      l.bl = Arrays.copyOf(bl, k);
   }

   /** The ice's surface where a stream may lie on it (on the land it was planned on). */
   static float held(Glacier g, Glacier.Laid l, int x, int z) {
      float s = GlacierShape.top(g, l, x, z, g.bedAt(x, z), new float[4]);
      return s <= Glacier.NO_ICE ? g.bedAt(x, z) : s;
   }

   /** The height water may stand at here: a block and a half below the ice, its hollows close by included. */
   static float around(Glacier g, Glacier.Laid l, float x, float z) {
      int rx = Math.round(x), rz = Math.round(z);
      float lie = held(g, l, rx, rz);
      for (int k = 0; k < 8; k++) {
         int far = k < 4 ? 2 : 5;
         lie = Math.min(lie, held(g, l, rx + (k % 4 == 0 ? far : k % 4 == 1 ? -far : 0), rz + (k % 4 == 2 ? far : k % 4 == 3 ? -far : 0)));
      }
      return (float) Math.floor(lie) - 1.5F;
   }

   /** Whether a stream already laid, other than the one it runs into, is close by. */
   static boolean beside(List<float[][]> made, float x, float z, float[][] but) {
      for (float[][] m : made) {
         for (int i = 0; m != but && i < m[0].length; i += 3) {
            if ((x - m[0][i]) * (x - m[0][i]) + (z - m[1][i]) * (z - m[1][i]) < 22.0F * 22.0F) {
               return true;
            }
         }
      }
      return false;
   }

   /** The streams over the ice and the tunnels they have melted down to the river inside it. */
   static void streams(Glacier g, Glacier.Laid l) {
      if (l.mouth < 40) {
         return;
      }
      List<float[][]> made = new ArrayList<>();
      List<float[]> shafts = new ArrayList<>();
      // above the cave (its tunnel opens over the last 24 points before the shore)
      int below = l.shore - 30;
      // (a few on each glacier, and on some none at all: a glacier criss-crossed by rivers looked like a delta)
      int count = hash(17, 41, g.seed) < 0.25F ? 0 : 2 + (int) (3.0F * hash(19, 43, g.seed));
      float d = 6.4F;
      for (int t = 0; t < 48 && made.size() < count; t++) {
         float[] shaft = null;
         float x, z, low, way;
         float[][] into = null;
         if (made.size() < 3 && t < 18) {
            // from where it goes down into the ice, off to one side of the river inside: from there it has melted a tunnel down to it
            int i = below - 20 - 16 * made.size() - 2 * (t / 3);
            if (i < 6) {
               continue;
            }
            float ox = l.pz[i - 5] - l.pz[i], oz = l.px[i] - l.px[i - 5], much = ((t + made.size()) % 2 == 0 ? 34.0F : -34.0F) / Math.max(1.0F, (float) Math.hypot(ox, oz));
            x = l.px[i] + ox * much;
            z = l.pz[i] + oz * much;
            if (g.thickAt(x, z) < 9.0F) {
               continue;
            }
            float lie = around(g, l, x, z);
            if (lie < l.level[i] + 12.0F) {
               continue;
            }
            low = lie;
            way = (float) Math.atan2(l.pz[i - 5] - l.pz[i], l.px[i - 5] - l.px[i]) + (t % 3 == 0 ? -0.9F : t % 3 == 1 ? 0.9F : 0.3F);
            shaft = new float[] {x, z, i, low, (float) Math.cos(way), (float) Math.sin(way)};
         } else {
            // a side stream: from part of the way up another
            if (made.isEmpty()) {
               continue;
            }
            into = made.get((int) (hash(t, 32, g.seed) * made.size()));
            int at = (int) (into[0].length * (0.2F + 0.45F * hash(t, 33, g.seed)));
            if (at < 4) {
               continue;
            }
            x = into[0][at];
            z = into[1][at];
            low = into[2][at];
            way = (float) Math.atan2(into[1][at - 4] - z, into[0][at - 4] - x) + (hash(t, 34, g.seed) < 0.5F ? -1.0F : 1.0F) * (0.7F + 0.5F * hash(t, 35, g.seed));
         }
         int most = 420;
         float[] px = new float[most], pz = new float[most], level = new float[most];
         int n = 0, onIce = 0;
         for (; n < most; n++) {
            if (!g.onGrid(x - 2 * Glacier.CELL, z - 2 * Glacier.CELL) || !g.onGrid(x + 2 * Glacier.CELL, z + 2 * Glacier.CELL)) {
               break;
            }
            boolean thick = g.thickAt(x, z) >= 7.0F;
            float s = g.smoothAt(x, z, null);
            if (!thick && onIce == 0 && n > 100 || !thick && onIce > 0 || s > g.snowLine + 14.0F || n > 12 && beside(made, x, z, into != null && n < 26 ? into : null)) {
               break;
            }
            px[n] = x;
            pz[n] = z;
            // the ice's real surface here, its hollows and broken edges included: nothing holds a stream up above that
            float lie = Glacier.NO_ICE;
            if (n > 0) {
               lie = around(g, l, x, z);
               if (lie < low && (into != null || onIce > 6)) {
                  // the ice dips below the water this would run into: it cannot come from beyond
                  break;
               }
            }
            level[n] = lie <= Glacier.NO_ICE ? low : Math.max(low, lie);
            float a = way;
            if (thick) {
               onIce++;
               float ux = g.smoothAt(x + 2 * d, z, null) - g.smoothAt(x - 2 * d, z, null);
               float uz = g.smoothAt(x, z + 2 * d, null) - g.smoothAt(x, z - 2 * d, null);
               if (n > 20 && ux * ux + uz * uz < 0.08F) {
                  break;
               }
               // up the slope; its first stretch leads straight in from where it goes down
               float turn = (float) Math.IEEEremainder(Math.atan2(uz, ux) - way, Math.PI * 2.0);
               a = way + turn * clamp01((into == null ? onIce - 8 : n - 10) / 30.0F);
            }
            a += (noise(n / 16.0F, t * 3.7F, g.seed + 71) - 0.5F) * 2.2F + (noise(n / 5.0F, t * 5.1F, g.seed + 72) - 0.5F) * 1.0F;
            x += (float) Math.cos(a) * 2.0F;
            z += (float) Math.sin(a) * 2.0F;
         }
         if (onIce < 30) {
            continue;
         }
         // turned round to run down: it begins as a rill a block wide and a block deep, and grows with the ice it drains
         float[] ax = new float[n], az = new float[n], al = new float[n], ag = new float[n];
         float full = 1.0F;
         if (into != null) {
            float gap = 1.0E9F;
            for (int i = 0; i < into[0].length; i++) {
               float dd = (into[0][i] - px[0]) * (into[0][i] - px[0]) + (into[1][i] - pz[0]) * (into[1][i] - pz[0]);
               if (dd < gap) {
                  gap = dd;
                  full = into[3][i] * 0.8F;
               }
            }
         }
         for (int i = 0; i < n; i++) {
            ax[i] = px[n - 1 - i];
            az[i] = pz[n - 1 - i];
            ag[i] = Math.min(full, i * 2.0F / 360.0F);
         }
         // no steeper than the ice itself mostly lies (else it ran at the bottom of trenches twenty blocks deep)
         float reach = level[0];
         for (int i = 0; i < n; i++) {
            reach = i == 0 ? level[0] : Math.min(reach + 1.7F, Math.max(low, level[i] - 1.5F * ag[n - 1 - i]));
            al[n - 1 - i] = reach;
         }
         // and never uphill
         for (int i = 1; i < n; i++) {
            al[i] = Math.min(al[i], al[i - 1]);
         }
         for (int i = 0; i < n; i++) {
            al[i] = (float) Math.floor(al[i]);
         }
         made.add(new float[][] {ax, az, al, ag});
         if (shaft != null) {
            shaft[3] = al[n - 1];
            shafts.add(shaft);
         }
      }
      l.fx = new float[shafts.size()][];
      l.fz = new float[shafts.size()][];
      l.fl = new float[shafts.size()][];
      for (int i = 0; i < shafts.size(); i++) {
         down(l, shafts.get(i), below, i, made);
      }
      int n = made.size();
      l.sx = new float[n][];
      l.sz = new float[n][];
      l.sl = new float[n][];
      l.sg = new float[n][];
      for (int i = 0; i < n; i++) {
         l.sx[i] = made.get(i)[0];
         l.sz[i] = made.get(i)[1];
         l.sl[i] = made.get(i)[2];
         l.sg[i] = made.get(i)[3];
      }
   }

   /**
    * The tunnel a stream has melted from the surface down to the river inside the ice: it winds down the glacier, a block down in two
    * and a half or so, and comes in from the side. (A shaft let the water fall straight down.)
    */
   static void down(Glacier.Laid l, float[] from, int last, int which, List<float[][]> streams) {
      float lip = from[3], x = from[0], z = from[1];
      int at = (int) from[2], join = Math.min(last, at + 8);
      while (join < last && 1.15F * Math.hypot(l.px[join] - x, l.pz[join] - z) < (lip - l.level[join]) * 2.5F) {
         join++;
      }
      // out of the stream's own way, round a bend, into the river's side
      float jx = l.px[join], jz = l.pz[join], straight = (float) Math.hypot(jx - x, jz - z);
      float mx = x - from[4] * straight * 0.5F, mz = z - from[5] * straight * 0.5F;
      float most = Math.max(0.0F, (lip - l.level[join]) * 2.5F / Math.max(1.0F, straight) - 1.0F), swing = Math.min(13.0F, 4.0F + 10.0F * most);
      int n = Math.max(6, Math.round(straight * (1.1F + 0.5F * Math.min(1.0F, most)) / 3.0F));
      float[] px = new float[n + 1], pz = new float[n + 1], level = new float[n + 1];
      int salt = (int) (from[0] * 31 + from[1]);
      for (int i = 0; i <= n; i++) {
         float t = i / (float) n, a = t * t, b = 2.0F * t * (1.0F - t), c = (1.0F - t) * (1.0F - t);
         float s = swing * (float) Math.sin(Math.PI * t) * ((float) Math.sin(t * 9.4F + 2.0F * which) + (noise(i / 3.0F, which * 5.7F, salt + 25) - 0.5F));
         px[i] = a * x + b * mx + c * jx - (z - jz) / Math.max(1.0F, straight) * s;
         pz[i] = a * z + b * mz + c * jz + (x - jx) / Math.max(1.0F, straight) * s;
      }
      float[] far = new float[n + 1];
      for (int i = 1; i <= n; i++) {
         far[i] = far[i - 1] + (float) Math.hypot(px[i] - px[i - 1], pz[i] - pz[i - 1]);
      }
      for (int i = 0; i <= n; i++) {
         level[i] = (float) Math.floor(l.level[join] + (lip - l.level[join]) * far[i] / Math.max(1.0F, far[n]));
      }
      level[n] = lip;
      // where its way comes to another stream's it runs into that (a bridge of ice carried it across the other's pit)
      for (int i = n - 4, met = -1; i > 1 && met < 0; i--) {
         for (float[][] s : streams) {
            int end = s[0].length - 1;
            if (Math.hypot(s[0][end] - x, s[1][end] - z) < 3.0) {
               continue;
            }
            for (int j = 0; j <= end && met < 0; j++) {
               if (Math.hypot(s[0][j] - px[i], s[1][j] - pz[i]) < 5.0 && s[2][j] <= level[i] + 1.0F) {
                  met = i - 1;
                  px[met] = s[0][j];
                  pz[met] = s[1][j];
                  level[met] = s[2][j];
               }
            }
         }
         if (met >= 0) {
            px = Arrays.copyOfRange(px, met, n + 1);
            pz = Arrays.copyOfRange(pz, met, n + 1);
            level = Arrays.copyOfRange(level, met, n + 1);
         }
      }
      l.fx[which] = px;
      l.fz[which] = pz;
      l.fl[which] = level;
   }

   /**
    * The stream over the ice nearest to a column, or null: {how far its edge is (below 0 in the water), its water's height, how many
    * blocks the water has run level there, whether it is its head, how far off the end is that it goes down at, how far it has grown
    * (0 a rill, 1 full), the highest water just upstream}.
    */
   static float[] stream(Glacier g, Glacier.Laid l, int x, int z) {
      float best = 34.0F * 34.0F;
      int line = -1, at = -1;
      for (int k = 0; k < l.sx.length; k++) {
         float[] px = l.sx[k], pz = l.sz[k];
         for (int i = 0; i < px.length; i++) {
            float d = (x - px[i]) * (x - px[i]) + (z - pz[i]) * (z - pz[i]);
            if (d < best) {
               best = d;
               line = k;
               at = i;
            } else if (d > 2500.0F) {
               // the points lie 2 blocks apart: none before this one can be near
               i += (int) ((Math.sqrt(d) - 35.0) / 2.1);
            }
         }
      }
      if (line < 0) {
         return null;
      }
      float[] level = l.sl[line];
      int flat = 0;
      while (flat < 12 && at - flat > 0 && level[at - flat - 1] == level[at]) {
         flat++;
      }
      // to the line itself, not to its points: a rill one block wide has no gaps
      float[] lx = l.sx[line], lz = l.sz[line];
      for (int k = Math.max(0, at - 1); k <= Math.min(lx.length - 2, at); k++) {
         float dx = lx[k + 1] - lx[k], dz = lz[k + 1] - lz[k];
         float t = clamp01(((x - lx[k]) * dx + (z - lz[k]) * dz) / (dx * dx + dz * dz + 1.0E-6F));
         float ex = x - lx[k] - dx * t, ez = z - lz[k] - dz * t;
         best = Math.min(best, ex * ex + ez * ez);
      }
      float above = level[at];
      for (int k = Math.max(0, at - 1); k < at; k++) {
         above = Math.max(above, level[k]);
      }
      float grown = l.sg[line][at];
      // (thin: a rill, at most a brook of three blocks)
      float half = 0.62F + grown * (0.4F + 0.5F * noise(at / 9.0F, line * 4.3F, g.seed + 73));
      return new float[] {(float) Math.sqrt(best) - half, level[at], flat * 2.0F, at == 0 ? 1.0F : 0.0F,
         (float) Math.hypot(x - lx[lx.length - 1], z - lz[lz.length - 1]), grown, above};
   }
}
