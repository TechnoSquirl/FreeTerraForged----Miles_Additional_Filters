package addterrain.stack.addon;

import addterrain.stack.filter.Filterable;
import addterrain.stack.filter.TerrainStack;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import org.jetbrains.annotations.Nullable;

/**
 * Land another part of the mod (our biomes' karst) or another mod adds to every world that has the terrain stack on: its own shapes
 * on the finished land, run on each tile after the stack. Registered once, while the game starts (LandAddons.register). Where none is
 * registered nothing of this runs.
 *
 * What an add-on's land covers it says in the tile's addon() marks (0: none of it, 1 and over: wholly its own; from LandAddons.MARK on
 * the generator's own ground cover keeps off), and where its own water stands in addonWater(). Once a tile is built, the marks are read
 * back with FineTiles.addonAt / addonWaterAt.
 */
public interface LandAddon {
   /** Reads the land before any filter, its rivers in it, at any spot. */
   interface Ground {
      void sample(Cell cell, float x, float z);
   }

   /**
    * What one world (or one picture in the editor) is made of. seed: the filters' own; climate and ground: null where there
    * is only a piece of sample land; unit: the height of a block; sea: the sea's level in blocks.
    */
   record Land(int seed, @Nullable TerrainStack.ClimateSource climate, @Nullable Ground ground, float unit, float sea) {
   }

   /** The add-on's land in one world; asked by many threads at once. */
   interface World {
      /** Shapes a tile of finished land, after all filters. Neighbouring tiles must agree. */
      void shape(Filterable tile);
   }

   World open(Land land);
}
