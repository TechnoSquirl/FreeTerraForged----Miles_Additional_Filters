package addterrain.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FreeTerraForged's rocks at the foot of tall waterfalls (FallRocks, 1.0.0090): those it lays on the banks beside the pool stood as lumps
 * and blades 6 to 16 blocks over the water (test server, 9385 5448). Only the rocks in the pool's water are kept (no posts, no fins: the
 * user's rules for falls). The bank's is the fourth return of FallRocks.rock.
 */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.glacier.FallRocks", remap = false)
public abstract class FtfFalls_FallRocksMixin {
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "rock", at = @At(value = "RETURN", ordinal = 3), cancellable = true)
    private static void additionalTerrain$noBankRocks(CallbackInfoReturnable cir) {
        cir.setReturnValue(null);
    }
}
