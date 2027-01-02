package addterrain.biomes;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import addterrain.guard.Guard;
import addterrain.settings.WorldSettings;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Our biomes (once the Still Life add-on, still_life_wythers): the Wythers biomes and our own lands and finds among Still Life's, with the
 * add-on's few changes to Still Life.
 *
 * - Their data is a built-in pack of the mod (resources/biomes), always on, that joins the game only where Still Life and Nature's Spirit
 *   are installed (its files name both), and never beside the old add-on's jar (it carries the same files and code).
 * - The biomes keep the namespace still_life_wythers, the old add-on's mod id: saved worlds name their biomes by it. Data namespaces are free
 *   in NeoForge; with the old jar gone, no other mod has it.
 * - Placing them into a world (OurBiomeTable, the biome mixins) and the add-on's island and bank fixes are the world's "Our biomes" feature.
 */
public final class OurBiomes {
    public static final String NAMESPACE = "still_life_wythers";
    public static final String PACK_FOLDER = "biomes";
    /** The ids the mod registers in code that the pack's files name (they were the fork's freeterraforged: and the add-on's own). */
    public static final List<String> CODE_IDS = List.of(AdditionalTerrain.MOD_ID + ":wood", AdditionalTerrain.MOD_ID + ":lod_tree",
        AdditionalTerrain.MOD_ID + ":real_chunks");
    static final String STILL_LIFE = "mr_still_life", NATURES_SPIRIT = "natures_spirit", OLD_ADD_ON = "still_life_wythers";

    /** Whether our pack joined the game (Still Life and Nature's Spirit here, the old add-on not). */
    private static volatile boolean data;
    /** Whether the world being played has our biomes on: for the hooks that cannot see the world (IslandLand, BankPockets). */
    private static volatile boolean worldOn;

    private OurBiomes() {
    }

    public static void init(IEventBus bus) {
        // what the pack's files name that is code: registered whatever else is installed (cheap, and a world that has them keeps loading)
        DeferredRegister<PlacementModifierType<?>> placements = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, AdditionalTerrain.MOD_ID);
        placements.register("wood", () -> {
            PlacementModifierType<WoodPlacement> type = () -> WoodPlacement.CODEC;
            WoodPlacement.TYPE = type;
            return type;
        });
        DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> features = DeferredRegister.create(Registries.FEATURE, AdditionalTerrain.MOD_ID);
        features.register("lod_tree", () -> new LodTreeFeature(TreeConfiguration.CODEC));
        features.register("real_chunks", () -> new RealChunksFeature(RealChunksFeature.Config.CODEC));
        placements.register(bus);
        features.register(bus);
        ModList mods = ModList.get();
        data = packWanted(mods::isLoaded);
        if (mods.isLoaded(OLD_ADD_ON)) {
            AdditionalTerrain.LOG.warn("Additional Terrain: the old Still Life add-on (still_life_wythers) is installed: its biomes are used and ours step aside."
                + " Remove its jar: Additional Terrain has them now.");
        } else if (!data) {
            AdditionalTerrain.LOG.info("Additional Terrain: no Still Life with Nature's Spirit here, so our biomes are left out");
        }
        if (data) {
            addterrain.biomes.karst.KarstAddon.register();
            bus.addListener(AddPackFindersEvent.class, e -> e.addPackFinders(ResourceLocation.fromNamespaceAndPath(AdditionalTerrain.MOD_ID, PACK_FOLDER),
                PackType.SERVER_DATA, Component.literal("Additional Terrain: our biomes"), PackSource.BUILT_IN, true, Pack.Position.TOP));
        }
        NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, e -> {
            worldOn = on(e.getServer().registryAccess());
            if (data) {
                AdditionalTerrain.LOG.info("Additional Terrain: our biomes are {} in this world", worldOn ? "placed" : "not placed (the world's \"Our biomes\" is off)");
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> worldOn = false);
    }

    /** Whether the pack joins a game with these mods. */
    static boolean packWanted(Predicate<String> loaded) {
        return loaded.test(STILL_LIFE) && loaded.test(NATURES_SPIRIT) && !loaded.test(OLD_ADD_ON);
    }

    /** Whether our pack is in the game (StillLifeEdits then edits what the game reads). */
    public static boolean data() {
        return data && Guard.enabled(Feature.OUR_BIOMES);
    }

    /** Whether a world (by its registries) places our biomes. */
    public static boolean on(RegistryAccess access) {
        return data() && WorldSettings.of(access).on(Feature.OUR_BIOMES);
    }

    /** Whether the world being played places our biomes. */
    public static boolean worldOn() {
        return worldOn && data();
    }
}
