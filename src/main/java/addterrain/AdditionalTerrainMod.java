package addterrain;

import addterrain.feature.RingSearch;
import addterrain.feature.ServerExtras;
import addterrain.biomes.OurBiomes;
import addterrain.settings.TerrainExtras;
import addterrain.settings.NewWorldDefaults;
import addterrain.settings.TerrainPack;
import addterrain.settings.WorldSettings;
import addterrain.stack.FilterSettings;
import addterrain.stack.Terrain;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.minecraft.core.RegistryAccess;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

/** The NeoForge entry point: our datapack registry for the world's settings, our biomes (OurBiomes), and one line in the log. */
@Mod(AdditionalTerrain.MOD_ID)
public final class AdditionalTerrainMod {
    public AdditionalTerrainMod(IEventBus bus) {
        bus.addListener(DataPackRegistryEvent.NewRegistry.class, e -> {
            e.dataPackRegistry(WorldSettings.REGISTRY, TerrainExtras.CODEC);
            e.dataPackRegistry(TerrainPack.REGISTRY, FilterSettings.CODEC);
        });
        // the world's settings for hooks given no registries, and its terrain stack, before any chunk is made
        NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, e -> {
            // a new world made without the customizer: our defaults (before anything reads the world's settings)
            try {
                RegistryAccess access = e.getServer().registryAccess();
                boolean staged = WorldSettings.findOwn(access).isPresent() || TerrainPack.findOwn(access).isPresent();
                boolean ftf = access.registry(net.minecraft.core.registries.Registries.LEVEL_STEM)
                    .flatMap(r -> r.getOptional(net.minecraft.world.level.dimension.LevelStem.OVERWORLD))
                    .map(stem -> stem.generator() instanceof etcodehome.freeterraforged.world.worldgen.runtime.TerraForgedChunkGenerator).orElse(false);
                NewWorldDefaults.serverStarting(staged, ftf, e.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT),
                    e.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.DATAPACK_DIR));
            } catch (Throwable t) {
                AdditionalTerrain.LOG.warn("Additional Terrain: could not give the new world our defaults: {}", t.toString());
            }
            ServerExtras.set(WorldSettings.of(e.getServer().registryAccess()));
            Terrain.serverStarting(TerrainPack.find(e.getServer().registryAccess()).orElse(null));
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> { RingSearch.stop(); addterrain.locate.LocateCommand.stop(); });
        // /additional_terrain locate ...: guarded, so a change in the game's commands never keeps the mod from loading
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class, e -> {
            try {
                addterrain.locate.LocateCommand.started();
                addterrain.locate.LocateCommand.register(e.getDispatcher());
            } catch (Throwable t) {
                AdditionalTerrain.LOG.warn("Additional Terrain: could not add the locate command: {}", t.toString());
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> { ServerExtras.clear(); Terrain.serverStopped(); NewWorldDefaults.serverStopped(); });
        OurBiomes.init(bus);
        addterrain.rocks.DesertRocks.register();
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> sayWorldSettings(e.getServer().registryAccess()));
        String ftf = ModList.get().getModContainerById("freeterraforged").map(c -> c.getModInfo().getVersion().toString()).orElse("(not found)");
        AdditionalTerrain.LOG.info("Additional Terrain loaded beside FreeTerraForged {}", ftf);
    }

    private static void sayWorldSettings(RegistryAccess access) {
        java.util.Optional<TerrainExtras> extras = WorldSettings.find(access);
        java.util.Optional<FilterSettings> stack = TerrainPack.find(access);
        if (extras.isEmpty() && stack.isEmpty()) {
            AdditionalTerrain.LOG.info("Additional Terrain: no settings in this world, so it generates as plain FreeTerraForged");
            return;
        }
        TerrainExtras on = extras.orElse(TerrainExtras.none());
        AdditionalTerrain.LOG.info("Additional Terrain: this world's features on: {}",
            on.features().isEmpty() ? "none" : on.features().keySet().stream().map(Feature::key).sorted().toList());
        stack.ifPresent(s -> AdditionalTerrain.LOG.info("Additional Terrain: this world's terrain stack is {} ({} filters)",
            s.enabled ? "on" : "off", s.acting().runOrder().size()));
    }
}
