package addterrain.guard;

import addterrain.AdditionalTerrain;
import addterrain.Feature;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Every hook into FreeTerraForged runs through here. If FTF changed under us (a method gone, a field renamed, any failure), the
 * feature is switched off for the session and logged once; the game goes on as plain FTF.
 */
public final class Guard {
    private static final Set<Feature> OFF = EnumSet.noneOf(Feature.class);

    private Guard() {
    }

    public static synchronized boolean enabled(Feature f) {
        return !OFF.contains(f);
    }

    /** Switches a feature off for the session, saying why, once. */
    public static synchronized void switchOff(Feature f, String why) {
        if (OFF.add(f)) {
            AdditionalTerrain.LOG.warn("Additional Terrain: '{}' switched off for this session: {}", f.key(), why);
        }
    }

    public static void run(Feature f, Runnable r) {
        if (!enabled(f)) {
            return;
        }
        try {
            r.run();
        } catch (Throwable t) {
            switchOff(f, t.toString());
        }
    }

    public static <T> T call(Feature f, Supplier<T> s, T fallback) {
        if (!enabled(f)) {
            return fallback;
        }
        try {
            return s.get();
        } catch (Throwable t) {
            switchOff(f, t.toString());
            return fallback;
        }
    }

    /** Tests only: every feature on again. */
    static synchronized void resetForTests() {
        OFF.clear();
    }
}
