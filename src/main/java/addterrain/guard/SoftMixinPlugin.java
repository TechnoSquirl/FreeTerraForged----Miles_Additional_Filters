package addterrain.guard;

import addterrain.Feature;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** A mixin whose target class is missing (FTF changed) is skipped, and its feature switched off, instead of stopping the game. */
public class SoftMixinPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String resource = targetClassName.replace('.', '/') + ".class";
        ClassLoader loader = SoftMixinPlugin.class.getClassLoader();
        boolean present = loader.getResource(resource) != null || ClassLoader.getSystemResource(resource) != null;
        if (!present) {
            Feature f = Feature.ofMixin(mixinClassName);
            if (f != null) {
                Guard.switchOff(f, "its target " + targetClassName + " is not in this FreeTerraForged");
            }
        }
        return present;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".BridgeSnow_DecorateSnowMixin")) {
            addterrain.ftffix.BridgeSnowRead.apply(targetClass);
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
