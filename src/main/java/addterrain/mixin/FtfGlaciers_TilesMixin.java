package addterrain.mixin;

import addterrain.glaciers.GlacierClimate;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.glacier.Tiles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FreeTerraForged's glaciers (1.0.0090) by the cold the biomes have: with the Still Life bridge (Lifeforged) the biomes follow its
 * latitude climate, while FTF's glaciers asked FTF's own temperature, so they lay beside forest. Where the bridge knows this world, its
 * sea-level temperature is used for both of FTF's questions (the square's temperature and the coldest it can be); else FTF's own.
 * (The user, 2026-12-30: glaciers only where it is cold, melting at the border of the cold band. Our old glaciers did the same.)
 */
@Mixin(value = Tiles.class, remap = false)
public abstract class FtfGlaciers_TilesMixin {
    /**
     * How much warmer FTF's glaciers are told it is (-1 to 1): their snow and ice lines stand some 35 blocks higher, so the ice ends above
     * the bridge's trees (mountain cooling grows forest some 300 over the sea) instead of among them.
     */
    private static final float WARMER = 0.12F;

    @Shadow
    @Final
    private GeneratorContext context;

    @Inject(method = "temperature(II)F", at = @At("HEAD"), cancellable = true)
    private void additionalTerrain$bridgeTemperature(int x, int z, CallbackInfoReturnable<Float> cir) {
        float t = GlacierClimate.bridgeTemperature(this.context, x, z);
        if (!Float.isNaN(t)) {
            cir.setReturnValue(Math.min(1.0F, t + WARMER));
        }
    }

    @Inject(method = "coldest(II)F", at = @At("HEAD"), cancellable = true)
    private void additionalTerrain$bridgeColdest(int x, int z, CallbackInfoReturnable<Float> cir) {
        float t = GlacierClimate.bridgeTemperature(this.context, x, z);
        if (!Float.isNaN(t)) {
            cir.setReturnValue(Math.min(1.0F, t + WARMER));
        }
    }
}
