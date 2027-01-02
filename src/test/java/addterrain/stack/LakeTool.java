package addterrain.stack;

import addterrain.settings.TerrainPack;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Presets;
import etcodehome.freeterraforged.registries.FTFRegistries;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.CellPopulator;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

/** Not a test: water of FTF's lakes and rivers round a place (AT_LAKE=seed:x:z) with and without parts of the big pass. */
class LakeTool {
    @Test
    void lakes() {
        String arg = System.getenv("AT_LAKE");
        if (arg == null || arg.isEmpty()) {
            return;
        }
        String[] a = arg.split(":");
        long seed = Long.parseLong(a[0]);
        int cx = Integer.parseInt(a[1]), cz = Integer.parseInt(a[2]);
        SharedConstants.tryDetectVersion();
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        Bootstrap.bootStrap();
        Preset preset = Presets.makeFTFDefault();
        HolderGetter<Noise> noises = preset.buildPreviewLookups(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).freeze()).lookupOrThrow(FTFRegistries.NOISE);
        FilterSettings defaults = TerrainPack.defaults();
        for (int v = 0; v < 5; v++) {
            BigPass.REAL_OFF = v == 2 || v == 4;
            BigPass.SINK_OFF = v == 3 || v == 4;
            Terrain.serverStopped();
            GeneratorContext ctx = new GeneratorContext(preset, noises, seed);
            BigPass big = null;
            if (v > 0) {
                Terrain.serverStarting(defaults);
                Heightmap hm = ctx.heightmap;
                CellPopulator wrapped = Terrain.wrap(ctx, hm.terrain(), hm.terrainFrequency(), hm.levels());
                Heightmap with = new Heightmap(wrapped, hm.region(), hm.continent(), hm.climate(), hm.levels(), hm.controlPoints(), hm.terrainFrequency(), hm.terrainCeiling(), hm.metaRegions());
                big = (BigPass) wrapped;
                big.bind(with);
                hm.continent().bindHeightmap(with, preset.rivers(), ctx.seed.root());
                ctx.heightmap = with;
            }
            int water = 0, n = 0;
            double mean = 0;
            Cell c = new Cell();
            for (int z = cz - 160; z < cz + 160; z += 4) {
                for (int x = cx - 160; x < cx + 160; x += 4) {
                    ctx.heightmap.apply(c.reset(), x, z, false);
                    n++;
                    mean += (c.height - ctx.levels.water) / ctx.levels.unit;
                    if ((c.terrain.isLake() || c.terrain.isRiver()) && c.riverWaterLevel > ctx.levels.water) {
                        water++;
                    }
                }
            }
            String type = "";
            if (big != null) {
                int t = big.placement().at(Math.floorDiv(cx, 64), Math.floorDiv(cz, 64));
                type = t < 0 ? "none" : big.placement().types().get(t).name + " (climate " + big.placement().climate(Math.floorDiv(cx, 64), Math.floorDiv(cz, 64)) + ")";
            }
            System.out.printf("LAKE %s: water %d of %d, mean height %.1f %s%n", new String[] {"plain", "big pass", "no real land", "no curves", "neither"}[v], water, n, mean / n, type);
            ctx.close();
        }
        BigPass.REAL_OFF = BigPass.SINK_OFF = false;
        Terrain.serverStopped();
    }
}
