package addterrain.mixin;

import addterrain.Feature;
import addterrain.guard.Guard;
import addterrain.rock.RockHooks;
import etcodehome.freeterraforged.world.worldgen.feature.ScreeFeature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** TERRAIN: once FreeTerraForged has stripped a chunk's steep ground to the rock (and other mods have covered it), the beds in what lies bare (RockFaces). */
@Mixin(value = ScreeFeature.class, remap = false, priority = 2000)
abstract class Terrain_ScreeFeatureMixin {
    @Inject(method = "place", at = @At("RETURN"), remap = true)
    private void addterrain$beds(FeaturePlaceContext<ScreeFeature.Config> context, CallbackInfoReturnable<Boolean> cir) {
        Guard.run(Feature.TERRAIN, () -> RockHooks.stripped(context.level(), context.origin()));
    }
}
