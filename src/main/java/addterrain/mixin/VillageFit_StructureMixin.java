package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.VillageFit;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Optional;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * VILLAGE_FIT: while FTF looks for a village's place (its village search) the places it tries are fitted (see
 * VillageFit_JigsawPlacementMixin); when none fitted well, the best of them is taken if enough of it fits. This is the method both
 * the making of a chunk's structures and /locate (the game's structure check) ask, so both see the same villages.
 */
@Mixin(Structure.class)
abstract class VillageFit_StructureMixin {
    @Shadow
    private static boolean isValidBiome(Structure.GenerationStub stub, Structure.GenerationContext context) {
        throw new AssertionError();
    }

    @WrapMethod(method = "findValidGenerationPoint")
    private Optional<Structure.GenerationStub> addterrain$bestPlace(Structure.GenerationContext context,
                                                                   Operation<Optional<Structure.GenerationStub>> original) {
        Structure self = (Structure) (Object) this;
        VillageFit.Search search = Guard.call(Feature.VILLAGE_FIT,
            () -> VillageFit.begin(self, context.chunkGenerator(), context.randomState()), null);
        if (search == null) {
            return original.call(context);
        }
        Optional<Structure.GenerationStub> found;
        try {
            found = original.call(context);
        } finally {
            VillageFit.end(search);
        }
        if (found.isPresent()) {
            return found;
        }
        Structure.GenerationStub best = Guard.call(Feature.VILLAGE_FIT, () -> {
            Structure.GenerationStub stub = VillageFit.fallback(search);
            return stub != null && isValidBiome(stub, context) ? stub : null;
        }, null);
        return Optional.ofNullable(best);
    }
}
