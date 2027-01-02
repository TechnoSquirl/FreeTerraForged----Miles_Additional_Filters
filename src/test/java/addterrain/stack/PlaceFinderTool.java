package addterrain.stack;

import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Presets;
import etcodehome.freeterraforged.registries.FTFRegistries;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

/** Not a test: finds places with rivers beside high land in FreeTerraForged's default land of a seed (AT_FIND=seed), for server checks. */
class PlaceFinderTool {
    @Test
    void find() {
        String seed = System.getenv("AT_FIND");
        if (seed == null || seed.isEmpty()) {
            return;
        }
        SharedConstants.tryDetectVersion();
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        Bootstrap.bootStrap();
        String presetFile = System.getenv("AT_FIND_PRESET");
        Preset preset = Presets.makeFTFDefault();
        if (presetFile != null && !presetFile.isEmpty()) {
            try (java.io.Reader r = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of(presetFile))) {
                preset = Preset.DIRECT_CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseReader(r)).getOrThrow();
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        }
        HolderGetter<Noise> noises = preset.buildPreviewLookups(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).freeze()).lookupOrThrow(FTFRegistries.NOISE);
        Terrain.serverStopped();
        GeneratorContext ctx = new GeneratorContext(preset, noises, Long.parseLong(seed));
        float sea = ctx.levels.water, unit = ctx.levels.unit;
        List<long[]> found = new ArrayList<>();
        Cell c = new Cell();
        for (int tz = -30; tz <= 30; tz += 2) {
            for (int tx = -30; tx <= 30; tx += 2) {
                int river = 0, high = 0, mountain = 0, land = 0;
                for (int z = 0; z < 256; z += 32) {
                    for (int x = 0; x < 256; x += 32) {
                        ctx.heightmap.apply(c.reset(), tx * 256 + x, tz * 256 + z, false);
                        float h = (c.height - sea) / unit;
                        land += h > 1 ? 1 : 0;
                        high += h > 30 ? 1 : 0;
                        mountain += h > 90 ? 1 : 0;
                        river += (c.terrain.isRiver() || c.terrain.isLake()) && c.riverWaterLevel > sea + 2 * unit ? 1 : 0;
                    }
                }
                if (land == 64 && river >= 2 && high >= 20) {
                    ctx.heightmap.apply(c.reset(), tx * 256 + 128, tz * 256 + 128, true);
                    float t = 0.5F + 0.5F * c.temperature, m = 0.5F + 0.5F * c.moisture;
                    int climate = 2 * (t < 0.36F ? 0 : t < 0.62F ? 1 : 2) + (m < 0.5F ? 0 : 1);
                    found.add(new long[] {river * 10L + mountain * 3L + high, tx * 256 + 128, tz * 256 + 128, river, high, mountain, climate});
                }
            }
        }
        found.sort((a, b) -> Long.compare(b[0], a[0]));
        int[] shown = new int[6];
        for (long[] f : found) {
            if (shown[(int)f[6]]++ < 4) {
                System.out.printf("FIND climate %d %d:%d rivers %d high %d mountains %d%n", f[6], f[1], f[2], f[3], f[4], f[5]);
            }
        }
        ctx.close();
    }
}
