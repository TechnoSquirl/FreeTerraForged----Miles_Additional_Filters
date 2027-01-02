package addterrain.glaciers;

import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Presets;
import etcodehome.freeterraforged.registries.FTFRegistries;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A probe, not a test: with RIVER_PROBE=seed,x,z,half,out set, lists plain FreeTerraForged's river reaches round (x, z) with their
 * steepest runs (the drop of the water over 48 blocks along them), from his hydrology graph. Skipped otherwise.
 */
class RiverProbeTest {
   @Test
   void probe() throws Exception {
      String spec = System.getenv("RIVER_PROBE");
      Assumptions.assumeTrue(spec != null && !spec.isBlank());
      String[] p = spec.split(",");
      long seed = Long.parseLong(p[0].trim());
      int cx = Integer.parseInt(p[1].trim()), cz = Integer.parseInt(p[2].trim()), half = Integer.parseInt(p[3].trim());
      Path out = Path.of(p[4].trim());
      SharedConstants.tryDetectVersion();
      if (net.neoforged.fml.loading.LoadingModList.get() == null) {
         net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
      }
      Bootstrap.bootStrap();
      Preset preset = Presets.makeFTFDefault();
      RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).freeze();
      HolderGetter<Noise> noises = preset.buildPreviewLookups(registries).lookupOrThrow(FTFRegistries.NOISE);
      GeneratorContext ctx = new GeneratorContext(preset, noises, seed);
      float scale = ctx.levels.terrainScaleFactor;
      Set<HydrologyGraph> graphs = Collections.newSetFromMap(new IdentityHashMap<>());
      Cell c = new Cell();
      for (int z = cz - half; z <= cz + half; z += 1024) {
         for (int x = cx - half; x <= cx + half; x += 1024) {
            c.reset();
            ctx.heightmap.applyTerrain(c, x, z);
            HydrologyGraph g = ctx.heightmap.continent().getRivermap(c).getHydrologyGraph();
            if (g != null) {
               graphs.add(g);
            }
         }
      }
      try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out))) {
         w.println("# graphs " + graphs.size());
         for (HydrologyGraph g : graphs) {
            for (HydrologyGraph.RiverReach r : g.reaches) {
               int n = r.xs.length;
               float[] at = new float[n];
               for (int i = 1; i < n; i++) {
                  at[i] = at[i - 1] + (float) Math.hypot(r.xs[i] - r.xs[i - 1], r.zs[i] - r.zs[i - 1]);
               }
               float best = 0.0F;
               int bi = 0;
               for (int i = 0; i < n; i++) {
                  int j = i;
                  while (j < n - 1 && at[j] - at[i] < 48.0F) {
                     j++;
                  }
                  float drop = (r.waterY[i] - r.waterY[j]) * scale;
                  if (drop > best) {
                     best = drop;
                     bi = i;
                  }
               }
               w.println(String.format(Locale.ROOT, "reach %d order %d n %d len %.0f top %.0f bottom %.0f drop48 %.1f at %.0f %.0f terrain %.0f bed %.1f bank %.1f warp %.1f",
                  r.id, r.strahlerOrder, n, at[n - 1], r.waterY[0] * scale, r.waterY[n - 1] * scale, best, r.xs[bi], r.zs[bi], r.terrainY[bi] * scale,
                  r.bedRadius[bi], r.bankWidth[bi], r.warpSpan));
            }
         }
      }
      ctx.close();
   }
}
