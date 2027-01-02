package addterrain.glaciers;

import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Presets;
import etcodehome.freeterraforged.registries.FTFRegistries;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A probe, not a test: with LAND_PROBE=seed,x,z,half,step,out set, writes plain FreeTerraForged's default preset's land round (x, z)
 * (raw land with its rivers, before filters) as a table: x z height(blocks) riverWater(blocks or 0) terrain temperature. Skipped otherwise.
 */
class LandProbeTest {
   @Test
   void probe() throws Exception {
      String spec = System.getenv("LAND_PROBE");
      Assumptions.assumeTrue(spec != null && !spec.isBlank());
      String[] p = spec.split(",");
      long seed = Long.parseLong(p[0].trim());
      int cx = Integer.parseInt(p[1].trim()), cz = Integer.parseInt(p[2].trim()), half = Integer.parseInt(p[3].trim()), step = Integer.parseInt(p[4].trim());
      Path out = Path.of(p[5].trim());
      SharedConstants.tryDetectVersion();
      if (net.neoforged.fml.loading.LoadingModList.get() == null) {
         net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
      }
      Bootstrap.bootStrap();
      Preset preset = Presets.makeFTFDefault();
      RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).freeze();
      HolderGetter<Noise> noises = preset.buildPreviewLookups(registries).lookupOrThrow(FTFRegistries.NOISE);
      GeneratorContext ctx = new GeneratorContext(preset, noises, seed);
      int n = 2 * half / step + 1;
      String[] rows = new String[n];
      long t0 = System.nanoTime();
      IntStream.range(0, n).parallel().forEach(j -> {
         StringBuilder b = new StringBuilder();
         Cell c = new Cell();
         for (int i = 0; i < n; i++) {
            int x = cx - half + i * step, z = cz - half + j * step;
            c.reset();
            ctx.heightmap.apply(c, x, z, true);
            boolean wet = c.terrain != null && (c.terrain.isRiver() || c.terrain.isLake()) && c.riverWaterLevel > 0.0F;
            b.append(x).append(' ').append(z).append(' ').append(ctx.levels.scale(c.height)).append(' ')
               .append(wet ? ctx.levels.scale(c.riverWaterLevel) : 0).append(' ').append(c.terrain == null ? "-" : c.terrain.getName()).append(' ')
               .append(String.format(java.util.Locale.ROOT, "%.3f", c.temperature)).append('\n');
         }
         rows[j] = b.toString();
      });
      try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out))) {
         w.println("# seed " + seed + " unit " + ctx.levels.terrainScaleFactor + " sea " + ctx.levels.waterLevel + " ms " + (System.nanoTime() - t0) / 1000000L);
         for (String r : rows) {
            w.print(r);
         }
      }
      ctx.close();
   }
}
