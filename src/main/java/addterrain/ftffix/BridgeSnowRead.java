package addterrain.ftffix;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The part of BridgeSnow that runs while the game loads FreeTerraForged's snow decorator: it must touch no class of the game or of another mod. */
public final class BridgeSnowRead {
   private static final String FEATURE = "etcodehome/freeterraforged/world/worldgen/feature/DecorateSnowFeature";
   private static final String CONFIG = FEATURE + "$Config";

   private BridgeSnowRead() {
   }

   /** Puts the read of the smooth setting back before place() calls decorateChunk(); false when there is nothing to do. */
   public static boolean apply(ClassNode feature) {
      for (MethodNode method : feature.methods) {
         if (!method.name.equals("place") || (method.access & Opcodes.ACC_BRIDGE) != 0) {
            continue;
         }
         MethodInsnNode call = null;
         for (AbstractInsnNode i : method.instructions) {
            if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.owner.equals(CONFIG) && f.name.equals("smooth")) {
               return false;
            }
            if (i instanceof MethodInsnNode m && m.owner.equals(FEATURE) && m.name.equals("decorateChunk") && m.desc.endsWith("L" + CONFIG + ";)V")) {
               call = m;
            }
         }
         if (call != null) {
            // the config is the call's last argument, on top of the stack
            InsnList read = new InsnList();
            read.add(new InsnNode(Opcodes.DUP));
            read.add(new FieldInsnNode(Opcodes.GETFIELD, CONFIG, "smooth", "Z"));
            read.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "addterrain/ftffix/BridgeSnow", "withSmooth", "(L" + CONFIG + ";Z)L" + CONFIG + ";", false));
            method.instructions.insertBefore(call, read);
            method.maxStack += 2;
            return true;
         }
      }
      return false;
   }
}
