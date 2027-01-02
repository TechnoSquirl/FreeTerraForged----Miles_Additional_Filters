package addterrain.falls;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import addterrain.AdditionalTerrain;
import addterrain.glaciers.GlacierHooks;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.filter.FilterGrid;

/**
 * The waterfalls laid into FreeTerraForged's filtered cells, a region at a time, right after its filters (from
 * Waterfalls_FilteredChunkCacheMixin, through Guard): where his rivers run down steep land, his water's level and bed and the land
 * beside them are lowered in the cells. His code then makes the blocks from them as for any river of his: the water, its falls
 * where levels drop, the gasket, the surface. His river code itself is never touched.
 */
public final class FallCells {
   private static final AtomicInteger TOLD = new AtomicInteger();
   private static final String FIND = System.getProperty("additional_terrain.fallFind");
   private static final AtomicInteger GRIDS = new AtomicInteger();

   private FallCells() {
   }

   public static void apply(GeneratorContext context, FilterGrid grid) {
      Falls falls = Falls.of(context);
      if (falls == null || grid.getCellSpacing() != 1.0F) {
         return;
      }
      if (FIND != null && GRIDS.incrementAndGet() == 32) {
         find(falls);
      }
      int bx = grid.getBlockX(), bz = grid.getBlockZ(), n = grid.getTotalSize();
      List<Fall> near = falls.near(bx, bz, bx + n - 1, bz + n - 1);
      if (near.isEmpty()) {
         return;
      }
      float factor = context.levels.terrainScaleFactor;
      int sea = context.preset.world().properties.seaLevel - 1;
      float[] scratch = new float[4];
      int changed = 0;
      for (int j = 0; j < n; j++) {
         for (int i = 0; i < n; i++) {
            Cell c = grid.getCellRaw(i, j);
            int h = context.levels.scale(c.height);
            int w = GlacierHooks.his(c) ? Math.max(sea, context.levels.scale(c.riverWaterLevel)) : FallCarve.NONE;
            if (w != FallCarve.NONE && (w <= h || c.terrain.isWetland())) {
               w = FallCarve.NONE;
            }
            int[] r = FallCarve.column(near, bx + i, bz + j, h, w, scratch);
            if (r == null) {
               continue;
            }
            changed++;
            c.height = (r[0] + 0.5F) / factor;
            if (w != FallCarve.NONE) {
               // a lowered river keeps its water (its new level); a dividing rock has none
               c.riverWaterLevel = r[1] == FallCarve.NONE ? 0.0F : (r[1] + 0.5F) / factor;
            }
         }
      }
      if (changed > 0 && TOLD.getAndIncrement() < 12) {
         AdditionalTerrain.LOG.info("Additional Terrain: waterfalls laid into the cells of the region at {} {}: {} columns", bx, bz, changed);
      }
   }

   /** Test servers only: -Dadditional_terrain.fallFind=x:z:squares logs every fall round (x, z). */
   private static void find(Falls falls) {
      String[] p = FIND.split(":");
      int cx = Integer.parseInt(p[0]), cz = Integer.parseInt(p[1]), r = Integer.parseInt(p[2]);
      int g0x = Math.floorDiv(cx, FallPlanner.GRID), g0z = Math.floorDiv(cz, FallPlanner.GRID), n = 0;
      for (int gz = g0z - r; gz <= g0z + r; gz++) {
         for (int gx = g0x - r; gx <= g0x + r; gx++) {
            for (Fall f : falls.square(gx, gz)) {
               n++;
               AdditionalTerrain.LOG.info("Additional Terrain: waterfalls found: {} ({} from {} {})", f, Math.round(Math.hypot(f.lipX - cx, f.lipZ - cz)), cx, cz);
            }
         }
      }
      AdditionalTerrain.LOG.info("Additional Terrain: waterfalls found {} in {} squares round {} {}", n, (2 * r + 1) * (2 * r + 1), cx, cz);
   }
}
