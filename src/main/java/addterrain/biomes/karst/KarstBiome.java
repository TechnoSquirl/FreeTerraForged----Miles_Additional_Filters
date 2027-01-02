package addterrain.biomes.karst;

import java.lang.ref.WeakReference;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import addterrain.stack.FineTiles;
import addterrain.stack.Terrain;
import net.minecraft.tags.BiomeTags;

/**
 * Biomes for tower karst, placed by the land itself: the towers (Karst.karst) take the tower karst biome, and
 * the valley floors between them (flat plain, paddy and meadow country, as round Yangshuo) take the karst valley
 * biome. Both are worked out from the climate and the towers' own placement (Karst.tower), which needs no
 * terrain built: biomes are asked for all over the world (structures look far and wide for theirs when a world is
 * made), and building the terrain for each of those froze the game. Rivers, lakes and the sea keep their own biomes,
 * except that a tower standing in the water takes the tower biome. Both biomes must be among the world's possible
 * biomes for their trees and plants to be placed: KarstLand.biomes sees to that.
 */
public final class KarstBiome {
   public static final String ID = "still_life_wythers:tower_karst";
   public static final String VALLEY_ID = "still_life_wythers:karst_valley";
   /** The karst country from which the rock is limestone and ledges stay green: wherever a tower can rise. */
   public static final float ROCK = 0.05F;
   /** How far the towers raise the ground (blocks) before it counts as tower rather than valley floor. */
   private static final float TOWER = 10.0F;
   /** The karst valley biome only on land up to this far above the sea (blocks, the land before any filter). */
   private static final float VALLEY_MAX = 160.0F;
   private static final ThreadLocal<Cell> CELL = ThreadLocal.withInitial(Cell::new);
   private static final ThreadLocal<float[]> OUT = ThreadLocal.withInitial(() -> new float[21]);
   private static final ThreadLocal<float[]> P = ThreadLocal.withInitial(() -> new float[8]);

   /**
    * The columns last asked on this thread, and of which world. A chunk's biomes are asked x, then y, then z: the 16
    * columns of a chunk take turns, so one entry for each of them (a single last column missed almost every time).
    */
   private static final class Last {
      WeakReference<GeneratorContext> ctx = new WeakReference<>(null);
      long key = Long.MIN_VALUE;
      int kind;
   }

   private static final ThreadLocal<Last[]> LAST = ThreadLocal.withInitial(() -> {
      Last[] all = new Last[16];
      for (int i = 0; i < 16; i++) {
         all[i] = new Last();
      }
      return all;
   });

   private KarstBiome() {
   }

   /** 0: not karst, 1: valley floor (karst country, in the water), 2: tower, 3: valley floor on land. */
   private static int kind(GeneratorContext ctx, Karst stack, int x, int z) {
      long key = addterrain.stack.Keys.of(x, z);
      Last last = LAST.get()[((x >> 2) & 3) | (((z >> 2) & 3) << 2)];
      if (last.key == key && last.ctx.get() == ctx) {
         return last.kind;
      }
      int kind = 0;
      // the country round them is looked for a little to one side, here this way and there that: along one line it had an edge as if cut out
      boolean country = stack.karstCountryPoint(x + stack.patches.aside(x, z, 0), z + stack.patches.aside(x, z, 1), OUT.get()) >= ROCK;
      // the towers as built, where the chunk's finished land is ready (it is made before a chunk's biomes are chosen):
      // the biome follows what really stands there, after every limit the terrain puts on the towers
      FineTiles tiles = Terrain.tiles(ctx);
      float built = tiles == null ? Float.NaN : tiles.addonAt(x, z);
      if (built == built) {
         kind = built >= Karst.TOWER_MARK ? 2 : country ? 1 : 0;
      } else {
         kind = country ? 1 : 0;
         if (stack.karstRisePoint(x, z, OUT.get(), P.get()) >= TOWER) {
            kind = 2;
         }
      }
      if (kind == 1) {
         // the land as it is before any filter: the same whatever happens to be built already
         Cell cell = CELL.get().reset();
         ctx.heightmap.applyTerrain(cell, (float)x, (float)z);
         // the valley biome is the flat country between the towers: on high ground (where the towers have shrunk
         // away, Karst.tower) the land keeps its own biome
         float above = (cell.height - ctx.levels.water) / ctx.levels.unit;
         if (above > 0.0F && above < VALLEY_MAX) {
            kind = 3;
         }
      }
      if (last.ctx.get() != ctx) {
         last.ctx = new WeakReference<>(ctx);
      }
      last.key = key;
      last.kind = kind;
      return kind;
   }

   public static Holder<Biome> limit(GeneratorContext ctx, Karst stack, Holder<Biome> tower, Holder<Biome> valley, int quartX, int quartZ, Holder<Biome> biome) {
      if (tower == null || biome == tower || biome == valley) {
         return biome;
      }
      boolean water = (biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN));
      // karst country is hot and wet: elsewhere the land is not looked at (the sea is, for towers standing in it)
      if (!water && biome.value().getBaseTemperature() < 0.7F) {
         return biome;
      }
      int x = QuartPos.toBlock(quartX) + 2, z = QuartPos.toBlock(quartZ) + 2;
      int kind = kind(ctx, stack, x, z);
      if (kind == 2) {
         return tower;
      }
      if (kind == 3 && !water && valley != null) {
         return valley;
      }
      return biome;
   }
}
