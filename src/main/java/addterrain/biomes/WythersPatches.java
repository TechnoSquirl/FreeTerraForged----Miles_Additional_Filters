package addterrain.biomes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Wythers biomes beside Still Life's: whole regions of a Still Life biome are its Wythers counterpart instead. Still Life's climate table stays as its author
 * made it. (Dealt into that table as thin slices of humidity they ran over the land in rings and stripes of 160 blocks.) Where two regions meet, the edge
 * wanders in and out a little, as Still Life's own do. (They were scattered into each other in flecks over some 460 blocks: twice the biome edges of
 * Still Life alone, the land looked crowded.)
 *
 * Pure: biomes by id, places in quarts (fours of blocks). Moved from the Still Life add-on (still_life_wythers) unchanged in what it
 * places; OurBiomeTable turns its answers into the world's biomes.
 */
public final class WythersPatches {
   /** How wide a region of Wythers biomes is (blocks), and how far (blocks) the edge between two wanders in and out, in lobes of how many blocks. */
   private static final float REGION = 1500.0F, LOBE = 40.0F, LOBES = 70.0F;

   /** Still Life biome, then its counterparts and how many regions in a hundred are theirs. */
   private static final String[][] PAIRS = {
      {"prairie", "plains 24", "sunflower_plains 12"}, {"semiarid_prairie", "plains 25"}, {"aspen_prairie", "plains 30"}, {"mixed_forest_steppe", "plains 22", "sunflower_plains 13"},
      {"lush_prairie", "sunflower_plains 35"}, {"wooded_prairie", "sunflower_plains 18", "plains 12"}, {"marl_prairie", "sunflower_plains 13"}, {"mixed_wood_plains", "sunflower_plains 15", "old_growth_birch_forest 18"},
      {"snowy_peaks", "frozen_peaks 40"}, {"snowy_barren_peaks", "jagged_peaks 40"}, {"barren_peaks", "stony_peaks 40"},
      {"savanna_highlands", "savanna_plateau 40"}, {"arid_highlands", "savanna_plateau 20"},
      {"humid_savanna", "savanna 35"}, {"wooded_savanna", "savanna 35"}, {"grassland_savanna", "savanna 35"}, {"cacti_savanna", "savanna 25"},
      {"painted_xeric_shrubland", "wooded_badlands 35"}, {"painted_basin", "eroded_badlands 35"}, {"painted_arid_desert", "badlands 35"},
      {"boreal_alpine_tundra", "snowy_slopes 30"}, {"snowy_boreal_alpine_tundra", "snowy_slopes 40"}, {"snowy_taiga", "grove 35"}, {"snowy_taiga_clearings", "grove 35"},
      {"frozen_tundra", "snowy_plains 35"}, {"snowy_tundra", "snowy_plains 35"}, {"barren_tundra", "snowy_plains 20"}, {"frozen_taiga", "snowy_taiga 40"}, {"frozen_taiga_clearings", "snowy_taiga 40"},
      {"arctic_glacier", "ice_spikes 35"}, {"glacial_basin", "ice_spikes 35"},
      {"tropical_broadleaf_forest", "bamboo_jungle 25", "jungle 15"}, {"monsoon_forest", "bamboo_jungle 30"}, {"tropical_rainforest", "jungle 40"}, {"old_growth_tropical_rainforest", "jungle 35"},
      {"flooded_tropical_deciduous_rainforest", "jungle 25"}, {"tropical_deciduous_rainforest", "sparse_jungle 40"}, {"old_growth_tropical_deciduous_rainforest", "sparse_jungle 35"}, {"tropical_dry_forest", "sparse_jungle 30"},
      {"larch_woodlands", "old_growth_spruce_taiga 35"}, {"cold_taiga", "taiga 25", "old_growth_spruce_taiga 18"}, {"taiga_shield", "taiga 20", "old_growth_spruce_taiga 18"}, {"cold_taiga_clearings", "taiga 30"}, {"aspen_taiga", "taiga 35"}, {"wooded_boreal_fields", "taiga 30"},
      {"tropical_wetlands", "mangrove_swamp 35"}, {"mangrove_marsh", "mangrove_swamp 40"}, {"temperate_marsh", "swamp 30"}, {"temperate_swamp", "swamp 40"}, {"bayou", "swamp 30"},
      {"warm_temperate_woodlands", "flower_forest 25"}, {"humid_subtropical_woodlands", "flower_forest 20"}, {"warm_temperate_clearings", "flower_forest 30"},
      {"old_growth_temperate_forest", "dark_forest 28", "forest 12"}, {"temperate_forest", "forest 30", "dark_forest 12"}, {"temperate_mixed_forest", "old_growth_birch_forest 18", "forest 18"}, {"mixed_wood_forest", "old_growth_birch_forest 20"},
      {"montane_meadows", "cherry_grove 25"}, {"blooming_montane_meadows", "cherry_grove 35"}, {"birch_forest", "birch_forest 40"}, {"aspen_parkland", "birch_forest 25"}, {"aspen_woodlands", "birch_forest 15"},
   };

   /**
    * Still Life's land biomes in families of one climate. Our lands and finds take a whole family where they lie, not single biomes of it: Still Life lays
    * several small biomes of one climate side by side (prairie in semiarid prairie, say), and a land that took only some of them lay in hundreds of bits.
    */
   private static final String[][] FAMILIES = {
      {"broadleaf", "temperate_forest old_growth_temperate_forest temperate_mixed_forest mixed_wood_forest birch_forest aspen_woodlands"},
      {"rainforest", "temperate_rainforest old_growth_coastal_temperate_rainforest coastal_temperate_rainforest sparse_temperate_rainforest"},
      {"conifer", "temperate_rainforest_highlands spruce_fir_forest coniferous_woodlands evergreen_taiga wooded_highlands pine_woods pinelands"},
      {"warm", "montane_meadows blooming_montane_meadows warm_temperate_woodlands humid_subtropical_woodlands warm_temperate_clearings"},
      {"parkland", "aspen_parkland mixed_wood_plains lush_prairie"},
      {"prairie", "prairie aspen_prairie mixed_forest_steppe wooded_prairie prairie_highlands prairie_lowlands marl_prairie semiarid_prairie"},
      {"steppe", "alpine_heathlands alpine_plains taiga_highlands boreal_fields wooded_boreal_fields cold_steppe dry_cold_steppe shrub_steppe"},
      {"tundra", "lush_tundra barren_tundra wooded_tundra boreal_alpine_tundra alpine_tundra"},
      {"dry", "painted_xeric_shrubland painted_basin yucca_scrubland xeric_shrubland wooded_semiarid_desert semiarid_desert blooming_desert"},
      {"boreal", "larch_woodlands cold_taiga cold_taiga_clearings taiga_shield aspen_taiga scorched_taiga"},
      {"mediterranean", "mediterranean_shrubland mediterranean_forest mediterranean_highlands mediterranean_wooded_highlands mediterranean_steppe wooded_mediterranean_steppe warm_shrubland barren_mediterranean_highlands"},
      {"jungle", "tropical_rainforest old_growth_tropical_rainforest tropical_broadleaf_forest monsoon_forest tropical_deciduous_rainforest old_growth_tropical_deciduous_rainforest flooded_tropical_deciduous_rainforest tropical_highlands dry_tropical_highlands"},
      {"savanna", "humid_savanna wooded_savanna grassland_savanna cacti_savanna savanna_highlands tropical_dry_forest tropical_thorn_forest tropical_thorn_clearings tropical_scrubland dry_warm_shrubland flooded_savanna"},
      {"snowtaiga", "snowy_taiga snowy_taiga_clearings frozen_taiga frozen_taiga_clearings"},
      {"wetland", "temperate_marsh temperate_swamp bayou aspen_swamp floodplain flooded_grasslands flooded_prairie temperate_rainforest_wetlands fen mire bog"},
      {"mangroves", "mangrove_marsh tropical_wetlands"},
   };

   /**
    * Lands of our own (tools/build_moods.py, NATURALS): the first and the second, and the families whose place they take. They have the regions at the
    * other end of the luck, the same ones everywhere: heather on the heights, bluebells in the woods below and poppies on the plain lie side by side.
    */
   private static final String[][] OWN = {
      {"bluebell_wood", "ancient_mosswood", "broadleaf"},
      {"ancient_mosswood", "mistpine_highlands", "rainforest"},
      {"mistpine_highlands", "mistpine_highlands", "conifer"},
      {"blossom_dell", "blossom_dell", "warm"},
      {"poppy_downs", "blossom_dell", "parkland"},
      {"poppy_downs", "poppy_downs", "prairie"},
      {"heather_moor", "heather_moor", "steppe"},
      {"crimson_tundra", "crimson_tundra", "tundra"},
      {"sunstone_garden", "sunstone_garden", "dry"},
      {"golden_larchwood", "golden_larchwood", "boreal"},
      {"lavender_hills", "lavender_hills", "mediterranean"},
      {"orchid_jungle", "orchid_jungle", "jungle"},
      {"jacaranda_savanna", "jacaranda_savanna", "savanna"},
      {"silverfrost_wood", "silverfrost_wood", "snowtaiga"},
      {"willowmere", "willowmere", "wetland"},
   };
   /**
    * Small finds of our own (tools/build_moods.py, SPOTS): several hundred blocks across, here and there in the families named after each. Where a spot
    * covers several families, each takes the first of the spot's own order of finds that it has.
    */
   private static final String[][] SPOTS = {
      {"hearthmeadow", "parkland"}, {"amber_fields", "prairie"}, {"rustcrest_hills", "broadleaf"}, {"standing_stone_downs", "steppe"},
      {"witherglade", "broadleaf"}, {"greypine_wood", "conifer"}, {"wildvine_hills", "rainforest"}, {"duskleaf_forest", "broadleaf"},
      {"giantfern_wilds", "rainforest"}, {"grizzled_pinewood", "boreal"}, {"thunderfern_jungle", "jungle"}, {"whispering_plains", "prairie"},
      {"thornveld", "savanna"}, {"stonepine_crags", "conifer"}, {"snowpetal_glades", "snowtaiga"}, {"moonpool_glade", "broadleaf"},
      {"windspire_grasslands", "warm"}, {"pale_spire_wood", "broadleaf"}, {"glasswood", "boreal"}, {"jadeleaf_highlands", "jungle"},
      {"tallgrass_steppe", "steppe"}, {"hollowmoor_wood", "broadleaf"}, {"mangrove_mire", "mangroves"}, {"faewood_hollow", "broadleaf"},
      {"silvergold_meadow", "warm"}, {"glowcap_marsh", "wetland"},
   };

   /** The Still Life biomes of these families (names, space between). */
   private static String[] hosts(String families) {
      List<String> out = new ArrayList<>();
      for (String f : families.split(" ")) {
         String[] row = null;
         for (String[] q : FAMILIES) {
            if (q[0].equals(f)) {
               row = q;
            }
         }
         if (row == null) {
            throw new IllegalStateException("no family " + f);
         }
         out.addAll(List.of(row[1].split(" ")));
      }
      return out.toArray(new String[0]);
   }

   /**
    * Spots of land, each some 250 to 500 blocks across, dotted about in the families they belong to: how far apart (blocks) they may lie, how many
    * places of a hundred have one, and how large one is against that. Finds; then our own lands, more of them (each takes its family's first or
    * second land). Regions of 2400 blocks made our lands 2 km across: the user wants them 250 to 500, dotted about, more of them.
    */
   private static final float SPOT = 700.0F, SPOT_SHARE = 0.18F, SPOT_SIZE = 0.26F;
   private static final float OWN_SPOT = 600.0F, OWN_SHARE = Integer.getInteger("stilllife.ours", 45) / 100.0F, OWN_SIZE = 0.3F;
   private static final Map<String, int[]> SPOTS_OF = new HashMap<>();

   private record Pair(int[] which, float[] upTo, int second, int first) {
   }

   private static final List<String> IDS;
   private static final Map<String, Pair> BY_NAME = new HashMap<>();

   static {
      LinkedHashSet<String> ids = new LinkedHashSet<>();
      for (String[] p : PAIRS) {
         for (int i = 1; i < p.length; i++) {
            ids.add("wythers:" + p[i].split(" ")[0]);
         }
      }
      for (String[] p : OWN) {
         ids.add("still_life_wythers:" + p[0]);
         ids.add("still_life_wythers:" + p[1]);
      }
      for (String[] p : SPOTS) {
         ids.add("still_life_wythers:" + p[0]);
      }
      IDS = List.copyOf(ids);
      for (String[] p : PAIRS) {
         int[] which = new int[p.length - 1];
         float[] upTo = new float[p.length - 1];
         float sum = 0.0F;
         for (int i = 1; i < p.length; i++) {
            String[] q = p[i].split(" ");
            which[i - 1] = IDS.indexOf("wythers:" + q[0]);
            upTo[i - 1] = sum += Integer.parseInt(q[1]) / 100.0F;
         }
         BY_NAME.put("still_life:" + p[0], new Pair(which, upTo, -1, -1));
      }
      Map<String, List<Integer>> spots = new HashMap<>();
      for (String[] p : SPOTS) {
         for (String host : hosts(p[1])) {
            spots.computeIfAbsent("still_life:" + host, h -> new ArrayList<>()).add(IDS.indexOf("still_life_wythers:" + p[0]));
         }
      }
      spots.forEach((h, l) -> SPOTS_OF.put(h, l.stream().mapToInt(Integer::intValue).toArray()));
      for (String[] p : OWN) {
         int first = IDS.indexOf("still_life_wythers:" + p[0]), second = IDS.indexOf("still_life_wythers:" + p[1]);
         for (String host : hosts(p[2])) {
            BY_NAME.merge("still_life:" + host, new Pair(new int[0], new float[0], second, first), (was, own) -> new Pair(was.which, was.upTo, second, first));
         }
      }
   }

   /** For tests (-Dstilllife.only=name,name): these lands by turns, each 2048 blocks from west to east, in the place of every biome with a counterpart. */
   private static final String[] ONLY = System.getProperty("stilllife.only", "").isEmpty() ? null : System.getProperty("stilllife.only").split(",");

   /** For tests (-Dstilllife.onlyAt=name:x:z,...): every biome with a counterpart is the land of the nearest of these places. */
   private static final String[] AT = System.getProperty("stilllife.onlyAt", "").isEmpty() ? null : System.getProperty("stilllife.onlyAt").split(",");

   /** Our lands that are the first of some family's, and those that are the second; for each family's hosts the finds they have (for locate). */
   private static final Set<Integer> FIRSTS = new HashSet<>(), SECONDS = new HashSet<>();
   private static final List<int[]> FINDS = new ArrayList<>();

   static {
      for (String[] p : OWN) {
         FIRSTS.add(IDS.indexOf("still_life_wythers:" + p[0]));
         SECONDS.add(IDS.indexOf("still_life_wythers:" + p[1]));
      }
      for (int[] f : SPOTS_OF.values()) {
         if (FINDS.stream().noneMatch(g -> java.util.Arrays.equals(g, f))) {
            FINDS.add(f);
         }
      }
   }

   private static final Pair NONE = new Pair(new int[0], new float[0], -1, -1);
   private final int seed;

   public WythersPatches(int seed) {
      this.seed = seed;
   }

   /** The biomes pick() may give, in its order (its answers are places in this list). */
   public static List<String> ids() {
      return IDS;
   }

   /** Whether pick() may change a biome (by id) at all: a Still Life biome with a Wythers counterpart, a land or a find of ours. */
   public static boolean host(String id) {
      return BY_NAME.containsKey(id) || SPOTS_OF.containsKey(id);
   }

   /**
    * The biome for a spot (in fours of blocks) that is getting the one given: its place in ids(), or -1 to keep the one given. present: which of
    * ids() the world has (a missing one is never given). moisture: FreeTerraForged's humidity at the place (our lands and finds lie in slices of
    * it: band), NaN where unknown.
    */
   public int pick(String given, boolean[] present, int quartX, int quartZ, float moisture) {
      Pair pair = BY_NAME.getOrDefault(given, NONE);
      int[] finds = SPOTS_OF.get(given);
      if (pair == NONE && finds == null) {
         return -1;
      }
      if (AT != null) {
         float best = Float.MAX_VALUE;
         String one = null;
         for (String q : AT) {
            String[] t = q.split(":");
            float d = (float) Math.hypot(quartX * 4.0F - Float.parseFloat(t[1]), quartZ * 4.0F - Float.parseFloat(t[2]));
            if (d < best) {
               best = d;
               one = t[0];
            }
         }
         return given(IDS.indexOf("still_life_wythers:" + one), present);
      }
      if (moisture == moisture && (finds != null || pair.first >= 0)) {
         // lands that follow the climate: a slice of humidity in the family's country is one land, the next another or Still Life's own,
         // so their edges run along the climate's lines in long bands, and lands of like climate lie side by side (round spots of land
         // dropped on the country looked like blobs)
         int land = this.band(quartX * 4.0F, quartZ * 4.0F, moisture, finds, pair);
         if (land >= 0 && present[land]) {
            return land;
         }
      } else if (finds != null) {
         long spot = this.disc(quartX * 4.0F, quartZ * 4.0F, SPOT, SPOT_SHARE, SPOT_SIZE, 0);
         if (spot != NO_DISC) {
            int find = this.bestFind((int)(spot >> 32), (int)spot, finds);
            if (present[find]) {
               return find;
            }
         }
      }
      if (pair == NONE) {
         return -1;
      }
      if (ONLY != null) {
         return given(IDS.indexOf("still_life_wythers:" + ONLY[Math.floorMod(quartX >> 9, ONLY.length)]), present);
      }
      if (pair.first >= 0 && moisture != moisture) {
         long spot = this.disc(quartX * 4.0F, quartZ * 4.0F, OWN_SPOT, OWN_SHARE, OWN_SIZE, 200);
         if (spot != NO_DISC) {
            return given(this.firstOf((int)(spot >> 32), (int)spot) ? pair.first : pair.second, present);
         }
      }
      float luck = this.region(quartX * 4.0F, quartZ * 4.0F, REGION, 0);
      for (int i = 0; i < pair.which.length; i++) {
         if (luck < pair.upTo[i]) {
            return given(pair.which[i], present);
         }
      }
      return -1;
   }

   private static int given(int k, boolean[] present) {
      return k >= 0 && present[k] ? k : -1;
   }

   /** How wide a slice of humidity is (FreeTerraForged's, -1 to 1: 0.05 is some 100 to 600 blocks of land), and how many slices are finds, and our lands. */
   private static final float BAND = 0.05F, BAND_FINDS = 0.06F, BAND_OWN = 0.14F;
   /** How large (blocks) the countries are over which one slice keeps its land: past them the same humidity may be another land. */
   private static final float BAND_COUNTRY = 4000.0F;

   /** Our land (index in ids()) for a place of the family's country with this humidity, or -1 for Still Life's own. */
   private int band(float x, float z, float moisture, int[] finds, Pair pair) {
      // the slice's edges wander off the humidity's lines, as climate does; where the humidity hardly changes (one slice ran for kilometres,
      // half the country one land) the slow swell of the noise ends a land after a few hundred blocks
      float f = moisture + 0.12F * this.noise(x, z, 650.0F, 101) + 0.03F * this.noise(x, z, 190.0F, 103) + 0.006F * this.noise(x, z, 45.0F, 105);
      int k = (int)Math.floor(f / BAND);
      int country = (int)(this.region(x, z, BAND_COUNTRY, 300) * 1.0E6F);
      float h = hash(k, country, this.seed + 307);
      if (h < BAND_FINDS) {
         return finds == null ? -1 : this.bestFind(k, country, finds);
      }
      if (h < BAND_FINDS + BAND_OWN && pair.first >= 0) {
         return hash(k, country, this.seed + 311) < 0.5F ? pair.first : pair.second;
      }
      return -1;
   }

   /** The Still Life biomes (ids) at() may turn into one of these, or null where it cannot tell (the test modes). */
   public Set<String> hosts(Set<String> biomes) {
      if (ONLY != null || AT != null) {
         return null;
      }
      Set<String> out = new HashSet<>();
      for (String id : biomes) {
         String name = id.substring(id.indexOf(':') + 1);
         boolean known = false;
         if (id.startsWith("wythers:")) {
            for (String[] p : PAIRS) {
               for (int i = 1; i < p.length; i++) {
                  if (p[i].split(" ")[0].equals(name)) {
                     out.add("still_life:" + p[0]);
                     known = true;
                  }
               }
            }
         }
         for (String[] p : OWN) {
            if (id.equals("still_life_wythers:" + p[0]) || id.equals("still_life_wythers:" + p[1])) {
               for (String h : hosts(p[2])) {
                  out.add("still_life:" + h);
               }
               known = true;
            }
         }
         for (String[] p : SPOTS) {
            if (id.equals("still_life_wythers:" + p[0])) {
               for (String h : hosts(p[1])) {
                  out.add("still_life:" + h);
               }
               known = true;
            }
         }
         if (!known) {
            return null;
         }
      }
      return out;
   }

   /**
    * Whether at() may give one of these biomes anywhere in a box of blocks (for locate: it passes over the rest without making their land). True for
    * anything but our lands and finds, and in the test modes.
    */
   public boolean mayPlace(Set<String> biomes, int minX, int minZ, int maxX, int maxZ) {
      if (ONLY != null || AT != null) {
         return true;
      }
      Set<Integer> own = new HashSet<>(), finds = new HashSet<>();
      for (String id : biomes) {
         int k = IDS.indexOf(id);
         boolean isOwn = FIRSTS.contains(k) || SECONDS.contains(k), isFind = FINDS.stream().anyMatch(f -> java.util.Arrays.stream(f).anyMatch(g -> g == k));
         if (k < 0 || !isOwn && !isFind) {
            return true;
         }
         if (isOwn) {
            own.add(k);
         }
         if (isFind) {
            finds.add(k);
         }
      }
      // our lands and finds lie in slices of humidity now (band): any box may hold them
      return !own.isEmpty() || !finds.isEmpty();
   }

   private static final long NO_DISC = Long.MIN_VALUE;

   /** The spot (its cell, x in the high half) a place lies in on a grid of spots round points some cell blocks apart, with a ragged edge; or NO_DISC. */
   private long disc(float x, float z, float cell, float share, float size, int salt) {
      float wx = x + 60.0F * this.noise(x, z, 140.0F, 51 + salt), wz = z + 60.0F * this.noise(x, z, 140.0F, 53 + salt);
      int cx = (int)Math.floor(wx / cell), cz = (int)Math.floor(wz / cell);
      for (int j = -1; j <= 1; j++) {
         for (int i = -1; i <= 1; i++) {
            int gx = cx + i, gz = cz + j;
            if (hash(gx, gz, this.seed + 61 + salt) >= share) {
               continue;
            }
            float dx = (gx + 0.2F + 0.6F * hash(gx, gz, this.seed + 63 + salt)) * cell - wx, dz = (gz + 0.2F + 0.6F * hash(gx, gz, this.seed + 67 + salt)) * cell - wz;
            float r = cell * size * (0.65F + 0.7F * hash(gx, gz, this.seed + 71 + salt)) * (1.0F + 0.22F * this.noise(x, z, 55.0F, 73 + salt) + 0.1F * this.noise(x, z, 17.0F, 79 + salt));
            if (dx * dx + dz * dz < r * r) {
               return (long)gx << 32 | gz & 0xFFFFFFFFL;
            }
         }
      }
      return NO_DISC;
   }

   /** The spot's own order of finds: the first of these it has. */
   private int bestFind(int gx, int gz, int[] finds) {
      int best = -1;
      float most = -1.0F;
      for (int f : finds) {
         float h = hash(gx * 31 + f, gz, this.seed + 83);
         if (h > most) {
            most = h;
            best = f;
         }
      }
      return best;
   }

   /** Whether a spot of our own lands is its family's first land (else its second). */
   private boolean firstOf(int gx, int gz) {
      return hash(gx, gz, this.seed + 290) < 0.5F;
   }

   /** The luck (0 to 1) of the region a spot belongs to: regions of no set shape, their edges wandering a little. */
   private float region(float x, float z, float size, int salt) {
      float k = size / REGION;
      float wx = x + k * (420.0F * this.noise(x, z, 900.0F * k, 11 + salt) + 130.0F * this.noise(x, z, 260.0F * k, 13 + salt)), wz = z + k * (420.0F * this.noise(x, z, 900.0F * k, 17 + salt) + 130.0F * this.noise(x, z, 260.0F * k, 19 + salt));
      int cx = (int)Math.floor(wx / size), cz = (int)Math.floor(wz / size);
      float first = Float.MAX_VALUE, second = Float.MAX_VALUE, luck = 1.0F, next = 1.0F;
      for (int j = -1; j <= 1; j++) {
         for (int i = -1; i <= 1; i++) {
            int gx = cx + i, gz = cz + j;
            float dx = (gx + 0.15F + 0.7F * hash(gx, gz, this.seed + 3 + salt)) * size - wx, dz = (gz + 0.15F + 0.7F * hash(gx, gz, this.seed + 5 + salt)) * size - wz, d = (float)Math.sqrt(dx * dx + dz * dz);
            if (d < first) {
               second = first;
               next = luck;
               first = d;
               luck = hash(gx, gz, this.seed + 7 + salt);
            } else if (d < second) {
               second = d;
               next = hash(gx, gz, this.seed + 7 + salt);
            }
         }
      }
      // the neighbour's land reaches over the middle line in smooth lobes, up to some LOBE / 2 blocks
      if (second - first < LOBE * this.noise(x, z, LOBES, 23 + salt)) {
         return next;
      }
      return luck;
   }

   /** How far (blocks) to one side (along 0: x, 1: z) something is looked for at a place: up to some 150, never the same way for long. */
   public float aside(float x, float z, int along) {
      return 120.0F * this.noise(x, z, 60.0F, 37 + along) + 60.0F * this.noise(x, z, 22.0F, 41 + along) + 40.0F * (hash((int)x >> 2, (int)z >> 2, this.seed + 43 + along) - 0.5F);
   }

   /** Smooth noise, -1 to 1. */
   private float noise(float x, float z, float size, int salt) {
      x /= size;
      z /= size;
      int ix = (int)Math.floor(x), iz = (int)Math.floor(z);
      float fx = x - ix, fz = z - iz;
      fx = fx * fx * (3.0F - 2.0F * fx);
      fz = fz * fz * (3.0F - 2.0F * fz);
      int s = this.seed * 31 + salt;
      float a = hash(ix, iz, s), b = hash(ix + 1, iz, s), c = hash(ix, iz + 1, s), d = hash(ix + 1, iz + 1, s);
      return 2.0F * (a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz) - 1.0F;
   }

   private static float hash(int x, int z, int salt) {
      int h = x * 374761393 + z * 668265263 + salt * 1274126177;
      h = (h ^ h >>> 13) * 1274126177;
      h = (h ^ h >>> 16) * 0x2C1B3C6D;
      h ^= h >>> 15;
      return (h & 0xFFFFFF) / (float)0x1000000;
   }
}
