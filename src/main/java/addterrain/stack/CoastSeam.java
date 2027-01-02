package addterrain.stack;

import addterrain.arches.ArchNoise;

/**
 * Where its shallows begin, FreeTerraForged's coast measure makes a step: under that point it is as it comes, a little over it bays are
 * cut out of it to a fixed share of the point. Along that line the sea floor stood as a wall, up to ten blocks high (world 65, 100950
 * 1674). Here the bays begin at nothing and deepen over a stretch.
 */
public final class CoastSeam {
   /** Over how much of the measure a bay deepens, for the point the shallows begin at; no more than this of the way on to the inland. */
   private static final double WIDE = 0.18, MOST = 0.3;

   private CoastSeam() {
   }

   /**
    * The measure for FreeTerraForged's v at a place, distance being what it was made of, shallow and inland the points, and cliff the share
    * its noise left of the distance there (1: nothing cut).
    */
   public static float at(float distance, float v, float shallow, float inland, float cliff) {
      if (!(distance > shallow && v < shallow)) {
         return v;
      }
      double wide = Math.min(WIDE * shallow, MOST * (inland - shallow)), cut = distance * (cliff + (1.0 - cliff) * distance / inland);
      double much = ArchNoise.smoothstep(0.0, wide, distance - shallow) * ArchNoise.smoothstep(0.0, wide, shallow - cut);
      return (float) (shallow - (shallow - v) * much);
   }
}
