package addterrain.stack;

import addterrain.settings.CoastAmounts;

/** The coast sliders of the lab's worlds: LAB_ and the slider's name (LAB_VARIATION, LAB_CAVE_SIZE ...), as they come where it is not set. */
final class LabCoast {
   private LabCoast() {
   }

   static CoastAmounts amounts() {
      CoastAmounts made = CoastAmounts.PLAIN;
      for (CoastAmounts.Slider s : CoastAmounts.Slider.values()) {
         String v = System.getenv("LAB_" + s.name());
         made = v == null ? made : s.with(made, Float.parseFloat(v));
      }
      return made;
   }
}
