package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.VillageFit;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * VILLAGE_FIT: a chunk's structures are placed with its world known (FTF's generator calls this vanilla method as its super), and no
 * pyramid, ruin or camp is built where a village may stand.
 */
@Mixin(ChunkGenerator.class)
abstract class VillageFit_ChunkGeneratorMixin {
    @WrapMethod(method = "createStructures")
    private void addterrain$withTheWorld(RegistryAccess registries, ChunkGeneratorStructureState state, StructureManager structures,
                                         ChunkAccess chunk, StructureTemplateManager templates, Operation<Void> original) {
        ChunkGenerator self = (ChunkGenerator) (Object) this;
        Object scope = Guard.call(Feature.VILLAGE_FIT, () -> VillageFit.enter(state, self.getBiomeSource()), null);
        if (scope == null) {
            original.call(registries, state, structures, chunk, templates);
            return;
        }
        try {
            original.call(registries, state, structures, chunk, templates);
        } finally {
            VillageFit.leave(scope);
        }
    }

    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void addterrain$notInVillages(StructureSet.StructureSelectionEntry entry, StructureManager structures, RegistryAccess registries,
                                          RandomState randomState, StructureTemplateManager templates, long seed, ChunkAccess chunk,
                                          ChunkPos at, SectionPos section, CallbackInfoReturnable<Boolean> callback) {
        if (Guard.call(Feature.VILLAGE_FIT, () -> VillageFit.inVillage(entry.structure(), at.x, at.z), false)) {
            callback.setReturnValue(false);
        }
    }
}
