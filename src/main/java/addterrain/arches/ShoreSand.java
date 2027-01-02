package addterrain.arches;

/** Where a land's red sand gives way to a beach's own colour. */
final class ShoreSand {
   private ShoreSand() {
   }

   /** What the sea lays down on a beach, by the land's temperature: never red, whatever land lies behind. */
   static net.minecraft.world.level.block.state.BlockState beach(float temperature) {
      return (temperature < 0.15F ? net.minecraft.world.level.block.Blocks.GRAVEL : net.minecraft.world.level.block.Blocks.SAND).defaultBlockState();
   }

   /** Whether red sand in a column so far in from the shore (blocks, below 0 off it) and so high over the sea lies there as plain sand. */
   static boolean plain(long seed, int x, int z, double inland, int height) {
      // (plain as far in as a broad beach runs, then fewer and fewer grains of it; high land keeps its own)
      double much = ArchNoise.smoothstep(100.0, 60.0, inland) * ArchNoise.smoothstep(18.0, 9.0, height);
      return much >= 1.0 || much > 0.0 && ArchNoise.unit(seed ^ 0x5A4DL, x, z) < much;
   }
}
