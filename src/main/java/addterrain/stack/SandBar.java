package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * A tombolo: sand the sea has built up off a low coast along a line of places, joining a rocky islet to the land. Heights are blocks over
 * the sea.
 */
public final class SandBar {
   /** How far past its outline its slopes run under the water (blocks). */
   static final double FOOT = 150.0;
   /** How much they fall for every block at most, under the water (sand stands no steeper). */
   static final double STEEPEST = 0.55;
   /** How much broader and narrower than planned it is from place to place (share of its width). */
   static final double UNEVEN = 0.6;

   private final long seed;
   /** Its line: places, the half width there, and how high its crest stands. */
   final double[] x, z, wide, crest;
   /** Its islet: the middle, half widths, turn and height. */
   final double[] islet;
   /** Land of the coast it lies off, whose climate and terrain it has. */
   public final int rootX, rootZ;
   public final int minX, maxX, minZ, maxZ;
   private volatile Object root;

   SandBar(long seed, double[] x, double[] z, double[] wide, double[] crest, double[] islet, int rootX, int rootZ) {
      this.seed = seed;
      this.x = x;
      this.z = z;
      this.wide = wide;
      this.crest = crest;
      this.islet = islet;
      this.rootX = rootX;
      this.rootZ = rootZ;
      double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z0 = x0, z1 = x1, widest = 0.0;
      for (int k = 0; k < x.length; k++) {
         x0 = Math.min(x0, x[k]);
         x1 = Math.max(x1, x[k]);
         z0 = Math.min(z0, z[k]);
         z1 = Math.max(z1, z[k]);
         widest = Math.max(widest, wide[k]);
      }
      double out = widest * (1.0 + UNEVEN) + FOOT + 8.0;
      out = Math.max(out, Math.max(islet[2], islet[3]) * 1.3 + FOOT);
      this.minX = (int) Math.floor(x0 - out);
      this.maxX = (int) Math.ceil(x1 + out);
      this.minZ = (int) Math.floor(z0 - out);
      this.maxZ = (int) Math.ceil(z1 + out);
   }

   public Object rootCell() {
      return this.root;
   }

   public void rootCell(Object root) {
      this.root = root;
   }

   public boolean touches(int x0, int z0, int x1, int z1) {
      return this.maxX >= x0 && this.minX <= x1 && this.maxZ >= z0 && this.minZ <= z1;
   }

   /** Its middle, to look at it. */
   public int[] middle() {
      int k = this.x.length / 2;
      return new int[] {(int) Math.round(this.x[k]), (int) Math.round(this.z[k])};
   }

   public double length() {
      double l = 0.0;
      for (int k = 1; k < this.x.length; k++) {
         l += Math.hypot(this.x[k] - this.x[k - 1], this.z[k] - this.z[k - 1]);
      }
      return l;
   }

   /** The sand's height at a place, Double.NEGATIVE_INFINITY past its foot. */
   public double sand(double px, double pz) {
      if (px < this.minX || px > this.maxX || pz < this.minZ || pz > this.maxZ) {
         return Double.NEGATIVE_INFINITY;
      }
      // no even ribbon: here broad, there nearly washed through, each side for itself, its back rising and sinking
      double uneven = ArchNoise.noise(this.seed + 4, px / 52.0, pz / 52.0, 0.3), back = 0.72 + 0.5 * ArchNoise.noise(this.seed + 5, px / 37.0, pz / 37.0, 0.7);
      double best = Double.MAX_VALUE, c = 0.0, all = 0.0;
      for (int k = 0; k + 1 < this.x.length; k++) {
         double dx = this.x[k + 1] - this.x[k], dz = this.z[k + 1] - this.z[k], l = dx * dx + dz * dz;
         double t = Math.max(0.0, Math.min(1.0, ((px - this.x[k]) * dx + (pz - this.z[k]) * dz) / l));
         double ox = px - this.x[k] - t * dx, oz = pz - this.z[k] - t * dz, r = Math.hypot(ox, oz), wide = (this.wide[k] + t * (this.wide[k + 1] - this.wide[k])) * (1.0 + UNEVEN * uneven);
         best = Math.min(best, r - wide);
         // (of all its line by how near that is: where two parts of it are as near, no step between them)
         double near = Math.exp(-(r - wide) / 7.0);
         c += near * (this.crest[k] + t * (this.crest[k + 1] - this.crest[k]));
         all += near;
      }
      c /= Math.max(1.0E-12, all);
      c = c > 0.5 ? 0.5 + (c - 0.5) * Math.max(0.15, back) : c;
      // its shore wanders: cusps, and washed-over fans
      double e = best + 3.2 * ArchNoise.noise(this.seed + 1, px / 27.0, pz / 27.0, 0.3) + 1.1 * ArchNoise.noise(this.seed + 2, px / 9.0, pz / 9.0, 0.6);
      if (e > FOOT) {
         return Double.NEGATIVE_INFINITY;
      }
      if (e > 0.0) {
         // under the water: falling away
         return Math.min(c, 0.0) - 0.35 - fall(e, 0.13, 0.005);
      }
      double dunes = c > 1.6 ? (c - 1.2) * 0.8 * Math.max(0.0, ArchNoise.noise(this.seed + 3, px / 14.0, pz / 14.0, 0.2)) * ArchNoise.smoothstep(4.0, 9.0, -e) : 0.0;
      return Math.min(c, 0.4 + 0.22 * -e) + dunes;
   }

   /** How far sand has fallen so far out: ever steeper, as steep as STEEPEST at most. */
   static double fall(double e, double slope, double more) {
      double to = (STEEPEST - slope) / (2.0 * more);
      return e <= to ? slope * e + more * e * e : slope * to + more * to * to + STEEPEST * (e - to);
   }

   /** The rocky islet's height at a place, Double.NEGATIVE_INFINITY where it is not. */
   public double rock(double px, double pz) {
      double dx = px - this.islet[0], dz = pz - this.islet[1], a = this.islet[2], b = this.islet[3], cos = Math.cos(this.islet[4]), sin = Math.sin(this.islet[4]);
      double p = dx * cos + dz * sin, q = -dx * sin + dz * cos, r = Math.hypot(p / a, q / b), size = Math.min(a, b);
      if (Math.hypot(p, q) > Math.max(a, b) * 1.3 + FOOT) {
         return Double.NEGATIVE_INFINITY;
      }
      double about = Math.max(1.0E-6, r), ca = p / a / about, sa = q / b / about;
      r /= 1.0 + 0.42 * ArchNoise.noise(this.seed + 11, 1.5 * ca, 1.5 * sa, 0.5) + 0.16 * ArchNoise.noise(this.seed + 12, 3.3 * ca, 3.3 * sa, 0.5);
      double s = (r > 1.0 ? -Math.hypot(p, q) * (1.0 - 1.0 / r) : (1.0 - r) * size) + 4.2 * ArchNoise.noise(this.seed + 13, px / 15.0, pz / 15.0, 0.4) + 0.8 * ArchNoise.noise(this.seed + 14, px / 6.0, pz / 6.0, 0.4);
      if (s <= 0.0) {
         // fallen rock along its foot
         double heap = Math.max(0.0, ArchNoise.noise(this.seed + 15, px / 9.0, pz / 9.0, 0.3));
         // (on down to the floor however deep that lies: it broke off there, fourteen blocks sheer: world 70, 98757 -4707; far out on one side, short on another)
         double runs = Math.max(0.3, Math.min(1.5, Math.exp(0.9 * ArchNoise.noise(this.seed + 18, px / 70.0, pz / 70.0, 0.4) + 0.35 * ArchNoise.noise(this.seed + 19, px / 27.0, pz / 27.0, 0.8) - 0.25)));
         double e = -s * (runs + (1.0 - runs) * ArchNoise.smoothstep(30.0, 100.0, -s));
         return -1.4 + 3.4 * heap * ArchNoise.smoothstep(14.0, 6.0, -s) - 0.55 * e - 0.003 * Math.min(e, 80.0) * Math.min(e, 80.0);
      }
      // one side a cliff, the other a slope one walks up; its top uneven
      double way = ca * Math.cos(this.islet[6]) + sa * Math.sin(this.islet[6]), steep = 1.1 + 3.4 * ArchNoise.smoothstep(-0.5, 0.5, way);
      double top = this.islet[5] * (0.72 + 0.28 * ArchNoise.smoothstep(-1.0, 1.0, way * Math.min(1.0, r)) + 0.16 * ArchNoise.noise(this.seed + 16, px / 21.0, pz / 21.0, 0.3));
      double up = s * steep, band = 5.5, f = up / band + 0.6 * ArchNoise.noise(this.seed + 17, px / 40.0, pz / 40.0, 0.2);
      up += 0.35 * band * (Math.floor(f) + ArchNoise.smoothstep(0.3, 1.0, f - Math.floor(f)) - f);
      double t = Math.max(0.0, Math.min(1.0, 0.5 + 0.5 * (top - up) / 5.0));
      return Math.max(0.6, top + (up - top) * t - 5.0 * t * (1.0 - t));
   }

   /** The land it makes at a place. */
   public double height(double px, double pz) {
      return Math.max(this.sand(px, pz), this.rock(px, pz));
   }

   @Override
   public String toString() {
      int[] m = this.middle();
      return "tombolo at " + m[0] + " " + m[1] + ", " + Math.round(this.length()) + " long"
         + ", islet at " + Math.round(this.islet[0]) + " " + Math.round(this.islet[1]) + ", " + Math.round(this.islet[5]) + " high";
   }
}
