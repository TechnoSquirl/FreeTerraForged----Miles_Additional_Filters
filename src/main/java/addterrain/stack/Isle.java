package addterrain.stack;

import addterrain.arches.ArchNoise;
import addterrain.arches.Headland;

/**
 * An island off a coast, from a few rocks awash to a hilly one some hundred blocks long: its shore wandering, one side cliffs and another a
 * beach, its top off its middle. On some the sea has worn an arch at the end of a spur (a Headland of its own). Heights are blocks over the sea.
 */
public final class Isle {
   public enum Kind {
      /** Low rocks in a group; one steep rock; a peaked one; a low green one; a great one with hills; a little wooded one in steps. */
      SKERRY, ROCK, PEAK, LOW, GREAT, ISLET
   }

   /** How far past its shore its slopes run under the water (blocks). */
   static final double FOOT = 140.0;

   /** A small rock beside it: its middle, half width, height. */
   record Rock(double x, double z, double size, double high, long seed) {
   }

   public final Kind kind;
   public final int x, z;
   final double a, b, high;
   /** Its cliffs look this way (radians). */
   final double way;
   private final double cos, sin, topX, topZ;
   private final long seed;
   final Rock[] rocks;
   /** How broad a beach lies round part of a steep one's foot, on the side its cliffs turn their back to (blocks); 0 where none does. */
   private final double skirt;
   /** A ring of rocks round a pool beside a little one: its middle and half width; 0 where it has none. */
   private final double ringX, ringZ, ring;
   /** Land of the coast it lies off, whose climate and terrain it has. */
   public final int rootX, rootZ;
   public final int minX, maxX, minZ, maxZ;
   private volatile Object root;
   /** The arch on it, or null. */
   public volatile Headland arch;

   Isle(Kind kind, long seed, int x, int z, double a, double b, double turn, double high, double way, Rock[] rocks, int rootX, int rootZ) {
      this.kind = kind;
      this.seed = seed;
      this.x = x;
      this.z = z;
      this.a = a;
      this.b = b;
      this.high = high;
      this.way = way;
      this.cos = Math.cos(turn);
      this.sin = Math.sin(turn);
      this.rocks = rocks;
      this.skirt = ArchNoise.unit(seed, 61, 0) < (kind == Kind.ROCK ? 0.55 : kind == Kind.PEAK ? 0.25 : 0.0) ? 7.0 + 8.0 * ArchNoise.unit(seed, 62, 0) : 0.0;
      this.rootX = rootX;
      this.rootZ = rootZ;
      // (its top stands toward its cliffs)
      this.topX = x + 0.3 * Math.min(a, b) * Math.cos(way);
      this.topZ = z + 0.3 * Math.min(a, b) * Math.sin(way);
      this.ring = kind == Kind.ISLET && ArchNoise.unit(seed, 63, 0) < 0.75 ? 6.5 + 3.5 * ArchNoise.unit(seed, 64, 0) : 0.0;
      double beside = way + 1.2 + 3.9 * ArchNoise.unit(seed, 65, 0), out = this.ring <= 0.0 ? 0.0 : this.shoreAt(beside) + 0.85 * this.ring;
      this.ringX = x + out * Math.cos(beside);
      this.ringZ = z + out * Math.sin(beside);
      double most = kind == Kind.SKERRY ? 0.0 : 1.5 * Math.max(a, b) + 4.0 + 3.0 * this.ring;
      double x0 = x - most, x1 = x + most, z0 = z - most, z1 = z + most;
      for (Rock r : rocks) {
         x0 = Math.min(x0, r.x - 1.5 * r.size);
         x1 = Math.max(x1, r.x + 1.5 * r.size);
         z0 = Math.min(z0, r.z - 1.5 * r.size);
         z1 = Math.max(z1, r.z + 1.5 * r.size);
      }
      this.minX = (int) Math.floor(x0 - FOOT);
      this.maxX = (int) Math.ceil(x1 + FOOT);
      this.minZ = (int) Math.floor(z0 - FOOT);
      this.maxZ = (int) Math.ceil(z1 + FOOT);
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

   private double size() {
      return Math.min(this.a, this.b);
   }

   /** How far from its middle its shore lies, this way (blocks). */
   private double shoreAt(double turn) {
      double d = 0.0;
      while (d < 2.0 * Math.max(this.a, this.b) && this.in(this.x + d * Math.cos(turn), this.z + d * Math.sin(turn)) > 0.0) {
         d += 0.5;
      }
      return d;
   }

   /** A little wooded one (the user's picture, 2027-01-01): a level top on walls in steps, of which some run out along it, rocks awash round its foot. */
   private double islet(double px, double pz) {
      double s = this.in(px, pz), rough = ArchNoise.noise(this.seed + 20, px / 4.0, pz / 4.0, 0.4), swell = ArchNoise.noise(this.seed + 21, px / 9.0, pz / 9.0, 0.6);
      if (s > 0.0) {
         double first = this.high * (0.45 + 0.25 * swell), wide = Math.max(0.0, Math.min(0.18 * this.size(), 2.2 + 5.0 * ArchNoise.noise(this.seed + 22, px / 12.0, pz / 12.0, 0.2))), top = this.high + 0.9 * swell;
         double low = Math.min(first + 0.5 * rough, 0.8 + 3.6 * s), up = first + 4.2 * (s - first / 3.6 - wide) + 1.5 * rough;
         return Math.max(0.3, Math.min(top, Math.max(low, up)));
      }
      double e = -s, apron = 1.1 + 3.4 * rough + 1.5 * swell - 0.42 * e - 0.06 * Math.pow(Math.max(0.0, e - 9.0), 2.0);
      return Math.max(Math.min(2.2, apron), Math.min(-0.7, -0.7 - down(this.run(e, px, pz, this.x, this.z), 0.3, 0.008) + this.worn(e, px, pz)));
   }

   /** The ring of rocks beside it, given the land there without it: uneven, open on one side, a shallow pool in it. */
   private double ringed(double best, double px, double pz) {
      double dx = px - this.ringX, dz = pz - this.ringZ, far = Math.hypot(dx, dz);
      // (its rocks' foot goes on down as a slope to the deepest floor)
      if (this.ring <= 0.0 || far > 2.0 * this.ring + 70.0) {
         return best;
      }
      double turn = Math.atan2(dz, dx), c = Math.cos(turn), s = Math.sin(turn), at = this.ring * (1.0 + 0.3 * ArchNoise.noise(this.seed + 23, 1.3 * c, 1.3 * s, 0.4));
      double rough = ArchNoise.noise(this.seed + 24, px / 3.5, pz / 3.5, 0.3), gap = Math.abs(Math.IEEEremainder(turn - 2.0 * Math.PI * ArchNoise.unit(this.seed, 66, 0), 2.0 * Math.PI));
      double crest = 1.3 + 1.5 * ArchNoise.noise(this.seed + 25, 2.2 * c, 2.2 * s, 0.7) + 1.3 * rough - 3.2 * ArchNoise.smoothstep(0.55, 0.15, gap);
      double rocks = crest - 1.3 * Math.max(0.0, Math.abs(far - at) - 0.9);
      if (far < at && this.in(px, pz) < -0.5) {
         // (a shallow floor of sand, never up out of the water)
         best = Math.min(-0.9, -2.0 + 0.8 * rough);
      }
      return Math.max(best, rocks);
   }

   /** What a little wooded one is made of at a place: 0 not it, 1 its walls, 2 the rocks at its foot and its ring's. */
   public int rocky(double px, double pz) {
      if (this.kind != Kind.ISLET || Math.abs(px - this.x) > 60.0 || Math.abs(pz - this.z) > 60.0) {
         return 0;
      }
      if (this.in(px, pz) > 0.0) {
         return this.height(px, pz) > 2.6 ? 1 : 2;
      }
      return this.in(px, pz) > -9.0 || this.ring > 0.0 && Math.hypot(px - this.ringX, pz - this.ringZ) < 1.5 * this.ring + 2.0 ? 2 : 0;
   }

   /** How far in from its shore a place lies (blocks; under 0 out in the water). */
   double in(double px, double pz) {
      double dx = px - this.x, dz = pz - this.z, p = (dx * this.cos + dz * this.sin) / this.a, q = (-dx * this.sin + dz * this.cos) / this.b;
      double r = Math.hypot(p, q), about = Math.max(1.0E-6, r), ca = p / about, sa = q / about, size = this.size();
      double shore = 1.0 + 0.3 * ArchNoise.noise(this.seed + 1, 1.2 * ca, 1.2 * sa, 0.5) + 0.15 * ArchNoise.noise(this.seed + 2, 2.7 * ca, 2.7 * sa, 0.5);
      // (blocks along the way from its middle, which are more where it is long)
      double blocks = Math.hypot(ca * this.a, sa * this.b);
      double wander = Math.min(1.0, size / 30.0) * (3.5 * ArchNoise.noise(this.seed + 3, px / 23.0, pz / 23.0, 0.3) + 1.2 * ArchNoise.noise(this.seed + 4, px / 8.0, pz / 8.0, 0.6));
      return (shore - r) * (0.5 * blocks + 0.5 * size) + wander;
   }

   /** Whether a place lies well inside a broad one, a low or a great island's middle. */
   boolean broad(double px, double pz) {
      return (this.kind == Kind.LOW || this.kind == Kind.GREAT) && this.size() > 18.0 && this.in(px, pz) > 9.0;
   }

   /** How much of a cliff its shore is, straight out from the middle past a place (0 a beach, 1 a wall). */
   double sheer(double px, double pz) {
      double turn = Math.atan2(pz - this.z, px - this.x), c = Math.cos(turn), s = Math.sin(turn);
      double k = 0.55 * Math.cos(turn - this.way) + 0.55 * ArchNoise.noise(this.seed + 5, 1.3 * c, 1.3 * s, 0.3) + (this.kind == Kind.ROCK ? 0.7 : this.kind == Kind.LOW ? -0.25 : 0.1);
      return ArchNoise.smoothstep(-0.12, 0.3, k);
   }

   private double top(double px, double pz) {
      double size = this.size(), far = Math.hypot(px - this.topX, pz - this.topZ) / (1.2 * Math.max(this.a, this.b));
      double hills = this.kind == Kind.GREAT ? 0.38 : 0.2;
      double t = this.kind == Kind.LOW ? 1.0 - 0.45 * far * far : 1.0 - (this.kind == Kind.PEAK ? 0.85 : 0.6) * Math.pow(far, 1.25);
      t += hills * ArchNoise.noise(this.seed + 6, px / (0.55 * size + 8.0), pz / (0.55 * size + 8.0), 0.2);
      return Math.max(1.6, this.high * Math.max(0.12, t) + 1.2 * ArchNoise.noise(this.seed + 7, px / 9.0, pz / 9.0, 0.7));
   }

   /** How far its slope has fallen so far out from its shore: as sand does, farther down ever steeper, to the floor of the deep seas. */
   private static double down(double e, double slope, double more) {
      double far = Math.max(0.0, e - 45.0);
      // (never a wall down there: world 69, 94951 54 2512)
      return SandBar.fall(e, slope, more) + 0.004 * Math.min(far, 50.0) * Math.min(far, 50.0) + 0.4 * Math.max(0.0, far - 50.0);
   }

   /**
    * How far out a place lies as its slope goes: where the sea wears it away the floor falls off soon, where it lays down what it took the
    * floor runs far out, longest behind it (never rings round a mound: world 62, 97318 -1778).
    */
   private double run(double e, double px, double pz, double mx, double mz) {
      double dx = px - mx, dz = pz - mz, far = Math.max(1.0, Math.hypot(dx, dz)), lee = (dx * Math.cos(this.way) + dz * Math.sin(this.way)) / far;
      double m = Math.exp(0.45 * lee + 0.95 * ArchNoise.noise(this.seed + 14, px / 85.0, pz / 85.0, 0.4) + 0.3 * ArchNoise.noise(this.seed + 15, px / 31.0, pz / 31.0, 0.8));
      m = Math.max(0.42, Math.min(1.75, m));
      return e * (m + (1.0 - m) * ArchNoise.smoothstep(25.0, 110.0, e));
   }

   /** What the sea has made of its floor: banks of sand and hollows, and channels worn down it (blocks up or down, none at its shore). */
   private double worn(double e, double px, double pz) {
      double much = ArchNoise.smoothstep(2.0, 20.0, e) * ArchNoise.smoothstep(125.0, 70.0, e);
      if (much <= 0.0) {
         return 0.0;
      }
      double channel = Math.max(0.0, 1.0 - Math.abs(ArchNoise.noise(this.seed + 16, px / 44.0, pz / 44.0, 0.7)) / 0.22);
      return much * (4.2 * ArchNoise.noise(this.seed + 17, px / 38.0, pz / 38.0, 0.2) + 1.3 * ArchNoise.noise(this.seed + 18, px / 13.0, pz / 13.0, 0.6) - 2.6 * channel * channel * (3.0 - 2.0 * channel));
   }

   /** How much of a beach lies round its foot straight out from its middle past a place (0 none, 1). */
   private double beach(double px, double pz) {
      if (this.skirt <= 0.0) {
         return 0.0;
      }
      double turn = Math.atan2(pz - this.z, px - this.x);
      return ArchNoise.smoothstep(-0.1, 0.4, 0.12 - 0.55 * Math.cos(turn - this.way) + 0.6 * ArchNoise.noise(this.seed + 19, 1.1 * Math.cos(turn), 1.1 * Math.sin(turn), 0.9));
   }

   /** The land it makes at a place, Double.NEGATIVE_INFINITY past its foot. */
   public double height(double px, double pz) {
      if (px < this.minX || px > this.maxX || pz < this.minZ || pz > this.maxZ) {
         return Double.NEGATIVE_INFINITY;
      }
      double best = Double.NEGATIVE_INFINITY;
      if (this.kind == Kind.ISLET) {
         best = this.ringed(this.islet(px, pz), px, pz);
      } else if (this.kind != Kind.SKERRY) {
         double s = this.in(px, pz), k = this.sheer(px, pz);
         if (s > 0.0) {
            // a beach, then a slope up from it; or a face in ledges; most of it between the two
            double wide = (this.kind == Kind.ROCK ? 2.0 : 7.0) + 6.0 * (0.5 + 0.5 * ArchNoise.noise(this.seed + 8, px / 40.0, pz / 40.0, 0.1));
            // (so steep that it comes up to the top by the middle)
            wide = Math.min(wide, 0.35 * this.size());
            double slope = 0.4 + 0.085 * s + Math.max(0.6, 1.5 * this.high / this.size()) * Math.max(0.0, s - wide), face = 4.6 * s, band = 6.0 + 1.5 * ArchNoise.noise(this.seed + 9, px / 60.0, pz / 60.0, 0.5);
            double f = face / band + 0.6 * ArchNoise.noise(this.seed + 10, px / 40.0, pz / 40.0, 0.2);
            face += 0.35 * band * (Math.floor(f) + ArchNoise.smoothstep(0.3, 1.0, f - Math.floor(f)) - f);
            double up = Math.pow(slope, 1.0 - k) * Math.pow(Math.max(0.4, face), k), t = this.top(px, pz), d = Math.max(0.0, Math.min(1.0, 0.5 + 0.5 * (t - up) / 4.0));
            best = Math.max(0.3, t + (up - t) * d - 4.0 * d * (1.0 - d));
         } else if (s > -FOOT) {
            double e = -s, heap = k * Math.max(0.0, ArchNoise.noise(this.seed + 11, px / 10.0, pz / 10.0, 0.3)) * ArchNoise.smoothstep(12.0, 3.0, e);
            best = Math.min(-0.4 - 0.9 * k + 3.4 * heap, -0.4 - 0.9 * k - down(this.run(e, px, pz, this.x, this.z), 0.12 + 0.16 * k, 0.005 + 0.004 * k) + 3.4 * heap + this.worn(e, px, pz));
         }
         double sandy = s > -FOOT && s < 2.0 ? this.beach(px, pz) : 0.0;
         if (sandy > 0.0) {
            // sand lies against its foot and runs out into the water
            double e = Math.max(0.0, -s), sand = 2.1 - 2.1 / this.skirt * e - 0.004 * e * e + ArchNoise.smoothstep(this.skirt, this.skirt + 14.0, e) * Math.min(0.0, this.worn(e, px, pz)), from = Math.min(best, -0.4 - 0.9 * k);
            best = Math.max(best, from + (sand - from) * sandy);
         }
      }
      for (Rock r : this.rocks) {
         double dx = px - r.x, dz = pz - r.z, far = Math.hypot(dx, dz);
         if (far > 1.5 * r.size + FOOT) {
            continue;
         }
         double turn = Math.atan2(dz, dx), o = 1.0 + 0.32 * ArchNoise.noise(r.seed, 1.2 * Math.cos(turn), 1.2 * Math.sin(turn), 0.4) + 0.12 * ArchNoise.noise(r.seed + 1, 3.0 * Math.cos(turn), 3.0 * Math.sin(turn), 0.4);
         double s = r.size * o - far + Math.min(1.0, r.size / 7.0) * ArchNoise.noise(this.seed + 12, px / 5.0, pz / 5.0, 0.4);
         // (lower to one side, as its beds lie)
         double t = r.high * (1.0 + 0.3 * (dx * Math.cos(this.way) + dz * Math.sin(this.way)) / r.size) + 0.9 * ArchNoise.noise(this.seed + 13, px / 4.0, pz / 4.0, 0.2);
         best = Math.max(best, s > 0.0 ? Math.min(0.2 + 2.4 * s, Math.max(0.3, t)) : Math.min(-0.6, -0.6 - down(this.run(-s, px, pz, r.x, r.z), 0.35, 0.006) + this.worn(-s, px, pz)));
      }
      return best;
   }

   /** Whether the ground at a place is its beach (height: over the sea). */
   public boolean sand(double px, double pz, int height) {
      if (this.skirt > 0.0 && height <= 3 && height > -7 && this.beach(px, pz) > 0.35) {
         double s = this.in(px, pz);
         if (s < 2.0 && s > -30.0 && this.height(px, pz) > height - 1.5) {
            return true;
         }
      }
      if (this.kind == Kind.ISLET) {
         // (its pool's floor)
         return this.ring > 0.0 && height <= 0 && height > -4 && Math.hypot(px - this.ringX, pz - this.ringZ) < 0.8 * this.ring && this.in(px, pz) < 0.0;
      }
      return this.kind != Kind.SKERRY && this.kind != Kind.ROCK && height <= 3 && height > -7 && this.in(px, pz) > -30.0 && this.sheer(px, pz) < 0.3 && this.height(px, pz) > height - 1.5;
   }

   @Override
   public String toString() {
      return "isle (" + this.kind.name().toLowerCase(java.util.Locale.ROOT) + ") at " + this.x + " " + this.z + ", " + Math.round(2 * this.a) + " by " + Math.round(2 * this.b) + ", " + Math.round(this.high) + " high"
         + (this.arch == null ? "" : this.arch.leaning ? ", a lopsided arch on it" : ", an arch on it");
   }
}
