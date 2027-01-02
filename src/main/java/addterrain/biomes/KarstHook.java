package addterrain.biomes;

import org.jetbrains.annotations.Nullable;

/** Where the filter stack's port (Task 2.1) installs the karst (KarstLand). Empty until then. */
public final class KarstHook {
    private static volatile KarstLand land;

    private KarstHook() {
    }

    public static void install(@Nullable KarstLand karst) {
        land = karst;
    }

    @Nullable
    public static KarstLand land() {
        return land;
    }
}
