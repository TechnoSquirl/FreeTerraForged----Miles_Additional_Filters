package addterrain.biomes.karst;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;

import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.biome.ThemeBiome;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Themes;

/**
 * The great trees and mushrooms of the mood zones (Themes): many times as large as a chunk, so no feature can place them. Each is limbs and crowns, worked out
 * from where it stands alone, and every chunk draws the part that lies in it. In the middle of a zone stands the greatest of its kind.
 */
final class Giants {
   /** A round limb from one point to another, so thick at each end. */
   private record Limb(float ax, float ay, float az, float bx, float by, float bz, float ra, float rb) {
   }

   /** A crown of leaves, or (cap) the cap of a mushroom: its middle (a cap's: its top), how wide and how high. */
   private record Crown(float x, float y, float z, float wide, float high, boolean cap, int salt) {
   }

   private record Look(BlockState wood, BlockState leaf, BlockState light, BlockState hang, BlockState tip, float hangs, int longest) {
   }

   private record Giant(List<Limb> limbs, List<Crown> crowns, Look look, float x0, float z0, float x1, float z1) {
   }

   private record Key(int themes, int x, int z) {
   }

   private static final Giant NONE = new Giant(List.of(), List.of(), null, 0.0F, 0.0F, 0.0F, 0.0F);
   private static final Map<Key, Giant> KNOWN = new LinkedHashMap<>(256, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<Key, Giant> eldest) {
         return this.size() > 1200;
      }
   };
   /** How far from where it stands the widest of them reaches, the greatest and the others. */
   private static final int REACH = 92, REACH_SMALL = 40;

   private Giants() {
   }

   static void place(ChunkAccess chunk, GeneratorContext ctx) {
      Themes themes = ThemeBiome.themes(ctx);
      if (themes == null || !themes.moods() || ctx.filteredChunkCache == null || !themes.known()) {
         return;
      }
      int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
      Themes.Zone zone = themes.zone(themes.look(bx + 8, bz + 8));
      float every, chance;
      switch (zone.kind()) {
         case Themes.ELDER -> {
            every = 50.0F;
            chance = 0.66F;
         }
         case Themes.GLOOM -> {
            every = 96.0F;
            chance = 0.42F;
         }
         case Themes.GOLD -> {
            every = 58.0F;
            chance = 0.36F;
         }
         case Themes.GLOWCAP -> {
            every = 34.0F;
            chance = 0.55F;
         }
         default -> {
            return;
         }
      }
      if (zone.kind() != Themes.GOLD && Math.hypot(zone.x() - bx - 8, zone.z() - bz - 8) < REACH + 12) {
         draw(chunk, giant(ctx, themes, zone, Math.round(zone.x()), Math.round(zone.z()), true), bx, bz);
      }
      int i0 = (int)Math.floor((bx - REACH_SMALL) / every), i1 = (int)Math.floor((bx + 15 + REACH_SMALL) / every), j0 = (int)Math.floor((bz - REACH_SMALL) / every), j1 = (int)Math.floor((bz + 15 + REACH_SMALL) / every);
      for (int j = j0; j <= j1; j++) {
         for (int i = i0; i <= i1; i++) {
            if (Themes.hash(i, j, zone.salt() + 301) > chance) {
               continue;
            }
            int x = Math.round((i + 0.12F + 0.76F * Themes.hash(i, j, zone.salt() + 302)) * every), z = Math.round((j + 0.12F + 0.76F * Themes.hash(i, j, zone.salt() + 303)) * every);
            double far = Math.hypot(zone.x() - x, zone.z() - z);
            if (far < (zone.kind() == Themes.ELDER ? 74.0 : zone.kind() == Themes.GLOOM ? 70.0 : zone.kind() == Themes.GLOWCAP ? 40.0 : 0.0)) {
               continue;
            }
            draw(chunk, giant(ctx, themes, zone, x, z, false), bx, bz);
         }
      }
   }

   private static Giant giant(GeneratorContext ctx, Themes themes, Themes.Zone zone, int x, int z, boolean greatest) {
      Key key = new Key(System.identityHashCode(themes), x, z);
      synchronized (KNOWN) {
         Giant had = KNOWN.get(key);
         if (had != null) {
            return had;
         }
      }
      Giant made = make(ctx, themes, zone, x, z, greatest);
      synchronized (KNOWN) {
         KNOWN.put(key, made);
      }
      return made;
   }

   private static Cell ground(GeneratorContext ctx, int x, int z) {
      return ctx.filteredChunkCache.getFilteredChunk(x >> 4, z >> 4)[(z & 15) * 16 + (x & 15)];
   }

   private static Giant make(GeneratorContext ctx, Themes themes, Themes.Zone zone, int x, int z, boolean greatest) {
      Themes.Zone there = themes.zone(themes.look(x, z));
      Cell cell = ground(ctx, x, z);
      if (there.kind() != zone.kind() || !greatest && cell.zoneInner < 0.66F) {
         return NONE;
      }
      int sea = ctx.levels.scale(ctx.levels.water), y = ctx.levels.scale(cell.height);
      boolean wet = (cell.terrain.isRiver() || cell.terrain.isLake()) && cell.riverWaterLevel > cell.height, pool = cell.height < ctx.levels.water;
      // (mushrooms may stand in a shallow pool)
      boolean shallow = zone.kind() == Themes.GLOWCAP && !cell.terrain.isRiver() && y >= sea - 4 && (!wet || ctx.levels.scale(cell.riverWaterLevel) - y <= 3);
      if ((wet || pool) && !shallow) {
         return NONE;
      }
      if (!greatest) {
         for (int d = 0; d < 4; d++) {
            int off = ctx.levels.scale(ground(ctx, x + (d == 0 ? 6 : d == 1 ? -6 : 0), z + (d == 2 ? 6 : d == 3 ? -6 : 0)).height) - y;
            if (Math.abs(off) > 5) {
               return NONE;
            }
         }
      }
      int salt = zone.salt() * 31 + x * 7919 + z * 104729;
      List<Limb> limbs = new ArrayList<>();
      List<Crown> crowns = new ArrayList<>();
      float luck = Themes.hash(1, 1, salt);
      Look look;
      switch (zone.kind()) {
         case Themes.ELDER -> {
            tree(limbs, crowns, x, y, z, greatest ? 186.0F : 54.0F + 32.0F * luck, greatest ? 11.5F : 2.5F + 1.7F * luck, greatest ? 22 : 10, salt);
            String leaf = greatest ? "purple" : Themes.hash(2, 1, salt) < 0.56F ? "purple" : Themes.hash(2, 1, salt) < 0.82F ? "blue" : "";
            look = new Look(of("natures_spirit:redwood_wood", Blocks.DARK_OAK_WOOD), leaves(leaf.isEmpty() ? "natures_spirit:redwood_leaves" : "natures_spirit:" + leaf + "_wisteria_leaves", Blocks.CHERRY_LEAVES), null,
               leaf.isEmpty() ? null : of("natures_spirit:" + leaf + "_wisteria_vines_plant", null), leaf.isEmpty() ? null : of("natures_spirit:" + leaf + "_wisteria_vines", null), 0.09F, greatest ? 11 : 6);
         }
         case Themes.GOLD -> {
            tree(limbs, crowns, x, y, z, 30.0F + 16.0F * luck, 1.5F + 0.8F * luck, 8, salt);
            float kind = Themes.hash(2, 1, salt);
            look = new Look(of("natures_spirit:aspen_wood", Blocks.BIRCH_WOOD), leaves(kind < 0.55F ? "natures_spirit:yellow_aspen_leaves" : kind < 0.8F ? "natures_spirit:orange_maple_leaves" : "minecraft:yellow_poplar_leaves", Blocks.BIRCH_LEAVES), null, null, null, 0.0F, 0);
         }
         case Themes.GLOOM -> {
            dead(limbs, x, y, z, greatest ? 62.0F : 17.0F + 13.0F * luck, greatest ? 5.2F : 1.1F + 0.6F * luck, salt);
            BlockState moss = of("minecraft:pale_hanging_moss", null);
            look = new Look(of("minecraft:pale_oak_wood", Blocks.DARK_OAK_WOOD), null, null, tip(moss, false), tip(moss, true), 0.13F, 6);
         }
         default -> {
            float kind = greatest ? 0.0F : Themes.hash(2, 1, salt);
            mushroom(limbs, crowns, x, y, z, greatest ? 112.0F : 13.0F + 24.0F * luck * luck, greatest ? 6.6F : 1.0F + 1.2F * luck, greatest ? 45.0F : 5.5F + 9.0F * luck, salt);
            if (greatest) {
               // lesser ones about its foot
               for (int k = 0; k < 4; k++) {
                  double a = k * 1.57 + 1.2 * Themes.hash(k, 4, salt);
                  float off = 17.0F + 9.0F * Themes.hash(k, 5, salt);
                  int sx = x + Math.round((float)Math.cos(a) * off), sz = z + Math.round((float)Math.sin(a) * off);
                  mushroom(limbs, crowns, sx, ctx.levels.scale(ground(ctx, sx, sz).height), sz, 34.0F + 30.0F * Themes.hash(k, 6, salt), 2.4F, 12.0F + 6.0F * Themes.hash(k, 7, salt), salt + 17 * k + 5);
               }
            }
            look = new Look(Blocks.MUSHROOM_STEM.defaultBlockState(), kind < 0.5F ? Blocks.WARPED_WART_BLOCK.defaultBlockState() : of(kind < 0.8F ? "natures_spirit:cyan_chalk" : "natures_spirit:orange_chalk", kind < 0.8F ? Blocks.CYAN_TERRACOTTA : Blocks.ORANGE_TERRACOTTA),
               (kind < 0.5F ? Blocks.VERDANT_FROGLIGHT : kind < 0.8F ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.OCHRE_FROGLIGHT).defaultBlockState(), Blocks.CAVE_VINES_PLANT.defaultBlockState(), Blocks.CAVE_VINES.defaultBlockState(), greatest ? 0.016F : 0.03F, greatest ? 18 : 5);
         }
      }
      float x0 = Float.MAX_VALUE, z0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, z1 = -Float.MAX_VALUE;
      for (Limb l : limbs) {
         float r = Math.max(l.ra, l.rb) + 1.0F;
         x0 = Math.min(x0, Math.min(l.ax, l.bx) - r);
         x1 = Math.max(x1, Math.max(l.ax, l.bx) + r);
         z0 = Math.min(z0, Math.min(l.az, l.bz) - r);
         z1 = Math.max(z1, Math.max(l.az, l.bz) + r);
      }
      for (Crown c : crowns) {
         x0 = Math.min(x0, c.x - c.wide * 1.2F);
         x1 = Math.max(x1, c.x + c.wide * 1.2F);
         z0 = Math.min(z0, c.z - c.wide * 1.2F);
         z1 = Math.max(z1, c.z + c.wide * 1.2F);
      }
      return new Giant(limbs, crowns, look, x0, z0, x1, z1);
   }

   // ------------------------------------------------------------------------------------------------ how they grow

   /** A living tree: a trunk that leans a little this way and that, roots that stand out from its foot, boughs that rise and carry crowns. */
   private static void tree(List<Limb> limbs, List<Crown> crowns, float x, float y, float z, float high, float thick, int boughs, int salt) {
      int parts = 9;
      float[] px = new float[parts + 1], pz = new float[parts + 1];
      float sway = 0.035F * high;
      for (int k = 0; k <= parts; k++) {
         float up = (float)k / parts;
         px[k] = x + 0.5F + sway * 1.6F * Themes.noise(up * 2.3F, 0.5F, salt + 11) * up;
         pz[k] = z + 0.5F + sway * 1.6F * Themes.noise(up * 2.3F, 9.5F, salt + 12) * up;
      }
      for (int k = 0; k < parts; k++) {
         float a = (float)k / parts, b = (k + 1.0F) / parts;
         limbs.add(new Limb(px[k], y - (k == 0 ? 3.0F : 0.0F) + a * high, pz[k], px[k + 1], y + b * high, pz[k + 1], thick * girth(a), thick * girth(b)));
      }
      int roots = 5 + (int)(3.0F * Themes.hash(3, 1, salt));
      for (int k = 0; k < roots; k++) {
         double at = (k + 0.7 * Themes.hash(k, 13, salt)) / roots * Math.PI * 2.0;
         float c = (float)Math.cos(at), s = (float)Math.sin(at), out = thick * (2.3F + 1.1F * Themes.hash(k, 14, salt));
         limbs.add(new Limb(px[0] + c * thick * 0.6F, y + thick * 2.1F, pz[0] + s * thick * 0.6F, px[0] + c * out * 0.62F, y + thick * 0.55F, pz[0] + s * out * 0.62F, 0.62F * thick, 0.44F * thick));
         limbs.add(new Limb(px[0] + c * out * 0.62F, y + thick * 0.55F, pz[0] + s * out * 0.62F, px[0] + c * out * 1.35F, y - 3.5F, pz[0] + s * out * 1.35F, 0.44F * thick, 0.2F * thick));
      }
      double turn = Themes.hash(4, 1, salt) * Math.PI * 2.0;
      for (int k = 0; k < boughs; k++) {
         float up = 0.44F + 0.5F * (k + 0.6F * Themes.hash(k, 15, salt)) / boughs;
         int at = Math.min(parts - 1, (int)(up * parts));
         float f = up * parts - at, sx = px[at] + (px[at + 1] - px[at]) * f, sz = pz[at] + (pz[at + 1] - pz[at]) * f, sy = y + up * high;
         turn += 2.4 + 0.5 * (Themes.hash(k, 16, salt) - 0.5);
         float far = high * (0.30F - 0.17F * (up - 0.44F) / 0.5F) * (0.8F + 0.4F * Themes.hash(k, 17, salt)), c = (float)Math.cos(turn), s = (float)Math.sin(turn);
         float mx = sx + c * far * 0.55F, mz = sz + s * far * 0.55F, my = sy + far * 0.16F, ex = sx + c * far + far * 0.18F * Themes.noise(k * 1.7F, 3.0F, salt + 18), ez = sz + s * far + far * 0.18F * Themes.noise(k * 1.7F, 8.0F, salt + 19), ey = my + far * (0.22F + 0.2F * Themes.hash(k, 20, salt));
         float r = Math.max(0.55F, thick * 0.36F * (1.25F - up));
         limbs.add(new Limb(sx, sy, sz, mx, my, mz, r * 1.25F, r * 0.85F));
         limbs.add(new Limb(mx, my, mz, ex, ey, ez, r * 0.85F, Math.max(0.5F, r * 0.45F)));
         float wide = 2.0F + 0.46F * far;
         crowns.add(new Crown(ex, ey + 0.2F * wide, ez, wide, 0.5F * wide, false, salt + 100 + k));
         crowns.add(new Crown(mx + 0.35F * far * -s * (k % 2 == 0 ? 1 : -1), my + 0.28F * wide, mz + 0.35F * far * c * (k % 2 == 0 ? 1 : -1), 0.66F * wide, 0.36F * wide, false, salt + 200 + k));
      }
      crowns.add(new Crown(px[parts], y + high + 0.02F * high, pz[parts], 2.5F + 0.135F * high, 2.0F + 0.085F * high, false, salt + 300));
   }

   private static float girth(float up) {
      return (1.0F - 0.66F * up) * (1.0F + 0.55F * (float)Math.exp(-up * 16.0F));
   }

   /** A dead tree: a bent trunk that forks and forks again into crooked bare boughs. */
   private static void dead(List<Limb> limbs, float x, float y, float z, float high, float thick, int salt) {
      int roots = 6;
      for (int k = 0; k < roots; k++) {
         double at = (k + 0.7 * Themes.hash(k, 13, salt)) / roots * Math.PI * 2.0;
         float c = (float)Math.cos(at), s = (float)Math.sin(at), out = thick * (2.6F + 1.6F * Themes.hash(k, 14, salt));
         limbs.add(new Limb(x + 0.5F, y + thick * 1.6F, z + 0.5F, x + 0.5F + c * out * 0.6F, y + thick * 0.4F, z + 0.5F + s * out * 0.6F, 0.6F * thick, 0.4F * thick));
         limbs.add(new Limb(x + 0.5F + c * out * 0.6F, y + thick * 0.4F, z + 0.5F + s * out * 0.6F, x + 0.5F + c * out * 1.4F, y - 3.0F, z + 0.5F + s * out * 1.4F, 0.4F * thick, 0.2F * thick));
      }
      double lean = Themes.hash(5, 1, salt) * Math.PI * 2.0;
      fork(limbs, x + 0.5F, y - 2.0F, z + 0.5F, lean, 1.32, 0.46F * high, thick, 0, salt);
   }

   private static void fork(List<Limb> limbs, float x, float y, float z, double turn, double rise, float far, float thick, int depth, int salt) {
      float cx = x, cy = y, cz = z, r = thick;
      int bends = depth == 0 ? 4 : 3;
      for (int k = 0; k < bends; k++) {
         turn += 0.7 * (Themes.hash(k, 21 + depth, salt) - 0.5);
         rise = Math.max(-0.25, Math.min(1.45, rise + 0.55 * (Themes.hash(k, 31 + depth, salt) - 0.46)));
         float step = far / bends, out = (float)Math.cos(rise) * step, nx = cx + (float)Math.cos(turn) * out, nz = cz + (float)Math.sin(turn) * out, ny = cy + (float)Math.sin(rise) * step, nr = Math.max(0.45F, r * (depth == 0 ? 0.88F : 0.78F));
         limbs.add(new Limb(cx, cy, cz, nx, ny, nz, depth == 0 && k == 0 ? r * 1.35F : r, nr));
         cx = nx;
         cy = ny;
         cz = nz;
         r = nr;
         if (depth > 0 && depth < 4 && k == 1 && far > 5.0F) {
            fork(limbs, cx, cy, cz, turn + (Themes.hash(k, 41 + depth, salt) < 0.5F ? 1.1 : -1.1), rise - 0.1, 0.5F * far, Math.max(0.45F, 0.5F * r), depth + 1, salt * 31 + 7 + k);
         }
      }
      if (depth < 4 && far > 4.0F) {
         int ways = depth == 0 ? 4 : 2;
         for (int k = 0; k < ways; k++) {
            double to = depth == 0 ? turn + (k + 0.5 * Themes.hash(k, 51, salt)) * Math.PI * 2.0 / ways : turn + (k == 0 ? 0.65 : -0.65) + 0.4 * (Themes.hash(k, 52 + depth, salt) - 0.5);
            fork(limbs, cx, cy, cz, to, depth == 0 ? 0.55 + 0.5 * Themes.hash(k, 53, salt) : rise + 0.5 * (Themes.hash(k, 54 + depth, salt) - 0.4), far * (depth == 0 ? 0.78F : 0.66F), Math.max(0.45F, r * 0.66F), depth + 1, salt * 31 + 101 * (k + 1));
         }
      }
   }

   private static void mushroom(List<Limb> limbs, List<Crown> crowns, float x, float y, float z, float high, float thick, float wide, int salt) {
      double lean = Themes.hash(6, 1, salt) * Math.PI * 2.0;
      float off = high * (0.04F + 0.1F * Themes.hash(7, 1, salt)), lx = x + 0.5F, ly = y - 3.0F, lz = z + 0.5F, r = thick * 1.35F;
      for (int k = 1; k <= 6; k++) {
         float up = k / 6.0F, bow = off * (float)Math.sin(up * Math.PI * 0.8), nx = x + 0.5F + (float)Math.cos(lean) * bow, nz = z + 0.5F + (float)Math.sin(lean) * bow, ny = y + up * high, nr = thick * (1.0F - 0.32F * up + 0.35F * (float)Math.exp(-up * 9.0F));
         limbs.add(new Limb(lx, ly, lz, nx, ny, nz, r, nr));
         lx = nx;
         ly = ny;
         lz = nz;
         r = nr;
      }
      crowns.add(new Crown(lx, ly + 0.30F * wide + 1.0F, lz, wide, 0.46F * wide + 1.5F, true, salt + 9));
   }

   // ------------------------------------------------------------------------------------------------ drawing them

   private static void draw(ChunkAccess chunk, Giant g, int bx, int bz) {
      if (g == NONE || g.x1 < bx || g.x0 > bx + 16 || g.z1 < bz || g.z0 > bz + 16) {
         return;
      }
      MutableBlockPos at = new MutableBlockPos();
      for (Crown c : g.crowns) {
         if (c.cap) {
            cap(chunk, g.look, c, bx, bz, at);
         } else {
            crown(chunk, g.look, c, bx, bz, at);
         }
      }
      for (Limb l : g.limbs) {
         limb(chunk, g.look, l, bx, bz, at);
      }
   }

   /** Whether a giant may grow through what is there: air, water, plants, leaves and snow. */
   private static boolean free(BlockState s) {
      return s.isAir() || s.is(BlockTags.LEAVES) || !s.getFluidState().isEmpty() && !s.blocksMotion() || s.canBeReplaced() || !s.blocksMotion() && !s.is(Blocks.LAVA);
   }

   private static void limb(ChunkAccess chunk, Look look, Limb l, int bx, int bz, MutableBlockPos at) {
      float r = Math.max(l.ra, l.rb) + 0.6F;
      int x0 = Math.max(bx, (int)Math.floor(Math.min(l.ax, l.bx) - r)), x1 = Math.min(bx + 15, (int)Math.ceil(Math.max(l.ax, l.bx) + r));
      int z0 = Math.max(bz, (int)Math.floor(Math.min(l.az, l.bz) - r)), z1 = Math.min(bz + 15, (int)Math.ceil(Math.max(l.az, l.bz) + r));
      if (x0 > x1 || z0 > z1) {
         return;
      }
      int y0 = (int)Math.floor(Math.min(l.ay, l.by) - r), y1 = Math.min(chunk.getMaxBuildHeight() - 1, (int)Math.ceil(Math.max(l.ay, l.by) + r));
      float dx = l.bx - l.ax, dy = l.by - l.ay, dz = l.bz - l.az, len = dx * dx + dy * dy + dz * dz + 1.0E-4F;
      Direction.Axis axis = Math.abs(dy) >= Math.abs(dx) && Math.abs(dy) >= Math.abs(dz) ? Direction.Axis.Y : Math.abs(dx) >= Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z;
      BlockState wood = look.wood.hasProperty(BlockStateProperties.AXIS) ? look.wood.setValue(BlockStateProperties.AXIS, axis) : look.wood;
      for (int x = x0; x <= x1; x++) {
         for (int z = z0; z <= z1; z++) {
            for (int y = y1; y >= y0; y--) {
               float px = x + 0.5F - l.ax, py = y + 0.5F - l.ay, pz = z + 0.5F - l.az, t = Math.max(0.0F, Math.min(1.0F, (px * dx + py * dy + pz * dz) / len));
               px -= t * dx;
               py -= t * dy;
               pz -= t * dz;
               float is = l.ra + (l.rb - l.ra) * t, d = px * px + py * py + pz * pz;
               if (is > 1.6F) {
                  // ribs of bark
                  is += 0.35F * Themes.noise((x + z) / 2.6F, (x - z) / 2.6F + y / 23.0F, 311);
               }
               if (d <= Math.max(0.3F, is * is)) {
                  BlockState there = chunk.getBlockState(at.set(x, y, z));
                  if (free(there)) {
                     chunk.setBlockState(at, wood, false);
                  }
               }
            }
            if (look.leaf == null && look.hang != null && r < 2.3F && Themes.hash(x, z, 313) < look.hangs) {
               hang(chunk, look, x, y1, y0 - 1, z, at);
            }
         }
      }
   }

   private static void crown(ChunkAccess chunk, Look look, Crown c, int bx, int bz, MutableBlockPos at) {
      int x0 = Math.max(bx, (int)Math.floor(c.x - 1.2F * c.wide)), x1 = Math.min(bx + 15, (int)Math.ceil(c.x + 1.2F * c.wide)), z0 = Math.max(bz, (int)Math.floor(c.z - 1.2F * c.wide)), z1 = Math.min(bz + 15, (int)Math.ceil(c.z + 1.2F * c.wide));
      int y0 = (int)Math.floor(c.y - 1.2F * c.high), y1 = Math.min(chunk.getMaxBuildHeight() - 1, (int)Math.ceil(c.y + 1.2F * c.high));
      for (int x = x0; x <= x1; x++) {
         for (int z = z0; z <= z1; z++) {
            float dx = (x + 0.5F - c.x) / c.wide, dz = (z + 0.5F - c.z) / c.wide, flat = dx * dx + dz * dz;
            if (flat > 1.44F) {
               continue;
            }
            float bump = 0.42F * Themes.noise(x / 4.6F, z / 4.6F, c.salt) + 0.2F * Themes.noise(x / 2.1F, z / 2.1F, c.salt + 1);
            boolean any = false;
            for (int y = y1; y >= y0; y--) {
               float dy = (y + 0.5F - c.y) / c.high;
               // (flatter below than above)
               dy = dy < 0.0F ? dy * 1.35F : dy;
               float d = flat + dy * dy + bump + 0.25F * Themes.noise(x / 3.3F + y / 2.9F, z / 3.3F - y / 3.1F, c.salt + 2);
               if (d < 1.0F && (d > 0.42F || c.wide < 5.0F) && Themes.hash(x * 31 + y, z * 17 - y, c.salt + 3) > 0.1F) {
                  if (chunk.getBlockState(at.set(x, y, z)).isAir()) {
                     chunk.setBlockState(at, look.leaf, false);
                  }
                  any = true;
               }
            }
            if (any && look.hang != null && Themes.hash(x, z, c.salt + 4) < look.hangs) {
               hang(chunk, look, x, y1, y0 - 1, z, at);
            }
         }
      }
   }

   /** From the lowest leaf or bough between two heights something hangs down, as far as there is air. */
   private static void hang(ChunkAccess chunk, Look look, int x, int top, int bottom, int z, MutableBlockPos at) {
      int y = bottom;
      while (y <= top && chunk.getBlockState(at.set(x, y, z)).isAir()) {
         y++;
      }
      BlockState over = chunk.getBlockState(at.set(x, y, z));
      if (y > top || over != look.leaf && !over.is(look.wood.getBlock()) && !over.is(BlockTags.LEAVES)) {
         return;
      }
      int much = 1 + (int)(look.longest * Themes.hash(x, z, 317));
      for (int k = 1; k <= much; k++) {
         boolean last = k == much || !chunk.getBlockState(at.set(x, y - k - 1, z)).isAir() || !chunk.getBlockState(at.set(x, y - k - 2, z)).isAir();
         if (!chunk.getBlockState(at.set(x, y - k, z)).isAir()) {
            return;
         }
         BlockState put = last ? look.tip : look.hang;
         if (put.hasProperty(BlockStateProperties.BERRIES)) {
            put = put.setValue(BlockStateProperties.BERRIES, Themes.hash(x + k * 7, z, 319) < 0.45F);
         }
         chunk.setBlockState(at, put, false);
         if (last) {
            return;
         }
      }
   }

   private static void cap(ChunkAccess chunk, Look look, Crown c, int bx, int bz, MutableBlockPos at) {
      int x0 = Math.max(bx, (int)Math.floor(c.x - 1.1F * c.wide)), x1 = Math.min(bx + 15, (int)Math.ceil(c.x + 1.1F * c.wide)), z0 = Math.max(bz, (int)Math.floor(c.z - 1.1F * c.wide)), z1 = Math.min(bz + 15, (int)Math.ceil(c.z + 1.1F * c.wide));
      float thick = 1.0F + 0.045F * c.wide;
      for (int x = x0; x <= x1; x++) {
         for (int z = z0; z <= z1; z++) {
            float dx = x + 0.5F - c.x, dz = z + 0.5F - c.z;
            double a = Math.atan2(dz, dx);
            float q = (float)Math.sqrt(dx * dx + dz * dz) / (c.wide * (1.0F + 0.07F * Themes.noise((float)Math.cos(a) * 1.9F, (float)Math.sin(a) * 1.9F, c.salt)));
            if (q > 1.0F) {
               continue;
            }
            // a dome that falls away towards its rim and rolls in under it
            int top = Math.round(c.y - c.high * (float)Math.pow(q, 2.3)), low = Math.round(top - thick - (q > 0.86F ? 0.10F * c.wide * smooth((q - 0.86F) / 0.1F) : 0.0F));
            float spot = Themes.noise(x / (2.2F + 0.1F * c.wide), z / (2.2F + 0.1F * c.wide), c.salt + 1);
            for (int y = top; y >= low; y--) {
               if (free(chunk.getBlockState(at.set(x, y, z)))) {
                  chunk.setBlockState(at, y == top && spot > 0.34F ? look.light : look.leaf, false);
               }
            }
            // gills, and lights between them
            if (q < 0.84F && q > 0.12F) {
               boolean gill = Math.floorMod((int)Math.round(a * (c.wide * 0.55F + 4.0F)), 2) == 0;
               if (gill && chunk.getBlockState(at.set(x, low - 1, z)).isAir()) {
                  chunk.setBlockState(at, Themes.hash(x, z, c.salt + 2) < 0.055F ? look.light : look.wood, false);
               }
               if (Themes.hash(x, z, c.salt + 4) < look.hangs) {
                  strand(chunk, look, x, gill ? low - 2 : low - 1, z, at);
               }
            }
         }
      }
   }

   private static void strand(ChunkAccess chunk, Look look, int x, int y, int z, MutableBlockPos at) {
      int much = 2 + (int)(look.longest * Themes.hash(x, z, 317));
      for (int k = 0; k < much; k++) {
         if (!chunk.getBlockState(at.set(x, y - k, z)).isAir()) {
            return;
         }
         boolean last = k == much - 1 || !chunk.getBlockState(at.set(x, y - k - 1, z)).isAir();
         chunk.setBlockState(at.set(x, y - k, z), (last ? look.tip : look.hang).setValue(BlockStateProperties.BERRIES, Themes.hash(x + k * 7, z, 319) < 0.45F), false);
         if (last) {
            return;
         }
      }
   }

   private static float smooth(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      return t * t * (3.0F - 2.0F * t);
   }

   private static BlockState of(String id, Block other) {
      ResourceLocation key = ResourceLocation.tryParse(id);
      Block block = key != null && BuiltInRegistries.BLOCK.containsKey(key) ? BuiltInRegistries.BLOCK.get(key) : other;
      return block == null ? null : block.defaultBlockState();
   }

   /** Hanging moss ends in a tip, which later versions of the game know by name. */
   private static BlockState tip(BlockState moss, boolean end) {
      if (moss == null || !(moss.getBlock().getStateDefinition().getProperty("tip") instanceof net.minecraft.world.level.block.state.properties.BooleanProperty is)) {
         return moss;
      }
      return moss.setValue(is, end);
   }

   /** Leaves that stay without a log near them. */
   private static BlockState leaves(String id, Block other) {
      BlockState leaf = of(id, other);
      return leaf.hasProperty(BlockStateProperties.PERSISTENT) ? leaf.setValue(BlockStateProperties.PERSISTENT, true) : leaf;
   }
}
