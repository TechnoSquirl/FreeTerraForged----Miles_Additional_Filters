package addterrain.glaciers;

import static addterrain.glaciers.GlacierMath.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What the blocks of one column become (after the noise filled the chunk), as the fork's glaciers made them: the ground carved down
 * to its new top, the lake's and the river's water, and the ice. The ice: snow on top above the snow line and in patches below it,
 * in layers of white, pale and blue as the years laid it; crevasses across the flow where it bends over steeper ground, sheer and
 * jagged, closing to a point at both ends, and ice falls of broken blocks where it is steepest; fissures down to the bed all over it,
 * many under a lid of powder snow; old cracks healed into thin blue lines; low blue bumps; streams in channels of blue ice; the
 * tunnel its meltwater has melted under it, coming out of a low cave in its front into the lake, a second tunnel joining it, and the
 * tunnels the streams on the ice go down into. Works on a Blocks, so it can be tested without a world.
 */
public final class GlacierFill {
   public static final byte AIR = 0, WATER = 1, SNOW = 2, PACKED = 3, BLUE = 4, POWDER = 5, ICE = 6;
   /** With 1 to 8 added: so many layers of snow. */
   public static final byte LAYER = 16;
   /** With 1 to 8 added: water running at that level (8: falling), which, unlike still water, never freezes. */
   public static final byte RUNNING = 32;
   static final int MAIN = 0, SIDE = 1, FEED = 2;
   /** How much the ice's height (much bent: see bend) changes from one fissure to the next. */
   private static final float FISSURES_APART = 3.0F;

   private GlacierFill() {
   }

   /** A chunk's blocks as the fill left them, for one column at a time. */
   public interface Blocks {
      /** Sets a block (kind as above; LAYER + n: n layers of snow; RUNNING + n: running water). */
      void set(int x, int y, int z, byte kind);
   }

   /** Applies a column (Glacier.column has filled it) whose top solid block was at y g. Returns the blocks changed. */
   public static int apply(Glacier.Column c, int x, int z, int g, Blocks sink) {
      int[] changed = {0};
      int floor = c.ground;
      boolean frozen = c.of != null && c.of.frozen;
      Blocks out = (bx, y, bz, kind) -> {
         if (y > floor) {
            sink.set(bx, y, bz, frozen ? frozen(c, y, kind) : kind);
            changed[0]++;
         }
      };
      // the ground carved: air above any water, water up to its top
      for (int y = g; y > c.ground; y--) {
         out.set(x, y, z, c.water != Glacier.NONE && y <= c.water ? WATER : AIR);
      }
      // water where the ground was already lower (the lake over a dip)
      if (c.water != Glacier.NONE) {
         for (int y = c.water; y > Math.max(c.ground, g); y--) {
            out.set(x, y, z, WATER);
         }
      }
      Glacier gl = c.of;
      Glacier.Laid l = c.laid;
      if (c.ice == Glacier.NONE || gl == null || l == null) {
         return changed[0];
      }
      if (c.berg) {
         // a piece broken off the front, afloat: packed ice, blue under water, snow on its top
         for (int y = c.iceFrom; y <= c.ice; y++) {
            out.set(x, y, z, y == c.ice && hash(x, z, gl.seed + 89) < 0.6F ? SNOW : y <= l.lakeTop ? BLUE : PACKED);
         }
         return changed[0];
      }
      ice(c, gl, l, x, z, out);
      return changed[0];
   }

   /** How deep the ice over a frozen lake is (blocks): the water under it stays liquid where the lake is deeper. */
   static final int LAKE_ICE = 2;

   /**
    * A block of a glacier whose meltwater never thaws (arctic cold): the lake iced over LAKE_ICE deep, still water under it; the river,
    * the streams and the water in the tunnels frozen to ice.
    */
   static byte frozen(Glacier.Column c, int y, byte kind) {
      boolean running = kind > RUNNING && kind <= RUNNING + 8;
      if (kind != WATER && !running) {
         return kind;
      }
      if (kind == WATER && c.lake && c.water != Glacier.NONE && y <= c.water - LAKE_ICE) {
         return WATER;
      }
      return ICE;
   }

   /** The ice of one column (the fork's Glaciers.column). */
   private static void ice(Glacier.Column c, Glacier g, Glacier.Laid l, int x, int z, Blocks sink) {
      int top = c.ice, rock = c.ground;
      float s = Float.isNaN(c.smooth) ? c.height : c.smooth, sx = c.slopeX, sz = c.slopeZ;
      float steep = (float) Math.sqrt(sx * sx + sz * sz);
      int thick = top - rock;
      // crevasses open across the flow (along the surface's contours) where the ice bends over a step or runs fast: in straight runs
      // with sharp bends, wide in their middle and closing to a point at both ends
      float strain = clamp01((steep - 0.17F) / 0.2F);
      float[] stream = thick > 3 ? c.stream : null;
      float lakeY = l.lakeTop;
      // (near its end it lies in patches that grow fewer towards the water: over its last hundred blocks or so, however steep it is)
      float patches = 0.6F * facet(x / 23.0F, z / 23.0F, g.seed + 53) + 0.4F * facet(x / 7.0F, z / 7.0F, g.seed + 54);
      boolean snowy = snowed(g, l, s, steep, strain, x, z) && g.length - c.along > 12.0F + 90.0F * clamp01((patches - 0.2F) / 0.6F) && top > lakeY + 3.0F;
      int cover = snowy ? 1 + (int) (2.6F * noise(x / 11.0F, z / 11.0F, g.seed + 42)) + (s > g.snowLine ? 1 : 0) : 0;
      int crack = 0;
      boolean beside = false;
      int fallen = 0;
      if (strain > 0.1F && thick > 9 && steep < 0.8F && (stream == null || stream[0] > 6.0F && stream[1] > s - 8.0F)) {
         float here = bend(g, s, steep, x, z), ex = bend(g, s + sx, steep, x + 1, z) - here, ez = bend(g, s + sz, steep, x, z + 1) - here;
         float phase = here / 5.6F;
         float off = Math.abs(phase - (float) Math.floor(phase) - 0.5F) * 5.6F / Math.max(0.12F, (float) Math.sqrt(ex * ex + ez * ez));
         int line = (int) Math.floor(phase);
         float taper = clamp01((facet(x / 38.0F + line * 7.3F, z / 38.0F - line * 3.1F, g.seed + 45) - 0.42F) / 0.16F);
         float half = (0.6F + 1.7F * Math.min(1.0F, strain)) * taper;
         float most = Math.min(5.0F + 15.0F * strain, thick * 0.72F);
         if (half > 0.35F && off < half) {
            // sheer sides, deepest along the middle
            crack = (int) (most * (0.4F + 0.6F * (1.0F - off / half)) * (0.45F + 0.55F * taper));
         }
         beside = off < half + 1.2F;
         if (strain > 0.55F && thick > 14) {
            // an ice fall: the ice comes apart in blocks, standing at odd heights with cracks between
            float[] block = new float[2];
            blocks(x / 10.0F, z / 10.0F, g.seed + 48, block);
            float loose = clamp01((strain - 0.55F) / 0.4F) * clamp01((facet(x / 40.0F, z / 40.0F, g.seed + 49) - 0.35F) / 0.2F);
            fallen = (int) (block[1] * 4.0F * loose);
            if (block[0] * 10.0F < 0.8F * loose) {
               crack = Math.max(crack, (int) (most * 0.55F));
               beside = true;
            }
         }
      }
      // fissures: long narrow clefts down to the bed, here and there on the whole glacier, flat ice too; many are bridged over by a lid
      // of powder snow that looks like the snow round it
      int fissure = 0, lid = 0;
      if (thick >= 14 && steep < 0.8F && crack == 0 && fallen == 0 && (stream == null || stream[0] > 7.0F)) {
         // across the flow, as the crevasses run, but at any slope and some dozens of blocks apart; never in rings
         float lean = Math.max(steep, 0.09F), here = bend(g, s, lean, x, z), ex = bend(g, s + sx, lean, x + 1, z) - here, ez = bend(g, s + sz, lean, x, z + 1) - here;
         // (the spacing is the same everywhere and the lines are shifted a little instead, and how far one is from a column is measured
         // by the lines themselves: else they came out as single shafts strewn over the snow)
         float shift = 0.8F * facet(x / 90.0F, z / 90.0F, g.seed + 120), phase = here / FISSURES_APART + shift;
         float px = ex / FISSURES_APART + 0.8F * facet((x + 1) / 90.0F, z / 90.0F, g.seed + 120) - shift;
         float pz = ez / FISSURES_APART + 0.8F * facet(x / 90.0F, (z + 1) / 90.0F, g.seed + 120) - shift;
         float off = Math.abs(phase - (float) Math.floor(phase) - 0.5F) / Math.max(0.01F, (float) Math.sqrt(px * px + pz * pz));
         int line = (int) Math.floor(phase);
         // in stretches of some dozens of blocks, narrowing to nothing at both ends
         float stretch = clamp01((facet(x / 36.0F + line * 5.3F, z / 36.0F - line * 2.9F, g.seed + 123) - 0.46F) / 0.12F);
         float half = (0.5F + 0.9F * facet(x / 23.0F, z / 23.0F, g.seed + 124)) * stretch;
         if (half > 0.3F && off < half) {
            fissure = Math.max(4, thick - 1 - (int) (2.0F * hash(x, z, g.seed + 125)) - (int) (6.0F * (1.0F - stretch)));
            lid = facet(x / 33.0F + line * 3.7F, z / 33.0F, g.seed + 126) > 0.5F ? 1 + (int) (1.8F * hash(x >> 2, z >> 2, g.seed + 127)) : 0;
         }
         beside = beside || off < half + 1.0F && half > 0.3F;
      }
      // old cracks that have frozen shut run through the surface as thin blue lines
      boolean healed = !snowy && Math.abs(facet(x / 15.0F, z / 15.0F, g.seed + 47) - 0.5F) < 0.016F;
      float low = GlacierShape.low(g, l, s);
      for (int y = c.iceFrom; y <= top; y++) {
         int deep = top - y;
         byte kind;
         if (deep < fissure) {
            kind = deep < lid ? POWDER : AIR;
         } else if (deep < Math.max(crack, fallen)) {
            kind = AIR;
         } else if (crack > 0 || beside && deep > 1 && deep < 20 || healed && deep < 9) {
            kind = BLUE;
         } else if (deep < cover) {
            kind = SNOW;
         } else {
            kind = layer(g, x, y, z, deep, low);
         }
         sink.set(x, y, z, kind);
      }
      int surface = fissure > 0 ? (lid > 0 ? -1 : top - fissure) : top - Math.max(crack, fallen);
      // (no ice is built up to carry one)
      if (stream != null && (int) stream[1] >= surface) {
         stream = null;
      }
      int cut = top;
      // the deeper it has cut, the steeper its sides: near the lake it runs in a gorge of blue ice
      float cutIn = stream == null ? 0.0F : surface - stream[1];
      float bank = 1.15F + 1.5F * clamp01((cutIn - 8.0F) / 14.0F) + (stream == null || cutIn < 9.0F ? 0.0F : 1.3F * (facet(x / 5.0F, z / 5.0F, g.seed + 93) - 0.5F));
      if (stream != null && stream[0] < (cutIn > 9.0F ? 30.0F : 8.0F) && (crack == 0 || stream[0] < 4.0F)) {
         // a channel the water has cut: sheer blue banks by the water, then sloping back up to the ice
         int water = (int) stream[1];
         float off = stream[0];
         // a rill lies in the snow with hardly a bank; only a grown stream has cut one, of bare blue ice, ragged and uneven
         float grown = stream[5];
         int lift = grown > 0.4F ? 1 : 0;
         float blue = 0.6F + 1.2F * grown + (facet(x / 4.0F, z / 4.0F, g.seed + 95) - 0.5F) * 2.4F * grown;
         int rim = off <= 0.0F ? water : off < 1.3F ? Math.max(water, Math.min(surface, water + 1 + lift))
            : Math.min(surface, water + 1 + lift + (int) ((off - 1.3F) * bank + (cutIn > 9.0F ? (facet(x / 8.0F, z / 8.0F, g.seed + 94) - 0.4F) * 7.0F * clamp01((off - 2.0F) / 4.0F) : 0.0F)));
         rim = Math.min(rim, surface);
         if (off < 1.3F || rim < surface) {
            // (the tunnel it goes down into finds the ice as the stream has cut it)
            cut = Math.min(cut, Math.max(rim, water));
            for (int y = Math.max(rock + 1, water - 1); y <= Math.max(surface, rim); y++) {
               if (off <= 0.0F && y == water) {
                  // it wells up from still water under a lid of ice, and runs from there: running water does not freeze
                  sink.set(x, y, z, stream[3] > 0.0F || stream[2] > 7.0F && (int) stream[2] % 8 == 0 ? WATER : (byte) (RUNNING + 1 + Math.min(6, (int) stream[2] % 8)));
               } else if (off <= 0.0F && y == water + 1 && stream[3] > 0.0F) {
                  sink.set(x, y, z, snowy ? SNOW : BLUE);
               } else if (off <= 0.0F && y > water && y < (int) stream[6]) {
                  sink.set(x, y, z, (byte) (RUNNING + 8));
               } else if (y > rim || off <= 0.0F && y > water) {
                  sink.set(x, y, z, AIR);
               } else if (off <= 0.0F || off < blue || y > surface || cutIn > 5.0F && off < 2.4F) {
                  sink.set(x, y, z, BLUE);
               } else if (y == rim && snowy) {
                  sink.set(x, y, z, SNOW);
               }
            }
            surface = -1;
         }
      }
      if (surface > 0 && crack == 0 && fissure == 0) {
         int up = thick > 8 ? spike(g, x, z, Math.min(1.0F, strain)) : 0;
         if (up > 0) {
            for (int y = surface - 1; y <= surface + up; y++) {
               sink.set(x, y, z, hash(x * 31 + y, z * 17 - y, g.seed + 88) < 0.22F && y < surface + up ? PACKED : BLUE);
            }
         } else if (snowy) {
            // the snow's own last part of a block, so slopes lie smooth
            int layers = (int) (c.fraction * 8.0F);
            if (layers > 0 && fallen == 0) {
               sink.set(x, surface + 1, z, (byte) (LAYER + layers));
            }
         }
      }
      tunnels(g, l, x, z, top, cut, Math.max(crack, fissure), sink);
   }

   /** What the crevasses follow: the ice's height, broken into facets, so that its contours run straight and turn sharply. */
   static float bend(Glacier g, float s, float steep, int x, int z) {
      // so many blocks up or down the slope, whatever the slope: the cracks stay side by side and never close into rings
      return s + steep * ((facet(x / 26.0F, z / 26.0F, g.seed + 43) - 0.5F) * 17.0F + (facet(x / 9.0F, z / 9.0F, g.seed + 44) - 0.5F) * 6.5F);
   }

   /** Whether snow lies on the ice here: on some 85 parts in 100, least low down, where it breaks and on its steepest faces. */
   static boolean snowed(Glacier g, Glacier.Laid l, float s, float steep, float strain, int x, int z) {
      float v = 0.5F * facet(x / 41.0F, z / 41.0F, g.seed + 41) + 0.32F * facet(x / 13.0F, z / 13.0F, g.seed + 50) + 0.18F * facet(x / 4.0F, z / 4.0F, g.seed + 52);
      v -= 0.08F * Math.min(1.0F, strain) + 0.25F * clamp01((steep - 0.6F) / 0.5F);
      // (ragged where it ends: its patches had outlines as clean as if they had been cut)
      v += 0.26F * (noise(x / 3.4F, z / 3.4F, g.seed + 55) - 0.5F) + 0.12F * (noise(x / 1.7F, z / 1.7F, g.seed + 56) - 0.5F);
      // nearly all of it white by the snow line, more and more bare blue ice on the way down
      float low = GlacierShape.low(g, l, s);
      return v > 0.2F + 0.37F * low * (0.35F + 0.65F * low);
   }

   /**
    * The ice in layers, as the years' snows have laid it: white, pale and blue bands, bent a little, that show on every cliff and in
    * every crack. The deeper and the nearer the mouth, the bluer.
    */
   static byte layer(Glacier g, int x, int y, int z, int deep, float low) {
      float at = y + 9.0F * noise(x / 70.0F, z / 70.0F, g.seed + 121) + 2.2F * noise(x / 17.0F, z / 17.0F, g.seed + 122);
      int thick = (int) Math.floor(at / 4.0F), thin = (int) Math.floor(at / 1.7F);
      float blue = 0.3F + 0.14F * Math.min(1.0F, deep / 26.0F) + 0.2F * low;
      if (hash(thin, 41, g.seed + 123) < 0.1F - 0.06F * low && deep < 45) {
         return SNOW;
      }
      boolean band = hash(thick, 42, g.seed + 124) < blue;
      return band != hash(thin, 43, g.seed + 125) < 0.2F ? BLUE : PACKED;
   }

   /**
    * Bumps of blue ice that show through the snow: how many blocks high here, 1 or 2, or 0 for none. Low broken slabs, a few together
    * where the ice is breaking up and here and there elsewhere, with wide smooth ice between them.
    */
   static int spike(Glacier g, int x, int z, float strain) {
      float field = clamp01((facet(x / 74.0F, z / 74.0F, g.seed + 81) - 0.66F) / 0.14F);
      float crowd = Math.max(field, 0.8F * clamp01((strain - 0.25F) / 0.5F));
      if (crowd <= 0.0F) {
         return 0;
      }
      float size = 13.0F;
      int cx = (int) Math.floor(x / size), cz = (int) Math.floor(z / size);
      int high = 0;
      for (int dz = -1; dz <= 1; dz++) {
         for (int dx = -1; dx <= 1; dx++) {
            int ix = cx + dx, iz = cz + dz;
            if (hash(ix, iz, g.seed + 82) > 0.4F * crowd) {
               continue;
            }
            float ox = x - (ix + hash(ix, iz, g.seed + 83)) * size, oz = z - (iz + hash(ix, iz, g.seed + 84)) * size;
            double a = noise(ix / 9.0F, iz / 9.0F, g.seed + 85) * Math.PI * 2.0 + (hash(ix, iz, g.seed + 90) - 0.5F) * 1.1;
            float u = (float) (ox * Math.cos(a) + oz * Math.sin(a)), v = (float) (oz * Math.cos(a) - ox * Math.sin(a));
            float big = hash(ix, iz, g.seed + 86);
            float along = 1.4F + 2.2F * big, across = 0.8F + 0.9F * hash(ix, iz, g.seed + 91);
            float ragged = (facet(x / 2.2F, z / 2.2F, g.seed + 87) - 0.5F) * 1.1F;
            if (Math.abs(u) + ragged <= along && Math.abs(v) + ragged * 0.6F <= across) {
               high = Math.max(high, big > 0.55F && u > along * 0.1F ? 2 : 1);
            }
         }
      }
      return high;
   }

   // ------------------------------------------------------------------------------------------ the tunnels

   /** The tunnels at a column: the meltwater's, the second one, and those the streams on the ice go down into. */
   static void tunnels(Glacier g, Glacier.Laid l, int x, int z, int top, int cut, int crack, Blocks sink) {
      int[] main = tube(g, l, l.px, l.pz, l.level, l.mouth + 3, x, z, top, crack, MAIN);
      int[] side = tube(g, l, l.bx, l.bz, l.bl, l.bx.length - 1, x, z, top, crack, SIDE);
      List<int[]> all = new ArrayList<>(4);
      if (main != null) {
         all.add(main);
      }
      if (side != null) {
         all.add(side);
      }
      for (int k = 0; k < l.fx.length; k++) {
         int[] one = tube(g, l, l.fx[k], l.fz[k], l.fl[k], l.fx[k].length - 1, x, z, cut, 0, FEED);
         if (one != null) {
            // as high as the water right beside it: else every other step was left without falling water between the two
            for (int d = 0; one[3] > 0 && d < 4; d++) {
               int[] by = tube(g, l, l.fx[k], l.fz[k], l.fl[k], l.fx[k].length - 1, x + (d == 0 ? 1 : d == 1 ? -1 : 0), z + (d == 2 ? 1 : d == 3 ? -1 : 0), cut + 40, 0, FEED);
               if (by != null && by[3] > 0) {
                  one[5] = Math.max(one[5], Math.min(by[0] + 1, one[0] + 9));
               }
            }
            all.add(one);
         }
      }
      if (all.isEmpty()) {
         return;
      }
      int low = 9999, high = -9999, floor = 9999;
      // where a stream goes down into the ice, or the ice is too thin for a roof, it is open to the sky
      boolean open = false;
      for (int[] one : all) {
         low = Math.min(low, one[0] - 1);
         high = Math.max(high, one[1] + 2);
         if (one[1] > (one[4] == FEED ? cut : top)) {
            open = true;
            floor = Math.min(floor, one[0]);
         }
      }
      for (int y = low; y <= (open ? top + 2 : Math.min(top, high)); y++) {
         if (hollow(all, y)) {
            sink.set(x, y, z, AIR);
         } else if (y < cut && y < top - crack && (!open || y < floor)) {
            boolean under = main != null && y <= main[0];
            sink.set(x, y, z, under && noise3(x / 4.0F, y / 3.0F, z / 4.0F, g.seed + 64) > 0.6F ? PACKED : BLUE);
         }
      }
      // the streams last: one that comes out in the side of another tunnel falls to that one's floor
      for (int[] one : all) {
         if (one[3] > 0) {
            int y = one[0];
            sink.set(x, y, z, one[1] > cut && one != main && one != side && one[4] == FEED ? (byte) (RUNNING + 1) : WATER);
            for (int up = y + 1; one[4] == FEED && up < one[5]; up++) {
               sink.set(x, up, z, (byte) (RUNNING + 8));
            }
            for (y--; hollow(all, y); y--) {
               sink.set(x, y, z, WATER);
            }
         }
      }
   }

   static boolean hollow(List<int[]> tubes, int y) {
      for (int i = 0; i < tubes.size(); i++) {
         int[] t = tubes.get(i);
         if (t[2] > 0 && y > t[0] && y < t[1]) {
            return true;
         }
      }
      return false;
   }

   /** A winding tube along a line, with a stream on its floor, at one column: {stream height, roof, inside, in the stream, kind, water just upstream}, or null. */
   static int[] tube(Glacier g, Glacier.Laid l, float[] px, float[] pz, float[] level, int to, int x, int z, int top, int crack, int kind) {
      boolean main = kind == MAIN;
      to = Math.min(to, px.length - 1);
      if (to < 1) {
         return null;
      }
      float best = 38.0F * 38.0F;
      int at = -1;
      for (int i = 0; i <= to; i++) {
         float d = (x - px[i]) * (x - px[i]) + (z - pz[i]) * (z - pz[i]);
         if (d < best) {
            best = d;
            at = i;
         }
      }
      if (at < 0) {
         return null;
      }
      // the true distance, to the pieces either side, and the water's height right there (by its points alone it came down two blocks
      // and more at a time, and broke off)
      float there = level[at], nearest = Float.MAX_VALUE;
      for (int k = Math.max(0, at - 1); k < Math.min(to, at + 1); k++) {
         float dx = px[k + 1] - px[k], dz = pz[k + 1] - pz[k];
         float t = clamp01(((x - px[k]) * dx + (z - pz[k]) * dz) / (dx * dx + dz * dz + 1.0E-6F));
         float ex = x - px[k] - dx * t, ez = z - pz[k] - dz * t;
         if (ex * ex + ez * ez < nearest) {
            nearest = ex * ex + ez * ez;
            there = level[k] + (level[k + 1] - level[k]) * t;
         }
         best = Math.min(best, ex * ex + ez * ez);
      }
      float d = (float) Math.sqrt(best);
      // widest at the mouth, a crawl at its far end
      float in = main ? Math.max(0.0F, (l.mouth - at) / (float) Math.max(1, l.mouth)) : at / (float) px.length;
      float wide = (main ? 6.2F - 3.4F * clamp01(in * 1.15F) : 3.4F - 1.2F * in) + (noise(at / 6.0F, main ? 1.5F : 2.5F, g.seed + 61) - 0.5F) * 2.6F;
      float tall = (main ? 7.5F - 3.6F * clamp01(in * 1.15F) : 4.2F) + (noise(at / 5.0F, main ? 4.5F : 5.5F, g.seed + 62) - 0.5F) * 2.4F;
      // the last stretch opens a little wider: a low arch at the foot of the ice (a hall with the whole front hanging over it was
      // nothing a glacier could carry)
      float cave = main ? smooth((at - (l.shore - 24)) / 20.0F) : 0.0F;
      if (kind == FEED) {
         // narrow where the stream goes down, wider where it has long run
         wide = 3.0F - 0.9F * in + (noise(at / 4.0F, level[to], g.seed + 61) - 0.5F) * 1.6F;
         tall = 4.6F + (noise(at / 4.0F, level[to] + 3.0F, g.seed + 62) - 0.5F) * 2.2F;
         // where it goes down there is a mouth one can look into
         float gate = smooth((at - to + 10) / 7.0F);
         wide += 1.3F * gate;
         tall += 1.4F * gate;
      }
      wide += cave * 2.6F;
      tall += cave * 0.8F;
      wide += (facet(x / 5.0F, z / 5.0F, g.seed + 63) - 0.5F) * (kind == FEED ? 1.8F : 3.4F - 1.2F * cave);
      if (cave > 0.0F) {
         // always a thick brow of ice over it
         tall = Math.min(tall, Math.max(3.0F, (top - level[at]) * 0.4F));
      }
      if (d > wide + 2.0F) {
         return null;
      }
      // (rounded as the lake is)
      int water = (int) Math.floor(there + 0.51F);
      // broken rather than arched: a roof of flat pieces at odd heights over steep sides
      float sideOf = d / Math.max(0.1F, wide);
      float arch = d < wide ? Math.max(0.0F, (1.0F - sideOf * sideOf * sideOf) * tall + (facet(x / 4.5F, z / 4.5F, g.seed + 65) - 0.5F) * (3.6F - 1.4F * cave)) : 0.0F;
      int roof = water + 1 + Math.max(d < wide ? 1 : 0, Math.round(arch));
      // a tunnel keeps a roof of ice, except at the mouth, where it opens out, and under a crevasse that reaches it
      boolean mouth = main && at > l.mouth - 2 && cave <= 0.0F;
      if (kind == FEED) {
         if (water > top + 1) {
            // out of the side of another stream's pit: it runs down that to the stream
            if (d >= 1.7F) {
               return null;
            }
            water = top;
            roof = top + 3;
         }
         if (roof + 3 > top) {
            roof = Math.max(roof, top + 3);
         }
      } else if (!mouth && (crack > 0 ? water + 3 > top - crack : roof + 3 > top)) {
         if (water >= top) {
            return null;
         }
         roof = top + 3;
      }
      float channel = main ? 1.7F - 0.7F * clamp01(in) + 4.2F * cave : kind == FEED ? 1.0F + 1.7F * clamp01((at - to + 4) / 3.0F) : 1.0F;
      // (how high the water stands a step and a half further up: what lies between falls)
      float upper = there;
      if (kind == FEED && at < to) {
         float len = (float) Math.hypot(px[at + 1] - px[at], pz[at + 1] - pz[at]);
         upper = there + Math.max(0.0F, level[at + 1] - level[at]) * Math.min(1.0F, 1.5F / Math.max(0.5F, len));
      }
      return new int[] {water, roof, d < wide ? 1 : 0, d < channel ? 1 : 0, kind, (int) Math.floor(upper + 0.51F)};
   }
}
