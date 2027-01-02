package addterrain.biomes;

import etcodehome.freeterraforged.data.worldgen.preset.settings.WorldSettings;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.WorldLookup;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.TerrainType;

/**
 * Islands as land for the Still Life bridge. FreeTerraForged's inland value on an island runs from its island coast value at the shore down
 * to its island inland value in the middle (0.11 to 0.04 in the presets), below anything a continent has. The bridge reads it on the
 * continent's scale, so a whole island looked like the water's edge: beach biomes and their sand in the middle, the land's trees only along
 * the rim. For the bridge's biome choice only (mixin.biomes.Bridge_IslandMixin), island land gets the continent's scale instead: the beach value
 * at the shore, rising to halfway between coast and inland in the middle. FreeTerraForged's own cell is not changed: the bridge is given a
 * copy.
 */
public final class IslandLand {
   private static final ThreadLocal<Cell> COPY = ThreadLocal.withInitial(Cell::new);
   private static final ThreadLocal<Cell> RAW = ThreadLocal.withInitial(Cell::new);

   private IslandLand() {
   }

   /**
    * The cell the bridge picks a biome by, the same whatever was built first. FreeTerraForged's shared cell cache answers with a chunk's finished
    * cell when that chunk's cells happen to exist and with a raw one otherwise; the bridge's biomes followed which, and lay in lines along the
    * edges of every 64 blocks (monsoon forest in stripes through humid savanna). The finished chunk's cell instead, as the bridge itself reads
    * heights (StillLifeClimateBridge.terrainCell).
    */
   public static Cell finished(WorldLookup lookup, int x, int z, Cell otherwise) {
      var context = lookup.getContext();
      if (context == null || context.filteredChunkCache == null) {
         return otherwise;
      }
      if (addterrain.stack.Terrain.tiles(context) != null) {
         // a world with our terrain stack: a finished chunk would cost a tile of the fine pass for every place the bridge asks about
         // (structures and the strongholds ask far and wide), seconds each. The land before the fine pass instead (FreeTerraForged's
         // raw land, with our big pass in it), which is just as much the same whatever was built first
         Cell raw = RAW.get().reset();
         context.heightmap.apply(raw, x, z, true);
         return raw;
      }
      Cell[] cells = context.filteredChunkCache.getFilteredChunk(x >> 4, z >> 4);
      return cells == null ? otherwise : cells[((z & 15) << 4) | (x & 15)];
   }

   public static Cell forBiome(WorldLookup lookup, Cell cell) {
      if (cell == null || cell.terrain != TerrainType.ISLAND && cell.terrain != TerrainType.ISLAND_MOUNTAINS) {
         return cell;
      }
      WorldSettings.ControlPoints cp = lookup.getHeightmap().controlPoints();
      if (cp.islandCoast <= cp.islandInland) {
         return cell;
      }
      float t = Math.max(0.0F, Math.min(1.0F, (cp.islandCoast - cell.controlPoint) / (cp.islandCoast - cp.islandInland)));
      t = t * t * (3.0F - 2.0F * t);
      float middle = cp.coast + 0.5F * (cp.inland - cp.coast);
      Cell copy = COPY.get();
      copy.copyFrom(cell);
      copy.controlPoint = cp.beach + (middle - cp.beach) * t;
      return copy;
   }
}
