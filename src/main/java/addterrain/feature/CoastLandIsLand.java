package addterrain.feature;

import addterrain.Feature;

/**
 * COAST_LAND_IS_LAND: land the climate relabelled as coast that stands as high as a coastal mountain is land all the same. In the
 * ocean's continentalness it took an ocean biome, and shipwrecks lay on hillsides over 100 blocks up. Joins FTF's
 * {@code CellSampler.isElevatedCoastalMountain} (CoastLandIsLand_CellSamplerMixin).
 */
public final class CoastLandIsLand {
    /** FTF's own height (blocks over the water) from which coastal land counts as a mountain. */
    static final float MOUNTAIN_BLOCKS = 36.0F;
    /** The running world's switch, read on the hot path of cell sampling without a lock. */
    private static volatile boolean on;

    private CoastLandIsLand() {
    }

    /** Reads the switch again (the world changed, or the feature was switched off). */
    public static void refresh() {
        on = ServerExtras.on(Feature.COAST_LAND_IS_LAND);
    }

    /** Whether the running world has it on (cheap: asked for every cell). */
    public static boolean on() {
        return on;
    }

    /** Whether coast land (coast: the cell is labelled COAST) at this height is land. */
    public static boolean isLand(boolean coast, float height, float water, float unit) {
        return coast && height - water > MOUNTAIN_BLOCKS * unit;
    }

    /** FTF's answer (ftfSays), with high coast land counted as land too. */
    public static boolean decide(boolean ftfSays, boolean coast, float height, float water, float unit) {
        return ftfSays || isLand(coast, height, water, unit);
    }
}
