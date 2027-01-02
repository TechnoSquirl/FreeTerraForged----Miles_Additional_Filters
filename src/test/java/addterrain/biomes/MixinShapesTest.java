package addterrain.biomes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The methods our biome mixins hook into, as plain FreeTerraForged and Minecraft have them (a renamed one would only switch our biomes off). */
class MixinShapesTest {
    private static Class<?> c(String name) throws Exception {
        return Class.forName(name, false, MixinShapesTest.class.getClassLoader());
    }

    private static final String RT = "etcodehome.freeterraforged.world.worldgen.runtime.";

    @Test
    void biomeSelection() throws Exception {
        Class<?> sel = c(RT + "WorldgenBiomeSelection"), ex = c(RT + "WorldgenBiomeSelection$Executable");
        Method possible = sel.getDeclaredMethod("possibleBiomes", c(RT + "WorldgenPlan"));
        assertTrue(Modifier.isStatic(possible.getModifiers()));
        assertEquals(Set.class, possible.getReturnType());
        Method select = ex.getDeclaredMethod("select", c(RT + "WorldgenPlans$SpatialResult"), c("net.minecraft.world.level.biome.Climate$TargetPoint"),
            int.class, int.class, int.class, c("net.minecraft.world.level.biome.Climate$Sampler"), c("etcodehome.freeterraforged.world.worldgen.GeneratorContext"));
        assertEquals(c("net.minecraft.core.Holder"), select.getReturnType());
        ex.getDeclaredMethod("createColumnResolver", c("net.minecraft.world.level.biome.Climate$Sampler"), c("net.minecraft.world.level.levelgen.RandomState"));
        ex.getDeclaredMethod("resolveDetailedOwnedInCell", int.class, int.class, int.class, c("net.minecraft.world.level.biome.Climate$Sampler"), long.class, long.class);
        ex.getDeclaredField("samplerDecoration");
        ex.getMethod("plan");
        ex.getMethod("possibleBiomes");
        c(RT + "WorldgenPlan").getMethod("owner");
        c(RT + "WorldgenOwner").getMethod("registries");
    }

    @Test
    void shore() throws Exception {
        Class<?> roles = c(RT + "TerrainBiomeRoleSelection"), lookup = c("etcodehome.freeterraforged.world.worldgen.cell.heightmap.WorldLookup");
        Method target = roles.getDeclaredMethod("coastalTarget", lookup, c("etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap"),
            c("etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels"), int.class, int.class);
        assertEquals(c("net.minecraft.world.level.biome.Climate$TargetPoint"), target.getReturnType());
        c("etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler").getMethod("getCoastalCell", lookup, int.class, int.class);
        c(RT + "WorldgenPlans$SamplerDecoration").getMethod("sample", c("net.minecraft.world.level.biome.Climate$Sampler"), int.class, int.class, int.class);
    }

    @Test
    void cellsAndContext() throws Exception {
        Class<?> ctx = c("etcodehome.freeterraforged.world.worldgen.GeneratorContext");
        ctx.getField("lookup");
        ctx.getField("filteredChunkCache");
        ctx.getField("seed");
        c("etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler").getMethod("getCachedOrLookup",
            c("etcodehome.freeterraforged.world.worldgen.cell.heightmap.WorldLookup"), int.class, int.class, boolean.class);
        c("etcodehome.freeterraforged.world.worldgen.cell.heightmap.FilteredChunkCache").getMethod("getFilteredChunk", int.class, int.class);
        Class<?> cell = c("etcodehome.freeterraforged.world.worldgen.cell.Cell");
        cell.getField("moisture");
        cell.getField("controlPoint");
    }

    @Test
    void vanilla() throws Exception {
        Class<?> loader = c("net.minecraft.resources.RegistryDataLoader");
        loader.getDeclaredMethod("load", c("net.minecraft.server.packs.resources.ResourceManager"), c("net.minecraft.core.RegistryAccess"), java.util.List.class);
        boolean element = false;
        for (Method m : loader.getDeclaredMethods()) {
            element |= m.getName().equals("loadElementFromResource");
        }
        assertTrue(element, "loadElementFromResource");
        c("net.minecraft.world.level.chunk.status.ChunkStatusTasks").getDeclaredMethod("light", c("net.minecraft.world.level.chunk.status.WorldGenContext"),
            c("net.minecraft.world.level.chunk.status.ChunkStep"), c("net.minecraft.util.StaticCache2D"), c("net.minecraft.world.level.chunk.ChunkAccess"));
    }
}
