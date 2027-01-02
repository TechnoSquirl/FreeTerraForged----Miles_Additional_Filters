package addterrain.biomes.karst;

import addterrain.AdditionalTerrain;
import addterrain.biomes.KarstHook;
import addterrain.biomes.KarstLand;
import addterrain.biomes.OurBiomes;
import addterrain.stack.FineTiles;
import addterrain.stack.Terrain;
import addterrain.stack.addon.LandAddon;
import addterrain.stack.addon.LandAddons;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Tower karst for worlds with our biomes: its towers a land add-on of the terrain stack, its two biomes placed by them. */
public final class KarstAddon implements LandAddon, KarstLand {
   private static final KarstAddon IT = new KarstAddon();
   /** Whether the world being made has karst: where our biomes are placed. */
   private static volatile BooleanSupplier on = OurBiomes::worldOn;

   private KarstAddon() {
   }

   public static void register() {
      LandAddons.register(IT);
      KarstHook.install(IT);
      AdditionalTerrain.LOG.info("Additional Terrain (our biomes): tower karst stands in hot, wet lowlands");
   }

   static boolean on() {
      return on.getAsBoolean();
   }

   /** Tests and tools only: null gives back the game's own answer. */
   public static void forTests(@Nullable BooleanSupplier answer) {
      on = answer == null ? OurBiomes::worldOn : answer;
   }

   @Override
   public World open(Land land) {
      return new Karst(land);
   }

   @Override
   public List<String> biomes() {
      return List.of(KarstBiome.ID, KarstBiome.VALLEY_ID);
   }

   /** The karst of a world, or null where it has none. */
   @Nullable
   public static Karst of(@Nullable GeneratorContext context) {
      FineTiles tiles = on() ? Terrain.tiles(context) : null;
      if (tiles != null) {
         for (World w : tiles.addons()) {
            if (w instanceof Karst k) {
               return k;
            }
         }
      }
      return null;
   }

   @Override
   public Holder<Biome> biome(GeneratorContext context, Holder<Biome>[] mine, int quartX, int quartZ, Holder<Biome> biome) {
      Karst karst = of(context);
      return karst == null ? biome : KarstBiome.limit(context, karst, mine[0], mine[1], quartX, quartZ, biome);
   }

   /**
    * Limestone, as karst towers show it: beds of grey stone with pale beds of calcite and diorite between, and the
    * faces streaked down from top to foot where water runs, dark grey and here and there near black. The streaks are
    * narrow and follow the wall straight down (they depend on where they are on the ground, not on height).
    */
   public static BlockState limestone(int x, int z, int bed, long stackSeed) {
      float streak = streak(x / 2.2F, z / 2.2F, (int)stackSeed + 7);
      if (streak > 0.86F) {
         return (streak > 0.95F ? Blocks.DEEPSLATE : Blocks.ANDESITE).defaultBlockState();
      }
      float r = hash01(stackSeed * 0x9E3779B97F4A7C15L + (long)bed * 7919L);
      return (r < 0.62F ? Blocks.STONE : (r < 0.84F ? Blocks.CALCITE : Blocks.DIORITE)).defaultBlockState();
   }

   private static float streak(float x, float z, int seed) {
      int ix = (int)Math.floor(x), iz = (int)Math.floor(z);
      float fx = x - ix, fz = z - iz;
      fx = fx * fx * (3.0F - 2.0F * fx);
      fz = fz * fz * (3.0F - 2.0F * fz);
      float a = cell(ix, iz, seed), b = cell(ix + 1, iz, seed), c = cell(ix, iz + 1, seed), d = cell(ix + 1, iz + 1, seed);
      return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
   }

   private static float cell(int x, int z, int seed) {
      int h = x * 374761393 + z * 668265263 + seed * 1274126177;
      h = (h ^ (h >>> 13)) * 1274126177;
      h ^= h >>> 16;
      return (h & 0xFFFFFF) / (float)0x1000000;
   }

   private static float hash01(long v) {
      v = (v ^ (v >>> 33)) * -49064778989728563L;
      v = (v ^ (v >>> 33)) * -4265267296055464877L;
      v ^= v >>> 33;
      return (float)(v >>> 40) / (float)(1L << 24);
   }
}
