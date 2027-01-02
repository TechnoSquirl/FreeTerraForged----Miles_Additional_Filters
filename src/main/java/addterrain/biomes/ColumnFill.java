package addterrain.biomes;

import addterrain.AdditionalTerrain;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.biome.FTFClimateSampler;
import etcodehome.freeterraforged.world.worldgen.biome.UndergroundBiomeSurfaceProtection;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntFunction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jetbrains.annotations.Nullable;

/** The chunk a thread is filling with biomes, its columns' known ones kept while it does (ColumnBiomes). */
public final class ColumnFill {
    private static final ThreadLocal<ColumnBiomes<Holder<Biome>>> NOW = new ThreadLocal<>();
    /** Testing: every kept biome is worked out as well and compared (-Dadditional_terrain.checkBiomes=true). */
    private static final boolean CHECK = Boolean.getBoolean("additional_terrain.checkBiomes");
    private static final AtomicLong CHECKED = new AtomicLong(), WRONG = new AtomicLong();

    private ColumnFill() {
    }

    public static void fill(ChunkAccess chunk, Runnable work) {
        addterrain.feature.RingSearch.chunk();
        ColumnBiomes<Holder<Biome>> before = NOW.get();
        NOW.set(new ColumnBiomes<>((chunk.getHeightAccessorForGeneration().getMaxSection() << 2) - 1));
        try {
            work.run();
        } finally {
            if (before == null) {
                NOW.remove();
            } else {
                NOW.set(before);
            }
        }
    }

    public static Holder<Biome> at(int quartX, int quartY, int quartZ, Climate.Sampler sampler, IntFunction<Holder<Biome>> by) {
        ColumnBiomes<Holder<Biome>> now = NOW.get();
        if (now == null) {
            return by.apply(quartY);
        }
        if (!CHECK) {
            return now.at(quartX, quartY, quartZ, () -> clear(sampler, quartX, quartZ), by);
        }
        int kept = now.kept();
        Holder<Biome> is = now.at(quartX, quartY, quartZ, () -> clear(sampler, quartX, quartZ), by);
        if (now.kept() != kept) {
            Holder<Biome> real = by.apply(quartY);
            long wrong = real == is ? WRONG.get() : WRONG.incrementAndGet(), n = CHECKED.incrementAndGet();
            if (real != is && wrong < 20 || n % 1000000 == 0) {
                AdditionalTerrain.LOG.info("Additional Terrain: biomes kept up the columns checked: {} of {} wrong{}", wrong, n,
                    real == is ? "" : ", at " + quartX * 4 + " " + quartY * 4 + " " + quartZ * 4 + " " + is.getRegisteredName() + " for " + real.getRegisteredName());
            }
        }
        return is;
    }

    /** The first cell clear of the ground at a column: over the land there and out of the depth caves' biomes reach up to. */
    private static int clear(@Nullable Climate.Sampler sampler, int quartX, int quartZ) {
        if (!((Object) sampler instanceof FTFClimateSampler ftf)) {
            return Integer.MAX_VALUE;
        }
        GeneratorContext context = ftf.climateQuerySemantics().surfaceContext();
        if (context == null || context.lookup == null) {
            return Integer.MAX_VALUE;
        }
        Cell cell = CellSampler.getCachedOrLookup(context.lookup, quartX << 2, quartZ << 2, false);
        int land = context.levels.scale(cell.height);
        int clear = UndergroundBiomeSurfaceProtection.coverageZeroThresholdY(Math.min(context.levels.worldHeight - 1, land),
            context.biomeSurfaceEnvelope.minimumSurfaceY(context, quartX, quartZ));
        return Math.floorDiv(Math.max(clear, land) + 3, 4);
    }
}
