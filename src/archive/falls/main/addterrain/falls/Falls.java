package addterrain.falls;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.feature.ServerExtras;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;

/** The waterfalls of one world (one dimension's GeneratorContext), a square of FallPlanner.GRID blocks at a time, each worked out once from his river lines. */
public final class Falls {
   private static final Map<GeneratorContext, Falls> WORLDS = Collections.synchronizedMap(new WeakHashMap<>());
   private final FallPlanner planner;
   private final ConcurrentHashMap<Long, CompletableFuture<List<Fall>>> squares = new ConcurrentHashMap<>();
   private static final java.util.concurrent.atomic.AtomicInteger TOLD = new java.util.concurrent.atomic.AtomicInteger();

   public Falls(FallPlanner.Rivers rivers, long seed) {
      this.planner = new FallPlanner(rivers, seed);
   }

   public static boolean on(GeneratorContext context) {
      return context != null && context.preset != null && context.levels != null && context.heightmap != null && ServerExtras.on(Feature.WATERFALLS);
   }

   public static Falls of(GeneratorContext context) {
      if (!on(context)) {
         return null;
      }
      return WORLDS.computeIfAbsent(context, Falls::make);
   }

   private static Falls make(GeneratorContext context) {
      ThreadLocal<Cell> scratch = ThreadLocal.withInitial(Cell::new);
      float scale = context.levels.terrainScaleFactor;
      FallPlanner.Rivers rivers = (x0, z0, x1, z1) -> {
         Set<HydrologyGraph> graphs = Collections.newSetFromMap(new IdentityHashMap<>());
         for (int k = 0; k < 9; k++) {
            Cell c = scratch.get().reset();
            context.heightmap.applyTerrain(c, x0 + (x1 - x0) * (k % 3) / 2.0F, z0 + (z1 - z0) * (k / 3) / 2.0F);
            HydrologyGraph g = context.heightmap.continent().getRivermap(c).getHydrologyGraph();
            if (g != null) {
               graphs.add(g);
            }
         }
         List<float[]> out = new ArrayList<>();
         for (HydrologyGraph g : graphs) {
            for (HydrologyGraph.RiverReach r : g.reaches) {
               if (r.maxX < x0 || r.minX > x1 || r.maxZ < z0 || r.minZ > z1) {
                  continue;
               }
               float[] line = new float[4 * r.xs.length];
               for (int i = 0; i < r.xs.length; i++) {
                  line[4 * i] = r.xs[i];
                  line[4 * i + 1] = r.zs[i];
                  line[4 * i + 2] = r.waterY[i] * scale;
                  line[4 * i + 3] = r.bedRadius[i] + r.warpSpan;
               }
               out.add(line);
            }
         }
         return out;
      };
      return new Falls(rivers, context.seed.root());
   }

   public List<Fall> square(int gx, int gz) {
      long key = (long) gx << 32 ^ (gz & 0xFFFFFFFFL);
      CompletableFuture<List<Fall>> made = this.squares.get(key);
      if (made == null) {
         CompletableFuture<List<Fall>> mine = new CompletableFuture<>();
         made = this.squares.putIfAbsent(key, mine);
         if (made == null) {
            try {
               List<Fall> found = this.planner.square(gx, gz);
               mine.complete(found);
               for (Fall f : found) {
                  if (TOLD.getAndIncrement() < 40) {
                     AdditionalTerrain.LOG.info("Additional Terrain: waterfalls: {}", f);
                  }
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

   /** The falls whose water or gorge may reach into an area. */
   public List<Fall> near(int x0, int z0, int x1, int z1) {
      List<Fall> found = null;
      int m = 300, g = FallPlanner.GRID;
      for (int gz = Math.floorDiv(z0 - m, g); gz <= Math.floorDiv(z1 + m, g); gz++) {
         for (int gx = Math.floorDiv(x0 - m, g); gx <= Math.floorDiv(x1 + m, g); gx++) {
            for (Fall f : this.square(gx, gz)) {
               if (f.touches(x0, z0, x1, z1)) {
                  if (found == null) {
                     found = new ArrayList<>(2);
                  }
                  found.add(f);
               }
            }
         }
      }
      return found == null ? List.of() : found;
   }
}
