package addterrain.biomes;

import addterrain.rocks.Mesas;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler;

/**
 * Our biomes in one world's biome choice (one per FTF biome plan): which of them the world has, and the last word on each biome FTF picked
 * (mixin.biomes.OurBiomes_SelectionMixin). The fork did this in WorldgenBiomeSelection.finish, through the karst's land add-on.
 */
public final class OurBiomeTable {
    /** Our biomes as the world has them, in WythersPatches.ids() order; null where missing. */
    private final Holder<Biome>[] mine;
    private final boolean[] present;
    @Nullable
    private final KarstLand karst;
    @Nullable
    private final Holder<Biome>[] karstBiomes;
    /** Which biomes WythersPatches may change, by the biome: its id, or "" for the rest (read by many threads, replaced whole). */
    private volatile Map<Biome, String> hosts = new IdentityHashMap<>();
    /** The painted desert each of the world's deserts becomes in mesa country. */
    private final Map<Biome, Holder<Biome>> mesa;
    private volatile WythersPatches patches;
    private volatile long seedOf = Long.MIN_VALUE;

    private OurBiomeTable(Holder<Biome>[] mine, @Nullable KarstLand karst, @Nullable Holder<Biome>[] karstBiomes, Map<Biome, Holder<Biome>> mesa) {
        this.mesa = mesa;
        this.mine = mine;
        this.present = new boolean[mine.length];
        for (int i = 0; i < mine.length; i++) {
            this.present[i] = mine[i] != null;
        }
        this.karst = karst;
        this.karstBiomes = karstBiomes;
    }

    /** The ids a world with our biomes on adds to its possible biomes. */
    public static List<String> ids() {
        List<String> all = new ArrayList<>(WythersPatches.ids());
        KarstLand karst = KarstHook.land();
        if (karst != null) {
            all.addAll(karst.biomes());
        }
        return all;
    }

    /** FTF's possible biomes with ours added from the biome registry (those the registry has), for their features to be planned. */
    public static Set<Holder<Biome>> withOurs(Set<Holder<Biome>> possible, RegistryAccess access) {
        Registry<Biome> registry = access.registryOrThrow(Registries.BIOME);
        LinkedHashSet<Holder<Biome>> out = null;
        for (String id : ids()) {
            if (find(possible, id) != null) {
                continue;
            }
            Holder<Biome> h = registry.getHolder(ResourceKey.create(Registries.BIOME, ResourceLocation.parse(id))).orElse(null);
            if (h != null) {
                if (out == null) {
                    out = new LinkedHashSet<>(possible);
                }
                out.add(h);
            }
        }
        return out == null ? possible : out;
    }

    /** The table for a world's possible biomes, or null where it has none of ours. */
    @SuppressWarnings("unchecked")
    @Nullable
    public static OurBiomeTable of(Set<Holder<Biome>> possible) {
        List<String> ids = WythersPatches.ids();
        Holder<Biome>[] mine = new Holder[ids.size()];
        boolean any = false;
        for (int i = 0; i < mine.length; i++) {
            mine[i] = find(possible, ids.get(i));
            any |= mine[i] != null;
        }
        KarstLand karst = KarstHook.land();
        Holder<Biome>[] karstBiomes = null;
        if (karst != null) {
            karstBiomes = karst.biomes().stream().map(id -> find(possible, id)).toArray(Holder[]::new);
        }
        if (!any) {
            return null;
        }
        Map<Biome, Holder<Biome>> mesa = new IdentityHashMap<>();
        for (Holder<Biome> h : possible) {
            String to = h.unwrapKey().map(k -> Mesas.painted(k.location().toString())).orElse(null);
            Holder<Biome> painted = to == null ? null : find(possible, to);
            if (painted != null) {
                mesa.put(h.value(), painted);
            }
        }
        return new OurBiomeTable(mine, karst, karstBiomes, mesa);
    }

    @Nullable
    private static Holder<Biome> find(Set<Holder<Biome>> biomes, String id) {
        for (Holder<Biome> h : biomes) {
            if (h.unwrapKey().map(k -> k.location().toString().equals(id)).orElse(false)) {
                return h;
            }
        }
        return null;
    }

    /** The biome for a spot (in fours of blocks) FTF has picked this one for. */
    public Holder<Biome> apply(GeneratorContext context, int quartX, int quartZ, Holder<Biome> given) {
        given = this.painted(given, quartX, quartZ);
        String id = this.hostId(given);
        Holder<Biome> out = given;
        if (!id.isEmpty()) {
            // FreeTerraForged's humidity here: our lands follow it (WythersPatches.band)
            float moisture = Float.NaN;
            if (context.lookup != null) {
                Cell cell = CellSampler.getCachedOrLookup(context.lookup, quartX << 2, quartZ << 2, true);
                moisture = cell == null ? Float.NaN : cell.moisture;
            }
            int k = this.patches(context).pick(id, this.present, quartX, quartZ, moisture);
            if (k >= 0) {
                out = this.painted(this.mine[k], quartX, quartZ);
            }
        }
        return this.karst == null ? out : this.karst.biome(context, this.karstBiomes, quartX, quartZ, out);
    }

    /** In mesa country (Mesas) a desert is Still Life's painted one. */
    private Holder<Biome> painted(Holder<Biome> biome, int quartX, int quartZ) {
        Holder<Biome> to = this.mesa.get(biome.value());
        return to != null && Mesas.at((quartX << 2) + 2, (quartZ << 2) + 2) ? to : biome;
    }

    private String hostId(Holder<Biome> biome) {
        Biome b = biome.value();
        String id = this.hosts.get(b);
        if (id == null) {
            id = biome.unwrapKey().map(k -> k.location().toString()).filter(WythersPatches::host).orElse("");
            synchronized (this) {
                Map<Biome, String> more = new IdentityHashMap<>(this.hosts);
                more.put(b, id);
                this.hosts = more;
            }
        }
        return id;
    }

    /** The world's placement: the seed the fork's filter stack gave its land add-ons, (int) world seed * 31 + 977. */
    private WythersPatches patches(GeneratorContext context) {
        long root = context.seed.root();
        WythersPatches p = this.patches;
        if (p == null || this.seedOf != root) {
            p = new WythersPatches((int) root * 31 + 977);
            this.patches = p;
            this.seedOf = root;
        }
        return p;
    }
}
