package addterrain.mixin;

import addterrain.ftffix.FallCliffs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** One waterfall's cliff, which tells FallCliffs of itself and is asked together with the others near it. */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.glacier.FallCarver$Cliff", remap = false)
public abstract class FtfFalls_CliffMixin implements FallCliffs.Cliff {
    @Shadow
    @Final
    private boolean below;
    @Shadow
    @Final
    private float near;
    @Unique
    private static final ThreadLocal<boolean[]> additionalTerrain$ALONE = ThreadLocal.withInitial(() -> new boolean[1]);

    @Shadow
    abstract float at(float y, float out);

    @Inject(method = "<init>", at = @At("RETURN"))
    private void additionalTerrain$made(CallbackInfo ci) {
        FallCliffs.here().made(this);
    }

    @Inject(method = "at(FF)F", at = @At("HEAD"), cancellable = true)
    private void additionalTerrain$withTheOthers(float y, float out, CallbackInfoReturnable<Float> cir) {
        if (additionalTerrain$ALONE.get()[0]) {
            return;
        }
        float all = FallCliffs.here().at(this, y, out);
        if (!Float.isNaN(all)) {
            cir.setReturnValue(all);
        }
    }

    @Override
    public boolean addterrain$below() {
        return this.below;
    }

    @Override
    public float addterrain$near() {
        return this.near;
    }

    @Override
    public float addterrain$alone(float y, float out) {
        boolean[] alone = additionalTerrain$ALONE.get();
        alone[0] = true;
        try {
            return this.at(y, out);
        } finally {
            alone[0] = false;
        }
    }
}
