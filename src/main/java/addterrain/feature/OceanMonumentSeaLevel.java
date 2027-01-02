package addterrain.feature;

/**
 * DEEP_MONUMENTS: an ocean monument is 23 tall, and three of water stand over its top, so its floor lies at least 26 under the sea
 * level. FTF set it on the sea floor; where the sea was shallow it stood out of the water. It may be sunk 8 into the sea floor for
 * the water it needs; where even that is not enough, none is built.
 */
public final class OceanMonumentSeaLevel {
    /** How far under the sea level (blocks) a monument's floor is at least, and how deep it may be sunk into the sea floor for that. */
    public static final int UNDER = 26, SUNK = 8;

    private OceanMonumentSeaLevel() {
    }

    /** Whether a monument can stand where the highest sea floor under it lies at seaFloor. */
    public static boolean deepEnough(int seaFloor, int seaLevel) {
        return seaFloor <= seaLevel - UNDER + SUNK;
    }

    /** The monument's floor: on the sea floor, but never higher than the water allows. */
    public static int floor(int seaFloor, int seaLevel) {
        return Math.min(seaFloor, seaLevel - UNDER);
    }
}
