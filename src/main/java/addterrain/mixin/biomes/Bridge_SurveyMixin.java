package addterrain.mixin.biomes;

import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * As a world opens the Still Life bridge (Lifeforged, by its own authors; its jar is not changed) measures the land at some 150,000 places,
 * everything else waiting for it. Our coasts are left out of that (BigPass.withoutCoasts), as they are in the preview of a new world: looking
 * for them at every place took a minute and more. Without Lifeforged, or with one that has no such survey, nothing happens.
 */
@Pseudo
@Mixin(targets = "stilllife.ftfbridge.StillLifeClimateBridge")
abstract class Bridge_SurveyMixin {
    @WrapMethod(method = "calibrateHeights")
    private static double[] addterrain$heights(GeneratorContext context, Operation<double[]> original) {
        return BigPass.withoutCoasts(() -> original.call(context));
    }

    @WrapMethod(method = "calibrateCoast")
    private static double[] addterrain$coast(GeneratorContext context, Operation<double[]> original) {
        return BigPass.withoutCoasts(() -> original.call(context));
    }
}
