package addterrain.glaciers;

/**
 * The land the chunks get (FreeTerraForged's filtered cells, with our terrain stack where it runs), only ever read: the glaciers,
 * their lakes and rivers and the waterfalls are laid on it, never the other way round.
 */
public interface Finished {
   int NONE = Integer.MIN_VALUE;

   /** The y of the top solid block at a column. */
   int ground(int x, int z);

   /** The y of the top block of FreeTerraForged's own water (his rivers, lakes and wetlands) at a column, or NONE where he has none. */
   int hisWater(int x, int z);

   /** The y of the sea's top water block. */
   int seaTop();
}
