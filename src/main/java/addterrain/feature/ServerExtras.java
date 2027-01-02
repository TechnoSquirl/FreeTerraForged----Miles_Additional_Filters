package addterrain.feature;

import addterrain.Feature;
import addterrain.guard.Guard;
import addterrain.settings.TerrainExtras;

/**
 * The running world's settings, read from the server's registries when it starts (WorldSettings.of) and dropped when it stops. For
 * hooks that are given no registries (cell sampling, the stronghold rings). One server runs at a time, and every dimension of it
 * has the same settings, so this is per server, not per dimension. With no world running (FTF's preview in the menu) all are off.
 */
public final class ServerExtras {
    private static volatile TerrainExtras current = TerrainExtras.none();
    /** Whether a server runs: its world has its own coast sliders, never the customizer's. */
    private static volatile boolean running;
    private static volatile addterrain.settings.CoastAmounts preview = addterrain.settings.CoastAmounts.PLAIN;

    private ServerExtras() {
    }

    public static void set(TerrainExtras extras) {
        current = extras == null ? TerrainExtras.none() : extras;
        running = true;
        CoastLandIsLand.refresh();
    }

    public static void clear() {
        set(TerrainExtras.none());
        running = false;
    }

    /** The coast sliders a world made now gets: the running server's, else the customizer's (for its previews). */
    public static addterrain.settings.CoastAmounts coast() {
        return running ? current.coast() : preview;
    }

    /** The coast sliders the customizer's previews are made with. */
    public static void preview(addterrain.settings.CoastAmounts coast) {
        preview = coast == null ? addterrain.settings.CoastAmounts.PLAIN : coast;
    }

    /** Whether the running world has the feature on, and it was not switched off for the session. */
    public static boolean on(Feature f) {
        return current.on(f) && Guard.enabled(f);
    }
}
