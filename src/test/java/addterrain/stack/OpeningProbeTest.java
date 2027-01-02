package addterrain.stack;

import addterrain.arches.ArchFill;
import addterrain.arches.Headland;
import addterrain.arches.Headlands;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class OpeningProbeTest {
    @Test
    void probe() {
        String spec = System.getenv("OPENING_PROBE");
        Assumptions.assumeTrue(spec != null && !spec.isBlank());
        String[] p = spec.split(",");
        long seed = Long.parseLong(p[0].trim());
        int ax = Integer.parseInt(p[1].trim()), az = Integer.parseInt(p[2].trim());
        BigPassTest.world();
        GeneratorContext ctx = BigPassTest.withBigPass(addterrain.settings.TerrainPack.defaults(), seed);
        addterrain.feature.ServerExtras.set(new addterrain.settings.TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
        try {
            Headlands hl = BigPass.of(ctx).headlands();
            Headland[] near = hl.near(ax & ~15, az & ~15, (ax & ~15) + 15, (az & ~15) + 15);
            ArchFill.Ground ground = (x, z) -> {
                Cell[] cells = ctx.filteredChunkCache.getFilteredChunk(x >> 4, z >> 4);
                return ctx.levels.scale(cells[((z & 15) << 4) | (x & 15)].height) - 1;
            };
            for (Headland h : near) {
                System.out.println("OPEN " + h + " cap " + h.fit(ground) + " ground at spot " + ground.top(ax, az));
                StringBuilder b = new StringBuilder("OPEN column");
                for (int y = 55; y <= 80; y++) {
                    b.append(' ').append(y).append(h.inOpening(ax, y, az, h.fit(ground)) ? "o" : "-");
                }
                System.out.println(b);
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }
}
