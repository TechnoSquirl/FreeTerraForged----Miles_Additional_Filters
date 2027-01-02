package addterrain.rocks;

import addterrain.Feature;
import addterrain.arches.ArchFill;
import addterrain.arches.ArchNoise;
import addterrain.feature.ServerExtras;
import addterrain.stack.FineTiles;
import addterrain.stack.Terrain;
import addterrain.stack.addon.LandAddon;
import addterrain.stack.addon.LandAddons;
import addterrain.stack.filter.Filterable;
import addterrain.stack.filter.TerrainStack;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import org.jetbrains.annotations.Nullable;

/**
 * Where a world's mesa country has arches, stacks and fallen ones of rock (DesertRock): one group at most in a square of GRID blocks,
 * from the seed, the climate and the land before any filter, point by point, so every tile and every thread gets the same.
 */
public final class DesertRocks implements LandAddon.World {
   public static final int GRID = 304;
   /** The farthest a group reaches from its square. */
   static final int REACH = 160;
   static final double CHANCE = 0.5;
   /** Off until they look as if they belong (the user, world 59, 109757 93 9250): first the coasts. */
   static final boolean SHOWN = Boolean.getBoolean("additional_terrain.rockArches");
   /** How far off a desert's edge they keep (blocks). */
   static final int AROUND = 110;
   static final float HOT = 0.775F, DRY = 0.42F;
   private static final DesertRock[] NONE = new DesertRock[0];

   private final LandAddon.Land land;
   private final BooleanSupplier on;
   private final RedRock red;
   final long seed;
   private final ConcurrentHashMap<Long, DesertRock[]> squares = new ConcurrentHashMap<>();

   DesertRocks(LandAddon.Land land, BooleanSupplier on, RedRock red) {
      this.red = red;
      this.land = land;
      this.on = on;
      this.seed = land.seed() * 0x9E3779B97F4A7C15L ^ 0xDE5E27L;
   }

   public static void register() {
      LandAddons.register(land -> new DesertRocks(land, () -> SHOWN && ServerExtras.on(Feature.SEA_ARCHES), RedRock.BRIDGE));
   }

   /** A world's rocks, or null where it has none. */
   @Nullable
   public static DesertRocks of(@Nullable GeneratorContext context) {
      FineTiles tiles = Terrain.tiles(context);
      if (tiles != null) {
         for (LandAddon.World w : tiles.addons()) {
            if (w instanceof DesertRocks r && r.on.getAsBoolean()) {
               return r;
            }
         }
      }
      return null;
   }

   @Override
   public void shape(Filterable map) {
      int n = map.getBlockSize().total(), x0 = map.getBlockX(), z0 = map.getBlockZ();
      if (!this.on.getAsBoolean()) {
         return;
      }
      Cell[] cells = map.getBacking();
      float unit = this.land.unit();
      for (DesertRock r : this.near(x0, z0, x0 + n - 1, z0 + n - 1)) {
         for (int z = Math.max(z0, r.minZ); z <= Math.min(z0 + n - 1, r.maxZ); z++) {
            for (int x = Math.max(x0, r.minX); x <= Math.min(x0 + n - 1, r.maxX); x++) {
               Cell c = cells[(z - z0) * n + x - x0];
               double up = r.height(x, z, c.height / unit - 1.0 - r.baseY);
               if (up > 0.0) {
                  c.height += (float) up * unit;
               }
            }
         }
      }
   }

   /** The groups that reach into a box of blocks. */
   public DesertRock[] near(int x0, int z0, int x1, int z1) {
      List<DesertRock> found = null;
      for (int gz = Math.floorDiv(z0 - REACH, GRID); gz <= Math.floorDiv(z1 + REACH, GRID); gz++) {
         for (int gx = Math.floorDiv(x0 - REACH, GRID); gx <= Math.floorDiv(x1 + REACH, GRID); gx++) {
            for (DesertRock r : this.square(gx, gz)) {
               if (r.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(r);
               }
            }
         }
      }
      return found == null ? NONE : found.toArray(NONE);
   }

   /** The group of a square, if it has one (planned once, then kept). */
   public DesertRock[] square(int gx, int gz) {
      long key = addterrain.stack.Keys.of(gx, gz);
      DesertRock[] made = this.squares.get(key);
      if (made == null) {
         if (this.red.known() == RedRock.NOT_YET) {
            // (asked before the bridge knows the world: not kept)
            return NONE;
         }
         made = this.plan(gx, gz);
         if (this.squares.size() > 1 << 15) {
            this.squares.clear();
         }
         DesertRock[] was = this.squares.putIfAbsent(key, made);
         made = was != null ? was : made;
      }
      return made;
   }

   private static double pick(long r, int n, double from, double to) {
      return from + (to - from) * ArchNoise.unit(r, n, 0);
   }

   /** Whether a place lies in the sea, by the coarse map of the climates (kept, so far cheaper than the land itself). */
   private boolean sea(int x, int z) {
      float[] out = new float[21];
      out[19] = Float.NaN;
      return this.land.climate() != null && this.land.climate().regions(x, z, 0.0F, out) > 0 && out[19] < 1.0F;
   }

   private boolean dry(int x, int z) {
      return this.red.known() == RedRock.KNOWN ? this.red.at(x, z) && this.desert(x, z) : this.desert(x, z);
   }

   /** Whether the climate at a place is a desert's. */
   boolean desert(int x, int z) {
      if (this.land.climate() == null) {
         return false;
      }
      float[] out = new float[21];
      out[TerrainStack.BIOME_T] = Float.NaN;
      if (this.land.climate().regions(x, z, 0.0F, out) <= 0) {
         return false;
      }
      return desert(out[0], out[TerrainStack.BIOME_T], out[1]);
   }

   /** Whether it is mesa country there and all round: at its edge a rock would stand in the woods or meadows beside it. */
   private boolean dryAround(int x, int z) {
      boolean dry = this.dry(x, z);
      for (int k = 0; k < 8 && dry; k++) {
         dry = this.dry(x + (int) Math.round(AROUND * Math.cos(k * Math.PI / 4.0)), z + (int) Math.round(AROUND * Math.sin(k * Math.PI / 4.0)));
      }
      return dry;
   }

   /**
    * Whether the climate is a desert's: as the bridge's biomes have it where it is installed (dry scrub up to a moisture of 0.7, less the
    * hotter it is), else hot and dry enough for mesas by the terrain's own.
    */
   static boolean desert(float t, float biomeT, float moisture) {
      return Float.isNaN(biomeT) ? t > HOT && moisture < DRY : biomeT > 0.625F && moisture < Math.max(DRY, 0.71F - 1.2F * Math.max(0.0F, biomeT - 0.70F));
   }

   private DesertRock[] plan(int gx, int gz) {
      long s = ArchNoise.hash(this.seed, gx, gz);
      if (this.land.ground() == null || ArchNoise.unit(s, 1, 0) >= CHANCE) {
         return NONE;
      }
      Cell cell = new Cell();
      for (int k = 0; k < 4; k++) {
         int x = gx * GRID + (int) pick(s, 10 + k, 20, GRID - 20), z = gz * GRID + (int) pick(s, 20 + k, 20, GRID - 20);
         if (this.sea(x, z) || !this.dryAround(x, z)) {
            continue;
         }
         float base = this.level(cell, x, z);
         if (!Float.isNaN(base)) {
            return new DesertRock[] {rock(ArchNoise.hash(s, 50, k), x, z, Math.round(base) - 1)};
         }
      }
      return NONE;
   }

   /** The ground's height at a place (blocks) where it is level enough all round, clear of water; else NaN. */
   private float level(Cell cell, int x, int z) {
      float base = this.at(cell, x, z);
      if (Float.isNaN(base)) {
         return base;
      }
      for (int r = 22; r <= 66; r += 22) {
         for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0 + r;
            float h = this.at(cell, (float) (x + r * Math.cos(a)), (float) (z + r * Math.sin(a)));
            if (Float.isNaN(h) || Math.abs(h - base) > 3.0F + 0.13F * r) {
               return Float.NaN;
            }
         }
      }
      return base;
   }

   private float at(Cell cell, float x, float z) {
      cell.reset();
      this.land.ground().sample(cell, x, z);
      float h = cell.height / this.land.unit();
      boolean water = cell.riverMask < 0.55F || cell.terrain != null && (cell.terrain.isRiver() || cell.terrain.isLake());
      return water || h < this.land.sea() + 4.0F ? Float.NaN : h;
   }

   /** One group on level ground, its sizes from small to great. */
   static DesertRock rock(long r, int x, int z, int baseY) {
      double roll = ArchNoise.unit(r, 1, 0), size = ArchNoise.unit(r, 2, 0), angle = pick(r, 3, 0.0, 2.0 * Math.PI);
      DesertRock.Kind kind = roll < 0.34 ? DesertRock.Kind.ARCH : roll < 0.52 ? DesertRock.Kind.BROKEN : roll < 0.86 ? DesertRock.Kind.STACK : DesertRock.Kind.FALLEN;
      List<DesertRock.Piece> pieces = new ArrayList<>();
      List<DesertRock.Opening> openings = new ArrayList<>();
      List<DesertRock.Boulder> boulders = new ArrayList<>();
      double[] gap = null;
      if (kind == DesertRock.Kind.ARCH || kind == DesertRock.Kind.BROKEN) {
         // small, middling and great ones
         double H = size < 0.25 ? pick(r, 4, 14.0, 20.0) : size < 0.7 ? pick(r, 4, 22.0, 36.0) : pick(r, 4, 38.0, 56.0);
         double b = Math.max(5.5, Math.min(15.0, H * pick(r, 5, 0.24, 0.36)));
         boolean two = kind == DesertRock.Kind.ARCH && H > 20.0 && ArchNoise.unit(r, 6, 0) < 0.4;
         double leg = Math.max(6.0, pick(r, 7, 0.3, 0.55) * H), u = 0.0;
         int n = two ? 2 : 1;
         double[] half = new double[n], at = new double[n];
         int[] rise = new int[n];
         for (int k = 0; k < n; k++) {
            // of two one is low, the other great
            double share = two && k == 1 ? pick(r, 30, 0.28, 0.42) : pick(r, 30 + k, 0.5, 0.74);
            rise[k] = (int) Math.max(6, Math.min(0.88 * H - DesertRock.ROOF - 1.0, share * H));
            half[k] = 0.5 * Math.max(6.0, Math.min(46.0, rise[k] * pick(r, 40 + k, 0.7, 1.7)));
            at[k] = u + half[k];
            u += 2.0 * half[k] + (k < n - 1 ? 7.0 + 0.12 * H : 0.0);
         }
         double a = 0.5 * u + leg, mid = 0.5 * u;
         pieces.add(new DesertRock.Piece(0.0, 0.0, a + b * 0.4, b, 0.0, H, 0.0, 0.0, ArchNoise.hash(r, 8, 0)));
         for (int k = 0; k < n; k++) {
            if (kind == DesertRock.Kind.ARCH) {
               openings.add(new DesertRock.Opening(at[k] - mid, half[k], rise[k], pick(r, 50 + k, 0.25, 0.5), pick(r, 60 + k, -0.25, 0.25), pick(r, 70 + k, 1.8, 2.5)));
            }
         }
         if (kind == DesertRock.Kind.BROKEN) {
            gap = new double[] {0.0, Math.max(5.0, 0.85 * half[0])};
            int m = 5 + (int) (6 * ArchNoise.unit(r, 80, 0));
            for (int k = 0; k < m; k++) {
               double br = pick(r, 100 + k, 1.6, 2.2 + 0.07 * H);
               boulders.add(new DesertRock.Boulder(pick(r, 120 + k, -0.95, 0.95) * gap[1], pick(r, 140 + k, -1.5, 1.5) * b, br, br * pick(r, 160 + k, 0.8, 1.5), pick(r, 180 + k, 0.0, 3.1)));
            }
         }
      } else if (kind == DesertRock.Kind.STACK) {
         int want = 2 + (int) (5.5 * ArchNoise.unit(r, 9, 0));
         for (int k = 0; k < 30 && pieces.size() < want; k++) {
            long q = ArchNoise.hash(r, 200 + k, 0);
            double sort = ArchNoise.unit(q, 1, 0), away = pieces.isEmpty() ? 0.0 : pick(q, 2, 16.0, 74.0), turn = pick(q, 3, 0.0, 6.2832), b, a, top, waist = 0.0;
            if (sort < 0.4) {
               // a needle or a hoodoo, its waist worn under a harder cap
               b = pick(q, 4, 4.2, 6.5);
               a = b * pick(q, 5, 1.0, 1.3);
               top = b * pick(q, 6, 2.8, 4.6);
               waist = ArchNoise.unit(q, 7, 0) < 0.65 ? b * pick(q, 8, 0.18, 0.38) : 0.0;
            } else if (sort < 0.8) {
               b = pick(q, 4, 8.0, 15.0);
               a = b * pick(q, 5, 1.0, 1.7);
               top = pick(q, 6, 18.0, 24.0 + 26.0 * size);
            } else {
               b = pick(q, 4, 5.0, 9.0);
               a = b * pick(q, 5, 1.0, 1.4);
               top = pick(q, 6, 4.0, 9.0);
            }
            double pu = away * Math.cos(turn), pv = away * Math.sin(turn);
            boolean clear = true;
            for (DesertRock.Piece o : pieces) {
               clear &= Math.hypot(o.u() - pu, o.v() - pv) > o.a() + a + 7.0;
            }
            if (clear) {
               pieces.add(new DesertRock.Piece(pu, pv, a, b, pick(q, 9, 0.0, 3.1), top, 0.0, waist, q));
            }
         }
      } else {
         // a stack broken off: its foot with a slanting top, what fell lying beside it on the lower side
         double b = pick(r, 4, 6.5, 13.0), a = b * pick(r, 5, 1.0, 1.4), top = pick(r, 6, 12.0, 26.0);
         pieces.add(new DesertRock.Piece(0.0, 0.0, a, b, 0.0, top, pick(r, 7, 0.45, 0.75), 0.0, ArchNoise.hash(r, 8, 0)));
         int m = 6 + (int) (7 * ArchNoise.unit(r, 80, 0));
         double reach = a;
         for (int k = 0; k < m; k++) {
            double far = (double) k / m, br = pick(r, 100 + k, 0.24, 0.44) * b * (1.15 - 0.6 * far);
            reach += 0.9 * br;
            boulders.add(new DesertRock.Boulder(reach + 1.0, pick(r, 140 + k, -0.3 - 0.5 * far, 0.3 + 0.5 * far) * 1.3 * b, Math.max(1.6, br), Math.max(1.6, br) * pick(r, 160 + k, 0.8, 1.4), pick(r, 180 + k, 0.0, 3.1)));
         }
      }
      // some loose blocks that rolled farther from every one
      int loose = (int) (5 * ArchNoise.unit(r, 81, 0));
      for (int k = 0; k < loose; k++) {
         DesertRock.Piece p = pieces.get((int) (pieces.size() * 0.999 * ArchNoise.unit(r, 300 + k, 0)));
         double turn = pick(r, 310 + k, 0.0, 6.2832), br = pick(r, 320 + k, 1.6, 3.0), away = pick(r, 330 + k, 3.0, 12.0);
         double pu = p.u() + (p.a() + away) * Math.cos(turn), pv = p.v() + (p.b() + away) * Math.sin(turn);
         boolean clear = true;
         for (DesertRock.Opening o : openings) {
            clear &= Math.abs(pu - o.u()) > o.half() + 4.0;
         }
         if (clear) {
            boulders.add(new DesertRock.Boulder(pu, pv, br, br * pick(r, 340 + k, 0.7, 1.2), pick(r, 350 + k, 0.0, 3.1)));
         }
      }
      return new DesertRock(kind, x, z, baseY, angle, pieces.toArray(new DesertRock.Piece[0]), openings.toArray(new DesertRock.Opening[0]),
         boulders.toArray(new DesertRock.Boulder[0]), gap, r);
   }

   /** Carves what wind and water have worn out of the rocks reaching into a chunk; returns how many blocks went, and how many loose ones after. */
   public static int[] carve(DesertRock[] near, int x0, int z0, int minY, int maxY, int seaLevel, ArchFill.Blocks blocks, ArchFill.Ground ground) {
      if (near.length == 0) {
         return new int[2];
      }
      List<long[]> changed = new ArrayList<>();
      DesertRock.Fit[] fits = new DesertRock.Fit[near.length];
      for (int i = 0; i < near.length; i++) {
         DesertRock r = near[i];
         DesertRock.Fit fit = fits[i] = r.fit(ground::top);
         if (r.openings.length == 0 && !r.waisted()) {
            continue;
         }
         for (int z = Math.max(z0, r.minZ); z <= Math.min(z0 + 15, r.maxZ); z++) {
            for (int x = Math.max(x0, r.minX); x <= Math.min(x0 + 15, r.maxX); x++) {
               for (int y = Math.max(minY + 1, r.baseY - 8); y <= Math.min(maxY - 1, r.baseY + r.height); y++) {
                  if (r.open(x, y, z, fit) && blocks.solid(x, y, z)) {
                     blocks.open(x, y, z, false);
                     changed.add(new long[] {x, y, z});
                  }
               }
            }
         }
      }
      return new int[] {changed.size(), ArchFill.loose(changed, x0, z0, minY, maxY, minY, blocks, ground, (x, y, z) -> {
         for (int i = 0; i < near.length; i++) {
            if (near[i].open(x, y, z, fits[i])) {
               return true;
            }
         }
         return false;
      })};
   }

   /** Per column of a chunk the height its rock beds are laid from: over a rock its highest top, so they run level through it (0 elsewhere). */
   public static int[] bedTops(DesertRock[] near, int[] top, int x0, int z0) {
      for (DesertRock r : near) {
         for (int z = Math.max(z0, r.minZ); z <= Math.min(z0 + 15, r.maxZ); z++) {
            for (int x = Math.max(x0, r.minX); x <= Math.min(x0 + 15, r.maxX); x++) {
               if (r.height(x, z, 0.0) < 1.0) {
                  continue;
               }
               if (top == null) {
                  top = new int[256];
               }
               int i = (z - z0) * 16 + x - x0;
               top[i] = Math.max(top[i], r.baseY + 1 + r.height);
            }
         }
      }
      return top;
   }
}
