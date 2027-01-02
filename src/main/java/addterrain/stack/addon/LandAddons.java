package addterrain.stack.addon;

import java.util.ArrayList;
import java.util.List;

/** The land add-ons there are (LandAddon), in the order they were registered. */
public final class LandAddons {
   /** From this much of an addon() mark on, ground is an add-on's. */
   public static final float MARK = 0.05F;
   private static volatile List<LandAddon> all = List.of();

   private LandAddons() {
   }

   public static synchronized void register(LandAddon addon) {
      if (!all.contains(addon)) {
         List<LandAddon> more = new ArrayList<>(all);
         more.add(addon);
         all = List.copyOf(more);
      }
   }

   public static List<LandAddon> all() {
      return all;
   }

   public static List<LandAddon.World> open(LandAddon.Land land) {
      return all.stream().map(addon -> addon.open(land)).toList();
   }

   /** Tests only. */
   public static synchronized void clearForTests() {
      all = List.of();
   }
}
