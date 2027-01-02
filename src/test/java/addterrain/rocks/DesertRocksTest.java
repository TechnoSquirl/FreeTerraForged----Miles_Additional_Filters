package addterrain.rocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.arches.ArchFill;
import addterrain.stack.addon.LandAddon;
import addterrain.stack.filter.TerrainStack;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.TerrainType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rock arches, stacks and fallen ones on dry land ("the arches and stacks and broken arches and broken stacks should form in the badlands too"). */
class DesertRocksTest {
   @Test
   @DisplayName("The dry country's arches are switched off for now (world 59, 109757 93 9250)")
   void offForNow() {
      org.junit.jupiter.api.Assertions.assertFalse(DesertRocks.SHOWN);
   }

   private static final float UNIT = 1.0F / 320.0F, SEA = 63.0F;

   private static final RedRock NO_BRIDGE = red(RedRock.ABSENT, false);

   static RedRock red(int known, boolean at) {
      return new RedRock() {
         @Override
         public int known() {
            return known;
         }

         @Override
         public boolean at(int x, int z) {
            return at;
         }
      };
   }

   static DesertRocks world(float hot, float wet, float slope, boolean river) {
      TerrainStack.ClimateSource climate = (x, z, reach, out) -> {
         out[0] = hot;
         out[1] = wet;
         out[2] = 1.0F;
         out[TerrainStack.BIOME_T] = hot;
         return 1;
      };
      return new DesertRocks(new LandAddon.Land(77, climate, (cell, x, z) -> {
         cell.height = (SEA + 20.0F + slope * x) * UNIT;
         cell.riverMask = river ? 0.0F : 1.0F;
         cell.terrain = TerrainType.FLATS;
      }, UNIT, SEA), () -> true, NO_BRIDGE);
   }

   static List<DesertRock> some(DesertRocks rocks, int squares) {
      List<DesertRock> all = new ArrayList<>();
      for (int gz = 0; gz < squares; gz++) {
         for (int gx = 0; gx < squares; gx++) {
            all.addAll(List.of(rocks.square(gx, gz)));
         }
      }
      return all;
   }

   @Test
   @DisplayName("Every kind stands in hot, dry country; none where it is wet or cold, steep, or by a river")
   void whereTheyStand() {
      Map<DesertRock.Kind, Integer> kinds = new EnumMap<>(DesertRock.Kind.class);
      List<DesertRock> all = some(world(0.9F, 0.2F, 0.0F, false), 40);
      all.forEach(r -> kinds.merge(r.kind, 1, Integer::sum));
      System.out.println("rocks: " + kinds + ", " + all.stream().filter(r -> r.openings.length > 1).count() + " double, spans "
         + all.stream().flatMap(r -> List.of(r.openings).stream()).mapToInt(o -> (int) (2 * o.half())).summaryStatistics());
      for (DesertRock.Kind k : DesertRock.Kind.values()) {
         assertTrue(kinds.getOrDefault(k, 0) >= 40, k + " " + kinds);
      }
      assertEquals(0, some(world(0.9F, 0.8F, 0.0F, false), 20).size());
      assertEquals(0, some(world(0.3F, 0.2F, 0.0F, false), 20).size());
      assertEquals(0, some(world(0.9F, 0.2F, 0.6F, false), 20).size());
      assertEquals(0, some(world(0.9F, 0.2F, 0.0F, true), 20).size());
   }

   /** The blocks of a rock on level ground (ground: its top block), as the land and the carving leave them, chunk by chunk as in the game. */
   static boolean[][][] blocks(DesertRock r, int ground) {
      int nx = r.maxX - r.minX + 1, nz = r.maxZ - r.minZ + 1, ny = 100;
      boolean[][][] is = new boolean[nx][nz][ny];
      java.util.HashMap<Long, Integer> known = new java.util.HashMap<>();
      ArchFill.Ground tops = (x, z) -> known.computeIfAbsent((long) x << 32 ^ z & 0xffffffffL, k -> top(r, x, z, ground));
      for (int x = 0; x < nx; x++) {
         for (int z = 0; z < nz; z++) {
            for (int y = 0; y < ny; y++) {
               is[x][z][y] = ground - 5 + y <= tops.top(r.minX + x, r.minZ + z);
            }
         }
      }
      for (int cx = r.minX >> 4; cx <= r.maxX >> 4; cx++) {
         for (int cz = r.minZ >> 4; cz <= r.maxZ >> 4; cz++) {
            int x0 = cx << 4, z0 = cz << 4;
            DesertRocks.carve(new DesertRock[] {r}, x0, z0, 0, 300, 63, new ArchFill.Blocks() {
               @Override
               public boolean solid(int x, int y, int z) {
                  int a = x - r.minX, b = z - r.minZ, c = y - ground + 5;
                  return a < 0 || b < 0 || a >= nx || b >= nz ? y <= ground : c < 0 || c < ny && is[a][b][c];
               }

               @Override
               public void fill(int x, int y, int z) {
               }

               @Override
               public void open(int x, int y, int z, boolean underSea) {
                  int a = x - r.minX, b = z - r.minZ, c = y - ground + 5;
                  if (a >= 0 && b >= 0 && a < nx && b < nz && c >= 0 && c < ny) {
                     is[a][b][c] = false;
                  }
               }
            }, tops);
         }
      }
      return is;
   }

   static int top(DesertRock r, int x, int z, int ground) {
      return Math.max(ground, ground + (int) Math.round(r.height(x, z, 0.0)));
   }

   @Test
   @DisplayName("An arch's opening goes right through under a roof, its rock is one piece with the ground, and each is its own")
   void archesAreArches() {
      int arches = 0, through = 0;
      for (DesertRock r : some(world(0.9F, 0.2F, 0.0F, false), 26)) {
         boolean[][][] is = blocks(r, r.baseY);
         assertEquals(0, loose(is), "blocks in the air: " + r);
         if (r.kind != DesertRock.Kind.ARCH) {
            continue;
         }
         arches++;
         for (DesertRock.Opening o : r.openings) {
            boolean all = true;
            for (int v = -14; v <= 14; v++) {
               int[] p = r.place(o.u(), v);
               int x = p[0] - r.minX, z = p[1] - r.minZ;
               all &= !is[x][z][5 + Math.max(4, o.rise() / 2)];
            }
            int[] mid = r.place(o.u(), 0.0);
            int roof = 0;
            for (int y = 5; y < 100; y++) {
               roof += is[mid[0] - r.minX][mid[1] - r.minZ][y] ? 1 : 0;
            }
            assertTrue(roof >= 4, "roof " + roof + " of " + r);
            through += all ? 1 : 0;
         }
      }
      System.out.println("arches " + arches + ", openings through " + through);
      assertTrue(arches > 20 && through >= arches, arches + " arches, " + through + " open");
   }

   @Test
   @DisplayName("No rock leaves a lone column: its top is no field of spikes")
   void noSpikes() {
      long spikes = 0, columns = 0;
      for (DesertRock r : some(world(0.9F, 0.2F, 0.0F, false), 20)) {
         for (int x = r.minX + 1; x < r.maxX; x++) {
            for (int z = r.minZ + 1; z < r.maxZ; z++) {
               int t = top(r, x, z, 0);
               if (t <= 0) {
                  continue;
               }
               columns++;
               int high = Math.max(Math.max(top(r, x + 1, z, 0), top(r, x - 1, z, 0)), Math.max(top(r, x, z + 1, 0), top(r, x, z - 1, 0)));
               int low = Math.min(Math.min(top(r, x + 1, z, 0), top(r, x - 1, z, 0)), Math.min(top(r, x, z + 1, 0), top(r, x, z - 1, 0)));
               spikes += t > high + 1 || t < low - 1 ? 1 : 0;
            }
         }
      }
      System.out.println("columns " + columns + ", spikes and pits " + spikes);
      assertTrue(spikes * 2000 < columns, spikes + " of " + columns);
   }

   @Test
   @DisplayName("They grow out of the land: it swells up to their feet, their walls lean, and a fin runs down to its ends")
   void grownFromTheLand() {
      int fins = 0, wide = 0, low = 0, swell = 0;
      for (DesertRock r : some(world(0.9F, 0.2F, 0.0F, false), 26)) {
         if (r.kind != DesertRock.Kind.ARCH && r.kind != DesertRock.Kind.BROKEN) {
            continue;
         }
         fins++;
         DesertRock.Piece p = r.pieces[0];
         double leg = 0.8 * p.a();
         int at80 = 0, at20 = 0, most = 0;
         for (int v = -60; v <= 60; v++) {
            int[] q = r.place(leg, v);
            most = Math.max(most, (int) Math.round(r.height(q[0], q[1], 0.0)));
         }
         for (int v = -60; v <= 60; v++) {
            int[] q = r.place(leg, v);
            double h = r.height(q[0], q[1], 0.0);
            at80 += h >= 0.8 * most ? 1 : 0;
            at20 += h >= 0.2 * most ? 1 : 0;
         }
         wide += at20 >= at80 + 6 ? 1 : 0;
         low += most <= 0.78 * r.height ? 1 : 0;
         int[] q = r.place(leg, p.b() + 9.0);
         swell += r.height(q[0], q[1], 0.0) >= 1.0 ? 1 : 0;
      }
      System.out.println("fins " + fins + ": leaning " + wide + ", low ends " + low + ", land swelling " + swell);
      assertTrue(wide >= 0.8 * fins, "walls straight up: " + wide + " of " + fins);
      assertTrue(low >= 0.8 * fins, "ends as high as the middle: " + low + " of " + fins);
      assertTrue(swell >= 0.8 * fins, "set down on flat ground: " + swell + " of " + fins);
   }

   @Test
   @DisplayName("None stands at a desert's edge, where the woods beside it begin")
   void notAtTheEdge() {
      TerrainStack.ClimateSource climate = (x, z, reach, out) -> {
         out[0] = 0.9F;
         out[1] = x < 6000.0F ? 0.2F : 0.8F;
         out[2] = 1.0F;
         out[TerrainStack.BIOME_T] = 0.9F;
         return 1;
      };
      DesertRocks rocks = new DesertRocks(new LandAddon.Land(77, climate, (cell, x, z) -> {
         cell.height = (SEA + 20.0F) * UNIT;
         cell.riverMask = 1.0F;
         cell.terrain = TerrainType.FLATS;
      }, UNIT, SEA), () -> true, NO_BRIDGE);
      List<DesertRock> all = some(rocks, 40);
      assertTrue(all.size() > 40, "" + all.size());
      int nearest = all.stream().mapToInt(r -> 6000 - r.x).min().orElseThrow();
      assertTrue(nearest >= 100, "one stands " + nearest + " blocks from the edge");
   }

   /** A lab, not a test: ROCK_LAB=dir writes two of every kind there as blocks (tools/py/labview.py shows them). */
   @Test
   void lab() throws Exception {
      String dir = System.getenv("ROCK_LAB");
      org.junit.jupiter.api.Assumptions.assumeTrue(dir != null);
      Map<DesertRock.Kind, Integer> done = new EnumMap<>(DesertRock.Kind.class);
      for (DesertRock r : some(world(0.9F, 0.2F, 0.0F, false), 26)) {
         int k = done.merge(r.kind, 1, Integer::sum), n = 150, levels = 128;
         if (k > (r.kind == DesertRock.Kind.ARCH ? 6 : r.kind == DesertRock.Kind.STACK ? 4 : 3)) {
            continue;
         }
         boolean[][][] is = blocks(r, r.baseY);
         byte[] vox = new byte[n * n * levels];
         for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
               for (int y = 0; y < levels; y++) {
                  int a = r.x - n / 2 + x - r.minX, b = r.z - n / 2 + z - r.minZ, c = y - 24 + 5;
                  vox[(z * n + x) * levels + y] = (byte) (c < 5 || a >= 0 && b >= 0 && a < is.length && b < is[0].length && c < 100 && is[a][b][c] ? 1 : 0);
               }
            }
         }
         java.nio.file.Files.write(java.nio.file.Path.of(dir, r.kind.name().toLowerCase(java.util.Locale.ROOT) + k + ".vox"), vox);
         int[] side = r.place(0.0, 100.0);
         System.out.println("LAB " + r.kind.name().toLowerCase(java.util.Locale.ROOT) + k + " yaw " + Math.round(Math.toDegrees(Math.atan2(r.x - side[0], side[1] - r.z))) + " " + r);
      }
   }

   /** Blocks joined to nothing that stands on the ground. */
   static int loose(boolean[][][] is) {
      int nx = is.length, nz = is[0].length, ny = is[0][0].length;
      boolean[] seen = new boolean[nx * nz * ny];
      ArrayDeque<Integer> todo = new ArrayDeque<>();
      for (int x = 0; x < nx; x++) {
         for (int z = 0; z < nz; z++) {
            seen[(x * nz + z) * ny] = true;
            todo.add((x * nz + z) * ny);
         }
      }
      int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
      while (!todo.isEmpty()) {
         int i = todo.poll(), y = i % ny, z = i / ny % nz, x = i / ny / nz;
         for (int[] d : sides) {
            int a = x + d[0], b = z + d[1], c = y + d[2];
            if (a >= 0 && b >= 0 && c >= 0 && a < nx && b < nz && c < ny && is[a][b][c] && !seen[(a * nz + b) * ny + c]) {
               seen[(a * nz + b) * ny + c] = true;
               todo.add((a * nz + b) * ny + c);
            }
         }
      }
      int n = 0;
      for (int x = 0; x < nx; x++) {
         for (int z = 0; z < nz; z++) {
            for (int y = 0; y < ny; y++) {
               n += is[x][z][y] && !seen[(x * nz + z) * ny + y] ? 1 : 0;
            }
         }
      }
      return n;
   }

   @Test
   @DisplayName("With Still Life they stand in its mesa country, whose rock is terracotta in bands, whatever the climate map says; and none is settled before that is known")
   void inMesaCountry() {
      LandAddon.Land land = new LandAddon.Land(77, (x, z, reach, out) -> {
         out[0] = 0.51F;
         out[1] = 0.64F;
         out[2] = 1.0F;
         out[TerrainStack.BIOME_T] = 0.64F;
         return 1;
      }, (cell, x, z) -> {
         cell.height = (SEA + 20.0F) * UNIT;
         cell.riverMask = 1.0F;
         cell.terrain = TerrainType.FLATS;
      }, UNIT, SEA);
      int[] known = {RedRock.NOT_YET};
      DesertRocks rocks = new DesertRocks(land, () -> true, new RedRock() {
         @Override
         public int known() {
            return known[0];
         }

         @Override
         public boolean at(int x, int z) {
            return x < 3000;
         }
      });
      assertEquals(0, some(rocks, 20).size());
      known[0] = RedRock.KNOWN;
      List<DesertRock> all = some(rocks, 20);
      assertTrue(all.size() > 20, "" + all.size());
      assertTrue(all.stream().allMatch(r -> r.x <= 3000 - 100));
      assertEquals(0, some(new DesertRocks(land, () -> true, red(RedRock.KNOWN, false)), 20).size());
   }

   @Test
   @DisplayName("Desert is where the game's biomes are desert: values measured in the user's worlds")
   void desertWhereTheBiomesAre() {
      // (the terrain's temperature, the biomes' own, moisture) of semiarid and arid deserts and dry scrub
      float[][] dry = {{0.51F, 0.64F, 0.64F}, {0.40F, 0.63F, 0.62F}, {0.58F, 0.68F, 0.61F}, {0.63F, 0.67F, 0.67F}, {0.58F, 0.67F, 0.66F}, {0.82F, 0.81F, 0.36F}};
      // Mediterranean and temperate country, and the hot, wet lowlands of the karst
      float[][] not = {{0.50F, 0.55F, 0.74F}, {0.47F, 0.55F, 0.59F}, {0.40F, 0.54F, 0.67F}, {0.30F, 0.46F, 0.80F}, {0.80F, 0.85F, 0.75F}, {0.7F, 0.9F, 0.6F}, {0.50F, 0.61F, 0.51F}};
      for (float[] c : dry) {
         assertTrue(DesertRocks.desert(c[0], c[1], c[2]), java.util.Arrays.toString(c));
      }
      for (float[] c : not) {
         assertTrue(!DesertRocks.desert(c[0], c[1], c[2]), java.util.Arrays.toString(c));
      }
      assertTrue(DesertRocks.desert(0.8F, Float.NaN, 0.3F) && !DesertRocks.desert(0.65F, Float.NaN, 0.3F));
   }
}
