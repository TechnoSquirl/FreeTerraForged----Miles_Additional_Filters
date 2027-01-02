package addterrain.biomes;

import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Trees of our own lands as a wood grows: near the edge of its biome only small ones, larger ones further in, the great ones deep inside; and clearings
 * of every size, from a gap of a few blocks to a glade of thirty. (The bridge's clearings were all of one pattern.)
 *
 * size: 0 small (bushes, young trees), 1 middling, 2 large (old, great, giant). clearings: how many there are, 0 to 1 and more.
 */
public final class WoodPlacement extends PlacementModifier {
   public static final MapCodec<WoodPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
      Codec.intRange(0, 2).fieldOf("size").forGetter(p -> p.size),
      Codec.floatRange(0.0F, 4.0F).optionalFieldOf("clearings", 1.0F).forGetter(p -> p.clearings)
   ).apply(i, WoodPlacement::new));

   /** Set when the mod starts (OurBiomes.init). */
   static volatile PlacementModifierType<WoodPlacement> TYPE;

   private final int size;
   private final float clearings;

   WoodPlacement(int size, float clearings) {
      this.size = size;
      this.clearings = clearings;
   }

   @Override
   public PlacementModifierType<?> type() {
      return TYPE;
   }

   @Override
   public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
      ServerLevel level = context.getLevel().getLevel();
      long seed = level.getSeed();
      if (this.clearings > 0.0F && clearing(seed, pos.getX(), pos.getZ(), this.clearings, this.size == 0 ? 0.5F : 1.0F)) {
         return Stream.empty();
      }
      if (this.size == 0) {
         return Stream.of(pos);
      }
      float depth = depth(level, pos);
      // middling trees come in from a few blocks inside the edge, large ones some way in (our lands are 250 to 500 blocks across: from 80 blocks in
      // only the middle of the largest had any)
      float p = this.size == 1 ? ramp(depth, 2.0F, 20.0F) : ramp(depth, 10.0F, 48.0F);
      return random.nextFloat() < p ? Stream.of(pos) : Stream.empty();
   }

   private static float ramp(float v, float from, float full) {
      float t = Math.clamp((v - from) / (full - from), 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   /** How far to look for the edge (blocks), in rings of these sizes, eight ways round. */
   private static final int[] RINGS = {8, 16, 24, 32, 48, 64, 80, 96};
   private static final float DEEP = 128.0F;
   private static final boolean DEBUG = Boolean.getBoolean("stilllife.woodDebug");
   private static final java.util.concurrent.atomic.AtomicInteger SHOWN = new java.util.concurrent.atomic.AtomicInteger();
   private static final float[] DX = new float[8], DZ = new float[8];

   static {
      for (int k = 0; k < 8; k++) {
         DX[k] = (float)Math.cos(k * Math.PI / 4.0);
         DZ[k] = (float)Math.sin(k * Math.PI / 4.0);
      }
   }

   private record Depths(long seed, ConcurrentHashMap<Long, Float> at) {
   }

   private static volatile Depths depths = new Depths(0L, new ConcurrentHashMap<>());

   /**
    * How far (blocks) a place lies inside its biome: the nearest of eight ways round where another biome begins (water, shores and rivers do not
    * count). One answer for each cell of 8 by 8 blocks of a world.
    */
   static float depth(ServerLevel level, BlockPos pos) {
      Depths d = depths;
      if (d.seed != level.getSeed()) {
         d = depths = new Depths(level.getSeed(), new ConcurrentHashMap<>());
      }
      if (d.at.size() > 400_000) {
         d.at.clear();
      }
      int cx = pos.getX() >> 3, cz = pos.getZ() >> 3;
      long key = (long)cx << 32 | cz & 0xFFFFFFFFL;
      Float known = d.at.get(key);
      if (known != null) {
         return known;
      }
      BiomeSource source = level.getChunkSource().getGenerator().getBiomeSource();
      Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
      int x = (cx << 3) + 4, z = (cz << 3) + 4, qy = QuartPos.fromBlock(pos.getY());
      Holder<Biome> here = source.getNoiseBiome(QuartPos.fromBlock(x), qy, QuartPos.fromBlock(z), sampler);
      float found = DEEP;
      rings:
      for (int r : RINGS) {
         for (int k = 0; k < 8; k++) {
            Holder<Biome> there = source.getNoiseBiome(QuartPos.fromBlock(Math.round(x + r * DX[k])), qy, QuartPos.fromBlock(Math.round(z + r * DZ[k])), sampler);
            if (there != here && !water(there)) {
               found = r - 4.0F;
               if (DEBUG && SHOWN.incrementAndGet() < 60) {
                  System.out.println("[still_life_wythers] wood depth at " + x + " " + pos.getY() + " " + z + ": " + here.unwrapKey().map(q -> q.location().toString()).orElse("?") + " meets " + there.unwrapKey().map(q -> q.location().toString()).orElse("?") + " at " + r + " (same key " + here.unwrapKey().equals(there.unwrapKey()) + ")");
               }
               break rings;
            }
         }
      }
      d.at.put(key, found);
      return found;
   }

   private static boolean water(Holder<Biome> biome) {
      return biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH);
   }

   /**
    * Whether a place lies in a clearing: gaps of 3 to 14 blocks on a grid 40 apart, glades of 12 to 34 on one 120 apart, each there or not by
    * chance, of its own size, with a ragged edge. scale: how wide they are for this tree (bushes grow into their edges).
    */
   static boolean clearing(long seed, int x, int z, float many, float scale) {
      return in(seed, x, z, 40, 0.35F * many, 3.0F, 14.0F, 11, scale) || in(seed, x, z, 120, 0.3F * many, 12.0F, 34.0F, 23, scale);
   }

   private static boolean in(long seed, int x, int z, int cell, float share, float least, float most, int salt, float scale) {
      int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell);
      for (int j = -1; j <= 1; j++) {
         for (int i = -1; i <= 1; i++) {
            int ax = gx + i, az = gz + j;
            if (hash(ax, az, seed, salt) >= share) {
               continue;
            }
            float px = (ax + 0.1F + 0.8F * hash(ax, az, seed, salt + 1)) * cell, pz = (az + 0.1F + 0.8F * hash(ax, az, seed, salt + 2)) * cell;
            // most clearings small, a few large
            float h = hash(ax, az, seed, salt + 3);
            float r = (least + (most - least) * h * h) * scale;
            float a = (float)Math.atan2(z - pz, x - px);
            r *= 1.0F + 0.25F * (float)Math.sin(3.0F * a + 6.28F * hash(ax, az, seed, salt + 4)) + 0.12F * (float)Math.sin(7.0F * a + 6.28F * hash(ax, az, seed, salt + 5));
            float dx = x - px, dz = z - pz;
            if (dx * dx + dz * dz < r * r) {
               return true;
            }
         }
      }
      return false;
   }

   private static float hash(int x, int z, long seed, int salt) {
      long h = x * 374761393L + z * 668265263L + seed * 0x9E3779B97F4A7C15L + salt * 1274126177L;
      h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
      h = (h ^ h >>> 32) * 0x94D049BB133111EBL;
      h ^= h >>> 29;
      return (h >>> 40) / (float)(1L << 24);
   }
}
