package addterrain.stack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import addterrain.stack.filter.TerrainStack;
import addterrain.stack.types.TerrainTypes;

/**
 * The terrain filter stack's settings for one world, kept in our own world pack (WorldSettings), never in FreeTerraForged's preset.
 * Ported from our fork's FilterSettings without its rivers, glaciers and test plots; the fork's "filters" block of a preset reads
 * as it is (fields we no longer know are passed over), so a world's settings can be imported from it once.
 */
public class FilterSettings {
   public static final Codec<FilterSettings> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               Codec.unboundedMap(Codec.STRING, FilterSettings.StackEntry.CODEC).optionalFieldOf("stack").forGetter(o -> Optional.of(o.activeStack())),
               Codec.STRING.listOf().optionalFieldOf("order", List.of()).forGetter(o -> o.runOrder()),
               Codec.BOOL.optionalFieldOf("erosionLast", false).forGetter(o -> true),
               Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("presets", Map.of()).forGetter(o -> new TreeMap<>(o.presets)),
               Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("presetNames", Map.of()).forGetter(o -> new TreeMap<>(o.presetNames)),
               Codec.STRING.listOf().optionalFieldOf("presetsOff", List.of()).forGetter(o -> List.copyOf(new TreeSet<>(o.presetsOff))),
               Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("land", Map.of()).forGetter(o -> new TreeMap<>(o.land)),
               Codec.unboundedMap(Codec.STRING, FilterSettings.Pick.CODEC.listOf()).optionalFieldOf("picks", Map.of()).forGetter(o -> o.storedPicks()),
               Codec.BOOL.optionalFieldOf("split", false).forGetter(o -> o.split),
               FilterSettings.Extras.CODEC.optionalFieldOf("extras").forGetter(o -> Optional.of(o.extras)),
               Codec.BOOL.optionalFieldOf("enabled").forGetter(o -> Optional.of(o.enabled)),
               TerrainTypes.CODEC.optionalFieldOf("types").forGetter(o -> Optional.ofNullable(o.types))
            )
            .apply(instance, (stack, order, erosionLast, presets, presetNames, presetsOff, land, picks, split, extras, enabled, types) -> {
               FilterSettings settings = new FilterSettings();
               stack.ifPresent(settings.stack::putAll);
               // saved before erosion ran last by default: the erosion and sediment filters are moved to the end once,
               // after which the order is kept exactly as set (a filter can be moved after them on purpose)
               settings.order.addAll(erosionLast ? order : TerrainStack.erosionLast(order));
               presets.forEach((group, count) -> settings.presetCount(group, count));
               settings.presetNames.putAll(presetNames);
               settings.presetsOff.addAll(presetsOff);
               settings.land.putAll(land);
               settings.split = split;
               picks.forEach((where, list) -> settings.picks.put(where, new ArrayList<>(list.stream().map(FilterSettings.Pick::copy).toList())));
               // a preset with a filter stack from before the extras could be switched was made with all there were then
               settings.extras = extras.orElseGet(() -> stack.isPresent() ? new FilterSettings.Extras(true, true, true, true, false) : settings.extras);
               settings.enabled = enabled.orElse(stack.isPresent());
               settings.types = types.orElse(null);
               return settings;
            })
   );
   /** The terrain filter stack, by filter id. A filter that is missing or has strength 0 does nothing. */
   public final Map<String, FilterSettings.StackEntry> stack = new LinkedHashMap<>();

   /** The order the filters run in, where it has been changed: stack keys, first to last. Filters not listed keep their usual place after these. */
   public final List<String> order = new ArrayList<>();

   /** How many presets a climate may have, the first (its usual filters) included. */
   public static final int PRESETS = 64;
   /**
    * How many presets each climate has, where more than one: each mountain range of that climate, whole, takes one of
    * them at random (MountainRanges, TerrainStack.slotGrid). Preset 1 is the climate's usual filters; the filters of preset n are kept in the
    * stack under the climate's name with "~n" after it ("cold_dry~2@mountains/ridged").
    */
   public final Map<String, Integer> presets = new HashMap<>();
   public FilterSettings.Extras extras = new FilterSettings.Extras(true, true, true, true, true);
   /**
    * The one switch for all of this. Off, everything set here is kept and none of it acts (see {@link #acting}).
    */
   public boolean enabled;

   /**
    * The terrain types of the Additional Terrain page (on/off, rarity, sprinkle, climates, ground), or null for settings made before
    * there were types: those act as they were made (TypeStack gives every climate its own filters).
    */
   public TerrainTypes types;

   /** The types these settings act with: their own, else the presets' as a new world starts with them. */
   public TerrainTypes typesOrDefault() {
      return this.types != null ? this.types : TerrainTypes.fromPicks(this);
   }

   /** Switches everything on; where nothing at all is set, the extras are. */
   public void enable() {
      this.enabled = true;
      Extras e = this.extras;
      if (!e.landFixes && !e.gullies && !e.rockBeds && !e.biomes && !e.cliffs && this.runOrder().isEmpty() && this.land.isEmpty()
         && this.picks.values().stream().flatMap(List::stream).noneMatch(pick -> pick.on)) {
         this.extras = new Extras(true, true, true, true, true);
      }
   }

   /** These settings as a world is made with them: where they are switched off, nothing is left. */
   public FilterSettings acting() {
      if (this.enabled) {
         return this;
      }
      FilterSettings left = new FilterSettings();
      left.extras = new Extras(false);
      return left;
   }

   /** What the presets are called, and those not to be given to any range for now, by their names in the stack (presetGroup). */
   public final Map<String, String> presetNames = new HashMap<>();
   public final Set<String> presetsOff = new HashSet<>();
   /** The real place whose land a preset has (RealLand), by the preset's name in the stack; none: the terrain's own land. */
   public final Map<String, String> land = new HashMap<>();

   /**
    * The presets a climate may choose from, for each kind of ground, by the place's name in the stack ("cold_dry@mountains",
    * "cold_dry" for everywhere). Each mountain range with the low ground round it draws one of those switched on for every kind of
    * ground (forWorld); where none is, the climate's own filters of that kind of ground act.
    */
   public final Map<String, List<Pick>> picks = new LinkedHashMap<>();

   /** One preset: its filters, and the land that goes with it (a place of RealLand, or "" for the terrain's own). */
   public static final class Pick {
      public static final Codec<Pick> CODEC = RecordCodecBuilder.create(
         instance -> instance.group(
                  Codec.STRING.fieldOf("name").forGetter(o -> o.name),
                  Codec.BOOL.optionalFieldOf("on", true).forGetter(o -> o.on),
                  Codec.STRING.optionalFieldOf("land", "").forGetter(o -> o.land),
                  Codec.unboundedMap(Codec.STRING, FilterSettings.StackEntry.CODEC).optionalFieldOf("filters", Map.of()).forGetter(o -> o.filters)
               )
               .apply(instance, Pick::new)
      );
      public final String name;
      public boolean on;
      public final String land;
      public final Map<String, FilterSettings.StackEntry> filters = new LinkedHashMap<>();

      public Pick(String name, boolean on, String land, Map<String, FilterSettings.StackEntry> filters) {
         this.name = name;
         this.on = on;
         this.land = land == null ? "" : land;
         filters.forEach((kind, entry) -> this.filters.put(kind, entry.copy()));
      }

      public Pick copy() {
         return new Pick(this.name, this.on, this.land, this.filters);
      }
   }

   private static final String[] GROUNDS = {"everywhere", "mountains", "lowlands", "steep", "flat"};

   /** A climate's kind of ground as the stack and the picks name it. */
   public static String ground(String group, String zone) {
      return zone.equals("everywhere") ? group : group + "@" + zone;
   }

   /** Mountains that go on for many kilometres draw a preset for every stretch of them (MountainRanges), not one for all. */
   public boolean split;

   public List<Pick> picks(String group, String zone) {
      return this.picks.getOrDefault(ground(group, zone), List.of());
   }

   private Map<String, List<Pick>> storedPicks() {
      Map<String, List<Pick>> stored = new TreeMap<>();
      this.picks.forEach((where, list) -> {
         if (!list.isEmpty()) {
            stored.put(where, List.copyOf(list));
         }
      });
      return stored;
   }

   /** Whether a preset's land is that of a real place: the climate's own filters were not made for it. */
   private static boolean real(String land) {
      return land != null && !land.isEmpty() && !land.startsWith("made_");
   }

   /**
    * These settings with every climate's presets drawn up as whole sets, one for a range to draw each (presets, TerrainStack.slotGrid):
    * a set has one preset for every kind of ground, and the climate's own filters where none is switched on.
    */
   public FilterSettings forWorld() {
      if (this.picks.values().stream().noneMatch(list -> list.stream().anyMatch(p -> p.on))) {
         return this;
      }
      FilterSettings out = this.copy();
      out.picks.clear();
      String[] groups = TerrainStack.GROUPS;
      for (int g = 1; g < groups.length; g++) {
         String group = groups[g];
         List<List<Pick>> from = new ArrayList<>();
         for (String zone : GROUNDS) {
            from.add(this.picks(group, zone).stream().filter(p -> p.on).limit(PRESETS).toList());
         }
         // the mountains' come round in turn, the others beside them another each time
         int first = Math.max(1, from.get(1).size()), all = first, most = 1;
         for (int z = 0; z < GROUNDS.length; z++) {
            if (z != 1 && !from.get(z).isEmpty()) {
               all = Math.min(PRESETS * PRESETS, all * from.get(z).size());
               most = Math.max(most, from.get(z).size());
            }
         }
         if (all == 1 && from.stream().allMatch(List::isEmpty)) {
            continue;
         }
         int sets = Math.max(Math.min(all, PRESETS / first * first), Math.min(PRESETS, most));
         for (int s = Math.max(sets, out.presetCount(group)) - 1; s >= 0; s--) {
            out.clearPreset(group, s);
         }
         out.presetCount(group, sets);
         for (int s = 0; s < sets; s++) {
            String name = presetGroup(group, s);
            Pick[] has = new Pick[GROUNDS.length];
            StringBuilder title = new StringBuilder();
            for (int z = 0; z < GROUNDS.length; z++) {
               List<Pick> list = from.get(z);
               if (!list.isEmpty()) {
                  has[z] = list.get(z == 1 ? s % first : (s % first + s / first) % list.size());
                  title.append(title.length() == 0 ? "" : ", ").append(has[z].name).append(z == 0 ? "" : " " + GROUNDS[z]);
               }
            }
            out.presetNames.put(name, title.toString());
            String land = has[1] != null ? has[1].land : has[0] != null ? has[0].land : this.land.getOrDefault(group, "");
            String low = has[2] != null ? has[2].land : this.land.getOrDefault(group + "@lowlands", "");
            if (!land.isEmpty()) {
               out.land.put(name, land);
            }
            if (!low.isEmpty()) {
               out.land.put(name + "@lowlands", low);
            }
            for (int z = 0; z < GROUNDS.length; z++) {
               String own = ground(group, GROUNDS[z]) + "/", mine = ground(name, GROUNDS[z]) + "/", zone = GROUNDS[z];
               if (has[z] != null) {
                  has[z].filters.forEach((kind, entry) -> {
                     FilterSettings.StackEntry e = entry.copy();
                     e.where = zone;
                     out.stack.put(mine + kind, e);
                  });
               } else if (has[1] == null || !real(land)) {
                  this.stack.forEach((key, entry) -> {
                     if (key.startsWith(own)) {
                        out.stack.put(mine + key.substring(own.length()), entry.copy());
                     }
                  });
               }
            }
            // what the climate's own filters are ordered by orders the same filters of a preset
            for (String key : this.order) {
               if (key.startsWith(group + "/") || key.startsWith(group + "@")) {
                  String mine = name + key.substring(group.length());
                  if (out.stack.containsKey(mine)) {
                     out.order.add(mine);
                  }
               }
            }
         }
      }
      return out;
   }

   /** Presets as they were kept before each kind of ground had its own (a climate's "~2", "~3"...) become such; a world made with them is the same. */
   public void toPicks() {
      if (this.presets.isEmpty() || !this.picks.isEmpty()) {
         return;
      }
      for (String group : new ArrayList<>(this.presets.keySet())) {
         int count = this.presetCount(group);
         for (int s = 0; s < count; s++) {
            String name = presetGroup(group, s);
            for (String zone : GROUNDS) {
               String head = ground(name, zone) + "/";
               Map<String, FilterSettings.StackEntry> filters = new LinkedHashMap<>();
               this.stack.forEach((key, entry) -> {
                  if (key.startsWith(head) && entry.strength > 0.0F) {
                     filters.put(key.substring(head.length()), entry);
                  }
               });
               if (zone.equals("mountains") || s > 0 && !filters.isEmpty()) {
                  this.picks.computeIfAbsent(ground(group, zone), k -> new ArrayList<>()).add(new Pick(
                     this.presetName(group, s), zone.equals("mountains") && this.presetOn(group, s), zone.equals("mountains") ? this.land.getOrDefault(name, "") : "", filters));
               }
            }
         }
         for (int s = count - 1; s > 0; s--) {
            this.clearPreset(group, s);
         }
         this.presetNames.remove(group);
         this.presetsOff.remove(group);
         this.presetCount(group, 1);
      }
   }

   public String presetName(String group, int slot) {
      return this.presetNames.getOrDefault(presetGroup(group, slot), slot == 0 ? "Own filters" : "Preset " + (slot + 1));
   }

   public boolean presetOn(String group, int slot) {
      return !this.presetsOff.contains(presetGroup(group, slot));
   }

   public int presetCount(String group) {
      return Math.max(1, Math.min(PRESETS, this.presets.getOrDefault(group, 1)));
   }

   public void presetCount(String group, int count) {
      if (count <= 1 || group.equals("all")) {
         this.presets.remove(group);
      } else {
         this.presets.put(group, Math.min(PRESETS, count));
      }
   }

   /** The name a climate's preset goes by in the stack: the climate's own for the first (0), "cold_dry~2" for the second. */
   public static String presetGroup(String group, int slot) {
      return slot <= 0 ? group : group + "~" + (slot + 1);
   }

   public void clearPreset(String group, int slot) {
      String name = presetGroup(group, slot);
      this.presetNames.remove(name);
      this.land.remove(name);
      this.land.remove(name + "@lowlands");
      this.presetsOff.remove(name);
      this.stack.keySet().removeIf(k -> k.startsWith(name + "/") || k.startsWith(name + "@"));
      this.order.removeIf(k -> k.startsWith(name + "/") || k.startsWith(name + "@"));
   }

   /** Every filter that is switched on, in the order it runs. */
   public List<String> runOrder() {
      List<String> keys = new ArrayList<>();
      String[] groups = TerrainStack.GROUPS;
      String[] zones = TerrainStack.ZONES;

      for (int gs = 0; gs < groups.length * PRESETS; gs++) {
         int g = gs % groups.length;
         int slot = gs / groups.length;
         if (slot >= this.presetCount(groups[g])) {
            continue;
         }
         for (int zone = 0; zone < zones.length; zone++) {
            for (TerrainStack.Kind kind : TerrainStack.Kind.values()) {
               String key = presetGroup(groups[g], slot) + (zone == 0 ? "" : "@" + zones[zone]) + "/" + kind.id();
               FilterSettings.StackEntry entry = this.stack.get(key);
               if (entry == null && gs == 0 && zone == 0) {
                  key = kind.id();
                  entry = this.stack.get(key);
               }

               if (entry != null && entry.strength > 0.0F) {
                  keys.add(key);
               }
            }
         }
      }

      if (!this.order.isEmpty()) {
         Map<String, Integer> rank = new HashMap<>();
         for (int i = 0; i < this.order.size(); i++) {
            rank.putIfAbsent(this.order.get(i), i);
         }

         List<String> usual = new ArrayList<>(keys);
         keys.sort(Comparator.<String>comparingInt(k -> rank.getOrDefault(k, Integer.MAX_VALUE)).thenComparingInt(usual::indexOf));
         // a filter switched on since the order was set joins in front of the first erosion or sediment filter, or at
         // the end if it is one itself, so erosion keeps running last unless something was moved after it on purpose
         List<String> placed = new ArrayList<>();
         List<String> newEarly = new ArrayList<>();
         List<String> newLate = new ArrayList<>();
         for (String k : keys) {
            if (rank.containsKey(k)) {
               placed.add(k);
            } else {
               (late(k) ? newLate : newEarly).add(k);
            }
         }

         int at = placed.size();
         for (int i = 0; i < placed.size(); i++) {
            if (late(placed.get(i))) {
               at = i;
               break;
            }
         }

         placed.addAll(at, newEarly);
         placed.addAll(newLate);
         return placed;
      }

      return TerrainStack.erosionLast(keys);
   }

   /** Moves a filter one place earlier (-1) or later (+1) among the filters whose key starts the same way, that is, of the same climate and zone. */
   public void move(String key, int direction) {
      List<String> run = this.runOrder();
      int from = run.indexOf(key);
      String view = key.contains("/") ? key.substring(0, key.indexOf('/') + 1) : "";

      for (int to = from + direction; from >= 0 && to >= 0 && to < run.size(); to += direction) {
         String other = run.get(to);
         if ((other.contains("/") ? other.substring(0, other.indexOf('/') + 1) : "").equals(view)) {
            run.set(from, other);
            run.set(to, key);
            this.order.clear();
            this.order.addAll(run);
            return;
         }
      }
   }

   private static boolean late(String key) {
      String id = key.substring(key.indexOf('/') + 1);
      for (TerrainStack.Kind k : TerrainStack.Kind.values()) {
         if (k.id().equals(id)) {
            return TerrainStack.lastKind(k);
         }
      }

      return false;
   }

   public FilterSettings.StackEntry stackEntry(String id) {
      return this.stack.computeIfAbsent(id, k -> new FilterSettings.StackEntry(0.0F, 0.5F, 0.5F, "everywhere"));
   }

   /** The entry of one filter in one group and one zone ("everywhere", "mountains", "lowlands", "steep", "flat"). */
   public FilterSettings.StackEntry stackEntry(String group, String zone, String id) {
      if (zone.equals("everywhere")) {
         FilterSettings.StackEntry e = this.stackEntry(group, id);
         return e;
      }

      return this.stack.computeIfAbsent(group + "@" + zone + "/" + id, k -> new FilterSettings.StackEntry(0.0F, 0.5F, 0.5F, zone));
   }

   /** The entry of one filter in one group: "all", or a climate such as "hot_dry". */
   public FilterSettings.StackEntry stackEntry(String group, String id) {
      if (group.equals("all") && this.stack.containsKey(id) && !this.stack.containsKey("all/" + id)) {
         // an entry saved before the filters were grouped
         this.stack.put("all/" + id, this.stack.remove(id));
      }

      return this.stackEntry(group + "/" + id);
   }

   private Map<String, FilterSettings.StackEntry> activeStack() {
      Map<String, FilterSettings.StackEntry> active = new LinkedHashMap<>();
      this.stack.forEach((id, entry) -> {
         if (entry.strength > 0.0F) {
            active.put(id, entry);
         }
      });
      return active;
   }

   /** One filter of the stack. */
   public static class StackEntry {
      /** One step of the chain that reshapes a filter's mask: what it does and two settings, each 0 to 1. */
      public static class Effect {
         public static final Codec<Effect> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                  Codec.STRING.fieldOf("type").forGetter(o -> o.type),
                  Codec.FLOAT.optionalFieldOf("a", 0.5F).forGetter(o -> o.a),
                  Codec.FLOAT.optionalFieldOf("b", 0.5F).forGetter(o -> o.b)
               )
               .apply(instance, Effect::new)
         );
         public String type;
         public float a;
         public float b;

         public Effect(String type, float a, float b) {
            this.type = type;
            this.a = a;
            this.b = b;
         }
      }

      private record Extra(Map<String, Float> params, List<Effect> effects, boolean off) {
         static final MapCodec<Extra> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                  Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("params", Map.of()).forGetter(Extra::params),
                  Effect.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(Extra::effects),
                  Codec.BOOL.optionalFieldOf("off", false).forGetter(Extra::off)
               )
               .apply(instance, Extra::new)
         );
      }

      /** A filter's own named settings, in the units its sliders show (blocks, degrees, counts). Those not set take the filter's defaults. */
      public final Map<String, Float> params = new HashMap<>();
      /** Reshapes the mask that says where the filter acts, one step after the other. */
      public final List<Effect> effects = new ArrayList<>();

      /** Takes over the other entry's scale shares, combine mode, named settings and mask effects. */
      public void takeRest(FilterSettings.StackEntry from) {
         this.steps = from.steps == null ? null : from.steps.clone();
         this.combine = from.combine;
         this.params.clear();
         this.params.putAll(from.params);
         this.effects.clear();
         for (Effect effect : from.effects) {
            this.effects.add(new Effect(effect.type, effect.a, effect.b));
         }
      }

      private static final MapCodec<FilterSettings.StackEntry> BASE = RecordCodecBuilder.mapCodec(
         instance -> instance.group(
                  Codec.FLOAT.fieldOf("strength").forGetter(o -> o.strength),
                  Codec.FLOAT.optionalFieldOf("size", 0.5F).forGetter(o -> o.size),
                  Codec.FLOAT.optionalFieldOf("shape", 0.5F).forGetter(o -> o.shape),
                  Codec.STRING.optionalFieldOf("where", "everywhere").forGetter(o -> o.where),
                  Codec.INT.optionalFieldOf("level", 0).forGetter(o -> o.level),
                  Codec.FLOAT.optionalFieldOf("a", 0.5F).forGetter(o -> o.a),
                  Codec.FLOAT.optionalFieldOf("b", 0.5F).forGetter(o -> o.b),
                  Codec.BOOL.optionalFieldOf("vary", false).forGetter(o -> o.vary),
                  Codec.BOOL.optionalFieldOf("invert", false).forGetter(o -> o.invert),
                  Codec.INT.optionalFieldOf("place", 0).forGetter(o -> o.place),
                  Codec.FLOAT.optionalFieldOf("placeSize", 0.5F).forGetter(o -> o.placeSize),
                  Codec.FLOAT.optionalFieldOf("cover", 0.5F).forGetter(o -> o.cover),
                  Codec.FLOAT.optionalFieldOf("fade", 0.5F).forGetter(o -> o.fade),
                  Codec.FLOAT.optionalFieldOf("bleed", 0.25F).forGetter(o -> o.bleed),
                  Codec.FLOAT.listOf().optionalFieldOf("steps", List.of()).forGetter(o -> o.stepList()),
                  Codec.INT.optionalFieldOf("combine", 0).forGetter(o -> o.combine)
               )
               .apply(instance, FilterSettings.StackEntry::new)
      );
      public static final Codec<FilterSettings.StackEntry> CODEC = Codec.mapPair(BASE, Extra.CODEC).xmap(pair -> {
         FilterSettings.StackEntry entry = pair.getFirst();
         entry.params.putAll(pair.getSecond().params());
         entry.off = pair.getSecond().off();
         for (Effect effect : pair.getSecond().effects()) {
            entry.effects.add(new Effect(effect.type, effect.a, effect.b));
         }

         return entry;
      }, entry -> Pair.of(entry, new Extra(new TreeMap<>(entry.params), List.copyOf(entry.effects), entry.off))).codec();
      public float strength;
      public float size;
      public float shape;
      public String where;
      /** The scale the filter works at: 0 = single blocks, 1 = 4 block cells, 2 = 16 block cells. */
      public int level;
      /** Two further controls whose meaning depends on the filter; 0.5 leaves the filter as it was without them. */
      public float a = 0.5F;
      public float b = 0.5F;
      /** Let the filter's settings drift from region to region, so no two mountain ranges get quite the same treatment. */
      public boolean vary;
      /** Turn the filter's effect upside down: what it would raise it lowers, and the other way round. */
      public boolean invert;
      /** Switched off for now: the filter keeps its place and every setting but does nothing until switched back on. */
      public boolean off;
      /** Where on the map the filter acts: 0 everywhere, else patches laid out by a noise (1 patches, 2 billows, 3 veins, 4 cells). */
      public int place;
      /** How large those patches are. */
      public float placeSize = 0.5F;
      /** How much of the land they cover. */
      public float cover = 0.5F;
      /** How gradually the filter tapers off towards the edge of a patch. */
      public float fade = 0.5F;
      /** How far the filter reaches out of its own climate or zone into the neighbouring one. */
      public float bleed = 0.25F;

      /** How many level steps there are: the filter works on cells of 1, 2, 4, 8 and 16 blocks. */
      public static final int LEVELS = 5;
      /** Share of the strength at each level step (cells of 1, 2, 4, 8, 16 blocks), 0 to 1; null = all of it at "level" (0, 1, 2 = cells of 1, 4, 16 blocks, as saved before there were five). */
      public float[] steps;
      /** How the filter's result meets the land it was given: 0 replaces it, 1 keeps the higher of the two, 2 the lower, 3 their average. */
      public int combine;

      public StackEntry(float strength, float size, float shape, String where, int level, float a, float b, boolean vary, boolean invert, int place, float placeSize, float cover, float fade, float bleed, List<Float> steps, int combine) {
         this(strength, size, shape, where, level, a, b, vary, invert);
         this.set(place, placeSize, cover, fade, bleed);
         this.combine = Math.max(0, Math.min(3, combine));
         if (steps.size() == 3) {
            // saved when there were three scales (1, 4 and 16 block cells): the same cells now sit at steps 0, 2 and 4
            this.steps = new float[]{steps.get(0), 0.0F, steps.get(1), 0.0F, steps.get(2)};
         } else if (steps.size() == LEVELS) {
            this.steps = new float[LEVELS];
            for (int i = 0; i < LEVELS; i++) {
               this.steps[i] = steps.get(i);
            }
         }
      }

      private List<Float> stepList() {
         return this.steps == null ? List.of() : List.of(this.steps[0], this.steps[1], this.steps[2], this.steps[3], this.steps[4]);
      }

      /** The share of the strength the filter puts into one scale. */
      public float step(int level) {
         return this.steps == null ? (level == Math.max(0, Math.min(2, this.level)) * 2 ? 1.0F : 0.0F) : Math.max(0.0F, Math.min(1.0F, this.steps[level]));
      }

      public void step(int level, float share) {
         if (this.steps == null) {
            this.steps = new float[]{this.step(0), this.step(1), this.step(2), this.step(3), this.step(4)};
         }

         this.steps[level] = share;
      }

      public FilterSettings.StackEntry set(int place, float placeSize, float cover, float fade, float bleed) {
         this.place = Math.max(0, Math.min(4, place));
         this.placeSize = placeSize;
         this.cover = cover;
         this.fade = fade;
         this.bleed = bleed;
         return this;
      }

      public StackEntry(float strength, float size, float shape, String where, int level, float a, float b, boolean vary, boolean invert) {
         this(strength, size, shape, where, level, a, b, vary);
         this.invert = invert;
      }

      public StackEntry(float strength, float size, float shape, String where, int level, float a, float b, boolean vary) {
         this(strength, size, shape, where, level);
         this.a = a;
         this.b = b;
         this.vary = vary;
      }

      public StackEntry(float strength, float size, float shape, String where, int level) {
         this(strength, size, shape, where);
         this.level = Math.max(0, Math.min(2, level));
      }

      public StackEntry(float strength, float size, float shape, String where) {
         this.strength = strength;
         this.size = size;
         this.shape = shape;
         this.where = where;
      }

      public FilterSettings.StackEntry copy() {
         FilterSettings.StackEntry copy = new FilterSettings.StackEntry(this.strength, this.size, this.shape, this.where, this.level, this.a, this.b, this.vary, this.invert, this.place, this.placeSize, this.cover, this.fade, this.bleed, this.stepList(), this.combine);
         copy.params.putAll(this.params);
         copy.off = this.off;
         for (Effect effect : this.effects) {
            copy.effects.add(new Effect(effect.type, effect.a, effect.b));
         }

         return copy;
      }

      public TerrainStack.Where where() {
         try {
            return TerrainStack.Where.valueOf(this.where.toUpperCase(Locale.ROOT));
         } catch (RuntimeException e) {
            return TerrainStack.Where.EVERYWHERE;
         }
      }
   }

   /** No filters set: the land as FreeTerraForged makes it. */
   public static FilterSettings makeDefault() {
      return new FilterSettings();
   }

   public FilterSettings copy() {
      FilterSettings copy = new FilterSettings();
      this.stack.forEach((id, entry) -> copy.stack.put(id, entry.copy()));
      copy.order.addAll(this.order);
      copy.presets.putAll(this.presets);
      copy.presetNames.putAll(this.presetNames);
      copy.presetsOff.addAll(this.presetsOff);
      copy.land.putAll(this.land);
      copy.split = this.split;
      this.picks.forEach((where, list) -> copy.picks.put(where, new ArrayList<>(list.stream().map(Pick::copy).toList())));
      copy.extras = this.extras.copy();
      copy.enabled = this.enabled;
      copy.types = this.types == null ? null : this.types.copy();
      return copy;
   }

   /** Changes to the whole world's land that are no filters. A preset without them makes the land as it is without the filter stack. */
   public static class Extras {
      public static final Codec<FilterSettings.Extras> CODEC = RecordCodecBuilder.create(
         instance -> instance.group(
                  Codec.BOOL.optionalFieldOf("landFixes", false).forGetter(o -> o.landFixes),
                  Codec.BOOL.optionalFieldOf("gullies", false).forGetter(o -> o.gullies),
                  Codec.BOOL.optionalFieldOf("rockBeds", false).forGetter(o -> o.rockBeds),
                  Codec.BOOL.optionalFieldOf("biomes", false).forGetter(o -> o.biomes),
                  Codec.BOOL.optionalFieldOf("cliffs", false).forGetter(o -> o.cliffs)
               )
               .apply(instance, FilterSettings.Extras::new)
      );
      /** No pits far inland, lakes instead of sea in low basins, beaches only by the shore, terraces that fade, a spawn on dry land. */
      public boolean landFixes;
      /** Gullies down the mountainsides, with the ground that water leaves in them. */
      public boolean gullies;
      /** Tilted rock beds that suit the climate, in place of the usual strata. */
      public boolean rockBeds;
      /** Ragged biome borders, salt lakes on level ground only, no forest above the tree line. */
      public boolean biomes;
      /** Sheer sea cliffs where high land meets the sea, mostly on cold, wet coasts. */
      public boolean cliffs;

      public Extras(boolean all) {
         this(all, all, all, all, all);
      }

      public Extras(boolean landFixes, boolean gullies, boolean rockBeds, boolean biomes, boolean cliffs) {
         this.landFixes = landFixes;
         this.gullies = gullies;
         this.rockBeds = rockBeds;
         this.biomes = biomes;
         this.cliffs = cliffs;
      }

      public FilterSettings.Extras copy() {
         return new FilterSettings.Extras(this.landFixes, this.gullies, this.rockBeds, this.biomes, this.cliffs);
      }
   }
}
