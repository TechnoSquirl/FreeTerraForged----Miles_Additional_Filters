package addterrain.locate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import addterrain.AdditionalTerrain;
import addterrain.arches.Headland;
import addterrain.arches.Headlands;
import addterrain.arches.SeaArches;
import addterrain.glaciers.Finished;
import addterrain.glaciers.Glacier;
import addterrain.glaciers.Glaciers;
import com.mojang.brigadier.CommandDispatcher;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;

/**
 * /additional_terrain locate arch|double|great|lopsided|isle|broken|cave|stack|seacave|sandbar|tombolo|dunes|tidepools|chalk|rockarch|rockbroken|rockstack|rockfallen|karst, or /at with the same words: the nearest one from where the command is given, with a link to go there
 * (a place to stand and look from, facing it). The search runs on its own low-priority thread, never on the server's: finding a
 * glacier plans squares and reads the finished land, which builds tiles (an arch plans squares from the raw land). One search at a time; it gives up past each
 * kind's radius, or after two minutes, and stops with the server.
 */
public final class LocateCommand {
   /** An arch is a great one from so wide an opening on (blocks). */
   static final double GREAT_WIDTH = 40.0;

   /** What can be looked for: its name, what it is called in the answer, the grid it is planned in, how far it is looked for. */
   public enum Kind {
      ARCH("arch", "Sea arch", SeaArches.GRID, 260, 10000, h -> h.kind == Headland.Kind.ARCH),
      DOUBLE("double", "Double sea arch", SeaArches.GRID, 260, 16000, h -> h.openings.length > 1),
      GREAT("great", "Great sea arch", SeaArches.GRID, 260, 24000, h -> h.openings.length > 0 && h.kind == Headland.Kind.ARCH && java.util.Arrays.stream(h.openings).anyMatch(o -> 2 * o.halfWidth() > GREAT_WIDTH)),
      LOPSIDED("lopsided", "Lopsided sea arch", addterrain.stack.Isles.GRID, 340, 16000, h -> h.leaning),
      ISLE("isle", "Island", addterrain.stack.Isles.GRID, 400, 16000, h -> true),
      BROKEN("broken", "Fallen sea arch", SeaArches.GRID, 260, 16000, h -> h.kind == Headland.Kind.BROKEN),
      CAVE("cave", "Sea cave", SeaArches.GRID, 260, 16000, h -> h.kind == Headland.Kind.CAVE),
      STACK("stack", "Sea stack", SeaArches.GRID, 260, 10000, h -> h.kind == Headland.Kind.STACK),
      SEACAVE("seacave", "Sea cave in a cliff", addterrain.arches.SeaCaves.GRID, 100, 16000, h -> true),
      SANDBAR("sandbar", "Sand bar", addterrain.stack.SandBars.GRID, 640, 20000, h -> true),
      TOMBOLO("tombolo", "Tombolo", addterrain.stack.SandBars.GRID, 640, 20000, h -> true),
      DUNES("dunes", "Row of dunes", addterrain.stack.BigPass.LOOK, 0, 20000, h -> true),
      TIDEPOOLS("tidepools", "Group of tide pools", addterrain.stack.TidePools.GRID, 0, 16000, h -> true),
      CHALK("chalk", "Chalk cliff", addterrain.stack.BigPass.LOOK, 0, 24000, h -> true),
      ROCKARCH("rockarch", "Desert arch", addterrain.rocks.DesertRocks.GRID, 20, 24000, h -> true),
      ROCKBROKEN("rockbroken", "Fallen desert arch", addterrain.rocks.DesertRocks.GRID, 20, 24000, h -> true),
      ROCKSTACK("rockstack", "Group of desert stacks", addterrain.rocks.DesertRocks.GRID, 20, 24000, h -> true),
      ROCKFALLEN("rockfallen", "Broken desert stack", addterrain.rocks.DesertRocks.GRID, 20, 24000, h -> true),
      KARST("karst", "Karst tower country", 1, 0, 50000, h -> true);

      final String word, title;
      final int grid, slack, radius;
      final java.util.function.Predicate<Headland> wanted;

      Kind(String word, String title, int grid, int slack, int radius, java.util.function.Predicate<Headland> wanted) {
         this.wanted = wanted;
         this.word = word;
         this.title = title;
         this.grid = grid;
         this.slack = slack;
         this.radius = radius;
      }
   }

   static final long TIME_LIMIT = 120_000_000_000L;
   /** Searches given and not yet answered (they run one after another): at most a few. */
   private static final java.util.concurrent.atomic.AtomicInteger PENDING = new java.util.concurrent.atomic.AtomicInteger();
   static final int MOST_PENDING = 4;
   private static volatile boolean stopping;
   private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(run -> {
      Thread thread = new Thread(run, "additional-terrain-locate");
      thread.setDaemon(true);
      thread.setPriority(Thread.MIN_PRIORITY);
      return thread;
   });

   private LocateCommand() {
   }

   /** The short name: /at arch, /at stack (waterfalls and glaciers: FreeTerraForged's /ftf waterfall and /ftf glacier) (and /at locate ... as the long one has it). */
   public static final String SHORT = "at";

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(Commands.literal(AdditionalTerrain.MOD_ID).requires(s -> s.hasPermission(2)).then(kinds(Commands.literal("locate"))));
      dispatcher.register(kinds(Commands.literal(SHORT).requires(s -> s.hasPermission(2))).then(kinds(Commands.literal("locate"))));
   }

   private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> kinds(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> node) {
      for (Kind kind : Kind.values()) {
         node.then(Commands.literal(kind.word).executes(c -> start(c.getSource(), kind))
            .then(Commands.literal("reset").executes(c -> reset(c.getSource(), kind))));
      }
      return node;
   }

   /** What each player has been shown already, per kind: the next search gives the next nearest one (reset starts again). */
   static final java.util.concurrent.ConcurrentHashMap<String, java.util.Set<Long>> SHOWN = new java.util.concurrent.ConcurrentHashMap<>();

   static java.util.Set<Long> shown(String who, Kind kind) {
      return SHOWN.computeIfAbsent(kind.word + "|" + who, k -> java.util.concurrent.ConcurrentHashMap.newKeySet());
   }

   static long spot(int x, int z) {
      return (long) x << 32 ^ (z & 0xFFFFFFFFL);
   }

   private static int reset(CommandSourceStack source, Kind kind) {
      shown(source.getTextName(), kind).clear();
      source.sendSuccess(() -> Component.literal("Starting again from the nearest " + kind.title.toLowerCase(Locale.ROOT)), false);
      return 1;
   }

   /** The server is stopping: a search still running gives up. */
   public static void stop() {
      stopping = true;
      SHOWN.clear();
   }

   public static void started() {
      stopping = false;
   }

   private static GeneratorContext context(CommandSourceStack source) {
      if ((Object) source.getLevel().getChunkSource().randomState() instanceof FTFRandomState ftf) {
         return ftf.generatorContext();
      }
      return null;
   }

   private static int start(CommandSourceStack source, Kind kind) {
      GeneratorContext context = context(source);
      if (context == null) {
         source.sendFailure(Component.literal("This world is not made by FreeTerraForged"));
         return 0;
      }
      Search<?> search = search(context, kind, shown(source.getTextName(), kind));
      if (search == null) {
         source.sendFailure(Component.literal((kind == Kind.KARST ? "Karst towers" : kind.title + "s") + " are switched off in this world (Additional Features)"));
         return 0;
      }
      if (PENDING.incrementAndGet() > MOST_PENDING) {
         PENDING.decrementAndGet();
         source.sendFailure(Component.literal("Still looking for other things: try again when those are done"));
         return 0;
      }
      int x = (int) Math.floor(source.getPosition().x), z = (int) Math.floor(source.getPosition().z);
      MinecraftServer server = source.getServer();
      source.sendSuccess(() -> Component.literal("Looking for the nearest " + kind.title.toLowerCase(Locale.ROOT) + " (in the background)..."), false);
      try {
         WORKER.execute(() -> {
            Component answer;
            boolean ok = false;
            try {
               long t0 = System.nanoTime();
               Answer a;
               try {
                  a = search.run(x, z, t0 + TIME_LIMIT);
               } catch (Glaciers.NotKnownYet e) {
                  a = new Answer(false, Component.literal("The world's climate is not known yet: try again in a moment"));
               }
               ok = a.ok;
               answer = a.text;
               AdditionalTerrain.LOG.info("Additional Terrain: locate {} from {} {}: {} ({} ms)", kind.word, x, z, a.text.getString(), (System.nanoTime() - t0) / 1000000L);
            } catch (Throwable t) {
               AdditionalTerrain.LOG.warn("Additional Terrain: locate {} failed: {}", kind.word, t.toString());
               answer = Component.literal("Could not look for " + kind.word + "s: " + t);
            } finally {
               PENDING.decrementAndGet();
            }
            Component said = answer;
            boolean good = ok;
            server.execute(() -> {
               if (good) {
                  source.sendSuccess(() -> said, false);
               } else {
                  source.sendFailure(said);
               }
            });
         });
      } catch (Throwable t) {
         PENDING.decrementAndGet();
         source.sendFailure(Component.literal("Could not start the search: " + t));
         return 0;
      }
      return 1;
   }

   record Answer(boolean ok, Component text) {
   }

   /** One kind's search in one world. */
   interface Search<T> {
      Answer run(int x, int z, long deadline);
   }

   /** The top (x, height, z) of a tower in the nearest karst country that is none of those given before, or null. */
   interface Towers {
      int[] nearest(int x, int z, java.util.List<int[]> given);
   }

   static Search<?> karst(Towers towers, int sea, java.util.Set<Long> seen) {
      return (x, z, deadline) -> {
         int[] at = towers.nearest(x, z, seen.stream().map(k -> new int[] {(int) (k >> 32), 0, (int) (long) k}).toList());
         if (at == null) {
            return new Answer(false, Component.literal(String.format(Locale.ROOT, "No karst within %,d blocks", Kind.KARST.radius)));
         }
         seen.add(spot(at[0], at[2]));
         String go = String.format(Locale.ROOT, "/tp @s %d %d %d", at[0], sea + 100, at[2]);
         return new Answer(true, Component.literal(String.format(Locale.ROOT, "%s %,d blocks away ", Kind.KARST.title, Math.round(Math.hypot(at[0] - x, at[2] - z))))
            .append(link("[" + at[0] + " ~ " + at[2] + "]", go)));
      };
   }

   private static Search<?> search(GeneratorContext context, Kind kind, java.util.Set<Long> seen) {
      int sea = context.preset.world().properties.seaLevel - 1;
      Finished land = addterrain.glaciers.GlacierHooks.finished(context, sea);
      addterrain.stack.BigPass big = SeaArches.of(context) == null ? null : addterrain.stack.BigPass.of(context);
      switch (kind) {
         case KARST -> {
            addterrain.biomes.karst.Karst karst = addterrain.biomes.karst.KarstAddon.of(context);
            return karst == null ? null : karst(karst::nearest, sea, seen);
         }
         case ROCKARCH, ROCKBROKEN, ROCKSTACK, ROCKFALLEN -> {
            addterrain.rocks.DesertRocks rocks = addterrain.rocks.DesertRocks.of(context);
            return rocks == null ? null : (x, z, deadline) -> {
               Rings.Result<addterrain.rocks.DesertRock> r = Rings.nearest(x, z, kind.grid, kind.slack, kind.radius, (gx, gz) -> List.of(rocks.square(gx, gz)),
                  f -> new int[] {f.x, f.z}, f -> !("ROCK" + f.kind.name()).equals(kind.name()) || seen.contains(spot(f.x, f.z)), () -> stopping, System::nanoTime, deadline);
               if (r.found() != null) {
                  seen.add(spot(r.found().x, r.found().z));
               }
               return answer(kind, x, z, r, f -> {
                  int[] from = f.place(0.0, 40.0 + 0.7 * f.height);
                  int[] at = facing(sea, from, new int[] {f.x, f.z}, 0);
                  at[1] = Math.max(land.ground(from[0], from[1]) + 3, f.baseY + 6);
                  return at;
               }, f -> String.format(Locale.ROOT, "%s (again for the next one; /at %s reset starts over)", f, kind.word));
            };
         }
         case SEACAVE -> {
            addterrain.arches.SeaCaves caves = big == null ? null : big.seaCaves();
            return caves == null ? null : (x, z, deadline) -> {
               Rings.Result<addterrain.arches.SeaCave> r = Rings.nearest(x, z, kind.grid, kind.slack, kind.radius, (gx, gz) -> List.of(caves.square(gx, gz)),
                  c -> c.at(0.0), c -> seen.contains(spot(c.at(0.0)[0], c.at(0.0)[1])), () -> stopping, System::nanoTime, deadline);
               if (r.found() != null) {
                  seen.add(spot(r.found().at(0.0)[0], r.found().at(0.0)[1]));
               }
               return answer(kind, x, z, r, c -> facing(sea, c.at(-26.0), c.at(0.0), 5),
                  c -> String.format(Locale.ROOT, "%s (again for the next one; /at %s reset starts over)", c, kind.word));
            };
         }
         case ISLE -> {
            addterrain.stack.Isles isles = big == null ? null : big.isles();
            return isles == null ? null : (x, z, deadline) -> {
               Rings.Result<addterrain.stack.Isle> r = Rings.nearest(x, z, kind.grid, kind.slack, kind.radius, (gx, gz) -> List.of(isles.square(gx, gz)),
                  i -> new int[] {i.x, i.z}, i -> seen.contains(spot(i.x, i.z)), () -> stopping, System::nanoTime, deadline);
               if (r.found() != null) {
                  seen.add(spot(r.found().x, r.found().z));
               }
               return answer(kind, x, z, r, i -> facing(sea, new int[] {i.maxX, i.maxZ}, new int[] {i.x, i.z}, 45),
                  i -> String.format(Locale.ROOT, "%s (again for the next one; /at %s reset starts over)", i, kind.word));
            };
         }
         case SANDBAR, DUNES, TIDEPOOLS, CHALK -> {
            return big == null || big.shoals() == null ? null : (x, z, deadline) -> {
               Rings.Result<int[]> r = Rings.nearest(x, z, kind.grid, 0, kind.radius, (gx, gz) -> {
                  addterrain.stack.TidePools.Platform pools = kind == Kind.TIDEPOOLS ? big.tidePools().square(gx, gz) : null;
                  int[] sand = kind == Kind.SANDBAR ? big.sandIn(gx, gz) : kind == Kind.DUNES ? big.dunesIn(gx, gz) : kind == Kind.CHALK ? big.chalkIn(gx, gz) : pools == null ? null : new int[] {pools.x(), pools.z()};
                  return sand == null ? List.<int[]>of() : List.of(sand);
               }, s -> s, s -> seen.contains(spot(s[0], s[1])), () -> stopping, System::nanoTime, deadline);
               if (r.found() != null) {
                  seen.add(spot(r.found()[0], r.found()[1]));
               }
               if (kind != Kind.SANDBAR) {
                  // from the sea's side, near by
                  int off = kind == Kind.CHALK ? 60 : 26;
                  return answer(kind, x, z, r, s -> {
                     float e = 12.0F, dx = big.shore().distance(s[0] + e, s[1]) - big.shore().distance(s[0] - e, s[1]), dz = big.shore().distance(s[0], s[1] + e) - big.shore().distance(s[0], s[1] - e);
                     double len = Math.max(1.0, Math.hypot(dx, dz));
                     return facing(sea, new int[] {(int) Math.round(s[0] - off * dx / len), (int) Math.round(s[1] - off * dz / len)}, s, 14);
                  }, s -> String.format(Locale.ROOT, "at %d %d (again for the next one; /at %s reset starts over)", s[0], s[1], kind.word));
               }
               return answer(kind, x, z, r, s -> facing(sea, new int[] {s[0] - 70, s[1] - 70}, s, 45),
                  s -> String.format(Locale.ROOT, "at %d %d (again for the next one; /at %s reset starts over)", s[0], s[1], kind.word));
            };
         }
         case TOMBOLO -> {
            addterrain.stack.SandBars bars = big == null ? null : big.sandBars();
            return bars == null ? null : (x, z, deadline) -> {
               Rings.Result<addterrain.stack.SandBar> r = Rings.nearest(x, z, kind.grid, kind.slack, kind.radius, (gx, gz) -> List.of(bars.square(gx, gz)),
                  addterrain.stack.SandBar::middle, b -> seen.contains(spot(b.middle()[0], b.middle()[1])), () -> stopping,
                  System::nanoTime, deadline);
               if (r.found() != null) {
                  seen.add(spot(r.found().middle()[0], r.found().middle()[1]));
               }
               return answer(kind, x, z, r, b -> facing(sea, new int[] {b.middle()[0] - 70, b.middle()[1] - 70}, b.middle(), 45),
                  b -> String.format(Locale.ROOT, "%s (again for the next one; /at %s reset starts over)", b, kind.word));
            };
         }
         default -> {
            Headlands arches = SeaArches.of(context);
            if (arches == null) {
               return null;
            }
            return (x, z, deadline) -> {
               // (only one with open sea beside it in the finished land)
               Rings.Result<Headland> r = Rings.fitting(off -> Rings.nearest(x, z, kind.grid, kind.slack, kind.radius, (gx, gz) -> kind == Kind.LOPSIDED ? onIsles(big, gx, gz) : kind == Kind.ARCH || kind == Kind.GREAT ? andOnIsles(big, arches.square(gx, gz), gx, gz) : List.of(arches.square(gx, gz)),
                  f -> new int[] {f.x, f.z}, f -> !kind.wanted.test(f) || off.test(f) || seen.contains(spot(f.x, f.z)), () -> stopping, System::nanoTime, deadline),
                  f -> Spots.fromSea(land, f) != null);
               if (r.found() != null) {
                  seen.add(spot(r.found().x, r.found().z));
               }
               return answer(kind, x, z, r, f -> Spots.fromSea(land, f),
                  f -> String.format(Locale.ROOT, "at %d, %d, %d high, %s (again for the next one; /at %s reset starts over)", f.x, f.z, f.height,
                     f.kind.name().toLowerCase(Locale.ROOT), kind.word));
            };
         }
      }
   }

   /** The arch on the island of a square, if one is there. */
   private static List<Headland> onIsles(addterrain.stack.BigPass big, int gx, int gz) {
      addterrain.stack.Isle[] isles = big.isles().square(gx, gz);
      return isles.length == 0 || isles[0].arch == null ? List.of() : List.of(isles[0].arch);
   }

   /** The arches of a square of the coast, and those of islands that stand in it. */
   private static List<Headland> andOnIsles(addterrain.stack.BigPass big, Headland[] coast, int gx, int gz) {
      int g = SeaArches.GRID;
      List<Headland> all = new java.util.ArrayList<>(List.of(coast));
      for (Headland h : big.isles().arches(gx * g, gz * g, gx * g + g - 1, gz * g + g - 1)) {
         if (Math.floorDiv(h.x, g) == gx && Math.floorDiv(h.z, g) == gz) {
            all.add(h);
         }
      }
      return all;
   }

   /** A place so high over the sea, facing another: x, y, z and the way to look. */
   static int[] facing(int sea, int[] from, int[] to, int up) {
      return new int[] {from[0], sea + up, from[1], (int) Math.round(Math.toDegrees(Math.atan2(-(to[0] - from[0]), to[1] - from[1])))};
   }

   private static <T> Answer answer(Kind kind, int x, int z, Rings.Result<T> r, java.util.function.Function<T, int[]> spot,
                                    java.util.function.Function<T, String> about) {
      String what = kind.title.toLowerCase(Locale.ROOT);
      switch (r.outcome()) {
         case STOPPED -> {
            return new Answer(false, Component.literal("The search for a " + what + " was stopped"));
         }
         case NONE_WITHIN -> {
            return new Answer(false, Component.literal(String.format(Locale.ROOT, "No %s within %,d blocks (%d squares looked at)", what, kind.radius, r.squares())));
         }
         case TIMED_OUT -> {
            if (r.found() == null) {
               return new Answer(false, Component.literal(String.format(Locale.ROOT, "Gave up looking for a %s after %d s (%d squares looked at): none so far",
                  what, TIME_LIMIT / 1000000000L, r.squares())));
            }
         }
         default -> {
         }
      }
      T found = r.found();
      int[] at = spot.apply(found);
      String go = String.format(Locale.ROOT, "/tp @s %d %d %d %d 10", at[0], at[1], at[2], at[3]);
      String head = String.format(Locale.ROOT, "%s %,d blocks away, %s%s ", kind.title, Math.round(r.distance()), about.apply(found),
         r.outcome() == Rings.Outcome.TIMED_OUT ? " (the nearest found before the time ran out)" : "");
      return new Answer(true, Component.literal(head).append(link("[" + at[0] + " " + at[1] + " " + at[2] + "]", go)));
   }

   private static Component link(String said, String go) {
      return Component.literal(said).withStyle(style -> style.withColor(ChatFormatting.GREEN)
         .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, go))
         .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to go there and look at it: " + go))));
   }

   /** Places to stand and look from (finished land, read off the server's thread). */
   static final class Spots {
      private Spots() {
      }

      /**
       * Below a waterfall: on dry ground some 18 to 30 blocks from its lip, the lowest such place round it (downstream), facing the
       * lip.
       */
      static int[] below(Finished land, int x, int z) {
         int[] best = null;
         int low = Integer.MAX_VALUE;
         for (int r = 18; r <= 30 && best == null; r += 6) {
            for (int k = 0; k < 24; k++) {
               double a = k * Math.PI / 12.0;
               int px = x + (int) Math.round(r * Math.cos(a)), pz = z + (int) Math.round(r * Math.sin(a));
               if (land.hisWater(px, pz) != Finished.NONE) {
                  continue;
               }
               int g = land.ground(px, pz);
               if (g > land.seaTop() && g < low) {
                  low = g;
                  best = new int[] {px, g + 2, pz, yaw(px, pz, x, z)};
               }
            }
         }
         return best != null ? best : new int[] {x, land.ground(x, z) + 3, z, 0};
      }

      /**
       * By a rock in the sea: on dry land within some 70 blocks, as near 35 blocks off as can be (the whole rock in view), facing it;
       * over the water beside it where there is no land near.
       */
      static int[] by(Finished land, int x, int z, int seaY) {
         int[] best = null;
         double off = Double.MAX_VALUE;
         for (int r = 20; r <= 70; r += 5) {
            for (int k = 0; k < 32; k++) {
               double a = k * Math.PI / 16.0;
               int px = x + (int) Math.round(r * Math.cos(a)), pz = z + (int) Math.round(r * Math.sin(a));
               int g = land.ground(px, pz);
               if (g <= seaY || land.hisWater(px, pz) != Finished.NONE || g > seaY + 40) {
                  continue;
               }
               double d = Math.abs(r - 35.0);
               if (d < off) {
                  off = d;
                  best = new int[] {px, g + 2, pz, yaw(px, pz, x, z)};
               }
            }
         }
         return best != null ? best : new int[] {x + 30, seaY + 2, z, yaw(x + 30, z, x, z)};
      }

      /**
       * Out on the water off a headland's side, some 34 blocks from its arch or stack, facing it (through the opening), on whichever
       * side is open sea; null where neither is.
       */
      static int[] fromSea(Finished land, Headland f) {
         for (int side : new int[] {1, -1}) {
            int[] p = f.lookFrom(side, 34.0);
            boolean sea = true;
            for (int k = 0; k <= 4 && sea; k++) {
               int[] q = f.lookFrom(side, 18.0 + 4.0 * k);
               sea = land.ground(q[0], q[1]) <= f.seaY;
            }
            if (sea) {
               return new int[] {p[0], f.seaY + 3, p[1], yaw(p[0], p[1], f.x, f.z)};
            }
         }
         return null;
      }

      /** The yaw that faces from (fx, fz) towards (tx, tz) (0 south, 90 west). */
      static int yaw(int fx, int fz, int tx, int tz) {
         return (int) Math.round(Math.toDegrees(Math.atan2(-(tx - fx), tz - fz)));
      }
   }

   /** For tests: the kinds' words in order. */
   static List<String> words() {
      List<String> out = new ArrayList<>();
      for (Kind k : Kind.values()) {
         out.add(k.word);
      }
      return out;
   }
}
