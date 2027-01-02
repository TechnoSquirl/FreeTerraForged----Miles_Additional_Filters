package addterrain.biomes.karst;

import addterrain.biomes.WythersPatches;
import addterrain.stack.FineTiles;
import addterrain.stack.addon.LandAddon;
import addterrain.stack.filter.Filterable;
import addterrain.stack.filter.TerrainStack;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.util.Arrays;
import java.util.List;

/** Tower karst in one world: where it lies, its towers and its streams. Registered by KarstAddon. */
public final class Karst implements LandAddon.World {
   private final int seed;
   final WythersPatches patches;
   private final TerrainStack.ClimateSource climateSource;
   private final float unit, sea;

   public Karst(LandAddon.Land land) {
      this.seed = land.seed();
      this.patches = new WythersPatches(land.seed());
      this.climateSource = land.climate();
      this.unit = land.unit();
      this.sea = land.sea();
   }

   @Override
   public void shape(Filterable tile) {
      if (!KarstAddon.on()) {
         return;
      }
      // (the water in karst is the land's own: its rivers run round the towers. Streams of the karst's own ran beside them and across them, each
      // block of them at a height of its own)
      this.towers(tile);
   }

   /** How far apart karst is looked for, and how far off at most (blocks). */
   private static final int LOOK = 384, FAR = 50_000;

   /** The top of a tall tower in the nearest karst country, in rings from a place outward. */
   public int[] nearest(int x, int z) {
      return this.nearest(x, z, List.of());
   }

   /** Karst country within so many blocks of a place given before is the same one. */
   private static final int SAME = 1500;

   public int[] nearest(int x, int z, List<int[]> given) {
      float[] out = new float[21], p = new float[8];
      for (int ring = 0; ring * LOOK <= FAR; ring++) {
         int[] best = null;
         double near = Double.MAX_VALUE;
         for (int j = -ring; j <= ring; j++) {
            for (int i = -ring; i <= ring; i += Math.abs(j) == ring ? 1 : 2 * ring) {
               float px = x + i * LOOK, pz = z + j * LOOK;
               if (this.karstCountryPoint(px, pz, out) < KARST_FULL) {
                  continue;
               }
               int tx = (int)Math.floor(px / KARST_SPACING), tz = (int)Math.floor(pz / KARST_SPACING);
               for (int d = 0; d < 25; d++) {
                  if (!tower(tx + d % 5 - 2, tz + d / 5 - 2, this.seed, this.climateSource, out, p) || p[2] < 45.0F) {
                     continue;
                  }
                  float above = out[19];
                  double far = Math.hypot(p[0] - x, p[1] - z);
                  boolean known = false;
                  for (int[] at : given) {
                     known |= Math.hypot(at[0] - p[0], at[2] - p[1]) < SAME;
                  }
                  if (far < near && !known && !(above < 1.0F)) {
                     near = far;
                     best = new int[] {Math.round(p[0]), Math.round(this.sea + (Float.isNaN(above) ? 40.0F : above) + p[2] + 12.0F), Math.round(p[1])};
                  }
               }
            }
         }
         if (best != null) {
            return best;
         }
      }
      return null;
   }

   /** Spacing of the towers, in blocks. */
   static final float KARST_SPACING = 95.0F;
   /** Height of the tallest towers, in blocks. */
   static final float KARST_HEIGHT = 120.0F;
   /** How much of a river's valley, from its channel out, stays clear of towers (0 = only the channel). */
   static final float KARST_RIVER_CLEAR = 0.15F;
   /** Size of the karst country, in blocks: how far apart its patches lie. */
   static final float KARST_SCALE = 1800.0F;
   /**
    * With the Still Life bridge the climate is the biomes' own (temperature and humidity as Still Life's table reads
    * them, -1..1, here brought to 0..1), and tower karst is the hottest, wettest of it: the core of old-growth tropical
    * rainforest (temperature 0.85 to 1, humidity from 0.29 in Still Life's table), never a band between climates. Still
    * Life's other tropical forests (deciduous rainforest from 0.79, broadleaf from 0.74, dry forest from 0.66) stay all
    * round it as its own transition. The limestone province reaches out a little into the deciduous rainforest.
    */
   private static final boolean stillLifeClimate = FineTiles.biomeClimate();
   private static final float SL_HOT_FROM = toUnit(0.85F);
   private static final float SL_HOT_TO = toUnit(0.85F + 0.06F);
   private static final float SL_WET_FROM = toUnit(0.29F);
   private static final float SL_WET_TO = toUnit(0.29F + 0.12F);
   private static final float SL_LIME_HOT_FROM = toUnit(0.79F);
   private static final float SL_LIME_WET_FROM = toUnit(0.1F);

   private static float toUnit(float v) {
      return 0.5F + 0.5F * v;
   }

   /** Karst country from which towers stand full height. */
   static final float KARST_FULL = 0.25F;
   /** Towers keep off ground steeper than this (blocks a block over 8 blocks), gone by the second: mountainsides. */
   static final float KARST_SLOPE_FROM = 0.45F;
   static final float KARST_SLOPE_TO = 0.9F;
   /** A built tower's karst value is 1 + its rise / 1000: this one, a rise of 10 blocks, is tower ground for the biome. */
   public static final float TOWER_MARK = 1.01F;
   /** How many more towers stand than first set. */
   static final float KARST_MORE = 1.18F;
   /** The share of the towers that would stand in the sea which are left out. */
   static final float KARST_SEA_THIN = 0.5F;
   /** Towers shrink from this height of the land under them (blocks above the sea) and are gone by the next. */
   static final float KARST_HIGH_FROM = 140.0F;
   static final float KARST_HIGH_TO = 220.0F;

   /** How much of a spot is tower karst country: hot and wet, inside a karst patch (0 to 1). */
   private float karstCountry(float x, float z, float temperature, float moisture) {
      return karstCountry(x, z, temperature, moisture, this.seed);
   }

   /** The same for any world: stackSeed is the filter stack's own seed (its world seed times 31, plus 977). */
   public static float karstCountry(float x, float z, float temperature, float moisture, int stackSeed) {
      float hot = stillLifeClimate ? step(temperature, SL_HOT_FROM, SL_HOT_TO) : step(temperature, 0.55F, 0.72F);
      float wet = stillLifeClimate ? step(moisture, SL_WET_FROM, SL_WET_TO) : step(moisture, 0.42F, 0.62F);
      float patch = step(valueNoise(x / KARST_SCALE, z / KARST_SCALE, stackSeed + 4111), 0.3F, 0.45F);
      return hot * wet * patch;
   }

   /**
    * The limestone province the towers stand in: the same hot patches, out into drier ground than the towers go. Its
    * hills and mountains are limestone and overgrown like the towers, though no towers rise there, so a mountain of
    * the land's own beside a tower field reads as part of the same country.
    */
   public static float limestoneCountry(float x, float z, float temperature, float moisture, int stackSeed) {
      float hot = stillLifeClimate ? step(temperature, SL_LIME_HOT_FROM, SL_HOT_FROM) : step(temperature, 0.5F, 0.65F);
      float damp = stillLifeClimate ? step(moisture, SL_LIME_WET_FROM, SL_WET_FROM) : step(moisture, 0.0F, 0.3F);
      float patch = step(valueNoise(x / KARST_SCALE, z / KARST_SCALE, stackSeed + 4111), 0.25F, 0.4F);
      return hot * damp * patch;
   }

   /** The climate of a spot as its climate regions give it, blended over their edges (cell values where unknown). */
   private float karstCountryAt(float x, float z, float[] out) {
      return karstCountryAt(this.climateSource, this.seed, x, z, out);
   }

   /** For the biome (KarstBiome): karst country at a point by this stack's own seed and climate; nothing is built. */
   public float karstCountryPoint(float x, float z, float[] out) {
      return karstCountryAt(this.climateSource, this.seed, x, z, out);
   }

   /** For the biome (KarstBiome): how far the towers raise the ground at a point; nothing is built. */
   public float karstRisePoint(float x, float z, float[] out, float[] p) {
      return karstRiseAt(this.climateSource, this.seed, x, z, out, p);
   }

   /**
    * Karst country with the climate blended over its regions' edges, as the towers are placed by: the same for the
    * terrain, the rock and the biome, so a tower never stands half in and half out of its own country.
    */
   public static float karstCountryAt(TerrainStack.ClimateSource source, int stackSeed, float x, float z, float[] out) {
      if (source == null) {
         return 0.0F;
      }
      out[TerrainStack.BIOME_T] = Float.NaN;
      int count = source.regions(x, z, TerrainStack.CLIMATE_BLEND, out);
      float karstT = out[TerrainStack.BIOME_T];
      float sum = 0.0F, wsum = 0.0F;
      for (int q = 0; q < count; q++) {
         float w = out[q * 5 + 2];
         sum += w * karstCountry(x, z, count == 1 && !Float.isNaN(karstT) ? karstT : out[q * 5], out[q * 5 + 1], stackSeed);
         wsum += w;
      }
      return wsum > 0.0F ? sum / wsum : 0.0F;
   }

   /**
    * The tower of grid cell (ix, iz), if one stands there: p gets its centre x and z, height, radius, phase, roundness,
    * how far it joins its neighbours, and its own seed. The same wherever it is asked (tile or biome).
    */
   public static boolean tower(int ix, int iz, int stackSeed, TerrainStack.ClimateSource source, float[] out, float[] p) {
      float sp = KARST_SPACING;
      float px = (ix + 0.15F + 0.7F * hash01i(ix, iz, stackSeed + 1)) * sp;
      float pz = (iz + 0.15F + 0.7F * hash01i(ix, iz, stackSeed + 2)) * sp;
      out[19] = Float.NaN;
      float country = karstCountryAt(source, stackSeed, px, pz, out);
      // the land's height at the tower's foot, where the climate source knows it (blocks above the sea)
      float above = out[19];
      float present = hash01i(ix, iz, stackSeed + 3);
      float dense = valueNoise(px / 520.0F, pz / 520.0F, stackSeed + 4127);
      if (country <= 0.05F || present > Math.min(0.97F, (0.45F + 0.45F * dense) * KARST_MORE)) {
         return false;
      }
      float low = 1.0F;
      if (!Float.isNaN(above)) {
         // towers standing in the sea: only some of them (Ha Long's islands, not a forest of them)
         if (above < 0.0F && hash01i(ix, iz, stackSeed + 9) < KARST_SEA_THIN) {
            return false;
         }
         // tower karst stands on low plains: on high ground the towers shrink away instead of walling plateaus
         low = 1.0F - step(above, KARST_HIGH_FROM, KARST_HIGH_TO);
         if (low <= 0.0F) {
            return false;
         }
      }
      float u = hash01i(ix, iz, stackSeed + 4);
      p[0] = px;
      p[1] = pz;
      // mostly small towers and knolls, now and then a big one (as Ha Long's islands run: a few tall, most small)
      // full height from KARST_FULL of karst country: the climate says where karst country is, not how tall its towers
      // stand, so towers rise across the country to near its edge (with 0.6, most of it held only stubs)
      p[2] = KARST_HEIGHT * (0.18F + 0.82F * (float)Math.pow(u, 1.8)) * step(country, 0.05F, KARST_FULL) * low;
      // a little narrower than they stand tall, never so wide they fill the gaps between them
      p[3] = Math.min(sp * 0.4F, Math.max(9.0F, p[2] * (0.32F + 0.25F * hash01i(ix, iz, stackSeed + 5))));
      p[4] = hash01i(ix, iz, stackSeed + 6) * 6.2831855F;
      p[5] = 0.25F + 0.35F * hash01i(ix, iz, stackSeed + 7);
      p[6] = step(dense, 0.45F, 0.75F);
      p[7] = (int)(hash01i(ix, iz, stackSeed + 8) * 0x7FFFFF) + ix * 7919 + iz * 104729;
      return p[2] > 0.0F;
   }

   /** How far the karst towers raise the ground at (x, z), worked out on its own (no terrain built): for the biome. */
   public static float karstRiseAt(TerrainStack.ClimateSource source, int stackSeed, float x, float z, float[] out, float[] p) {
      float sp = KARST_SPACING;
      int ix0 = (int)Math.floor(x / sp), iz0 = (int)Math.floor(z / sp);
      float rise = 0.0F;
      for (int dz = -2; dz <= 2; dz++) {
         for (int dx = -2; dx <= 2; dx++) {
            if (tower(ix0 + dx, iz0 + dz, stackSeed, source, out, p)) {
               rise = Math.max(rise, towerRise(x - p[0], z - p[1], p[2], p[3], p[4], p[5], p[6], (int)p[7]));
            }
         }
      }
      return rise;
   }

   /**
    * How far one karst tower raises the ground at (ex, ez) from its centre. A tower is one to three overlapping lobes
    * (so it stands as a twin peak, a ridge or a lumpy massif rather than a bullet), each built of stacked tiers about
    * eleven blocks tall: each tier steps in from the one below by a ledge that comes and goes round the tower, so the
    * walls rise in ragged shelves where plants take hold, with sheer faces between. The outline is scored by vertical
    * flutes a few blocks apart, as rain dissolves limestone, and the top tier is a rounded cap. A scree apron spreads at
    * the foot, wider where the towers stand close and join.
    */
   private static float towerRise(float ex, float ez, float height, float radius, float phase, float round, float join, int seed) {
      float best = 0.0F;
      int lobes = 1 + (int)(hash01i(seed, 1, 31) * 2.999F);
      // where the towers stand close (fengcong) their screes meet and join; no raised shared base, whose closed
      // hollows dammed the valleys (other mods' lakes and streams then cut sheer pits and slots through it)
      float baseH = 0.0F;
      for (int l = 0; l < lobes; l++) {
         float la = hash01i(seed, l, 37) * 6.2831855F;
         float lr = l == 0 ? 0.0F : radius * (0.4F + 0.35F * hash01i(seed, l, 41));
         float lx = ex - (float)Math.cos(la) * lr, lz = ez - (float)Math.sin(la) * lr;
         float lh = height * (l == 0 ? 1.0F : 0.5F + 0.4F * hash01i(seed, l, 43));
         float lrad = radius * (l == 0 ? 1.0F : 0.5F + 0.35F * hash01i(seed, l, 47));
         float dist = (float)Math.sqrt(lx * lx + lz * lz);
         float reach = lrad * (1.15F + 0.3F * join) + 4.0F;
         if (dist >= reach) {
            continue;
         }
         float ang = (float)Math.atan2(lz, lx);
         // the outline: broad swells, and a rough edge read from the ground's own position
         // the outline: broad swells, buttresses and bays, and vertical flutes a few blocks apart where rain has run down
         // and dissolved the rock (read from the ground's own position, so they score the walls without meeting in the middle)
         float outline = lrad * (1.0F + 0.12F * (float)Math.sin(2.0F * ang + phase + l) + 0.07F * (float)Math.sin(3.0F * ang + 2.0F * phase))
            + 3.5F * (valueNoise(lx / 11.0F + l * 3.1F, lz / 11.0F, seed + 53) - 0.5F) * 2.0F
            + 1.6F * (valueNoise(lx / 3.5F, lz / 3.5F + l * 2.3F, seed + 59) - 0.5F) * 2.0F;
         float d = dist / Math.max(4.0F, outline);
         float h = 0.0F;
         if (d < 1.0F) {
            // a sugarloaf: a rounded top steepening to near sheer lower walls
            // how sheer the lower wall is changes round the tower: a cliff on one side, a steep wooded slope on another
            float sheer = 0.5F + 0.75F * valueNoise(lx / 26.0F + l * 1.9F, lz / 26.0F, seed + 61);
            float body = (float)Math.pow(1.0 - Math.pow(d, 2.2 + 1.2 * round), sheer);
            h = lh * body;
            // cliff bands round part of the tower: the wall steps where a harder bed stands out
            float band = 9.0F + 7.0F * hash01i(seed, l, 71);
            float cliffs = step(valueNoise(lx / 28.0F + l, lz / 28.0F, seed + 73), 0.45F, 0.75F) * step(d, 0.35F, 0.6F);
            if (cliffs > 0.0F) {
               float f = h / band - (float)Math.floor(h / band);
               float stepped = ((float)Math.floor(h / band) + step(f, 0.55F, 0.95F)) * band;
               h += (stepped - h) * cliffs;
            }
            // weathered: a few blocks of knobs and hollows over the whole surface
            h += 2.5F * (valueNoise(lx / 6.0F, lz / 6.0F + l * 5.3F, seed + 79) - 0.5F) * 2.0F * Math.min(1.0F, body * 3.0F);
         }
         // the shared base (fengcong) and a scree skirt at the foot
         float skirt = Math.max(baseH, Math.min(8.0F + 6.0F * join, lh * (0.06F + 0.04F * join)) * (1.0F - step(d, 0.9F, 1.15F + 0.3F * join)));
         best = Math.max(best, Math.max(h, skirt));
      }
      // pinnacles round the foot, and in the water sea stacks: what is left of the tower's wall as it wears back
      int spires = (int)(hash01i(seed, 91, 3) * 3.999F);
      for (int k = 0; k < spires; k++) {
         float a = hash01i(seed, k, 93) * 6.2831855F;
         float off = radius * (1.05F + 0.5F * hash01i(seed, k, 95));
         float sx = ex - (float)Math.cos(a) * off, sz = ez - (float)Math.sin(a) * off;
         float sr = 2.5F + 3.5F * hash01i(seed, k, 97);
         // (never below 0: roughened at its middle it could be, and a power of a negative number is NaN, which left a hole)
         float sd = Math.max(0.0F, ((float)Math.sqrt(sx * sx + sz * sz) + 0.8F * (valueNoise(sx / 2.5F, sz / 2.5F, seed + k) - 0.5F) * 2.0F) / sr);
         if (sd < 1.0F) {
            float sh = height * (0.1F + 0.25F * hash01i(seed, k, 99)) + 6.0F;
            best = Math.max(best, sh * (float)Math.pow(1.0 - Math.pow(sd, 2.5), 0.6));
         }
      }
      return best;
   }

   /** Smooth value noise 0..1 at (x, z) in its own cells. */
   private static float valueNoise(float x, float z, int seed) {
      int ix = (int)Math.floor(x), iz = (int)Math.floor(z);
      float fx = x - ix, fz = z - iz;
      fx = fx * fx * (3.0F - 2.0F * fx);
      fz = fz * fz * (3.0F - 2.0F * fz);
      float a = hash01i(ix, iz, seed), b = hash01i(ix + 1, iz, seed), c = hash01i(ix, iz + 1, seed), d = hash01i(ix + 1, iz + 1, seed);
      return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
   }

   private static float hash01i(int x, int z, int seed) {
      int h = x * 374761393 + z * 668265263 + seed * 1274126177;
      h = (h ^ (h >>> 13)) * 1274126177;
      h ^= h >>> 16;
      return (h & 0xFFFFFF) / (float)0x1000000;
   }

   /**
    * Tower karst (Yangshuo, Ha Long Bay), for every world whatever its filters: where the land is hot and wet and lies
    * in a karst patch, steep limestone towers rise from it. Each tower stands on a jittered grid point; its height,
    * width, fluted outline and roundness come from the point, and how much it rises from the karst country at its
    * centre, so the towers thin out and shrink towards the patch's edge instead of stopping at a line. Walls rise near
    * straight up to a domed top, with a scree apron at the foot; where the patch is denser the towers widen and join at
    * their feet (cockpit karst, fengcong), elsewhere they stand alone on the plain (fenglin). In the sea they rise from
    * a shelf just under the water, as islands. River and lake channels are left as they are. Every column gets how much
    * karst country it is, which picks the karst biome there.
    */
   private void towers(Filterable map) {
      Cell[] cells = map.getBacking();
      int n = map.getBlockSize().total();
      int x0 = map.getBlockX();
      int z0 = map.getBlockZ();
      float[] out = new float[21];
      // the climate the towers are placed by (the climate source: with the Still Life bridge, the biomes' own), not the
      // cell's: karst country, its rock, streams and plants and its towers must agree
      TerrainStack.ClimateSource source = this.climateSource;
      float[] mark = map.addon();
      if (mark == null || !this.anyCountry(x0, z0, n, out)) {
         return;
      }
      for (int i = 0; i < n * n; i++) {
         Cell c = cells[i];
         float t = c.temperature, m = c.moisture;
         out[TerrainStack.BIOME_T] = Float.NaN;
         if (source != null && source.regions(x0 + i % n, z0 + i / n, 0.0F, out) > 0) {
            t = Float.isNaN(out[TerrainStack.BIOME_T]) ? out[0] : out[TerrainStack.BIOME_T];
            m = out[1];
         }
         mark[i] = Math.max(this.karstCountry(x0 + i % n, z0 + i / n, t, m),
            0.1F * limestoneCountry(x0 + i % n, z0 + i / n, t, m, this.seed));
      }
      // the towers that may reach this tile
      float sp = KARST_SPACING;
      int reachCells = 2;
      int cx0 = (int)Math.floor(x0 / sp) - reachCells, cz0 = (int)Math.floor(z0 / sp) - reachCells;
      int cn = (int)Math.ceil(n / sp) + 2 * reachCells + 1;
      float[] tx = new float[cn * cn], tz = new float[cn * cn], th = new float[cn * cn], tr = new float[cn * cn];
      float[] tph = new float[cn * cn], tround = new float[cn * cn], tjoin = new float[cn * cn];
      int[] tseed = new int[cn * cn];
      float[] tp = new float[8];
      for (int gz = 0; gz < cn; gz++) {
         for (int gx = 0; gx < cn; gx++) {
            int ix = cx0 + gx, iz = cz0 + gz, k = gz * cn + gx;
            if (!tower(ix, iz, this.seed, this.climateSource, out, tp)) {
               continue;
            }
            tx[k] = tp[0];
            tz[k] = tp[1];
            th[k] = tp[2];
            tr[k] = tp[3];
            tph[k] = tp[4];
            tround[k] = tp[5];
            tjoin[k] = tp[6];
            tseed[k] = (int)tp[7];
         }
      }
      boolean anyTower = false;
      for (float v : th) {
         anyTower |= v > 0.0F;
      }
      if (!anyTower) {
         return;
      }
      float waterTop = this.sea - 4.0F;
      float[] rises = new float[n * n];
      // where towers may rise at all, smoothed over a few blocks so it never leaves a lone hole in a tower: in the sea
      // only on a shallow bed (Ha Long Bay, none out of deep water), on fairly flat ground whatever its height (plains,
      // valley floors and plateaus, as Guizhou's tower karst stands high up; none up steep mountainsides: the slope over
      // 8 blocks), below the high-ground limit, and clear of the rivers, which run between the towers on open valley floor
      float[] gate = new float[n * n];
      for (int i = 0; i < n * n; i++) {
         Cell cell = cells[i];
         float h = cell.height / this.unit;
         int gx = i % n, gz = i / n;
         float slope = 0.0F;
         if (gx >= 4 && gz >= 4 && gx < n - 4 && gz < n - 4) {
            slope = Math.max(Math.abs(cells[i + 4].height - cells[i - 4].height), Math.abs(cells[i + 4 * n].height - cells[i - 4 * n].height)) / this.unit / 8.0F;
         }
         float g = step(h, this.sea - 30.0F, this.sea - 12.0F) * (1.0F - step(slope, KARST_SLOPE_FROM, KARST_SLOPE_TO))
            * (1.0F - step(h - this.sea, KARST_HIGH_FROM, KARST_HIGH_TO))
            * step(cell.riverMask, KARST_RIVER_CLEAR, KARST_RIVER_CLEAR + 0.3F);
         gate[i] = cell.terrain.isRiver() || cell.terrain.isLake() ? 0.0F : g;
      }
      float[] gt = new float[n * n];
      for (int pass = 0; pass < 2; pass++) {
         float[] src = pass == 0 ? gate : gt, dst = pass == 0 ? gt : gate;
         for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
               float sm = 0.0F;
               int c = 0;
               for (int d = -3; d <= 3; d++) {
                  int xx = pass == 0 ? x + d : x, zz = pass == 0 ? z : z + d;
                  if (xx >= 0 && zz >= 0 && xx < n && zz < n) {
                     sm += src[zz * n + xx];
                     c++;
                  }
               }
               dst[z * n + x] = sm / c;
            }
         }
      }
      for (int i = 0; i < n * n; i++) {
         Cell cell = cells[i];
         if (gate[i] <= 0.0F) {
            continue;
         }
         float bx = x0 + i % n, bz = z0 + i / n;
         int gxc = (int)Math.floor(bx / sp) - cx0, gzc = (int)Math.floor(bz / sp) - cz0;
         float rise = 0.0F;
         for (int dz = -reachCells; dz <= reachCells; dz++) {
            for (int dx = -reachCells; dx <= reachCells; dx++) {
               int gx = gxc + dx, gz = gzc + dz;
               if (gx < 0 || gz < 0 || gx >= cn || gz >= cn) {
                  continue;
               }
               int k = gz * cn + gx;
               if (th[k] <= 0.0F) {
                  continue;
               }
               rise = Math.max(rise, towerRise(bx - tx[k], bz - tz[k], th[k], tr[k], tph[k], tround[k], tjoin[k], tseed[k]));
            }
         }
         // a NaN anywhere would leave the column unraised, a hole in the tower: never let one through
         rises[i] = rise == rise ? rise * gate[i] : 0.0F;
      }
      // no slots: where two towers (or two lobes) stand closer than a dozen blocks, the gap between fills into a saddle
      // joining them, a little lower than the lower of the two walls. Left open, such a gap sat on low ground at the
      // water's level, flooded, and read as a river cut through a tower. Wider gaps stay open valley floor.
      float[] closed = rises.clone();
      int[][] axes = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
      for (int z = 7; z < n - 7; z++) {
         for (int x = 7; x < n - 7; x++) {
            int i = z * n + x;
            for (int[] ax : axes) {
               float a = 0.0F, b = 0.0F;
               for (int k = 1; k <= 7; k++) {
                  a = Math.max(a, rises[(z + ax[1] * k) * n + x + ax[0] * k]);
                  b = Math.max(b, rises[(z - ax[1] * k) * n + x - ax[0] * k]);
               }
               float wall = Math.min(a, b);
               if (wall > rises[i] + 12.0F) {
                  // never across a river or lake: a channel between two close towers was filled down its middle, a fin
                  // of rock splitting the water in two (the gate is 0 on water)
                  closed[i] = Math.max(closed[i], wall * 0.85F * gate[i]);
               }
            }
         }
      }
      rises = closed;
      // no lone spires: a column standing more than two blocks above all but two of its eight neighbours comes down to
      // the third highest of them (walls and ledges have high neighbours along them and stay)
      float[] kept = rises.clone();
      float[] nb = new float[8];
      for (int z = 1; z < n - 1; z++) {
         for (int x = 1; x < n - 1; x++) {
            int i = z * n + x;
            int q = 0;
            for (int dz = -1; dz <= 1; dz++) {
               for (int dx = -1; dx <= 1; dx++) {
                  if (dx != 0 || dz != 0) {
                     nb[q++] = rises[i + dz * n + dx];
                  }
               }
            }
            Arrays.sort(nb);
            if (rises[i] > nb[5] + 2.0F) {
               kept[i] = nb[5];
            } else if (rises[i] < nb[2] - 2.0F) {
               // and no one-block crevices where two tiers or lobes leave a gap: filled to the third lowest around
               // (not on water, as above)
               kept[i] = Math.max(rises[i], nb[2] * gate[i]);
            }
         }
      }
      for (int i = 0; i < n * n; i++) {
         Cell cell = cells[i];
         float rise = kept[i];
         if (rise <= 0.0F) {
            continue;
         }
         float h = cell.height / this.unit;
         // in the sea a tower rises from the bed: only under the tower itself is the bed brought up (to just under the
         // water), never round it, where a flat shelf showed as a ring a few blocks under the surface
         float base = h < waterTop ? h + (waterTop - h) * step(rise, 4.0F, 16.0F) : h;
         float to = base + rise;
         if (to > h) {
            cell.height = to * this.unit;
            // a tower is karst ground whatever the country around it; above 1 it also says how high the tower rises
            // (1 + rise / 1000), which the tower biome reads (TOWER_MARK): every other reader only asks >= 0.8
            mark[i] = Math.max(mark[i], 1.0F + Math.min(rise, 900.0F) / 1000.0F);
         }
      }
   }


   /** Whether any karst or limestone country may lie in a square: looked for every 24 blocks (the country is made of patches far wider). */
   private boolean anyCountry(int x0, int z0, int n, float[] out) {
      if (this.climateSource == null) {
         return false;
      }
      for (int z = 0; z < n + 24; z += 24) {
         for (int x = 0; x < n + 24; x += 24) {
            float wx = x0 + Math.min(x, n - 1), wz = z0 + Math.min(z, n - 1);
            if (valueNoise(wx / KARST_SCALE, wz / KARST_SCALE, this.seed + 4111) <= 0.24F) {
               continue;
            }
            out[TerrainStack.BIOME_T] = Float.NaN;
            if (this.climateSource.regions(wx, wz, 0.0F, out) > 0
               && limestoneCountry(wx, wz, Float.isNaN(out[TerrainStack.BIOME_T]) ? out[0] : out[TerrainStack.BIOME_T], out[1], this.seed) > 0.0F
               || karstCountryAt(this.climateSource, this.seed, wx, wz, out) > 0.0F) {
               return true;
            }
         }
      }
      return false;
   }

   private static float step(float v, float lo, float hi) {
      float t = clamp01((v - lo) / (hi - lo));
      return t * t * (3.0F - 2.0F * t);
   }

   private static float clamp01(float v) {
      return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
   }
}
