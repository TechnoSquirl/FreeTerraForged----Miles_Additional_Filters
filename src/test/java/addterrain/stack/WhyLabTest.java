package addterrain.stack;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Skipped without WHY_AT (x0:z:step:n): what each step of the big pass makes of a line of a world (COAST_LAB). */
class WhyLabTest {
    @Test
    void why() throws Exception {
        String at = System.getenv("WHY_AT"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(at != null && spec != null);
        String[] p = spec.split(";");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true), LabCoast.amounts()));
        GeneratorContext ctx = BigPassTest.withBigPass(FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[1])))).getOrThrow(), Long.parseLong(p[2].trim()));
        try {
            BigPass big = BigPass.of(ctx);
            float unit = ctx.levels.unit, sea = ctx.levels.water;
            for (String line : at.split(",")) {
                String[] q = line.split(":");
                for (int i = 0; i < Integer.parseInt(q[3]); i++) {
                    int x = Integer.parseInt(q[0]) + i * Integer.parseInt(q[2]), z = Integer.parseInt(q[1]);
                    Cell c = new Cell();
                    big.raw(c, x, z);
                    float raw = (c.height - sea) / unit;
                    CoastCliffs.Place pl = big.cliffAt(x, z);
                    float shelf = big.shore().shelf(raw, x, z, 1L);
                    float beach = big.beaches().apply(shelf, raw, x, z);
                    Cell b = new Cell();
                    ctx.heightmap.applyTerrain(b, x, z);
                    float cut = raw > 0.5F ? Math.min(raw, big.cliffCoasts().apply(raw, big.rawLandForTests(), x, z)) : beach;
                    for (Isle isle : big.isles().around(x, z)) {
                        System.out.printf("WHYISLE %d %d %.1f %s%n", x, z, isle.height(x, z), isle);
                    }
                    for (Isle isle : big.isles().around(x, z)) {
                        float up = (float) isle.height(x, z);
                        if (up > beach) {
                            addterrain.arches.Headland[] who = new addterrain.arches.Headland[1];
                            float shaped = big.headlands().shape(up, x, z, who);
                            System.out.printf("WHYSHAPED %d %d pools %.1f headland %.1f %s%n", x, z, big.tidePools().apply(up, x, z), shaped, who[0]);
                            System.out.printf("WHYAFTER %d %d isle %.1f beach on it %.1f seabed on it %.1f shore %.1f coast now %.1f%n", x, z, up, big.beaches().apply(up, raw, x, z), big.seabedForTests(up, x, z),
                                big.shore().distance(x, z), big.coastNowForTests().distance(x, z));
                        }
                    }
                    float bars = -99.0F;
                    String bar = "";
                    for (SandBar s : big.sandBars().around(x, z)) {
                        bars = Math.max(bars, (float) big.sandBars().height(s, x, z));
                        bar = s.toString();
                    }
                    float cliff = Math.min(raw, big.cliffCoasts().apply(raw, big.rawLandForTests(), x, z));
                    float shelved = big.shore().shelf(cliff, x, z, Long.parseLong(p[2].trim())), sanded = big.beaches().apply(shelved, raw, x, z);
                    double under = big.shallows(sanded, x, z);
                    float ledged = big.ledges((float) Math.max(sanded, under), x, z);
                    System.out.printf("WHYS %d %d raw %.1f cliff %.1f shelf %.1f beach %.1f shallows %.1f ledges %.1f shoal %.1f done %.1f off %.0f%n", x, z, raw, cliff, shelved, sanded, under, ledged, big.shoals().sand(x, z), (b.height - sea) / unit, big.shore().distance(x, z));
                    int top = (int) Math.floor((b.height - sea) / unit);
                    if (pl != null) {
                        System.out.printf("WHYWEAR %d %d edge %.1f foot %.0f %.0f under %.1f held %.2f gully %.2f top %d d %.0f%n", x, z, pl.edge(), pl.footX(), pl.footZ(), pl.under(), big.headlands().held(x, z), big.cliffCoasts().wear.gully(pl.footX(), pl.footZ()), top, big.shore().distance(x, z));
                    }
                    System.out.printf("WHYSAND %d %d top %d edge %s under-cliff sand %s sandAt %s beach's %s, d %.0f broad %.0f sandy %.2f, terrain %s measure %.3f%n", x, z, top, pl == null ? "-" : String.format("%.1f high %.1f under %.1f", pl.edge(), pl.high(), pl.under()),
                        pl != null && big.cliffCoasts().sandy(pl, x, z), big.sandAt(x, z, top, new addterrain.arches.Headland[0]), big.beaches().sand(x, z, top), big.shore().distance(x, z), big.beaches().broad(x, z), big.beaches().sandy(x, z), b.terrain.getName(), b.controlPoint);
                    addterrain.arches.Headland[] by = new addterrain.arches.Headland[1];
                    float shaped = big.headlands().shape(cut, x, z, by);
                    System.out.printf("WHY cut %.1f bars %.1f %s shaped %.1f by %s%n", cut, bars, bar, shaped, by[0] == null ? "none" : by[0] + " at " + by[0].where(x, z));
                    System.out.printf("WHY %d %d raw %.1f measure %.3f | edge %s | dist %.0f | shelf %.1f beach %.1f | head %.1f | done %.1f%n", x, z, raw, c.controlPoint, pl == null ? "-" : String.format("%.0f high %.0f under %.0f", pl.edge(), pl.high(), pl.under()),
                        big.shore().distance(x, z), shelf, beach, big.headlands().shape(-30.0F, x, z, new addterrain.arches.Headland[1]), (b.height - sea) / unit);
                }
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }
}
