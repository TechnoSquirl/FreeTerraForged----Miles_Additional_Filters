package addterrain.glaciers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.feature.ServerExtras;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;

/**
 * The glaciers of one world (one dimension's GeneratorContext): its squares, each worked out once, on whatever thread first needs
 * it, and kept. Nothing is decided while the world's climate is not known yet.
 */
public final class Glaciers {
   private static final Map<GeneratorContext, Glaciers> WORLDS = Collections.synchronizedMap(new WeakHashMap<>());

   final GlacierPlanner planner;
   final Finished land;
   private final ConcurrentHashMap<Long, CompletableFuture<List<Glacier>>> squares = new ConcurrentHashMap<>();

   public Glaciers(PlanLand plan, Finished land, long seed) {
      this.planner = new GlacierPlanner(plan, seed);
      this.land = land;
   }

   /** Whether a world has glaciers: its settings have them on (and they were not switched off for the session). */
   public static boolean on(GeneratorContext context) {
      return context != null && context.preset != null && context.levels != null && context.heightmap != null && ServerExtras.on(Feature.GLACIERS);
   }

   public static Glaciers of(GeneratorContext context) {
      if (!on(context)) {
         return null;
      }
      return WORLDS.computeIfAbsent(context, Glaciers::make);
   }

   private static Glaciers make(GeneratorContext context) {
      int sea = context.preset.world().properties.seaLevel - 1;
      ThreadLocal<Cell> scratch = ThreadLocal.withInitial(Cell::new);
      boolean bridged = GlacierClimate.bridged();
      PlanLand plan = new PlanLand() {
         @Override
         public float coarse(int x, int z) {
            Cell c = scratch.get().reset();
            context.heightmap.applyTerrain(c, x, z);
            return context.levels.scale(c.height);
         }

         @Override
         public void fine(int x, int z, float[] out) {
            Cell c = scratch.get().reset();
            context.heightmap.apply(c, x, z, false);
            out[0] = context.levels.scale(c.height);
            out[1] = GlacierHooks.his(c) ? context.levels.scale(c.riverWaterLevel) : Float.NaN;
         }

         @Override
         public List<float[]> rivers(int x0, int z0, int x1, int z1) {
            java.util.Set<HydrologyGraph> graphs = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (int k = 0; k < 9; k++) {
               Cell c = scratch.get().reset();
               context.heightmap.applyTerrain(c, x0 + (x1 - x0) * (k % 3) / 2.0F, z0 + (z1 - z0) * (k / 3) / 2.0F);
               HydrologyGraph g = context.heightmap.continent().getRivermap(c).getHydrologyGraph();
               if (g != null) {
                  graphs.add(g);
               }
            }
            float scale = context.levels.terrainScaleFactor;
            List<float[]> out = new ArrayList<>();
            for (HydrologyGraph g : graphs) {
               for (HydrologyGraph.RiverReach r : g.reaches) {
                  if (r.maxX < x0 || r.minX > x1 || r.maxZ < z0 || r.minZ > z1) {
                     continue;
                  }
                  float[] line = new float[3 * r.xs.length];
                  for (int i = 0; i < r.xs.length; i++) {
                     line[3 * i] = r.xs[i];
                     line[3 * i + 1] = r.zs[i];
                     line[3 * i + 2] = r.waterY[i] * scale;
                  }
                  out.add(line);
               }
            }
            return out;
         }

         private float temperature(int x, int z) {
            if (bridged) {
               return GlacierClimate.bridgeTemperature(context, x, z);
            }
            Cell c = scratch.get().reset();
            context.heightmap.apply(c, x, z, true);
            return c.temperature;
         }

         @Override
         public float snowLine(int x, int z) {
            float t = this.temperature(x, z);
            return Float.isNaN(t) ? Float.NaN : GlacierClimate.line(t, sea, GlacierClimate.tall(context));
         }

         @Override
         public float arctic(int x, int z) {
            float t = this.temperature(x, z);
            return Float.isNaN(t) ? 0.0F : GlacierClimate.arctic(t);
         }

         @Override
         public int seaTop() {
            return sea;
         }
      };
      return new Glaciers(plan, GlacierHooks.finished(context, sea), context.seed.root());
   }

   static long key(int x, int z) {
      return (long) x << 32 ^ (z & 0xFFFFFFFFL);
   }

   /** The glaciers of a square; none while its climate is not known (nothing is kept then). */
   public List<Glacier> square(int sx, int sz) {
      long key = key(sx, sz);
      CompletableFuture<List<Glacier>> made = this.squares.get(key);
      if (made == null) {
         if (!this.planner.known(sx, sz)) {
            return List.of();
         }
         CompletableFuture<List<Glacier>> mine = new CompletableFuture<>();
         made = this.squares.putIfAbsent(key, mine);
         if (made == null) {
            long t0 = System.nanoTime();
            try {
               List<Glacier> found = this.planner.square(sx, sz);
               mine.complete(found);
               for (Glacier g : found) {
                  AdditionalTerrain.LOG.info("Additional Terrain: glacier in square {} {} ({} ms): {}", sx, sz, (System.nanoTime() - t0) / 1000000L, g);
               }
            } catch (Throwable t) {
               this.squares.remove(key);
               mine.completeExceptionally(t);
               throw t;
            }
            return mine.join();
         }
      }
      return made.join();
   }

   /** The glaciers of a square that are made (laid on the finished land: their river reaches water). Reads the finished land: never on the server's thread. */
   public List<Glacier> squareLaid(int sx, int sz) {
      if (!this.planner.known(sx, sz)) {
         throw new NotKnownYet();
      }
      List<Glacier> out = new ArrayList<>(1);
      for (Glacier g : this.square(sx, sz)) {
         if (!g.laid(this.land).dead) {
            out.add(g);
         }
      }
      return out;
   }

   /** Asked before the world's climate is known (its first moments): nothing can be said yet. */
   public static final class NotKnownYet extends RuntimeException {
      NotKnownYet() {
         super("the climate is not known yet", null, false, false);
      }
   }

   /** The glaciers whose ice, lake or river may reach into an area. */
   public List<Glacier> near(int x0, int z0, int x1, int z1) {
      return this.near(x0, z0, x1, z1, true);
   }

   /** As near; with plan false only squares already planned are read (height queries from the server thread must never plan). */
   public List<Glacier> near(int x0, int z0, int x1, int z1, boolean plan) {
      List<Glacier> found = null;
      int m = GlacierPlanner.WINDOW + GlacierPlanner.ROUTE_REACH + 1500;
      int c = GlacierPlanner.CORE;
      for (int sz = Math.floorDiv(z0 - m, c); sz <= Math.floorDiv(z1 + m, c); sz++) {
         for (int sx = Math.floorDiv(x0 - m, c); sx <= Math.floorDiv(x1 + m, c); sx++) {
            List<Glacier> square;
            if (plan) {
               square = this.square(sx, sz);
            } else {
               CompletableFuture<List<Glacier>> made = this.squares.get(key(sx, sz));
               square = made != null && made.isDone() && !made.isCompletedExceptionally() ? made.getNow(List.of()) : List.of();
            }
            for (Glacier g : square) {
               if (g.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(g);
               }
            }
         }
      }
      return found == null ? List.of() : found;
   }
}
