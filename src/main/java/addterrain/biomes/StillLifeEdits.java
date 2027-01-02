package addterrain.biomes;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import addterrain.AdditionalTerrain;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * What this add-on changes in Still Life, done to Still Life's own files as the game reads them (after Lifeforged has adapted them), so that
 * the add-on carries no copy of any of them and a newer Still Life is used as it comes. And: our files that name a feature or biome no
 * other pack has (Still Life renamed or dropped it) lose that one entry, with a line in the log, instead of the world failing to load.
 * Called by mixin.biomes.OurBiomes_RegistryDataLoaderMixin, where our biome pack is in the game (OurBiomes.data).
 */
public final class StillLifeEdits {
   private static final org.slf4j.Logger LOG = AdditionalTerrain.LOG;
   private static final String SAY = "Additional Terrain (our biomes): ";
   private static final Set<String> OURS = Set.of("still_life_wythers", "wythers");
   private static final Set<String> NO_BIOMES = Set.of("still_life:arctic_glacier", "still_life:glacial_basin");
   private static final String PINK_TRUMPET = "still_life:pf_foliage/trees/pink_trumpet_tree";
   private static final Set<String> MUD_GROUPS = Set.of("still_life:pf_foliage/groups/mangrove_marsh", "still_life:pf_foliage/groups/mangrove_marsh_additional");
   private static final Set<String> MUD_TREES = Set.of("still_life:pf_foliage/trees/red_mangrove", "still_life:pf_foliage/trees/white_mangrove");

   /** Every placed feature, configured feature and biome some pack has, as namespace:path; empty when unknown (then nothing is checked). */
   private static volatile Set<String> placed = Set.of(), configured = Set.of(), biomes = Set.of();
   private static final Set<String> TOLD = java.util.concurrent.ConcurrentHashMap.newKeySet();

   private StillLifeEdits() {
   }

   /** Before the game reads the data packs' registries: what files there are. */
   public static void begin(ResourceManager manager) {
      try {
         placed = ids(manager, "worldgen/placed_feature");
         configured = ids(manager, "worldgen/configured_feature");
         biomes = ids(manager, "worldgen/biome");
      } catch (RuntimeException e) {
         placed = configured = biomes = Set.of();
         LOG.warn(SAY + "could not list the data packs' features, so missing ones are not looked for: {}", e.toString());
      }
   }

   /** The same, from lists already known (tests). */
   static void begin(Set<String> placedIds, Set<String> configuredIds, Set<String> biomeIds) {
      placed = Set.copyOf(placedIds);
      configured = Set.copyOf(configuredIds);
      biomes = Set.copyOf(biomeIds);
   }

   private static volatile int glaciersOut;

   /** How many places in the overworld's biome list the last edit of it took out (tests). */
   static int lastGlaciersOut() {
      return glaciersOut;
   }

   private static Set<String> ids(ResourceManager manager, String folder) {
      Set<String> out = new HashSet<>();
      for (ResourceLocation id : manager.listResources(folder, p -> p.getPath().endsWith(".json")).keySet()) {
         String path = id.getPath();
         out.add(id.getNamespace() + ":" + path.substring(folder.length() + 1, path.length() - 5));
      }
      return out;
   }

   /** One registry file as read: returned as the game should see it. */
   public static JsonElement edit(ResourceKey<?> key, JsonElement json) {
      if (json == null || !json.isJsonObject()) {
         return json;
      }
      try {
         String registry = key.registry().getPath(), id = key.location().toString();
         boolean ours = OURS.contains(key.location().getNamespace());
         if (registry.equals("dimension") && id.equals("minecraft:overworld")) {
            // Still Life's flat glaciers leave the overworld's biome list: FTF's own valley glaciers are the world's glaciers
            JsonObject o = json.getAsJsonObject().deepCopy();
            int out = 0;
            if (o.get("generator") instanceof JsonObject g && g.get("biome_source") instanceof JsonObject s && s.get("biomes") instanceof JsonArray list) {
               for (Iterator<JsonElement> it = list.iterator(); it.hasNext();) {
                  if (it.next() instanceof JsonObject e && e.get("biome") instanceof JsonPrimitive b && NO_BIOMES.contains(b.getAsString())) {
                     it.remove();
                     out++;
                  }
               }
            }
            glaciersOut = out;
            tell(out > 0, "took Still Life's glaciers (" + out + " places in the overworld's biome list) out", "the overworld's biome list has no Still Life glaciers: nothing to take out");
            return o;
         }
         if (!ours && !id.startsWith("still_life:")) {
            return json;
         }
         JsonObject o = json.getAsJsonObject().deepCopy();
         switch (registry) {
            case "worldgen/configured_feature" -> {
               if (id.equals("still_life:cf_foliage/groups/floodplain")) {
                  // no pink trumpet trees on floodplains
                  tell(remove(o, PINK_TRUMPET) > 0, "took the pink trumpet tree out of Still Life's floodplain plants", "Still Life's floodplain plants have no pink trumpet tree any more: nothing to take out");
               } else if (ours) {
                  missingPlacedInside(id, o);
               }
            }
            case "worldgen/placed_feature" -> {
               if (MUD_GROUPS.contains(id) || MUD_TREES.contains(id)) {
                  // mangroves grow on the mud of their marsh (and, with Nature's Spirit, the trees on its sandy soil)
                  boolean sandy = MUD_TREES.contains(id) && BuiltInRegistries.BLOCK.containsKey(ResourceLocation.fromNamespaceAndPath("natures_spirit", "sandy_soil"));
                  tell(soils(o, sandy) > 0, "mangroves of " + id + " grow on mud", id + " has no soil list with dirt and clay any more: mud not added");
               } else if (ours && o.get("feature") instanceof JsonPrimitive p && p.isString() && missing(configured, p.getAsString())) {
                  told(id + " names the configured feature " + p.getAsString() + ", which no pack has: it places nothing");
                  o.add("feature", noOp());
               }
            }
            case "worldgen/biome" -> {
               if (ours && o.get("features") instanceof JsonArray steps) {
                  for (JsonElement step : steps) {
                     if (step instanceof JsonArray list) {
                        drop(list, placed, id + " lists the feature %s, which no pack has: left out");
                     }
                  }
               }
            }
            case "biome_modifier" -> {
               if (ours) {
                  dropAll(o, "features", placed, id + " names the feature %s, which no pack has: left out");
                  dropAll(o, "biomes", biomes, id + " names the biome %s, which no pack has: left out");
               }
            }
            default -> {
               return json;
            }
         }
         return o;
      } catch (RuntimeException e) {
         LOG.warn(SAY + "left {} as it is: {}", key.location(), e.toString());
         return json;
      }
   }

   private static void tell(boolean done, String yes, String no) {
      if (done) {
         LOG.info(SAY + "{}", yes);
      } else {
         told(no);
      }
   }

   private static void told(String what) {
      if (TOLD.add(what)) {
         LOG.warn(SAY + "{}", what);
      }
   }

   private static boolean missing(Set<String> known, String ref) {
      return !known.isEmpty() && !ref.startsWith("#") && ref.indexOf(':') > 0 && !OURS.contains(ref.substring(0, ref.indexOf(':'))) && !known.contains(ref);
   }

   /** Entries of every list in o that name feature (as {"feature": ...} or bare), taken out. */
   private static int remove(JsonElement e, String feature) {
      int n = 0;
      if (e instanceof JsonArray a) {
         for (Iterator<JsonElement> it = a.iterator(); it.hasNext(); ) {
            JsonElement x = it.next();
            if (x instanceof JsonObject xo && xo.get("feature") instanceof JsonPrimitive p && p.getAsString().equals(feature)
               || x instanceof JsonPrimitive p2 && p2.isString() && p2.getAsString().equals(feature)) {
               it.remove();
               n++;
            } else {
               n += remove(x, feature);
            }
         }
      } else if (e instanceof JsonObject eo) {
         for (Map.Entry<String, JsonElement> m : eo.entrySet()) {
            n += remove(m.getValue(), feature);
         }
      }
      return n;
   }

   /** Mud added to every block list that takes dirt and clay (and sandy soil beside it where sand is, if asked). */
   private static int soils(JsonElement e, boolean sandy) {
      int n = 0;
      if (e instanceof JsonObject eo) {
         if (eo.get("blocks") instanceof JsonArray b && has(b, "minecraft:dirt") && has(b, "minecraft:clay")) {
            if (sandy && has(b, "minecraft:sand") && !has(b, "natures_spirit:sandy_soil")) {
               b.add("natures_spirit:sandy_soil");
            }
            if (!has(b, "minecraft:mud")) {
               b.add("minecraft:mud");
            }
            n++;
         }
         for (Map.Entry<String, JsonElement> m : eo.entrySet()) {
            n += soils(m.getValue(), sandy);
         }
      } else if (e instanceof JsonArray a) {
         for (JsonElement x : a) {
            n += soils(x, sandy);
         }
      }
      return n;
   }

   private static boolean has(JsonArray a, String s) {
      for (JsonElement x : a) {
         if (x instanceof JsonPrimitive p && p.isString() && p.getAsString().equals(s)) {
            return true;
         }
      }
      return false;
   }

   private static void drop(JsonArray list, Set<String> known, String what) {
      for (Iterator<JsonElement> it = list.iterator(); it.hasNext(); ) {
         if (it.next() instanceof JsonPrimitive p && p.isString() && missing(known, p.getAsString())) {
            told(String.format(what, p.getAsString()));
            it.remove();
         }
      }
   }

   private static void dropAll(JsonObject o, String field, Set<String> known, String what) {
      JsonElement v = o.get(field);
      if (v instanceof JsonArray a) {
         drop(a, known, what);
      } else if (v instanceof JsonPrimitive p && p.isString() && missing(known, p.getAsString())) {
         told(String.format(what, p.getAsString()));
         o.add(field, new JsonArray());
      }
   }

   /** In a configured feature of ours: the placed features it names (feature, default, feature_true, feature_false). */
   private static void missingPlacedInside(String id, JsonElement e) {
      if (e instanceof JsonObject eo) {
         for (Map.Entry<String, JsonElement> m : eo.entrySet()) {
            String k = m.getKey();
            if ((k.equals("feature") || k.equals("default") || k.equals("feature_true") || k.equals("feature_false"))
               && m.getValue() instanceof JsonPrimitive p && p.isString() && missing(placed, p.getAsString()) && missing(configured, p.getAsString())) {
               told(id + " names the feature " + p.getAsString() + ", which no pack has: it places nothing there");
               JsonObject none = new JsonObject();
               none.add("feature", noOp());
               none.add("placement", new JsonArray());
               m.setValue(none);
            } else {
               missingPlacedInside(id, m.getValue());
            }
         }
      } else if (e instanceof JsonArray a) {
         for (JsonElement x : a) {
            missingPlacedInside(id, x);
         }
      }
   }

   private static JsonObject noOp() {
      JsonObject f = new JsonObject();
      f.addProperty("type", "minecraft:no_op");
      f.add("config", new JsonObject());
      return f;
   }
}
