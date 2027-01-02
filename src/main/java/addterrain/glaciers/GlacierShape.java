package addterrain.glaciers;

import static addterrain.glaciers.GlacierMath.*;

/**
 * How a glacier's ice ends (the fork's GlacierForm, on this mod's glaciers): at its lake the front comes apart in towers leaning at
 * odd heights, stands a few blocks over the water at a low brow over its cave and goes up from there in a long broken slope (no
 * wall as high as the ice is thick); along the lake's sides it has drawn back from the water behind a shore; down the valley past
 * the lake there is none. Without a lake it thins out on the land to a ragged edge. Its sides run out thin wherever they end.
 */
final class GlacierShape {
   private GlacierShape() {
   }

   /**
    * The ice's surface at a column (y, not yet in blocks) over ground at y rock, or Glacier.NO_ICE where it has none. out[0], out[1],
    * out[3]: along, side, how far its valley holds it.
    */
   static float top(Glacier g, Glacier.Laid l, int x, int z, float rock, float[] out) {
      float s = g.smoothAt(x, z, out);
      if (Float.isNaN(s) || s <= Glacier.NO_ICE + 1.0F) {
         return Glacier.NO_ICE;
      }
      float along = out[0], side = out[1], reach = out[3];
      // below the snow line the melting leaves it uneven, and its edge more so
      float bare = clamp01((g.snowLine + 10.0F - s) / 60.0F);
      boolean lake = l.lake != Glacier.NONE && l.px != null;
      if (lake) {
         float lakeY = l.lakeTop;
         float front = front(g, l, x, z);
         if (front > 0.0F && s > lakeY + 6.0F) {
            // at its end it comes apart: towers of ice leaning apart at all heights, with clefts down between them
            float[] block = new float[2];
            float bx = x + (facet(x / 8.0F, z / 8.0F, g.seed + 114) - 0.5F) * 4.0F, bz = z + (facet(x / 8.0F, z / 8.0F, g.seed + 115) - 0.5F) * 4.0F;
            blocks(bx / 13.0F, bz / 13.0F, g.seed + 116, block);
            float high = s - lakeY, torn = front * front;
            float down = block[1] * block[1] * 0.62F * high;
            if (block[0] * 13.0F < 1.1F + 0.9F * facet(x / 19.0F, z / 19.0F, g.seed + 117)) {
               down = Math.max(down, 0.72F * high * facet(x / 29.0F, z / 29.0F, g.seed + 118));
            }
            // each tower slopes its own way
            down += (block[1] - 0.5F) * 0.5F * ((x * 7 + z * 3 & 15) / 15.0F);
            s -= Math.min(high - 5.0F, down) * torn;
         }
         s = drawnBack(g, l, x, z, front, s);
         if (s <= Glacier.NO_ICE) {
            return Glacier.NO_ICE;
         }
         s = thinned(g, l, x, z, s, rock);
         // its water gathers where it ends lowest: no ice goes on past the lake down the valley, on either side
         s = Math.min(s, rock + upValley(g, l, x, z));
         s = reaches(g, l, x, z, s, rock);
      } else {
         // no lake: it thins out on the land towards its snout, to an edge that wanders in and out
         float back = g.length - along + 18.0F * (facet(side / 23.0F, 0.5F, g.seed + 140) - 0.5F) + 6.0F * (facet(x / 6.0F, z / 6.0F, g.seed + 141) - 0.5F);
         float rough = facet(x / 13.0F, z / 13.0F, g.seed + 138);
         float least = back < 0.0F ? rock + 2.0F * back : rock + 1.6F + 1.5F * rough + 0.16F * back + 0.004F * back * back;
         s = Math.min(s, least);
      }
      // its sides run out thin, as real ice does: never a wall standing on gentle ground
      if (s > rock) {
         float edge = reach - Math.abs(side) + 6.0F * (noise(x / 23.0F, z / 23.0F, g.seed + 162) - 0.5F);
         s = Math.min(s, rock + (s - rock) * (0.15F + 0.85F * smooth(edge / 24.0F)));
      }
      // in facets, not in waves: ice breaks along straight faces (smooth: it flows; only below the snow line is it a little uneven)
      return s + (noise(x / 31.0F, z / 31.0F, g.seed + 31) - 0.5F) * 1.6F
         + bare * ((noise(x / 19.0F, z / 19.0F, g.seed + 32) - 0.5F) * 2.2F + (facet(x / 7.0F, z / 7.0F, g.seed + 33) - 0.5F) * 0.8F);
   }

   /** 0 at the snow line and above it, 1 at the glacier's mouth. */
   static float low(Glacier g, Glacier.Laid l, float s) {
      return clamp01((g.snowLine - s) / Math.max(30.0F, g.snowLine - l.lakeTop - 25.0F));
   }

   /** 1 at the lake the glacier ends in, 0 from some 150 blocks off it. */
   static float front(Glacier g, Glacier.Laid l, int x, int z) {
      if (l.lake == Glacier.NONE || l.px == null) {
         return 0.0F;
      }
      int last = Math.min(l.px.length - 1, l.mouth + Math.round(0.75F * (l.lakeEnd - l.mouth)));
      float best = 1.0E9F;
      for (int i = l.mouth; i <= last; i += 2) {
         float d = (x - l.px[i]) * (x - l.px[i]) + (z - l.pz[i]) * (z - l.pz[i]);
         if (d > 60000.0F) {
            return 0.0F;
         }
         best = Math.min(best, d);
      }
      return clamp01((150.0F - (float) Math.sqrt(best)) / 110.0F);
   }

   /** How far the ice hangs out over the water at this part of the front, 0 to 1. */
   static float hang(Glacier g, int x, int z) {
      return clamp01((facet(x / 12.0F, z / 12.0F, g.seed + 111) - 0.38F) / 0.4F);
   }

   /** Ice that has broken off the front and floats: how many blocks stand out of the water, 0 for none. */
   static int berg(Glacier g, int x, int z, float front) {
      float[] block = new float[2];
      blocks(x / 11.0F, z / 11.0F, g.seed + 112, block);
      if (block[1] > 0.05F * front || block[0] * 11.0F < 1.5F + 3.0F * hash((int) (block[1] * 1.0E6F), 3, g.seed)) {
         return 0;
      }
      return Math.max(0, 1 + (int) (1.8F * hash((int) (block[1] * 1.0E6F), 5, g.seed) + 1.3F * (facet(x / 3.0F, z / 3.0F, g.seed + 113) - 0.5F)));
   }

   /** 0 at the cave, where the ice stands in the lake, to 1 along the lake's sides, where it has drawn back. */
   static float aside(Glacier g, Glacier.Laid l, int x, int z) {
      if (l.px == null) {
         return 1.0F;
      }
      float best = 1.0E9F;
      for (int k = Math.max(0, l.mouth - 40); k <= l.mouth; k++) {
         best = Math.min(best, (x - l.px[k]) * (x - l.px[k]) + (z - l.pz[k]) * (z - l.pz[k]));
      }
      return smooth(((float) Math.sqrt(best) - 20.0F) / 16.0F);
   }

   /** How wide the open shore is between the lake and the ice: a few blocks to some fifteen, in places none. */
   static float beach(Glacier g, int x, int z, float aside) {
      return clamp01((aside - 0.35F) / 0.5F) * (clamp01((noise(x / 34.0F, z / 34.0F, g.seed + 131) - 0.22F) / 0.5F) * 14.0F
         + (facet(x / 7.0F, z / 7.0F, g.seed + 132) - 0.5F) * 4.0F);
   }

   /** How far a point lies outside the lake's edge, below 0 in it (a great way where there is no lake). */
   static float offLake(Glacier g, Glacier.Laid l, int x, int z) {
      if (l.lake == Glacier.NONE || l.px == null || g.lx == null) {
         return 1.0E6F;
      }
      float best = Float.MAX_VALUE;
      for (int k = l.shore; k < l.lakeEnd; k++) {
         float dx = l.px[k + 1] - l.px[k], dz = l.pz[k + 1] - l.pz[k];
         float t = clamp01(((x - l.px[k]) * dx + (z - l.pz[k]) * dz) / (dx * dx + dz * dz + 1.0E-6F));
         float ex = x - l.px[k] - dx * t, ez = z - l.pz[k] - dz * t;
         float d = (float) Math.sqrt(ex * ex + ez * ez);
         if (d - 60.0F > best) {
            continue;
         }
         int a = Math.min(g.lh.length - 1, k - l.shore), b = Math.min(g.lh.length - 1, a + 1);
         float half = lerp(g.lakeHalf(x, z, a), g.lakeHalf(x, z, b), t);
         best = Math.min(best, d - half);
      }
      return best;
   }

   /** Whether a point lies in the lake or within so many blocks of it. */
   static boolean inLake(Glacier g, Glacier.Laid l, int x, int z, float more) {
      return offLake(g, l, x, z) < more;
   }

   /**
    * The ice thins out towards its end: from some ten blocks over the lake it goes up in a long slope, no cliff as high as the
    * glacier is thick. Over higher rock it keeps a thickness that grows with the way from the lake.
    */
   static float thinned(Glacier g, Glacier.Laid l, int x, int z, float s, float rock) {
      float lakeY = l.lakeTop;
      float mx = x - l.px[l.mouth], mz = z - l.pz[l.mouth];
      if (s <= lakeY || mx * mx + mz * mz > 420.0F * 420.0F) {
         return s;
      }
      float back = Math.max(0.0F, offLake(g, l, x, z)), rough = facet(x / 13.0F, z / 13.0F, g.seed + 138);
      // (a low brow over the cave, and beside it hardly more than a step up from the water)
      float cave = 1.0E6F;
      for (int k = Math.max(0, l.mouth - 14); k <= Math.min(l.px.length - 1, l.mouth + 4); k++) {
         cave = Math.min(cave, (x - l.px[k]) * (x - l.px[k]) + (z - l.pz[k]) * (z - l.pz[k]));
      }
      float end = lakeY + 2.2F + 3.0F * rough + 5.0F * (float) Math.exp(-cave / 110.0F)
         + back * (0.32F + 0.25F * lerp(facet(x / 27.0F, z / 27.0F, g.seed + 139), 0.5F, clamp01(back / 60.0F))) + 0.0035F * back * back;
      float least = rock + 2.7F + 1.5F * rough + 0.16F * back + 0.004F * back * back;
      return Math.min(s, Math.max(end, least));
   }

   /** Along the lake's sides the ice has drawn back from the water and comes down to its shore in a broken slope. */
   static float drawnBack(Glacier g, Glacier.Laid l, int x, int z, float front, float s) {
      if (front > 0.0F) {
         float aside = aside(g, l, x, z);
         if (aside > 0.35F) {
            float out = offLake(g, l, x, z) - beach(g, x, z, aside);
            if (out <= 0.0F) {
               return Glacier.NO_ICE;
            }
            float slope = 0.55F + 1.5F * lerp(facet(x / 21.0F, z / 21.0F, g.seed + 136), 0.5F, clamp01(out / 50.0F));
            float most = l.lakeTop + 1.5F + out * slope + 0.02F * out * out + (facet(x / 6.0F, z / 6.0F, g.seed + 137) - 0.5F) * 4.0F * clamp01(out / 6.0F);
            s -= Math.max(0.0F, s - most) * smooth((aside - 0.35F) / 0.4F);
         }
      }
      return s;
   }

   /** How thick (blocks) the ice round a lake may be by how far up the valley from it a place lies: nothing past it. */
   static float upValley(Glacier g, Glacier.Laid l, int x, int z) {
      int from = Math.max(0, l.mouth - 14), to = Math.min(l.px.length - 1, l.mouth + Math.max(6, Math.round((l.lakeEnd - l.mouth) / 1.6F)));
      float dx = l.px[to] - l.px[from], dz = l.pz[to] - l.pz[from], len = (float) Math.sqrt(dx * dx + dz * dz) + 1.0E-3F;
      float ox = x - l.px[l.mouth], oz = z - l.pz[l.mouth];
      float past = (ox * dx + oz * dz) / len, side = Math.abs(oz * dx - ox * dz) / len;
      // (its end is round: the further from its middle the further back)
      past += Math.min(90.0F, side * side / 260.0F);
      past += 34.0F * (noise(x / 47.0F, z / 47.0F, g.seed + 176) - 0.5F) + 14.0F * (noise(x / 16.0F, z / 16.0F, g.seed + 177) - 0.5F);
      float back = -past - 4.0F;
      float away = Math.max(0.0F, side - 130.0F) + Math.max(0.0F, past - 110.0F);
      // (and no longer its business by and by, not all at once in a straight wall across the glacier)
      float gone = smooth((away - 125.0F) / 115.0F);
      return back > 160.0F || away > 240.0F ? 1.0E6F
         : Math.max(0.0F, 1.2F + 0.26F * back + 0.0035F * back * Math.abs(back) + 0.45F * away + 0.004F * away * away) + 190.0F * gone;
   }

   /** And where it comes down to its lake it reaches it: along its tunnel the ice lies on down to the water. */
   static float reaches(Glacier g, Glacier.Laid l, int x, int z, float s, float rock) {
      float mx = x - l.px[l.mouth], mz = z - l.pz[l.mouth];
      if (mx * mx + mz * mz >= 260.0F * 260.0F) {
         return s;
      }
      float closest = 1.0E9F;
      int at = l.mouth;
      for (int k = Math.max(0, l.mouth - 60); k <= l.mouth; k++) {
         float d = (x - l.px[k]) * (x - l.px[k]) + (z - l.pz[k]) * (z - l.pz[k]);
         if (d < closest) {
            closest = d;
            at = k;
         }
      }
      float back = (l.mouth - at) * Glacier.STEP, far = 1.0F - smooth((back - 110.0F) / 120.0F);
      if (far > 0.0F && offLake(g, l, x, z) > -2.0F) {
         float broad = (13.0F + 0.42F * Math.min(110.0F, back)) * (0.65F + 0.8F * noise(x / 37.0F, z / 37.0F, g.seed + 151))
            + 7.0F * (facet(x / 11.0F, z / 11.0F, g.seed + 152) - 0.5F);
         float over = (3.4F + 2.0F * facet(x / 13.0F, z / 13.0F, g.seed + 138) + 0.11F * back) * (1.0F - closest / (broad * broad)) * far;
         // (only where it lies already: not laid over the slopes round the lake)
         if (over > 0.0F && s > rock - 4.0F) {
            s = Math.max(s, rock + over);
         }
         if (closest < 15.0F * 15.0F && back > 4.0F) {
            s = Math.max(s, Math.min(l.level[at] + 9.0F * far * (1.0F - closest / (15.0F * 15.0F)), rock + 14.0F));
         }
      }
      return s;
   }

   /**
    * The rock under the ice worn down along the water inside and on it (carving only): round the tunnels to their streams' beds and
    * rising to the sides, so they run through ice and no rib of rock stands in them; under a stream over the ice no rock stands up in
    * its bed. Also finds the column's stream. Returns the new ground.
    */
   static int worn(Glacier g, Glacier.Laid l, int x, int z, float s, int ground, Glacier.Column out) {
      float[] wr = {1.0E9F, 1.0E9F};
      wear(wr, l.px, l.pz, l.level, l.mouth, l.shore, x, z);
      wear(wr, l.bx, l.bz, l.bl, l.bx.length - 1, 1 << 20, x, z);
      for (int k = 0; k < l.fx.length; k++) {
         wear(wr, l.fx[k], l.fz[k], l.fl[k], l.fx[k].length - 1, 1 << 20, x, z);
      }
      float rock = ground;
      float worn = wr[0], rise = wr[1];
      if (worn < 1.0E8F && s > worn) {
         float beside = Math.max(0.0F, rise - 5.0F);
         float most = s + rise + 0.08F * beside * beside + 70.0F * (1.0F - smooth((s - worn) / 14.0F));
         rock = Math.min(Math.min(rock, most), worn);
      }
      float[] stream = s - ground > 3.0F ? GlacierStreams.stream(g, l, x, z) : null;
      out.stream = stream;
      if (stream != null && stream[0] < 30.0F && s > stream[1]) {
         float beside = Math.max(0.0F, stream[0] - 4.0F);
         rock = Math.min(rock, s + 1.5F * beside + 0.09F * beside * beside);
         if (stream[0] < 5.0F && rock > stream[1] - 4.0F) {
            rock = stream[1] - 4.0F;
         }
      }
      return Math.min(ground, (int) Math.floor(rock));
   }

   /** The height the rock is worn down to round a line of water (its bed for a few blocks, then rising), and how far up from that. */
   static void wear(float[] out, float[] px, float[] pz, float[] level, int to, int shore, int x, int z) {
      int reach = 46;
      for (int k = 0; k <= Math.min(to, px.length - 1); k++) {
         float dx = x - px[k], dz = z - pz[k];
         if (Math.abs(dx) > reach || Math.abs(dz) > reach) {
            continue;
         }
         float d = (float) Math.sqrt(dx * dx + dz * dz);
         if (d <= reach) {
            float o = Math.max(0.0F, d - 7.0F - 2.0F * smooth((k - (shore - 24)) / 20.0F));
            float up = 0.35F * o + 0.022F * o * o;
            // (two under the stream: its tunnel's floor is ice, laid on the worn rock)
            out[0] = Math.min(out[0], level[k] - 2.0F + up);
            out[1] = Math.min(out[1], up);
         }
      }
   }
}
