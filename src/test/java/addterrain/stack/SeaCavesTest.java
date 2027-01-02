package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.arches.SeaCave;
import addterrain.arches.SeaCaves;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Sea caves in the faces of the cliff coasts. */
class SeaCavesTest {
   private final CoastCliffs cliffs = new CoastCliffs(4413L);

   private static float raw(double x, double z) {
      return (float) Math.max(-30.0, Math.min(60.0, -0.8 * x));
   }

   private static final CoastCliffs.Raw RAW = SeaCavesTest::raw;

   private float land(double x, double z) {
      return this.cliffs.apply(raw(x, z), RAW, x, z);
   }

   @Test
   @DisplayName("Some cliffs have sea caves, not all: open to the sea, deep into the rock, land whole over them, of many sizes")
   void cavesInTheCliffs() {
      SeaCaves caves = new SeaCaves(9L, 62, this.cliffs, (x, z) -> this.cliffs.place(RAW, x, z), this::land, (x, z) -> false);
      int count = 0, squares = 0, holed = 0, shut = 0, blocks = 0;
      double narrow = 99.0, broad = 0.0, high = 0.0;
      for (int gz = 0; gz < 260; gz++) {
         squares++;
         for (int gx = -1; gx <= 0; gx++) {
            for (SeaCave c : caves.square(gx, gz)) {
               count++;
               narrow = Math.min(narrow, 2 * c.half);
               broad = Math.max(broad, 2 * c.half);
               high = Math.max(high, c.tall);
               int[] mouth = c.at(1.0);
               shut += c.open(mouth[0], mouth[1], (x, z) -> 62 + Math.round(this.land(x, z))) == null ? 1 : 0;
               for (int z = c.minZ; z <= c.maxZ; z++) {
                  for (int x = c.minX; x <= c.maxX; x++) {
                     int top = 62 + Math.round(this.land(x, z));
                     int[] o = c.open(x, z, (a, b) -> 62 + Math.round(this.land(a, b)));
                     if (o != null) {
                        blocks += Math.max(0, Math.min(top, o[1]) - o[0]);
                        // land over it well behind the cliff's edge stays
                        CoastCliffs.Place p = this.cliffs.place(RAW, x, z);
                        holed += p != null && p.edge() < -8.0 && o[1] >= top - 2 ? 1 : 0;
                        if (p != null && p.edge() < -8.0 && o[1] >= top - 2) {
                           System.out.println("cave holed: " + c.kind + " of " + Math.round(c.depth) + " deep, " + Math.round(Math.hypot(x - c.ox, z - c.oz)) + " from its mouth, open " + o[0] + "-" + o[1] + " top " + top + ", edge " + p.edge());
                        }
                     }
                  }
               }
            }
         }
      }
      System.out.printf("sea caves: %d in %d squares, %.0f to %.0f wide, up to %.0f high, %d blocks each; %d shut, %d columns holed%n", count, squares, narrow, broad, high,
         blocks / Math.max(1, count), shut, holed);
      assertTrue(count > 15 && count < squares, count + " caves");
      assertTrue(narrow < 6.0 && broad > 14.0 && high > 14.0, "sizes");
      assertEquals(0, shut, "caves with no mouth");
      assertEquals(0, holed, "holes in the land over them");
      assertTrue(blocks / count > 300, "small: " + blocks / count);
   }

   @Test
   @DisplayName("No other cave runs into one the sea has worn: the rock round it is kept whole (world 59, 104835 64 -732: its water stood in the air)")
   void rockRoundThem() {
      SeaCaves caves = new SeaCaves(9L, 62, this.cliffs, (x, z) -> this.cliffs.place(RAW, x, z), this::land, (x, z) -> false);
      addterrain.arches.ArchFill.Ground ground = (x, z) -> 62 + Math.round(this.land(x, z));
      int blocks = 0, bare = 0;
      for (int gz = 0; gz < 60; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SeaCave c : caves.square(gx, gz)) {
               java.util.Map<Long, int[][]> kept = new java.util.HashMap<>();
               for (int z = c.minZ; z <= c.maxZ; z++) {
                  for (int x = c.minX; x <= c.maxX; x++) {
                     int[] o = c.open(x, z, ground);
                     if (o == null) {
                        continue;
                     }
                     for (int k = 0; k < 5; k++) {
                        int qx = x + (k == 0 ? 3 : k == 1 ? -3 : 0), qz = z + (k == 2 ? 3 : k == 3 ? -3 : 0), cx = qx >> 4, cz = qz >> 4;
                        int[][] s = kept.computeIfAbsent(Keys.of(cx, cz), q -> addterrain.arches.ArchFill.round(addterrain.arches.ArchFill.sealed(cx * 16, cz * 16, ground),
                           caves.near(cx * 16 - 6, cz * 16 - 6, cx * 16 + 21, cz * 16 + 21), cx * 16, cz * 16));
                        int i = (qz & 15) * 16 + (qx & 15);
                        for (int y = o[0] - 3; y <= Math.min(o[1] + 3, ground.top(qx, qz)); y++) {
                           blocks++;
                           bare += y < s[0][i] || y > s[1][i] ? 1 : 0;
                        }
                     }
                  }
               }
            }
         }
      }
      System.out.printf("rock round sea caves: %d blocks, %d not kept%n", blocks, bare);
      assertTrue(blocks > 10000);
      assertEquals(0, bare, "blocks another cave may open");
   }

   @Test
   @DisplayName("No curtain of columns hangs before a cave: over its mouth thick rock or none (world 56, 102992 86 3467)")
   void noCurtain() {
      // a face in ledges and ribs, as FreeTerraForged's erosion leaves it: from block to block up to ten higher or lower
      addterrain.arches.ArchFill.Ground ribbed = (x, z) -> 62 + Math.round(this.land(x, z) + (this.land(x, z) < 6.0F ? 0.0F : 5.0F * (float) addterrain.arches.ArchNoise.noise(5L, x / 2.3, z / 2.3, 0.4)));
      int columns = 0, thin = 0, told = 0;
      SeaCaves caves = new SeaCaves(9L, 62, this.cliffs, (x, z) -> this.cliffs.place(RAW, x, z), this::land, (x, z) -> false);
      for (int gz = 0; gz < 200; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SeaCave c : caves.square(gx, gz)) {
               for (int z = c.minZ; z <= c.maxZ; z++) {
                  for (int x = c.minX; x <= c.maxX; x++) {
                     int[] o = c.open(x, z, ribbed);
                     int top = ribbed.top(x, z);
                     if (o != null && top > o[0]) {
                        columns++;
                        thin += o[1] < top && top - o[1] < 4 ? 1 : 0;
                        if (o[1] < top) {
                           // rock over it, open again three blocks farther in: a skin hanging before the cave
                           int[] d = c.at(3.0), e = c.at(0.0);
                           int mid = (o[1] + 1 + top) / 2, qx = x + d[0] - e[0], qz = z + d[1] - e[1];
                           boolean skin = c.in(qx, mid, qz, ribbed) && mid <= ribbed.top(qx, qz);
                           thin += skin ? 1 : 0;
                           if (skin && told++ < 6) {
                              System.out.println("skin: " + c.kind + " u " + Math.round((x - c.ox) * (d[0] - e[0]) / 3.0 + (z - c.oz) * (d[1] - e[1]) / 3.0) + " open " + o[0] + "-" + o[1] + " top " + top + ", in there " + java.util.Arrays.toString(c.open(qx, qz, ribbed)) + " top " + ribbed.top(qx, qz));
                           }
                        }
                     }
                  }
               }
            }
         }
      }
      System.out.printf("cave mouths: %d columns, %d with thin rock over them%n", columns, thin);
      assertTrue(columns > 1000);
      assertTrue(thin * 5000 < columns, thin + "thin bits hanging over a mouth, of " + columns);
   }

   @Test
   @DisplayName("Of every shape and size: low broad slots, tall leaning cracks, ragged holes, small ones and great halls")
   void everyShape() {
      SeaCaves caves = new SeaCaves(9L, 62, this.cliffs, (x, z) -> this.cliffs.place(RAW, x, z), this::land, (x, z) -> false);
      java.util.EnumMap<SeaCave.Kind, Integer> kinds = new java.util.EnumMap<>(SeaCave.Kind.class);
      int flat = 0, slim = 0, small = 0, great = 0, uneven = 0, all = 0;
      for (int gz = 0; gz < 900; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SeaCave c : caves.square(gx, gz)) {
               all++;
               kinds.merge(c.kind, 1, Integer::sum);
               // its mouth, block by block across
               java.util.List<Integer> high = new java.util.ArrayList<>();
               for (double v = -c.half - 4; v <= c.half + 4; v++) {
                  int[] p = c.at(4.0, v), o = c.open(p[0], p[1], (x, z) -> 300);
                  if (o != null) {
                     high.add(o[1] - o[0]);
                  }
               }
               int wide = high.size(), tall = high.stream().mapToInt(i -> i).max().orElse(0);
               flat += wide >= 2.5 * tall && tall <= 8 ? 1 : 0;
               slim += tall >= 2.0 * wide ? 1 : 0;
               small += tall <= 7 && wide <= 12 ? 1 : 0;
               great += tall >= 18 && wide >= 16 ? 1 : 0;
               // both halves of a perfect arch are the same
               double off = 0;
               for (int k = 0; k < wide / 2; k++) {
                  off += Math.abs(high.get(k) - high.get(wide - 1 - k));
               }
               uneven += wide >= 4 && off / (wide / 2) > 0.12 * tall ? 1 : 0;
            }
         }
      }
      System.out.printf("caves: %d, %s; %d low and broad, %d slim, %d small, %d great, %d uneven%n", all, kinds, flat, slim, small, great, uneven);
      assertEquals(SeaCave.Kind.values().length, kinds.size(), kinds.toString());
      // (great halls are the fewest, and none is taller for climbing)
      for (int n : new int[] {flat, slim, small, 2 * great}) {
         assertTrue(n * 25 >= all, "of " + all + ": " + flat + " low and broad, " + slim + " slim, " + small + " small, " + great + " great");
      }
      assertTrue(uneven * 10 >= all * 6, uneven + " uneven of " + all);
   }

   @Test
   @DisplayName("Many mouths are low and wide, about 3 high and 10 wide over the water (the user, world 69), some of them in low cliffs")
   void lowAndWide() {
      SeaCaves caves = new SeaCaves(9L, 62, this.cliffs, (x, z) -> this.cliffs.place(RAW, x, z), this::land, (x, z) -> false);
      int all = 0, low = 0, inLow = 0;
      for (int gz = 0; gz < 900; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SeaCave c : caves.square(gx, gz)) {
               all++;
               int wide = 0, tall = 0;
               for (double v = -c.half - 4; v <= c.half + 4; v++) {
                  int[] p = c.at(2.0, v), o = c.open(p[0], p[1], (x, z) -> 300);
                  // (over the water, whose top block is 62)
                  int over = o == null ? 0 : o[1] - Math.max(o[0], 63) + 1;
                  wide += over > 0 ? 1 : 0;
                  tall = Math.max(tall, over);
               }
               if (tall >= 2 && tall <= 5 && wide >= 7 && wide <= 20) {
                  low++;
               }
            }
         }
      }
      // a coast whose land stands 17 high only
      CoastCliffs.Raw flat = (x, z) -> Math.min(17.0F, raw(x, z));
      SeaCaves others = new SeaCaves(9L, 62, this.cliffs, (x, z) -> this.cliffs.place(flat, x, z), (x, z) -> this.cliffs.apply(flat.at(x, z), flat, x, z), (x, z) -> false);
      for (int gz = 0; gz < 400; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            inLow += others.square(gx, gz).length;
         }
      }
      System.out.printf("caves: %d, low and wide over the water %d, %d of them in low cliffs%n", all, low, inLow);
      assertTrue(low * 5 > all, low + " of " + all);
      assertTrue(inLow > 5, "in low cliffs " + inLow);
   }

   private static double heading(SeaCave c, double from, double to) {
      int[] a = c.at(from * c.depth), b = c.at(to * c.depth);
      return Math.toDegrees(Math.atan2(b[1] - a[1], b[0] - a[0]));
   }

   @Test
   @DisplayName("No straight cuts only: some turn, some climb or sink, some begin as a slit one or two blocks high; every one is open all the way in")
   void bentAndSquashed() {
      SeaCaves caves = new SeaCaves(9L, 62, this.cliffs, (x, z) -> this.cliffs.place(RAW, x, z), this::land, (x, z) -> false);
      int all = 0, turned = 0, sharp = 0, climbing = 0, sinking = 0, slits = 0, rooms = 0, broken = 0, highest = 0;
      for (int gz = 0; gz < 900; gz++) {
         for (int gx = -1; gx <= 0; gx++) {
            for (SeaCave c : caves.square(gx, gz)) {
               all++;
               double turn = Math.abs(heading(c, 0.05, 0.3) - heading(c, 0.7, 0.95)) % 360.0;
               turn = Math.min(turn, 360.0 - turn);
               turned += c.depth >= 14.0 && turn > 25.0 ? 1 : 0;
               sharp += c.depth >= 14.0 && turn > 50.0 ? 1 : 0;
               int first = Integer.MIN_VALUE, last = 0;
               int[] before = null;
               boolean whole = true;
               for (double u = 1.0; u < 0.85 * c.depth; u += 1.0) {
                  int[] p = c.at(u), o = c.open(p[0], p[1], (x, z) -> 300);
                  whole &= o != null && (before == null || Math.min(o[1], before[1]) > Math.max(o[0], before[0]));
                  before = o == null ? before : o;
                  if (o != null) {
                     first = first == Integer.MIN_VALUE ? o[0] : first;
                     last = o[0];
                  }
               }
               broken += whole ? 0 : 1;
               if (!whole && broken < 6) {
                  System.out.println("cave shut: " + c);
                  for (double u = 1.0; u < 0.85 * c.depth; u += 1.0) {
                     int[] p = c.at(u), o = c.open(p[0], p[1], (x, z) -> 300);
                     System.out.print("cave " + (int) u + ":" + (o == null ? "-" : o[0] + ".." + o[1]) + " ");
                  }
                  System.out.println();
               }
               climbing += last - first >= 2 ? 1 : 0;
               highest = Math.max(highest, last - first);
               sinking += last - first <= -2 ? 1 : 0;
               // what stands open of its mouth over the water
               int high = 0, wide = 0, behind = 0;
               for (double v = -c.half - 4; v <= c.half + 4; v++) {
                  int[] p = c.at(1.0, v), o = c.open(p[0], p[1], (x, z) -> 300);
                  if (o != null && o[1] > 62) {
                     wide++;
                     high = Math.max(high, o[1] - Math.max(62, o[0]));
                  }
               }
               for (double u = 1.0; u < 0.8 * c.depth; u++) {
                  int[] p = c.at(u), o = c.open(p[0], p[1], (x, z) -> 300);
                  behind = o == null ? behind : Math.max(behind, o[1] - o[0]);
               }
               boolean slit = high >= 1 && high <= 2 && wide >= 4;
               slits += slit ? 1 : 0;
               rooms += slit && behind >= 5 ? 1 : 0;
            }
         }
      }
      System.out.printf("caves bent: %d, %d turn (%d sharply), %d climb, %d sink, %d slits (%d with a room behind), %d not open all the way%n", all, turned, sharp, climbing, sinking, slits, rooms, broken);
      assertEquals(0, broken, "shut on the way in");
      assertTrue(turned * 100 >= all * 30, turned + " turn, of " + all);
      assertTrue(sharp * 100 >= all * 8, sharp + " turn sharply, of " + all);
      assertTrue(climbing * 100 >= all * 15, climbing + " climb, of " + all);
      // (the sea wears them at its own level: world 67, 101798 66 21603 went up 14)
      assertTrue(highest <= 8, "one climbs " + highest);
      assertTrue(sinking * 100 >= all * 4, sinking + " sink, of " + all);
      assertTrue(slits * 100 >= all * 7 && rooms * 100 >= all * 2, slits + " slits, " + rooms + " with a room, of " + all);
   }
}
