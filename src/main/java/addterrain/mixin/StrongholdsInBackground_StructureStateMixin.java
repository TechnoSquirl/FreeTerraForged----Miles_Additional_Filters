package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.RingSearch;
import addterrain.feature.RingSearchHolder;
import addterrain.feature.ServerExtras;
import addterrain.feature.VillageFit;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * STRONGHOLDS_IN_BACKGROUND: the strongholds of an FTF world are looked for in the background (RingSearch). Before Worldgen Accelerator, which
 * keeps the searches as well: which of the two had them hung on the order the mods were loaded in.
 */
@Mixin(value = ChunkGeneratorStructureState.class, priority = 1500)
abstract class StrongholdsInBackground_StructureStateMixin implements RingSearchHolder {
    @Shadow
    @Final
    private long concentricRingsSeed;

    @Unique
    private final Map<ConcentricRingsStructurePlacement, RingSearch> addterrain$searches = new ConcurrentHashMap<>();

    @WrapOperation(method = "generateRingPositions", at = @At(value = "INVOKE",
        target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<ChunkPos> addterrain$quietly(Supplier<ChunkPos> search, Executor executor, Operation<CompletableFuture<ChunkPos>> original,
                                                           @Local(argsOnly = true) ConcentricRingsStructurePlacement placement) {
        CompletableFuture<ChunkPos> quiet = !ServerExtras.on(Feature.STRONGHOLDS_IN_BACKGROUND) ? null : Guard.call(Feature.STRONGHOLDS_IN_BACKGROUND, () -> {
            if (VillageFit.land(((ChunkGeneratorStructureState) (Object) this).randomState()) == null) {
                return null;
            }
            return this.addterrain$searches.computeIfAbsent(placement, p -> new RingSearch(this.concentricRingsSeed, p.distance(), p.spread(), p.count()))
                .add(search);
        }, null);
        return quiet != null ? quiet : original.call(search, executor);
    }

    @Inject(method = "getRingPositionsFor", at = @At("HEAD"))
    private void addterrain$allOfThem(ConcentricRingsStructurePlacement placement, CallbackInfoReturnable<List<ChunkPos>> callback) {
        if (!this.addterrain$searches.isEmpty()) {
            Guard.run(Feature.STRONGHOLDS_IN_BACKGROUND, () -> {
                ((ChunkGeneratorStructureState) (Object) this).ensureStructuresGenerated();
                RingSearch search = this.addterrain$searches.get(placement);
                if (search != null) {
                    search.hurry();
                }
            });
        }
    }

    @Override
    public RingSearch addterrain$ringSearch(ConcentricRingsStructurePlacement placement) {
        ((ChunkGeneratorStructureState) (Object) this).ensureStructuresGenerated();
        RingSearch search = this.addterrain$searches.get(placement);
        return search != null && search.whole() ? search : null;
    }
}
