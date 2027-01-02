package addterrain.ftffix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import etcodehome.freeterraforged.world.worldgen.feature.DecorateSnowFeature;
import java.io.InputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class BridgeSnowTest {
   private static ClassNode ftf() throws Exception {
      try (InputStream in = DecorateSnowFeature.class.getResourceAsStream("DecorateSnowFeature.class")) {
         ClassNode node = new ClassNode();
         new ClassReader(in).accept(node, 0);
         return node;
      }
   }

   /** Reads of Config.smooth in the methods that place the feature. */
   private static int reads(ClassNode node) {
      int found = 0;
      for (MethodNode m : node.methods) {
         if (m.name.equals("place")) {
            for (AbstractInsnNode i : m.instructions) {
               if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.name.equals("smooth")) {
                  found++;
                  assertTrue(i.getNext() instanceof MethodInsnNode call && call.name.equals("withSmooth"), "what was read is used");
               }
            }
         }
      }
      return found;
   }

   @Test
   @DisplayName("FTF 1.0.0096 reads its smooth setting where Lifeforged's hook looks for it, once")
   void theReadIsBack() throws Exception {
      ClassNode node = ftf();
      assertEquals(0, reads(node), "this FreeTerraForged has the read itself: the fix is no longer needed");
      assertTrue(BridgeSnowRead.apply(node));
      assertEquals(1, reads(node));
      assertFalse(BridgeSnowRead.apply(node), "a second time changes nothing");
      assertEquals(1, reads(node));
   }

   @Test
   @DisplayName("Smoothing switched off changes that setting alone")
   void onlySmooth() {
      DecorateSnowFeature.Config config = new DecorateSnowFeature.Config(true, true, null, true, true);
      assertSame(config, BridgeSnow.withSmooth(config, true));
      assertEquals(new DecorateSnowFeature.Config(true, false, null, true, true), BridgeSnow.withSmooth(config, false));
   }

   @Test
   @DisplayName("Without Lifeforged its cliff snow rule says nothing")
   void noBridge() {
      assertEquals(null, BridgeSnow.erosion(null, 1, 2, 0.5F));
   }
}
