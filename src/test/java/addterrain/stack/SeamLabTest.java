package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.continent.uplift.UpliftContinentGenerator;
import etcodehome.freeterraforged.world.worldgen.noise.domain.Domain;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without SEAM_AT (x:z0:z1:step): FreeTerraForged's own coast measure along a line, as it comes. */
class SeamLabTest {
    private static Object get(Object of, Class<?> c, String n) throws Exception {
        for (; c != null; c = c.getSuperclass()) {
            try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(of); } catch (NoSuchFieldException e) { }
        }
        throw new NoSuchFieldException(n);
    }

    @Test
    void seam() throws Exception {
        String at = System.getenv("SEAM_AT"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            UpliftContinentGenerator g = (UpliftContinentGenerator) ctx.heightmap.continent();
            Domain warp = (Domain) get(g, g.getClass(), "warp");
            float f = (float) get(g, g.getClass(), "frequency");
            System.out.println("SEAM frequency " + f + " jitter " + get(g, g.getClass(), "jitter") + " region " + ctx.heightmap.region() .getClass());
            for (String line : at.split(",")) {
                String[] q = line.split(":");
                for (int z = Integer.parseInt(q[1]); z <= Integer.parseInt(q[2]); z += Integer.parseInt(q[3])) {
                    int x = Integer.parseInt(q[0]);
                    Cell c = new Cell();
                    g.apply(c, x * ctx.heightmap.terrainFrequency(), z * ctx.heightmap.terrainFrequency());
                    Cell d = new Cell();
                    g.apply(d, x, z);
                    System.out.printf("SEAM %d %d measure %.4f dist %.5f id %.4f centre %d %d | warped %.5f %.5f size %.3f%n", x, z, d.controlPoint, d.continentDistance, d.continentId, d.continentX, d.continentZ,
                        warp.getX(x, z, 0) * f, warp.getZ(x, z, 0) * f, d.continentSizeModifier);
                }
            }
        } finally {
            ctx.close();
        }
    }
}
