package addterrain.rocks;

import addterrain.arches.ArchNoise;
import java.util.Locale;

/**
 * One group of standing rock on dry land, as the Colorado Plateau has them: a fin of rock with an arch or two worn through it, one whose
 * arch has fallen (its two legs, the rock lying between them), a group of stacks (needles, buttes, worn stumps), or a stack that has
 * broken off, its top lying at its foot. Heights are blocks over the ground at its middle (baseY, its top block). u runs along it, v across.
 */
public final class DesertRock {
   public enum Kind {
      ARCH, BROKEN, STACK, FALLEN
   }

   /** A standing piece: its middle, half length and half width, turn, height, how its broken top slants (0: whole), how deep its waist is worn. */
   record Piece(double u, double v, double a, double b, double turn, double top, double slant, double waist, long seed) {
   }

   /** An opening through the fin (piece 0): its middle along it, half its width, its height over the ground, where its round begins, its lean. */
   public record Opening(double u, double half, int rise, double spring, double lean, double power) {
   }

   /** A fallen block lying on the ground. */
   record Boulder(double u, double v, double r, double tall, double turn) {
   }

   /** The level of the ground before each opening's two mouths (three places across). */
   public record Fit(double[][][] floor) {
   }

   /** The top block of the finished land in a column. */
   public interface Ground {
      int top(int x, int z);
   }

   /** The rock left over an opening at least. */
   static final int ROOF = 5, ACROSS = 5;

   public final Kind kind;
   public final int x, z, baseY, minX, maxX, minZ, maxZ;
   /** How high its highest piece stands. */
   public final int height;
   public final Opening[] openings;
   final Piece[] pieces;
   final Boulder[] boulders;
   /** Where a fallen arch's gap lies along the fin (its middle, half its width), or null. */
   final double[] gap;
   private final double cos, sin;
   private final long seed;

   DesertRock(Kind kind, int x, int z, int baseY, double angle, Piece[] pieces, Opening[] openings, Boulder[] boulders, double[] gap, long seed) {
      this.kind = kind;
      this.x = x;
      this.z = z;
      this.baseY = baseY;
      this.cos = Math.cos(angle);
      this.sin = Math.sin(angle);
      this.pieces = pieces;
      this.openings = openings;
      this.boulders = boulders;
      this.gap = gap;
      this.seed = seed;
      int x0 = x, x1 = x, z0 = z, z1 = z;
      double most = 0.0;
      for (Piece p : pieces) {
         int[] at = this.place(p.u, p.v);
         int m = (int) Math.ceil(1.25 * Math.max(p.a, p.b) + swell(p) + 4.0);
         x0 = Math.min(x0, at[0] - m);
         x1 = Math.max(x1, at[0] + m);
         z0 = Math.min(z0, at[1] - m);
         z1 = Math.max(z1, at[1] + m);
         most = Math.max(most, p.top);
      }
      for (Boulder b : boulders) {
         int[] at = this.place(b.u, b.v);
         int m = (int) Math.ceil(1.6 * b.r + 2.0);
         x0 = Math.min(x0, at[0] - m);
         x1 = Math.max(x1, at[0] + m);
         z0 = Math.min(z0, at[1] - m);
         z1 = Math.max(z1, at[1] + m);
      }
      this.minX = x0;
      this.maxX = x1;
      this.minZ = z0;
      this.maxZ = z1;
      this.height = (int) Math.round(most);
   }

   /** The block at (u, v). */
   public int[] place(double u, double v) {
      return new int[] {(int) Math.round(this.x + u * this.cos - v * this.sin), (int) Math.round(this.z + u * this.sin + v * this.cos)};
   }

   private double u(double wx, double wz) {
      return (wx - this.x) * this.cos + (wz - this.z) * this.sin;
   }

   private double v(double wx, double wz) {
      return -(wx - this.x) * this.sin + (wz - this.z) * this.cos;
   }

   public boolean touches(int x0, int z0, int x1, int z1) {
      return this.maxX >= x0 && this.minX <= x1 && this.maxZ >= z0 && this.minZ <= z1;
   }

   /** How far out from a piece the land swells up to its foot (blocks). */
   private static double swell(Piece p) {
      return Math.min(30.0, 8.0 + 0.5 * p.top);
   }

   /** Whether a piece is a fin: much longer than wide. */
   private static boolean fin(Piece p) {
      return p.a > 1.6 * p.b;
   }

   /** How far inside a piece's outline a place lies (blocks, negative past it): a long round-ended block, its sides in bays and spurs. */
   private double inside(Piece p, int k, double u, double v) {
      double du = u - p.u, dv = v - p.v, c = Math.cos(p.turn), n = Math.sin(p.turn), a = du * c + dv * n, b = -du * n + dv * c;
      double past = Math.max(0.0, Math.abs(a) - Math.max(0.0, p.a - p.b)), size = Math.min(p.a, p.b);
      double s = p.b - Math.hypot(past, b);
      if (s < -swell(p) - 5.0) {
         return s;
      }
      s += Math.min(3.0, 0.24 * size) * ArchNoise.noise(p.seed + 1, a / 15.0, b / 15.0, 0.3) + Math.min(1.1, 0.12 * size) * ArchNoise.noise(p.seed + 2, a / 5.5, b / 5.5, 0.7);
      double cleft = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(p.seed + 3, a / 13.0, b / 40.0, 0.2)) / 0.16);
      s -= Math.min(2.2, 0.16 * size) * cleft;
      if (k == 0 && this.gap != null) {
         // a fallen arch: nothing stands in the gap, each side of it a broken face
         s = Math.min(s, Math.abs(u - this.gap[0]) - this.gap[1] + 1.6 * ArchNoise.noise(p.seed + 4, v / 6.0, 0.5, 0.5));
      }
      return s;
   }

   /** How high a piece's top stands at a place. */
   private double top(Piece p, double u, double v) {
      double du = u - p.u, dv = v - p.v, c = Math.cos(p.turn), n = Math.sin(p.turn), a = du * c + dv * n, b = -du * n + dv * c;
      double t = p.top;
      if (fin(p)) {
         // a fin runs down to its ends, but keeps its rock over the openings
         t *= 1.0 - 0.62 * Math.pow(Math.min(1.1, Math.abs(a) / p.a), 2.3);
         for (Opening o : this.openings) {
            double e = Math.abs(u - o.u) / (1.3 * o.half);
            if (e < 1.0) {
               t = Math.max(t, Math.min(p.top, (o.rise + ROOF + 0.08 * p.top) * Math.pow(1.0 - Math.pow(e, 2.6), 0.4)));
            }
         }
      } else {
         t *= 1.0 - 0.09 * ArchNoise.smoothstep(0.55, 1.05, Math.abs(a) / p.a);
      }
      t *= 1.0 - 0.12 * (0.5 + 0.5 * ArchNoise.noise(p.seed + 5, a / 24.0, b / 24.0, 0.6));
      t -= p.slant * (a / p.a + 1.0) * 0.5 * p.top;
      return Math.max(2.0, t + 0.7 * ArchNoise.noise(p.seed + 6, a / 7.0, b / 7.0, 0.5));
   }

   /** The face at s blocks in from the outline: leaning back from its foot, in level ledges as its beds are hard or soft, its brow rounded. */
   private double face(Piece p, double s, double t) {
      double in = Math.min(1.0, s / ((fin(p) ? 0.8 : 0.55) * Math.min(p.a, p.b))), q = 1.0 + t * 1.08 * (1.0 - Math.pow(1.0 - in, fin(p) ? 1.6 : 1.9)), band = 6.5;
      double f = q / band, w = Math.floor(f);
      q += 0.5 * band * (w + ArchNoise.smoothstep(0.35, 1.0, f - w) - f);
      double r = Math.min(2.5, 0.25 * t), k = Math.max(0.0, Math.min(1.0, 0.5 + 0.5 * (t - q) / r));
      return t + (q - t) * k - r * k * (1.0 - k);
   }

   /** How much a place lies before an opening (0 to 1): there no fallen rock blocks its mouths. */
   private double mouth(double u) {
      double most = 0.0;
      for (Opening o : this.openings) {
         most = Math.max(most, ArchNoise.smoothstep(o.half + 5.0, o.half - 1.0, Math.abs(u - o.u)));
      }
      return most;
   }

   /** How high it stands over the ground at a place, ground being how the ground there lies over its own level (blocks); 0 where it does not. */
   public double height(double wx, double wz, double ground) {
      if (wx < this.minX || wx > this.maxX || wz < this.minZ || wz > this.maxZ) {
         return 0.0;
      }
      double u = this.u(wx, wz), v = this.v(wx, wz), best = 0.0, foot = 0.0;
      for (int k = 0; k < this.pieces.length; k++) {
         Piece p = this.pieces[k];
         double s = this.inside(p, k, u, v);
         if (s < -swell(p)) {
            continue;
         }
         // the land swells up to its foot, uneven, lower before an opening
         double tall = Math.min(10.0, 2.5 + 0.22 * p.top) * (0.9 + 0.35 * ArchNoise.noise(this.seed + 7, wx / 17.0, wz / 17.0, 0.5));
         foot = Math.max(foot, Math.max(0.0, tall) * Math.pow(Math.max(0.0, Math.min(1.0, 1.0 + s / swell(p))), 2.0) * (k == 0 ? 1.0 - 0.6 * this.mouth(u) : 1.0));
         best = Math.max(best, foot);
         if (s > 0.0) {
            best = Math.max(best, this.face(p, s, this.top(p, u, v)) - ground);
         }
      }
      for (Boulder b : this.boulders) {
         double du = u - b.u, dv = v - b.v, c = Math.cos(b.turn), n = Math.sin(b.turn), p = (du * c + dv * n) / (1.35 * b.r), q = (-du * n + dv * c) / b.r;
         double r = Math.pow(Math.pow(Math.abs(p), 3.0) + Math.pow(Math.abs(q), 3.0), 1.0 / 3.0);
         if (r < 1.0) {
            best = Math.max(best, 0.8 * foot + b.tall * Math.pow(1.0 - r * r, 0.45) * (1.0 + 0.25 * p));
         }
      }
      return best;
   }

   // --------------------------------------------------------------------------------------------------------------- the carving

   /** Its openings fitted to the finished land: the ground before their mouths. */
   public Fit fit(Ground ground) {
      double[][][] floor = new double[this.openings.length][2][ACROSS];
      for (int k = 0; k < this.openings.length; k++) {
         Opening o = this.openings[k];
         for (int side = 0; side < 2; side++) {
            for (int i = 0; i < ACROSS; i++) {
               double way = side == 0 ? -1.0 : 1.0, e = 1.4 * i / (ACROSS - 1) - 0.7, low = Double.MAX_VALUE, b = this.pieces[0].b;
               for (double d = b + 1.0; d <= b + 7.0; d += 2.0) {
                  int[] p = this.place(o.u + e * o.half + o.lean * way * d, way * d);
                  low = Math.min(low, ground.top(p[0], p[1]));
               }
               floor[k][side][i] = Math.max(this.baseY - 8.0, Math.min(this.baseY + 0.3 * o.rise, low));
            }
         }
      }
      return new Fit(floor);
   }

   /** Whether wind and water have worn a block away: in an opening, or from a stack's waist. */
   public boolean open(int bx, int y, int bz, Fit fit) {
      int up = y - this.baseY;
      if (up < -8 || up > this.height) {
         return false;
      }
      double u = this.u(bx, bz), v = this.v(bx, bz);
      for (int k = 0; k < this.openings.length; k++) {
         if (this.inOpening(k, up, y, u, v, bx, bz, fit)) {
            return true;
         }
      }
      for (int k = 0; k < this.pieces.length; k++) {
         Piece p = this.pieces[k];
         if (p.waist <= 0.0 || Math.abs(u - p.u) > p.a + 4.0 || Math.abs(v - p.v) > p.a + 4.0) {
            continue;
         }
         double at = up / p.top;
         if (at > 0.3 && at < 0.8) {
            double deep = p.waist * Math.sin(Math.PI * (at - 0.3) / 0.5) * (0.8 + 0.4 * ArchNoise.noise(p.seed + 8, u / 6.0, v / 6.0, y / 5.0));
            if (this.inside(p, k, u, v) < deep) {
               return true;
            }
         }
      }
      return false;
   }

   /** Whether a stack of it has a waist worn. */
   boolean waisted() {
      for (Piece p : this.pieces) {
         if (p.waist > 0.0) {
            return true;
         }
      }
      return false;
   }

   private boolean inOpening(int k, int up, int y, double u, double v, int bx, int bz, Fit fit) {
      Opening o = this.openings[k];
      double w = this.pieces[0].b + 5.0, du = u - o.u - o.lean * v;
      if (Math.abs(v) > w || Math.abs(du) > 1.4 * o.half || up > o.rise + 1) {
         return false;
      }
      double way = v / w, g = Math.max(0.0, (up - o.spring * o.rise) / Math.max(1.0, (1.0 - o.spring) * o.rise));
      double hw = o.half * (1.0 + 0.14 * way * way) * (1.0 + 0.15 * ArchNoise.noise(this.seed + 20 + k, y / 7.0, v / 9.0, 0.4))
         * (0.86 + 0.14 * ArchNoise.smoothstep(0.0, 0.3, (double) up / o.rise));
      double e = Math.abs(du) / hw;
      if (e >= 1.0) {
         return false;
      }
      // its floor: the ground before its one mouth running through to the other's, rock lying at the feet of its sides
      double at = Math.max(0.0, Math.min(ACROSS - 1.001, (du / o.half / 1.4 + 0.5) * (ACROSS - 1)));
      int i = (int) at;
      double one = fit.floor[k][0][i] + (fit.floor[k][0][i + 1] - fit.floor[k][0][i]) * (at - i), other = fit.floor[k][1][i] + (fit.floor[k][1][i + 1] - fit.floor[k][1][i]) * (at - i);
      double floor = one + (other - one) * ArchNoise.smoothstep(-0.95, 0.95, way) + 2.6 * ArchNoise.smoothstep(0.6, 1.0, e) + 0.6 * ArchNoise.noise(this.seed + 30, bx / 7.0, bz / 7.0, 0.4);
      if (y <= Math.round(floor)) {
         return false;
      }
      double roof = g * (1.0 + 0.06 * ArchNoise.noise(this.seed + 40 + k, u / 8.0, v / 8.0, 0.2));
      return Math.pow(e, o.power) + Math.pow(roof, o.power) < 1.0;
   }

   @Override
   public String toString() {
      StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%s at %d %d %d, %d high", this.kind.name().toLowerCase(Locale.ROOT), this.x, this.baseY, this.z, this.height));
      for (Opening o : this.openings) {
         s.append(String.format(Locale.ROOT, ", opening %d high %d wide", o.rise, Math.round(2.0 * o.half)));
      }
      return s.append(this.pieces.length > 1 ? ", " + this.pieces.length + " pieces" : "").toString();
   }
}
