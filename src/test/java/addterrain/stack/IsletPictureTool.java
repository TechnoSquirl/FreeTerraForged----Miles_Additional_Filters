package addterrain.stack;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** A tool, not a test: with ISLET_OUT=folder set, the first islets of the test coast as grids for tools/py/gridview.py. */
class IsletPictureTool {
   @Test
   void write() throws Exception {
      String out = System.getenv("ISLET_OUT");
      Assumptions.assumeTrue(out != null);
      int n = 0;
      for (Isle i : IslesTest.some(60)) {
         if (i.kind != Isle.Kind.ISLET || n >= 4) {
            continue;
         }
         var b = java.nio.ByteBuffer.allocate(96 * 96 * 12).order(java.nio.ByteOrder.LITTLE_ENDIAN);
         for (int z = 0; z < 96; z++) {
            for (int x = 0; x < 96; x++) {
               b.putFloat((float) Math.max(-30.0, i.height(i.x - 48 + x, i.z - 48 + z))).putFloat(0.0F).putFloat(0.0F);
            }
         }
         java.nio.file.Files.write(java.nio.file.Path.of(out, "islet" + n++ + ".f32"), b.array());
      }
   }
}
