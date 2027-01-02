package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cliff coasts: the sea cuts the coast back in patches, from the shore in to land high enough to hold a cliff; the face sheer and hanging
 * over here, slumped there; a beach or water at its foot, then a shallow platform.
 */
class CoastCliffsTest {
   private final CoastCliffs cliffs = new CoastCliffs(4413L).overhangs(0.0, 15.0);

   /** A straight coast along z: land rising west of x = 0 half a block in every block, the sea deepening east as fast, to 30. */
   static float raw(double x, double z) {
      return (float) Math.max(-30.0, Math.min(80.0, -0.5 * x));
   }

   private static final CoastCliffs.Raw RAW = CoastCliffsTest::raw;

   private float cut(double x, double z) {
      return this.cliffs.apply(raw(x, z), RAW, x, z);
   }

   private CoastCliffs.Place place(double x, double z) {
      return this.cliffs.place(RAW, x, z);
   }

   /** Places along the coast fully in a cliff patch. */
   private java.util.List<Integer> patchRows(int want) {
      java.util.List<Integer> rows = new java.util.ArrayList<>();
      for (int z = 0; z < 400000 && rows.size() < want; z += 211) {
         if (this.cliffs.patch(0, z) >= 0.99 && this.cliffs.patch(0, z - 50) >= 0.99 && this.cliffs.patch(0, z + 50) >= 0.99) {
            rows.add(z);
         }
      }
      return rows;
   }

   @Test
   @DisplayName("Never raised; the land far in, low country and the deep sea untouched")
   void neverRaised() {
      CoastCliffs.Raw low = (x, z) -> (float) Math.max(-30.0, Math.min(8.0, -0.5 * x));
      for (int z = 0; z < 60000; z += 37) {
         for (int x = -220; x <= 120; x += 9) {
            float h = raw(x, z), to = this.cut(x, z);
            assertTrue(to <= h, "raised at " + x + " " + z);
            assertTrue(x > -160 || to == h, "inland changed at " + x + " " + z);
            assertTrue(h > -5 || to == h, "the deep sea changed at " + x + " " + z);
            assertEquals(low.at(x, z), this.cliffs.apply(low.at(x, z), low, x, z), "low country changed at " + x + " " + z);
         }
      }
   }

   @Test
   @DisplayName("Before the cliff no rim of the old shore stands: a beach at most 4 high, then a platform just under the water")
   void beachAndPlatform() {
      int beaches = 0, bare = 0, rows = 0;
      double wide = 0;
      for (int z : this.patchRows(300)) {
         rows++;
         int sand = 0;
         for (int x = -110; x <= 30; x++) {
            CoastCliffs.Place p = this.place(x, z);
            if (p == null || p.edge() < 1.0) {
               continue;
            }
            float g = this.cut(x, z);
            assertTrue(g <= 4.01F, "a rim at " + x + " " + z + ": " + g);
            // (the broadest beaches run out some 55 blocks)
            assertTrue(p.edge() < 70.0 || g < -1.0F, "no water at " + x + " " + z + ": " + g);
            assertTrue(g > -5.5F || raw(x, z) < -5.0F, "deep before the cliff at " + x + " " + z + ": " + g);
            sand += g > -0.5F && this.cliffs.sandy(p, x, z) ? 1 : 0;
         }
         beaches += sand >= 4 ? 1 : 0;
         bare += sand == 0 ? 1 : 0;
         wide += sand;
      }
      System.out.printf("beaches before %d of %d cliffs, none before %d, %.1f wide%n", beaches, rows, bare, wide / Math.max(1, beaches));
      assertTrue(beaches * 10 >= rows * 4 && bare * 10 >= rows, "beaches " + beaches + ", none " + bare + " of " + rows);
   }

   @Test
   @DisplayName("Where high country comes down to the sea it is a cliff coast too, its face running up into the land with no second wall behind it")
   void highCoasts() {
      CoastCliffs.Raw high = (x, z) -> (float) (x > 0 ? Math.max(-30.0, -0.5 * x) : Math.min(120.0, -2.5 * x));
      int cliffsAt = 0, rows = 0, walls = 0;
      double worst = 0;
      for (int z = 0; z < 60000; z += 211) {
         rows++;
         float before = this.cliffs.apply(high.at(-140, z), high, -140, z);
         boolean cut = false;
         for (int x = -139; x <= 0; x++) {
            float h = this.cliffs.apply(high.at(x, z), high, x, z);
            CoastCliffs.Place p = this.cliffs.place(high, x, z);
            cut |= p != null && p.edge() > 0.0;
            if (p != null && p.edge() < -20.0) {
               double step = Math.abs(h - before) - Math.abs(high.at(x, z) - high.at(x - 1, z));
               worst = Math.max(worst, step);
               walls += step > 6.0 ? 1 : 0;
            }
            before = h;
         }
         cliffsAt += cut ? 1 : 0;
      }
      System.out.printf("high coasts: cliffs at %d of %d, walls behind them %d, worst step %.1f%n", cliffsAt, rows, walls, worst);
      // (along some stretches: elsewhere the mountain runs down to the water as a slope)
      assertTrue(cliffsAt * 10 > rows * 3 && cliffsAt * 10 < rows * 8, "cliffs along " + cliffsAt + " of " + rows + " high coasts");
      assertEquals(0, walls, "walls far behind the cliff's edge, worst " + worst);
   }

   @Test
   @DisplayName("Tall sheer cliffs hang over: the foot worn back under the brow, deepest at the bottom, rock left over it; others do not")
   void overhangs() {
      int over = 0, rows = 0, most = 0;
      double back = 0, height = 0;
      for (int z : this.patchRows(300)) {
         rows++;
         java.util.HashSet<Long> open = new java.util.HashSet<>();
         ArchBlocks blocks = new ArchBlocks(open);
         for (int cx = -8; cx <= 1; cx++) {
            addterrain.arches.ArchFill.undercut(this.cliffs, this::place, new addterrain.arches.Headland[0], cx * 16, Math.floorDiv(z, 16) * 16, -64, 319, 63, blocks, blocks::top);
         }
         int low = 0, high = 0, tall = 0;
         for (int x = -128; x < 32; x++) {
            int top = blocks.top(x, z);
            if (top < 62 + 14) {
               continue;
            }
            int first = 0;
            for (int y = 60; y <= top; y++) {
               first += blocks.solid(x, y, z) ? 0 : 1;
            }
            if (first == 0) {
               continue;
            }
            tall = Math.max(tall, top - 62);
            low += !blocks.solid(x, 67, z) ? 1 : 0;
            high += !blocks.solid(x, top - 8, z) ? 1 : 0;
            assertTrue(blocks.solid(x, top - 1, z) || !blocks.solid(x, 67, z), "holed at " + x + " " + z);
         }
         if (low >= 3) {
            over++;
            back += low;
            height += tall;
            most = Math.max(most, low);
            assertTrue(high <= low, "wider at the top at " + z + ": " + high + " over " + low);
         }
      }
      System.out.printf("hanging over: %d of %d rows, by %.1f blocks for %.1f high on average, %d at most%n", over, rows, back / over, height / over, most);
      assertTrue(over * 5 >= rows && over * 5 <= rows * 4, "hanging over: " + over + " of " + rows);
      assertTrue(back / height > 0.2 && most <= 19, "worn back by " + back / over + ", at most " + most);
   }

   @Test
   @DisplayName("Where the land over it comes down an overhang runs out: its hollow gets lower and shallower, no wall across its end (world 56, 100016 67 -875)")
   void overhangsRunOut() {
      // land that rises and falls along the shore, from 4 to 50 high
      CoastCliffs.Raw hills = (x, z) -> (float) Math.max(-30.0, Math.min(27.0 + 23.0 * Math.sin(z / 45.0), -0.9 * x));
      int hollowed = 0, walls = 0, rows = 0;
      for (int z0 : this.patchRows(200)) {
         java.util.HashSet<Long> open = new java.util.HashSet<>();
         ArchBlocks blocks = new ArchBlocks(open, hills);
         int cz = Math.floorDiv(z0, 16) * 16;
         for (int cx = -8; cx <= 0; cx++) {
            addterrain.arches.ArchFill.undercut(this.cliffs, (x, y) -> this.cliffs.place(hills, x, y), new addterrain.arches.Headland[0], cx * 16, cz, -64, 319, 63, blocks, blocks::top);
         }
         // how deep it is at heights over the beach, row by row along the shore
         for (int y = 66; y <= 72; y += 3) {
            int before = -1;
            for (int z = cz; z < cz + 16; z++) {
               int deep = 0;
               for (int x = -110; x < 10; x++) {
                  int top = blocks.top(x, z);
                  deep += y < top && blocks.solid(x, top, z) && !blocks.solid(x, y, z) ? 1 : 0;
               }
               hollowed += deep;
               rows += deep > 0 ? 1 : 0;
               walls += before >= 0 && Math.abs(deep - before) >= 4 ? 1 : 0;
               if (before >= 0 && Math.abs(deep - before) >= 4 && walls <= 30) {
                  StringBuilder b = new StringBuilder("jump y " + y + " z " + z + ": " + before + " to " + deep);
                  for (int q = z - 1; q <= z; q++) {
                     b.append(" |");
                     for (int x = -110; x < 10; x++) {
                        int top = blocks.top(x, q);
                        if (y < top && !blocks.solid(x, y, q)) {
                           CoastCliffs.Place p = this.cliffs.place(hills, x, q);
                           b.append(String.format(" %d:%s%d,%.0f/%.1f", x, blocks.solid(x, top, q) ? "" : "x", top - 62, p.edge(), p.under()));
                        }
                     }
                  }
                  System.out.println(b);
               }
               before = deep;
            }
         }
      }
      System.out.printf("overhangs run out: %d rows, %.1f deep, %d walls across%n", rows, hollowed / (double) Math.max(1, rows), walls);
      assertTrue(rows > 800 && hollowed > 4 * rows, "hollowed " + hollowed + " in " + rows);
      assertTrue(walls * 200 < rows, walls + " walls across a hollow's end, in " + rows + " rows");
   }

   @Test
   @DisplayName("Where the face is worn down to a slope, what came off it lies at its foot as a beach (world 56, 105285 138 3669)")
   void beachesUnderSlopes() {
      int slopes = 0, beaches = 0;
      for (int z : this.patchRows(300)) {
         for (int x = -110; x < 20; x++) {
            CoastCliffs.Place p = this.place(x, z);
            if (p != null && p.edge() >= 1.0 && p.edge() < 2.0 && p.sheer() < 0.2) {
               slopes++;
               beaches += this.cliffs.sandy(p, x, z) && this.cut(x, z) > 0.0F ? 1 : 0;
               break;
            }
         }
      }
      System.out.printf("slopes: %d, a beach under %d%n", slopes, beaches);
      assertTrue(slopes > 10 && beaches * 10 >= slopes * 9, beaches + " of " + slopes);
   }

   @Test
   @DisplayName("A beach before the cliffs runs along them and ends in a curve: it does not jut out in a wedge (world 56, 105270 3680)")
   void beachesRunAlong() {
      int rows = 0, jumps = 0, most = 0;
      for (int z0 : this.patchRows(60)) {
         int last = -1;
         for (int z = z0 - 40; z < z0 + 40; z++) {
            int wide = 0;
            boolean before = false;
            for (int x = -110; x < 60; x++) {
               CoastCliffs.Place p = this.place(x, z);
               before |= p != null && p.edge() >= 0.0;
               wide += before && this.cut(x, z) > 0.0F ? 1 : 0;
            }
            if (last >= 0) {
               rows++;
               jumps += Math.abs(wide - last) > 3 ? 1 : 0;
               if (Math.abs(wide - last) > 6) {
                  for (int zz = z - 1; zz <= z; zz++) {
                     StringBuilder line = new StringBuilder("jump at " + zz + ":");
                     for (int x = -90; x < 30; x += 3) {
                        CoastCliffs.Place p = this.place(x, zz);
                        line.append(p == null ? " ." : String.format(" %.1f/%.0f", this.cut(x, zz), p.edge()));
                     }
                     System.out.println(line);
                  }
               }
               most = Math.max(most, Math.abs(wide - last));
            }
            last = wide;
         }
      }
      System.out.printf("beaches: %d rows, %d jumps in how wide they are, at most %d%n", rows, jumps, most);
      assertTrue(jumps * 120 < rows, jumps + " jumps in " + rows);
   }

   @Test
   @DisplayName("Out in the water before the cliffs the floor has no ledge: it nowhere drops two blocks from one to the next (world 58, 108406 -6292)")
   void noLedgeUnderWater() {
      int places = 0, ledges = 0;
      for (int z : this.patchRows(300)) {
         for (int x = -80; x < 40; x++) {
            CoastCliffs.Place p = this.place(x, z), q = this.place(x + 1, z);
            // (heaps of fallen rock lie near the foot)
            if (p == null || q == null || p.edge() < 30.0 || q.edge() < 30.0) {
               continue;
            }
            places++;
            ledges += Math.abs(this.cliffs.floor(p, x, z) - this.cliffs.floor(q, x + 1, z)) > 1.2 ? 1 : 0;
         }
      }
      System.out.printf("floor under water: %d places, %d ledges%n", places, ledges);
      assertTrue(places > 1000 && ledges * 1000 < places, ledges + " ledges at " + places);
   }

   @Test
   @DisplayName("A beach goes on under the water past the line where the land once ended, without a step there (world 58, 108404 -6296)")
   void beachesGoOnUnderWater() {
      int beaches = 0, steps = 0;
      for (int z : this.patchRows(300)) {
         CoastCliffs.Place p = this.place(-1, z);
         if (p == null || p.edge() < 2.0 || p.edge() > 55.0 || this.cliffs.beachy(0, z) < 0.95) {
            continue;
         }
         // (the sea floor off the old shore lies 2.4 deep, as the shelf makes it)
         double land = Math.max(-2.4, this.cut(-1, z)), sea = Math.max(-2.4, this.cliffs.shallows(RAW, 1.0, -2.4, 1, z));
         beaches++;
         steps += Math.abs(Math.min(-0.5, land) - sea) > 0.8 ? 1 : 0;
         if (Math.abs(Math.min(-0.5, land) - sea) > 0.8) {
            System.out.printf("step under water at %d: land %.2f, sea %.2f, floors %.2f %.2f, %s %s%n", z, land, sea, this.cliffs.floor(p, -1, z), this.cliffs.floor(this.place(1, z), 1, z), p, this.place(1, z));
         }
      }
      System.out.printf("beaches past the old shore: %d, with a step %d%n", beaches, steps);
      assertTrue(beaches > 20 && steps == 0, steps + " steps before " + beaches + " beaches");
   }

   @Test
   @DisplayName("Under the water a beach slopes down to the floor of the sea: it never rises again and never ends in a wall (world 59, 109343 -317)")
   void beachesSlopeToTheDeep() {
      // (the sea floor off FreeTerraForged's shores: six deep at once, soon twenty)
      CoastCliffs.Raw steep = (x, z) -> (float) (x > 0 ? Math.max(-22.0, -6.0 - 0.5 * x) : raw(x, z));
      int beaches = 0, walls = 0, rises = 0, told = 0;
      for (int z : this.patchRows(300)) {
         if (this.cliffs.beachy(20, z) < 0.95 || this.cliffs.beachy(70, z) < 0.95 || this.cliffs.place(steep, 1, z) == null) {
            continue;
         }
         beaches++;
         double before = Double.NaN;
         for (int x = 1; x < 130; x++) {
            double h = steep.at(x, z), to = Math.max(h, this.cliffs.shallows(steep, x, h, x, z));
            if (!Double.isNaN(before)) {
               walls += before - to > 1.3 ? 1 : 0;
               rises += to - before > 0.6 ? 1 : 0;
               if ((before - to > 1.3 || to - before > 0.6) && told++ < 8) {
                  System.out.printf("beach under water at %d %d: %.1f to %.1f, %s%n", x, z, before, to, this.cliffs.place(steep, x, z));
               }
            }
            before = to;
         }
      }
      System.out.printf("beaches under water: %d, %d walls, %d rises%n", beaches, walls, rises);
      assertTrue(beaches > 20, "beaches " + beaches);
      assertTrue(walls == 0 && rises <= beaches / 10, walls + " walls and " + rises + " rises before " + beaches + " beaches");
   }

   @Test
   @DisplayName("Cliffs of fifty blocks are rare, most stand ten to thirty high (world 59, 105531 -283)")
   void greatCliffsAreRare() {
      for (double slope : new double[] {0.5, 1.2}) {
         CoastCliffs.Raw land = (x, z) -> (float) Math.max(-30.0, Math.min(110.0, -slope * x));
         java.util.List<Integer> walls = new java.util.ArrayList<>();
         int rows = 0;
         for (int z = 0; z < 120000; z += 97) {
            rows++;
            // the rise within twelve blocks that is steeper than the land was
            double most = 0.0, before = 0.0;
            for (int x = -170; x <= 0; x++) {
               most = Math.max(most, this.cliffs.apply(land.at(x - 12, z), land, x - 12, z) - this.cliffs.apply(land.at(x, z), land, x, z));
            }
            if (most > 12.0 * slope + 4.0) {
               walls.add((int) most);
            }
         }
         java.util.Collections.sort(walls);
         long great = walls.stream().filter(w -> w >= 45).count();
         System.out.printf("cliffs on land of slope %.1f: %d of %d rows, half of them under %d, a tenth over %d, %d of 45 and more%n", slope, walls.size(), rows,
            walls.get(walls.size() / 2), walls.get(walls.size() * 9 / 10), great);
         assertTrue(walls.size() * 10 >= rows && walls.size() * 10 <= rows * (slope < 1.0 ? 5 : 6), walls.size() + " cliffs of " + rows);
         assertTrue(great > 0 && great * 100 <= walls.size() * (slope < 1.0 ? 7 : 8), great + " great ones of " + walls.size());
         assertTrue(walls.get(walls.size() / 2) <= (slope < 1.0 ? 30 : 34), "half of them over " + walls.get(walls.size() / 2));
      }
   }

   @Test
   @DisplayName("A narrow beach lies low: no bank of sand three blocks high and a few wide stands against the wall (world 58, 113190 -2904)")
   void narrowBeachesLieLow() {
      int narrow = 0, high = 0;
      for (int z : this.patchRows(300)) {
         for (int x = -110; x < 20; x++) {
            CoastCliffs.Place p = this.place(x, z);
            if (p != null && p.edge() >= 0.0 && p.edge() < 12.0 && p.worn() < 0.1 && this.cliffs.beachy(x, z) > 0.9 && this.cliffs.wide(x, z) < 8.0) {
               narrow++;
               high += this.cut(x, z) > 2.5F ? 1 : 0;
            }
         }
      }
      System.out.printf("narrow beaches: %d places, %d high%n", narrow, high);
      assertTrue(narrow > 20 && high * 50 < narrow, high + " high of " + narrow);
   }

   @Test
   @DisplayName("A narrow ridge along the shore is not worn through: no slab left hanging with a slit behind it")
   void ridgesStayWhole() {
      CoastCliffs.Raw ridge = (x, z) -> (float) (x > 0 ? Math.max(-30.0, -0.5 * x) : x > -24 ? -1.4 * x : x > -28 ? 33.6 + 5.0 * (x + 24) : Math.min(80.0, 13.6 - 3.0 * (x + 28)));
      int slits = 0, rows = 0, worn = 0;
      for (int z : this.patchRows(200)) {
         rows++;
         java.util.HashSet<Long> open = new java.util.HashSet<>();
         ArchBlocks blocks = new ArchBlocks(open, ridge);
         for (int cx = -6; cx <= 0; cx++) {
            addterrain.arches.ArchFill.undercut(this.cliffs, (x, y) -> this.cliffs.place(ridge, x, y), new addterrain.arches.Headland[0], cx * 16, Math.floorDiv(z, 16) * 16, -64, 319, 63, blocks, blocks::top);
         }
         worn += open.isEmpty() ? 0 : 1;
         boolean stands = false;
         for (int x = 15; x > -90; x--) {
            int high = blocks.top(x, z);
            while (high > 62 && !blocks.solid(x, high, z)) {
               high--;
            }
            // rock well over the beach before a place worn away to its top
            if (stands && blocks.top(x, z) > 70 && high < 68) {
               slits++;
               for (int xx = x - 8; xx < x + 14; xx++) {
                  int f = 0;
                  while (f < 60 && !blocks.solid(xx, 63 + f, z)) {
                     f++;
                  }
                  System.out.printf("  slit row %d: raw %.1f top %d rock from %d, %s%n", xx, ridge.at(xx, z), blocks.top(xx, z), 63 + f, this.cliffs.place(ridge, xx, z));
               }
               System.out.printf("slit at %d %d: %s, top %d, stands to %d%n", x, z, this.cliffs.place(ridge, x, z), blocks.top(x, z), high);
               break;
            }
            stands |= high > 72;
         }
      }
      System.out.printf("ridges: %d rows, %d worn under, %d worn through%n", rows, worn, slits);
      assertEquals(0, slits, "slabs with a slit behind them, of " + rows);
   }

   @Test
   @DisplayName("Nothing is left floating under an overhang, on chunk edges neither, where the real ground stands a block higher than the land's height says (world 53, 109379 79 -4369)")
   void nothingFloats() {
      int worn = 0, floating = 0;
      String first = "";
      for (int z0 : this.patchRows(60)) {
         java.util.HashSet<Long> open = new java.util.HashSet<>();
         int cz = Math.floorDiv(z0, 16) * 16;
         // the real ground: here and there a block over the finished land
         ArchBlocks blocks = new ArchBlocks(open) {
            @Override
            public boolean solid(int x, int y, int z) {
               return y <= this.top(x, z) + (Math.floorMod(x * 31 + z * 17, 3) == 0 ? 1 : 0) && !this.open.contains(this.key(x, y, z));
            }
         };
         addterrain.arches.ArchFill.Sea sea = (x, y) -> this.cliffs.place(RAW, x, y);
         for (int dz = -16; dz <= 16; dz += 16) {
            for (int cx = -8; cx <= 0; cx++) {
               addterrain.arches.ArchFill.undercut(this.cliffs, sea, new addterrain.arches.Headland[0], cx * 16, cz + dz, -64, 319, 63, blocks, blocks::top);
            }
         }
         worn += open.size();
         for (int z = cz; z < cz + 16; z++) {
            for (int x = -110; x < 10; x++) {
               for (int y = 64; y < 64 + 75; y++) {
                  if (blocks.solid(x, y, z) && !blocks.solid(x + 1, y, z) && !blocks.solid(x - 1, y, z) && !blocks.solid(x, y + 1, z) && !blocks.solid(x, y - 1, z)
                     && !blocks.solid(x, y, z + 1) && !blocks.solid(x, y, z - 1)) {
                     floating++;
                     first = first.isEmpty() ? x + " " + y + " " + z : first;
                  }
               }
            }
         }
      }
      System.out.printf("floating: %d blocks, %d worn%n", floating, worn);
      assertTrue(worn > 10000, "worn " + worn);
      assertEquals(0, floating, "blocks left in the air, the first at " + first);
   }

   @Test
   @DisplayName("A cliff's face is bare rock: soil lies on the land over it, not in the face, on its ledges or under its brow")
   void facesAreBare() {
      int bared = 0, showing = 0, onTop = 0;
      for (int z0 : this.patchRows(60)) {
         java.util.HashSet<Long> open = new java.util.HashSet<>(), rock = new java.util.HashSet<>();
         ArchBlocks blocks = new ArchBlocks(open);
         int cz = Math.floorDiv(z0, 16) * 16;
         addterrain.arches.ArchFill.Sea sea = (x, y) -> this.cliffs.place(RAW, x, y);
         // twenty blocks of clay under the land's top, as in world 53
         addterrain.arches.ArchFill.Soil soil = new addterrain.arches.ArchFill.Soil() {
            @Override
            public boolean soil(int x, int y, int z) {
               return y > blocks.top(x, z) - 20 && !rock.contains(blocks.key(x, y, z));
            }

            @Override
            public void bare(int x, int y, int z) {
               rock.add(blocks.key(x, y, z));
            }
         };
         for (int cx = -8; cx <= 0; cx++) {
            addterrain.arches.ArchFill.undercut(this.cliffs, sea, new addterrain.arches.Headland[0], cx * 16, cz, -64, 319, 63, blocks, blocks::top);
         }
         for (int cx = -8; cx <= 0; cx++) {
            bared += addterrain.arches.ArchFill.bare(sea, cx * 16, cz, 63, blocks, soil, blocks::top,
               addterrain.arches.ArchFill.opened(this.cliffs, sea, new addterrain.arches.Headland[0], 319, 63, blocks::top));
         }
         for (int z = cz + 1; z < cz + 15; z++) {
            for (int x = -110; x < 0; x++) {
               CoastCliffs.Place p = this.place(x, z);
               if (p == null || p.under() < 6.0 || p.edge() < -p.under() || p.edge() > 0.0) {
                  continue;
               }
               int top = blocks.top(x, z);
               for (int y = 64; y <= top - 3; y++) {
                  if (blocks.solid(x, y, z) && soil.soil(x, y, z) && (!blocks.solid(x, y - 1, z) || !blocks.solid(x + 1, y, z))) {
                     showing++;
                     System.out.printf("soil showing at %d %d %d, top %d, edge %.1f under %.1f, below %b seaward %b%n", x, y, z, top, p.edge(), p.under(), blocks.solid(x, y - 1, z), blocks.solid(x + 1, y, z));
                     System.out.printf("  tops %d %d %d, %d %d; opened beside %b %b, rock %b, bare again %d%n", blocks.top(x - 1, z), top, blocks.top(x + 1, z), blocks.top(x, z - 1), blocks.top(x, z + 1),
                        open.contains(blocks.key(x + 1, y, z)), open.contains(blocks.key(x, y, z)), rock.contains(blocks.key(x, y, z)), addterrain.arches.ArchFill.bare(sea, Math.floorDiv(x, 16) * 16, cz, 63, blocks, soil, blocks::top,
                           addterrain.arches.ArchFill.opened(this.cliffs, sea, new addterrain.arches.Headland[0], 319, 63, blocks::top)));
                  }
               }
               onTop += blocks.solid(x, top, z) && soil.soil(x, top, z) ? 1 : 0;
            }
         }
      }
      System.out.printf("bare faces: %d made rock, %d of soil left showing, %d tops with soil%n", bared, showing, onTop);
      assertTrue(bared > 500 && onTop > 500, bared + " made rock, " + onTop + " tops");
      // (a loose bit the next chunk took away cannot be seen from here: a block in ten thousand)
      assertTrue(showing * 5000 <= bared, showing + " of soil showing in the face");
   }

   /** The coast's blocks: rock up to the cut land. */
   private class ArchBlocks implements addterrain.arches.ArchFill.Blocks {
      final java.util.Set<Long> open;
      final CoastCliffs.Raw raw;

      ArchBlocks(java.util.Set<Long> open) {
         this(open, RAW);
      }

      ArchBlocks(java.util.Set<Long> open, CoastCliffs.Raw raw) {
         this.open = open;
         this.raw = raw;
      }

      int top(int x, int z) {
         return 62 + Math.round(CoastCliffsTest.this.cliffs.apply(this.raw.at(x, z), this.raw, x, z));
      }

      long key(int x, int y, int z) {
         return ((long) (x + 4096) << 40) ^ ((long) z << 12) ^ (y + 64);
      }

      @Override
      public boolean solid(int x, int y, int z) {
         return y <= this.top(x, z) && !this.open.contains(this.key(x, y, z));
      }

      @Override
      public void fill(int x, int y, int z) {
      }

      @Override
      public void open(int x, int y, int z, boolean underSea) {
         this.open.add(this.key(x, y, z));
      }
   }

   @Test
   @DisplayName("The cliff's edge is where the land stands high enough: cliffs of every height, some walls and some slumped")
   void cliffsOfEveryHeight() {
      int low = 0, middling = 0, tall = 0, walls = 0, slumped = 0;
      for (int z : this.patchRows(300)) {
         int x = 0;
         while (x > -130 && (this.place(x, z) == null || this.place(x, z).edge() > 0.0)) {
            x--;
         }
         double h = raw(x, z);
         low += h < 22 ? 1 : 0;
         middling += h >= 22 && h < 35 ? 1 : 0;
         tall += h >= 35 ? 1 : 0;
         float up = this.cut(x - 5, z);
         walls += up > 0.85 * h ? 1 : 0;
         slumped += up < 0.65 * h ? 1 : 0;
      }
      System.out.printf("cliffs: %d low, %d middling, %d tall (35 and more); %d walls, %d slumped%n", low, middling, tall, walls, slumped);
      assertTrue(low > 60 && middling > 15 && tall > 5, "heights " + low + " " + middling + " " + tall);
      assertTrue(walls > 60 && slumped > 15, walls + " walls, " + slumped + " slumped");
   }

   /** Low rolling country behind a shore, nearly flat in places, as behind world 51's coast at 98130 -2380. */
   static float rolling(double x, double z) {
      double up = x < 0 ? 22.0 * (1.0 - Math.exp(x / 45.0)) : -0.3 * x;
      return (float) (up + (x < 0 ? Math.min(1.0, -x / 40.0) : 0.0) * (2.5 * addterrain.arches.ArchNoise.noise(5L, x / 60.0, z / 60.0, 0.3) + 0.7 * addterrain.arches.ArchNoise.noise(6L, x / 9.0, z / 9.0, 0.3)));
   }

   private static final CoastCliffs.Raw ROLLING = CoastCliffsTest::rolling;

   @Test
   @DisplayName("The sea only cuts in from the shore: no pit in the land behind it")
   void noPitsInland() {
      int w = 260, l = 1600, pits = 0, cut = 0;
      double deepest = 0;
      for (int z0 = 0; z0 < 5 * l; z0 += l) {
         // cells of 2 blocks, x from 200 inland to 60 out
         int nx = w / 2, nz = l / 2;
         float[] raw = new float[nx * nz], now = new float[nx * nz];
         for (int k = 0; k < raw.length; k++) {
            double x = k % nx * 2 - 200, z = z0 + k / nx * 2;
            raw[k] = rolling(x, z);
            now[k] = this.cliffs.apply(raw[k], ROLLING, x, z);
            cut += raw[k] - now[k] > 3.0F && raw[k] > 0.0F ? 1 : 0;
         }
         float[] was = water(raw, nx, nz), is = water(now, nx, nz);
         for (int k = 0; k < raw.length; k++) {
            // (hollows the land had are its own)
            double more = is[k] - was[k];
            deepest = Math.max(deepest, more);
            pits += more > 2.0 ? 1 : 0;
         }
      }
      System.out.printf("pits inland: %d cells of %d cut, water would stand %.1f deep at most%n", pits, cut, deepest);
      assertTrue(cut > 500, "cut " + cut);
      assertEquals(0, pits, "holes in the land, the deepest " + deepest);
   }

   /** How deep water would stand at every cell before it ran off to the sea or out of the box. */
   private static float[] water(float[] h, int nx, int nz) {
      float[] to = new float[h.length];
      java.util.Arrays.fill(to, Float.MAX_VALUE);
      java.util.PriorityQueue<float[]> todo = new java.util.PriorityQueue<>((a, b) -> Float.compare(a[0], b[0]));
      for (int k = 0; k < h.length; k++) {
         int i = k % nx, j = k / nx;
         if (h[k] <= 0.0F || i == 0 || j == 0 || i == nx - 1 || j == nz - 1) {
            to[k] = Math.max(0.0F, h[k]);
            todo.add(new float[] {to[k], k});
         }
      }
      while (!todo.isEmpty()) {
         float[] q = todo.poll();
         int k = (int) q[1], i = k % nx, j = k / nx;
         for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int a = i + d[0], b = j + d[1], n = b * nx + a;
            if (a >= 0 && b >= 0 && a < nx && b < nz && Math.max(q[0], h[n]) < to[n]) {
               to[n] = Math.max(q[0], h[n]);
               todo.add(new float[] {to[n], n});
            }
         }
      }
      for (int k = 0; k < h.length; k++) {
         to[k] -= Math.max(0.0F, h[k]);
      }
      return to;
   }

   @Test
   @DisplayName("Patches cover part of the coast, each a few hundred blocks long; beaches between")
   void patches() {
      int in = 0, n = 0, runs = 0, runLength = 0;
      boolean was = false;
      for (int x = 0; x < 100000; x += 4) {
         boolean now = this.cliffs.patch(x, -3000) > 0.5;
         in += now ? 1 : 0;
         n++;
         if (now && !was) {
            runs++;
         }
         runLength += now ? 4 : 0;
         was = now;
      }
      double share = in / (double) n, mean = runLength / (double) Math.max(1, runs);
      assertTrue(share > 0.2 && share < 0.6, "share of cliff coast " + share);
      assertTrue(mean > 80 && mean < 900, "cliff patches " + mean + " blocks long on average");
   }

   @Test
   @DisplayName("The slider makes more coasts cliffs, or none; at 1 it is as it was")
   void slider() {
      double[] share = new double[4];
      for (int k = 0; k < 4; k++) {
         CoastCliffs c = new CoastCliffs(4413L, k);
         for (int q = 0; q < 4000; q++) {
            double p = c.patch(q * 61.0, q * -23.0);
            share[k] += p / 4000.0;
            assertTrue(k != 1 || p == this.cliffs.patch(q * 61.0, q * -23.0));
         }
      }
      System.out.printf("cliff coasts by the slider: %.2f %.2f %.2f %.2f%n", share[0], share[1], share[2], share[3]);
      assertTrue(share[0] == 0.0 && share[2] > 1.25 * share[1] && share[3] > 1.15 * share[2], "the slider does too little");
   }

   @Test
   @DisplayName("Where a stretch of cliffs ends the beach under the water runs out, it does not stop along a line (world 70, 104523 -920: eleven blocks sheer)")
   void noLineInTheSea() {
      int n = 0, steps = 0;
      double most = 0.0;
      for (int x : new int[] {5, 9, 14, 20}) {
         double before = Double.NaN;
         for (int z = 0; z < 60000; z++) {
            double h = raw(x, z), to = Math.max(h, this.cliffs.shallows(RAW, x, h, x, z));
            if (!Double.isNaN(before)) {
               n++;
               steps += Math.abs(to - before) > 1.5 ? 1 : 0;
               most = Math.max(most, Math.abs(to - before));
            }
            before = to;
         }
      }
      System.out.printf("beaches under the water along the coast: %d steps of %d, the greatest %.1f%n", steps, n, most);
      assertTrue(steps * 20000 < n && most < 2.5, steps + " steps, the greatest " + most);
   }
}
