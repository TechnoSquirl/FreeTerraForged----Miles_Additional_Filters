package addterrain.client;

import addterrain.AdditionalTerrain;
import java.util.HashSet;
import java.util.Set;

/** Our menu's failures: each logged once; the part that failed is left out and FTF's own screen goes on. */
final class MenuLog {
    private static final Set<String> SAID = new HashSet<>();

    private MenuLog() {
    }

    static synchronized void once(String what, Throwable t) {
        if (SAID.add(what)) {
            AdditionalTerrain.LOG.warn("Additional Terrain: {} left as FreeTerraForged has it: {}", what, t.toString());
        }
    }
}
