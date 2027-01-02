package addterrain.arches;

import addterrain.stack.BigPass;
import addterrain.stack.CoastCliffs;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;

/** Where the foot of a sea cliff is: the beach and rock platform before it and the floors under what hangs over them; and the bare rock shelves of rocky shores. Nothing grows there, no soil is laid. */
public final class ShoreFeet {
   /** How high over the sea a foot reaches (blocks). */
   public static final int HIGH = 8;
   private static final int KEPT = 4096;
   private static final Map<Long, long[]> CHUNKS = new ConcurrentHashMap<>();
   private static volatile GeneratorContext of;

   private ShoreFeet() {
   }

   public static boolean at(WorldGenLevel level, BlockPos at) {
      if (!((Object) level.getLevel().getChunkSource().randomState() instanceof etcodehome.freeterraforged.world.worldgen.FTFRandomState ftf)) {
         return false;
      }
      GeneratorContext context = ftf.generatorContext();
      BigPass big = context == null || SeaArches.of(context) == null ? null : BigPass.of(context);
      CoastCliffs cliffs = big == null ? null : big.cliffCoasts();
      if (cliffs == null) {
         return false;
      }
      if (of != context) {
         CHUNKS.clear();
         of = context;
      }
      int cx = at.getX() >> 4, cz = at.getZ() >> 4;
      long key = (long) cx << 32 | cz & 0xFFFFFFFFL;
      long[] bits = CHUNKS.get(key);
      if (bits == null) {
         float d = big.shore().distance(cx * 16 + 8, cz * 16 + 8);
         bits = d > 85.0F || d < -95.0F ? new long[4] : feet(context, big, cliffs, cx * 16, cz * 16, level.getSeaLevel(), level.getMaxBuildHeight() - 1);
         if (CHUNKS.size() > KEPT) {
            CHUNKS.clear();
         }
         CHUNKS.put(key, bits);
      }
      int i = (at.getZ() & 15) << 4 | at.getX() & 15;
      return (bits[i >> 6] >>> (i & 63) & 1L) != 0L;
   }

   private static long[] feet(GeneratorContext context, BigPass big, CoastCliffs cliffs, int x0, int z0, int seaLevel, int maxY) {
      Headland[] near = SeaArches.of(context).near(x0, z0, x0 + 15, z0 + 15);
      SeaCave[] caves = big.seaCaves() == null ? new SeaCave[0] : big.seaCaves().near(x0, z0, x0 + 15, z0 + 15);
      ArchFill.Ground ground = ArchHooks.ground(context);
      ShoreRocks.Floor floor = ArchFill.floors(cliffs, big::cliffAt, near, caves, maxY, seaLevel - 1, ground);
      long[] bits = new long[4];
      for (int i = 0; i < 256; i++) {
         int x = x0 + (i & 15), z = z0 + (i >> 4), f = floor.at(x, z), top = ground.top(x, z);
         if (f != Integer.MIN_VALUE && f <= seaLevel + 5 && foot(big, near, x, z, top > seaLevel + 4) || top < seaLevel + HIGH && big.ledgeAt(x, z, top - seaLevel + 1)) {
            bits[i >> 6] |= 1L << (i & 63);
         }
      }
      return bits;
   }

   /** Whether a low place lies at a cliff's foot (under: something hangs over it). */
   static boolean foot(BigPass big, Headland[] near, int x, int z, boolean under) {
      if (under) {
         return true;
      }
      CoastCliffs.Place p = big.cliffAt(x, z);
      if (p != null && p.edge() > -p.under() - 4.0) {
         return true;
      }
      for (Headland h : near) {
         if (h.beside(x, z) > 0.1 && !h.behindRoot(x, z)) {
            return true;
         }
      }
      return false;
   }
}
