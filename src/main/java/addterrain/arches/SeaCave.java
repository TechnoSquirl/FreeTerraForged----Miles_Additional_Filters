package addterrain.arches;

/**
 * A cave the sea has worn into the face of a cliff: a mouth at the water or the beach, narrowing and sinking inward, its floor rising to
 * a bit of beach at the back. Few run straight: they turn, wind, climb or sink on the way in (Way). Its frame: u in from the cliff's
 * edge, v across; sizes in blocks, heights over the sea.
 */
public final class SeaCave {
   /** What it was worn from: a crack, a common vault, a low broad slot, a ragged break-in, a small nook, a great hall, a long passage, a slit at the water one or two blocks high (some with a room behind). */
   public enum Kind {
      CRACK, VAULT, SLOT, JAGGED, NOOK, HALL, LONG, SLIT, LOW
   }

   /**
    * How a cave runs in. bend: how far its end lies aside, from: where on its way it begins to turn (share of its depth); wind: how far
    * it swings to either side on the way; climb: how far its floor and roof rise to the back (under 0: sink); sag: how far they dip or
    * hump in the middle.
    */
   public record Way(double bend, double from, double wind, double climb, double sag) {
      static final Way STRAIGHT = new Way(0.0, 0.0, 0.0, 0.0, 0.0);
   }

   /** How far before the cliff's edge its mouth is cut out of what stands there. */
   static final double FRONT = 12.0;
   /** The rock left over it at least, once it is in under the land. */
   static final int ROOF = 4;
   /** How much rock is kept whole round it (blocks). */
   static final int SHELL = 8;
   /** How far in from the cliff's edge a column of the face may go whole, no skin of it left hanging before the cave. */
   static final double SKIN = 12.0;
   public final Kind kind;
   public final double ox, oz, depth, half, tall, floor;
   final Way way;
   private final double cos, sin;
   private final long seed;
   private final double peak, leans;
   public final int minX, maxX, minZ, maxZ, seaY;

   SeaCave(Kind kind, long seed, int seaY, double ox, double oz, double dx, double dz, double depth, double half, double tall, double floor, Way way) {
      this.kind = kind;
      this.seed = seed;
      // no perfect arch: its highest place off its middle, its roof leaning to one side
      double to = ArchNoise.unit(seed, 11, 0) < 0.5 ? -1.0 : 1.0;
      this.peak = to * (0.15 + (kind == Kind.CRACK ? 0.5 : 0.3) * ArchNoise.unit(seed, 12, 0));
      this.leans = to * (0.18 + 0.2 * ArchNoise.unit(seed, 13, 0));
      this.seaY = seaY;
      this.ox = ox;
      this.oz = oz;
      this.cos = dx;
      this.sin = dz;
      this.depth = depth;
      this.half = half;
      this.tall = tall;
      this.floor = floor;
      this.way = way;
      double left = half, right = half;
      for (double t = 0.0; t <= 1.0; t += 0.05) {
         double wide = half * this.askew(t);
         left = Math.max(left, wide - this.aside(t));
         right = Math.max(right, wide + this.aside(t));
      }
      double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z0 = x0, z1 = x1;
      for (int k = 0; k < 4; k++) {
         double u = (k & 1) == 0 ? -FRONT : depth, v = (k & 2) == 0 ? -left - 4.0 : right + 4.0, x = ox + u * dx - v * dz, z = oz + u * dz + v * dx;
         x0 = Math.min(x0, x);
         x1 = Math.max(x1, x);
         z0 = Math.min(z0, z);
         z1 = Math.max(z1, z);
      }
      this.minX = (int) Math.floor(x0);
      this.maxX = (int) Math.ceil(x1);
      this.minZ = (int) Math.floor(z0);
      this.maxZ = (int) Math.ceil(z1);
   }

   /** How far aside its middle lies at a share of its way in. */
   private double aside(double t) {
      double s = Math.max(0.0, t - this.way.from) / (1.0 - this.way.from);
      return this.way.bend * s * s + (this.way.wind == 0.0 ? 0.0 : this.way.wind * Math.sin(2.0 * Math.PI * t) * ArchNoise.smoothstep(0.0, 0.3, t));
   }

   /** How much wider it lies across the frame where it runs aslant to it. */
   private double askew(double t) {
      double slope = (this.aside(Math.min(1.0, t + 0.02)) - this.aside(Math.max(0.0, t - 0.02))) / (0.04 * this.depth);
      return Math.sqrt(1.0 + slope * slope);
   }

   /** How far its floor and roof have risen at a share of its way in (blocks). */
   public double lift(double t) {
      // (a slit runs in level first)
      t = this.kind == Kind.SLIT ? Math.max(0.0, t - 0.25) / 0.75 : t;
      return this.way.climb * ArchNoise.smoothstep(0.08, 1.0, t) + this.way.sag * Math.sin(Math.PI * Math.min(1.0, t)) * ArchNoise.smoothstep(0.0, 0.3, t);
   }

   /** How far its floor sinks at most (0 or under). */
   double lowest() {
      return Math.min(0.0, this.way.climb) + Math.min(0.0, this.way.sag);
   }

   /** How far it reaches to either side of its middle there. */
   double side(double t) {
      return this.half * this.narrows(t) * this.askew(t);
   }

   /** How high it stands open in its middle at a share of its way in (blocks over its floor). */
   double high(double t) {
      if (this.kind != Kind.SLIT) {
         return this.tall * (1.0 - 0.5 * t);
      }
      // (so much over the water or its floor, whichever lies higher)
      double mouth = Math.max(0.0, -this.floor) + 1.0 + ArchNoise.unit(this.seed, 14, 0);
      return mouth + Math.max(0.0, this.tall - mouth) * ArchNoise.smoothstep(0.2, 0.6, t);
   }

   /** How much of its width it keeps at a share of its way in. */
   private double narrows(double t) {
      return this.kind == Kind.SLIT ? 1.0 - 0.3 * t : 1.0 - 0.5 * t;
   }

   public boolean touches(int x0, int z0, int x1, int z1) {
      return this.maxX >= x0 && this.minX <= x1 && this.maxZ >= z0 && this.minZ <= z1;
   }

   /** Whether a column lies in it or in the rock kept whole round it. */
   public boolean shell(int x, int z) {
      double u = (x - this.ox) * this.cos + (z - this.oz) * this.sin, t = Math.max(0.0, Math.min(1.0, u / this.depth));
      double v = -(x - this.ox) * this.sin + (z - this.oz) * this.cos - this.aside(t);
      return u >= -FRONT && u <= this.depth + SHELL && Math.abs(v) <= 1.45 * this.half * this.narrows(t) * this.askew(t) + SHELL;
   }

   /** The place u in from the edge. */
   public int[] at(double u) {
      return this.at(u, 0.0);
   }

   /** The place u in from the edge and v across from the middle there. */
   public int[] at(double u, double v) {
      double t = Math.max(0.0, u / this.depth), w = v + this.aside(t);
      return new int[] {(int) Math.round(this.ox + u * this.cos - w * this.sin), (int) Math.round(this.oz + u * this.sin + w * this.cos)};
   }

   /** How high its roof stands at a place across it (s: -1 to 1), as a share of its height. */
   private double profile(double s, double u, double v) {
      // measured from its highest place to either side
      double a = Math.min(1.0, s < this.peak ? (this.peak - s) / (1.0 + this.peak) : (s - this.peak) / (1.0 - this.peak));
      double p = switch (this.kind) {
         case CRACK -> Math.pow(1.0 - a, 0.75);
         case SLOT, SLIT, LOW -> Math.pow(1.0 - Math.pow(a, 4.0), 0.5);
         case HALL -> Math.pow(1.0 - Math.pow(a, 2.8), 0.55);
         default -> Math.pow(1.0 - Math.pow(a, 2.2), 0.6);
      };
      p *= 1.0 + this.leans * s;
      if (this.kind == Kind.JAGGED) {
         // where blocks have fallen out of it, in steps
         double f = 2.5 * (1.0 + ArchNoise.noise(this.seed + 4, u / 7.0, v / 4.5, 0.6));
         p *= 0.55 + 0.45 * Math.min(1.0, (Math.floor(f) + ArchNoise.smoothstep(0.6, 1.0, f - Math.floor(f))) / 3.5);
      }
      return p;
   }

   /** Its floor's top block and its roof's highest open block in a column, or null where it is not. */
   public int[] open(int x, int z, ArchFill.Ground ground) {
      return this.open(x, z, ground, 3);
   }

   /** The same, looking so many times farther in for whether its face is a skin before the cave. */
   private int[] open(int x, int z, ArchFill.Ground ground, int looks) {
      if (x < this.minX || x > this.maxX || z < this.minZ || z > this.maxZ) {
         return null;
      }
      double u = (x - this.ox) * this.cos + (z - this.oz) * this.sin, t = Math.max(0.0, u / this.depth);
      if (u < -FRONT || t >= 1.0) {
         return null;
      }
      double v = -(x - this.ox) * this.sin + (z - this.oz) * this.cos - this.aside(t);
      double ragged = this.kind == Kind.JAGGED ? 0.42 : this.kind == Kind.SLOT ? 0.3 : 0.22;
      double half = this.half * this.narrows(t) * this.askew(t) * Math.sqrt(1.0 - t * t * t)
         * (1.0 + ragged * ArchNoise.noise(this.seed + 1, u / (this.kind == Kind.JAGGED ? 5.0 : 9.0), Math.signum(v) * 3.0, 0.4));
      if (t < 0.92) {
         half = Math.max(1.7, half);
      }
      double e = v / Math.max(0.5, half);
      if (Math.abs(e) >= 1.0) {
         return null;
      }
      // (the mouth of a slit is even, or it would be shut here and there)
      double lift = this.lift(t), even = this.kind == Kind.SLIT ? ArchNoise.smoothstep(0.25, 0.6, t) : 1.0;
      double floor = this.floor + lift + (this.way.climb < 0.0 ? 0.0 : Math.max(0.0, 1.6 - this.floor) * ArchNoise.smoothstep(this.depth < 14.0 ? 0.1 : 0.35, 0.95, t)) + 0.7 * even * ArchNoise.noise(this.seed + 2, x / 6.0, z / 6.0, 0.4)
         + even * Math.min(1.8, 0.2 * this.tall) * ArchNoise.smoothstep(0.7, 1.0, Math.abs(e));
      double roof = this.floor + lift + this.high(t) * this.profile(e, u, v) * Math.sqrt(1.0 - t * t * t * t)
         + even * Math.min(0.9, 0.12 * this.tall) * ArchNoise.noise(this.seed + 3, x / 7.0, z / 7.0, 0.7);
      int from = this.seaY + (int) Math.round(floor), to = this.seaY + (int) Math.round(roof), top = ground.top(x, z), least = this.kind == Kind.SLIT && t < 0.16 ? 1 : this.way.climb > 0.0 ? 3 : 2;
      if (Math.abs(v) < Math.max(1.3, 0.45 * half) && t < 0.92) {
         // never shut on the way in
         to = Math.max(to, from + least);
      }
      if (to < from + least) {
         return null;
      }
      if (top - to < ROOF) {
         // too little rock over it: in the face the column goes whole, no skin of it left hanging before the cave (world 56,
         // 102992 86 3467); in under the land its roof lies lower
         if (u <= 0.0 || u < SKIN - 2.0 && this.face(x, z, top, ground)) {
            return new int[] {from, Math.max(to, top + 3)};
         }
         to = top - ROOF;
      }
      if (to < from + least) {
         return null;
      }
      if (looks > 0 && to < top && (u < SKIN || u < SKIN + 3.0 && this.face(x, z, top, ground))) {
         // rock over it that the cave lies behind is a skin too
         int mid = (to + 1 + top) / 2;
         for (int k = 0; k < 4 && to < top; k++) {
            int[] in = this.open(x + (int) Math.floor(3.0 * this.cos) + (k & 1), z + (int) Math.floor(3.0 * this.sin) + (k >> 1), ground, looks - 1);
            if (in != null && mid > in[0] && mid <= in[1]) {
               to = top + 3;
            }
         }
      }
      return new int[] {from, to};
   }

   /** Whether a column is part of the cliff's face: the land a few blocks farther in stands much higher. */
   private boolean face(int x, int z, int top, ArchFill.Ground ground) {
      return ground.top((int) Math.round(x + 3.0 * this.cos), (int) Math.round(z + 3.0 * this.sin)) >= top + 4
         || ground.top((int) Math.round(x + 6.0 * this.cos), (int) Math.round(z + 6.0 * this.sin)) >= top + 7;
   }

   public boolean in(int x, int y, int z, ArchFill.Ground ground) {
      if (y < this.seaY - 12 || y > this.seaY + this.floor + 1.5 * this.tall + 8 + Math.max(0.0, this.way.climb) + Math.abs(this.way.sag)) {
         return false;
      }
      int[] o = this.open(x, z, ground);
      return o != null && y > o[0] && y <= o[1];
   }

   @Override
   public String toString() {
      return "sea cave (" + this.kind.name().toLowerCase(java.util.Locale.ROOT) + ") at " + Math.round(this.ox) + " " + Math.round(this.oz) + ", " + Math.round(2 * this.half) + " wide, " + Math.round(this.tall) + " high, " + Math.round(this.depth) + " deep";
   }
}
