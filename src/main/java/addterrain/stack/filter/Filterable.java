package addterrain.stack.filter;

import etcodehome.freeterraforged.world.worldgen.cell.Cell;

/** A square of cells with a border, as the filter stack works on it. */
public interface Filterable {
   /** The block x of the first cell, the border included (as FreeTerraForged's grids count). */
   int getBlockX();

   int getBlockZ();

   Size getBlockSize();

   Cell[] getBacking();

   /**
    * What land add-ons mark as theirs, one value a cell (indexed as getBacking): 0 none of it, from LandAddons.MARK on an add-on's,
    * 1 and over wholly its own. Null where the square has no room for it (sample land in the editor).
    */
   default float[] addon() {
      return null;
   }

   /** Where an add-on's own water stands (its height, as Cell.height counts; 0 none), indexed as getBacking; null as addon(). */
   default float[] addonWater() {
      return null;
   }
}
