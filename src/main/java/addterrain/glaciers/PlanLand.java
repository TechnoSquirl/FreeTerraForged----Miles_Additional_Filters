package addterrain.glaciers;

/** What glaciers are planned on: the land before the filters (heights in block y), with FreeTerraForged's rivers, and the snow line. */
public interface PlanLand {
   /** The ground's height without rivers (cheap: for the first glance at a square). */
   float coarse(int x, int z);

   /** The ground's height with his rivers carved, into out[0]; out[1] his water's top there (NaN where he has none). */
   void fine(int x, int z, float[] out);

   /**
    * His rivers that come into an area: each a line of points x, z, water's top (block y), three floats a point. (Narrow rivers
    * slip between the samples of a grid; their lines don't.)
    */
   java.util.List<float[]> rivers(int x0, int z0, int x1, int z1);

   /** The height snow lies all year from at a place (block y); NaN while the world's climate is not known yet. */
   float snowLine(int x, int z);

   /** How arctic a place's cold is, 0 (not) to 1 (deep arctic cold, where the snow line comes down near the sea). */
   default float arctic(int x, int z) {
      return 0.0F;
   }

   /** The y of the sea's top water block. */
   int seaTop();
}
