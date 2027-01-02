package addterrain.mixin;

import addterrain.ftffix.FallCliffs;
import etcodehome.freeterraforged.world.worldgen.glacier.FallCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The land beside a river goes by all of its waterfalls within reach, not by the nearest alone: no straight wall halfway between two (FallCliffs). */
@Mixin(value = FallCarver.class, remap = false)
public abstract class FtfFalls_FallCarverMixin {
    private static final String ADDITIONAL_TERRAIN$CLIFF = "cliff(Letcodehome/freeterraforged/world/worldgen/cell/rivermap/voronoi/HydrologyGraph$RiverReach;Letcodehome/freeterraforged/world/worldgen/glacier/Extra;Letcodehome/freeterraforged/world/worldgen/glacier/Extra$DropIndex;IFF)Letcodehome/freeterraforged/world/worldgen/glacier/FallCarver$Cliff;";

    /** The one of its two that carves (since 1.0.0106; the other hands on to it). */
    private static final String ADDITIONAL_TERRAIN$CARVE = "carveReach(Letcodehome/freeterraforged/world/worldgen/glacier/FallCarver$ReachSink;Letcodehome/freeterraforged/world/worldgen/glacier/WCell;FLetcodehome/freeterraforged/world/worldgen/cell/rivermap/voronoi/HydrologyGraph$RiverReach;IIIIFFFFFFFZ)V";

    @Inject(method = ADDITIONAL_TERRAIN$CLIFF, at = @At("HEAD"))
    private void additionalTerrain$begin(CallbackInfoReturnable<Object> cir) {
        FallCliffs.here().begin();
    }

    /** The nearest so far (its distance squared): none is passed over for lying further off than another. */
    @ModifyVariable(method = ADDITIONAL_TERRAIN$CLIFF, at = @At(value = "STORE", ordinal = 1), ordinal = 2)
    private float additionalTerrain$every(float farSq) {
        return FallCliffs.here().found(farSq);
    }

    @Inject(method = ADDITIONAL_TERRAIN$CLIFF, at = @At("RETURN"), cancellable = true)
    private void additionalTerrain$nearest(CallbackInfoReturnable<Object> cir) {
        Object last = cir.getReturnValue(), nearest = FallCliffs.here().end(last);
        if (nearest != last) {
            cir.setReturnValue(nearest);
        }
    }

    /** The evened-out height a place below a fall holds down to the water's: kept for the falls it lies above. */
    @ModifyArg(method = ADDITIONAL_TERRAIN$CARVE, at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F", ordinal = 0), index = 0,
        slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/lang/Math;exp(D)D")))
    private float additionalTerrain$blended(float blended) {
        FallCliffs.here().blended(blended);
        return blended;
    }
}
