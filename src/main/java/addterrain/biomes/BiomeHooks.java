package addterrain.biomes;

import addterrain.AdditionalTerrain;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenBiomeSelection;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenPlan;

/**
 * The game side of the biome mixins (mixin.biomes): what they ask of FTF's plan, in one place. A plan that cannot tell (a preview, a direct
 * custom biome source) gets nothing of ours; only a changed FTF (a missing method: LinkageError) reaches Guard and switches our biomes off.
 */
public final class BiomeHooks {
    /** Said once a game: how many of ours the first world plan got, and the first biome choice found. */
    private static final AtomicBoolean SAID_POSSIBLE = new AtomicBoolean(), SAID_TABLE = new AtomicBoolean();

    private BiomeHooks() {
    }

    /** A world plan's possible biomes, ours added where the world has them on. */
    public static Set<Holder<Biome>> possible(WorldgenPlan plan, Set<Holder<Biome>> possible) {
        RegistryAccess access = ours(plan);
        if (access == null) {
            return possible;
        }
        Set<Holder<Biome>> more = OurBiomeTable.withOurs(possible, access);
        if (SAID_POSSIBLE.compareAndSet(false, true)) {
            AdditionalTerrain.LOG.info("Additional Terrain (our biomes): {} of ours join the world's {} possible biomes", more.size() - possible.size(), possible.size());
        }
        return more;
    }

    /** The table of one biome choice (FTF's Executable), or null where its world has none of ours. */
    @Nullable
    public static OurBiomeTable table(WorldgenBiomeSelection.Executable selection) {
        if (ours(selection.plan()) == null) {
            return null;
        }
        OurBiomeTable table = OurBiomeTable.of(selection.possibleBiomes());
        if (SAID_TABLE.compareAndSet(false, true)) {
            AdditionalTerrain.LOG.info("Additional Terrain (our biomes): FTF's biome choice {} them", table == null ? "has none of" : "places");
        }
        return table;
    }

    /** The plan's registries where it places our biomes, else null. */
    @Nullable
    private static RegistryAccess ours(@Nullable WorldgenPlan plan) {
        if (plan == null || !OurBiomes.data()) {
            return null;
        }
        try {
            if (plan.providerSelection().directInput().isPresent() || plan.owner() == null) {
                return null;
            }
            RegistryAccess access = plan.owner().registries();
            return access != null && OurBiomes.on(access) ? access : null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }
}
