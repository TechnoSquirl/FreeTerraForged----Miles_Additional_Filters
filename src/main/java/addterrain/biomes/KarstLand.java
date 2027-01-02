package addterrain.biomes;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;

/**
 * STUB for Task 2.1 (the filter stack in the mod): tower karst's place in the land.
 *
 * In the fork the karst was a land add-on (LandAddon/LandAddons) run inside StackTiles: it shaped the finished land (Karst.towers), marked its
 * ground in Cell.addon, gave limestone to the rock beds, ran chunk passes before and after the features (KarstPasses, KarstFlora) and placed its
 * two biomes by what really stood there (KarstBiome). None of that exists on plain FreeTerraForged: it comes back when the filter stack's port
 * (Task 2.1) calls a KarstLand at those places and installs it here (KarstHook.install). The karst's code waits, moved but not compiled, in
 * src/pending/karst (see its README for what each part needs from the stack).
 *
 * Until then no KarstLand is installed: tower_karst and karst_valley are in the pack (for old worlds) but placed nowhere.
 */
public interface KarstLand {
    /** The biomes it places itself (tower_karst, karst_valley): added to the world's possible biomes while it is installed. */
    List<String> biomes();

    /**
     * The biome for a spot (in fours of blocks) after our lands: the towers take tower karst, the valley floors between them karst valley.
     * mine: the holders of biomes(), null where the world lacks one. (The fork's KarstBiome.limit.)
     */
    Holder<Biome> biome(GeneratorContext context, Holder<Biome>[] mine, int quartX, int quartZ, Holder<Biome> biome);
}
