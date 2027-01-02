package addterrain.stack;

import addterrain.AdditionalTerrain;
import addterrain.stack.addon.LandAddon;
import addterrain.stack.addon.LandAddons;
import addterrain.stack.filter.Filterable;
import addterrain.stack.filter.Size;
import addterrain.stack.filter.TerrainStack;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.filter.Filter;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.WorldLookup;
import etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * The fine pass: the land after FreeTerraForged's rivers, worked out on tiles of 256 blocks with a 16 block border and kept.
 * FreeTerraForged's own cliff relaxation and erosion first, then our terrain filter stack, its gullies and the land of add-ons.
 * All that the stack changes fades out toward water: none of it at the water's edge, all of it from FADE blocks off, so it never
 * undercuts the land a river, lake or the sea lies in. The stack reaches a chunk past the land it shapes, which the small grids
 * FreeTerraForged filters on cannot give it; every one of those grids reads its land from these tiles instead, so they all agree
 * whatever their size.
 *
 * Ported from our fork's StackTiles without its rivers, glaciers, zones, real places and test plots (Task 2.1; the big pass before
 * rivers, Task 2.2, is to carry the stack's large-scale lowering). One per world (per GeneratorContext): no static world state.
 */
public final class FineTiles {
   public static final int SIZE = 256;
   /** Wide enough for the smoothing that keeps the stack's detail only (Sink.SIGMA, three times over) to see whole round every place. */
   public static final int BORDER = 32;
   public static final int TOTAL = SIZE + 2 * BORDER;
   /** From the water's edge to this many blocks off, the stack's changes come in (none at the edge, all from here on). */
   public static final float FADE = 20.0F;
   /** How far past a tile the water is looked for: at least FADE, in whole chunks. */
   static final int REACH = 64;
   /**
    * How far past its own 256 blocks a tile keeps its finished land: as far as FreeTerraForged's filter grids reach past the region
    * they are for (one chunk). A grid then takes all of its land from the one tile its region lies in, border included, instead of
    * building the neighbouring tiles for a chunk's width of border (which made a small area cost nine tiles).
    */
   public static final int MARGIN = 16;
   /** The side of what a tile keeps. */
   static final int KEPT_SIDE = SIZE + 2 * MARGIN;
   /** How many tiles are kept (about 1.5 MB each): 256 tiles (4,096 blocks square). */
   private static final int KEPT = Math.max(9, Integer.getInteger("additional_terrain.tilesKept", 256));
   private static final ThreadLocal<Cell> SAMPLE = ThreadLocal.withInitial(Cell::new);

   /** What the tile leaves in each column inside its border. */
   public static final class Data {
      final float[] height = new float[KEPT_SIDE * KEPT_SIDE];
      final float[] heightErosion = new float[KEPT_SIDE * KEPT_SIDE];
      final float[] sediment = new float[KEPT_SIDE * KEPT_SIDE];
      final float[] weirdness = new float[KEPT_SIDE * KEPT_SIDE];
      final float[] addon = new float[KEPT_SIDE * KEPT_SIDE];
      final float[] addonWater = new float[KEPT_SIDE * KEPT_SIDE];

      /** The finished height of a column of the tile (x and z from 0 to SIZE - 1). */
      public float height(int x, int z) {
         return this.height[(z + MARGIN) * KEPT_SIDE + x + MARGIN];
      }
   }

   private final GeneratorContext context;
   private final FilterSettings settings;
   /** The world's big pass (its types, placement and ranges), or null: settings made before there were types act as they were made. */
   private final BigPass big;
   private final MountainRanges ranges;
   private final TerrainStack stack;
   private final Filter[] before;
   private final ConcurrentHashMap<Long, CompletableFuture<Data>> tiles = new ConcurrentHashMap<>();
   private final ConcurrentLinkedQueue<Long> order = new ConcurrentLinkedQueue<>();
   /** Tiles read since they last came up to be dropped: they go to the back instead. */
   private final ConcurrentHashMap<Long, Boolean> used = new ConcurrentHashMap<>();

   /** Tiles dropped from those kept, packed (exactly: deflated, layers of only zeros left out); building one again takes a second. */
   private record Packed(byte[][] layers, long bytes) {
   }

   private final ConcurrentHashMap<Long, Packed> cold = new ConcurrentHashMap<>();
   private final ConcurrentLinkedQueue<Long> coldOrder = new ConcurrentLinkedQueue<>();
   private final AtomicLong coldBytes = new AtomicLong();
   private static final long COLD_BUDGET = Runtime.getRuntime().maxMemory() / 12;
   /** Tests only: false runs the fine pass as Task 2.1 had it (the stack's whole change after the rivers), to show the banks it left. */
   static volatile boolean DETAIL_ONLY = true;
   /** Tests only: shown the tile's cells after every step of its build. */
   static volatile java.util.function.BiConsumer<String, Cell[]> LOOK;

   private static void look(String step, Cell[] cells) {
      java.util.function.BiConsumer<String, Cell[]> l = LOOK;
      if (l != null) {
         l.accept(step, cells);
      }
   }

   /** Tiles built (for the log and tests). */
   public static final LongAdder BUILT = new LongAdder();

   private static float[][] layers(Data d) {
      return new float[][] {d.height, d.heightErosion, d.sediment, d.weirdness, d.addon, d.addonWater};
   }

   private static Packed pack(Data d) {
      float[][] all = layers(d);
      byte[][] out = new byte[all.length][];
      long bytes = 256L;
      java.util.zip.Deflater deflater = new java.util.zip.Deflater(1);
      try {
         for (int k = 0; k < all.length; k++) {
            float[] v = all[k];
            boolean zero = true;
            for (int i = 0; i < v.length && zero; i++) {
               zero = Float.floatToRawIntBits(v[i]) == 0;
            }
            if (zero) {
               continue;
            }
            // each float's four bytes in four planes: the slowly changing high bytes lie together and pack much better
            int n = v.length;
            byte[] planes = new byte[n * 4];
            for (int i = 0; i < n; i++) {
               int bits = Float.floatToRawIntBits(v[i]);
               planes[i] = (byte)(bits >>> 24);
               planes[n + i] = (byte)(bits >>> 16);
               planes[2 * n + i] = (byte)(bits >>> 8);
               planes[3 * n + i] = (byte)bits;
            }
            deflater.reset();
            deflater.setInput(planes);
            deflater.finish();
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(v.length);
            byte[] buf = new byte[65536];
            while (!deflater.finished()) {
               o.write(buf, 0, deflater.deflate(buf));
            }
            out[k] = o.toByteArray();
            bytes += out[k].length;
         }
      } finally {
         deflater.end();
      }
      return new Packed(out, bytes);
   }

   private static Data unpack(Packed p) {
      Data d = new Data();
      float[][] all = layers(d);
      java.util.zip.Inflater inflater = new java.util.zip.Inflater();
      try {
         for (int k = 0; k < all.length; k++) {
            if (p.layers[k] == null) {
               continue;
            }
            byte[] back = new byte[all[k].length * 4];
            inflater.reset();
            inflater.setInput(p.layers[k]);
            int n = 0;
            while (n < back.length) {
               int got = inflater.inflate(back, n, back.length - n);
               if (got == 0 && (inflater.finished() || inflater.needsInput())) {
                  break;
               }
               n += got;
            }
            if (n != back.length) {
               return null;
            }
            float[] v = all[k];
            int m = v.length;
            for (int i = 0; i < m; i++) {
               v[i] = Float.intBitsToFloat((back[i] & 0xFF) << 24 | (back[m + i] & 0xFF) << 16 | (back[2 * m + i] & 0xFF) << 8 | back[3 * m + i] & 0xFF);
            }
         }
      } catch (java.util.zip.DataFormatException e) {
         return null;
      } finally {
         inflater.end();
      }
      return d;
   }

   /** Keeps a tile dropped from those kept, packed; the oldest packed ones go past the budget. */
   private void keepPacked(long key, CompletableFuture<Data> made) {
      if (made == null || !made.isDone() || made.isCompletedExceptionally() || COLD_BUDGET <= 0L) {
         return;
      }
      Packed p = pack(made.join());
      if (this.cold.put(key, p) == null) {
         this.coldOrder.offer(key);
      }
      this.coldBytes.addAndGet(p.bytes);
      while (this.coldBytes.get() > COLD_BUDGET) {
         Long oldest = this.coldOrder.poll();
         if (oldest == null) {
            break;
         }
         Packed gone = this.cold.remove(oldest);
         if (gone != null) {
            this.coldBytes.addAndGet(-gone.bytes);
         }
      }
   }

   /** Whether these settings (as a world is made with them) shape anything FreeTerraForged's own filters do not. */
   public static boolean needed(FilterSettings settings) {
      FilterSettings acting = settings.acting();
      return acting.enabled && (acting.extras.gullies || !acting.runOrder().isEmpty()
         || acting.picks.values().stream().flatMap(List::stream).anyMatch(pick -> pick.on) || !LandAddons.all().isEmpty());
   }

   /** before: FreeTerraForged's own height filters (cliff relaxation, erosion, cliff relaxation), run on the tile ahead of the stack. */
   public FineTiles(GeneratorContext context, FilterSettings settings, Filter... before) {
      this(context, settings, null, before);
   }

   /** big: the world's big pass; the stack then runs by its types (TypeStack) and placement, on the ranges it found. */
   public FineTiles(GeneratorContext context, FilterSettings settings, BigPass big, Filter... before) {
      this.context = context;
      this.big = big;
      this.settings = big != null ? big.typed().settings : settings.acting();
      this.before = before;
      this.stack = new TerrainStack(this.settings, context.levels, (int)context.seed.root());
      if (big != null) {
         this.stack.chooser(big::slot);
      }
      // FreeTerraForged's climate runs smoothly from point to point (no regions with one climate each), so every point is its
      // own "region": its temperature and moisture, brought from -1..1 to the 0..1 the stack reads (read from a grid of points
      // CLIMATE_STEP blocks apart, kept: a point costs as much as a column of land)
      this.stack.climate((x, z, reach, out) -> {
         float gx = x / CLIMATE_STEP;
         float gz = z / CLIMATE_STEP;
         int ix = (int)Math.floor(gx);
         int iz = (int)Math.floor(gz);
         float fx = gx - ix;
         float fz = gz - iz;
         float t = 0.0F;
         float m = 0.0F;
         float above = 0.0F;
         float kt = 0.0F;
         for (int k = 0; k < 4; k++) {
            int nx = ix + (k & 1);
            int nz = iz + (k >> 1);
            float[] block = this.climate(nx >> 4, nz >> 4);
            int o = ((nz & 15) * 16 + (nx & 15)) * 4;
            float w = ((k & 1) == 0 ? 1.0F - fx : fx) * ((k >> 1) == 0 ? 1.0F - fz : fz);
            t += w * block[o];
            m += w * block[o + 1];
            above += w * block[o + 2];
            kt += w * block[o + 3];
         }
         out[0] = t;
         out[1] = m;
         out[2] = 1.0F;
         out[3] = x;
         out[4] = z;
         // how high the land stands here before any filter (blocks above the sea, below 0 in the sea)
         out[19] = above;
         // the biomes' own temperature; the filter groups read out[0], the terrain's
         out[TerrainStack.BIOME_T] = kt;
         out[20] = 1.0F;
         return 1;
      });
      this.ranges = big != null ? big.ranges() : new MountainRanges(context, this.settings.split);
      this.stack.ranges(this.ranges);
      // (for land add-ons: the land as it is before any filter)
      this.stack.ground(this::ground);
   }

   public TerrainStack stack() {
      return this.stack;
   }

   public FilterSettings settings() {
      return this.settings;
   }

   // ---------------------------------------------------------------------------------------------------------------- climate

   private static final int CLIMATE_STEP = 32;
   private final ConcurrentHashMap<Long, float[]> climates = new ConcurrentHashMap<>();

   /**
    * The Still Life bridge's own temperature at sea level (-1..1, NaN until it knows the world), when the bridge is installed:
    * with its latitude climate the biomes follow it rather than FreeTerraForged's temperature, and what is placed by climate
    * (land add-ons) must too. -Dadditional_terrain.biomeClimate=ftf keeps FreeTerraForged's temperature.
    */
   private static final MethodHandle BRIDGE_TEMPERATURE = bridgeTemperature();
   private static volatile boolean bridgeLogged;

   /** Whether the biomes have a climate of their own (the Still Life bridge's), given to land add-ons as TerrainStack.BIOME_T. */
   public static boolean biomeClimate() {
      return BRIDGE_TEMPERATURE != null;
   }

   private static MethodHandle bridgeTemperature() {
      if ("ftf".equals(System.getProperty("additional_terrain.biomeClimate"))) {
         return null;
      }
      try {
         Class<?> bridge = Class.forName("stilllife.ftfbridge.StillLifeClimateBridge", false, FineTiles.class.getClassLoader());
         Method m = bridge.getDeclaredMethod("seaLevelTemperature", int.class, int.class);
         m.setAccessible(true);
         return MethodHandles.lookup().unreflect(m);
      } catch (Throwable t) {
         return null;
      }
   }

   /** The bridge's temperature (0..1) at a point, or NaN where it has none. */
   private static float bridgeTemperature(int x, int z) {
      if (BRIDGE_TEMPERATURE == null) {
         return Float.NaN;
      }
      try {
         float t = (float)BRIDGE_TEMPERATURE.invokeExact(x, z);
         if (!bridgeLogged && !Float.isNaN(t)) {
            bridgeLogged = true;
            AdditionalTerrain.LOG.info("Additional Terrain: what is placed by climate follows the Still Life bridge's, as its biomes do");
         }
         return Float.isNaN(t) ? Float.NaN : 0.5F + 0.5F * Math.max(-1.0F, Math.min(1.0F, t));
      } catch (Throwable e) {
         return Float.NaN;
      }
   }

   /** Whether the Still Life bridge has not been asked about this world yet, so that its climate is not known. */
   public boolean climateUnknown() {
      return BRIDGE_TEMPERATURE != null && Float.isNaN(bridgeTemperature(0, 0));
   }

   /**
    * The temperature and moisture (0 to 1) and the land's height above the sea (blocks, before any filter) of 16 by 16 points
    * CLIMATE_STEP blocks apart, and the biomes' own temperature.
    */
   private float[] climate(int bx, int bz) {
      long key = key(bx, bz);
      float[] block = this.climates.get(key);
      if (block == null) {
         block = new float[16 * 16 * 4];
         Cell cell = new Cell();
         float unit = this.context.levels.unit;
         float sea = this.context.levels.water;
         // kept only when the bridge (if there is one) already knew the world, so its climate is never mixed with ours
         boolean keep = BRIDGE_TEMPERATURE == null || !this.climateUnknown();
         Heightmap heightmap = this.context.heightmap;
         for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
               int wx = (bx * 16 + x) * CLIMATE_STEP, wz = (bz * 16 + z) * CLIMATE_STEP;
               cell.reset();
               float t = bridgeTemperature(wx, wz);
               if (this.big != null) {
                  // the land the big pass starts from, as it judges climates by
                  float[] c = this.big.climate((float)wx, (float)wz);
                  block[(z * 16 + x) * 4] = c[0];
                  block[(z * 16 + x) * 4 + 1] = c[1];
                  block[(z * 16 + x) * 4 + 2] = c[2];
                  block[(z * 16 + x) * 4 + 3] = Float.isNaN(t) ? c[0] : t;
                  continue;
               }
               // without rivers: the terrain's own land and its climate
               heightmap.applyTerrain(cell, (float)wx, (float)wz);
               heightmap.applyClimate(cell, (float)wx, (float)wz, true);
               block[(z * 16 + x) * 4] = 0.5F + 0.5F * cell.temperature;
               block[(z * 16 + x) * 4 + 1] = 0.5F + 0.5F * cell.moisture;
               block[(z * 16 + x) * 4 + 2] = (cell.height - sea) / unit;
               block[(z * 16 + x) * 4 + 3] = Float.isNaN(t) ? 0.5F + 0.5F * cell.temperature : t;
            }
         }
         if (keep) {
            if (this.climates.size() > 4096) {
               this.climates.clear();
            }
            this.climates.put(key, block);
         }
      }
      return block;
   }

   // ------------------------------------------------------------------------------------------------------------------ land

   /** The land before any filter: the terrain's own, with FreeTerraForged's rivers carved into it. */
   private void ground(Cell cell, float x, float z) {
      Heightmap heightmap = this.context.heightmap;
      heightmap.applyTerrain(cell, x, z);
      heightmap.applyRivers(cell, x, z, heightmap.continent().getRivermap(cell));
   }

   private float source(float x, float z) {
      Cell cell = SAMPLE.get().reset();
      this.ground(cell, x, z);
      return cell.height;
   }

   /** (One and the same for all tiles, or what the stack keeps of the land is forgotten with every tile.) */
   private final TerrainStack.HeightSource land = this::source;

   /** Whether a cell holds water as FreeTerraForged counts it (Heightmap.applyClimate): the sea, a river, a lake, a wetland. */
   static boolean water(Cell c, Levels levels) {
      boolean hydrology = c.terrain.isRiver() || c.terrain.isLake() || c.terrain.isWetland();
      float level = c.riverWaterLevel > 0.0F ? c.riverWaterLevel : levels.water;
      return c.erosionMask || c.height <= levels.ground || hydrology && c.height <= level;
   }

   /**
    * How much of the stack's change a place gets by its distance from the nearest water (blocks): 0 at the water's edge, rising
    * smoothly to 1 at FADE blocks and beyond.
    */
   public static float fade(float distance) {
      float t = Math.max(0.0F, Math.min(1.0F, (distance - 1.0F) / (FADE - 1.0F)));
      return t * t * (3.0F - 2.0F * t);
   }

   /**
    * The distance (blocks, chamfered, as far as most) from every place of a square of n by n to the nearest place marked wet, 0 on
    * one. Two passes of the eight neighbours: exact for the chamfer measure, so squares that overlap agree where both see far enough.
    */
   static float[] toWater(boolean[] wet, int n, float most) {
      float[] d = new float[n * n];
      for (int i = 0; i < d.length; i++) {
         d[i] = wet[i] ? 0.0F : most;
      }
      final float diag = 1.4142F;
      for (int z = 0; z < n; z++) {
         for (int x = 0; x < n; x++) {
            int i = z * n + x;
            float v = d[i];
            if (x > 0) {
               v = Math.min(v, d[i - 1] + 1.0F);
            }
            if (z > 0) {
               v = Math.min(v, d[i - n] + 1.0F);
               if (x > 0) {
                  v = Math.min(v, d[i - n - 1] + diag);
               }
               if (x < n - 1) {
                  v = Math.min(v, d[i - n + 1] + diag);
               }
            }
            d[i] = v;
         }
      }
      for (int z = n - 1; z >= 0; z--) {
         for (int x = n - 1; x >= 0; x--) {
            int i = z * n + x;
            float v = d[i];
            if (x < n - 1) {
               v = Math.min(v, d[i + 1] + 1.0F);
            }
            if (z < n - 1) {
               v = Math.min(v, d[i + n] + 1.0F);
               if (x < n - 1) {
                  v = Math.min(v, d[i + n + 1] + diag);
               }
               if (x > 0) {
                  v = Math.min(v, d[i + n - 1] + diag);
               }
            }
            d[i] = v;
         }
      }
      return d;
   }

   private final WetChunks wetChunks = new WetChunks(this::wetOf);

   private java.util.function.IntPredicate wetOf(int cx, int cz) {
      Cell[] raw = this.context.rawChunkCache.getRawChunk(cx, cz);
      return i -> water(raw[i], this.context.levels);
   }

   /** How far each place of the tile (TOTAL by TOTAL from x0, z0) lies from water (blocks, BySea.WATER_TO at most). */
   private float[] waterOf(int x0, int z0) {
      int c0x = (x0 - REACH) >> 4, c0z = (z0 - REACH) >> 4, chunks = (TOTAL + 2 * REACH) / 16, n = chunks * 16;
      boolean[] wet = new boolean[n * n];
      eachChunk(chunks, (cx, cz) -> {
         long[] bits = this.wetChunks.at(c0x + cx, c0z + cz);
         for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
               wet[(cz * 16 + z) * n + cx * 16 + x] = WetChunks.wet(bits, z * 16 + x);
            }
         }
      });
      float[] d = toWater(wet, n, BySea.WATER_TO);
      float[] out = new float[TOTAL * TOTAL];
      int ox = x0 - c0x * 16, oz = z0 - c0z * 16;
      for (int z = 0; z < TOTAL; z++) {
         for (int x = 0; x < TOTAL; x++) {
            out[z * TOTAL + x] = d[(z + oz) * n + x + ox];
         }
      }
      return out;
   }

   /**
    * Brings what the stack changed back toward what FreeTerraForged's own filters made (ftf*: those heights and fields), by how near
    * water each place is (much: fade()). Where much is 0 the place is exactly FreeTerraForged's.
    */
   static void fadeToward(Cell[] cells, float[] much, float[] ftfHeight, float[] ftfErosion, float[] ftfSediment) {
      for (int i = 0; i < cells.length; i++) {
         float k = much[i];
         if (k >= 1.0F) {
            continue;
         }
         Cell c = cells[i];
         c.height = ftfHeight[i] + (c.height - ftfHeight[i]) * k;
         c.heightErosion = ftfErosion[i] + (c.heightErosion - ftfErosion[i]) * k;
         c.sediment = ftfSediment[i] + (c.sediment - ftfSediment[i]) * k;
      }
   }

   /** Takes the big pass's lowering (BigPass.sinkAt, read every 4 blocks and laid in between) back out of the land of a tile. */
   private void lessSink(Cell[] cells, int x0, int z0) {
      int step = 4, gn = TOTAL / step + 2;
      float[] g = new float[gn * gn];
      for (int j = 0; j < gn; j++) {
         for (int i = 0; i < gn; i++) {
            g[j * gn + i] = this.big.sinkAt(x0 + i * step, z0 + j * step);
         }
      }
      float unit = this.context.levels.unit;
      for (int z = 0; z < TOTAL; z++) {
         int j = z / step;
         float fz = (z % step) / (float)step;
         for (int x = 0; x < TOTAL; x++) {
            int i = x / step;
            float fx = (x % step) / (float)step;
            float b = (g[j * gn + i] * (1 - fx) + g[j * gn + i + 1] * fx) * (1 - fz) + (g[(j + 1) * gn + i] * (1 - fx) + g[(j + 1) * gn + i + 1] * fx) * fz;
            cells[z * TOTAL + x].height -= b * unit;
         }
      }
   }

   /** Takes out of the filters' change (heights against was) whatever of it, smoothed by a Gaussian of sigma blocks, lifts the land. */
   static void noRaiseAtLarge(Cell[] cells, float[] was, int n, float sigma) {
      float[] before = new float[cells.length];
      for (int i = 0; i < cells.length; i++) {
         before[i] = cells[i].height;
      }
      detailOnly(cells, was, n, sigma);
      for (int i = 0; i < cells.length; i++) {
         // detailOnly left before - low; the low part, where it lifts, goes
         float low = before[i] - cells[i].height;
         cells[i].height = before[i] - Math.max(0.0F, low);
      }
   }

   /**
    * Keeps only the detail of what the filters changed (heights against was): the change smoothed by a Gaussian of sigma blocks
    * (three sigma at most, and no further than the square reaches, the weights made up to one where it is cut) is taken back out.
    */
   static void detailOnly(Cell[] cells, float[] was, int n, float sigma) {
      int r = Math.min((int)Math.ceil(3.0F * sigma), n / 2);
      float[] k = new float[2 * r + 1];
      for (int i = -r; i <= r; i++) {
         k[i + r] = (float)Math.exp(-(i * i) / (2.0 * sigma * sigma));
      }
      float[] d = new float[n * n], across = new float[n * n];
      for (int i = 0; i < d.length; i++) {
         d[i] = cells[i].height - was[i];
      }
      for (int z = 0; z < n; z++) {
         for (int x = 0; x < n; x++) {
            float sum = 0.0F, w = 0.0F;
            for (int i = Math.max(0, x - r); i <= Math.min(n - 1, x + r); i++) {
               sum += k[i - x + r] * d[z * n + i];
               w += k[i - x + r];
            }
            across[z * n + x] = sum / w;
         }
      }
      for (int x = 0; x < n; x++) {
         for (int z = 0; z < n; z++) {
            float sum = 0.0F, w = 0.0F;
            for (int j = Math.max(0, z - r); j <= Math.min(n - 1, z + r); j++) {
               sum += k[j - z + r] * across[j * n + x];
               w += k[j - z + r];
            }
            cells[z * n + x].height -= sum / w;
         }
      }
   }

   /**
    * What was land before the filters is still land after them: a filter that smooths or sinks a sea cliff could take it far below
    * the sea. The lower limit rises gently with the land that was there, so where it holds there is a sloping shore.
    */
   /**
    * How far the filters may wear a headland of a cliff coast lower than the big pass made it (blocks): its top is a narrow ridge
    * falling to the sea, along which FreeTerraForged's erosion would cut one trench, leaving its sides standing as rims.
    */
   static final float HEADLAND_WEAR = 8.0F;

   /** The headlands' land at most HEADLAND_WEAR under what the big pass planned (planned: the land before any filter). */
   private void keepHeadlands(Cell[] cells, int x0, int z0, float[] planned) {
      if (this.big == null || this.big.headlands() == null) {
         return;
      }
      addterrain.arches.Headland[] near = this.big.headlands().near(x0, z0, x0 + TOTAL - 1, z0 + TOTAL - 1);
      if (near.length == 0) {
         return;
      }
      float unit = this.context.levels.unit, sea = this.context.levels.water;
      for (int z = 0; z < TOTAL; z++) {
         for (int x = 0; x < TOTAL; x++) {
            int wx = x0 + x, wz = z0 + z;
            int i = z * TOTAL + x;
            Cell c = cells[i];
            if (planned[i] <= sea + unit || c.height >= planned[i] - 0.5F * unit) {
               continue;
            }
            for (addterrain.arches.Headland h : near) {
               double hold = wx >= h.minX && wx <= h.maxX && wz >= h.minZ && wz <= h.maxZ ? h.hold(wx, wz) : 0.0;
               if (hold > 0.02) {
                  // ever more behind the shore, so its land runs on into the worn land there without a step
                  // (all of a small wear, ever less of more: its gullies stay, no flat floor to them)
                  float wear = (float) (HEADLAND_WEAR / (hold * hold)), worn = (planned[i] - c.height) / unit;
                  c.height = planned[i] - wear * (1.0F - (float) Math.exp(-worn / wear)) * unit;
                  break;
               }
            }
         }
      }
   }

   /** The filters' lowering held back near the sea and by rivers (BySea), so neither a coast's old edge nor a river's bank is left standing as a rib. */
   private void bySea(Cell[] cells, float[] was, float[] water, int x0, int z0) {
      float unit = this.context.levels.unit, sea = this.context.levels.water;
      Cell probe = new Cell();
      float[] d = BySea.distance((x, z) -> {
         this.context.heightmap.applyTerrain(probe.reset(), x, z);
         return (probe.height - sea) / unit;
      }, x0, z0, TOTAL);
      float[] lowered = new float[cells.length];
      for (int i = 0; i < cells.length; i++) {
         lowered[i] = was[i] > sea ? (was[i] - cells[i].height) / unit : 0.0F;
      }
      // what they lowered at large is eased in from the shore; their detail, the gullies and ledges, stays right up to it
      float[] broad = d == null ? null : BySea.broad(lowered, TOTAL);
      for (int i = 0; i < cells.length; i++) {
         if (was[i] > sea) {
            float all = d == null ? lowered[i] : BySea.kept(broad[i], d[i]) + BySea.detail(lowered[i] - broad[i], (was[i] - sea) / unit);
            cells[i].height = was[i] - (DETAIL_ONLY ? BySea.byWater(all, water[i]) : all) * unit;
         }
      }
   }

   /** Ground up to so steep (blocks a block) is calmed whole, from CALM_END on not at all; land nearer a place's height than CALM_LIKE blocks counts for it. */
   private static final float CALM_FULL = 0.4F, CALM_END = 0.85F, CALM_LIKE = 1.4F;
   private static final int CALM_REACH = 5;

   /**
    * Takes the scratches out of gentle ground, which leave lone blocks and ragged edges on it (FreeTerraForged's erosion makes most of
    * them): each place becomes the mean of the land near it of about its own height, so edges, cliffs and all that is larger stay.
    */
   static void calm(Cell[] cells, int n, float unit, float sea) {
      int r = CALM_REACH, side = 2 * r + 1;
      float[] near = new float[side * side], h = new float[cells.length], out = new float[cells.length];
      for (int j = 0; j < near.length; j++) {
         int dx = j % side - r, dz = j / side - r;
         near[j] = (float) Math.exp(-(dx * dx + dz * dz) / (2.0 * 2.5 * 2.5));
      }
      for (int i = 0; i < h.length; i++) {
         h[i] = (cells[i].height - sea) / unit;
      }
      eachChunk(n / 16, (cx, cz) -> {
         for (int z = cz * 16; z < cz * 16 + 16; z++) {
            for (int x = cx * 16; x < cx * 16 + 16; x++) {
               int i = z * n + x;
               float here = h[i];
               out[i] = here;
               if (here <= 1.0F) {
                  continue;
               }
               // how steep the ground is at large
               int x0 = Math.max(0, x - 6), x1 = Math.min(n - 1, x + 6), z0 = Math.max(0, z - 6), z1 = Math.min(n - 1, z + 6);
               float gx = (h[z * n + x1] - h[z * n + x0]) / (x1 - x0), gz = (h[z1 * n + x] - h[z0 * n + x]) / (z1 - z0), steep = (float) Math.sqrt(gx * gx + gz * gz);
               if (steep >= CALM_END) {
                  continue;
               }
               float sum = 0.0F, all = 0.0F;
               for (int dz = Math.max(-r, -z); dz <= Math.min(r, n - 1 - z); dz++) {
                  int row = (z + dz) * n + x, j = (dz + r) * side + r;
                  for (int dx = Math.max(-r, -x); dx <= Math.min(r, n - 1 - x); dx++) {
                     float to = h[row + dx], d = (to - here) / CALM_LIKE;
                     d *= d;
                     float w = near[j + dx] / (1.0F + d * d);
                     sum += w * to;
                     all += w;
                  }
               }
               out[i] = here + (sum / all - here) * smooth((CALM_END - steep) / (CALM_END - CALM_FULL)) * Math.min(1.0F, here - 1.0F);
            }
         }
      });
      for (int i = 0; i < h.length; i++) {
         if (out[i] != h[i]) {
            cells[i].height = sea + out[i] * unit;
         }
      }
   }

   private static float smooth(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      return t * t * (3.0F - 2.0F * t);
   }

   private void aboveSea(Cell[] cells, float[] was) {
      float unit = this.context.levels.unit;
      float shore = this.context.levels.water + 1.0F * unit;
      for (int i = 0; i < cells.length; i++) {
         if (was[i] > shore) {
            float least = shore + 0.14F * (was[i] - shore);
            if (cells[i].height < least) {
               cells[i].height = least;
            }
         }
      }
   }

   /**
    * Cores that help a tile read its raw land (FreeTerraForged's raw chunks, which never wait for a tile, so this cannot deadlock) and
    * build the tiles round one just built ahead of need. While one tile is built the game's other worldgen threads mostly wait for it.
    */
   private static final int CORES = Runtime.getRuntime().availableProcessors();
   /** Three of them, on a machine of many cores a quarter of those (eight at most). */
   private static final int HELPERS = Math.max(Math.max(1, Math.min(3, CORES - 1)), Math.min(8, CORES / 4));
   /**
    * Tiles built ahead at once: two, on a machine of many cores a quarter of those (eight at most). The far view and the game's own chunks come
    * outward in rings, many threads to the same few tiles: with too few on their way ahead of them all of those wait while the cores idle.
    */
   private static final int AHEADS = Integer.getInteger("additional_terrain.aheadThreads", Math.max(2, Math.min(8, CORES / 4)));
   /** How far round a tile just built others are built ahead (tiles), as many as the threads for it can keep up with. */
   private static final int AHEAD_REACH = Integer.getInteger("additional_terrain.aheadReach", AHEADS >= 6 ? 2 : 1);
   /** The places round a tile, nearest first. */
   private static final int[][] ROUND = java.util.stream.IntStream.range(0, (2 * AHEAD_REACH + 1) * (2 * AHEAD_REACH + 1))
      .mapToObj(i -> new int[] {i % (2 * AHEAD_REACH + 1) - AHEAD_REACH, i / (2 * AHEAD_REACH + 1) - AHEAD_REACH}).filter(d -> d[0] != 0 || d[1] != 0)
      .sorted(java.util.Comparator.comparingInt(d -> d[0] * d[0] + d[1] * d[1])).toArray(int[][]::new);
   private static final java.util.concurrent.ThreadPoolExecutor HELP = new java.util.concurrent.ThreadPoolExecutor(
      HELPERS, HELPERS,
      30L, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(), r -> {
         Thread t = new Thread(r, "additional-terrain-raw");
         t.setDaemon(true);
         t.setPriority(Thread.MIN_PRIORITY);
         return t;
      });
   private static final java.util.concurrent.ThreadPoolExecutor AHEAD = new java.util.concurrent.ThreadPoolExecutor(AHEADS, AHEADS, 30L, java.util.concurrent.TimeUnit.SECONDS,
      new java.util.concurrent.LinkedBlockingDeque<>(128), r -> {
         Thread t = new Thread(r, "additional-terrain-tiles-ahead");
         t.setDaemon(true);
         t.setPriority(Thread.MIN_PRIORITY);
         return t;
      }, (late, pool) -> {
         // full: the oldest goes, it is the farthest behind
         if (!pool.isShutdown()) {
            if (pool.getQueue().poll() instanceof Ahead old) {
               old.owner.queued.remove(old.key);
            }
            pool.execute(late);
         }
      });

   /** One tile to be built ahead of need. */
   private record Ahead(FineTiles owner, long key, int tx, int tz) implements Runnable {
      @Override
      public void run() {
         this.owner.queued.remove(this.key);
         if (!this.owner.closed && !this.owner.tiles.containsKey(this.key)) {
            try {
               this.owner.tile(this.tx, this.tz, false);
            } catch (Throwable ignored) {
               // built again when it is really asked for
            }
         }
      }
   }
   /** -Dadditional_terrain.ahead=false: no tiles built ahead of need. */
   static volatile boolean BUILD_AHEAD = !"false".equals(System.getProperty("additional_terrain.ahead"));
   private volatile boolean closed;

   /** Tests only: waits until no tile is being built ahead. */
   static void quietForTests() throws InterruptedException {
      while (AHEAD.getActiveCount() > 0 || !AHEAD.getQueue().isEmpty()) {
         Thread.sleep(20L);
      }
   }

   private interface ChunkWork {
      void at(int cx, int cz);
   }

   /**
    * Every chunk of a square of chunks by chunks, shared among the helping cores and the caller. The caller never joins a ForkJoin task
    * (which runs other queued work while it waits: a biome task of the game's that came back for the very region being made waited
    * for itself), it parks until every chunk is done; a helper that starts late finds nothing left.
    */
   private static void eachChunk(int chunks, ChunkWork work) {
      int n = chunks * chunks;
      java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger(), done = new java.util.concurrent.atomic.AtomicInteger();
      java.util.concurrent.atomic.AtomicReference<Throwable> failed = new java.util.concurrent.atomic.AtomicReference<>();
      Thread asked = Thread.currentThread();
      Runnable share = () -> {
         for (int i; (i = next.getAndIncrement()) < n; ) {
            try {
               work.at(i % chunks, i / chunks);
            } catch (Throwable t) {
               failed.compareAndSet(null, t);
            } finally {
               if (done.incrementAndGet() == n) {
                  java.util.concurrent.locks.LockSupport.unpark(asked);
               }
            }
         }
      };
      if (Thread.currentThread().getName().startsWith("additional-terrain-raw")) {
         share.run();
      } else {
         for (int k = 0; k < HELP.getCorePoolSize(); k++) {
            HELP.execute(share);
         }
         share.run();
         while (done.get() < n) {
            java.util.concurrent.locks.LockSupport.parkNanos(20_000_000L);
         }
      }
      Throwable t = failed.get();
      if (t instanceof RuntimeException e) {
         throw e;
      } else if (t instanceof Error e) {
         throw e;
      } else if (t != null) {
         throw new RuntimeException(t);
      }
   }

   /** A tile another thread is building, waited for without running other queued work meanwhile (see eachChunk). */
   private static final java.util.concurrent.atomic.LongAdder WAITED = new java.util.concurrent.atomic.LongAdder(), SPENT = new java.util.concurrent.atomic.LongAdder(), ALL = new java.util.concurrent.atomic.LongAdder();
   private static final java.util.concurrent.atomic.AtomicLong TOLD_AT = new java.util.concurrent.atomic.AtomicLong(System.nanoTime());
   private static final long[] TOLD = new long[3];

   /** Once a minute while land is made: how many tiles, how long one takes, and how long the game's threads waited for them. */
   private static void tell(long nanos) {
      SPENT.add(nanos);
      ALL.increment();
      long at = TOLD_AT.get(), now = System.nanoTime();
      if (now - at < 60_000_000_000L || !TOLD_AT.compareAndSet(at, now)) {
         return;
      }
      synchronized (TOLD) {
         long n = ALL.sum(), spent = SPENT.sum(), waited = WAITED.sum();
         double s = (now - at) / 1e9;
         AdditionalTerrain.LOG.info(String.format(java.util.Locale.ROOT, "Additional Terrain land: %d tiles of 16 x 16 chunks in %.0f s, %.0f ms each; %.1f threads building, %.1f waiting for them on average",
            n - TOLD[0], s, (spent - TOLD[1]) / 1e6 / Math.max(1, n - TOLD[0]), (spent - TOLD[1]) / 1e9 / s, (waited - TOLD[2]) / 1e9 / s));
         TOLD[0] = n;
         TOLD[1] = spent;
         TOLD[2] = waited;
      }
   }

   private static Data await(CompletableFuture<Data> made) {
      if (!made.isDone()) {
         Thread waits = Thread.currentThread();
         made.whenComplete((data, failed) -> java.util.concurrent.locks.LockSupport.unpark(waits));
         long from = System.nanoTime();
         while (!made.isDone()) {
            // meanwhile it takes a share of the raw land and the rows the tiles being built have to give away (these never wait for a tile)
            Runnable share = HELP.getQueue().poll();
            if (share != null) {
               share.run();
            } else {
               java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L);
            }
         }
         WAITED.add(System.nanoTime() - from);
      }
      return made.join();
   }

   /** The tiles waiting to be built ahead. */
   private final java.util.Set<Long> queued = ConcurrentHashMap.newKeySet();

   /** The tiles round one just built, built ahead of need by two cores of low priority (a tile already there or on its way is left). */
   private void ahead(int tx, int tz) {
      if (!BUILD_AHEAD || this.closed) {
         return;
      }
      for (int[] d : ROUND) {
         int ax = tx + d[0], az = tz + d[1];
         long key = key(ax, az);
         if (this.tiles.containsKey(key) || this.cold.containsKey(key) || !this.queued.add(key)) {
            continue;
         }
         AHEAD.execute(new Ahead(this, key, ax, az));
      }
   }

   /** -Dadditional_terrain.tileTimes=true: each tile's build says in the log where its time went (and the stack's filters', summed). */
   static final boolean TIMES = Boolean.getBoolean("additional_terrain.tileTimes");

   /** How many times a tile was built on the server thread this session (each one stalls the game for its whole build). */
   private static final java.util.concurrent.atomic.AtomicInteger ON_SERVER_THREAD = new java.util.concurrent.atomic.AtomicInteger();

   /** A tile built on the server thread stalls the game: said in the log with who asked, the first few times, so a check finds it. */
   private static void warnIfServerThread() {
      if (!"Server thread".equals(Thread.currentThread().getName())) {
         return;
      }
      int n = ON_SERVER_THREAD.incrementAndGet();
      if (n <= 3 || Integer.bitCount(n) == 1) {
         StringBuilder who = new StringBuilder();
         int shown = 0;
         for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
            String c = e.getClassName();
            if (c.startsWith("java.") || c.startsWith("jdk.") || c.contains("FineTiles")) {
               continue;
            }
            who.append(shown == 0 ? "" : " < ").append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(e.getMethodName());
            if (++shown == 6) {
               break;
            }
         }
         addterrain.AdditionalTerrain.LOG.warn("Additional Terrain: a fine tile was built on the server thread ({} so far), which stalls the game; asked by {}", n, who);
      }
   }

   private Data build(int tx, int tz) {
      warnIfServerThread();
      if (TIMES && TerrainStack.PROFILE == null) {
         TerrainStack.PROFILE = new ConcurrentHashMap<>();
      }
      long t0 = System.nanoTime();
      int x0 = tx * SIZE - BORDER;
      int z0 = tz * SIZE - BORDER;
      Cell[] cells = new Cell[TOTAL * TOTAL];
      int c0x = x0 >> 4;
      int c0z = z0 >> 4;
      int chunks = TOTAL / 16;
      eachChunk(chunks, (cx, cz) -> {
         Cell[] raw = this.context.rawChunkCache.getRawChunk(c0x + cx, c0z + cz);
         if (!this.wetChunks.has(c0x + cx, c0z + cz)) {
            this.wetChunks.put(c0x + cx, c0z + cz, i -> water(raw[i], this.context.levels));
         }
         for (int z = 0; z < 16; z++) {
            int row = (cz * 16 + z) * TOTAL + cx * 16;
            for (int x = 0; x < 16; x++) {
               Cell cell = new Cell();
               cell.copyFrom(raw[z * 16 + x]);
               cells[row + x] = cell;
            }
         }
      });
      long t1 = System.nanoTime();
      Grid grid = new Grid(x0, z0, cells);
      float[] planned = new float[cells.length];
      for (int i = 0; i < cells.length; i++) {
         planned[i] = cells[i].height;
      }
      look("rivers", cells);
      // FreeTerraForged's own three, as it runs them
      for (Filter filter : this.before) {
         filter.apply(grid, x0, z0, 1);
      }
      float[] was = new float[cells.length], ftfErosion = new float[cells.length], ftfSediment = new float[cells.length];
      for (int i = 0; i < cells.length; i++) {
         Cell c = cells[i];
         was[i] = c.height;
         ftfErosion[i] = c.heightErosion;
         ftfSediment[i] = c.sediment;
      }
      look("FTF filters", cells);
      float[] temperature = new float[cells.length], moisture = new float[cells.length];
      for (int i = 0; i < cells.length; i++) {
         Cell cell = cells[i];
         temperature[i] = cell.temperature;
         moisture[i] = cell.moisture;
         cell.temperature = 0.5F + 0.5F * cell.temperature;
         cell.moisture = 0.5F + 0.5F * cell.moisture;
      }
      long t2 = System.nanoTime();
      this.stack.apply(grid, this.land);
      look("stack", cells);
      long t3 = System.nanoTime();
      this.stack.gullies(grid, this.land);
      look("gullies", cells);
      long t4 = System.nanoTime();
      // the big pass lowered the land at large before the rivers by its curve: that much is taken back out of the stack's change, so
      // the land away from water is the type's whole filter stack on its land, and by the water the land the rivers were planned on
      if (this.big != null && DETAIL_ONLY) {
         this.lessSink(cells, x0, z0);
         // the user's rule, land is never raised: where a type's filters would lift the country at large (no river could be lifted
         // with it, it would lie in a trench), that lift is left out; their detail and their lowering stay whole
         noRaiseAtLarge(cells, was, TOTAL, Sink.SIGMA);
      }
      look("noRaise", cells);
      float[] water = this.waterOf(x0, z0);
      this.bySea(cells, was, water, x0, z0);
      look("bySea", cells);
      this.aboveSea(cells, was);
      for (LandAddon.World addon : this.stack.addons()) {
         addon.shape(grid);
      }
      look("addons", cells);
      this.keepHeadlands(cells, x0, z0, planned);
      look("headlands kept", cells);
      calm(cells, TOTAL, this.context.levels.unit, this.context.levels.water);
      look("calm", cells);
      long t5 = System.nanoTime();
      for (int i = 0; i < water.length; i++) {
         water[i] = fade(water[i]);
      }
      fadeToward(cells, water, was, ftfErosion, ftfSediment);
      look("fade", cells);
      long t6 = System.nanoTime();
      if (TIMES) {
         StringBuilder top = new StringBuilder();
         TerrainStack.PROFILE.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(12)
            .forEach(e -> top.append(String.format(" %s=%d", e.getKey(), e.getValue() / 1000000L)));
         AdditionalTerrain.LOG.info("Additional Terrain tile {} {} on {}: raw land {} ms, FTF filters {}, stack {}, gullies {}, detail+addons {}, fade {}, all {} ms; stack so far (ms):{}",
            tx, tz, Thread.currentThread().getName(), (t1 - t0) / 1000000L, (t2 - t1) / 1000000L, (t3 - t2) / 1000000L, (t4 - t3) / 1000000L,
            (t5 - t4) / 1000000L, (t6 - t5) / 1000000L, (t6 - t0) / 1000000L, top);
      }
      Data data = new Data();
      for (int z = 0; z < KEPT_SIDE; z++) {
         for (int x = 0; x < KEPT_SIDE; x++) {
            int o = (z + BORDER - MARGIN) * TOTAL + x + BORDER - MARGIN;
            Cell cell = cells[o];
            int i = z * KEPT_SIDE + x;
            data.height[i] = cell.height;
            data.heightErosion[i] = cell.heightErosion;
            data.sediment[i] = cell.sediment;
            data.weirdness[i] = cell.weirdness;
            data.addon[i] = grid.addon[o];
            data.addonWater[i] = grid.addonWater[o];
            cell.temperature = temperature[o];
            cell.moisture = moisture[o];
         }
      }
      BUILT.increment();
      tell(System.nanoTime() - t0);
      return data;
   }

   // ----------------------------------------------------------------------------------------------------------------- tiles

   private static long key(int tx, int tz) {
      return Keys.of(tx, tz);
   }

   /** Whether tiles were built before the climate was known: they go as soon as it is. */
   private volatile boolean early;

   /** The oldest kept tile goes (packed), unless it has been read since it last came up (then it goes to the back): twice round at most. */
   private void evict() {
      for (int looked = 0; this.tiles.size() > KEPT && looked < 2 * KEPT; looked++) {
         Long oldest = this.order.poll();
         if (oldest == null) {
            break;
         }
         if (this.used.remove(oldest) != null) {
            this.order.offer(oldest);
            continue;
         }
         this.keepPacked(oldest, this.tiles.remove(oldest));
      }
   }

   /** A tile's finished land, built (or unpacked) when first asked for. */
   public Data tile(int tx, int tz) {
      return this.tile(tx, tz, true);
   }

   private Data tile(int tx, int tz, boolean asked) {
      if (this.early && !this.climateUnknown()) {
         this.early = false;
         this.forget();
      }
      long key = key(tx, tz);
      CompletableFuture<Data> made = this.tiles.get(key);
      if (made != null) {
         this.used.put(key, Boolean.TRUE);
         return await(made);
      }
      CompletableFuture<Data> mine = new CompletableFuture<>();
      made = this.tiles.putIfAbsent(key, mine);
      if (made != null) {
         return await(made);
      }
      Data data;
      try {
         boolean unknown = this.climateUnknown();
         Packed packed = unknown ? null : this.cold.remove(key);
         data = null;
         if (packed != null) {
            this.coldBytes.addAndGet(-packed.bytes);
            data = unpack(packed);
         }
         if (data == null) {
            data = this.build(tx, tz);
            if (unknown && !this.climateUnknown()) {
               // it became known meanwhile
               data = this.build(tx, tz);
            } else if (unknown) {
               this.early = true;
            }
         }
         mine.complete(data);
      } catch (Throwable t) {
         this.tiles.remove(key);
         mine.completeExceptionally(t);
         throw t;
      }
      this.order.offer(key);
      this.evict();
      if (asked) {
         this.ahead(tx, tz);
      }
      return data;
   }

   /** How many times tiles were dropped because FreeTerraForged laid something new over them (forgetArea). */
   private final java.util.concurrent.atomic.AtomicLong forgets = new java.util.concurrent.atomic.AtomicLong();

   public long forgets() {
      return this.forgets.get();
   }

   /**
    * FreeTerraForged has finished planning glaciers over an area (blocks, inclusive): the tiles over it built before, without their lakes
    * and meltwater rivers, are dropped (kept and packed ones alike) and built again when asked for.
    */
   public void forgetArea(int x0, int z0, int x1, int z1) {
      int tx0 = (x0 - MARGIN) >> 8, tz0 = (z0 - MARGIN) >> 8, tx1 = (x1 + MARGIN) >> 8, tz1 = (z1 + MARGIN) >> 8;
      java.util.function.LongPredicate inside = key -> {
         int tx = Keys.x(key), tz = Keys.z(key);
         return tx >= tx0 && tx <= tx1 && tz >= tz0 && tz <= tz1;
      };
      int dropped = 0;
      for (Long key : this.tiles.keySet()) {
         if (inside.test(key) && this.tiles.remove(key) != null) {
            dropped++;
         }
      }
      for (Long key : this.cold.keySet()) {
         if (inside.test(key)) {
            Packed gone = this.cold.remove(key);
            if (gone != null) {
               this.coldBytes.addAndGet(-gone.bytes);
               dropped++;
            }
         }
      }
      this.forgets.incrementAndGet();
      if (dropped > 0) {
         AdditionalTerrain.LOG.info("Additional Terrain: {} terrain tiles built again round glaciers FreeTerraForged has planned ({} {} to {} {})", dropped, x0, z0, x1, z1);
      }
   }

   /** A built tile, or null where it is not built (never builds one). */
   private Data built(int tx, int tz) {
      CompletableFuture<Data> made = this.tiles.get(key(tx, tz));
      return made != null && made.isDone() && !made.isCompletedExceptionally() ? made.join() : null;
   }

   private static void copy(Data data, Cell cell, int i) {
      cell.preErosionHeight = cell.height;
      cell.height = data.height[i];
      cell.heightErosion = data.heightErosion[i];
      cell.sediment = data.sediment[i];
      cell.weirdness = data.weirdness[i];
   }

   /**
    * Gives every cell of a grid of single blocks the land of the tile it lies in. All tiles are fetched before any cell is
    * changed: where one cannot be built, the grid is left as it was given.
    */
   public void apply(FilterGrid grid) {
      Cell[] cells = grid.getBacking();
      int n = grid.getTotalSize();
      int x0 = grid.getBlockX();
      int z0 = grid.getBlockZ();
      int b = Math.max(0, Math.min(grid.getBorder(), (n - 1) / 2));
      // the tiles the grid's own region (inside its border) lies in; a border cell outside them is read from the nearest one's margin
      int ix0 = (x0 + b) >> 8, iz0 = (z0 + b) >> 8, ix1 = (x0 + n - 1 - b) >> 8, iz1 = (z0 + n - 1 - b) >> 8;
      int tx0 = x0 >> 8, tz0 = z0 >> 8, tw = ((x0 + n - 1) >> 8) - tx0 + 1, th = ((z0 + n - 1) >> 8) - tz0 + 1;
      Data[] near = new Data[tw * th];
      int[] from = new int[n * n];
      for (int z = 0; z < n; z++) {
         int wz = z0 + z, tz = wz >> 8, cz = Math.max(iz0, Math.min(iz1, tz));
         for (int x = 0; x < n; x++) {
            int wx = x0 + x, tx = wx >> 8, cx = Math.max(ix0, Math.min(ix1, tx));
            // nearest inner tile, if its margin reaches the cell; else the cell's own
            if (Math.abs(wx - Math.max(cx * SIZE, Math.min(cx * SIZE + SIZE - 1, wx))) > MARGIN
               || Math.abs(wz - Math.max(cz * SIZE, Math.min(cz * SIZE + SIZE - 1, wz))) > MARGIN) {
               cx = tx;
               cz = tz;
            }
            from[z * n + x] = (cz - tz0) * tw + cx - tx0;
         }
      }
      for (int k : from) {
         if (near[k] == null) {
            near[k] = this.tile(tx0 + k % tw, tz0 + k / tw);
         }
      }
      for (int z = 0; z < n; z++) {
         for (int x = 0; x < n; x++) {
            int k = from[z * n + x];
            copy(near[k], cells[z * n + x], index(x0 + x - (tx0 + k % tw) * SIZE, z0 + z - (tz0 + k / tw) * SIZE));
         }
      }
   }

   /** Whether every tile a grid would read (its own region's, as apply picks them) is built already. */
   public boolean builtFor(FilterGrid grid) {
      int n = grid.getTotalSize(), x0 = grid.getBlockX(), z0 = grid.getBlockZ();
      int b = Math.max(0, Math.min(grid.getBorder(), (n - 1) / 2));
      for (int tz = (z0 + b) >> 8; tz <= (z0 + n - 1 - b) >> 8; tz++) {
         for (int tx = (x0 + b) >> 8; tx <= (x0 + n - 1 - b) >> 8; tx++) {
            if (this.built(tx, tz) == null) {
               return false;
            }
         }
      }
      return true;
   }

   /** Where a block (x, z from the tile's corner, -MARGIN to SIZE + MARGIN - 1) lies in what a tile keeps. */
   private static int index(int x, int z) {
      return (z + MARGIN) * KEPT_SIDE + x + MARGIN;
   }

   /** The built tile that holds a block (its own, else a neighbour whose margin reaches it) and where; null where none is built. */
   private Data builtAt(int x, int z, int[] at) {
      int tx = x >> 8, tz = z >> 8;
      Data own = this.built(tx, tz);
      if (own != null) {
         at[0] = index(x & 255, z & 255);
         return own;
      }
      int lx = x & 255, lz = z & 255;
      int dx = lx < MARGIN ? -1 : lx >= SIZE - MARGIN ? 1 : 0, dz = lz < MARGIN ? -1 : lz >= SIZE - MARGIN ? 1 : 0;
      for (int k = 1; k < 4; k++) {
         int ox = (k & 1) != 0 ? dx : 0, oz = (k & 2) != 0 ? dz : 0;
         if ((ox == 0 && oz == 0) || (k & 1) != 0 && dx == 0 || (k & 2) != 0 && dz == 0) {
            continue;
         }
         Data d = this.built(tx + ox, tz + oz);
         if (d != null) {
            at[0] = index(x - (tx + ox) * SIZE, z - (tz + oz) * SIZE);
            return d;
         }
      }
      return null;
   }

   /** Over a cell holding the raw land: the finished land there, where its tile is built already (never builds one). */
   public void finish(Cell cell, int x, int z) {
      int[] at = new int[1];
      Data data = this.builtAt(x, z, at);
      if (data != null) {
         copy(data, cell, at[0]);
      }
   }

   /**
    * Builds the tiles a chunk's biomes read, the chunk and `margin` blocks round it, before they are chosen. Up to MARGIN blocks round
    * are in the chunk's own tile's margin.
    */
   public void prepare(int blockX, int blockZ, int margin) {
      int past = Math.max(0, margin - MARGIN);
      for (int tz = (blockZ - past) >> 8; tz <= (blockZ + 15 + past) >> 8; tz++) {
         for (int tx = (blockX - past) >> 8; tx <= (blockX + 15 + past) >> 8; tx++) {
            this.tile(tx, tz);
         }
      }
   }

   /** The land add-ons of this world. */
   public List<LandAddon.World> addons() {
      return this.stack.addons();
   }

   /** The finished add-on mark (Filterable.addon) at a block where its tile is built, NaN where it is not. */
   public float addonAt(int x, int z) {
      int[] at = new int[1];
      Data data = this.builtAt(x, z, at);
      return data == null ? Float.NaN : data.addon[at[0]];
   }

   /** The finished add-on water (Filterable.addonWater) at a block where its tile is built, NaN where it is not. */
   public float addonWaterAt(int x, int z) {
      int[] at = new int[1];
      Data data = this.builtAt(x, z, at);
      return data == null ? Float.NaN : data.addonWater[at[0]];
   }

   /**
    * The heights a structure is laid out on: the finished land, where its tile is built (else the general lookup's). For one chunk's
    * structures, on one thread (CellSampler.pushLookupOverride).
    */
   public CellSampler.LookupOverride forStructures(WorldLookup lookup) {
      Map<Long, Cell> kept = new HashMap<>();
      return (x, z, climate) -> {
         if (climate) {
            return null;
         }
         long key = key(x, z);
         Cell cell = kept.get(key);
         if (cell == null) {
            int[] at = new int[1];
            Data data = this.builtAt(x, z, at);
            if (data == null) {
               return null;
            }
            cell = new Cell();
            lookup.applyCell(cell, x, z, false, false);
            copy(data, cell, at[0]);
            kept.put(key, cell);
         }
         return cell;
      };
   }

   /** Drops all land worked out so far; it is made again when it is asked for. */
   public void forget() {
      this.tiles.clear();
      this.used.clear();
      this.cold.clear();
      this.coldOrder.clear();
      this.coldBytes.set(0L);
      this.order.clear();
      this.climates.clear();
      this.ranges.clear();
   }

   /** The world is closed. */
   public void clear() {
      this.closed = true;
      TerrainStack.forgetLand();
      this.forget();
      this.wetChunks.clear();
   }

   /** One tile, as both FreeTerraForged's filters and the stack see it. */
   static final class Grid implements FilterGrid, Filterable {
      private static final Size BLOCKS = Size.of(SIZE, BORDER);
      private final int x0;
      private final int z0;
      private final Cell[] cells;
      final float[] addon;
      final float[] addonWater;

      Grid(int x0, int z0, Cell[] cells) {
         this.x0 = x0;
         this.z0 = z0;
         this.cells = cells;
         this.addon = new float[cells.length];
         this.addonWater = new float[cells.length];
      }

      @Override
      public int getBlockX() {
         return this.x0;
      }

      @Override
      public int getBlockZ() {
         return this.z0;
      }

      @Override
      public int getSize() {
         return BLOCKS.size();
      }

      @Override
      public int getBorder() {
         return BLOCKS.border();
      }

      @Override
      public int getTotalSize() {
         return BLOCKS.total();
      }

      @Override
      public Size getBlockSize() {
         return BLOCKS;
      }

      @Override
      public Cell[] getBacking() {
         return this.cells;
      }

      @Override
      public float[] addon() {
         return this.addon;
      }

      @Override
      public float[] addonWater() {
         return this.addonWater;
      }

      @Override
      public Cell getCellRaw(int x, int z) {
         int n = BLOCKS.total();
         return x < 0 || x >= n || z < 0 || z >= n ? Cell.empty() : this.cells[z * n + x];
      }
   }
}
