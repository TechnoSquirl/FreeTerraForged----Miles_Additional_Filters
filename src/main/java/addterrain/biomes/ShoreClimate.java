package addterrain.biomes;

import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenPlans;
import net.minecraft.world.level.biome.Climate;
import org.jetbrains.annotations.Nullable;

/**
 * The climate of the dry edge of the sea. Where a cell of sea reaches onto dry ground FreeTerraForged picks a land biome for it, but by its
 * own climate as it stands in the cell, not by the one every other biome is chosen by (its plan's sampler, which other mods may translate:
 * the Still Life bridge's latitude climate). Along a whole coast that gave a strip of another climate's biome: arctic desert and its snow
 * beside savanna (world 68, 96640 -4210). Here such a cell gets the climate of the nearest cell of land, asked for as any other.
 */
public final class ShoreClimate {
    /** How a cell's climate is asked for, by the thread that is choosing a biome; null outside that. */
    private static final ThreadLocal<Sample> SAMPLE = new ThreadLocal<>();
    /** The last dry block FreeTerraForged looked at for the cell it is choosing for. */
    private static final ThreadLocal<int[]> DRY = ThreadLocal.withInitial(() -> new int[2]);

    private ShoreClimate() {
    }

    /** The climate at a cell (in fours of blocks). */
    public interface Sample {
        Climate.TargetPoint at(int quartX, int quartZ);
    }

    /** Whether a block is land, by the land before its last filters. */
    public interface Land {
        boolean at(int x, int z);
    }

    /** From here until leave(before) this thread asks for climates so; what held before. */
    @Nullable
    public static Sample enter(WorldgenPlans.SamplerDecoration by, Climate.Sampler sampler) {
        Sample before = SAMPLE.get();
        SAMPLE.set((qx, qz) -> by.sample(sampler, qx, 16, qz));
        return before;
    }

    public static void leave(@Nullable Sample before) {
        if (before == null) {
            SAMPLE.remove();
        } else {
            SAMPLE.set(before);
        }
    }

    public static void dry(int x, int z) {
        int[] at = DRY.get();
        at[0] = x;
        at[1] = z;
    }

    /** What FreeTerraForged found for the dry block it looked at last, by the climate every biome is chosen by. */
    @Nullable
    public static Climate.TargetPoint translate(@Nullable Climate.TargetPoint found, Land land) {
        int[] at = DRY.get();
        return of(found, at[0], at[1], land, SAMPLE.get());
    }

    @Nullable
    static Climate.TargetPoint of(@Nullable Climate.TargetPoint found, int x, int z, Land land, @Nullable Sample sample) {
        if (found == null || sample == null) {
            return found;
        }
        int[] cell = land(x, z, land);
        Climate.TargetPoint t = cell == null ? sample.at(x >> 2, z >> 2) : sample.at(cell[0], cell[1]);
        return new Climate.TargetPoint(t.temperature(), t.humidity(), cell == null ? found.continentalness() : t.continentalness(), t.erosion(), 0L, t.weirdness());
    }

    /** The nearest cell of land (by its corner, where its climate is measured) to a block, its own and two round it; null where there is none. */
    @Nullable
    static int[] land(int x, int z, Land land) {
        int[] best = null;
        int far = Integer.MAX_VALUE;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                int qx = (x >> 2) + dx, qz = (z >> 2) + dz, ox = (qx << 2) - x, oz = (qz << 2) - z, d = ox * ox + oz * oz;
                if (d < far && land.at(qx << 2, qz << 2)) {
                    far = d;
                    best = new int[] {qx, qz};
                }
            }
        }
        return best;
    }
}
