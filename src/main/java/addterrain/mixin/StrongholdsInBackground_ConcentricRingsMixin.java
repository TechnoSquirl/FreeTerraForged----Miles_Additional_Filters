package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.RingSearch;
import addterrain.feature.RingSearchHolder;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** STRONGHOLDS_IN_BACKGROUND: a chunk far from where any stronghold is looked for does not wait until all are found. */
@Mixin(ConcentricRingsStructurePlacement.class)
abstract class StrongholdsInBackground_ConcentricRingsMixin {
    @Inject(method = "isPlacementChunk", at = @At("HEAD"), cancellable = true)
    private void addterrain$near(ChunkGeneratorStructureState structures, int x, int z, CallbackInfoReturnable<Boolean> callback) {
        if (!ServerExtras.on(Feature.STRONGHOLDS_IN_BACKGROUND) || !((Object) structures instanceof RingSearchHolder holder)) {
            return;
        }
        Boolean here = Guard.call(Feature.STRONGHOLDS_IN_BACKGROUND, () -> {
            RingSearch search = holder.addterrain$ringSearch((ConcentricRingsStructurePlacement) (Object) this);
            return search == null ? null : search.at(x, z);
        }, null);
        if (here != null) {
            callback.setReturnValue(here);
        }
    }
}
