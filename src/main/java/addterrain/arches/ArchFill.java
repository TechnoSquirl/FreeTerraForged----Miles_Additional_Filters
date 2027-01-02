package addterrain.arches;

/**
 * What the sea has worn out of the headlands, carved into a chunk's blocks at the noise stage (the headlands themselves are the
 * land, made by the big pass): the openings worn through them at the water; no wave notch or worn feet (a leg or a stack stands
 * on its own foot). Only rock is taken away (sea water under the sea's level, air over it), only round the
 * headlands; then every small bit of rock the carving left touching nothing solid goes too. Everything else stays as
 * FreeTerraForged made it.
 */
public final class ArchFill {
   private ArchFill() {
   }

   /** The blocks of a chunk as the noise stage left them. */
   public interface Blocks {
      /** Whether the noise made the block solid: not air, not a fluid. */
      boolean solid(int x, int y, int z);

      /** Whether there is a block of rock or soil there now (solid may take air under the sea's level for land yet to be filled). */
      default boolean rock(int x, int y, int z) {
         return this.solid(x, y, z);
      }

      /** Puts rock there (the world's default block). */
      void fill(int x, int y, int z);

      /** Whether a block is something grown or built that keeps what it touches (a tree). */
      default boolean keeps(int x, int y, int z) {
         return false;
      }

      /** Takes the block away: sea water under the sea's level, air over it. */
      void open(int x, int y, int z, boolean underSea);
   }

   /** The ground's top block in a column (the finished land), for judging blocks across a chunk's edge. */
   public interface Ground {
      int top(int x, int z);
   }

   /**
    * Carves the headlands reaching into the chunk at (x0, z0), between minY and maxY (the chunk's height), the sea's level being
    * seaLevel (water lies under it). Returns how many blocks the openings took, and how many loose bits went after.
    */
   public static int[] carve(Headland[] near, int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks, Ground ground) {
      if (near.length == 0) {
         return new int[] {0, 0};
      }
      java.util.ArrayList<long[]> changed = new java.util.ArrayList<>();
      // the openings, as high as the finished crest over them leaves room for
      Headland.Fit[] fits = new Headland.Fit[near.length];
      for (int i = 0; i < near.length; i++) {
         fits[i] = near[i].fit(ground);
      }
      for (int i = 0; i < near.length; i++) {
         Headland h = near[i];
         if (h.openings.length == 0) {
            continue;
         }
         int from = Integer.MAX_VALUE, to = Integer.MIN_VALUE;
         for (Headland.Opening o : h.openings) {
            from = Math.min(from, o.sillY() - Headland.FLOOR_DEEPEST);
            to = Math.max(to, o.apexY() + 3);
         }
         for (int z = Math.max(z0, h.minZ); z <= Math.min(z0 + 15, h.maxZ); z++) {
            for (int x = Math.max(x0, h.minX); x <= Math.min(x0 + 15, h.maxX); x++) {
               for (int y = Math.max(minY + 1, from); y <= Math.min(maxY - 1, to); y++) {
                  if (h.inOpening(x, y, z, fits[i]) && blocks.solid(x, y, z)) {
                     blocks.open(x, y, z, y < seaLevel);
                     changed.add(new long[] {x, y, z});
                  }
               }
            }
         }
      }
      int carved = changed.size();
      int loose = loose(changed, x0, z0, minY, maxY, seaLevel, blocks, ground, (x, y, z) -> opened(x, y, z, near, fits));
      loose += nubs(changed, x0, z0, seaLevel, blocks, ground, (x, y, z) -> opened(x, y, z, near, fits));
      return new int[] {carved, loose};
   }

   /** Single blocks left hanging at the edge of what was carved, held by one side alone, go too (world 59, 97746 78 -3795). Returns how many. */
   static int nubs(java.util.List<long[]> changed, int x0, int z0, int seaLevel, Blocks blocks, Ground ground, Opened opened) {
      int gone = 0;
      for (int n = 0; n < changed.size(); n++) {
         long[] c = changed.get(n);
         for (int k = 0; k < 6; k++) {
            int x = (int) c[0] + SIX[k][0], y = (int) c[1] + SIX[k][1], z = (int) c[2] + SIX[k][2];
            if (y <= seaLevel || x < x0 || x > x0 + 15 || z < z0 || z > z0 + 15 || !blocks.solid(x, y, z) || blocks.solid(x, y - 1, z)) {
               continue;
            }
            int held = 0;
            for (int q = 0; q < 6; q++) {
               int qx = x + SIX[q][0], qz = z + SIX[q][2];
               boolean inside = qx >= x0 && qx <= x0 + 15 && qz >= z0 && qz <= z0 + 15;
               held += (inside ? blocks.solid(qx, y + SIX[q][1], qz) : beyond(qx, y, qz, opened, ground)) ? 1 : 0;
            }
            if (held <= 1) {
               blocks.open(x, y, z, false);
               changed.add(new long[] {x, y, z});
               gone++;
            }
         }
      }
      return gone;
   }

   private static final int[][] SIX = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}, {0, 1, 0}};

   /**
    * Which blocks of a chunk no cave may open near the sea: FreeTerraForged keeps its caves some way under the land's top, but nothing
    * keeps them from coming out sideways, through the face of a cliff or a stack (world 50, 105600 -3530: a stack cut off its foot at
    * one height all round). In every column from the land's top down to a little under the lowest ground SEAL blocks round it.
    */
   static final int SEAL = 14, SEAL_UNDER = 6;

   /** For each column (z * 16 + x) the lowest and the highest block kept whole (the highest its land's top). */
   public static int[][] sealed(int x0, int z0, Ground ground) {
      int n = 16 + 2 * SEAL;
      int[] top = new int[n * n], across = new int[n * n];
      for (int z = 0; z < n; z++) {
         for (int x = 0; x < n; x++) {
            top[z * n + x] = ground.top(x0 - SEAL + x, z0 - SEAL + z);
         }
      }
      for (int z = 0; z < n; z++) {
         for (int x = SEAL; x < n - SEAL; x++) {
            int low = Integer.MAX_VALUE;
            for (int k = -SEAL; k <= SEAL; k++) {
               low = Math.min(low, top[z * n + x + k]);
            }
            across[z * n + x] = low;
         }
      }
      int[] from = new int[256], to = new int[256];
      for (int z = 0; z < 16; z++) {
         for (int x = 0; x < 16; x++) {
            int low = Integer.MAX_VALUE;
            for (int k = -SEAL; k <= SEAL; k++) {
               low = Math.min(low, across[(z + SEAL + k) * n + x + SEAL]);
            }
            from[z * 16 + x] = low - SEAL_UNDER;
            to[z * 16 + x] = top[(z + SEAL) * n + x + SEAL];
         }
      }
      return new int[][] {from, to};
   }

   /** The same with the rock round the sea's own caves kept whole too, from under their floor up. */
   public static int[][] round(int[][] sealed, SeaCave[] caves, int x0, int z0) {
      for (SeaCave c : caves) {
         for (int i = 0; i < 256; i++) {
            if (c.shell(x0 + (i & 15), z0 + (i >> 4))) {
               sealed[0][i] = Math.min(sealed[0][i], c.seaY + (int) Math.floor(Math.min(0.0, c.floor + c.lowest())) - SeaCave.SHELL);
            }
         }
      }
      return sealed;
   }

   /** Fills what caves have opened of the blocks kept whole (sealed) with rock again. Returns how many. */
   public static int seal(int[][] sealed, int x0, int z0, int minY, int maxY, Blocks blocks) {
      int filled = 0;
      for (int i = 0; i < 256; i++) {
         if (sealed[1][i] > maxY) {
            // its land is not known on this thread
            continue;
         }
         for (int y = Math.max(minY + 1, sealed[0][i]); y <= sealed[1][i]; y++) {
            if (!blocks.rock(x0 + (i & 15), y, z0 + (i >> 4))) {
               blocks.fill(x0 + (i & 15), y, z0 + (i >> 4));
               filled++;
            }
         }
      }
      return filled;
   }

   /** What the sea made of a place of the coast: null where no cliff is near. */
   public interface Sea {
      addterrain.stack.CoastCliffs.Place at(double x, double z);
   }

   /** The rock left over an overhang's hollow at least. */
   static final int BROW = 3;
   /** Worn back less than this the foot is not worn at all (blocks). */
   static final double LEAST_UNDER = 0.8;

   /** What is worn out of a column under an overhang: over floor up to last (last = own: the column goes whole); and which way the sea lies. */
   private record Worn(int floor, int last, int own, double in, double outX, double outZ) {
   }

   /** What the sea wears out of the column at (x, z) under its cliff's brow, or null where it wears nothing. */
   private static Worn worn(addterrain.stack.CoastCliffs cliffs, Sea sea, Headland[] near, int x, int z, int maxY, int seaY, Ground ground) {
      addterrain.stack.CoastCliffs.Place p = sea.at(x, z);
      if (p == null || p.under() < LEAST_UNDER || p.edge() > 1.0 || -p.edge() > p.under() + 2.0) {
         return null;
      }
      double under = p.under(), in = -p.edge();
      for (Headland h : near) {
         under *= 1.0 - h.beside(x, z);
      }
      if (under < LEAST_UNDER || in > under + 2.0) {
         return null;
      }
      // the brow: the finished land straight in from here, past where the foot is worn to
      addterrain.stack.CoastCliffs.Place e = sea.at(x + 5, z), w = sea.at(x - 5, z), s = sea.at(x, z + 5), n = sea.at(x, z - 5);
      if (e == null || w == null || s == null || n == null) {
         return null;
      }
      double gx = w.edge() - e.edge(), gz = n.edge() - s.edge(), len = Math.max(1.0E-6, Math.hypot(gx, gz)), way = p.under() + 3.0 - in;
      int top = ground.top((int) Math.round(x + gx / len * way), (int) Math.round(z + gz / len * way)), own = ground.top(x, z);
      if (top >= maxY || own >= maxY) {
         return null;
      }
      // where the land over it comes down the hollow runs out, shallower and lower, no wall across its end (world 56, 100016 67 -875)
      double brow = top - seaY;
      under *= ArchNoise.smoothstep(5.0, 30.0, brow);
      if (under < LEAST_UNDER) {
         return null;
      }
      int floor = seaY + (int) Math.round(cliffs.floor(p, x, z)), last = floor;
      for (int y = floor + 1; y <= Math.min(own, top); y++) {
         if (cliffs.hollow(under, in, x, y - seaY, z, brow)) {
            last = y;
         }
      }
      return last <= floor ? null : new Worn(floor, own - last < BROW ? own : last, own, in, -gx / len, -gz / len);
   }

   /** The same as it is carved: a column goes whole only where all before it goes too, so no slab is left with a slit behind it. */
   private static Worn wears(addterrain.stack.CoastCliffs cliffs, Sea sea, Headland[] near, int x, int z, int maxY, int seaY, Ground ground) {
      Worn c = worn(cliffs, sea, near, x, z, maxY, seaY, ground);
      if (c == null || c.last < c.own) {
         return c;
      }
      for (int k = 1; k <= c.in + 2.0; k++) {
         // (and a little to either side: the way out runs aslant to a ridge as often as not)
         for (int side = -2; side <= 2; side += 2) {
            int qx = (int) Math.round(x + c.outX * k - c.outZ * side), qz = (int) Math.round(z + c.outZ * k + c.outX * side);
            if (ground.top(qx, qz) > c.floor + 4) {
               Worn q = worn(cliffs, sea, near, qx, qz, maxY, seaY, ground);
               if (q == null || q.last < q.own) {
                  return new Worn(c.floor, c.own - BROW, c.own, c.in, c.outX, c.outZ);
               }
            }
         }
      }
      return new Worn(c.floor, c.own + LOOSE_TOP, c.own, c.in, c.outX, c.outZ);
   }

   /** How far over the finished land's height the real ground may stand: where a column goes whole, that goes with it. */
   private static final int LOOSE_TOP = 3;

   /**
    * Wears the foot of an overhanging cliff back under its brow in a chunk (CoastCliffs.hollow), down to the beach or the water before
    * it; not beside a headland's own land. Returns how many blocks went, and how many loose bits after.
    */
   public static int[] undercut(addterrain.stack.CoastCliffs cliffs, Sea sea, Headland[] near, int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks, Ground ground) {
      return undercut(cliffs, sea, near, new SeaCave[0], x0, z0, minY, maxY, seaLevel, blocks, ground);
   }

   /** The same, and the sea caves in the cliffs' faces. */
   public static int[] undercut(addterrain.stack.CoastCliffs cliffs, Sea sea, Headland[] near, SeaCave[] caves, int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks,
                                Ground ground) {
      int seaY = seaLevel - 1;
      java.util.ArrayList<long[]> changed = new java.util.ArrayList<>();
      for (int z = z0; z < z0 + 16; z++) {
         for (int x = x0; x < x0 + 16; x++) {
            Worn c = wears(cliffs, sea, near, x, z, maxY, seaY, ground);
            if (c == null) {
               continue;
            }
            for (int y = Math.max(minY + 1, c.floor + 1); y <= Math.min(maxY - 1, c.last); y++) {
               if (blocks.solid(x, y, z)) {
                  blocks.open(x, y, z, y < seaLevel);
                  changed.add(new long[] {x, y, z});
               }
            }
         }
      }
      for (SeaCave c : caves) {
         for (int z = Math.max(z0, c.minZ); z <= Math.min(z0 + 15, c.maxZ); z++) {
            for (int x = Math.max(x0, c.minX); x <= Math.min(x0 + 15, c.maxX); x++) {
               int[] o = c.open(x, z, ground);
               for (int y = o == null ? 1 : Math.max(minY + 1, o[0] + 1); y <= (o == null ? 0 : Math.min(maxY - 1, o[1])); y++) {
                  if (blocks.solid(x, y, z)) {
                     blocks.open(x, y, z, y < seaLevel);
                     changed.add(new long[] {x, y, z});
                  }
               }
            }
         }
      }
      return new int[] {changed.size(), loose(changed, x0, z0, minY, maxY, seaLevel, blocks, ground, opened(cliffs, sea, near, caves, maxY, seaLevel, ground))};
   }

   /** The most blocks a bit left in the air may have for sweep. */
   static final int SWEPT = 48;

   /**
    * Once the chunks round a chunk are carved too: every small bit left in the air over the sea is taken away, on both sides of the
    * chunk's edges (each chunk is carved alone, and what its neighbour's last look took away it could not see). Returns how many.
    */
   public static int sweep(int x0, int z0, int seaLevel, Blocks blocks, Ground ground) {
      java.util.HashSet<Long> held = new java.util.HashSet<>();
      int removed = 0;
      for (int i = 0; i < 256; i++) {
         int x = x0 + (i & 15), z = z0 + (i >> 4);
         int top = ground.top(x, z);
         if (top > 4000) {
            continue;
         }
         for (int y = seaLevel + 1; y <= top + LOOSE_TOP; y++) {
            if (!blocks.solid(x, y, z) || blocks.solid(x, y - 1, z) || held.contains(key(x, y, z))) {
               continue;
            }
            java.util.ArrayList<int[]> bit = new java.util.ArrayList<>();
            java.util.HashSet<Long> seen = new java.util.HashSet<>();
            java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
            todo.add(new int[] {x, y, z});
            seen.add(key(x, y, z));
            boolean holds = false;
            while (!todo.isEmpty() && !holds) {
               int[] p = todo.poll();
               bit.add(p);
               holds = bit.size() > SWEPT || p[1] < seaLevel || blocks.keeps(p[0], p[1], p[2])
                  || p[0] < x0 - 14 || p[0] > x0 + 29 || p[2] < z0 - 14 || p[2] > z0 + 29;
               for (int k = 0; k < SIDES.length && !holds; k++) {
                  int qx = p[0] + SIDES[k][0], qy = p[1] + SIDES[k][1], qz = p[2] + SIDES[k][2];
                  if (held.contains(key(qx, qy, qz))) {
                     holds = true;
                  } else if (blocks.solid(qx, qy, qz) && seen.add(key(qx, qy, qz))) {
                     todo.add(new int[] {qx, qy, qz});
                  }
               }
            }
            if (holds) {
               held.addAll(seen);
               continue;
            }
            for (int[] p : bit) {
               blocks.open(p[0], p[1], p[2], false);
               removed++;
            }
         }
      }
      return removed;
   }

   /** The blocks of a chunk as the faces of its cliffs are laid bare: which are soil, and rock put in their place. */
   public interface Soil {
      /** Whether a block is soil (earth, sand, clay, gravel). */
      boolean soil(int x, int y, int z);

      /** Puts the rock there that lies under the soil of its column. */
      void bare(int x, int y, int z);
   }

   /** How deep soil shows on top of a cliff's brow, and from how steep a step down a face is a wall no soil lies on (blocks). */
   static final int SOIL_SHOWS = 2, WALL = 3;

   /**
    * Lays the faces of the cliff coasts bare in a chunk: a wall and what hangs over is rock. Soil showing in a face under the top
    * SOIL_SHOWS blocks, on a ledge within the face, or on the underside of a brow becomes rock. Returns how many blocks.
    */
   public static int bare(Sea sea, int x0, int z0, int seaLevel, Blocks blocks, Soil soil, Ground ground, Opened opened) {
      int laid = 0;
      for (int z = z0; z < z0 + 16; z++) {
         for (int x = x0; x < x0 + 16; x++) {
            int own = ground.top(x, z);
            if (own < seaLevel + 4 || own > 4000) {
               continue;
            }
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
               int t = ground.top(x + d[0], z + d[1]);
               low = Math.min(low, t);
               high = Math.max(high, t);
            }
            addterrain.stack.CoastCliffs.Place p = sea.at(x, z);
            if (p == null || p.edge() < -Math.max(16.0, p.under() + 4.0) || p.edge() > 12.0 || own - low < WALL && p.under() < 2.0) {
               continue;
            }
            // a ledge within the face holds none; over its brow the land's own soil shows a little
            boolean ledge = high - own >= WALL && own - low >= WALL;
            int top = own + LOOSE_TOP;
            while (top > seaLevel && !blocks.solid(x, top, z)) {
               top--;
            }
            // (and what is left at the foot where the brow over it has come down is no land's top)
            ledge |= top < own - WALL;
            for (int y = top; y > seaLevel; y--) {
               if (!blocks.solid(x, y, z) || !soil.soil(x, y, z)) {
                  continue;
               }
               boolean under = !blocks.solid(x, y - 1, z), side = false;
               for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                  int qx = x + d[0], qz = z + d[1];
                  boolean inside = qx >= x0 && qx < x0 + 16 && qz >= z0 && qz < z0 + 16;
                  side |= inside ? !blocks.solid(qx, y, qz) : !beyond(qx, y, qz, opened, ground);
               }
               if (under || ledge || side && y <= top - SOIL_SHOWS) {
                  soil.bare(x, y, z);
                  laid++;
               }
            }
         }
      }
      return laid;
   }

   /**
    * The same for the headlands: their sides, their legs and the roofs of their openings are bare rock, only the topmost blocks may be soil.
    */
   public static int bareHeads(Headland[] near, int x0, int z0, int seaLevel, Blocks blocks, Soil soil, Ground ground) {
      int laid = 0;
      for (int z = z0; z < z0 + 16; z++) {
         for (int x = x0; x < x0 + 16; x++) {
            boolean head = false;
            for (Headland h : near) {
               double u = h.u(x, z), v = h.v(x, z) - h.spine(u);
               head |= u > 1.0 && u < h.length + 14.0 && Math.abs(v) < h.halfWidth(Math.min(u, 0.95 * h.length), v < 0 ? -1 : 1) + 8.0;
            }
            int own = head ? ground.top(x, z) : 0;
            if (!head || own < seaLevel + 6 || own > 4000) {
               continue;
            }
            int top = own + LOOSE_TOP;
            while (top > seaLevel && !blocks.solid(x, top, z)) {
               top--;
            }
            for (int y = top - SOIL_SHOWS; y > seaLevel + 1; y--) {
               if (!blocks.solid(x, y, z) || !soil.soil(x, y, z)) {
                  continue;
               }
               boolean shows = !blocks.solid(x, y - 1, z);
               for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                  int qx = x + d[0], qz = z + d[1];
                  // (at the chunk's edge all of it is made rock: whether the opening goes on there cannot be seen)
                  shows |= qx < x0 || qx >= x0 + 16 || qz < z0 || qz >= z0 + 16 || !blocks.solid(qx, y, qz);
               }
               if (shows) {
                  soil.bare(x, y, z);
                  laid++;
               }
            }
         }
      }
      return laid;
   }

   /** No wall or post thinner than THIN within THIN_BAND of the sea's level, standing THIN_TALL or more high. */
   static final int THIN = 4, THIN_BAND = 12, THIN_TALL = 3;

   /** What the sea has opened under the land's top (an arch's opening, the hollow under a brow); all else open there is a cave. */
   public interface Opened {
      boolean at(int x, int y, int z);
   }

   /** What the openings of the headlands near and the hollows under the cliffs' brows opened (cliffs null: no hollows). */
   public static Opened opened(addterrain.stack.CoastCliffs cliffs, Sea sea, Headland[] near, int maxY, int seaLevel, Ground ground) {
      return opened(cliffs, sea, near, new SeaCave[0], maxY, seaLevel, ground);
   }

   /** The same, and the sea caves. */
   public static Opened opened(addterrain.stack.CoastCliffs cliffs, Sea sea, Headland[] near, SeaCave[] caves, int maxY, int seaLevel, Ground ground) {
      Headland.Fit[] fits = new Headland.Fit[near.length];
      for (int i = 0; i < near.length; i++) {
         fits[i] = near[i].fit(ground);
      }
      return (x, y, z) -> {
         if (opened(x, y, z, near, fits)) {
            return true;
         }
         for (SeaCave c : caves) {
            if (c.in(x, y, z, ground)) {
               return true;
            }
         }
         Worn c = cliffs == null ? null : wears(cliffs, sea, near, x, z, maxY, seaLevel - 1, ground);
         return c != null && y > c.floor && y <= c.last;
      };
   }

   /** The floor of the shore: the beach or the sea floor, and in under an arch, a brow or a cave the floor there. */
   public static ShoreRocks.Floor floors(addterrain.stack.CoastCliffs cliffs, Sea sea, Headland[] near, SeaCave[] caves, int maxY, int seaY, Ground ground) {
      Headland.Fit[] fits = new Headland.Fit[near.length];
      for (int i = 0; i < near.length; i++) {
         fits[i] = near[i].fit(ground);
      }
      return (x, z) -> {
         int top = ground.top(x, z), low = Integer.MAX_VALUE;
         if (top > 4000 || top < seaY - 14) {
            return Integer.MIN_VALUE;
         }
         for (SeaCave c : caves) {
            int[] o = c.open(x, z, ground);
            low = o == null ? low : Math.min(low, o[0]);
         }
         if (top <= seaY + 5) {
            return Math.min(top, low);
         }
         Worn c = cliffs == null ? null : wears(cliffs, sea, near, x, z, maxY, seaY, ground);
         low = c == null ? low : Math.min(low, c.floor);
         for (int y = seaY - 4; near.length > 0 && y <= seaY + 4 && y <= low; y++) {
            if (opened(x, y, z, near, fits)) {
               low = y - 1;
            }
         }
         return low > seaY + 5 ? Integer.MIN_VALUE : low;
      };
   }

   public static int[] coast(int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks, Ground ground) {
      return coast(x0, z0, minY, maxY, seaLevel, blocks, ground, (x, y, z) -> false);
   }

   /**
    * The coast in a chunk once its rock and water are in place: along every coast, every wall or post under THIN thick near the sea's
    * level taken away (with what it held up). No wave wear: the faces stay as the land made them. Only rock is taken away, and only
    * what stands thin in the open: a pillar in a flooded cave held up land, which went with it (world 51, 98100 -2341: chimneys down
    * into the caves). Returns how many blocks were worn (none), thin and loose.
    */
   public static int[] coast(int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks, Ground ground, Opened opened) {
      int seaY = seaLevel - 1;
      // the ground over the chunk near the sea's level (9 places): thin walls and posts are looked for along every coast
      int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
      for (int k = 0; k < 9; k++) {
         int t = ground.top(x0 + (k % 3) * 7 + 1, z0 + (k / 3) * 7 + 1);
         lowest = Math.min(lowest, t);
         highest = Math.max(highest, t);
      }
      if (lowest > seaY + THIN_BAND + 4 || highest < seaY - THIN_BAND - 4) {
         return new int[] {0, 0, 0};
      }
      java.util.ArrayList<long[]> changed = new java.util.ArrayList<>();
      int thin = thin(x0, z0, seaY, seaLevel, blocks, ground, opened, changed);
      int loose = loose(changed, x0, z0, minY, maxY, seaLevel, blocks, ground, opened);
      return new int[] {0, thin, loose};
   }

   /** Across x and z only: a short run along a diagonal is only a corner of a thick rock. */
   private static final int[][] AXES = {{1, 0}, {0, 1}};

   /**
    * Takes away every wall or post thinner than THIN (across it along x or z, between water or air on both sides) standing THIN_TALL or more high
    * within THIN_BAND of the sea's level, and what stands on it. Caves under the land are not open: no wall is thin toward them. Returns how many blocks went.
    */
   static int thin(int x0, int z0, int seaY, int seaLevel, Blocks blocks, Ground ground, Opened opened, java.util.List<long[]> changed) {
      int lo = seaY - THIN_BAND, hi = seaY + THIN_BAND, n = hi - lo + 1;
      boolean[] thin = new boolean[256 * n];
      for (int z = z0; z < z0 + 16; z++) {
         for (int x = x0; x < x0 + 16; x++) {
            for (int y = lo; y <= hi; y++) {
               thin[((z - z0) * 16 + (x - x0)) * n + (y - lo)] = thinAt(x, y, z, x0, z0, blocks, ground, opened);
            }
         }
      }
      int removed = 0;
      for (int i = 0; i < 256; i++) {
         int x = x0 + (i & 15), z = z0 + (i >> 4);
         int y = lo;
         while (y <= hi) {
            if (!thin[i * n + (y - lo)]) {
               y++;
               continue;
            }
            int start = y;
            while (y <= hi && thin[i * n + (y - lo)]) {
               y++;
            }
            if (y - start < THIN_TALL) {
               continue;
            }
            // the thin part, and the rock standing on it as thin as it; the land over it, held from its sides, stays
            int top = y;
            while (top < hi + 40 && thinAt(x, top, z, x0, z0, blocks, ground, opened)) {
               top++;
            }
            for (int yy = start; yy < top; yy++) {
               if (blocks.solid(x, yy, z)) {
                  blocks.open(x, yy, z, yy < seaLevel);
                  changed.add(new long[] {x, yy, z});
                  removed++;
               }
            }
            y = top;
         }
      }
      return removed;
   }

   /** Whether a block is rock under THIN thick one way, with the sea or the sky at both ends. */
   private static boolean thinAt(int x, int y, int z, int x0, int z0, Blocks blocks, Ground ground, Opened opened) {
      if (!blocks.solid(x, y, z)) {
         return false;
      }
      for (int[] a : AXES) {
         int run = 1, from = 0, to = 0;
         boolean ends = true;
         for (int side = -1; side <= 1 && ends; side += 2) {
            int k = 1;
            while (k < THIN && solidAt(x + side * k * a[0], y, z + side * k * a[1], x0, z0, blocks, ground)) {
               k++;
            }
            ends = k < THIN;
            run += k - 1;
            if (side < 0) {
               from = -k;
            } else {
               to = k;
            }
         }
         if (ends && run < THIN && outside(x + from * a[0], y, z + from * a[1], ground, opened) && outside(x + to * a[0], y, z + to * a[1], ground, opened)) {
            return true;
         }
      }
      return false;
   }

   /** Whether an open block is the sea's or the sky's: over the land's top, or opened by the sea; else it is a cave's. */
   private static boolean outside(int x, int y, int z, Ground ground, Opened opened) {
      return y > ground.top(x, z) || opened.at(x, y, z);
   }

   private static boolean solidAt(int x, int y, int z, int x0, int z0, Blocks blocks, Ground ground) {
      boolean inside = x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16;
      return inside ? blocks.solid(x, y, z) : y <= ground.top(x, z);
   }

   /** The most blocks a bit of rock left without support may have; anything bigger is taken to hold on (to the land). */
   static final int LOOSE = 48;
   private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

   static int loose(java.util.List<long[]> changed, int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks) {
      return loose(changed, x0, z0, minY, maxY, seaLevel, blocks, new Headland[0], null);
   }

   static int loose(java.util.List<long[]> changed, int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks, Headland[] near, Ground ground) {
      Headland.Fit[] fits = new Headland.Fit[near.length];
      for (int i = 0; i < near.length; i++) {
         fits[i] = near[i].fit(ground);
      }
      return loose(changed, x0, z0, minY, maxY, seaLevel, blocks, ground, (x, y, z) -> opened(x, y, z, near, fits));
   }

   /**
    * Whether a block across the chunk's edge is rock once its own chunk is carved, as that chunk carves it: under the ground's top
    * there, in no opening and no hollow under a brow.
    */
   private static boolean beyond(int x, int y, int z, Opened opened, Ground ground) {
      return y <= ground.top(x, z) && !opened.at(x, y, z);
   }

   private static boolean opened(int x, int y, int z, Headland[] near, Headland.Fit[] fits) {
      for (int i = 0; i < near.length; i++) {
         if (near[i].inOpening(x, y, z, fits[i])) {
            return true;
         }
      }
      return false;
   }

   /** How far past the chunk's edge a bit of rock is followed (as its own chunk carves it) before it is taken to hold on there. */
   private static final int ACROSS = 12;

   /**
    * Takes away every small bit of rock left touching nothing solid round the changed blocks: a piece an opening has cut free, the
    * lip of an opening, a corner of an outline. A bit that grows past LOOSE blocks, or reaches the ground, is left. Across the chunk's
    * edge it is followed through the blocks as the next chunk carves them (so a bit lying across the edge is judged whole, the same
    * from both chunks, each taking its own part away). Returns how many blocks were taken away.
    */
   public static int loose(java.util.List<long[]> changed, int x0, int z0, int minY, int maxY, int seaLevel, Blocks blocks, Ground ground, Opened opened) {
      java.util.HashSet<Long> held = new java.util.HashSet<>();
      int removed = 0;
      for (long[] c : changed) {
         for (int[] d : SIDES) {
            int sx = (int) c[0] + d[0], sy = (int) c[1] + d[1], sz = (int) c[2] + d[2];
            for (int[] start : new int[][] {{(int) c[0], (int) c[1], (int) c[2]}, {sx, sy, sz}}) {
               int bx = start[0], by = start[1], bz = start[2];
               if (bx < x0 || bx > x0 + 15 || bz < z0 || bz > z0 + 15 || by <= minY || by >= maxY || !blocks.solid(bx, by, bz) || held.contains(key(bx, by, bz))) {
                  continue;
               }
               // the bit of rock this block belongs to, as far as LOOSE blocks or the chunk's edge
               java.util.ArrayList<int[]> bit = new java.util.ArrayList<>();
               java.util.HashSet<Long> seen = new java.util.HashSet<>();
               java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
               todo.add(start);
               seen.add(key(bx, by, bz));
               boolean holds = false;
               while (!todo.isEmpty() && !holds) {
                  int[] p = todo.poll();
                  bit.add(p);
                  if (bit.size() > LOOSE) {
                     holds = true;
                     break;
                  }
                  for (int[] e : SIDES) {
                     int qx = p[0] + e[0], qy = p[1] + e[1], qz = p[2] + e[2];
                     if (qy <= minY) {
                        holds = true;
                        break;
                     }
                     if (qx < x0 || qx > x0 + 15 || qz < z0 || qz > z0 + 15) {
                        // across the chunk's edge: unknown ground, or far past it, holds; else followed as that chunk leaves it
                        if (ground == null || qx < x0 - ACROSS || qx > x0 + 15 + ACROSS || qz < z0 - ACROSS || qz > z0 + 15 + ACROSS) {
                           holds = true;
                           break;
                        }
                        long k = key(qx, qy, qz);
                        if (!seen.contains(k) && beyond(qx, qy, qz, opened, ground)) {
                           seen.add(k);
                           todo.add(new int[] {qx, qy, qz});
                        }
                        continue;
                     }
                     long k = key(qx, qy, qz);
                     if (held.contains(k)) {
                        holds = true;
                        break;
                     }
                     if (!seen.contains(k) && qy < maxY && blocks.solid(qx, qy, qz)) {
                        seen.add(k);
                        todo.add(new int[] {qx, qy, qz});
                     }
                  }
               }
               if (holds) {
                  held.addAll(seen);
                  continue;
               }
               for (int[] p : bit) {
                  // only this chunk's own blocks: the next chunk takes its part away itself
                  if (p[0] >= x0 && p[0] <= x0 + 15 && p[2] >= z0 && p[2] <= z0 + 15) {
                     blocks.open(p[0], p[1], p[2], p[1] < seaLevel);
                     removed++;
                  }
               }
            }
         }
      }
      return removed;
   }

   private static long key(int x, int y, int z) {
      return ((long) x & 0x3FFFFFL) << 42 | ((long) z & 0x3FFFFFL) << 20 | (y & 0xFFFFF);
   }
}
