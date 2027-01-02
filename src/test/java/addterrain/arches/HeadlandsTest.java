package addterrain.arches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.stack.CoastCliffs;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Sea arches as the land's own headlands: the big pass leaves a promontory of the cliff running out into the sea, coves worn either
 * side, and the noise stage only carves (the opening at the water, a wave notch, undercut feet). Stacks and stumps are a headland's
 * tip cut off from it.
 */
class HeadlandsTest {
   static final int SEA_Y = 62, SEA_LEVEL = 63;
   static final float BEACH = 0.221F, COAST = 0.3576F, INLAND = 0.4717F, ISLAND = 0.074F;

   /** A straight coast along z: land rising west of x = 0 a block in every 1.7, the sea deepening east a block in every 4. */
   static final class Coast implements Headlands.Ground {
      final float temperature;
      final AtomicLong reads = new AtomicLong();

      Coast(float temperature) {
         this.temperature = temperature;
      }

      static float raw(double x, double z) {
         return x < 0 ? (float) Math.min(80.0, -0.6 * x) + 0.5F : (float) -Math.min(40.0, 1.0 + x / 4.0);
      }

      static float cp(double x) {
         if (x >= 0) {
            return BEACH * (float) Math.max(0.3, 1.0 - x / 300.0);
         }
         double t = -x;
         return BEACH + (COAST - BEACH) * (float) Math.min(1.0, t / 40.0) + (INLAND - COAST) * (float) Math.max(0.0, Math.min(1.0, (t - 40.0) / 80.0))
            + (0.9F - INLAND) * (float) Math.max(0.0, Math.min(1.0, (t - 120.0) / 400.0));
      }

      @Override
      public Headlands.Sample at(double x, double z) {
         this.reads.incrementAndGet();
         return new Headlands.Sample(raw(x, z), cp(x));
      }

      @Override
      public float temperature(double x, double z) {
         return this.temperature;
      }
   }

   static CoastCliffs cliffs(long seed) {
      return new CoastCliffs(seed);
   }

   static Headlands headlands(long seed, Coast coast) {
      return new Headlands(seed, cliffs(seed), coast, SEA_Y);
   }

   /** Twice as many and more as a world has, so the shapes' tests see many: every fault a world may show, sooner. */
   static Headlands dense(long seed, Coast coast) {
      return new Headlands(seed, cliffs(seed), coast, SEA_Y, 0.4).often(0.25, 0.8);
   }

   /** The land after the cliff cut, as the big pass has it before the headlands. */
   static float cut(CoastCliffs cliffs, double x, double z) {
      float h = Coast.raw(x, z);
      return cliffs.apply(h, Coast::raw, x, z);
   }

   /** The land the big pass leaves with the headlands. */
   static float land(Headlands hl, CoastCliffs cliffs, double x, double z) {
      return hl.shape(cut(cliffs, x, z), x, z, new Headland[1]);
   }

   static List<Headland> all(Headlands hl, int z0, int z1) {
      List<Headland> found = new ArrayList<>();
      for (int gz = Math.floorDiv(z0, Headlands.GRID); gz <= Math.floorDiv(z1, Headlands.GRID); gz++) {
         for (int gx = -2; gx <= 1; gx++) {
            for (Headland h : hl.square(gx, gz)) {
               found.add(h);
            }
         }
      }
      return found;
   }

   /** A headland with the world it stands in. */
   record Found(Headland h, Headlands hl, CoastCliffs cliffs) {
      float land(double u, double v) {
         int[] p = this.h.at(u, v);
         return HeadlandsTest.land(this.hl, this.cliffs, p[0], p[1]);
      }

      Blocks blocks() {
         Blocks b = new Blocks(this.hl, this.cliffs);
         b.carve(this.h);
         return b;
      }
   }

   /** Some headlands of a sort on the test coast, from several worlds. */
   private static List<Found> some(java.util.function.Predicate<Headland> sort, int want) {
      List<Found> out = new ArrayList<>();
      for (long seed = 1; seed < 80 && out.size() < want; seed++) {
         Headlands hl = dense(seed, new Coast(0.6F));
         for (Headland h : all(hl, -20000, 20000)) {
            if (sort.test(h) && out.size() < want) {
               out.add(new Found(h, hl, cliffs(seed)));
            }
         }
      }
      assertTrue(out.size() >= Math.min(want, 4), "found " + out.size());
      return out;
   }

   private static boolean has(Headland h, Headland.Kind kind) {
      return h.kind == kind;
   }

   @Test
   @DisplayName("Headlands stand on cliff coasts only, uncommon but not rare: most have stacks, arches are the fewer, every kind is there")
   void uncommonOnCliffCoasts() {
      Map<Headland.Kind, Integer> kinds = new EnumMap<>(Headland.Kind.class);
      int n = 0, squares = 0;
      for (long seed = 1; seed <= 12; seed++) {
         Headlands hl = headlands(seed, new Coast(0.6F));
         CoastCliffs cliffs = cliffs(seed);
         for (Headland h : all(hl, -20000, 20000)) {
            kinds.merge(h.kind, 1, Integer::sum);
            n++;
            double most = 0;
            for (int u = 0; u <= 130; u += 10) {
               int[] p = h.place(u, 0);
               most = Math.max(most, cliffs.patch(p[0], p[1]));
            }
            assertTrue(most > 0.35, h + ": " + most + ", off the cliff coasts");
         }
         squares += 40000 / Headlands.GRID;
      }
      System.out.println("headlands " + n + " in " + squares + " squares of coast: " + kinds + "; turned down " + Headlands.turnedDown());
      assertTrue(n * 40 > squares && n * 4 < squares, "headlands " + n + " of " + squares);
      assertEquals(Headland.Kind.values().length - 1, kinds.keySet().stream().filter(k -> k != Headland.Kind.STUMP).count(), "every kind: " + kinds);
      int arches = kinds.get(Headland.Kind.ARCH), stacks = kinds.get(Headland.Kind.STACK);
      assertTrue(stacks * 2 > n && arches * 3 < stacks, "stacks the most by far, arches rare: " + kinds);
   }

   @Test
   @DisplayName("Double arches are very rare: one or two in ten thousand blocks square (the user, world 66: four of six there)")
   void doublesAreRare() {
      int arches = 0, doubles = 0, all = 0;
      for (long seed = 1; seed <= 12; seed++) {
         for (Headland h : all(headlands(seed, new Coast(0.6F)), -20000, 20000)) {
            all++;
            arches += h.kind == Headland.Kind.ARCH ? 1 : 0;
            doubles += h.openings.length == 2 ? 1 : 0;
         }
      }
      System.out.printf("double arches: %d of %d arches, %d headlands%n", doubles, arches, all);
      assertTrue(doubles > 0 && doubles * 2 < arches && doubles * 20 < all, doubles + " of " + arches + " arches, " + all + " headlands");
   }

   @Test
   @DisplayName("Arches' headlands grow out of the coast in many ways: short necks spreading close to it, broad ones narrowing all the way out, each side its own (the user's lines, world 66, 93505 -1068)")
   void rootsOfEveryShape() {
      int n = 0, tight = 0, broad = 0, uneven = 0, sides = 0, humps = 0;
      for (Found f : some(h -> h.kind == Headland.Kind.ARCH && h.openings.length == 1, 80)) {
         Headland h = f.h;
         double in = h.openings[0].u() - h.openings[0].halfWidth();
         double[] spread = new double[2];
         for (int k = 0; k < 2; k++) {
            spread[k] = h.halfWidth(5.0, 2 * k - 1) - h.halfWidth(h.openings[0].u(), 2 * k - 1);
            tight += spread[k] < 16.0 ? 1 : 0;
            broad += spread[k] > 34.0 && h.halfWidth(0.6 * in, 2 * k - 1) > h.halfWidth(h.openings[0].u(), 2 * k - 1) + 5.0 ? 1 : 0;
            sides++;
            for (double u = 5.0; u < h.length - 2.0; u += 1.0) {
               humps += h.halfWidth(u + 1.0, 2 * k - 1) > h.halfWidth(u, 2 * k - 1) + 1.0E-6 ? 1 : 0;
            }
         }
         uneven += Math.abs(spread[0] - spread[1]) > 12.0 ? 1 : 0;
         n++;
         // and it is told apart from the sea the same both ways
         for (double u = 6.0; u < 0.9 * h.length; u += 3.0) {
            assertEquals(u, h.out(h.halfWidth(u, 1)), 1.0, h + " at " + u);
         }
      }
      System.out.printf("roots: %d headlands, of %d sides %d tight, %d broad; %d uneven%n", n, sides, tight, broad, uneven);
      assertEquals(0, humps, "widening outward");
      assertTrue(tight * 5 > sides && broad * 6 > sides, tight + " tight and " + broad + " broad of " + sides);
      assertTrue(uneven * 3 > n, uneven + " uneven of " + n);
   }

   @Test
   @DisplayName("None reaches farther from its square than is looked for")
   void withinReach() {
      for (Found f : some(h -> true, 400)) {
         int gx = Math.floorDiv(f.h.minX + f.h.maxX >> 1, Headlands.GRID), gz = Math.floorDiv(f.h.minZ + f.h.maxZ >> 1, Headlands.GRID), found = 0;
         double far = 0.0;
         for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
               for (Headland h : f.hl.square(gx + dx, gz + dz)) {
                  if (h == f.h) {
                     found++;
                     int x0 = (gx + dx) * Headlands.GRID, z0 = (gz + dz) * Headlands.GRID;
                     far = Math.max(Math.max(x0 - h.minX, h.maxX - x0 - Headlands.GRID), Math.max(z0 - h.minZ, h.maxZ - z0 - Headlands.GRID));
                  }
               }
            }
         }
         assertEquals(1, found);
         assertTrue(far < Headlands.REACH, f.h + " reaches " + far);
      }
   }

   @Test
   @DisplayName("Grown out of the coast: along its middle its top runs on from the land behind with no wall or step, down to a point in the sea")
   void noSeamBehind() {
      int seen = 0;
      for (Found f : some(h -> !has(h, Headland.Kind.BROKEN), 30)) {
         float before = f.land(-f.h.back() - 10, 0);
         double worst = 0;
         for (double u = -f.h.back() - 9; u <= 0.5 * f.h.length; u += 1.0) {
            float here = f.land(u, 0);
            if (Math.abs(here - before) > 3.0) {
               int[] p = f.h.at(u, 0);
               CoastCliffs.Place q = f.cliffs.place(Coast::raw, p[0], p[1]);
               System.out.printf("step on top at u %.0f (%d %d): %.1f to %.1f, cut %.1f raw %.1f %s own %.1f of %s%n", u, p[0], p[1], before, here, cut(f.cliffs, p[0], p[1]), Coast.raw(p[0], p[1]), q, f.h.height(p[0], p[1], cut(f.cliffs, p[0], p[1])), f.h);
            }
            worst = Math.max(worst, Math.abs(here - before));
            before = here;
         }
         assertTrue(worst <= 3.0, f.h + ": a step of " + worst + " along its top");
         assertTrue(f.land(0.5 * f.h.length, 0) > 0.35 * f.h.rootHeight, f.h + ": low out on it");
         assertTrue(f.land(f.h.length + 8, 0) < 0.5 || f.h.stacks.length > 0, f.h + ": no end");
         seen++;
      }
      System.out.println("no seam behind " + seen);
   }

   @Test
   @DisplayName("Out from the land behind its top goes on down, or dips and comes back lower: it never climbs over the land it leaves")
   void noHump() {
      int humps = 0, n = 0;
      double worst = 0;
      for (Found f : some(h -> !has(h, Headland.Kind.BROKEN), 40)) {
         // behind the cliff the land is as it was; out on it never higher than where it leaves that
         double over = 0;
         for (double u = -60; u <= f.h.length; u += 1.0) {
            int[] p = f.h.at(Math.min(u, -2.0), 0);
            over = Math.max(over, f.land(u, 0) - Coast.raw(p[0], p[1]));
         }
         worst = Math.max(worst, over);
         humps += over > 1.5 ? 1 : 0;
         n++;
      }
      System.out.printf("humps: %d of %d, the worst %.1f blocks over the land behind%n", humps, n, worst);
      assertEquals(0, humps, "headlands higher than the land they leave, of " + n + ", worst " + worst);
   }

   @Test
   @DisplayName("Of two openings one is low and wide, to paddle through, the other great")
   void doublesLowAndGreat() {
      for (Found f : some(h -> h.openings.length > 1, 12)) {
         Headland.Opening a = f.h.openings[0], b = f.h.openings[1], low = a.apexY() < b.apexY() ? a : b, great = low == a ? b : a;
         int rise = low.apexY() - SEA_Y;
         assertTrue(rise <= 15, f.h + ": the low one " + rise + " high");
         assertTrue(2 * low.halfWidth() >= 1.3 * rise, f.h + ": the low one " + 2 * low.halfWidth() + " wide, " + rise + " high");
         assertTrue(great.apexY() - SEA_Y >= 1.25 * rise, f.h + ": the great one " + (great.apexY() - SEA_Y) + " over " + rise);
      }
   }

   @Test
   @DisplayName("Beside it the land is left as it was: nothing lowered, no pit, nothing raised off its bulge")
   void onlyItsOwnLand() {
      for (Found f : some(h -> true, 12)) {
         for (int z = f.h.minZ - 20; z <= f.h.maxZ + 20; z += 3) {
            for (int x = f.h.minX - 20; x <= f.h.maxX + 20; x += 3) {
               float was = cut(f.cliffs, x, z), now = land(f.hl, f.cliffs, x, z);
               int px = x, pz = z;
               // (a beach by an opening goes, so there is water in it)
               assertTrue(now >= was || was < 5.0F, () -> f.h + ": lowered at " + px + " " + pz);
               if (now > was) {
                  assertTrue(f.hl.near(x, z, x, z).length > 0, () -> "raised where none reaches: " + px + " " + pz);
               }
            }
         }
      }
   }

   @Test
   @DisplayName("An opening goes right through at the water with sea in it, rock over it and a leg either side, and leaves nothing loose")
   void openingsThrough() {
      int small = 0, middling = 0, great = 0, slanted = 0, beach = 0;
      List<Found> found = some(h -> has(h, Headland.Kind.ARCH), 90);
      double least = 1, most = 0;
      for (Found f : found) {
         Blocks b = f.blocks();
         Headland h = f.h;
         noLooseRock(b, h);
         for (Headland.Opening o : h.openings) {
            // (one that stands on the beach has sand for its floor: looked at a man's height over it)
            // (so is one whose sand before it lies over the water)
            double sand = -99.0;
            for (int s = -1; s <= 1; s += 2) {
               for (int k = 2; k <= 10; k += 2) {
                  int[] p = h.at(o.u() + o.lean() * s * h.halfWidth(o.u(), s), s * (h.halfWidth(o.u(), s) + k));
                  sand = Math.max(sand, b.top(p[0], p[1]) - SEA_Y);
               }
            }
            int through = 0, at = o.sillY() >= SEA_Y || sand > -1 ? SEA_Y + 5 : SEA_Y;
            beach += o.sillY() >= SEA_Y ? 1 : 0;
            for (double v = -h.halfWidth(o.u(), -1) - 6; v <= h.halfWidth(o.u(), 1) + 6; v += 1.0) {
               // (a lopsided one lies farther out the higher it is looked at)
               int[] p = h.at(o.u() + o.lean() * v + 0.0, v);
               if (b.solid(p[0], at, p[1])) {
                  through++;
                  System.out.println("blocked: v " + v + " of " + h.halfWidth(o.u(), -1) + " " + h.halfWidth(o.u(), 1) + " y " + at + " top " + b.top(p[0], p[1]) + " sand " + sand + " " + o + " slant " + h.slant()
                     + " open there " + java.util.stream.IntStream.range(SEA_Y - 8, SEA_Y + 12).filter(y -> !b.solid(p[0], y, p[1])).boxed().toList());
               }
            }
            assertEquals(0, through, h + ": blocked at the water");
            int[] p = h.at(o.u() + 5.0 * h.slant() * (o == h.openings[0] ? 1 : -1), 0);
            int y = at + 2;
            while (!b.solid(p[0], y, p[1]) && y < SEA_Y + 90) {
               y++;
            }
            int roof = b.top(p[0], p[1]) - y + 1;
            assertTrue(roof >= Headland.ROOF - 2, h + ": roof " + roof);
            double share = (y - SEA_Y) / (double) (b.top(p[0], p[1]) - SEA_Y);
            least = Math.min(least, share);
            most = Math.max(most, share);
            int rise = o.apexY() - SEA_Y;
            if (h.openings.length > 1 && o.apexY() < Math.max(h.openings[0].apexY(), h.openings[1].apexY())) {
               // (the low one of a pair is meant to be low: doublesLowAndGreat)
               continue;
            }
            small += rise < 13 ? 1 : 0;
            middling += rise >= 13 && rise < 22 ? 1 : 0;
            great += rise >= 22 ? 1 : 0;
         }
      }
      System.out.printf("openings: %d small, %d middling, %d great (22 high and more), from %.0f%% to %.0f%% of their land's height%n", small, middling, great, 100 * least, 100 * most);
      int all = small + middling + great;
      assertTrue(middling * 5 >= all && great * 8 >= all && small * 5 >= all, "sizes: " + small + " " + middling + " " + great);
   }

   @Test
   @DisplayName("No line of water under the edges of an arch that stands on sand out of the water: its floor lies as the sand before it (world 67, 103345 62 18386)")
   void noTrenchOnSand() {
      int columns = 0, wet = 0, arches = 0;
      String worst = "";
      for (Found f : some(h -> has(h, Headland.Kind.ARCH), 40)) {
         arches++;
         Headland h = f.h();
         java.util.HashMap<Long, Integer> tops = new java.util.HashMap<>();
         ArchFill.Ground ground = (x, z) -> tops.computeIfAbsent(((long) x << 32) ^ (z & 0xffffffffL), q -> Math.max(SEA_Y, SEA_Y + Math.round(land(f.hl(), f.cliffs(), x, z))));
         Headland.Fit fit = h.fit(ground);
         for (int z = h.minZ; z <= h.maxZ; z++) {
            for (int x = h.minX; x <= h.maxX; x++) {
               boolean any = false, low = false;
               for (int y = SEA_Y - 12; y < SEA_Y + 4; y++) {
                  if (y <= ground.top(x, z) + 1 && h.inOpening(x, y, z, fit)) {
                     any = true;
                     low |= y <= SEA_Y;
                  }
               }
               columns += any ? 1 : 0;
               if (low) {
                  wet++;
                  worst = h + " at " + x + " " + z + " u " + Math.round(h.u(x, z)) + " v " + Math.round(h.v(x, z) - h.spine(h.u(x, z))) + " of " + Math.round(h.halfWidth(h.u(x, z), 1)) + " top " + ground.top(x, z);
               }
            }
         }
      }
      System.out.printf("on sand under %d arches: %d columns, %d wet%n", arches, columns, wet);
      assertTrue(columns > 2000);
      assertEquals(0, wet, "water under an arch on dry sand, as " + worst);
   }

   @Test
   @DisplayName("No pit at the foot of an arch: the floor runs in from the sand before it with no edge (world 56, 103460 60 5000)")
   void noPitUnderArches() {
      int columns = 0, edges = 0, arches = 0;
      String worst = "";
      for (Found f : some(h -> has(h, Headland.Kind.ARCH), 40)) {
         arches++;
         Headland h = f.h();
         java.util.HashMap<Long, Integer> tops = new java.util.HashMap<>();
         ArchFill.Ground ground = (x, z) -> tops.computeIfAbsent(((long) x << 32) ^ (z & 0xffffffffL), q -> SEA_Y + Math.round(land(f.hl(), f.cliffs(), x, z)));
         Headland.Fit fit = h.fit(ground);
         java.util.HashMap<Long, Integer> floor = new java.util.HashMap<>();
         java.util.HashSet<Long> opened = new java.util.HashSet<>();
         for (int z = h.minZ; z <= h.maxZ; z++) {
            for (int x = h.minX; x <= h.maxX; x++) {
               int top = ground.top(x, z), low = 999;
               for (int y = SEA_Y - 12; y < SEA_Y + 3; y++) {
                  if (y <= top && h.inOpening(x, y, z, fit)) {
                     low = Math.min(low, y);
                  }
               }
               boolean rock = top > SEA_Y + 3;
               if (low < 999) {
                  columns++;
                  opened.add(((long) x << 32) ^ (z & 0xffffffffL));
                  floor.put(((long) x << 32) ^ (z & 0xffffffffL), low - 1);
               } else if (!rock) {
                  floor.put(((long) x << 32) ^ (z & 0xffffffffL), top);
               }
            }
         }
         for (var e : floor.entrySet()) {
            int x = (int) (e.getKey() >> 32), z = (int) (long) e.getKey();
            for (long k : new long[] {((long) (x + 1) << 32) ^ (z & 0xffffffffL), ((long) x << 32) ^ ((z + 1) & 0xffffffffL)}) {
               Integer o = floor.get(k);
               boolean leg = false;
               for (int q = 0; q < 49 && !leg; q++) {
                  // (the sloping foot of a leg is no pit's edge)
                  int lx = x + q % 7 - 3, lz = z + q / 7 - 3;
                  leg = ground.top(lx, lz) > SEA_Y + 3 && !floor.containsKey(((long) lx << 32) ^ (lz & 0xffffffffL));
               }
               if (o != null && !leg && (opened.contains(k) || opened.contains(e.getKey())) && Math.abs(o - e.getValue()) > 3) {
                  edges++;
                  if (edges <= 8) {
                     System.out.println("edge: " + x + " " + z + " u " + Math.round(h.u(x, z)) + " v " + Math.round(h.v(x, z) - h.spine(h.u(x, z))) + " of " + Math.round(h.halfWidth(h.u(x, z), 1)) + " floor " + e.getValue() + " " + o + " tops " + ground.top(x, z) + " " + h);
                  }
                  worst = h + " at " + x + " " + z + ": " + e.getValue() + " beside " + o;
               }
            }
         }
      }
      System.out.printf("under %d arches: %d columns, %d edges%n", arches, columns, edges);
      assertTrue(columns > 2000);
      assertTrue(edges * 200 < columns, edges + " edges in the floor, as " + worst);
   }

   private static double beachAt(Headland h, double u, double v) {
      int[] p = h.place(u, v);
      return h.beachAt(p[0], p[1]);
   }

   @Test
   @DisplayName("The beach at a headland's foot runs out behind its root too, and its water line winds (the user, world 67: a line of water in the sand)")
   void beachWithoutStraightEdges() {
      int n = 0, straight = 0;
      for (long seed = 1; seed < 12; seed++) {
         for (Headland h : all(dense(seed, new Coast(0.6F)), -20000, 20000)) {
            if (h.strand < 20.0) {
               continue;
            }
            n++;
            for (int side = -1; side <= 1; side += 2) {
               // from beside it back past its root: no step
               double last = Double.NaN;
               for (double u = 6.0; u > -h.back(); u -= 1.0) {
                  double b = beachAt(h, u, side * (h.halfWidth(6.0, side) + 9.0));
                  if (!Double.isNaN(last) && Math.max(b, last) > -4.0) {
                     assertTrue(Math.abs(b - last) < 0.8, h + " steps " + last + " to " + b + " at u " + u);
                  }
                  last = Math.max(b, -14.0);
               }
               assertTrue(last < -4.0, h + " ends " + last + " high");
               // how far off its flank the water begins, along it
               double least = 99.0, most = 0.0;
               for (double u = 8.0; u < h.strand; u += 2.0) {
                  double v = h.spine(u) + side * h.halfWidth(Math.max(6.0, u), side), d = 0.0;
                  while (d < 60.0 && beachAt(h, u, v + side * d) > 0.0) {
                     d += 0.5;
                  }
                  least = Math.min(least, d);
                  most = Math.max(most, d);
               }
               straight += most - least < 3.0 ? 1 : 0;
            }
         }
      }
      System.out.printf("headland beaches: %d, %d of their sides with a straight water line%n", n, straight);
      assertTrue(n >= 30, n + " beaches");
      assertTrue(straight * 10 <= 2 * n, straight + " of " + 2 * n + " sides straight");
   }

   @Test
   @DisplayName("Where two openings are asked for they come: mostly one on the beach and one in the water; some arches are great")
   void doublesAndGreatOnes() {
      int arches = 0, doubles = 0, beachAndWater = 0, great = 0;
      for (long seed = 1; seed < 60; seed++) {
         for (Headland h : all(dense(seed, new Coast(0.6F)), -20000, 20000)) {
            if (h.kind != Headland.Kind.ARCH || h.rootHeight <= 21.0F) {
               continue;
            }
            arches++;
            if (h.openings.length == 2) {
               doubles++;
               beachAndWater += h.openings[0].sillY() >= SEA_Y != h.openings[1].sillY() >= SEA_Y ? 1 : 0;
            }
            for (Headland.Opening o : h.openings) {
               if (2 * o.halfWidth() >= 34 && o.apexY() - SEA_Y >= 20) {
                  great++;
                  break;
               }
            }
         }
      }
      System.out.printf("arches: %d, %d double, %d of them one on the beach and one in the water, %d great%n", arches, doubles, beachAndWater, great);
      assertTrue(doubles * 3 >= arches, doubles + " double of " + arches);
      assertTrue(beachAndWater * 10 >= doubles * 7, beachAndWater + " on beach and water of " + doubles);
      assertTrue(great * 8 >= arches, great + " great of " + arches);
   }

   @Test
   @DisplayName("Off the common cliffs of 17 to 21 too, where two are asked for they come, the first over the beach (the user, world 59: none to be seen)")
   void doublesOffLowerCliffs() {
      int arches = 0, doubles = 0, onBeach = 0;
      for (long seed = 1; seed < 12; seed++) {
         for (Headland h : all(dense(seed, new Coast(0.6F)), -20000, 20000)) {
            if (h.kind == Headland.Kind.ARCH && h.rootHeight <= 21.0F) {
               arches++;
               doubles += h.openings.length == 2 ? 1 : 0;
               onBeach += h.openings.length == 2 && h.openings[0].sillY() >= SEA_Y && h.openings[1].sillY() < SEA_Y ? 1 : 0;
            }
         }
      }
      System.out.printf("arches off lower cliffs: %d, %d double, %d of them over beach and water%n", arches, doubles, onBeach);
      assertTrue(arches >= 10 && doubles * 5 >= arches * 2, doubles + " double of " + arches);
      assertTrue(onBeach * 10 >= doubles * 7, onBeach + " over beach and water of " + doubles);
   }

   @Test
   @DisplayName("One can walk through the opening over the beach: well over a head's height above the sand, all the way; the other has water in it (world 59, 105599 -344)")
   void beachOpeningIsNoSlit() {
      int n = 0, slits = 0, dry = 0;
      double least = 99.0;
      for (Found f : some(h -> h.openings.length == 2 && h.openings[0].sillY() >= SEA_Y, 30)) {
         Headland.Opening o = f.h.openings[0], w = f.h.openings[1];
         n++;
         double sand = 0.0;
         for (int side = -1; side <= 1; side += 2) {
            for (double e = -0.5; e <= 0.51; e += 0.25) {
               double u = o.u() + e * o.halfWidth();
               int[] p = f.h.at(u, side * (f.h.halfWidth(u, side) + 3.0));
               sand = Math.max(sand, cut(f.cliffs, p[0], p[1]));
            }
         }
         double clear = o.apexY() - SEA_Y - sand;
         least = Math.min(least, clear);
         slits += clear < 5.5 ? 1 : 0;
         int[] a = f.h.at(w.u(), -f.h.halfWidth(w.u(), -1) - 3.0), b = f.h.at(w.u(), f.h.halfWidth(w.u(), 1) + 3.0);
         dry += cut(f.cliffs, a[0], a[1]) > -0.5F && cut(f.cliffs, b[0], b[1]) > -0.5F ? 1 : 0;
      }
      System.out.printf("beach openings: %d, %d but slits (the lowest %.1f over the sand), %d outer ones dry%n", n, slits, least, dry);
      assertEquals(0, slits, "slits of " + n);
      assertEquals(0, dry, "outer openings without water of " + n);
   }

   @Test
   @DisplayName("Along the land's coast no arch is lopsided, and none has its outer end hanging over the water (world 59, 97741 -3851)")
   void structuredArches() {
      int arches = 0, lopsided = 0, hanging = 0, n = 0;
      for (long seed = 1; seed < 12; seed++) {
         for (Headland h : all(dense(seed, new Coast(0.6F)), -20000, 20000)) {
            arches += h.kind == Headland.Kind.ARCH ? 1 : 0;
            lopsided += h.leaning ? 1 : 0;
         }
      }
      for (Found f : some(h -> has(h, Headland.Kind.ARCH), 30)) {
         Blocks b = f.blocks();
         Headland h = f.h;
         Headland.Opening o = h.openings[h.openings.length - 1];
         int over = 0;
         // past the last opening, as its roof leans, the rock goes down to the sea floor
         for (double u = o.u() + 1.4 * o.halfWidth() + 0.25 * (o.apexY() - SEA_Y) + 3.0; u < h.length + 14; u += 1.0) {
            int[] p = h.at(u, 0);
            int top = b.top(p[0], p[1]), gap = 0;
            for (int y = SEA_Y + 1; y < top; y++) {
               gap += b.solid(p[0], y, p[1]) ? 0 : 1;
            }
            over += gap > 2 ? 1 : 0;
         }
         n++;
         hanging += over > 1 ? 1 : 0;
      }
      System.out.printf("structured arches: %d, lopsided %d; of %d outer ends hanging %d%n", arches, lopsided, n, hanging);
      assertEquals(0, lopsided, "lopsided along the land");
      assertEquals(0, hanging, "outer ends hanging");
   }

   @Test
   @DisplayName("Great arches stand now and then, along the grand stretches: openings far wider than elsewhere, a thick outer leg")
   void greatArches() {
      int arches = 0, great = 0;
      double widest = 0;
      for (long seed = 1; seed < 40; seed++) {
         for (Headland h : all(headlands(seed, new Coast(0.6F)).often(0.25, 0.2), -20000, 20000)) {
            arches += h.kind == Headland.Kind.ARCH ? 1 : 0;
            for (Headland.Opening o : h.openings) {
               if (h.kind == Headland.Kind.ARCH && 2 * o.halfWidth() > Headlands.OPENING_MOST) {
                  great++;
                  widest = Math.max(widest, 2 * o.halfWidth());
                  assertTrue(h.length - o.u() - o.halfWidth() > 0.2 * h.rootHeight, h + ": a thin outer leg");
               }
            }
         }
      }
      System.out.printf("great arches: %d of %d, the widest %.0f%n", great, arches, widest);
      assertTrue(great >= 5 && great * 5 < arches, great + " great of " + arches);
   }

   @Test
   @DisplayName("An arch's sides and the roof of its opening are bare rock, however deep the soil would lie on its top (world 58, 113240 -2894)")
   void archesAreBare() {
      int laid = 0, showing = 0, onTop = 0;
      for (Found f : some(h -> has(h, Headland.Kind.ARCH) && h.openings.length == 1, 4)) {
         Blocks b = f.blocks();
         java.util.Set<Long> rock = new java.util.HashSet<>();
         ArchFill.Soil soil = new ArchFill.Soil() {
            @Override
            public boolean soil(int x, int y, int z) {
               return y > b.top(x, z) - 16 && !rock.contains(net.minecraft.core.BlockPos.asLong(x, y, z));
            }

            @Override
            public void bare(int x, int y, int z) {
               rock.add(net.minecraft.core.BlockPos.asLong(x, y, z));
            }
         };
         int[] c = f.h.at(f.h.openings[0].u(), 0);
         int x0 = Math.floorDiv(c[0], 16) * 16, z0 = Math.floorDiv(c[1], 16) * 16;
         for (int cx = -1; cx <= 1; cx++) {
            for (int cz = -1; cz <= 1; cz++) {
               laid += ArchFill.bareHeads(new Headland[] {f.h}, x0 + cx * 16, z0 + cz * 16, SEA_Y, b, soil, b::top);
            }
         }
         for (double u = 6.0; u < 0.9 * f.h.length; u += 1.0) {
            int[] p = f.h.at(u, 0);
            if (p[0] < x0 - 14 || p[0] > x0 + 29 || p[1] < z0 - 14 || p[1] > z0 + 29) {
               continue;
            }
            int top = b.top(p[0], p[1]);
            onTop += b.solid(p[0], top, p[1]) && soil.soil(p[0], top, p[1]) ? 1 : 0;
            for (int y = SEA_Y + 3; y < top - 3; y++) {
               if (b.solid(p[0], y, p[1]) && soil.soil(p[0], y, p[1])
                  && (!b.solid(p[0], y - 1, p[1]) || !b.solid(p[0] + 1, y, p[1]) || !b.solid(p[0] - 1, y, p[1]) || !b.solid(p[0], y, p[1] + 1) || !b.solid(p[0], y, p[1] - 1))) {
                  showing++;
               }
            }
         }
      }
      System.out.printf("bare arches: %d made rock, %d of soil left showing, %d tops with soil%n", laid, showing, onTop);
      assertTrue(laid > 100 && onTop > 20 && showing == 0, laid + " made rock, " + showing + " showing, tops " + onTop);
   }

   /** From where to where along its middle line an opening is open at a height, or null where it is not. */
   private static double[] across(Blocks b, Headland h, Headland.Opening o, int y) {
      double from = Double.NaN, to = Double.NaN;
      for (double u = Math.max(1.0, o.u() - 3 * o.halfWidth()); u <= Math.min(h.length, o.u() + 3 * o.halfWidth()); u += 0.5) {
         int[] p = h.at(u, 0);
         if (!b.solid(p[0], y, p[1]) && y < b.top(p[0], p[1])) {
            if (Double.isNaN(from)) {
               from = u;
            } else if (u - to > 2.0) {
               break;
            }
            to = u;
         }
      }
      return Double.isNaN(to) ? null : new double[] {from, to};
   }

   @Test
   @DisplayName("Some arches have two openings, a pillar of rock standing between them")
   void doubleOpenings() {
      for (Found f : some(h -> h.openings.length > 1, 8)) {
         Blocks b = f.blocks();
         double a = f.h.openings[0].u(), c = f.h.openings[1].u();
         int rock = 0;
         for (double u = a; u <= c; u += 1.0) {
            int[] p = f.h.at(u, 0);
            rock += b.solid(p[0], SEA_Y + 2, p[1]) ? 1 : 0;
         }
         assertTrue(rock >= 4, f.h + ": pillar " + rock + " thick");
      }
   }

   @Test
   @DisplayName("A fallen arch: the sea where its opening was, its rock lying in it, the outer leg standing alone")
   void fallenArch() {
      int out = 0, n = 0;
      for (Found f : some(h -> has(h, Headland.Kind.BROKEN), 12)) {
         double mid = (f.h.gap[0] + f.h.gap[1]) / 2;
         float high = -99;
         for (double v = -10; v <= 10; v += 1) {
            high = Math.max(high, f.land(mid, v));
         }
         assertTrue(high < 9, f.h + ": gap filled to " + high);
         out += high > 0 ? 1 : 0;
         n++;
// (its rock stands a few blocks to one side of the middle line here and there)
         float leg = -99.0F;
         for (double v = -8.0; v <= 8.0; v++) {
            leg = Math.max(leg, f.land(f.h.gap[1] + 0.4 * (f.h.length - f.h.gap[1]), v));
         }
         assertTrue(leg > 7, f.h + ": no outer leg, " + leg);
      }
      assertTrue(out * 2 >= n, "fallen rock out of the water at " + out + " of " + n);
   }

   @Test
   @DisplayName("Stacks stand in groups in the open sea, of uneven heights, each cut off by water all round")
   void stacksInGroups() {
      int groups = 0, n = 0;
      for (Found f : some(h -> has(h, Headland.Kind.STACK), 25)) {
         groups += f.h.stacks.length >= 3 ? 1 : 0;
         n++;
         for (Headland.Stack s : f.h.stacks) {
            int[] p = f.h.place(s.u(), s.v());
            assertTrue(land(f.hl, f.cliffs, p[0], p[1]) > (s.top() * f.h.rootHeight <= 5.1 ? 0 : 5), f.h + ": stack low");
            int dry = 0;
            StringBuilder why = new StringBuilder();
            for (int k = 0; k < 24; k++) {
               double t = k * Math.PI / 12, m = s.a() + 5;
               int[] q = f.h.place(s.u() + m * Math.cos(t), s.v() + m * Math.sin(t));
               dry += land(f.hl, f.cliffs, q[0], q[1]) < 1.0 ? 0 : 1;
               if (land(f.hl, f.cliffs, q[0], q[1]) >= 1.0) {
                  Headland[] by = new Headland[1];
                  f.hl.shape(cut(f.cliffs, q[0], q[1]), q[0], q[1], by);
                  why.append(String.format("%n  %d %d: cut %.1f, land %.1f by %s %s", q[0], q[1], cut(f.cliffs, q[0], q[1]), land(f.hl, f.cliffs, q[0], q[1]), by[0], by[0] == null ? "" : by[0].where(q[0], q[1])));
               }
            }
            // (a fallen rock of its own may stand out of the water there)
            assertTrue(dry <= 3, f.h + ": no water round a stack at " + p[0] + " " + p[1] + ", dry " + dry + " ways of 24" + why);
         }
      }
      assertTrue(groups * 2 >= n, "groups of three and more: " + groups + " of " + n);
   }

   @Test
   @DisplayName("Planned from the raw land alone: the same whichever square is asked first")
   void sameWhicheverFirst() {
      List<String> a = new ArrayList<>(), b = new ArrayList<>();
      Headlands one = headlands(7L, new Coast(0.6F)), two = headlands(7L, new Coast(0.6F));
      for (int gz = -60; gz <= 60; gz++) {
         a.add(java.util.Arrays.toString(one.square(-1, gz)));
         b.add(0, java.util.Arrays.toString(two.square(-1, -gz)));
      }
      assertEquals(a, b);
   }

   /** Blocks as the noise stage makes them from the big pass's land: rock up to the land's top, water to the sea's level. */
   static final class Blocks implements ArchFill.Blocks {
      final Map<Long, Boolean> changed = new HashMap<>();
      final Headlands hl;
      final CoastCliffs cliffs;
      final Map<Long, Integer> tops = new HashMap<>();
      /** The highest the land stands after the erosion that follows the big pass (it wears the crests lower). */
      final int ceiling;

      Blocks(Headlands hl, CoastCliffs cliffs) {
         this(hl, cliffs, Integer.MAX_VALUE);
      }

      Blocks(Headlands hl, CoastCliffs cliffs, int ceiling) {
         this.hl = hl;
         this.cliffs = cliffs;
         this.ceiling = ceiling;
      }

      static long key(int x, int y, int z) {
         return ((long) x & 0x3FFFFFL) << 42 | ((long) z & 0x3FFFFFL) << 20 | (y & 0xFFFFF);
      }

      int top(int x, int z) {
         return this.tops.computeIfAbsent(((long) x << 32) ^ (z & 0xffffffffL), k -> {
            return Math.min(this.ceiling, SEA_Y + Math.round(land(this.hl, this.cliffs, x, z)));
         });
      }

      @Override
      public boolean solid(int x, int y, int z) {
         Boolean c = this.changed.get(key(x, y, z));
         return c != null ? c : y <= this.top(x, z);
      }

      @Override
      public void fill(int x, int y, int z) {
         this.changed.put(key(x, y, z), true);
      }

      @Override
      public void open(int x, int y, int z, boolean underSea) {
         this.changed.put(key(x, y, z), false);
      }

      /** Carves every chunk a headland reaches into. */
      int[] carve(Headland h) {
         int[] n = new int[2];
         for (int cz = h.minZ >> 4; cz <= h.maxZ >> 4; cz++) {
            for (int cx = h.minX >> 4; cx <= h.maxX >> 4; cx++) {
               int x0 = cx << 4, z0 = cz << 4;
               int[] k = ArchFill.carve(this.hl.near(x0, z0, x0 + 15, z0 + 15), x0, z0, -64, 319, SEA_LEVEL, this, this::top);
               n[0] += k[0];
               n[1] += k[1];
            }
         }
         return n;
      }
   }

   /** Every bit of rock the carving touched rests on rock below the sea (none floating). */
   private static void noLooseRock(Blocks blocks, Headland h) {
      int x0 = h.minX - 2, x1 = h.maxX + 2, z0 = h.minZ - 2, z1 = h.maxZ + 2, y0 = SEA_Y - 6, y1 = SEA_Y + 90;
      int nx0 = x1 - x0 + 1, ny0 = y1 - y0 + 1, nz0 = z1 - z0 + 1;
      // the box as it is after the carving, then all of it that hangs together with the rock at its bottom
      boolean[] rock = new boolean[nx0 * ny0 * nz0], held = new boolean[rock.length];
      for (int z = z0; z <= z1; z++) {
         for (int x = x0; x <= x1; x++) {
            int at = ((z - z0) * nx0 + x - x0) * ny0, top = Math.min(y1, blocks.top(x, z));
            for (int y = y0; y <= top; y++) {
               rock[at + y - y0] = true;
            }
         }
      }
      blocks.changed.forEach((k, solid) -> {
         int x = (int) (k >> 42), z = (int) ((k << 22) >> 42), y = (int) ((k << 44) >> 44);
         if (x >= x0 && x <= x1 && z >= z0 && z <= z1 && y >= y0 && y <= y1) {
            rock[((z - z0) * nx0 + x - x0) * ny0 + y - y0] = solid;
         }
      });
      int[] todo = new int[rock.length];
      int n = 0;
      for (int at = 0; at < rock.length; at += ny0) {
         if (rock[at]) {
            held[at] = true;
            todo[n++] = at;
         }
      }
      while (n > 0) {
         int at = todo[--n], y = at % ny0, x = at / ny0 % nx0, z = at / ny0 / nx0;
         int[] next = {y > 0 ? at - 1 : -1, y < ny0 - 1 ? at + 1 : -1, x > 0 ? at - ny0 : -1, x < nx0 - 1 ? at + ny0 : -1,
            z > 0 ? at - ny0 * nx0 : -1, z < nz0 - 1 ? at + ny0 * nx0 : -1};
         for (int to : next) {
            if (to >= 0 && rock[to] && !held[to]) {
               held[to] = true;
               todo[n++] = to;
            }
         }
      }
      int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
      // round the changed blocks: every solid neighbour is held
      for (Long k : blocks.changed.keySet()) {
         int x = (int) (k >> 42), z = (int) ((k << 22) >> 42), y = (int) ((k << 44) >> 44);
         for (int[] d : sides) {
            int nx = x + d[0], ny = y + d[1], nz = z + d[2];
            if (nx < x0 + 1 || nx > x1 - 1 || nz < z0 + 1 || nz > z1 - 1 || ny <= y0 || ny >= y1) {
               continue;
            }
            if (blocks.solid(nx, ny, nz) && !held[((nz - z0) * nx0 + nx - x0) * ny0 + ny - y0]) {
               // the bit it belongs to, for the message
               ArrayDeque<int[]> bit = new ArrayDeque<>(List.of(new int[] {nx, ny, nz}));
               Set<Long> in = new HashSet<>(List.of(Blocks.key(nx, ny, nz)));
               int[] box = {nx, nx, ny, ny, nz, nz};
               while (!bit.isEmpty() && in.size() < 5000) {
                  int[] q = bit.poll();
                  for (int[] e : sides) {
                     int a = q[0] + e[0], b = q[1] + e[1], c = q[2] + e[2];
                     if (blocks.solid(a, b, c) && in.add(Blocks.key(a, b, c))) {
                        bit.add(new int[] {a, b, c});
                        box = new int[] {Math.min(box[0], a), Math.max(box[1], a), Math.min(box[2], b), Math.max(box[3], b), Math.min(box[4], c), Math.max(box[5], c)};
                     }
                  }
               }
               assertTrue(false, h + ": rock left floating at " + nx + " " + ny + " " + nz + ", " + in.size() + " blocks in " + java.util.Arrays.toString(box));
            }
         }
      }
   }

   @Test
   @DisplayName("Stacks come in every size, from needles to great blocks, none a smooth round tower")
   void stacksOfEverySize() {
      int needles = 0, blocks = 0, low = 0, tall = 0, n = 0, smooth = 0, stumps = 0;
      for (Found f : some(h -> has(h, Headland.Kind.STACK), 48)) {
         for (Headland.Stack s : f.h.stacks) {
            if (s.top() * f.h.rootHeight <= 5.1) {
               // worn down to a stump
               stumps++;
               continue;
            }
            n++;
            needles += s.a() < 0.2 * s.top() * f.h.rootHeight ? 1 : 0;
            blocks += s.a() >= 14 ? 1 : 0;
            low += s.top() < 0.45 ? 1 : 0;
            tall += s.top() > 0.7 ? 1 : 0;
            // how far out its side stands at 4 blocks over the sea, all round, against its plan
            double least = 9, most = 0;
            for (int k = 0; k < 16; k++) {
               double t = k * Math.PI / 8, m = 0.3 * s.b();
               while (m < 40) {
                  int[] q = f.h.place(s.u() + m * Math.cos(t), s.v() + m * Math.sin(t));
                  if (f.h.height(q[0], q[1]) < 4) {
                     break;
                  }
                  m += 0.5;
               }
               double c = Math.cos(t - s.turn()) / s.a(), d = Math.sin(t - s.turn()) / s.b(), share = m * Math.hypot(c, d);
               least = Math.min(least, share);
               most = Math.max(most, share);
            }
            smooth += most - least < 0.2 ? 1 : 0;
         }
      }
      System.out.printf("stacks: %d, needles %d, blocks %d, low %d, tall %d, smooth round %d%n", n, needles, blocks, low, tall, smooth);
      assertTrue(needles > 0 && blocks * 12 > n && low * 10 > n && tall * 4 > n, "sizes");
      assertTrue(stumps * 10 > n && stumps < n, stumps + " stumps by " + n + " stacks");
      assertTrue(smooth * 10 <= n, "smooth round towers: " + smooth + " of " + n);
   }

   @Test
   @DisplayName("Behind the shore its sides run out into the land as slopes, no bank standing along them")
   void noBanksInland() {
      int walls = 0, rows = 0;
      for (Found f : some(h -> true, 30)) {
         double u = -0.35 * f.h.length - 8.0;
         float before = Float.NaN, was = Float.NaN;
         double worst = 0;
         for (double v = f.h.left * -5; v <= f.h.right * 5; v += 1.0) {
            int[] p = f.h.at(u, v);
            float here = land(f.hl, f.cliffs, p[0], p[1]), plain = cut(f.cliffs, p[0], p[1]);
            if (!Float.isNaN(before) && Math.min(plain, was) > 4) {
               // (not where the sea has cut in: a cliff stands there) steps the land has there without the headland are its own
               worst = Math.max(worst, Math.abs(here - before) - Math.abs(plain - was));
            }
            before = here;
            was = plain;
         }
         rows++;
         walls += worst > 2.0 ? 1 : 0;
         if (worst > 2.0) {
            StringBuilder b = new StringBuilder("banks " + f.h + " u " + Math.round(u) + " worst " + worst + ":");
            for (double v = f.h.left * -5; v <= f.h.right * 5; v += 1.0) {
               int[] p = f.h.at(u, v);
               if (Math.round(land(f.hl, f.cliffs, p[0], p[1])) == Math.round(cut(f.cliffs, p[0], p[1]))) {
                  continue;
               }
               b.append(' ').append(Math.round(land(f.hl, f.cliffs, p[0], p[1]))).append('/').append(Math.round(cut(f.cliffs, p[0], p[1]))).append('/').append(Math.round(Coast.raw(p[0], p[1])));
            }
            System.out.println(b);
         }
      }
      System.out.println("banks inland: " + walls + " of " + rows);
      assertEquals(0, walls, "banks inland, of " + rows);
   }

   @Test
   @DisplayName("Stacks are blocks of the land with broad uneven tops, not cones")
   void stacksNotCones() {
      double sum = 0;
      int n = 0, cones = 0;
      for (Found f : some(h -> has(h, Headland.Kind.STACK), 48)) {
         for (Headland.Stack s : f.h.stacks) {
            int foot = 0, high = 0;
            double top = 0;
            List<Double> all = new ArrayList<>();
            for (int z = -30; z <= 30; z++) {
               for (int x = -30; x <= 30; x++) {
                  int[] p = f.h.place(s.u() + x, s.v() + z);
                  double c = Math.cos(s.turn()), d = Math.sin(s.turn());
                  if (Math.hypot((x * c + z * d) / s.a(), (z * c - x * d) / s.b()) < 1.25) {
                     double h = f.h.height(p[0], p[1]);
                     all.add(h);
                     top = Math.max(top, h);
                  }
               }
            }
            for (double h : all) {
               foot += h > 3 ? 1 : 0;
               high += h > 0.75 * top ? 1 : 0;
            }
            if (top > 12) {
               double share = high / (double) foot;
               sum += share;
               cones += share < 0.25 ? 1 : 0;
               n++;
            }
         }
      }
      System.out.printf("stacks three quarters up as broad as %.0f%% of their feet; cones %d of %d%n", 100 * sum / n, cones, n);
      assertTrue(sum / n > 0.45, "narrow: " + sum / n);
      assertTrue(cones * 8 <= n, "cones: " + cones + " of " + n);
   }

   @Test
   @DisplayName("Headlands are weathered: down their sides gullies, not one even face")
   void gulliedSides() {
      double with = uneven(), without, cut = 0;
      int n = 0;
      List<Found> points = some(h -> has(h, Headland.Kind.POINT) && h.rootHeight > 20, 12);
      List<Float> gullied = new ArrayList<>();
      for (int pass = 0; pass < 2; pass++) {
         // the same places on their sides with the gullies and without
         try {
            Headland.GULLIES = pass == 0 ? 1.0 : 0.0;
            for (Found f : points) {
               for (double u = 6; u < 0.8 * f.h.length; u += 2.0) {
                  for (int side = -1; side <= 1; side += 2) {
                     float h = f.land(u, side * (f.h.halfWidth(u, side) - 5.0));
                     if (pass == 0) {
                        gullied.add(h);
                     } else {
                        cut += h - gullied.get(n++);
                     }
                  }
               }
            }
         } finally {
            Headland.GULLIES = 1.0;
         }
      }
      try {
         Headland.GULLIES = 0.0;
         without = uneven();
      } finally {
         Headland.GULLIES = 1.0;
      }
      System.out.printf("gullied sides: cut %.2f blocks lower on average by them%n", cut / n);
      assertTrue(cut / n > 1.0, "gullies cut " + cut / n);
      System.out.printf("gullied sides: uneven by %.2f blocks over 8, without gullies %.2f%n", with, without);
      assertTrue(with > 1.6, "even faces: " + with + ", without " + without);
      assertTrue(with < 2.0 * without, "ribbed: " + with + ", without " + without);
   }

   private static double uneven() {
      double sum = 0;
      int n = 0;
      for (Found f : some(h -> has(h, Headland.Kind.POINT) && h.rootHeight > 20, 12)) {
         // 7 blocks in from its own foot, across its tip (at its sides that would run along the face): how uneven the height is over 8 blocks, the slow part taken away
         List<Double> line = new ArrayList<>();
         for (double v = -0.6 * f.h.left; v <= 0.6 * f.h.right; v += 1.0) {
            double u = f.h.length + 12;
            while (u > 0 && f.land(u, v) < 4) {
               u -= 0.5;
            }
            line.add((double) f.land(u - 7, v));
         }
         double rough = 0;
         int m = 0;
         for (int i = 4; i < line.size() - 4; i++) {
            rough += Math.abs(line.get(i) - 0.5 * (line.get(i - 4) + line.get(i + 4)));
            m++;
         }
         if (m > 10) {
            sum += rough / m;
            n++;
         }
      }
      return sum / n;
   }

   @Test
   @DisplayName("Near the sea no cave comes out through a cliff or a stack; caves deep in the land stay")
   void cavesStayInside() {
      // a cliff 60 high along x = 40, the sea before it, a cave right through at 70 to 76 and one far in the land
      ArchFill.Ground ground = (x, z) -> x < 40 ? 50 : Math.min(122, 62 + 12 * (x - 40));
      Set<Long> open = new HashSet<>();
      for (int z = 0; z < 16; z++) {
         for (int x = 40; x < 144; x++) {
            for (int y = 70; y <= 76; y++) {
               open.add(Blocks.key(x, y, z));
            }
         }
      }
      ArchFill.Blocks blocks = new ArchFill.Blocks() {
         @Override
         public boolean solid(int x, int y, int z) {
            return y <= ground.top(x, z) && !open.contains(Blocks.key(x, y, z));
         }

         @Override
         public void fill(int x, int y, int z) {
            open.remove(Blocks.key(x, y, z));
         }

         @Override
         public void open(int x, int y, int z, boolean underSea) {
         }
      };
      int shut = 0;
      for (int cx = 2; cx < 9; cx++) {
         shut += ArchFill.seal(ArchFill.sealed(cx * 16, 0, ground), cx * 16, 0, -64, 319, blocks);
      }
      assertTrue(shut > 0);
      for (int x = 41; x <= 54; x++) {
         assertTrue(!open.contains(Blocks.key(x, 73, 5)), "open at " + (x - 40) + " in from the face");
      }
      assertTrue(open.contains(Blocks.key(100, 73, 5)), "the cave inside is left");
   }

   @Test
   @DisplayName("Without the feature no world has them, and a chunk no headland reaches is not touched")
   void off() {
      addterrain.feature.ServerExtras.clear();
      assertFalse(SeaArches.on(null));
      assertEquals(null, SeaArches.of(null));
      Blocks blocks = new Blocks(headlands(1L, new Coast(0.6F)), cliffs(1L));
      int[] n = ArchFill.carve(new Headland[0], 0, 0, -64, 319, SEA_LEVEL, blocks, blocks::top);
      assertEquals(0, n[0] + n[1]);
      assertTrue(blocks.changed.isEmpty());
   }

   private static int[] kinds(double arches, double stacks) {
      int a = 0, s = 0, other = 0;
      for (long seed = 1; seed <= 12; seed++) {
         Headlands h = new Headlands(seed, cliffs(seed), new Coast(0.6F), SEA_Y, 0.5).amounts(arches, stacks);
         for (int gz = 0; gz < 40; gz++) {
            for (int gx = -3; gx <= 3; gx++) {
               for (Headland l : h.square(gx, gz)) {
                  if (l.kind == Headland.Kind.ARCH || l.kind == Headland.Kind.BROKEN) {
                     a++;
                  } else if (l.kind == Headland.Kind.STACK || l.kind == Headland.Kind.STUMP) {
                     s++;
                  } else {
                     other++;
                  }
               }
            }
         }
      }
      return new int[] {a, s, other};
   }

   @Test
   @DisplayName("The sliders: none or more arches, none or more stacks, each leaving the other kinds about as they were")
   void sliders() {
      int[] one = kinds(1.0, 1.0), noArch = kinds(0.0, 1.0), noStack = kinds(1.0, 0.0), more = kinds(3.0, 1.0);
      System.out.printf("headlands by the sliders (arches, stacks, others): %s; no arches %s; no stacks %s; three times the arches %s%n",
         java.util.Arrays.toString(one), java.util.Arrays.toString(noArch), java.util.Arrays.toString(noStack), java.util.Arrays.toString(more));
      assertEquals(0, noArch[0]);
      assertEquals(0, noStack[1]);
      assertTrue(more[0] > 1.8 * one[0], "more arches");
      assertTrue(noStack[0] > 0.6 * one[0] && noArch[1] > 0.6 * one[1], "the others suffer");
   }

   @Test
   @DisplayName("What lies at its foot under water runs out into a deeper floor, never cut off as a wall (world 62, 97311 -1710)")
   void footRunsOut() {
      int walls = 0, places = 0;
      for (Found f : some(h -> true, 30)) {
         for (int z = f.h.minZ; z <= f.h.maxZ; z++) {
            for (int x = f.h.minX; x <= f.h.maxX; x++) {
               double a = Math.max(-13.0, f.h.height(x, z, -13.0));
               for (int k = 0; k < 2; k++) {
                  double b = Math.max(-13.0, f.h.height(x + k, z + 1 - k, -13.0));
                  if (Math.max(a, b) < -2.5 && f.h.u(x, z) > 2.0) {
                     places++;
                     walls += Math.abs(a - b) > 3.6 ? 1 : 0;
                  }
               }
            }
         }
      }
      // nor at the edge of the box it is made in, whatever the floor there
      int cut = 0, edge = 0;
      for (double floor : new double[] {-13.0, -18.0, -25.0, -34.0}) {
         for (Found f : some(h -> true, 30)) {
            int x0 = f.h.minX - f.h.down, x1 = f.h.maxX + f.h.down, z0 = f.h.minZ - f.h.down, z1 = f.h.maxZ + f.h.down;
            for (int z = z0; z <= z1; z++) {
               edge += 2;
               cut += f.h.u(x0, z) > 2.0 && f.h.height(x0, z, floor) > floor + 1.0 ? 1 : 0;
               cut += f.h.u(x1, z) > 2.0 && f.h.height(x1, z, floor) > floor + 1.0 ? 1 : 0;
            }
            for (int x = x0; x <= x1; x++) {
               edge += 2;
               cut += f.h.u(x, z0) > 2.0 && f.h.height(x, z0, floor) > floor + 1.0 ? 1 : 0;
               cut += f.h.u(x, z1) > 2.0 && f.h.height(x, z1, floor) > floor + 1.0 ? 1 : 0;
            }
         }
      }
      System.out.printf("headlands' feet: %d of %d places at their boxes' edges cut off%n", cut, edge);
      assertTrue(cut * 2000 < edge, cut + " places cut off at the box of " + edge);
      System.out.printf("headlands' feet: %d walls of %d places under water%n", walls, places);
      assertTrue(walls * 400 < places, walls + " walls of " + places);
   }

   @Test
   @DisplayName("The sea keeps clear of a beach before its openings only, and nowhere along a straight line (world 66, 14230 -8960: a beach cut off square)")
   void noSquareBeaches() {
      int n = 0, root = 0, lines = 0, steps = 0;
      for (Found f : some(h -> h.kind == Headland.Kind.ARCH && h.openings.length == 1 && h.openings[0].sillY() < SEA_Y, 25)) {
         Headland.Opening o = f.h.openings[0];
         int[] before = f.h.at(o.u(), f.h.halfWidth(o.u(), 1) + 6.0);
         assertTrue(f.h.clear(before[0], before[1]) > 0.7, f.h + ": a beach before its opening");
         n++;
         // far along the coast from its mouth the beach stays
         int[] far = f.h.at(Math.max(1.0, o.u() - o.halfWidth() - 30.0), f.h.halfWidth(Math.max(1.0, o.u() - o.halfWidth() - 30.0), 1) + 10.0);
         root += o.u() - o.halfWidth() > 31.0 && f.h.clear(far[0], far[1]) > 0.1 ? 1 : 0;
         // where it begins going out from the coast, for places along the coast: not all at once
         java.util.Set<Long> at = new java.util.HashSet<>();
         int found = 0;
         for (double v = 2.0; v < 14.0; v += 2.0) {
            for (double u = 1.0; u < o.u(); u += 0.5) {
               int[] p = f.h.at(u, f.h.halfWidth(o.u(), 1) + v);
               if (f.h.clear(p[0], p[1]) > 0.4) {
                  at.add(Math.round(u));
                  found++;
                  break;
               }
            }
         }
         steps += found >= 4 ? 1 : 0;
         lines += found >= 4 && at.size() == 1 ? 1 : 0;
      }
      System.out.printf("clear water: %d headlands, %d clear at their root, %d of %d along a line%n", n, root, lines, steps);
      assertEquals(0, root, "beaches gone at the root");
      assertTrue(lines * 8 <= steps, lines + " cut along a line of " + steps);
   }

   @Test
   @DisplayName("No row of stones along the old cliff's edge far to its sides (world 66, 92477 -1306)")
   void noRowBeside() {
      int n = 0, stones = 0;
      for (Found f : some(h -> true, 40)) {
         for (int z = f.h.minZ; z <= f.h.maxZ; z++) {
            for (int x = f.h.minX; x <= f.h.maxX; x++) {
               double u = f.h.u(x, z), v = f.h.v(x, z);
               if (u > -1.0 && u < 4.0 && Math.abs(v) > f.h.halfWidth(4.0, v < 0 ? -1 : 1) + 22.0) {
                  n++;
                  if (f.h.height(x, z, -3.0) > -2.0 && f.h.height(x, z + 2, -3.0) < -2.5 && f.h.height(x, z - 2, -3.0) < -2.5) {
                     stones++;
                  }
               }
            }
         }
      }
      System.out.printf("beside headlands: %d stones in rows of %d places%n", stones, n);
      assertTrue(n > 1000 && stones * 500 < n, stones + " stones in rows of " + n);
   }

   @Test
   @DisplayName("No row of posts where a headland's side runs out into the coast (world 69, 95177 60 211)")
   void noPostsBeside() {
      int n = 0, posts = 0;
      for (Found f : some(h -> true, 40)) {
         for (int side = -1; side <= 1; side += 2) {
            double from = f.h.halfWidth(9.0, side), to = f.h.halfWidth(4.0, side) + 30.0;
            for (double v = from; v < to; v++) {
               for (double u = 1.0; u < 12.0; u++) {
                  n++;
                  posts += floorAt(f.h, u, side * v) > -1.8 && floorAt(f.h, u - 2.0, side * v) < -2.2 && floorAt(f.h, u + 2.0, side * v) < -2.2 ? 1 : 0;
               }
            }
         }
      }
      System.out.printf("beside headlands: %d posts of %d places%n", posts, n);
      assertTrue(n > 1000 && posts * 400 < n, posts + " posts of " + n);
   }

   private static double floorAt(Headland h, double u, double v) {
      int[] p = h.place(u, v);
      return Math.max(-2.7, h.height(p[0], p[1], -2.7));
   }

   @Test
   @DisplayName("Its foot runs on down as a slope to a deep floor too: no wall far under the water (world 70, 101002 -2260: twenty-two blocks sheer)")
   void footToTheDeep() {
      for (double floor : new double[] {-25.0, -55.0}) {
         int n = 0, walls = 0;
         double most = 0.0;
         for (Found f : some(h -> true, 14)) {
            for (int z = f.h.minZ - 90; z <= f.h.maxZ + 90; z += 3) {
               for (int x = f.h.minX - 90; x <= f.h.maxX + 90; x++) {
                  // (no floor lies so deep right off the coast)
                  if (f.h.u(x, z) < Math.max(8.0, -0.5 * floor)) {
                     continue;
                  }
                  double a = f.h.raised(x, z, floor), b = f.h.raised(x + 1, z, floor), c = f.h.raised(x, z + 1, floor), d = Math.max(Math.abs(a - b), Math.abs(a - c));
                  if (Math.max(a, Math.max(b, c)) < -6.0 && Math.min(a, Math.min(b, c)) < Math.max(a, Math.max(b, c))) {
                     n++;
                     walls += d > 4.0 ? 1 : 0;
                     if (d > 4.0 && walls % 60 == 1) {
                        System.out.printf("headlands' walls: from %.1f to %.1f %.1f, %s %d stacks: %s%n", a, b, c, f.h.kind, f.h.stacks.length, f.h.where(x, z));
                     }
                     most = Math.max(most, d);
                  }
               }
            }
         }
         System.out.printf("headlands over a floor %.0f deep: %d walls of %d places, the greatest %.1f%n", -floor, walls, n, most);
         assertTrue(n > 5000 && walls * 1000 < n && most < 8.0, walls + " walls of " + n + ", the greatest " + most);
      }
   }

   @Test
   @DisplayName("No ring of one breadth round them: here their foot runs far out and smooth, there it is short, and it is worn (the user, world 70, 101015 -1579)")
   void feetVary() {
      List<Double> out = new ArrayList<>();
      double around = 0.0, rough = 0.0;
      int stacks = 0;
      for (Found f : some(h -> h.stacks.length > 0, 60)) {
         Headland.Stack k = f.h.stacks[f.h.stacks.length - 1];
         double least = 1.0E9, most = 0.0;
         double sum = 0.0, squares = 0.0;
         int m = 0;
         for (double t = -1.4; t <= 1.41; t += 0.1) {
            double from = -1.0, to = -1.0;
            for (double r = 0.0; r < 130.0 && to < 0.0; r += 0.5) {
               double u = k.u() + r * Math.cos(t), v = k.v() + r * Math.sin(t);
               int[] p = f.h.place(u, v);
               double h = f.h.raised(p[0], p[1], -12.0);
               from = h > -1.5 ? r : from;
               to = h < -11.0 ? r : -1.0;
            }
            if (from >= 0.0 && to > 0.0) {
               out.add(to - from);
               least = Math.min(least, to - from);
               most = Math.max(most, to - from);
               sum += to - from;
               squares += (to - from) * (to - from);
               m++;
            }
         }
         if (m > 10) {
            stacks++;
            around += most / Math.max(4.0, least);
            rough += Math.sqrt(Math.max(0.0, squares / m - sum * sum / m / m)) / (sum / m);
         }
      }
      out.sort(null);
      double low = out.get(out.size() / 10), mid = out.get(out.size() / 2), high = out.get(9 * out.size() / 10);
      System.out.printf("stacks' feet: %d stacks, %.0f, %.0f and %.0f blocks out (a tenth, half, nine tenths), %.1f times as far on one side as on another, uneven by %.2f%n", stacks, low, mid, high, around / stacks, rough / stacks);
      assertTrue(low > 6.0 && high > 3.0 * low && high > 35.0, low + " " + mid + " " + high);
      assertTrue(around / stacks > 2.0, "rings: " + around / stacks);
   }
}
