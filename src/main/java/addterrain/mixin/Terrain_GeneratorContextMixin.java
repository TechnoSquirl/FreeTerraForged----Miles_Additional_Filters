package addterrain.mixin;

import addterrain.stack.Terrain;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import net.minecraft.core.HolderGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TERRAIN: a world made with terrain types on gets our filters (StackFilters, the fine pass) in place of FreeTerraForged's, as its
 * GeneratorContext is made; its tiles go as it closes. Without our settings nothing is changed. Everything inside runs through Guard.
 */
@Mixin(GeneratorContext.class)
abstract class Terrain_GeneratorContextMixin {
    @Inject(method = "<init>(Letcodehome/freeterraforged/data/worldgen/preset/settings/Preset;Lnet/minecraft/core/HolderGetter;J)V", at = @At("TAIL"))
    private void addterrain$stack(Preset preset, HolderGetter<Noise> noiseLookup, long seed, CallbackInfo ci) {
        Terrain.attach((GeneratorContext) (Object) this);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void addterrain$closed(CallbackInfo ci) {
        Terrain.detach((GeneratorContext) (Object) this);
    }
}
