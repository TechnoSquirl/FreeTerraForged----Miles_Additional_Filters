package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.DeepMonuments;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import java.util.Optional;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** DEEP_MONUMENTS: monuments only in deep water, their floor never higher than the water allows (DeepMonuments). */
@Mixin(OceanMonumentStructure.class)
abstract class DeepMonuments_OceanMonumentMixin {
    @Inject(method = "findGenerationPoint", at = @At("RETURN"), cancellable = true)
    private void addterrain$onlyInDeepWater(Structure.GenerationContext context, CallbackInfoReturnable<Optional<Structure.GenerationStub>> callback) {
        if (ServerExtras.on(Feature.DEEP_MONUMENTS)) {
            Guard.run(Feature.DEEP_MONUMENTS, () -> callback.setReturnValue(DeepMonuments.onlyInDeepWater(context, callback.getReturnValue())));
        }
    }

    @Inject(method = "generatePieces", at = @At("TAIL"))
    private static void addterrain$underWater(StructurePiecesBuilder builder, Structure.GenerationContext context, CallbackInfo ci) {
        if (ServerExtras.on(Feature.DEEP_MONUMENTS)) {
            Guard.run(Feature.DEEP_MONUMENTS, () -> DeepMonuments.sink(builder, context));
        }
    }

    @Inject(method = "regeneratePiecesAfterLoad", at = @At("RETURN"))
    private static void addterrain$asSaved(ChunkPos chunk, long seed, PiecesContainer saved, CallbackInfoReturnable<PiecesContainer> callback) {
        if (ServerExtras.on(Feature.DEEP_MONUMENTS)) {
            Guard.run(Feature.DEEP_MONUMENTS, () -> DeepMonuments.keepSavedHeight(callback.getReturnValue()));
        }
    }
}
